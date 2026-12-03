package com.minifs.controller;

import com.minifs.model.AllocationStrategy;
import com.minifs.model.FsNode;
import com.minifs.service.VirtualFileSystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ControllerHelpersTest {
    @Test
    void interpretaTamanhosComUnidades() {
        assertEquals(1500, FileSystemController.parseSize("1500"));
        assertEquals(64 * 1024, FileSystemController.parseSize("64 KB"));
        assertEquals(1536 * 1024, FileSystemController.parseSize("1,5 MB"));
        assertEquals(3L * 1024 * 1024 * 1024, FileSystemController.parseSize("3GiB"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseSize("abc"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseSize("-5"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseSize("1.5"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseSize("99999999 TB"));
    }

    @Test
    void interpretaQuantidadeDeBlocos() {
        assertEquals(64, FileSystemController.parseBlockCount("64"));
        assertEquals(1_000_000, FileSystemController.parseBlockCount("1.000.000"));
        assertEquals(1_000_000, FileSystemController.parseBlockCount("1_000_000"));
        assertEquals(1_000_000, FileSystemController.parseBlockCount(" 1 000 000 "));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockCount("0"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockCount("-3"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockCount("abc"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockCount("100000001"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockCount("99999999999999999999"));
    }

    @Test
    void interpretaTamanhoDoBloco() {
        assertEquals(512, FileSystemController.parseBlockSize("512"));
        assertEquals(1024, FileSystemController.parseBlockSize("1024"));
        assertEquals(1 << 20, FileSystemController.parseBlockSize("1048576"));
        assertEquals(1 << 30, FileSystemController.parseBlockSize("1.073.741.824"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockSize("0"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockSize("1073741825"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockSize("1 KB"));
        assertThrows(IllegalArgumentException.class, () -> FileSystemController.parseBlockSize("x"));
    }

    @Test
    void formataBytes() {
        assertEquals("512 B", FileSystemController.formatBytes(512));
        assertEquals("4 KiB", FileSystemController.formatBytes(4096));
        assertEquals("16 GiB", FileSystemController.formatBytes(16L * 1024 * 1024 * 1024));
    }

    @Test
    void indiceDeFaixasEncontraDonoDeCadaBloco() {
        VirtualFileSystem fs = new VirtualFileSystem(1_000_000, 1024);
        FsNode contiguo = fs.createFile(fs.getRoot(), "c", 500_000L * 1024, AllocationStrategy.CONTIGUOUS);
        FsNode indexado = fs.createFile(fs.getRoot(), "i", 10L * 1024, AllocationStrategy.INDEXED);

        BlockOwnerIndex index = BlockOwnerIndex.build(fs.listFiles());
        assertSame(contiguo, index.lookup(0).file());
        assertSame(contiguo, index.lookup(499_999).file());
        assertTrue(index.lookup(500_000).indexBlock());
        assertSame(indexado, index.lookup(500_000).file());
        assertSame(indexado, index.lookup(500_010).file());
        assertNull(index.lookup(500_011));
    }
}
