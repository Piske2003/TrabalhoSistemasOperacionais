package com.minifs;

import com.minifs.model.AllocationStrategy;
import com.minifs.model.FsNode;
import com.minifs.service.VirtualFileSystem;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import java.util.stream.Collectors;

/**
 * Cenários de demonstração no terminal, um para cada estratégia de alocação.
 * Cada passo executa operações reais do {@link VirtualFileSystem} e imprime o mapa do disco.
 */
public final class CenariosAlocacao {
    private static final int BLOCOS = 16;
    private static final int TAMANHO_BLOCO = 1024;

    private final PrintStream out;
    private final List<FsNode> arquivos = new ArrayList<>();
    private final Map<FsNode, Character> letras = new HashMap<>();
    private VirtualFileSystem fs;
    private int passo;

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
            String opcao = in.nextLine().trim();
            switch (opcao) {
                case "1" -> cenarios.executar("contigua");
                case "2" -> cenarios.executar("indexada");
                case "3" -> cenarios.executar("encadeada");
                case "4" -> cenarios.executar("todos");
                case "0" -> { return; }
                default -> out.println("Opção inválida.");
            }
        }
    }

    /** Executa o cenário pelo nome; retorna false se o nome não for reconhecido. */
    public boolean executar(String nome) {
        switch (nome.toLowerCase(Locale.ROOT).replace("í", "i")) {
            case "contigua" -> cenarioContigua();
            case "indexada" -> cenarioIndexada();
            case "encadeada" -> cenarioEncadeada();
            case "todos" -> { cenarioContigua(); cenarioIndexada(); cenarioEncadeada(); }
            default -> { return false; }
        }
        return true;
    }

    // ------------------------------------------------------------------ cenários

    public void cenarioContigua() {
        AllocationStrategy s = AllocationStrategy.CONTIGUOUS;
        iniciar("CENÁRIO 1: ALOCAÇÃO CONTÍGUA",
                "Cada arquivo ocupa uma sequência de blocos vizinhos. Basta guardar o bloco inicial",
                "e a quantidade de blocos, mas é preciso achar um trecho livre grande o suficiente.");

        passo("Cria a.bin (2048 B), b.bin (3000 B) e c.bin (1024 B)");
        criar("a.bin", 2048, s); criar("b.bin", 3000, s); criar("c.bin", 1024, s);
        mostrarDisco();

        passo("Exclui a.bin, abrindo um buraco no início do disco");
        excluir("a.bin");
        mostrarDisco();

        passo("Altera b.bin para 2500 B (continua precisando de 3 blocos)");
        redimensionar("b.bin", 2500);

        passo("Reduz b.bin para 1500 B (3 -> 2 blocos)");
        redimensionar("b.bin", 1500);

        passo("Aumenta b.bin para 3000 B (2 -> 3 blocos); o bloco seguinte está livre");
        redimensionar("b.bin", 3000);

        passo("Aumenta b.bin para 4000 B (3 -> 4 blocos); o bloco seguinte pertence a c.bin");
        redimensionar("b.bin", 4000);

        passo("Cria d.bin (8192 B = 8 blocos)");
        criar("d.bin", 8192, s);
        mostrarDisco();

        passo("Tenta criar e.bin (3072 B = 3 blocos): há 3 blocos livres, mas não vizinhos");
        criar("e.bin", 3072, s);
        nota("Fragmentação externa: o espaço livre existe, porém espalhado.");

        passo("Desfragmenta o disco");
        desfragmentar();

        passo("Cria e.bin novamente (3072 B)");
        criar("e.bin", 3072, s);
        mostrarDisco();
    }

    public void cenarioIndexada() {
        AllocationStrategy s = AllocationStrategy.INDEXED;
        iniciar("CENÁRIO 2: ALOCAÇÃO INDEXADA",
                "Cada arquivo tem um bloco de índice (marcado com *) que lista seus blocos de dados.",
                "Os dados podem ficar em qualquer posição do disco, então nada precisa ser realocado.");

        passo("Cria a.bin (2048 B), b.bin (1024 B) e c.bin (2048 B)");
        criar("a.bin", 2048, s); criar("b.bin", 1024, s); criar("c.bin", 2048, s);
        mostrarDisco();

        passo("Exclui a.bin, liberando o índice e os dados dele");
        excluir("a.bin");
        mostrarDisco();

        passo("Aumenta b.bin para 3000 B (1 -> 3 blocos de dados)");
        redimensionar("b.bin", 3000);
        nota("Os novos blocos vêm de qualquer lugar livre; o índice aponta para cada um.");

        passo("Altera b.bin para 2100 B (continua precisando de 3 blocos)");
        redimensionar("b.bin", 2100);

        passo("Reduz c.bin para 1000 B (2 -> 1 bloco de dados)");
        redimensionar("c.bin", 1000);

        passo("Cria d.bin (5000 B = 5 blocos de dados + 1 de índice)");
        criar("d.bin", 5000, s);
        mostrarDisco();

        passo("Desfragmenta o disco");
        desfragmentar();
        nota("Arquivos indexados não são movidos: o índice já localiza cada bloco.");
    }

    public void cenarioEncadeada() {
        AllocationStrategy s = AllocationStrategy.LINKED;
        iniciar("CENÁRIO 3: ALOCAÇÃO ENCADEADA",
                "Cada bloco aponta para o próximo, formando uma cadeia. Os blocos podem ficar",
                "espalhados, mas a leitura precisa seguir a cadeia do início ao fim.");

        passo("Cria a.bin (2048 B), b.bin (2048 B) e c.bin (1024 B)");
        criar("a.bin", 2048, s); criar("b.bin", 2048, s); criar("c.bin", 1024, s);
        mostrarDisco();

        passo("Exclui b.bin, abrindo um buraco entre a.bin e c.bin");
        excluir("b.bin");
        mostrarDisco();

        passo("Cria d.bin (4096 B = 4 blocos)");
        criar("d.bin", 4096, s);
        mostrarDisco();
        nota("d.bin aproveita o buraco e continua depois de c.bin: a cadeia pula blocos ocupados.");

        passo("Altera a.bin para 1500 B (continua precisando de 2 blocos)");
        redimensionar("a.bin", 1500);

        passo("Aumenta a.bin para 3000 B (2 -> 3 blocos)");
        redimensionar("a.bin", 3000);

        passo("Reduz d.bin para 1500 B (4 -> 2 blocos)");
        redimensionar("d.bin", 1500);

        passo("Desfragmenta o disco");
        desfragmentar();
        nota("Depois da desfragmentação, cada cadeia fica em blocos consecutivos.");
    }

    // ------------------------------------------------------------------ operações

    private void iniciar(String titulo, String... descricao) {
        fs = new VirtualFileSystem(BLOCOS, TAMANHO_BLOCO);
        arquivos.clear();
        letras.clear();
        passo = 0;
        out.println();
        out.println("=".repeat(78));
        out.println(" " + titulo);
        out.println("=".repeat(78));
        for (String linha : descricao) out.println(" " + linha);
        out.println(" Disco: " + BLOCOS + " blocos de " + TAMANHO_BLOCO + " B.");
    }

    private void passo(String descricao) {
        out.println();
        out.println("-- Passo " + (++passo) + ": " + descricao);
    }

    private void nota(String texto) { out.println("   >> " + texto); }

    private void criar(String nome, int bytes, AllocationStrategy estrategia) {
        try {
            FsNode arquivo = fs.createFile(fs.getRoot(), nome, bytes, estrategia);
            arquivos.add(arquivo);
            letras.put(arquivo, Character.toUpperCase(nome.charAt(0)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            out.println("   Operação recusada ao criar " + nome + ": " + e.getMessage());
        }
    }

    private void excluir(String nome) {
        FsNode arquivo = buscar(nome);
        fs.delete(arquivo);
        arquivos.remove(arquivo);
    }

    private void redimensionar(String nome, int bytes) {
        FsNode arquivo = buscar(nome);
        int tamanhoAntes = arquivo.getSizeBytes();
        List<Integer> antes = List.copyOf(arquivo.getBlocks());
        Integer indiceAntes = arquivo.getIndexBlock();
        try {
            fs.resizeFile(arquivo, bytes);
        } catch (IllegalArgumentException | IllegalStateException e) {
            out.println("   Operação recusada: " + e.getMessage());
            return;
        }
        List<Integer> depois = arquivo.getBlocks();
        out.println("   " + nome + ": " + tamanhoAntes + " B -> " + bytes + " B");
        out.println("   Blocos antes: " + antes + "   depois: " + depois);
        if (indiceAntes != null) {
            out.println("   Bloco de índice: " + indiceAntes
                    + (indiceAntes.equals(arquivo.getIndexBlock()) ? " (não mudou)" : " -> " + arquivo.getIndexBlock()));
        }
        out.println("   Resultado: " + compararBlocos(antes, depois));
        mostrarDisco();
    }

    private void desfragmentar() {
        Map<FsNode, List<Integer>> antes = new HashMap<>();
        for (FsNode arquivo : arquivos) antes.put(arquivo, List.copyOf(arquivo.getBlocks()));
        int movidos = fs.defragment();
        out.println("   Blocos movidos: " + movidos);
        for (FsNode arquivo : arquivos) {
            if (!antes.get(arquivo).equals(arquivo.getBlocks())) {
                out.println("   " + arquivo.getName() + ": " + antes.get(arquivo) + " -> " + arquivo.getBlocks());
            }
        }
        mostrarDisco();
    }

    private static String compararBlocos(List<Integer> antes, List<Integer> depois) {
        if (antes.equals(depois)) return "permaneceu exatamente nos mesmos blocos.";
        if (depois.size() < antes.size() && antes.subList(0, depois.size()).equals(depois)) {
            return "manteve os blocos iniciais e liberou os finais.";
        }
        if (depois.size() > antes.size() && depois.subList(0, antes.size()).equals(antes)) {
            return "manteve os blocos atuais e acrescentou novos.";
        }
        return "o arquivo foi realocado para outros blocos.";
    }

    private FsNode buscar(String nome) {
        return arquivos.stream().filter(a -> a.getName().equals(nome)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Arquivo do cenário não encontrado: " + nome));
    }

    // ------------------------------------------------------------------ exibição

    private void mostrarDisco() {
        String[] celulas = new String[BLOCOS];
        for (int i = 0; i < BLOCOS; i++) celulas[i] = "[  ]";
        for (FsNode arquivo : arquivos) {
            char letra = letras.get(arquivo);
            for (int bloco : arquivo.getBlocks()) celulas[bloco] = "[" + letra + " ]";
            if (arquivo.getIndexBlock() != null) celulas[arquivo.getIndexBlock()] = "[" + letra + "*]";
        }
        StringBuilder numeros = new StringBuilder("   Bloco ");
        StringBuilder disco = new StringBuilder("   Disco ");
        for (int i = 0; i < BLOCOS; i++) {
            numeros.append(String.format(" %02d ", i));
            disco.append(celulas[i]);
        }
        out.println();
        out.println(numeros);
        out.println(disco);
        for (FsNode arquivo : arquivos) out.println("     " + descrever(arquivo));
        out.println("     Livres: " + fs.getFreeBlocks() + "/" + BLOCOS
                + (temIndexado() ? "   (* = bloco de índice)" : ""));
    }

    private boolean temIndexado() {
        return arquivos.stream().anyMatch(a -> a.getIndexBlock() != null);
    }

    private String descrever(FsNode arquivo) {
        List<Integer> blocos = arquivo.getBlocks();
        int folga = blocos.isEmpty() ? 0 : blocos.size() * TAMANHO_BLOCO - arquivo.getSizeBytes();
        String estrutura = switch (arquivo.getAllocationStrategy()) {
            case CONTIGUOUS -> blocos.isEmpty() ? "sem blocos"
                    : "início " + blocos.get(0) + ", " + blocos.size() + " bloco(s)";
            case INDEXED -> "índice " + arquivo.getIndexBlock() + " -> " + blocos;
            case LINKED -> blocos.isEmpty() ? "cadeia vazia"
                    : "cadeia " + blocos.stream().map(String::valueOf).collect(Collectors.joining(" -> ")) + " -> fim";
        };
        return String.format("%c = %-6s %5d B   %-34s folga %d B",
                letras.get(arquivo), arquivo.getName(), arquivo.getSizeBytes(), estrutura, folga);
    }
}
