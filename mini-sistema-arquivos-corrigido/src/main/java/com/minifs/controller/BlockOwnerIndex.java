package com.minifs.controller;

import com.minifs.model.FsNode;

import java.util.Arrays;
import java.util.List;

/**
 * Índice "bloco -> arquivo" compactado em faixas (início, tamanho, dono).
 *
 * <p>Um arquivo contíguo vira uma única faixa, mesmo com milhões de blocos. A consulta é
 * uma busca binária, então desenhar só os blocos visíveis custa O(log faixas) por bloco,
 * em vez de percorrer a árvore inteira para cada bloco.</p>
 */
final class BlockOwnerIndex {
    /** Dono de um bloco: o arquivo e se o bloco é o bloco de índice dele. */
    record Owner(FsNode file, boolean indexBlock) {}

    static final BlockOwnerIndex EMPTY = new BlockOwnerIndex(List.of(), new int[0], new int[0], new int[0], 0);

    private final List<FsNode> files;
    private final int[] starts;
    private final int[] lengths;
    /** Posição do arquivo em {@code files}; negativo (-(i+1)) indica bloco de índice. */
    private final int[] owners;
    private final int size;

    private BlockOwnerIndex(List<FsNode> files, int[] starts, int[] lengths, int[] owners, int size) {
        this.files = files; this.starts = starts; this.lengths = lengths; this.owners = owners; this.size = size;
    }

    static BlockOwnerIndex build(List<FsNode> files) {
        Builder builder = new Builder();
        for (int f = 0; f < files.size(); f++) {
            FsNode file = files.get(f);
            if (file.getIndexBlock() != null) builder.add(file.getIndexBlock(), 1, -(f + 1));
            int count = file.getBlockCount();
            int i = 0;
            while (i < count) {
                int start = file.getBlock(i);
                int length = 1;
                while (i + length < count && file.getBlock(i + length) == start + length) length++;
                builder.add(start, length, f);
                i += length;
            }
        }
        return builder.finish(List.copyOf(files));
    }

    Owner lookup(int block) {
        int lo = 0, hi = size - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (starts[mid] <= block) { found = mid; lo = mid + 1; } else hi = mid - 1;
        }
        if (found < 0 || block >= starts[found] + lengths[found]) return null;
        int owner = owners[found];
        return owner < 0 ? new Owner(files.get(-owner - 1), true) : new Owner(files.get(owner), false);
    }

    private static final class Builder {
        private int[] starts = new int[16];
        private int[] lengths = new int[16];
        private int[] owners = new int[16];
        private int size;

        void add(int start, int length, int owner) {
            if (size == starts.length) {
                int grown = size * 2;
                starts = Arrays.copyOf(starts, grown);
                lengths = Arrays.copyOf(lengths, grown);
                owners = Arrays.copyOf(owners, grown);
            }
            starts[size] = start; lengths[size] = length; owners[size] = owner;
            size++;
        }

        BlockOwnerIndex finish(List<FsNode> files) {
            // Ordena as faixas pelo bloco inicial sem boxing: (início << 32 | posição).
            long[] keys = new long[size];
            for (int i = 0; i < size; i++) keys[i] = ((long) starts[i] << 32) | i;
            Arrays.sort(keys);
            int[] s = new int[size], l = new int[size], o = new int[size];
            for (int i = 0; i < size; i++) {
                int from = (int) keys[i];
                s[i] = starts[from]; l[i] = lengths[from]; o[i] = owners[from];
            }
            return new BlockOwnerIndex(files, s, l, o, size);
        }
    }
}
