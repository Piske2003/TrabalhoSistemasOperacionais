package com.minifs.controller;

import com.minifs.model.FsNode;
import com.minifs.model.AllocationStrategy;
import com.minifs.model.Permission;
import com.minifs.model.User;
import com.minifs.service.VirtualFileSystem;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FileSystemController {
    /** Configuração inicial do disco; pode ser alterada na tela em "Configurar Disco". */
    private static final int DEFAULT_BLOCK_COUNT = 64;
    private static final int DEFAULT_BLOCK_SIZE = 4096;
    static final int MAX_BLOCK_COUNT = 100_000_000;
    static final long MAX_BLOCK_SIZE = 1L << 30;
    /** Quantas faixas de blocos mostrar nos detalhes antes de resumir. */
    private static final int MAX_RANGES_SHOWN = 40;
    private static final Pattern SIZE_PATTERN =
            Pattern.compile("^\\s*(\\d+(?:[.,]\\d+)?)\\s*(B|KB|KIB|K|MB|MIB|M|GB|GIB|G|TB|TIB|T)?\\s*$", Pattern.CASE_INSENSITIVE);

    private VirtualFileSystem fs = new VirtualFileSystem(DEFAULT_BLOCK_COUNT, DEFAULT_BLOCK_SIZE);
    private final TreeView<FsNode> tree = new TreeView<>();
    private final DiskMapView diskMap = new DiskMapView();
    private final Label status = new Label(">>> Sistema Operacional Virtual pronto. Aguardando comandos...");
    private final Label summary = new Label();
    private final Label diskTitle = new Label();
    private final TextArea details = new TextArea();
    private final ComboBox<AllocationStrategy> allocationStrategy = new ComboBox<>();
    private final MenuButton loggedUser = new MenuButton();
    private AllocationStrategy selectedAllocationStrategy = AllocationStrategy.LINKED;

    public Parent getMainView() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: #0d1117;");
        root.getStylesheets().add(getClass().getResource("/minifs.css").toExternalForm());

        // Cabeçalho Tecnológico com o novo título solicitado
        VBox headerText = new VBox(4);
        Label title = new Label("MINI GERENCIADOR DE ARQUIVOS - GERENCIAMENTO DE ESPACO EM KERNEL");
        title.setFont(Font.font("Consolas", FontWeight.BOLD, 20));
        title.setStyle("-fx-text-fill: #00ff66;");
        title.setWrapText(true);
        
        Label subtitle = new Label("Simulador de Alocação de Blocos, Estruturas de Diretórios e Slack Space");
        subtitle.setWrapText(true);
        subtitle.setFont(Font.font("Consolas", 12));
        subtitle.setStyle("-fx-text-fill: #8b949e;");
        headerText.getChildren().addAll(title, subtitle);

        Label sessionLabel = new Label("USUÁRIO LOGADO");
        sessionLabel.setFont(Font.font("Consolas", FontWeight.BOLD, 10));
        sessionLabel.setStyle("-fx-text-fill: #8b949e;");
        loggedUser.setMaxWidth(Double.MAX_VALUE);
        loggedUser.setId("logged-user");
        loggedUser.setTextFill(Color.WHITE);
        loggedUser.setStyle("-fx-background-color: #21262d; -fx-text-fill: #ffffff; "
                + "-fx-font-family: 'Consolas'; -fx-font-weight: bold; -fx-border-color: #30363d; "
                + "-fx-border-radius: 5; -fx-background-radius: 5;");
        refreshLoggedUserMenu();

        VBox session = new VBox(4, sessionLabel, loggedUser);
        session.setAlignment(Pos.CENTER_RIGHT);
        session.setMinWidth(190);

        BorderPane header = new BorderPane();
        header.setCenter(headerText);
        header.setRight(session);
        root.setTop(header);

        HBox main = new HBox(14);
        main.setPadding(new Insets(14, 0, 10, 0));

        // Painel Esquerdo (Árvore e Controles)
        VBox left = new VBox(10);
        left.setPadding(new Insets(14));
        left.setPrefWidth(330);
        left.setStyle(panelStyle());
        
        Label treeTitle = new Label("ESTRUTURA DE DIRETÓRIOS");
        treeTitle.setFont(Font.font("Consolas", FontWeight.BOLD, 13));
        treeTitle.setStyle("-fx-text-fill: #c9d1d9;");
        
        tree.setShowRoot(true);
        tree.setRoot(makeTree(fs.getRoot()));
        tree.getRoot().setExpanded(true);
        tree.setStyle("-fx-background-color: #161b22; -fx-control-inner-background: #161b22; -fx-text-fill: #c9d1d9;");
        VBox.setVgrow(tree, Priority.ALWAYS);

        Button folder = createTechButton("+ Nova Pasta");
        Button file = createTechButton("+ Novo Arquivo");
        Button resizeFile = createTechButton("Alterar Tamanho do Arquivo");
        Button permissions = createTechButton("Atribuir Permissões");
        Button delete = createTechButton("Excluir Selecionado");
        Button defragment = createTechButton("Desfragmentar Blocos");

        allocationStrategy.getItems().addAll(AllocationStrategy.values());
        allocationStrategy.setValue(AllocationStrategy.LINKED);
        allocationStrategy.setId("allocation-strategy");
        allocationStrategy.setMaxWidth(Double.MAX_VALUE);
        allocationStrategy.setStyle("-fx-background-color: #21262d; -fx-text-fill: #c9d1d9; -fx-font-family: 'Consolas';");
        
        allocationStrategy.setOnAction(e -> {
            changeAllocationStrategy();
            updateDefragmentationVisibility(defragment);
        });

        folder.setOnAction(e -> createDirectory());
        file.setOnAction(e -> createFile());
        resizeFile.setOnAction(e -> resizeSelectedFile());
        delete.setOnAction(e -> deleteSelected());
        defragment.setOnAction(e -> defragment());
        permissions.setOnAction(e -> assignPermissions());

        Label stratLabel = new Label("ESTRATÉGIA DE ALOCAÇÃO:");
        stratLabel.setFont(Font.font("Consolas", 11));
        stratLabel.setStyle("-fx-text-fill: #8b949e;");

        left.getChildren().addAll(treeTitle, tree, stratLabel, allocationStrategy, folder, file, resizeFile, permissions, delete, defragment);

        // Painel Direito (Grid de Blocos do Disco e Logs/Detalhes)
        VBox right = new VBox(12);
        right.setPadding(new Insets(14));
        right.setStyle(panelStyle());
        HBox.setHgrow(right, Priority.ALWAYS);

        diskTitle.setFont(Font.font("Consolas", FontWeight.BOLD, 14));
        diskTitle.setStyle("-fx-text-fill: #00ff66;");
        diskTitle.setWrapText(true);
        updateDiskTitle();

        Button configureDisk = createTechButton("⚙ Configurar Disco");
        configureDisk.setMaxWidth(Region.USE_PREF_SIZE);
        configureDisk.setMinWidth(Region.USE_PREF_SIZE);
        configureDisk.setOnAction(e -> configureDisk());
        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);
        HBox diskHeader = new HBox(10, diskTitle, titleSpacer, configureDisk);
        diskHeader.setAlignment(Pos.CENTER_LEFT);

        summary.setStyle("-fx-text-fill: #c9d1d9; -fx-font-family: 'Consolas'; -fx-font-size: 12px;");
        summary.setWrapText(true);
        
        // Mapa virtualizado: desenha só as linhas visíveis e tem rolagem própria,
        // então suporta discos com milhões de blocos.
        diskMap.setPrefHeight(420);
        VBox.setMargin(diskMap, new Insets(6, 0, 6, 0));
        VBox.setVgrow(diskMap, Priority.ALWAYS);

        Label legend = new Label("■ [Livre: Cinza Escuro]   |   ■ [Dados Úteis: Verde Terminal]   |   ■ [Slack Space: Laranja Alerta]");
        legend.setWrapText(true);
        legend.setStyle("-fx-text-fill: #8b949e; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");

        Label detailTitle = new Label("LOGS & METADADOS DO ITEM SELECIONADO");
        detailTitle.setFont(Font.font("Consolas", FontWeight.BOLD, 13));
        detailTitle.setStyle("-fx-text-fill: #c9d1d9;");

        details.setEditable(false);
        details.setWrapText(true);
        details.setPrefRowCount(5);
        details.setStyle("-fx-control-inner-background: #0d1117; -fx-text-fill: #00ff66; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");
        details.setText(">>> Selecione um nó na árvore lateral para inspecionar os detalhes.");

        tree.getSelectionModel().selectedItemProperty().addListener((obs, old, item) -> {
            FsNode selected = item == null ? null : item.getValue();
            showDetails(selected);
            refreshDisk(selected);
        });

        right.getChildren().addAll(diskHeader, summary, diskMap, legend, new Separator(), detailTitle, details);
        main.getChildren().addAll(left, right);
        root.setCenter(main);

        status.setPadding(new Insets(6, 0, 0, 0));
        status.setStyle("-fx-text-fill: #00ff66; -fx-font-family: 'Consolas'; -fx-font-size: 11px;");
        root.setBottom(status);

        refreshDisk();
        return root;
    }

    private void updateDiskTitle() {
        diskTitle.setText(String.format("MAPA DO DISCO VIRTUAL [%s Blocos x %s = %s]",
                formatCount(fs.getBlockCount()), formatBytes(fs.getBlockSize()), formatBytes(fs.getCapacityBytes())));
    }

    /** Predefinições oferecidas no diálogo de configuração do disco. */
    private record DiskPreset(String label, int blocks, int blockSize) {
        @Override public String toString() { return label; }
    }

    private record DiskConfig(int blocks, int blockSize) {}

    private void configureDisk() {
        Dialog<DiskConfig> dialog = new Dialog<>();
        dialog.setTitle("Configurar Disco");
        dialog.setHeaderText("Quantidade e tamanho dos blocos do disco virtual");
        ButtonType apply = new ButtonType("Aplicar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(apply, ButtonType.CANCEL);

        ComboBox<DiskPreset> presets = new ComboBox<>();
        presets.getItems().addAll(
                new DiskPreset("64 x 4 KiB (padrão, 256 KiB)", 64, 4096),
                new DiskPreset("64 x 1 KiB (64 KiB)", 64, 1024),
                new DiskPreset("1.024 x 1 KiB (1 MiB)", 1024, 1024),
                new DiskPreset("16.384 x 4 KiB (64 MiB)", 16_384, 4096),
                new DiskPreset("262.144 x 4 KiB (1 GiB)", 262_144, 4096),
                new DiskPreset("1.048.576 x 4 KiB (4 GiB)", 1_048_576, 4096),
                new DiskPreset("4.194.304 x 4 KiB (16 GiB)", 4_194_304, 4096));
        presets.setPromptText("Escolha uma predefinição...");
        presets.setMaxWidth(Double.MAX_VALUE);

        TextField blocks = new TextField(String.valueOf(fs.getBlockCount()));
        blocks.setPromptText("ex.: 64, 1024, 1.000.000");
        TextField blockSize = new TextField(formatBlockSizeInput(fs.getBlockSize()));
        blockSize.setPromptText("ex.: 512, 1 KB, 4 KB, 64 KB");
        Label preview = new Label();
        preview.setWrapText(true);
        preview.setMaxWidth(380);

        presets.valueProperty().addListener((obs, old, preset) -> {
            if (preset == null) return;
            blocks.setText(String.valueOf(preset.blocks()));
            blockSize.setText(formatBlockSizeInput(preset.blockSize()));
        });

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.addRow(0, new Label("Predefinição:"), presets);
        form.addRow(1, new Label("Quantidade de blocos:"), blocks);
        form.addRow(2, new Label("Tamanho do bloco:"), blockSize);
        form.add(preview, 0, 3, 2, 1);
        dialog.getDialogPane().setContent(form);

        Button applyButton = (Button) dialog.getDialogPane().lookupButton(apply);
        Runnable validate = () -> {
            try {
                int count = parseBlockCount(blocks.getText());
                int size = parseBlockSize(blockSize.getText());
                long capacity = (long) count * size;
                preview.setStyle("-fx-text-fill: #1f6f43;");
                preview.setText(String.format("Capacidade total: %s (%s bytes).%nO conteúdo atual do disco será apagado ao aplicar.",
                        formatBytes(capacity), formatCount(capacity)));
                applyButton.setDisable(false);
            } catch (IllegalArgumentException ex) {
                preview.setStyle("-fx-text-fill: #b42318;");
                preview.setText(ex.getMessage());
                applyButton.setDisable(true);
            }
        };
        blocks.textProperty().addListener((obs, old, value) -> validate.run());
        blockSize.textProperty().addListener((obs, old, value) -> validate.run());
        validate.run();

        dialog.setResultConverter(button -> button == apply
                ? new DiskConfig(parseBlockCount(blocks.getText()), parseBlockSize(blockSize.getText()))
                : null);
        dialog.showAndWait().ifPresent(this::applyDiskConfig);
    }

    private void applyDiskConfig(DiskConfig config) {
        boolean hasContent = !fs.getRoot().getChildren().isEmpty() || fs.getUsers().size() > 1;
        if (hasContent) {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "Reconfigurar o disco apagará todas as pastas, arquivos e usuários. Continuar?",
                    ButtonType.YES, ButtonType.NO);
            confirm.setTitle("Alerta de Kernel");
            confirm.setHeaderText("Reformatação do Disco Virtual");
            if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        }
        fs = new VirtualFileSystem(config.blocks(), config.blockSize());
        refreshLoggedUserMenu();
        tree.setRoot(makeTree(fs.getRoot()));
        tree.getRoot().setExpanded(true);
        details.setText(">>> Disco reconfigurado. Selecione um item.");
        updateDiskTitle();
        refreshDisk();
        status.setText(String.format(">>> Disco reconfigurado: %s blocos x %s = %s.",
                formatCount(fs.getBlockCount()), formatBytes(fs.getBlockSize()), formatBytes(fs.getCapacityBytes())));
    }

    /** Texto do campo de tamanho do bloco: "4 KB", "1 MB" ou bytes. */
    private static String formatBlockSizeInput(int bytes) {
        if (bytes % (1024 * 1024) == 0) return (bytes / (1024 * 1024)) + " MB";
        if (bytes % 1024 == 0) return (bytes / 1024) + " KB";
        return String.valueOf(bytes);
    }

    /** Aceita "64", "1024", "1.000.000", "1_000_000" ou "1 000 000". */
    static int parseBlockCount(String text) {
        String digits = text == null ? "" : text.trim().replaceAll("[._\\s]", "");
        if (!digits.matches("\\d+")) throw new IllegalArgumentException("Informe a quantidade de blocos como um número inteiro positivo.");
        long value;
        try { value = Long.parseLong(digits); } catch (NumberFormatException ex) { value = Long.MAX_VALUE; }
        if (value < 1 || value > MAX_BLOCK_COUNT) {
            throw new IllegalArgumentException("A quantidade de blocos deve estar entre 1 e " + formatCount(MAX_BLOCK_COUNT) + ".");
        }
        return (int) value;
    }

    /** Aceita bytes ou unidades: "512", "4 KB", "1 MB". */
    static int parseBlockSize(String text) {
        long value;
        try {
            value = parseSize(text);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Tamanho do bloco inválido (ex.: 512, 1 KB, 4 KB).");
        }
        if (value < 1 || value > MAX_BLOCK_SIZE) {
            throw new IllegalArgumentException("O tamanho do bloco deve estar entre 1 B e " + formatBytes(MAX_BLOCK_SIZE) + ".");
        }
        return (int) value;
    }

    private void updateDefragmentationVisibility(Button defragment) {
        boolean available = allocationStrategy.getValue() != AllocationStrategy.INDEXED;
        defragment.setVisible(available);
        defragment.setManaged(available);
    }

    private String panelStyle() {
        return "-fx-background-color: #161b22; -fx-background-radius: 8; -fx-border-color: #30363d; -fx-border-radius: 8;";
    }

    private Button createTechButton(String text) {
        Button btn = new Button(text);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setFont(Font.font("Consolas", FontWeight.BOLD, 11));
        btn.setTextFill(Color.web("#c9d1d9"));
        btn.setStyle("-fx-background-color: #21262d; -fx-background-radius: 5; -fx-cursor: hand; -fx-border-color: #30363d; -fx-border-radius: 5;");
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: #30363d; -fx-text-fill: #00ff66; -fx-background-radius: 5; -fx-border-color: #00ff66; -fx-border-radius: 5;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: #21262d; -fx-text-fill: #c9d1d9; -fx-background-radius: 5; -fx-border-color: #30363d; -fx-border-radius: 5;"));
        return btn;
    }

    private TreeItem<FsNode> makeTree(FsNode node) {
        TreeItem<FsNode> item = new TreeItem<>(node);
        for (FsNode child : node.getChildren()) item.getChildren().add(makeTree(child));
        return item;
    }

    private FsNode selectedDirectory() {
        TreeItem<FsNode> item = tree.getSelectionModel().getSelectedItem();
        if (item == null) return fs.getRoot();
        FsNode n = item.getValue();
        if (n.isDirectory()) return n;
        if (n.getParent() != null) return n.getParent();
        return fs.getRoot();
    }

    private void createDirectory() {
        TextInputDialog d = new TextInputDialog("nova-pasta");
        d.setTitle("Criar Pasta");
        d.setHeaderText("Novo Diretório Virtual");
        d.setContentText("Nome:");
        d.showAndWait().ifPresent(name -> {
            try {
                FsNode parent = selectedDirectory();
                fs.createDirectory(parent, name);
                refreshTree(parent);
                status.setText(">>> Diretório criado: " + fs.pathOf(parent) + "/" + name);
            } catch (Exception ex) {
                error(ex.getMessage());
            }
        });
    }

    private void createFile() {
        FsNode parent = selectedDirectory();
        Dialog<FileInput> d = new Dialog<>();
        d.setTitle("Criar Arquivo");
        d.setHeaderText("Alocar Arquivo (" + allocationStrategy.getValue() + ")");
        ButtonType create = new ButtonType("Alocar", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(create, ButtonType.CANCEL);

        TextField name = new TextField(suggestFileName(parent));
        TextField size = new TextField("1500");
        size.setPromptText("ex.: 1500, 64 KB, 10 MB, 2 GB");
        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);
        form.addRow(0, new Label("Nome:"), name);
        form.addRow(1, new Label("Tamanho (bytes ou KB/MB/GB):"), size);
        d.getDialogPane().setContent(form);

        d.setResultConverter(btn -> {
            if (btn == create) {
                try {
                    return new FileInput(name.getText(), parseSize(size.getText()));
                } catch (IllegalArgumentException ex) {
                    error(ex.getMessage());
                }
            }
            return null;
        });
        d.showAndWait().ifPresent(input -> {
            try {
                fs.createFile(parent, input.name, input.size, allocationStrategy.getValue());
                refreshTree(parent);
                refreshDisk();
                status.setText(">>> Arquivo alocado com sucesso: " + input.name);
            } catch (Exception ex) {
                error(ex.getMessage());
            }
        });
    }

    private String suggestFileName(FsNode directory) {
        Set<String> taken = new HashSet<>();
        for (FsNode child : directory.getChildren()) taken.add(child.getName().toLowerCase(Locale.ROOT));
        int suffix = 0;
        while (true) {
            String candidate = suffix == 0 ? "documento.txt" : "documento (" + suffix + ").txt";
            if (!taken.contains(candidate.toLowerCase(Locale.ROOT))) {
                return candidate;
            }
            suffix++;
        }
    }

    /** Converte "1500", "64 KB", "1,5 MB", "2GiB"... em bytes (múltiplos de 1024). */
    static long parseSize(String text) {
        Matcher m = SIZE_PATTERN.matcher(text == null ? "" : text);
        if (!m.matches()) throw new IllegalArgumentException("Informe um tamanho válido (ex.: 1500, 64 KB, 10 MB, 2 GB).");
        String unit = m.group(2) == null ? "B" : m.group(2).toUpperCase(Locale.ROOT);
        int power = switch (unit.charAt(0)) {
            case 'K' -> 1;
            case 'M' -> 2;
            case 'G' -> 3;
            case 'T' -> 4;
            default -> 0;
        };
        BigDecimal bytes = new BigDecimal(m.group(1).replace(',', '.'))
                .multiply(BigDecimal.valueOf(1024).pow(power));
        if (bytes.compareTo(BigDecimal.valueOf(Long.MAX_VALUE)) > 0) throw new IllegalArgumentException("Tamanho grande demais.");
        if (power == 0 && bytes.stripTrailingZeros().scale() > 0) throw new IllegalArgumentException("Informe um número inteiro de bytes.");
        return bytes.setScale(0, java.math.RoundingMode.CEILING).longValueExact();
    }

    private void resizeSelectedFile() {
        TreeItem<FsNode> item = tree.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue().isDirectory()) {
            error("Selecione um arquivo para alterar o tamanho.");
            return;
        }

        FsNode file = item.getValue();
        long previousSize = file.getSizeBytes();
        TextInputDialog dialog = new TextInputDialog(String.valueOf(previousSize));
        dialog.setTitle("Alterar tamanho do arquivo");
        dialog.setHeaderText("Arquivo: " + file.getName());
        dialog.setContentText("Novo tamanho (bytes ou KB/MB/GB):");
        dialog.showAndWait().ifPresent(value -> {
            try {
                long newSize = parseSize(value);
                fs.resizeFile(file, newSize);
                tree.refresh();
                showDetails(file);
                refreshDisk(file);
                status.setText(previousSize == newSize
                        ? ">>> O arquivo já tem " + newSize + " bytes."
                        : ">>> Tamanho de " + file.getName() + " alterado de "
                                + previousSize + " para " + newSize + " bytes.");
            } catch (IllegalArgumentException | IllegalStateException ex) {
                error(ex.getMessage());
            }
        });
    }

    private void changeAllocationStrategy() {
        AllocationStrategy newValue = allocationStrategy.getValue();
        if (newValue == null || newValue == selectedAllocationStrategy) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "A alteração da estratégia reiniciará o disco virtual. Continuar?",
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Alerta de Kernel");
        confirm.setHeaderText("Reinicialização do Sistema de Arquivos");
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) {
            allocationStrategy.setValue(selectedAllocationStrategy);
            return;
        }
        selectedAllocationStrategy = newValue;
        fs.reset();
        refreshLoggedUserMenu();
        tree.setRoot(makeTree(fs.getRoot()));
        tree.getRoot().setExpanded(true);
        details.setText(">>> Sistema reiniciado. Selecione um item.");
        refreshDisk();
        status.setText(">>> Estratégia alterada para: " + newValue);
    }

    private void deleteSelected() {
        TreeItem<FsNode> item = tree.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue() == fs.getRoot()) {
            error("Selecione um arquivo ou pasta válida para exclusão.");
            return;
        }
        FsNode n = item.getValue();
        String name = n.getName();
        FsNode parent = n.getParent();
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "Remover '" + name + "' e liberar blocos?", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText("Confirmação de Exclusão");
        confirm.showAndWait().filter(b -> b == ButtonType.YES).ifPresent(b -> {
            try {
                fs.delete(n);
                refreshTree(parent);
                refreshDisk();
                status.setText(">>> Removido: " + name + ". Blocos liberados no bitmap.");
            } catch (Exception ex) {
                error(ex.getMessage());
            }
        });
    }

    private void defragment() {
        FsNode selected = tree.getSelectionModel().getSelectedItem() == null ? null : tree.getSelectionModel().getSelectedItem().getValue();
        int movedBlocks = fs.defragment();
        refreshDisk(selected);
        showDetails(selected);
        status.setText(movedBlocks == 0 ? ">>> O disco já está totalmente desfragmentado." : ">>> Desfragmentação concluída: " + movedBlocks + " bloco(s) realocado(s).");
    }

    private void refreshTree(FsNode select) {
        TreeItem<FsNode> root = makeTree(fs.getRoot());
        root.setExpanded(true);
        expandAll(root);
        tree.setRoot(root);
        TreeItem<FsNode> target = findItem(root, select);
        if (target != null) tree.getSelectionModel().select(target);
        refreshDisk();
    }

    private void expandAll(TreeItem<FsNode> item) {
        item.setExpanded(true);
        for (TreeItem<FsNode> child : item.getChildren()) expandAll(child);
    }

    private TreeItem<FsNode> findItem(TreeItem<FsNode> item, FsNode node) {
        if (item.getValue() == node) return item;
        for (TreeItem<FsNode> c : item.getChildren()) {
            TreeItem<FsNode> found = findItem(c, node);
            if (found != null) return found;
        }
        return null;
    }

    private void refreshDisk() {
        refreshDisk(null);
    }

    private void refreshDisk(FsNode selected) {
        diskMap.update(fs, selected);
        summary.setText(String.format("USER: %s  |  OCUPADOS: %s/%s  |  LIVRES: %s  |  EM USO: %s de %s  |  ARQUIVOS: %s  |  PASTAS: %s",
                fs.getCurrentUser().username().toUpperCase(),
                formatCount(fs.getUsedBlocks()), formatCount(fs.getBlockCount()),
                formatCount(fs.getFreeBlocks()),
                formatBytes((long) fs.getUsedBlocks() * fs.getBlockSize()), formatBytes(fs.getCapacityBytes()),
                formatCount(fs.countFiles(fs.getRoot())),
                formatCount(fs.countDirectories(fs.getRoot()) - 1)));
    }

    static String formatCount(long value) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%,d", value);
    }

    /** Formata bytes em B/KiB/MiB/GiB/TiB. */
    static String formatBytes(long bytes) {
        String[] units = {"B", "KiB", "MiB", "GiB", "TiB", "PiB"};
        double value = bytes;
        int unit = 0;
        while (value >= 1024 && unit < units.length - 1) { value /= 1024; unit++; }
        if (unit == 0) return bytes + " B";
        return (value == Math.floor(value) ? String.valueOf((long) value) : String.format(Locale.forLanguageTag("pt-BR"), "%.1f", value))
                + " " + units[unit];
    }

    /** Resume a lista de blocos em faixas: "0-99, 150, 200-210 ...". */
    private static String formatBlockRanges(FsNode file) {
        StringBuilder out = new StringBuilder();
        int count = file.getBlockCount();
        int ranges = 0;
        int i = 0;
        while (i < count) {
            int start = file.getBlock(i);
            int length = 1;
            while (i + length < count && file.getBlock(i + length) == start + length) length++;
            if (ranges == MAX_RANGES_SHOWN) {
                int remainingRanges = 1;
                for (int j = i + length; j < count; j++) if (file.getBlock(j) != file.getBlock(j - 1) + 1) remainingRanges++;
                out.append(", ... (+").append(formatCount(remainingRanges)).append(" faixa(s), ")
                   .append(formatCount(count - i)).append(" bloco(s))");
                break;
            }
            if (ranges > 0) out.append(", ");
            out.append(start);
            if (length > 1) out.append('-').append(start + length - 1);
            ranges++;
            i += length;
        }
        return "[" + out + "]";
    }

    private void refreshLoggedUserMenu() {
        loggedUser.setText(fs.getCurrentUser().username());
        loggedUser.getItems().clear();

        for (User user : fs.getUsers()) {
            MenuItem option = new MenuItem(user.equals(fs.getCurrentUser())
                    ? "✓ " + user.username()
                    : "   " + user.username());
            option.setDisable(user.equals(fs.getCurrentUser()));
            option.setOnAction(event -> logInAs(user));
            loggedUser.getItems().add(option);
        }

        loggedUser.getItems().add(new SeparatorMenuItem());
        MenuItem addUser = new MenuItem("+ Adicionar novo usuário");
        addUser.setOnAction(event -> addAndLogInUser());
        loggedUser.getItems().add(addUser);
    }

    private void logInAs(User user) {
        try {
            fs.setCurrentUser(user);
            refreshLoggedUserMenu();
            refreshDisk();
            status.setText(">>> Usuário logado: " + user.username());
        } catch (Exception ex) {
            error(ex.getMessage());
        }
    }

    private void addAndLogInUser() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Novo usuário");
        dialog.setHeaderText("Cadastrar e entrar com um novo usuário");
        dialog.setContentText("Nome do usuário:");
        dialog.showAndWait().ifPresent(name -> {
            try {
                User previous = fs.getUsers().stream()
                        .filter(user -> user.username().equalsIgnoreCase(name.trim()))
                        .findFirst().orElse(null);
                User user = fs.createUser(name);
                fs.setCurrentUser(user);
                refreshLoggedUserMenu();
                refreshDisk();
                status.setText(previous == null
                        ? ">>> Usuário criado e conectado: " + user.username()
                        : ">>> Usuário logado: " + user.username());
            } catch (Exception ex) {
                error(ex.getMessage());
            }
        });
    }

    private void assignPermissions() {
        TreeItem<FsNode> item = tree.getSelectionModel().getSelectedItem();
        if (item == null || item.getValue().isDirectory()) {
            error("Selecione um arquivo válido para gerenciar permissões.");
            return;
        }
        FsNode file = item.getValue();
        if (!fs.getCurrentUser().equals(file.getOwner())) {
            error("Acesso negado: Apenas o criador (" + file.getOwner().username() + ") pode alterar permissões.");
            return;
        }
        Dialog<PermissionInput> dialog = new Dialog<>();
        dialog.setTitle("Controle de Acessos");
        dialog.setHeaderText("Permissões para o arquivo: " + file.getName());
        ButtonType save = new ButtonType("Salvar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

        ComboBox<User> users = new ComboBox<>();
        users.getItems().addAll(fs.getUsers());
        users.setValue(fs.getCurrentUser());
        
        CheckBox read = new CheckBox("Leitura (r)");
        CheckBox write = new CheckBox("Escrita (w)");
        CheckBox execute = new CheckBox("Execução (x)");
        CheckBox delete = new CheckBox("Excluir (d)");

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(8);
        form.addRow(0, new Label("Usuário:"), users);
        form.addRow(1, read);
        form.addRow(2, write);
        form.addRow(3, execute);
        form.addRow(4, delete);
        dialog.getDialogPane().setContent(form);

        Runnable load = () -> {
            User selected = users.getValue();
            java.util.Set<Permission> granted = selected == null ? java.util.Set.of() : file.getPermissions().getOrDefault(selected.username(), EnumSet.noneOf(Permission.class));
            read.setSelected(granted.contains(Permission.READ));
            write.setSelected(granted.contains(Permission.WRITE));
            execute.setSelected(granted.contains(Permission.EXECUTE));
            delete.setSelected(granted.contains(Permission.DELETE));
        };
        users.valueProperty().addListener((obs, old, value) -> load.run());
        load.run();

        dialog.setResultConverter(button -> {
            if (button == save) {
                EnumSet<Permission> granted = EnumSet.noneOf(Permission.class);
                if (read.isSelected()) granted.add(Permission.READ);
                if (write.isSelected()) granted.add(Permission.WRITE);
                if (execute.isSelected()) granted.add(Permission.EXECUTE);
                if (delete.isSelected()) granted.add(Permission.DELETE);
                return new PermissionInput(users.getValue(), granted);
            }
            return null;
        });
        dialog.showAndWait().ifPresent(input -> {
            try {
                fs.assignPermissions(file, input.user, input.permissions);
                showDetails(file);
                status.setText(">>> Permissões atualizadas para o usuário: " + input.user.username());
            } catch (Exception ex) {
                error(ex.getMessage());
            }
        });
    }

    private void showDetails(FsNode n) {
        if (n == null) return;
        StringBuilder s = new StringBuilder();
        s.append("[NOME]: ").append(n.getName()).append('\n')
         .append("[TIPO]: ").append(n.isDirectory() ? "Diretório" : "Arquivo").append('\n')
         .append("[PATH]: ").append(fs.pathOf(n)).append('\n');
        
        if (!n.isDirectory()) {
            s.append("[OWNER]: ").append(n.getOwner().username()).append('\n')
             .append("[ESTRATÉGIA]: ").append(n.getAllocationStrategy()).append('\n')
             .append("[PERMISSÕES]: ").append(formatPermissions(n)).append('\n')
             .append("[TAMANHO]: ").append(formatCount(n.getSizeBytes())).append(" bytes (")
                    .append(formatBytes(n.getSizeBytes())).append(")\n")
             .append("[BLOCOS ALOCADOS]: ").append(formatCount(n.getBlockCount())).append(" bloco(s) ")
                    .append(formatBlockRanges(n));
            if (n.getIndexBlock() != null) s.append("\n[BLOCO ÍNDICE]: ").append(n.getIndexBlock());
        } else {
            s.append("[ITENS NA PASTA]: ").append(n.getChildren().size());
        }
        details.setText(s.toString());
    }

    private String formatPermissions(FsNode file) {
        StringBuilder result = new StringBuilder();
        file.getPermissions().forEach((user, granted) -> {
            if (result.length() > 0) result.append(", ");
            result.append(user).append(" [");
            for (Permission permission : Permission.values()) {
                result.append(granted.contains(permission) ? permission.getSymbol() : "-");
            }
            result.append("]");
        });
        return result.toString();
    }

    private void error(String message) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle("Erro no Kernel");
        a.setHeaderText("Falha na Operação");
        a.setContentText(message == null ? "Erro desconhecido." : message);
        a.showAndWait();
    }

    private record FileInput(String name, long size) {}
    private record PermissionInput(User user, java.util.Set<Permission> permissions) {}
}

/*package com.minifs.controller;

import com.minifs.model.FsNode;
import com.minifs.model.AllocationStrategy;
import com.minifs.model.Permission;
import com.minifs.model.User;
import com.minifs.service.VirtualFileSystem;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import java.util.HashMap;
import java.util.EnumSet;
import java.util.Map;

public class FileSystemController {
    private final VirtualFileSystem fs = new VirtualFileSystem(64, 1024);
    private final TreeView<FsNode> tree = new TreeView<>();
    private final GridPane diskGrid = new GridPane();
    private final Label status = new Label("Pronto. O disco virtual começa vazio.");
    private final Label summary = new Label();
    private final TextArea details = new TextArea();
    private final Map<Integer, Label> blockCells = new HashMap<>();
    private final ComboBox<AllocationStrategy> allocationStrategy = new ComboBox<>();
    private AllocationStrategy selectedAllocationStrategy = AllocationStrategy.LINKED;

    public Parent getMainView() {
        BorderPane root = new BorderPane(); root.setPadding(new Insets(18)); root.setStyle("-fx-background-color: #f4f6fa;");
        VBox header = new VBox(5); Label title=new Label("Mini Sistema de Arquivos"); title.setFont(Font.font("System",26)); title.setStyle("-fx-font-weight: bold; -fx-text-fill: #172554;");
        Label subtitle=new Label("Simulação de diretórios, alocação de arquivos e bitmap de blocos"); subtitle.setStyle("-fx-text-fill: #526079;"); header.getChildren().addAll(title,subtitle); root.setTop(header);
        HBox main=new HBox(16); main.setPadding(new Insets(18,0,12,0));
        VBox left=new VBox(10); left.setPadding(new Insets(14)); left.setPrefWidth(330); left.setStyle(panelStyle());
        Label treeTitle=new Label("Estrutura de diretórios"); treeTitle.setFont(Font.font(16)); tree.setShowRoot(true); tree.setRoot(makeTree(fs.getRoot())); tree.getRoot().setExpanded(true); VBox.setVgrow(tree,Priority.ALWAYS);
        Button user=new Button("Definir usuário atual"); Button folder=new Button("+ Nova pasta"); Button file=new Button("+ Novo arquivo"); Button permissions=new Button("Atribuir permissões"); Button delete=new Button("Excluir selecionado"); Button defragment=new Button("Desfragmentar blocos");
        allocationStrategy.getItems().addAll(AllocationStrategy.values()); allocationStrategy.setValue(AllocationStrategy.LINKED); allocationStrategy.setMaxWidth(Double.MAX_VALUE);
        allocationStrategy.setOnAction(e -> {
            changeAllocationStrategy();
            updateDefragmentationVisibility(defragment);
        });
        user.setMaxWidth(Double.MAX_VALUE); folder.setMaxWidth(Double.MAX_VALUE); file.setMaxWidth(Double.MAX_VALUE); permissions.setMaxWidth(Double.MAX_VALUE); delete.setMaxWidth(Double.MAX_VALUE); defragment.setMaxWidth(Double.MAX_VALUE);
        user.setOnAction(e->setCurrentUser());
        folder.setOnAction(e->createDirectory()); file.setOnAction(e->createFile()); delete.setOnAction(e->deleteSelected()); defragment.setOnAction(e->defragment());
        permissions.setOnAction(e->assignPermissions());
        left.getChildren().addAll(treeTitle,tree,new Label("Estratégia para novos arquivos:"),allocationStrategy,user,folder,file,permissions,delete,defragment);
        VBox right=new VBox(14); right.setPadding(new Insets(14)); right.setStyle(panelStyle()); HBox.setHgrow(right,Priority.ALWAYS);
        Label diskTitle=new Label("Disco virtual — 64 blocos de 1 KiB"); diskTitle.setFont(Font.font(16));
        summary.setStyle("-fx-text-fill: #334155; -fx-font-size: 13px;");
        diskGrid.setHgap(7); diskGrid.setVgap(7); diskGrid.setPadding(new Insets(8,0,8,0));
        for(int i=0;i<fs.getBlockCount();i++){Label cell=new Label(String.format("%02d",i));cell.setAlignment(Pos.CENTER);cell.setMinSize(43,34);cell.setMaxSize(43,34);cell.setStyle(freeStyle());blockCells.put(i,cell);diskGrid.add(cell,i%8,i/8);}
        Label legend=new Label("Livre: cinza   |   Ocupado: azul   |   Arquivo selecionado: verde"); legend.setStyle("-fx-text-fill: #64748b;");
        Label detailTitle=new Label("Detalhes do item selecionado"); detailTitle.setFont(Font.font(15)); details.setEditable(false); details.setWrapText(true); details.setPrefRowCount(5); details.setText("Selecione um item na árvore para ver seu caminho e os blocos usados.");
        VBox.setVgrow(details,Priority.ALWAYS); tree.getSelectionModel().selectedItemProperty().addListener((obs,old,item)->{FsNode selected=item==null?null:item.getValue();showDetails(selected);refreshDisk(selected);});
        right.getChildren().addAll(diskTitle,summary,diskGrid,legend,new Separator(),detailTitle,details);
        main.getChildren().addAll(left,right); root.setCenter(main); status.setPadding(new Insets(8,0,0,0)); status.setStyle("-fx-text-fill: #475569;"); root.setBottom(status);
        refreshDisk(); return root;
    }
    private void updateDefragmentationVisibility(Button defragment) {
        boolean available = allocationStrategy.getValue() != AllocationStrategy.INDEXED;
        defragment.setVisible(available);
        defragment.setManaged(available);
    }
    private String panelStyle(){return "-fx-background-color: white; -fx-background-radius: 12; -fx-border-color: #e2e8f0; -fx-border-radius: 12;";}
    private String freeStyle(){return "-fx-background-color: #e2e8f0; -fx-text-fill: #334155; -fx-background-radius: 5; -fx-font-size: 11px;";}
    private String usedStyle(){return "-fx-background-color: #2563eb; -fx-text-fill: white; -fx-background-radius: 5; -fx-font-size: 11px; -fx-font-weight: bold;";}
    private String selectedFileStyle(){return "-fx-background-color: #16a34a; -fx-text-fill: white; -fx-background-radius: 5; -fx-font-size: 11px; -fx-font-weight: bold;";}
    private TreeItem<FsNode> makeTree(FsNode node){TreeItem<FsNode> item=new TreeItem<>(node);for(FsNode child:node.getChildren())item.getChildren().add(makeTree(child));return item;}
    private FsNode selectedDirectory(){TreeItem<FsNode> item=tree.getSelectionModel().getSelectedItem();if(item==null)return fs.getRoot();FsNode n=item.getValue();if(n.isDirectory())return n;if(n.getParent()!=null)return n.getParent();return fs.getRoot();}
    private void createDirectory(){TextInputDialog d=new TextInputDialog("nova-pasta");d.setTitle("Criar pasta");d.setHeaderText("Nova pasta");d.setContentText("Nome:");d.showAndWait().ifPresent(name->{try{FsNode parent=selectedDirectory();fs.createDirectory(parent,name);refreshTree(parent);status.setText("Pasta criada: "+fs.pathOf(parent)+"/"+name);}catch(Exception ex){error(ex.getMessage());}});}
    private void createFile(){Dialog<FileInput> d=new Dialog<>();d.setTitle("Criar arquivo");d.setHeaderText("Alocar arquivo no disco virtual ("+allocationStrategy.getValue()+")");ButtonType create=new ButtonType("Criar",ButtonBar.ButtonData.OK_DONE);d.getDialogPane().getButtonTypes().addAll(create,ButtonType.CANCEL);
        TextField name=new TextField("documento.txt");TextField size=new TextField("1500");GridPane form=new GridPane();form.setHgap(10);form.setVgap(10);form.addRow(0,new Label("Nome:"),name);form.addRow(1,new Label("Tamanho em bytes:"),size);d.getDialogPane().setContent(form);
        d.setResultConverter(btn->{if(btn==create){try{return new FileInput(name.getText(),Integer.parseInt(size.getText()));}catch(Exception ex){error("Informe um tamanho inteiro válido.");}}return null;});d.showAndWait().ifPresent(input->{try{FsNode parent=selectedDirectory();fs.createFile(parent,input.name,input.size,allocationStrategy.getValue());refreshTree(parent);refreshDisk();status.setText("Arquivo criado com alocação "+allocationStrategy.getValue().toString().toLowerCase()+": "+input.name);}catch(Exception ex){error(ex.getMessage());}});}
    private void changeAllocationStrategy() {
        AllocationStrategy newValue = allocationStrategy.getValue();
        if (newValue == null || newValue == selectedAllocationStrategy) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Trocar a estratégia apagará todas as pastas, arquivos e usuários. Deseja continuar?",
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Trocar estratégia de alocação");
        confirm.setHeaderText("O disco virtual será reiniciado");
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) {
            allocationStrategy.setValue(selectedAllocationStrategy);
            return;
        }
        selectedAllocationStrategy = newValue;
        fs.reset();
        tree.setRoot(makeTree(fs.getRoot()));
        tree.getRoot().setExpanded(true);
        details.setText("Selecione um item na árvore para ver seu caminho e os blocos usados.");
        refreshDisk();
        status.setText("Estratégia alterada para "+newValue+"; disco, arquivos e usuários reiniciados.");
    }
    private void deleteSelected(){TreeItem<FsNode> item=tree.getSelectionModel().getSelectedItem();if(item==null||item.getValue()==fs.getRoot()){error("Selecione um arquivo ou pasta para excluir.");return;}FsNode n=item.getValue();String name=n.getName();FsNode parent=n.getParent();Alert confirm=new Alert(Alert.AlertType.CONFIRMATION,"Excluir '"+name+"' e liberar seus blocos?",ButtonType.YES,ButtonType.NO);confirm.setHeaderText("Confirmar exclusão");confirm.showAndWait().filter(b->b==ButtonType.YES).ifPresent(b->{try{fs.delete(n);refreshTree(parent);refreshDisk();status.setText("Item excluído: "+name+". Blocos liberados.");}catch(Exception ex){error(ex.getMessage());}});}
    private void defragment(){FsNode selected=tree.getSelectionModel().getSelectedItem()==null?null:tree.getSelectionModel().getSelectedItem().getValue();int movedBlocks=fs.defragment();refreshDisk(selected);showDetails(selected);status.setText(movedBlocks==0?"O disco já estava desfragmentado.":"Desfragmentação concluída: "+movedBlocks+" bloco(s) reposicionado(s).");}
    private void refreshTree(FsNode select){TreeItem<FsNode> root=makeTree(fs.getRoot());root.setExpanded(true);expandAll(root);tree.setRoot(root);TreeItem<FsNode> target=findItem(root,select);if(target!=null)tree.getSelectionModel().select(target);refreshDisk();}
    private void expandAll(TreeItem<FsNode> item){item.setExpanded(true);for(TreeItem<FsNode> child:item.getChildren())expandAll(child);}
    private TreeItem<FsNode> findItem(TreeItem<FsNode> item,FsNode node){if(item.getValue()==node)return item;for(TreeItem<FsNode> c:item.getChildren()){TreeItem<FsNode> found=findItem(c,node);if(found!=null)return found;}return null;}
    private void refreshDisk(){refreshDisk(null);}
    private void refreshDisk(FsNode selected){for(int i=0;i<fs.getBlockCount();i++){boolean selectedBlock=selected!=null&&!selected.isDirectory()&&selected.getBlocks().contains(i);blockCells.get(i).setStyle(selectedBlock?selectedFileStyle():(fs.isUsed(i)?usedStyle():freeStyle()));}summary.setText("Usuário: "+fs.getCurrentUser().username()+"    |    Blocos ocupados: "+fs.getUsedBlocks()+" / "+fs.getBlockCount()+"    |    Livres: "+fs.getFreeBlocks()+"    |    Arquivos: "+fs.countFiles(fs.getRoot())+"    |    Diretórios: "+(fs.countDirectories(fs.getRoot())-1));}
    private void setCurrentUser(){TextInputDialog dialog=new TextInputDialog(fs.getCurrentUser().username());dialog.setTitle("Usuário atual");dialog.setHeaderText("Informe somente o nome do usuário");dialog.setContentText("Usuário:");dialog.showAndWait().ifPresent(name->{try{fs.setCurrentUser(name);refreshDisk();status.setText("Usuário atual: "+fs.getCurrentUser().username());}catch(Exception ex){error(ex.getMessage());}});}
    private void assignPermissions(){TreeItem<FsNode> item=tree.getSelectionModel().getSelectedItem();if(item==null||item.getValue().isDirectory()){error("Selecione um arquivo para atribuir permissões.");return;}FsNode file=item.getValue();if(!fs.getCurrentUser().equals(file.getOwner())){error("Somente o criador do arquivo ("+file.getOwner().username()+") pode alterar suas permissões.");return;}Dialog<PermissionInput> dialog=new Dialog<>();dialog.setTitle("Permissões do arquivo");dialog.setHeaderText("Arquivo: "+file.getName());ButtonType save=new ButtonType("Salvar",ButtonBar.ButtonData.OK_DONE);dialog.getDialogPane().getButtonTypes().addAll(save,ButtonType.CANCEL);
        ComboBox<User> users=new ComboBox<>();users.getItems().addAll(fs.getUsers());users.setValue(fs.getCurrentUser());CheckBox read=new CheckBox("Leitura (r)");CheckBox write=new CheckBox("Escrita (w)");CheckBox execute=new CheckBox("Execução (x)");CheckBox delete=new CheckBox("Excluir (d)");GridPane form=new GridPane();form.setHgap(10);form.setVgap(8);form.addRow(0,new Label("Usuário:"),users);form.addRow(1,read);form.addRow(2,write);form.addRow(3,execute);form.addRow(4,delete);dialog.getDialogPane().setContent(form);
        Runnable load=()->{User selected=users.getValue();java.util.Set<Permission> granted=selected==null?java.util.Set.of():file.getPermissions().getOrDefault(selected.username(),EnumSet.noneOf(Permission.class));read.setSelected(granted.contains(Permission.READ));write.setSelected(granted.contains(Permission.WRITE));execute.setSelected(granted.contains(Permission.EXECUTE));delete.setSelected(granted.contains(Permission.DELETE));};users.valueProperty().addListener((obs,old,value)->load.run());load.run();
        dialog.setResultConverter(button->{if(button==save){EnumSet<Permission> granted=EnumSet.noneOf(Permission.class);if(read.isSelected())granted.add(Permission.READ);if(write.isSelected())granted.add(Permission.WRITE);if(execute.isSelected())granted.add(Permission.EXECUTE);if(delete.isSelected())granted.add(Permission.DELETE);return new PermissionInput(users.getValue(),granted);}return null;});dialog.showAndWait().ifPresent(input->{try{fs.assignPermissions(file,input.user,input.permissions);showDetails(file);status.setText("Permissões atualizadas para "+input.user.username()+".");}catch(Exception ex){error(ex.getMessage());}});}

    private void showDetails(FsNode n){
        if(n==null)return;
        StringBuilder s=new StringBuilder();
        s.append("Nome: ").append(n.getName()).append('\n').append("Tipo: ").append(n.isDirectory()?"Diretório":"Arquivo").append('\n').append("Caminho: ").append(fs.pathOf(n)).append('\n');
        if(!n.isDirectory()){
            if(n.getAllocationStrategy()==AllocationStrategy.CONTIGUOUS){
                s.append("User criador: ").append(n.getOwner().username()).append('\n').append("Alocação: ")
                .append(n.getAllocationStrategy()).append('\n').append("Permissões: ").append(formatPermissions(n))
                .append('\n').append("Tamanho: ").append(n.getSizeBytes()).append(" bytes\n")
                .append("Blocos de dados: ").append(n.getBlocks().size()).append("\nBlocos alocados: [").append(n.getBlocks().get(0) + ",").append(n.getBlocks().size()+"]");
            }
            else{
                s.append("User criador: ").append(n.getOwner().username()).append('\n').append("Alocação: ")
                .append(n.getAllocationStrategy()).append('\n').append("Permissões: ").append(formatPermissions(n))
                .append('\n').append("Tamanho: ").append(n.getSizeBytes()).append(" bytes\n")
                .append("Blocos de dados: ").append(n.getBlocks().size()).append("\nBlocos alocados: ").append(n.getBlocks());
            }
            if(n.getIndexBlock()!=null)s.append("\nBloco índice: ").append(n.getIndexBlock());
        }
        else{s.append("Itens nesta pasta: ").append(n.getChildren().size());}details.setText(s.toString());
    }


    
    private String formatPermissions(FsNode file){StringBuilder result=new StringBuilder();file.getPermissions().forEach((user,granted)->{if(result.length()>0)result.append(", ");result.append(user).append(" (");for(Permission permission:Permission.values())result.append(granted.contains(permission)?permission.getSymbol():"-");result.append(")");});return result.toString();}
    private void error(String message){Alert a=new Alert(Alert.AlertType.ERROR);a.setTitle("Não foi possível concluir");a.setHeaderText("Operação não realizada");a.setContentText(message==null?"Erro inesperado.":message);a.showAndWait();}
    private record FileInput(String name,int size){}
    private record PermissionInput(User user,java.util.Set<Permission> permissions){}
}*/
