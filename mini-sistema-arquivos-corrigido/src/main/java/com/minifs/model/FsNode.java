package com.minifs.model;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.RandomAccess;

public final class FsNode {
    private static final int[] NO_BLOCKS = new int[0];

    private final String name;
    private final boolean directory;
    private long sizeBytes;
    // Blocos guardados como int[] (sem boxing): um arquivo com milhões de blocos
    // ocupa 4 bytes por bloco em vez de ~20 de uma List<Integer>.
    private int[] blocks = NO_BLOCKS;
    private int blockCount;
    private final List<Integer> blocksView = new BlocksView();
    private final List<FsNode> children = new ArrayList<>();
    private final User owner;
    private final AllocationStrategy allocationStrategy;
    private Integer indexBlock;
    private final Map<String, EnumSet<Permission>> permissions = new LinkedHashMap<>();
    private FsNode parent;

    public FsNode(String name, boolean directory, long sizeBytes) {
        this(name, directory, sizeBytes, new User("admin"), AllocationStrategy.LINKED);
    }

    public FsNode(String name, boolean directory, long sizeBytes, User owner) {
        this(name, directory, sizeBytes, owner, AllocationStrategy.LINKED);
    }

    public FsNode(String name, boolean directory, long sizeBytes, User owner, AllocationStrategy allocationStrategy) {
        this.name = name; this.directory = directory; this.sizeBytes = sizeBytes;
        this.owner = owner;
        this.allocationStrategy = allocationStrategy;
        permissions.put(owner.username(), EnumSet.allOf(Permission.class));
    }
    public String getName() { return name; }

    public boolean isDirectory() { return directory; }

    public long getSizeBytes() { return sizeBytes; }

    public void setSizeBytes(long sizeBytes) {
        if (directory) throw new IllegalStateException("Diretórios não possuem tamanho de arquivo.");
        if (sizeBytes < 0) throw new IllegalArgumentException("O tamanho do arquivo não pode ser negativo.");
        this.sizeBytes = sizeBytes;
    }

    /** Visão somente leitura dos blocos de dados, sem cópia. */
    public List<Integer> getBlocks() { return blocksView; }

    public int getBlockCount() { return blockCount; }

    public int getBlock(int position) {
        if (position < 0 || position >= blockCount) throw new IndexOutOfBoundsException(position);
        return blocks[position];
    }

    /** Último bloco de dados, ou -1 se o arquivo não tem blocos. */
    public int getLastBlock() { return blockCount == 0 ? -1 : blocks[blockCount - 1]; }

    /** Cópia dos blocos de dados como int[]. */
    public int[] getBlockArray() { return Arrays.copyOf(blocks, blockCount); }

    public List<FsNode> getChildren() { return Collections.unmodifiableList(children); }

    public FsNode getParent() { return parent; }

    public User getOwner() { return owner; }

    public AllocationStrategy getAllocationStrategy() { return allocationStrategy; }

    public Integer getIndexBlock() { return indexBlock; }

    public void setIndexBlock(Integer indexBlock) { this.indexBlock = indexBlock; }

    public Map<String, EnumSet<Permission>> getPermissions() {
        Map<String, EnumSet<Permission>> copy = new LinkedHashMap<>();
        permissions.forEach((user, granted) -> copy.put(user, EnumSet.copyOf(granted)));
        return Collections.unmodifiableMap(copy);
    }
    public void setPermissions(User user, java.util.Set<Permission> granted) {
        if (user == null || granted == null) throw new IllegalArgumentException("Usuário e permissões são obrigatórios.");
        permissions.put(user.username(), granted.isEmpty()
                ? EnumSet.noneOf(Permission.class)
                : EnumSet.copyOf(granted));
    }
    public boolean hasPermission(User user, Permission permission) {
        return user != null && permission != null
                && permissions.getOrDefault(user.username(), EnumSet.noneOf(Permission.class)).contains(permission);
    }
    public void addChild(FsNode child) { child.parent = this; children.add(child); }

    public void removeChild(FsNode child) { children.remove(child); child.parent = null; }

    public void addBlock(int block) {
        ensureCapacity(blockCount + 1);
        blocks[blockCount++] = block;
    }

    /** Acrescenta {@code count} blocos consecutivos a partir de {@code first}. */
    public void addBlockRange(int first, int count) {
        if (count <= 0) return;
        ensureCapacity(blockCount + count);
        for (int i = 0; i < count; i++) blocks[blockCount++] = first + i;
    }

    public void addBlocks(int[] newBlocks) {
        ensureCapacity(blockCount + newBlocks.length);
        System.arraycopy(newBlocks, 0, blocks, blockCount, newBlocks.length);
        blockCount += newBlocks.length;
    }

    /** Mantém apenas os {@code newCount} primeiros blocos. */
    public void truncateBlocks(int newCount) {
        if (newCount < 0 || newCount > blockCount) throw new IllegalArgumentException("Quantidade de blocos inválida.");
        blockCount = newCount;
        if (newCount == 0) blocks = NO_BLOCKS;
    }

    public void clearBlocks() { truncateBlocks(0); }

    public void replaceBlocks(int[] newBlocks) {
        blocks = Arrays.copyOf(newBlocks, newBlocks.length);
        blockCount = newBlocks.length;
    }

    public void replaceBlocks(List<Integer> newBlocks) {
        int[] copy = new int[newBlocks.size()];
        for (int i = 0; i < copy.length; i++) copy[i] = newBlocks.get(i);
        blocks = copy;
        blockCount = copy.length;
    }

    private void ensureCapacity(int needed) {
        if (needed <= blocks.length) return;
        int grown = (int) Math.min(Integer.MAX_VALUE - 8, Math.max(needed, blocks.length + ((long) blocks.length >> 1) + 4));
        blocks = Arrays.copyOf(blocks, grown);
    }

    @Override public String toString() { return directory ? name + "/" : name + " (" + sizeBytes + " B)"; }

    private final class BlocksView extends AbstractList<Integer> implements RandomAccess {
        @Override public Integer get(int index) { return getBlock(index); }
        @Override public int size() { return blockCount; }
        @Override public boolean contains(Object o) { return indexOf(o) >= 0; }
        @Override public int indexOf(Object o) {
            if (!(o instanceof Integer value)) return -1;
            for (int i = 0; i < blockCount; i++) if (blocks[i] == value) return i;
            return -1;
        }
    }
}
