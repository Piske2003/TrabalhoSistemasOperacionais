package com.minifs;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class CenariosAlocacaoTest {
    private static String executar(String cenario) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        CenariosAlocacao cenarios = new CenariosAlocacao(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        assertTrue(cenarios.executar(cenario));
        return buffer.toString(StandardCharsets.UTF_8);
    }

    @Test void contiguaMostraFragmentacaoExternaEResolveComDesfragmentacao() {
        String saida = executar("contigua");
        assertTrue(saida.contains("Operação recusada ao criar e.bin: Não existe uma sequência contígua"));
        assertTrue(saida.contains("manteve os blocos iniciais e liberou os finais."));
        assertTrue(saida.contains("manteve os blocos atuais e acrescentou novos."));
        assertTrue(saida.contains("o arquivo foi realocado para outros blocos."));
        assertTrue(saida.contains("Blocos movidos: 9"));
        assertTrue(saida.contains("E = e.bin"));
    }

    @Test void indexadaNuncaRealocaNemDesfragmenta() {
        String saida = executar("indexada");
        assertFalse(saida.contains("o arquivo foi realocado"));
        assertFalse(saida.contains("Operação recusada"));
        assertTrue(saida.contains("Blocos movidos: 0"));
        assertTrue(saida.contains("índice 3 -> [4, 0, 1]"));
    }

    @Test void encadeadaCompactaCadeiasNaDesfragmentacao() {
        String saida = executar("encadeada");
        assertFalse(saida.contains("Operação recusada"));
        assertTrue(saida.contains("cadeia 2 -> 3 -> 5 -> 6 -> fim"));
        assertTrue(saida.contains("Blocos movidos: 4"));
    }

    @Test void nomeDesconhecidoNaoExecuta() {
        CenariosAlocacao cenarios = new CenariosAlocacao(new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));
        assertFalse(cenarios.executar("inexistente"));
    }
}
