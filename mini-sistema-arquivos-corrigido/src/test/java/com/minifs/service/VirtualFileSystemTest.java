package com.minifs.service;

import com.minifs.model.FsNode;
import com.minifs.model.AllocationStrategy;
import com.minifs.model.Permission;
import com.minifs.model.User;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class VirtualFileSystemTest {
    @Test void createsFileAndAllocatesBlocks() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 1500);
        assertEquals(2, file.getBlocks().size());
        assertEquals(2, fs.getUsedBlocks());
        assertEquals(6, fs.getFreeBlocks());
    }
    @Test void contiguousAllocationUsesAdjacentBlocks() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 2500, AllocationStrategy.CONTIGUOUS);

        assertEquals(List.of(0, 1, 2), file.getBlocks());
        assertEquals(3, fs.getUsedBlocks());
    }
    @Test void indexedAllocationReservesAnIndexBlock() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 1500, AllocationStrategy.INDEXED);

        assertEquals(2, file.getBlocks().size());
        assertNotNull(file.getIndexBlock());
        assertEquals(3, fs.getUsedBlocks());
    }
    @Test void resetClearsFilesAndUsers() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        fs.createFile(fs.getRoot(), "a.txt", 1024);
        fs.createUser("convidado");

        fs.reset();

        assertEquals(0, fs.countFiles(fs.getRoot()));
        assertEquals(1, fs.getUsers().size());
        assertEquals("admin", fs.getCurrentUser().username());
        assertEquals(8, fs.getFreeBlocks());
    }
    @Test void deletingFileFreesBlocks() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 1500);
        fs.delete(file);
        assertEquals(0, fs.getUsedBlocks());
        assertEquals(8, fs.getFreeBlocks());
    }
    @Test void rejectsDuplicateNames() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        fs.createDirectory(fs.getRoot(), "docs");
        assertThrows(IllegalArgumentException.class, () -> fs.createDirectory(fs.getRoot(), "docs"));
    }
    @Test void defragmentationCompactsBlocksAndPreservesFileSizes() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode first = fs.createFile(fs.getRoot(), "a.txt", 1024);
        FsNode second = fs.createFile(fs.getRoot(), "b.txt", 2048);
        fs.delete(first);

        assertEquals(List.of(1, 2), second.getBlocks());
        assertEquals(2, fs.defragment());
        assertEquals(List.of(0, 1), second.getBlocks());
        assertTrue(fs.isUsed(0));
        assertTrue(fs.isUsed(1));
        assertFalse(fs.isUsed(2));
    }
    @Test void assignsPermissionsToFileByUsername() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        User owner = fs.getCurrentUser();
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 10);
        User guest = fs.createUser("convidado");

        assertFalse(file.hasPermission(guest, Permission.READ));
        assertFalse(file.hasPermission(guest, Permission.WRITE));
        assertFalse(file.hasPermission(guest, Permission.EXECUTE));
        assertFalse(file.hasPermission(guest, Permission.DELETE));
        fs.assignPermissions(file, guest, java.util.Set.of(Permission.READ));

        assertEquals(owner, file.getOwner());
        assertTrue(file.hasPermission(guest, Permission.READ));
        assertFalse(file.hasPermission(guest, Permission.WRITE));
        assertFalse(file.hasPermission(guest, Permission.DELETE));
        assertTrue(file.hasPermission(owner, Permission.EXECUTE));
    }

    @Test void permissionsAreRestrictedToTheSelectedFile() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        User owner = fs.getCurrentUser();
        User guest = fs.createUser("convidado");
        FsNode allowedFile = fs.createFile(fs.getRoot(), "permitido.txt", 10);
        FsNode restrictedFile = fs.createFile(fs.getRoot(), "restrito.txt", 10);

        fs.assignPermissions(allowedFile, guest, java.util.Set.of(Permission.WRITE));
        fs.setCurrentUser(guest);

        assertTrue(allowedFile.hasPermission(guest, Permission.WRITE));
        assertFalse(restrictedFile.hasPermission(guest, Permission.WRITE));
        assertDoesNotThrow(() -> fs.resizeFile(allowedFile, 20));
        assertThrows(IllegalStateException.class, () -> fs.resizeFile(restrictedFile, 20));
        assertEquals(10, restrictedFile.getSizeBytes());

        fs.setCurrentUser(owner);
        assertTrue(restrictedFile.hasPermission(owner, Permission.WRITE));
    }

    @Test void newUsersDoNotReceivePermissionsOnExistingFiles() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "privado.txt", 10);

        User newUser = fs.createUser("novo");

        for (Permission permission : Permission.values()) {
            assertFalse(file.hasPermission(newUser, permission));
        }
    }
    @Test void onlyFileCreatorCanChangePermissions() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 10);
        User guest = fs.createUser("convidado");
        fs.setCurrentUser(guest);

        assertThrows(IllegalStateException.class,
                () -> fs.assignPermissions(file, guest, java.util.Set.of(Permission.READ)));
    }

    @Test void permissionAssignmentUsesTheRegisteredUserIdentity() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 10);
        User registered = fs.createUser("Convidado");

        fs.assignPermissions(file, new User("CONVIDADO"), java.util.Set.of(Permission.READ));

        assertTrue(file.hasPermission(registered, Permission.READ));
        assertEquals(java.util.Set.of("admin", "Convidado"), file.getPermissions().keySet());
    }
    @Test void deletesOnlyWhenCurrentUserHasDeletePermission() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.txt", 10);
        User guest = fs.createUser("convidado");
        fs.assignPermissions(file, guest, java.util.Set.of(Permission.READ));
        fs.setCurrentUser(guest);

        assertThrows(IllegalStateException.class, () -> fs.delete(file));

        fs.setCurrentUser(file.getOwner());
        fs.delete(file);
        assertEquals(0, fs.countFiles(fs.getRoot()));
    }

    @Test void rejectsInvalidSizesAndInsufficientSpaceWithoutChangingDisk() {
        VirtualFileSystem fs = new VirtualFileSystem(2, 1024);

        assertThrows(IllegalArgumentException.class,
                () -> fs.createFile(fs.getRoot(), "negative.txt", -1));
        assertThrows(IllegalStateException.class,
                () -> fs.createFile(fs.getRoot(), "huge.txt", Integer.MAX_VALUE));
        assertEquals(0, fs.getUsedBlocks());
        assertEquals(0, fs.countFiles(fs.getRoot()));
    }

    @Test void deletingDirectoryChecksPermissionsBeforeReleasingAnyBlock() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode directory = fs.createDirectory(fs.getRoot(), "docs");
        FsNode first = fs.createFile(directory, "first.txt", 1024);
        FsNode second = fs.createFile(directory, "second.txt", 1024);
        User guest = fs.createUser("convidado");
        fs.assignPermissions(second, guest, java.util.Set.of(Permission.READ));
        fs.setCurrentUser(guest);

        assertThrows(IllegalStateException.class, () -> fs.delete(directory));
        assertEquals(2, fs.getUsedBlocks());
        assertEquals(List.of(0), first.getBlocks());
        assertEquals(List.of(1), second.getBlocks());
    }

    @Test void resizesFileAndReallocatesItsBlocks() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "data.bin", 500, AllocationStrategy.INDEXED);

        fs.resizeFile(file, 2500);
        assertEquals(2500, file.getSizeBytes());
        assertEquals(3, file.getBlocks().size());
        assertNotNull(file.getIndexBlock());
        assertEquals(4, fs.getUsedBlocks());

        fs.resizeFile(file, 100);
        assertEquals(100, file.getSizeBytes());
        assertEquals(1, file.getBlocks().size());
        assertEquals(2, fs.getUsedBlocks());
    }

    @Test void contiguousResizeWithinSameBlockCountKeepsPhysicalAddresses() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode first = fs.createFile(fs.getRoot(), "a.bin", 1024, AllocationStrategy.CONTIGUOUS);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 2500, AllocationStrategy.CONTIGUOUS);
        fs.delete(first); // deixa o bloco 0 livre antes do arquivo
        assertEquals(List.of(1, 2, 3), file.getBlocks());

        fs.resizeFile(file, 2049); // redução, ainda 3 blocos
        assertEquals(2049, file.getSizeBytes());
        assertEquals(List.of(1, 2, 3), file.getBlocks());

        fs.resizeFile(file, 3072); // aumento, ainda 3 blocos
        assertEquals(3072, file.getSizeBytes());
        assertEquals(List.of(1, 2, 3), file.getBlocks());
        assertEquals(3, fs.getUsedBlocks());
    }

    @Test void contiguousShrinkKeepsStartAndReleasesTail() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode first = fs.createFile(fs.getRoot(), "a.bin", 1024, AllocationStrategy.CONTIGUOUS);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 4000, AllocationStrategy.CONTIGUOUS);
        fs.delete(first); // deixa o bloco 0 livre antes do arquivo
        assertEquals(List.of(1, 2, 3, 4), file.getBlocks());

        fs.resizeFile(file, 1500); // 4 -> 2 blocos
        assertEquals(1500, file.getSizeBytes());
        assertEquals(List.of(1, 2), file.getBlocks());
        assertTrue(fs.isUsed(1) && fs.isUsed(2));
        assertFalse(fs.isUsed(3) || fs.isUsed(4));
        assertEquals(2, fs.getUsedBlocks());

        fs.resizeFile(file, 0); // 2 -> 0 blocos
        assertEquals(List.of(), file.getBlocks());
        assertEquals(0, fs.getUsedBlocks());
    }

    @Test void contiguousGrowthExtendsInPlaceWhenFollowingBlocksAreFree() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode first = fs.createFile(fs.getRoot(), "a.bin", 1024, AllocationStrategy.CONTIGUOUS);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 1500, AllocationStrategy.CONTIGUOUS);
        fs.delete(first); // deixa o bloco 0 livre antes do arquivo
        assertEquals(List.of(1, 2), file.getBlocks());

        fs.resizeFile(file, 4000); // 2 -> 4 blocos, cresce no lugar
        assertEquals(4000, file.getSizeBytes());
        assertEquals(List.of(1, 2, 3, 4), file.getBlocks());
        assertEquals(4, fs.getUsedBlocks());
    }

    @Test void contiguousGrowthRelocatesWhenFollowingBlockIsTaken() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.bin", 1024, AllocationStrategy.CONTIGUOUS);
        fs.createFile(fs.getRoot(), "b.bin", 1024, AllocationStrategy.CONTIGUOUS); // ocupa o bloco 1
        assertEquals(List.of(0), file.getBlocks());

        fs.resizeFile(file, 2048); // 1 -> 2 blocos, bloco 1 ocupado: realoca
        assertEquals(List.of(2, 3), file.getBlocks());
        assertFalse(fs.isUsed(0));
        assertEquals(3, fs.getUsedBlocks());
    }

    @Test void contiguousGrowthRelocatesAtEndOfDisk() {
        VirtualFileSystem fs = new VirtualFileSystem(4, 1024);
        FsNode filler = fs.createFile(fs.getRoot(), "a.bin", 3072, AllocationStrategy.CONTIGUOUS);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 1024, AllocationStrategy.CONTIGUOUS);
        fs.delete(filler);
        assertEquals(List.of(3), file.getBlocks());

        fs.resizeFile(file, 2048); // não há bloco 4: realoca para o início
        assertEquals(List.of(0, 1), file.getBlocks());
        assertEquals(2, fs.getUsedBlocks());
    }

    @Test void indexedShrinkKeepsIndexAndLeadingBlocks() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode filler = fs.createFile(fs.getRoot(), "a.bin", 1024);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 3500, AllocationStrategy.INDEXED);
        fs.delete(filler); // deixa o bloco 0 livre antes do arquivo
        assertEquals(1, file.getIndexBlock());
        assertEquals(List.of(2, 3, 4, 5), file.getBlocks());

        fs.resizeFile(file, 1500); // 4 -> 2 blocos de dados
        assertEquals(1, file.getIndexBlock());
        assertEquals(List.of(2, 3), file.getBlocks());
        assertFalse(fs.isUsed(4) || fs.isUsed(5));
        assertEquals(3, fs.getUsedBlocks());
    }

    @Test void indexedGrowthKeepsExistingBlocksAndAddsFreeOnes() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode filler = fs.createFile(fs.getRoot(), "a.bin", 1024);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 1024, AllocationStrategy.INDEXED);
        fs.createFile(fs.getRoot(), "c.bin", 1024); // ocupa o bloco 3
        fs.delete(filler); // deixa o bloco 0 livre
        assertEquals(1, file.getIndexBlock());
        assertEquals(List.of(2), file.getBlocks());

        fs.resizeFile(file, 3000); // 1 -> 3 blocos de dados
        assertEquals(1, file.getIndexBlock());
        assertEquals(List.of(2, 0, 4), file.getBlocks());
        assertEquals(5, fs.getUsedBlocks());
    }

    @Test void failedIndexedGrowthPreservesAllocation() {
        VirtualFileSystem fs = new VirtualFileSystem(4, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "a.bin", 1024, AllocationStrategy.INDEXED);

        assertThrows(IllegalStateException.class, () -> fs.resizeFile(file, 4096));
        assertEquals(1024, file.getSizeBytes());
        assertEquals(0, file.getIndexBlock());
        assertEquals(List.of(1), file.getBlocks());
        assertEquals(2, fs.getUsedBlocks());
    }

    @Test void defragmentationLeavesIndexedFilesInPlace() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode filler = fs.createFile(fs.getRoot(), "a.bin", 1024);                          // [0]
        FsNode indexed = fs.createFile(fs.getRoot(), "i.bin", 1024, AllocationStrategy.INDEXED); // índice 1, [2]
        FsNode linked = fs.createFile(fs.getRoot(), "l.bin", 2048);                           // [3, 4]
        FsNode contiguous = fs.createFile(fs.getRoot(), "c.bin", 1024, AllocationStrategy.CONTIGUOUS); // [5]
        fs.delete(filler);

        assertEquals(1, fs.defragment());
        assertEquals(1, indexed.getIndexBlock());
        assertEquals(List.of(2), indexed.getBlocks());
        assertEquals(List.of(0), contiguous.getBlocks());
        assertEquals(List.of(3, 4), linked.getBlocks());
        assertFalse(fs.isUsed(5));
        assertEquals(5, fs.getUsedBlocks());
    }

    @Test void linkedShrinkKeepsLeadingBlocks() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode filler = fs.createFile(fs.getRoot(), "a.bin", 1024);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 4000);
        fs.delete(filler); // deixa o bloco 0 livre antes do arquivo
        assertEquals(List.of(1, 2, 3, 4), file.getBlocks());

        fs.resizeFile(file, 1500); // 4 -> 2 blocos
        assertEquals(List.of(1, 2), file.getBlocks());
        assertFalse(fs.isUsed(0) || fs.isUsed(3) || fs.isUsed(4));
        assertEquals(2, fs.getUsedBlocks());
    }

    @Test void linkedGrowthKeepsExistingBlocksAndAppendsFreeOnes() {
        VirtualFileSystem fs = new VirtualFileSystem(8, 1024);
        FsNode filler = fs.createFile(fs.getRoot(), "a.bin", 1024);
        FsNode file = fs.createFile(fs.getRoot(), "b.bin", 1024);
        fs.createFile(fs.getRoot(), "c.bin", 1024); // ocupa o bloco 2
        fs.delete(filler); // deixa o bloco 0 livre
        assertEquals(List.of(1), file.getBlocks());

        fs.resizeFile(file, 3000); // 1 -> 3 blocos: cadeia 1 -> 0 -> 3
        assertEquals(List.of(1, 0, 3), file.getBlocks());
        assertEquals(4, fs.getUsedBlocks());
    }

    @Test void failedResizePreservesOriginalSizeAndAllocation() {
        VirtualFileSystem fs = new VirtualFileSystem(3, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "data.bin", 1024);
        List<Integer> originalBlocks = List.copyOf(file.getBlocks());

        assertThrows(IllegalStateException.class, () -> fs.resizeFile(file, 4096));
        assertEquals(1024, file.getSizeBytes());
        assertEquals(originalBlocks, file.getBlocks());
        assertEquals(1, fs.getUsedBlocks());
    }

    @Test void resizeRequiresWritePermission() {
        VirtualFileSystem fs = new VirtualFileSystem(4, 1024);
        FsNode file = fs.createFile(fs.getRoot(), "data.bin", 100);
        User guest = fs.createUser("convidado");
        fs.assignPermissions(file, guest, java.util.Set.of(Permission.READ));
        fs.setCurrentUser(guest);

        assertThrows(IllegalStateException.class, () -> fs.resizeFile(file, 2000));
        assertEquals(100, file.getSizeBytes());
        assertEquals(List.of(0), file.getBlocks());
    }
}
