package com.minifs.cenarios;

import com.minifs.cenarios.Cenarios.Cenario;
import com.minifs.cenarios.Cenarios.Passo;
import com.minifs.cenarios.Cenarios.TipoMensagem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CenariosTest {
    @Test void temUmCenarioPorEstrategiaComecandoPeloDiscoVazio() {
        List<Cenario> todos = Cenarios.todos();
        assertEquals(List.of("contigua", "indexada", "encadeada"), todos.stream().map(Cenario::id).toList());
        for (Cenario c : todos) {
            Passo inicio = c.passos().get(0);
            assertEquals(Cenarios.BLOCOS, inicio.disco().livres());
            assertTrue(inicio.disco().arquivos().isEmpty());
            for (int i = 0; i < c.passos().size(); i++) assertEquals(i, c.passos().get(i).numero());
        }
    }

    @Test void fotografiaDoDiscoBateComOsArquivos() {
        for (Cenario c : Cenarios.todos()) {
            for (Passo p : c.passos()) {
                long ocupadas = p.disco().celulas().stream().filter(cel -> !cel.livre()).count();
                assertEquals(Cenarios.BLOCOS - p.disco().livres(), ocupadas, c.id() + " passo " + p.numero());
            }
        }
    }

    @Test void contiguaRecusaCriacaoPorFragmentacaoExterna() {
        Passo recusado = Cenarios.contigua().passos().stream()
                .filter(p -> p.mensagens().stream().anyMatch(m -> m.tipo() == TipoMensagem.ERRO))
                .findFirst().orElseThrow();
        assertTrue(recusado.titulo().contains("e.bin"));
        assertEquals(3, recusado.disco().livres());
    }

    @Test void indexadaMarcaBlocosDeIndice() {
        Passo inicio = Cenarios.indexada().passos().get(1);
        assertTrue(inicio.disco().celulas().get(0).indice());
        assertEquals('A', inicio.disco().celulas().get(0).letra());
        assertFalse(inicio.disco().celulas().get(1).indice());
    }

    @Test void identificadorDesconhecidoRetornaNulo() {
        assertNull(Cenarios.porId("inexistente"));
    }
}
