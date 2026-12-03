package com.minifs.service;

import com.minifs.model.AllocationStrategy;
import com.minifs.model.FsNode;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/** Garante que o sistema suporta discos e arquivos grandes com tempo razoável. */
class GrandeVolumeTest {
    private static final int BLOCOS = 4_194_304;      // 4 Mi blocos
    private static final int TAMANHO_BLOCO = 4096;    // 16 GiB no total
    private static final long GIB = 1024L * 1024 * 1024;

    @Test
    void arquivoMaiorQue2GiBEmDiscoDeMilhoesDeBlocos() {
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            VirtualFileSystem fs = new VirtualFileSystem(BLOCOS, TAMANHO_BLOCO);
            assertEquals(16 * GIB, fs.getCapacityBytes());

            FsNode grande = fs.createFile(fs.getRoot(), "grande.iso", 3 * GIB + 1, AllocationStrategy.CONTIGUOUS);
            assertEquals(3 * GIB + 1, grande.getSizeBytes());
            assertEquals(786_433, grande.getBlockCount());
            assertEquals(0, grande.getBlock(0));
            assertEquals(786_432, grande.getLastBlock());
            assertEquals(786_433, fs.getUsedBlocks());

            fs.resizeFile(grande, 4 * GIB);
            assertEquals(1_048_576, grande.getBlockCount());
            assertEquals(0, grande.getBlock(0), "cresce no lugar quando o espaço seguinte está livre");

            fs.resizeFile(grande, GIB);
            assertEquals(262_144, grande.getBlockCount());
            assertEquals(262_144, fs.getUsedBlocks());

            fs.delete(grande);
            assertEquals(0, fs.getUsedBlocks());
            assertEquals(BLOCOS, fs.getFreeBlocks());
        });
    }

    @Test
    void muitosArquivosFragmentadosEDesfragmentacao() {
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            VirtualFileSystem fs = new VirtualFileSystem(1_000_000, 512);
            FsNode[] arquivos = new FsNode[10_000];
            for (int i = 0; i < arquivos.length; i++) {
                arquivos[i] = fs.createFile(fs.getRoot(), "f" + i, 50L * 512, AllocationStrategy.LINKED);
            }
            assertEquals(500_000, fs.getUsedBlocks());
            for (int i = 0; i < arquivos.length; i += 2) fs.delete(arquivos[i]);
            assertEquals(250_000, fs.getUsedBlocks());

            // Encadeado grande ocupa os buracos deixados pelos arquivos apagados.
            FsNode espalhado = fs.createFile(fs.getRoot(), "espalhado", 200_000L * 512, AllocationStrategy.LINKED);
            assertEquals(0, espalhado.getBlock(0));
            assertEquals(450_000, fs.getUsedBlocks());

            int movidos = fs.defragment();
            assertTrue(movidos > 0);
            assertEquals(450_000, fs.getUsedBlocks());
            assertEquals(449_999, fs.nextUsedBlock(449_999));
            assertEquals(-1, fs.nextUsedBlock(450_000), "após desfragmentar tudo fica compactado no início");
        });
    }

    @Test
    void contiguoSemEspacoNoDiscoGrandeRecusaSemAlterarNada() {
        VirtualFileSystem fs = new VirtualFileSystem(BLOCOS, TAMANHO_BLOCO);
        fs.createFile(fs.getRoot(), "a", 8 * GIB, AllocationStrategy.CONTIGUOUS);
        FsNode b = fs.createFile(fs.getRoot(), "b", 4 * GIB, AllocationStrategy.CONTIGUOUS);
        fs.createFile(fs.getRoot(), "c", 2 * GIB, AllocationStrategy.CONTIGUOUS);
        int usados = fs.getUsedBlocks();

        assertThrows(IllegalStateException.class, () -> fs.resizeFile(b, 7 * GIB));
        assertEquals(usados, fs.getUsedBlocks());
        assertEquals(2_097_152, b.getBlock(0));
        assertEquals(1_048_576, b.getBlockCount());

        assertThrows(IllegalStateException.class,
                () -> fs.createFile(fs.getRoot(), "d", 64 * GIB, AllocationStrategy.INDEXED));
    }
}
