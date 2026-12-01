package com.minifs;

import com.minifs.cenarios.Cenarios;
import com.minifs.cenarios.Cenarios.ArquivoInfo;
import com.minifs.cenarios.Cenarios.Cenario;
import com.minifs.cenarios.Cenarios.Celula;
import com.minifs.cenarios.Cenarios.Mensagem;
import com.minifs.cenarios.Cenarios.Passo;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Scanner;

/**
 * Versão de terminal dos cenários de alocação (a janela fica em {@link CenariosApp}).
 * Imprime cada passo de {@link Cenarios} com o mapa do disco.
 */
public final class CenariosAlocacao {
    private final PrintStream out;

    public CenariosAlocacao(PrintStream out) { this.out = out; }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        CenariosAlocacao cenarios = new CenariosAlocacao(out);
        if (args.length > 0) {
            for (String arg : args) {
                if (!cenarios.executar(arg)) out.println("Cenário desconhecido: " + arg + " (use contigua, indexada, encadeada ou todos)");
            }
            return;
        }
        @SuppressWarnings("resource") // System.in não deve ser fechado
        Scanner in = new Scanner(System.in, StandardCharsets.UTF_8);
        while (true) {
            out.println();
            out.println("Escolha um cenário de alocação:");
            out.println("  1 - Contígua");
            out.println("  2 - Indexada");
            out.println("  3 - Encadeada");
            out.println("  4 - Todos");
            out.println("  0 - Sair");
            out.print("Opção: ");
            out.flush();
            if (!in.hasNextLine()) return;
            switch (in.nextLine().trim()) {
                case "1" -> cenarios.executar("contigua");
                case "2" -> cenarios.executar("indexada");
                case "3" -> cenarios.executar("encadeada");
                case "4" -> cenarios.executar("todos");
                case "0" -> { return; }
                default -> out.println("Opção inválida.");
            }
        }
    }

    /** Imprime o cenário pelo nome; retorna false se o nome não for reconhecido. */
    public boolean executar(String nome) {
        String id = nome.toLowerCase(Locale.ROOT).replace("í", "i");
        if (id.equals("todos")) {
            Cenarios.todos().forEach(this::imprimir);
            return true;
        }
        Cenario cenario = Cenarios.porId(id);
        if (cenario == null) return false;
        imprimir(cenario);
        return true;
    }

    private void imprimir(Cenario cenario) {
        out.println();
        out.println("=".repeat(78));
        out.println(" " + cenario.titulo());
        out.println("=".repeat(78));
        for (String linha : cenario.descricao()) out.println(" " + linha);
        out.println(" Disco: " + Cenarios.BLOCOS + " blocos de " + Cenarios.TAMANHO_BLOCO + " B.");
        for (Passo passo : cenario.passos()) {
            out.println();
            out.println("-- Passo " + passo.numero() + ": " + passo.titulo());
            for (Mensagem m : passo.mensagens()) {
                String prefixo = switch (m.tipo()) {
                    case INFO, ERRO -> "   ";
                    case RESULTADO -> "   => ";
                    case NOTA -> "   >> ";
                };
                out.println(prefixo + m.texto());
            }
            imprimirDisco(passo);
        }
    }

    private void imprimirDisco(Passo passo) {
        StringBuilder numeros = new StringBuilder("   Bloco ");
        StringBuilder disco = new StringBuilder("   Disco ");
        for (Celula c : passo.disco().celulas()) {
            numeros.append(String.format(" %02d ", c.bloco()));
            disco.append(c.livre() ? "[  ]" : "[" + c.letra() + (c.indice() ? "*" : " ") + "]");
        }
        out.println();
        out.println(numeros);
        out.println(disco);
        boolean temIndice = false;
        for (ArquivoInfo a : passo.disco().arquivos()) {
            out.println(String.format("     %c = %-6s %5d B   %-34s folga %d B",
                    a.letra(), a.nome(), a.tamanho(), a.estrutura(), a.folga()));
            temIndice |= a.indice() != null;
        }
        out.println("     Livres: " + passo.disco().livres() + "/" + Cenarios.BLOCOS
                + (temIndice ? "   (* = bloco de índice)" : ""));
    }
}
