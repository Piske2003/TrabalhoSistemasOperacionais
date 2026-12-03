package com.minifs.cenarios;

import com.minifs.model.AllocationStrategy;
import com.minifs.model.FsNode;
import com.minifs.service.VirtualFileSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Roteiros de demonstração, um por estratégia de alocação. Cada passo executa operações
 * reais do {@link VirtualFileSystem} e guarda uma fotografia do disco ao final, para ser
 * exibida tanto no terminal quanto na janela.
 */
public final class Cenarios {
    public static final int BLOCOS = 16;
    public static final int TAMANHO_BLOCO = 1024;

    public enum TipoMensagem { INFO, RESULTADO, NOTA, ERRO }

    public record Mensagem(TipoMensagem tipo, String texto) { }

    public record Celula(int bloco, Character letra, boolean indice) {
        public boolean livre() { return letra == null; }
    }

    public record ArquivoInfo(char letra, String nome, int tamanho, AllocationStrategy estrategia,
                              List<Integer> blocos, Integer indice, int folga, String estrutura) { }

    public record Disco(List<Celula> celulas, List<ArquivoInfo> arquivos, int livres) { }

    public record Passo(int numero, String titulo, List<Mensagem> mensagens, Disco disco) { }

    public record Cenario(String id, String nome, String titulo, AllocationStrategy estrategia,
                          List<String> descricao, List<Passo> passos) { }

    private Cenarios() { }

    public static List<Cenario> todos() { return List.of(contigua(), indexada(), encadeada()); }

    /** Busca pelo identificador (contigua, indexada ou encadeada); retorna null se não existir. */
    public static Cenario porId(String id) {
        return todos().stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
    }

    // ------------------------------------------------------------------ roteiros

    public static Cenario contigua() {
        AllocationStrategy s = AllocationStrategy.CONTIGUOUS;
        Roteiro r = new Roteiro();

        r.passo("Cria a.bin (2048 B), b.bin (3000 B) e c.bin (1024 B)");
        r.criar("a.bin", 2048, s); r.criar("b.bin", 3000, s); r.criar("c.bin", 1024, s);

        r.passo("Exclui a.bin, abrindo um buraco no início do disco");
        r.excluir("a.bin");

        r.passo("Altera b.bin para 2500 B (continua precisando de 3 blocos)");
        r.redimensionar("b.bin", 2500);

        r.passo("Reduz b.bin para 1500 B (3 -> 2 blocos)");
        r.redimensionar("b.bin", 1500);

        r.passo("Aumenta b.bin para 3000 B (2 -> 3 blocos); o bloco seguinte está livre");
        r.redimensionar("b.bin", 3000);

        r.passo("Aumenta b.bin para 4000 B (3 -> 4 blocos); o bloco seguinte pertence a c.bin");
        r.redimensionar("b.bin", 4000);

        r.passo("Cria d.bin (8192 B = 8 blocos)");
        r.criar("d.bin", 8192, s);

        r.passo("Tenta criar e.bin (3072 B = 3 blocos): há 3 blocos livres, mas não vizinhos");
        r.criar("e.bin", 3072, s);
        r.nota("Fragmentação externa: o espaço livre existe, porém espalhado.");

        r.passo("Desfragmenta o disco");
        r.desfragmentar();

        r.passo("Cria e.bin novamente (3072 B)");
        r.criar("e.bin", 3072, s);

        return r.concluir("contigua", "Contígua", "CENÁRIO 1: ALOCAÇÃO CONTÍGUA", s, List.of(
                "Cada arquivo ocupa uma sequência de blocos vizinhos. Basta guardar o bloco inicial",
                "e a quantidade de blocos, mas é preciso achar um trecho livre grande o suficiente."));
    }

    public static Cenario indexada() {
        AllocationStrategy s = AllocationStrategy.INDEXED;
        Roteiro r = new Roteiro();

        r.passo("Cria a.bin (2048 B), b.bin (1024 B) e c.bin (2048 B)");
        r.criar("a.bin", 2048, s); r.criar("b.bin", 1024, s); r.criar("c.bin", 2048, s);

        r.passo("Exclui a.bin, liberando o índice e os dados dele");
        r.excluir("a.bin");

        r.passo("Aumenta b.bin para 3000 B (1 -> 3 blocos de dados)");
        r.redimensionar("b.bin", 3000);
        r.nota("Os novos blocos vêm de qualquer lugar livre; o índice aponta para cada um.");

        r.passo("Altera b.bin para 2100 B (continua precisando de 3 blocos)");
        r.redimensionar("b.bin", 2100);

        r.passo("Reduz c.bin para 1000 B (2 -> 1 bloco de dados)");
        r.redimensionar("c.bin", 1000);

        r.passo("Cria d.bin (5000 B = 5 blocos de dados + 1 de índice)");
        r.criar("d.bin", 5000, s);

        r.passo("Desfragmenta o disco");
        r.desfragmentar();
        r.nota("Arquivos indexados não são movidos: o índice já localiza cada bloco.");

        return r.concluir("indexada", "Indexada", "CENÁRIO 2: ALOCAÇÃO INDEXADA", s, List.of(
                "Cada arquivo tem um bloco de índice (marcado com *) que lista seus blocos de dados.",
                "Os dados podem ficar em qualquer posição do disco, então nada precisa ser realocado."));
    }

    public static Cenario encadeada() {
        AllocationStrategy s = AllocationStrategy.LINKED;
        Roteiro r = new Roteiro();

        r.passo("Cria a.bin (2048 B), b.bin (2048 B) e c.bin (1024 B)");
        r.criar("a.bin", 2048, s); r.criar("b.bin", 2048, s); r.criar("c.bin", 1024, s);

        r.passo("Exclui b.bin, abrindo um buraco entre a.bin e c.bin");
        r.excluir("b.bin");

        r.passo("Cria d.bin (4096 B = 4 blocos)");
        r.criar("d.bin", 4096, s);
        r.nota("d.bin aproveita o buraco e continua depois de c.bin: a cadeia pula blocos ocupados.");

        r.passo("Altera a.bin para 1500 B (continua precisando de 2 blocos)");
        r.redimensionar("a.bin", 1500);

        r.passo("Aumenta a.bin para 3000 B (2 -> 3 blocos)");
        r.redimensionar("a.bin", 3000);
        r.nota("Os blocos atuais ficam onde estão; o último bloco passa a apontar para um bloco livre distante.");

        r.passo("Reduz d.bin para 1500 B (4 -> 2 blocos)");
        r.redimensionar("d.bin", 1500);

        r.passo("Desfragmenta o disco");
        r.desfragmentar();
        r.nota("Depois da desfragmentação, cada cadeia fica em blocos consecutivos.");

        return r.concluir("encadeada", "Encadeada", "CENÁRIO 3: ALOCAÇÃO ENCADEADA", s, List.of(
                "Cada bloco aponta para o próximo, formando uma cadeia. Os blocos podem ficar",
                "espalhados, mas a leitura precisa seguir a cadeia do início ao fim."));
    }

    // ------------------------------------------------------------------ gravação dos passos

    /** Executa as operações no sistema de arquivos e registra mensagens e fotografias por passo. */
    private static final class Roteiro {
        private final VirtualFileSystem fs = new VirtualFileSystem(BLOCOS, TAMANHO_BLOCO);
        private final List<FsNode> arquivos = new ArrayList<>();
        private final Map<FsNode, Character> letras = new HashMap<>();
        private final List<Passo> passos = new ArrayList<>();
        private String tituloAtual;
        private List<Mensagem> mensagensAtuais;

        Roteiro() {
            passo("Disco vazio");
            info(BLOCOS + " blocos livres de " + TAMANHO_BLOCO + " B.");
        }

        void passo(String titulo) {
            fecharPasso();
            tituloAtual = titulo;
            mensagensAtuais = new ArrayList<>();
        }

        Cenario concluir(String id, String nome, String titulo, AllocationStrategy estrategia, List<String> descricao) {
            fecharPasso();
            return new Cenario(id, nome, titulo, estrategia, descricao, List.copyOf(passos));
        }

        private void fecharPasso() {
            if (tituloAtual == null) return;
            passos.add(new Passo(passos.size(), tituloAtual, List.copyOf(mensagensAtuais), fotografar()));
            tituloAtual = null;
        }

        void info(String texto) { mensagensAtuais.add(new Mensagem(TipoMensagem.INFO, texto)); }
        void nota(String texto) { mensagensAtuais.add(new Mensagem(TipoMensagem.NOTA, texto)); }
        void resultado(String texto) { mensagensAtuais.add(new Mensagem(TipoMensagem.RESULTADO, texto)); }
        void erro(String texto) { mensagensAtuais.add(new Mensagem(TipoMensagem.ERRO, texto)); }

        void criar(String nome, int bytes, AllocationStrategy estrategia) {
            try {
                FsNode arquivo = fs.createFile(fs.getRoot(), nome, bytes, estrategia);
                arquivos.add(arquivo);
                letras.put(arquivo, Character.toUpperCase(nome.charAt(0)));
                info(nome + " criado em " + descreverBlocos(arquivo) + ".");
            } catch (IllegalArgumentException | IllegalStateException e) {
                erro("Operação recusada ao criar " + nome + ": " + e.getMessage());
            }
        }

        void excluir(String nome) {
            FsNode arquivo = buscar(nome);
            String blocos = descreverBlocos(arquivo);
            fs.delete(arquivo);
            arquivos.remove(arquivo);
            info(nome + " excluído; liberados " + blocos + ".");
        }

        void redimensionar(String nome, int bytes) {
            FsNode arquivo = buscar(nome);
            long tamanhoAntes = arquivo.getSizeBytes();
            List<Integer> antes = List.copyOf(arquivo.getBlocks());
            Integer indiceAntes = arquivo.getIndexBlock();
            try {
                fs.resizeFile(arquivo, bytes);
            } catch (IllegalArgumentException | IllegalStateException e) {
                erro("Operação recusada: " + e.getMessage());
                return;
            }
            List<Integer> depois = List.copyOf(arquivo.getBlocks());
            info(nome + ": " + tamanhoAntes + " B -> " + bytes + " B");
            info("Blocos antes: " + antes + "   depois: " + depois);
            if (indiceAntes != null) {
                info("Bloco de índice: " + indiceAntes
                        + (indiceAntes.equals(arquivo.getIndexBlock()) ? " (não mudou)" : " -> " + arquivo.getIndexBlock()));
            }
            resultado(compararBlocos(antes, depois));
        }

        void desfragmentar() {
            Map<FsNode, List<Integer>> antes = new HashMap<>();
            for (FsNode arquivo : arquivos) antes.put(arquivo, List.copyOf(arquivo.getBlocks()));
            int movidos = fs.defragment();
            resultado("Blocos movidos: " + movidos);
            for (FsNode arquivo : arquivos) {
                if (!antes.get(arquivo).equals(arquivo.getBlocks())) {
                    info(arquivo.getName() + ": " + antes.get(arquivo) + " -> " + arquivo.getBlocks());
                }
            }
        }

        private FsNode buscar(String nome) {
            return arquivos.stream().filter(a -> a.getName().equals(nome)).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Arquivo do cenário não encontrado: " + nome));
        }

        private String descreverBlocos(FsNode arquivo) {
            String dados = "blocos " + arquivo.getBlocks();
            return arquivo.getIndexBlock() == null ? dados : "índice " + arquivo.getIndexBlock() + " + " + dados;
        }

        private Disco fotografar() {
            Celula[] celulas = new Celula[BLOCOS];
            for (int i = 0; i < BLOCOS; i++) celulas[i] = new Celula(i, null, false);
            List<ArquivoInfo> infos = new ArrayList<>();
            for (FsNode arquivo : arquivos) {
                char letra = letras.get(arquivo);
                for (int bloco : arquivo.getBlocks()) celulas[bloco] = new Celula(bloco, letra, false);
                if (arquivo.getIndexBlock() != null) {
                    celulas[arquivo.getIndexBlock()] = new Celula(arquivo.getIndexBlock(), letra, true);
                }
                infos.add(descrever(arquivo, letra));
            }
            return new Disco(List.of(celulas), List.copyOf(infos), fs.getFreeBlocks());
        }

        private static ArquivoInfo descrever(FsNode arquivo, char letra) {
            List<Integer> blocos = List.copyOf(arquivo.getBlocks());
            int folga = blocos.isEmpty() ? 0 : (int) (blocos.size() * (long) TAMANHO_BLOCO - arquivo.getSizeBytes());
            String estrutura = switch (arquivo.getAllocationStrategy()) {
                case CONTIGUOUS -> blocos.isEmpty() ? "sem blocos"
                        : "início " + blocos.get(0) + ", " + blocos.size() + " bloco(s)";
                case INDEXED -> "índice " + arquivo.getIndexBlock() + " -> " + blocos;
                case LINKED -> blocos.isEmpty() ? "cadeia vazia"
                        : "cadeia " + blocos.stream().map(String::valueOf).collect(Collectors.joining(" -> ")) + " -> fim";
            };
            return new ArquivoInfo(letra, arquivo.getName(), Math.toIntExact(arquivo.getSizeBytes()), arquivo.getAllocationStrategy(),
                    blocos, arquivo.getIndexBlock(), folga, estrutura);
        }
    }

    static String compararBlocos(List<Integer> antes, List<Integer> depois) {
        if (antes.equals(depois)) return "permaneceu exatamente nos mesmos blocos.";
        if (depois.size() < antes.size() && antes.subList(0, depois.size()).equals(depois)) {
            return "manteve os blocos iniciais e liberou os finais.";
        }
        if (depois.size() > antes.size() && depois.subList(0, antes.size()).equals(antes)) {
            return "manteve os blocos atuais e acrescentou novos.";
        }
        return "o arquivo foi realocado para outros blocos.";
    }
}
