package com.minifs;

import com.minifs.cenarios.Cenarios;
import com.minifs.cenarios.Cenarios.ArquivoInfo;
import com.minifs.cenarios.Cenarios.Celula;
import com.minifs.cenarios.Cenarios.Cenario;
import com.minifs.cenarios.Cenarios.Mensagem;
import com.minifs.cenarios.Cenarios.Passo;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;

import java.util.List;
import java.util.Locale;

/** Janela que apresenta os cenários de alocação passo a passo. */
public class CenariosApp extends Application {
    private static final int COLUNAS = 8;
    private static final String FUNDO = "#0d1117";
    private static final String PAINEL = "#161b22";
    private static final String BORDA = "#30363d";
    private static final String TEXTO = "#c9d1d9";
    private static final String TEXTO_FRACO = "#8b949e";
    private static final String VERDE = "#00ff66";
    private static final String DESTAQUE = "#facc15";
    private static final String[] CORES = {"#3b82f6", "#22c55e", "#f59e0b", "#a855f7", "#ef4444", "#06b6d4"};

    private final List<Cenario> cenarios = Cenarios.todos();
    private Cenario atual;
    private int indice;

    private final Label tituloCenario = rotulo("", 15, true, VERDE);
    private final Label descricaoCenario = rotulo("", 12, false, TEXTO_FRACO);
    private final Label contadorPasso = rotulo("", 11, true, TEXTO_FRACO);
    private final Label tituloPasso = rotulo("", 17, true, "#ffffff");
    private final Label resumoDisco = rotulo("", 12, false, TEXTO);
    private final GridPane disco = new GridPane();
    private final VBox listaArquivos = new VBox(6);
    private final VBox listaMensagens = new VBox(6);
    private final HBox progresso = new HBox(6);
    private final Button anterior = botao("<  ANTERIOR");
    private final Button proximo = botao("PRÓXIMO  >");
    private final Button reiniciar = botao("REINICIAR");

    public static void main(String[] args) { launch(args); }

    @Override public void start(Stage stage) {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: " + FUNDO + ";");

        root.setTop(cabecalho());
        root.setCenter(conteudo());
        root.setBottom(navegacao());

        Scene scene = new Scene(root, 1180, 820);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.RIGHT || e.getCode() == KeyCode.PAGE_DOWN) { irPara(indice + 1); e.consume(); }
            else if (e.getCode() == KeyCode.LEFT || e.getCode() == KeyCode.PAGE_UP) { irPara(indice - 1); e.consume(); }
            else if (e.getCode() == KeyCode.HOME) { irPara(0); e.consume(); }
        });
        stage.setTitle("Mini Sistema de Arquivos - Cenários de Alocação");
        stage.setMinWidth(960);
        stage.setMinHeight(700);
        stage.setScene(scene);
        stage.show();
    }

    // ------------------------------------------------------------------ montagem da tela

    private BorderPane cabecalho() {
        Label titulo = rotulo("CENÁRIOS DE ALOCAÇÃO DE BLOCOS", 20, true, VERDE);
        Label subtitulo = rotulo("Demonstração passo a passo em um disco de " + Cenarios.BLOCOS + " blocos x "
                + Cenarios.TAMANHO_BLOCO + " B. Use os botões ou as setas do teclado.", 12, false, TEXTO_FRACO);
        VBox textos = new VBox(4, titulo, subtitulo);

        ToggleGroup grupo = new ToggleGroup();
        HBox seletor = new HBox(8);
        seletor.setAlignment(Pos.CENTER_RIGHT);
        for (Cenario c : cenarios) {
            ToggleButton b = new ToggleButton(c.nome().toUpperCase(Locale.ROOT));
            b.setToggleGroup(grupo);
            b.setUserData(c);
            b.setFont(Font.font("Consolas", FontWeight.BOLD, 12));
            b.setMinWidth(120);
            b.selectedProperty().addListener((obs, antes, selecionado) -> estiloSeletor(b, selecionado));
            estiloSeletor(b, false);
            seletor.getChildren().add(b);
        }
        grupo.selectedToggleProperty().addListener((obs, antes, novo) -> {
            if (novo == null) { grupo.selectToggle(antes); return; } // sempre há um cenário selecionado
            carregar((Cenario) novo.getUserData());
        });

        BorderPane cabecalho = new BorderPane();
        cabecalho.setCenter(textos);
        cabecalho.setRight(seletor);
        cabecalho.setPadding(new Insets(0, 0, 12, 0));
        BorderPane.setAlignment(seletor, Pos.CENTER_RIGHT);
        grupo.selectToggle(grupo.getToggles().get(0));
        return cabecalho;
    }

    private VBox conteudo() {
        descricaoCenario.setWrapText(true);
        VBox painelCenario = painel(tituloCenario, descricaoCenario);

        disco.setHgap(8);
        disco.setVgap(8);
        for (int i = 0; i < COLUNAS; i++) {
            ColumnConstraints coluna = new ColumnConstraints();
            coluna.setPercentWidth(100.0 / COLUNAS);
            disco.getColumnConstraints().add(coluna);
        }
        Label legenda = rotulo("Borda amarela: bloco que mudou neste passo     * ÍNDICE: bloco de índice da alocação indexada",
                11, false, TEXTO_FRACO);
        tituloPasso.setWrapText(true);
        VBox painelPasso = painel(contadorPasso, tituloPasso, disco, legenda, resumoDisco);

        Label tituloArquivos = rotulo("ARQUIVOS NO DISCO", 13, true, TEXTO);
        VBox painelArquivos = painel(tituloArquivos, listaArquivos);
        HBox.setHgrow(painelArquivos, Priority.ALWAYS);
        painelArquivos.setPrefWidth(1);

        Label tituloMensagens = rotulo("O QUE ACONTECEU NESTE PASSO", 13, true, TEXTO);
        ScrollPane rolagem = new ScrollPane(listaMensagens);
        rolagem.setFitToWidth(true);
        rolagem.setStyle("-fx-background: " + PAINEL + "; -fx-background-color: transparent;");
        VBox.setVgrow(rolagem, Priority.ALWAYS);
        VBox painelMensagens = painel(tituloMensagens, rolagem);
        HBox.setHgrow(painelMensagens, Priority.ALWAYS);
        painelMensagens.setPrefWidth(1);

        HBox inferior = new HBox(12, painelArquivos, painelMensagens);
        VBox.setVgrow(inferior, Priority.ALWAYS);

        return new VBox(12, painelCenario, painelPasso, inferior);
    }

    private BorderPane navegacao() {
        anterior.setOnAction(e -> irPara(indice - 1));
        proximo.setOnAction(e -> irPara(indice + 1));
        reiniciar.setOnAction(e -> irPara(0));
        progresso.setAlignment(Pos.CENTER);

        HBox botoes = new HBox(10, anterior, reiniciar, proximo);
        botoes.setAlignment(Pos.CENTER_RIGHT);

        BorderPane barra = new BorderPane();
        barra.setPadding(new Insets(12, 0, 0, 0));
        barra.setLeft(progresso);
        barra.setRight(botoes);
        BorderPane.setAlignment(progresso, Pos.CENTER_LEFT);
        return barra;
    }

    // ------------------------------------------------------------------ navegação

    private void carregar(Cenario cenario) {
        atual = cenario;
        tituloCenario.setText(cenario.titulo());
        descricaoCenario.setText(String.join(" ", cenario.descricao()));
        progresso.getChildren().clear();
        for (int i = 0; i < cenario.passos().size(); i++) {
            int alvo = i;
            Circle ponto = new Circle(6);
            ponto.setStyle("-fx-cursor: hand;");
            ponto.setOnMouseClicked(e -> irPara(alvo));
            Tooltip.install(ponto, new Tooltip("Passo " + i + ": " + cenario.passos().get(i).titulo()));
            progresso.getChildren().add(ponto);
        }
        indice = -1;
        irPara(0);
    }

    private void irPara(int novo) {
        if (atual == null || novo < 0 || novo >= atual.passos().size() || novo == indice) return;
        indice = novo;
        Passo passo = atual.passos().get(indice);
        Passo anteriorPasso = indice > 0 ? atual.passos().get(indice - 1) : null;
        int ultimo = atual.passos().size() - 1;

        contadorPasso.setText(indice == 0 ? "INÍCIO" : "PASSO " + indice + " DE " + ultimo);
        tituloPasso.setText(passo.titulo());
        resumoDisco.setText("Blocos livres: " + passo.disco().livres() + "/" + Cenarios.BLOCOS
                + "     Ocupados: " + (Cenarios.BLOCOS - passo.disco().livres()));

        desenharDisco(passo, anteriorPasso);
        desenharArquivos(passo);
        desenharMensagens(passo);

        for (int i = 0; i < progresso.getChildren().size(); i++) {
            Circle ponto = (Circle) progresso.getChildren().get(i);
            ponto.setFill(Color.web(i == indice ? VERDE : i < indice ? "#1f6f43" : "#30363d"));
            ponto.setStroke(Color.web(i == indice ? VERDE : BORDA));
        }
        anterior.setDisable(indice == 0);
        reiniciar.setDisable(indice == 0);
        proximo.setDisable(indice == ultimo);
    }

    // ------------------------------------------------------------------ desenho

    private void desenharDisco(Passo passo, Passo anteriorPasso) {
        disco.getChildren().clear();
        for (Celula c : passo.disco().celulas()) {
            boolean mudou = anteriorPasso != null && !anteriorPasso.disco().celulas().get(c.bloco()).equals(c);
            disco.add(celula(c, passo, mudou), c.bloco() % COLUNAS, c.bloco() / COLUNAS);
        }
    }

    private StackPane celula(Celula c, Passo passo, boolean mudou) {
        Label numero = rotulo(String.format("BLOCO #%02d", c.bloco()), 10, true, TEXTO_FRACO);
        VBox textos = new VBox(2);
        textos.setAlignment(Pos.CENTER);
        textos.setPadding(new Insets(6));

        String fundo;
        String borda;
        if (c.livre()) {
            fundo = "#21262d";
            borda = BORDA;
            textos.getChildren().addAll(numero, rotulo("LIVRE", 12, false, "#484f58"));
        } else {
            String cor = cor(c.letra());
            ArquivoInfo arquivo = arquivo(passo, c.letra());
            fundo = c.indice() ? FUNDO : escurecer(cor);
            borda = cor;
            numero.setStyle("-fx-text-fill: #e2e8f0;");
            Label letra = rotulo(c.letra() + (c.indice() ? "*" : ""), 22, true, c.indice() ? cor : "#ffffff");
            Label detalhe = rotulo(c.indice() ? "ÍNDICE" : arquivo == null ? "" : arquivo.nome(), 10, c.indice(),
                    c.indice() ? cor : "#e2e8f0");
            textos.getChildren().addAll(numero, letra, detalhe);
            if (arquivo != null) {
                Tooltip.install(textos, new Tooltip(arquivo.nome() + " - " + arquivo.estrutura()));
            }
        }
        StackPane celula = new StackPane(textos);
        celula.setMinHeight(92);
        celula.setMaxWidth(Double.MAX_VALUE);
        String estiloBorda = mudou
                ? "-fx-border-color: " + DESTAQUE + "; -fx-border-width: 3;"
                : "-fx-border-color: " + borda + "; -fx-border-width: " + (c.indice() ? "2; -fx-border-style: segments(6, 4);" : "1;");
        celula.setStyle("-fx-background-color: " + fundo + "; -fx-background-radius: 6; -fx-border-radius: 6; " + estiloBorda);
        return celula;
    }

    private void desenharArquivos(Passo passo) {
        listaArquivos.getChildren().clear();
        if (passo.disco().arquivos().isEmpty()) {
            listaArquivos.getChildren().add(rotulo("(nenhum arquivo)", 12, false, TEXTO_FRACO));
            return;
        }
        for (ArquivoInfo a : passo.disco().arquivos()) {
            Region amostra = new Region();
            amostra.setMinSize(16, 16);
            amostra.setMaxSize(16, 16);
            amostra.setStyle("-fx-background-color: " + cor(a.letra()) + "; -fx-background-radius: 3;");
            Label nome = rotulo(a.letra() + " = " + a.nome() + "   " + a.tamanho() + " B   (folga " + a.folga() + " B)",
                    12, true, TEXTO);
            Label estrutura = rotulo(a.estrutura(), 12, false, TEXTO_FRACO);
            estrutura.setWrapText(true);
            HBox linha = new HBox(10, amostra, new VBox(2, nome, estrutura));
            linha.setAlignment(Pos.TOP_LEFT);
            listaArquivos.getChildren().add(linha);
        }
    }

    private void desenharMensagens(Passo passo) {
        listaMensagens.getChildren().clear();
        for (Mensagem m : passo.mensagens()) {
            Label linha = switch (m.tipo()) {
                case INFO -> rotulo(m.texto(), 12, false, TEXTO);
                case RESULTADO -> rotulo("RESULTADO: " + m.texto(), 12, true, VERDE);
                case NOTA -> rotulo("NOTA: " + m.texto(), 12, false, "#38bdf8");
                case ERRO -> rotulo("ERRO: " + m.texto(), 12, true, "#f87171");
            };
            linha.setWrapText(true);
            listaMensagens.getChildren().add(linha);
        }
    }

    // ------------------------------------------------------------------ utilitários

    private static ArquivoInfo arquivo(Passo passo, char letra) {
        return passo.disco().arquivos().stream().filter(a -> a.letra() == letra).findFirst().orElse(null);
    }

    private static String cor(char letra) {
        return CORES[Math.floorMod(letra - 'A', CORES.length)];
    }

    private static String escurecer(String hex) {
        Color c = Color.web(hex).deriveColor(0, 1, 0.45, 1);
        return String.format("#%02x%02x%02x", (int) (c.getRed() * 255), (int) (c.getGreen() * 255), (int) (c.getBlue() * 255));
    }

    private static Label rotulo(String texto, int tamanho, boolean negrito, String cor) {
        Label l = new Label(texto);
        l.setFont(Font.font("Consolas", negrito ? FontWeight.BOLD : FontWeight.NORMAL, tamanho));
        l.setStyle("-fx-text-fill: " + cor + ";"); // estilo inline: o tema padrão não sobrescreve
        return l;
    }

    private static VBox painel(javafx.scene.Node... filhos) {
        VBox painel = new VBox(10, filhos);
        painel.setPadding(new Insets(14));
        painel.setStyle("-fx-background-color: " + PAINEL + "; -fx-background-radius: 8; -fx-border-color: " + BORDA
                + "; -fx-border-radius: 8;");
        return painel;
    }

    private static Button botao(String texto) {
        Button b = new Button(texto);
        b.setFont(Font.font("Consolas", FontWeight.BOLD, 12));
        b.setMinWidth(130);
        String normal = "-fx-background-color: #21262d; -fx-text-fill: " + TEXTO + "; -fx-background-radius: 5; "
                + "-fx-border-color: " + BORDA + "; -fx-border-radius: 5; -fx-cursor: hand;";
        String foco = "-fx-background-color: #30363d; -fx-text-fill: " + VERDE + "; -fx-background-radius: 5; "
                + "-fx-border-color: " + VERDE + "; -fx-border-radius: 5; -fx-cursor: hand;";
        b.setStyle(normal);
        b.setOnMouseEntered(e -> b.setStyle(foco));
        b.setOnMouseExited(e -> b.setStyle(normal));
        return b;
    }

    private static void estiloSeletor(ToggleButton b, boolean selecionado) {
        b.setStyle(selecionado
                ? "-fx-background-color: #0f2e1d; -fx-text-fill: " + VERDE + "; -fx-border-color: " + VERDE
                  + "; -fx-border-radius: 5; -fx-background-radius: 5;"
                : "-fx-background-color: #21262d; -fx-text-fill: " + TEXTO + "; -fx-border-color: " + BORDA
                  + "; -fx-border-radius: 5; -fx-background-radius: 5; -fx-cursor: hand;");
    }
}
