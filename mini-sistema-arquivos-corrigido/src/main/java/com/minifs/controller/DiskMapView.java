package com.minifs.controller;

import com.minifs.model.FsNode;
import com.minifs.service.VirtualFileSystem;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

import java.util.BitSet;

/**
 * Mapa de blocos do disco desenhado em um único Canvas.
 *
 * <p>Só as linhas visíveis são desenhadas (virtualização), então o custo de cada
 * redesenho depende do tamanho da janela, não da quantidade de blocos do disco.</p>
 */
final class DiskMapView extends Region {
    private static final int SMALL_DISK_COLUMNS = 8;
    private static final double GAP = 8;
    private static final double MIN_CELL_WIDTH = 104;
    private static final double CELL_HEIGHT = 56;

    private static final Font ID_FONT = Font.font("Consolas", FontWeight.BOLD, 11);
    private static final Font OWNER_FONT = Font.font("Consolas", 10);
    private static final Font SLACK_FONT = Font.font("Consolas", FontWeight.BOLD, 9);
    private static final double OWNER_CHAR_WIDTH = charWidth(OWNER_FONT);

    private static final Color FREE_BG = Color.web("#21262d");
    private static final Color FREE_BORDER = Color.web("#30363d");
    private static final Color FREE_ID = Color.web("#8b949e");
    private static final Color FREE_TEXT = Color.web("#484f58");
    private static final Color SLACK_BG = Color.web("#2d1a0e");
    private static final Color SLACK_BORDER = Color.web("#f97316");
    private static final Color DATA_FILL = Color.web("#065f46");
    private static final Color USED_ID = Color.WHITE;
    private static final Color SELECTED_ID = Color.web("#34d399");
    private static final Color SELECTED_BORDER = Color.web("#34d399");
    private static final Color OWNER_TEXT = Color.web("#e2e8f0");
    private static final Color SLACK_TEXT = Color.web("#fb923c");

    private final Canvas canvas = new Canvas();
    private final ScrollBar scrollBar = new ScrollBar();
    private final Tooltip tooltip = new Tooltip();

    private VirtualFileSystem fs;
    private BlockOwnerIndex index = BlockOwnerIndex.EMPTY;
    private BitSet selectedBlocks = new BitSet();
    private int idDigits = 2;

    // Geometria calculada no último layout.
    private int columns = 1;
    private double cellWidth = MIN_CELL_WIDTH;
    private double rowHeight = CELL_HEIGHT;

    DiskMapView() {
        scrollBar.setOrientation(Orientation.VERTICAL);
        scrollBar.valueProperty().addListener((obs, old, value) -> draw());
        getChildren().addAll(canvas, scrollBar);
        setMinSize(0, 0);

        canvas.setOnScroll(event -> {
            if (!scrollBar.isVisible()) return;
            double target = scrollBar.getValue() - event.getDeltaY();
            scrollBar.setValue(clamp(target, 0, scrollBar.getMax()));
            event.consume();
        });

        tooltip.setShowDelay(Duration.millis(250));
        Tooltip.install(canvas, tooltip);
        canvas.setOnMouseMoved(event -> {
            int block = blockAt(event.getX(), event.getY());
            String text = block < 0 ? null : describe(block);
            if (text == null) tooltip.hide(); else tooltip.setText(text);
        });
    }

    /** Recebe o estado atual do disco e o arquivo selecionado e redesenha. */
    void update(VirtualFileSystem fs, FsNode selected) {
        if (fs != this.fs) scrollBar.setValue(0);
        this.fs = fs;
        this.index = BlockOwnerIndex.build(fs.listFiles());
        this.idDigits = Math.max(2, String.valueOf(fs.getBlockCount() - 1).length());
        BitSet selection = new BitSet();
        if (selected != null && !selected.isDirectory()) {
            for (int i = 0; i < selected.getBlockCount(); i++) selection.set(selected.getBlock(i));
            if (selected.getIndexBlock() != null) selection.set(selected.getIndexBlock());
        }
        this.selectedBlocks = selection;
        requestLayout();
        layoutChildren();
        if (selected != null && !selected.isDirectory() && selected.getBlockCount() > 0) {
            scrollToBlock(selected.getIndexBlock() != null ? selected.getIndexBlock() : selected.getBlock(0));
        }
        draw();
    }

    /** Rola o mapa até que o bloco esteja visível. */
    void scrollToBlock(int block) {
        if (!scrollBar.isVisible() || block < 0) return;
        double top = (block / columns) * rowHeight;
        double viewport = canvas.getHeight();
        double value = scrollBar.getValue();
        if (top < value || top + rowHeight > value + viewport) {
            scrollBar.setValue(clamp(top - viewport / 3, 0, scrollBar.getMax()));
        }
    }

    @Override protected void layoutChildren() {
        double width = getWidth();
        double height = getHeight();
        if (width <= 0 || height <= 0 || fs == null) return;

        int blockCount = fs.getBlockCount();
        double barWidth = scrollBar.prefWidth(-1);

        // Calcula primeiro sem barra; se não couber, recalcula reservando espaço para ela.
        boolean needsBar = !computeGeometry(width, height, blockCount);
        if (needsBar) computeGeometry(width - barWidth, height, blockCount);

        double canvasWidth = needsBar ? width - barWidth : width;
        canvas.setWidth(Math.max(0, canvasWidth));
        canvas.setHeight(height);
        canvas.relocate(0, 0);

        scrollBar.setVisible(needsBar);
        scrollBar.setManaged(needsBar);
        if (needsBar) {
            scrollBar.resizeRelocate(canvasWidth, 0, barWidth, height);
            double total = totalRows(blockCount) * rowHeight - GAP;
            double max = Math.max(0, total - height);
            scrollBar.setMax(max);
            scrollBar.setVisibleAmount(max * height / Math.max(1, total));
            scrollBar.setUnitIncrement(rowHeight);
            scrollBar.setBlockIncrement(height * 0.9);
            if (scrollBar.getValue() > max) scrollBar.setValue(max);
        } else {
            scrollBar.setValue(0);
        }
        draw();
    }

    /** Define colunas e altura das linhas; retorna true se tudo cabe sem rolagem. */
    private boolean computeGeometry(double width, double height, int blockCount) {
        columns = blockCount <= SMALL_DISK_COLUMNS * SMALL_DISK_COLUMNS
                ? SMALL_DISK_COLUMNS
                : Math.max(1, (int) ((width + GAP) / (MIN_CELL_WIDTH + GAP)));
        cellWidth = Math.max(1, (width - GAP * (columns - 1)) / columns);
        long rows = totalRows(blockCount);
        double minTotal = rows * (CELL_HEIGHT + GAP) - GAP;
        if (minTotal <= height) {
            // Disco pequeno: estica as linhas para ocupar a área toda, como no grid original.
            rowHeight = (height + GAP) / rows;
            return true;
        }
        rowHeight = CELL_HEIGHT + GAP;
        return false;
    }

    private long totalRows(int blockCount) {
        return (blockCount + (long) columns - 1) / columns;
    }

    private void draw() {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double width = canvas.getWidth();
        double height = canvas.getHeight();
        gc.clearRect(0, 0, width, height);
        if (fs == null || width <= 0 || height <= 0) return;

        int blockCount = fs.getBlockCount();
        double offset = scrollBar.isVisible() ? scrollBar.getValue() : 0;
        long firstRow = (long) Math.floor(offset / rowHeight);
        long lastRow = Math.min(totalRows(blockCount) - 1, (long) Math.floor((offset + height) / rowHeight));
        double cellHeight = rowHeight - GAP;

        for (long row = firstRow; row <= lastRow; row++) {
            double y = row * rowHeight - offset;
            for (int col = 0; col < columns; col++) {
                long blockLong = row * columns + col;
                if (blockLong >= blockCount) break;
                int block = (int) blockLong;
                double x = col * (cellWidth + GAP);
                drawCell(gc, block, x, y, cellWidth, cellHeight);
            }
        }
    }

    private void drawCell(GraphicsContext gc, int block, double x, double y, double w, double h) {
        int blockSize = fs.getBlockSize();
        String id = "BLOCO #" + padded(block);
        double cx = x + w / 2;
        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);

        if (!fs.isUsed(block)) {
            roundedCell(gc, x, y, w, h, FREE_BG, FREE_BORDER);
            gc.setFont(ID_FONT);
            gc.setFill(FREE_ID);
            gc.fillText(id, cx, y + h / 2 - 7, w - 6);
            gc.setFont(OWNER_FONT);
            gc.setFill(FREE_TEXT);
            gc.fillText("LIVRE", cx, y + h / 2 + 8, w - 6);
            return;
        }

        BlockOwnerIndex.Owner owner = index.lookup(block);
        long used = blockSize;
        String ownerName = "Alocado";
        if (owner != null) {
            ownerName = owner.indexBlock() ? owner.file().getName() + " [Index]" : owner.file().getName();
            if (!owner.indexBlock() && block == owner.file().getLastBlock()) {
                long remainder = owner.file().getSizeBytes() % blockSize;
                used = remainder == 0 ? blockSize : remainder;
            }
        }
        long slack = blockSize - used;
        boolean selected = selectedBlocks.get(block);

        roundedCell(gc, x, y, w, h, SLACK_BG, selected ? SELECTED_BORDER : SLACK_BORDER);
        double fillWidth = Math.max(0, w - 2) * ((double) used / blockSize);
        if (fillWidth > 0) {
            gc.setFill(DATA_FILL);
            gc.fillRoundRect(x + 1, y + 1, fillWidth, h - 2, 8, 8);
        }

        gc.setFont(ID_FONT);
        gc.setFill(selected ? SELECTED_ID : USED_ID);
        gc.fillText(id, cx, y + h / 2 - 13, w - 6);
        gc.setFont(OWNER_FONT);
        gc.setFill(OWNER_TEXT);
        gc.fillText(ellipsize(ownerName, w - 8), cx, y + h / 2, w - 6);
        gc.setFont(SLACK_FONT);
        gc.setFill(SLACK_TEXT);
        gc.fillText(slack > 0 ? "Slack: " + slack + "B" : "Full", cx, y + h / 2 + 13, w - 6);
    }

    private static void roundedCell(GraphicsContext gc, double x, double y, double w, double h, Color fill, Color border) {
        gc.setFill(fill);
        gc.fillRoundRect(x, y, w, h, 10, 10);
        gc.setStroke(border);
        gc.setLineWidth(1);
        gc.strokeRoundRect(x + 0.5, y + 0.5, w - 1, h - 1, 10, 10);
    }

    private int blockAt(double x, double y) {
        if (fs == null) return -1;
        double offset = scrollBar.isVisible() ? scrollBar.getValue() : 0;
        long row = (long) Math.floor((y + offset) / rowHeight);
        int col = (int) Math.floor(x / (cellWidth + GAP));
        if (row < 0 || col < 0 || col >= columns) return -1;
        // Ignora o espaço entre as células.
        if (x - col * (cellWidth + GAP) > cellWidth || (y + offset) - row * rowHeight > rowHeight - GAP) return -1;
        long block = row * columns + col;
        return block < fs.getBlockCount() ? (int) block : -1;
    }

    private String describe(int block) {
        if (!fs.isUsed(block)) return "Bloco " + block + " — livre";
        BlockOwnerIndex.Owner owner = index.lookup(block);
        if (owner == null) return "Bloco " + block + " — alocado";
        return "Bloco " + block + " — " + owner.file().getName() + (owner.indexBlock() ? " [bloco de índice]" : "");
    }

    private String padded(int block) {
        String digits = String.valueOf(block);
        return digits.length() >= idDigits ? digits : "0".repeat(idDigits - digits.length()) + digits;
    }

    private static String ellipsize(String text, double maxWidth) {
        int maxChars = Math.max(1, (int) (maxWidth / OWNER_CHAR_WIDTH));
        return text.length() <= maxChars ? text : text.substring(0, Math.max(0, maxChars - 1)) + "…";
    }

    private static double charWidth(Font font) {
        Text sample = new Text("MMMMMMMMMM");
        sample.setFont(font);
        return Math.max(1, sample.getLayoutBounds().getWidth() / 10);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
