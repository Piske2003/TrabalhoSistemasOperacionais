package com.minifs.service;

import com.minifs.model.AllocationStrategy;
import com.minifs.model.FsNode;
import com.minifs.model.Permission;
import com.minifs.model.User;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Sistema de arquivos didático mantido inteiramente em memória.
 *
 * <p>O bitmap é um {@link BitSet} (1 bit por bloco, buscas palavra a palavra com
 * {@code nextClearBit}/{@code nextSetBit}) e a quantidade de blocos ocupados é mantida
 * num contador, de modo que discos com milhões de blocos continuam rápidos.</p>
 */
public final class VirtualFileSystem {
    private final BitSet bitmap;
    private final int blockCount;
    private final int blockSize;
    private int usedBlocks;
    private final List<User> users = new ArrayList<>();
    private FsNode root;
    private User currentUser;

    public VirtualFileSystem(int blockCount, int blockSize) {
        if (blockCount <= 0 || blockSize <= 0) throw new IllegalArgumentException("Quantidade e tamanho dos blocos devem ser positivos.");
        this.blockCount = blockCount;
        this.blockSize = blockSize;
        bitmap = new BitSet(blockCount);
        reset();
    }

    public FsNode getRoot() { return root; }
    public int getBlockCount() { return blockCount; }
    public int getBlockSize() { return blockSize; }
    /** Capacidade total do disco em bytes (pode passar de 2 GiB). */
    public long getCapacityBytes() { return (long) blockCount * blockSize; }
    public boolean isUsed(int block) { return block >= 0 && block < blockCount && bitmap.get(block); }
    public int getUsedBlocks() { return usedBlocks; }
    public int getFreeBlocks() { return blockCount - usedBlocks; }
    /** Primeiro bloco ocupado a partir de {@code from}, ou -1. */
    public int nextUsedBlock(int from) {
        int next = bitmap.nextSetBit(Math.max(0, from));
        return next < 0 || next >= blockCount ? -1 : next;
    }
    public User getCurrentUser() { return currentUser; }
    public List<User> getUsers() { return Collections.unmodifiableList(users); }

    public void reset() {
        bitmap.clear();
        usedBlocks = 0;
        users.clear();
        currentUser = new User("admin");
        users.add(currentUser);
        root = new FsNode("raiz", true, 0, currentUser);
    }

    public User createUser(String username) {
        User candidate = new User(username);
        User existing = findUser(candidate.username());
        if (existing != null) return existing;
        users.add(candidate);
        return candidate;
    }

    public void setCurrentUser(String username) { currentUser = createUser(username); }
    public void setCurrentUser(User user) {
        if (user == null) throw new IllegalArgumentException("Usuário é obrigatório.");
        User existing = findUser(user.username());
        if (existing == null) throw new IllegalArgumentException("Usuário não cadastrado.");
        currentUser = existing;
    }

    public FsNode createDirectory(FsNode parent, String name) {
        validateParentAndName(parent, name);
        FsNode directory = new FsNode(name.trim(), true, 0, currentUser);
        parent.addChild(directory);
        return directory;
    }

    public FsNode createFile(FsNode parent, String name, long sizeBytes) {
        return createFile(parent, name, sizeBytes, AllocationStrategy.LINKED);
    }

    public FsNode createFile(FsNode parent, String name, long sizeBytes, AllocationStrategy strategy) {
        validateParentAndName(parent, name);
        if (sizeBytes < 0) throw new IllegalArgumentException("O tamanho do arquivo não pode ser negativo.");
        if (strategy == null) throw new IllegalArgumentException("Selecione uma estratégia de alocação.");
        long dataCount = dataBlocksFor(sizeBytes);
        long required = dataCount + (strategy == AllocationStrategy.INDEXED ? 1 : 0);
        if (required > getFreeBlocks()) throw new IllegalStateException("Não há blocos livres suficientes.");

        FsNode file = new FsNode(name.trim(), false, sizeBytes, currentUser, strategy);
        if (strategy == AllocationStrategy.CONTIGUOUS) {
            int start = findContiguousStart(bitmap, (int) dataCount);
            if (start < 0) throw new IllegalStateException("Não existe uma sequência contígua de blocos livres suficiente.");
            markRange(start, (int) dataCount);
            file.addBlockRange(start, (int) dataCount);
        } else {
            if (strategy == AllocationStrategy.INDEXED) {
                int index = bitmap.nextClearBit(0);
                mark(index);
                file.setIndexBlock(index);
            }
            file.addBlocks(takeFreeBlocks((int) dataCount));
        }
        parent.addChild(file);
        return file;
    }

    public void assignPermissions(FsNode file, User user, Set<Permission> permissions) {
        if (file == null || file.isDirectory()) throw new IllegalArgumentException("Selecione um arquivo válido.");
        if (!currentUser.equals(file.getOwner())) throw new IllegalStateException("Apenas o criador pode alterar as permissões.");
        User registeredUser = user == null ? null : findUser(user.username());
        if (registeredUser == null) throw new IllegalArgumentException("Usuário não cadastrado.");
        file.setPermissions(registeredUser, permissions);
    }

    public void resizeFile(FsNode file, long newSizeBytes) {
        if (file == null || file.isDirectory()) throw new IllegalArgumentException("Selecione um arquivo válido.");
        if (newSizeBytes < 0) throw new IllegalArgumentException("O tamanho do arquivo não pode ser negativo.");
        if (!file.hasPermission(currentUser, Permission.WRITE)) {
            throw new IllegalStateException("O usuário atual não possui permissão de escrita neste arquivo.");
        }
        if (file.getSizeBytes() == newSizeBytes) return;

        // O espaço é reservado em blocos inteiros: se o novo tamanho ocupa a mesma
        // quantidade de blocos, os dados permanecem nos mesmos endereços físicos.
        long newCountLong = dataBlocksFor(newSizeBytes);
        int current = file.getBlockCount();
        if (newCountLong == current) {
            file.setSizeBytes(newSizeBytes);
            return;
        }

        // Redução (qualquer estratégia): mantém os blocos iniciais (e o bloco de índice)
        // e libera apenas os blocos finais.
        if (newCountLong < current) {
            int newCount = (int) newCountLong;
            for (int i = newCount; i < current; i++) unmark(file.getBlock(i));
            file.truncateBlocks(newCount);
            file.setSizeBytes(newSizeBytes);
            return;
        }

        long extraLong = newCountLong - current;
        if (extraLong > getFreeBlocks()) throw new IllegalStateException("Não há blocos livres suficientes.");
        int extra = (int) extraLong;
        int newCount = (int) newCountLong;
        AllocationStrategy strategy = file.getAllocationStrategy();

        // Aumento indexado ou encadeado: o índice (ou o ponteiro do último bloco) pode
        // apontar para qualquer bloco do disco, então os blocos atuais permanecem onde
        // estão e apenas os novos são acrescentados.
        if (strategy != AllocationStrategy.CONTIGUOUS) {
            file.addBlocks(takeFreeBlocks(extra));
            file.setSizeBytes(newSizeBytes);
            return;
        }

        // Aumento contíguo: se os blocos logo após o fim do arquivo estiverem livres,
        // cresce no lugar.
        if (current > 0) {
            int end = file.getBlock(0) + current;
            if ((long) file.getBlock(0) + newCount <= blockCount && isFreeRange(end, extra)) {
                markRange(end, extra);
                file.addBlockRange(end, extra);
                file.setSizeBytes(newSizeBytes);
                return;
            }
        }

        // Sem espaço logo após o fim: realoca o arquivo inteiro numa sequência livre,
        // considerando os blocos atuais do próprio arquivo como disponíveis.
        int oldStart = current > 0 ? file.getBlock(0) : -1;
        if (current > 0) bitmap.clear(oldStart, oldStart + current);
        int start = findContiguousStart(bitmap, newCount);
        if (current > 0) bitmap.set(oldStart, oldStart + current);
        if (start < 0) throw new IllegalStateException("Não existe uma sequência contígua de blocos livres suficiente.");

        if (current > 0) unmarkRange(oldStart, current);
        markRange(start, newCount);
        file.clearBlocks();
        file.addBlockRange(start, newCount);
        file.setSizeBytes(newSizeBytes);
    }

    public void delete(FsNode node) {
        if (node == null || node == root || node.getParent() == null) throw new IllegalArgumentException("Não é possível excluir esse item.");
        ensureDeletePermission(node);
        releaseRecursively(node);
        node.getParent().removeChild(node);
    }

    public int defragment() {
        List<FsNode> files = new ArrayList<>();
        collectFiles(root, files);
        BitSet compacted = new BitSet(blockCount);
        int moved = 0;

        // Arquivos indexados dispensam desfragmentação: o índice localiza os blocos
        // em qualquer posição, então eles permanecem onde estão.
        for (FsNode file : files) {
            if (file.getAllocationStrategy() != AllocationStrategy.INDEXED) continue;
            if (file.getIndexBlock() != null) compacted.set(file.getIndexBlock());
            for (int i = 0; i < file.getBlockCount(); i++) compacted.set(file.getBlock(i));
        }

        // Contíguos em ordem de posição: cada um vai para a primeira sequência livre.
        // A posição original sempre continua livre, então ele nunca se afasta do início.
        List<FsNode> contiguous = new ArrayList<>();
        for (FsNode file : files) {
            if (file.getAllocationStrategy() == AllocationStrategy.CONTIGUOUS && file.getBlockCount() > 0) contiguous.add(file);
        }
        contiguous.sort(Comparator.comparingInt(file -> file.getBlock(0)));
        for (FsNode file : contiguous) {
            int count = file.getBlockCount();
            int oldStart = file.getBlock(0);
            int start = findContiguousStart(compacted, count);
            if (start != oldStart) moved += count;
            compacted.set(start, start + count);
            file.clearBlocks();
            file.addBlockRange(start, count);
        }

        // Encadeados preenchem os blocos livres restantes a partir do início.
        int next = 0;
        for (FsNode file : files) {
            if (file.getAllocationStrategy() != AllocationStrategy.LINKED) continue;
            int[] blocks = new int[file.getBlockCount()];
            for (int i = 0; i < blocks.length; i++) {
                next = compacted.nextClearBit(next);
                if (file.getBlock(i) != next) moved++;
                blocks[i] = next;
                compacted.set(next++);
            }
            file.replaceBlocks(blocks);
        }

        bitmap.clear();
        bitmap.or(compacted);
        usedBlocks = compacted.cardinality();
        return moved;
    }

    public int countFiles(FsNode node) {
        if (node == null) return 0;
        int count = 0;
        Deque<FsNode> pending = new ArrayDeque<>();
        pending.push(node);
        while (!pending.isEmpty()) {
            FsNode current = pending.pop();
            if (!current.isDirectory()) count++;
            else for (FsNode child : current.getChildren()) pending.push(child);
        }
        return count;
    }
    public int countDirectories(FsNode node) {
        if (node == null || !node.isDirectory()) return 0;
        int count = 0;
        Deque<FsNode> pending = new ArrayDeque<>();
        pending.push(node);
        while (!pending.isEmpty()) {
            FsNode current = pending.pop();
            if (!current.isDirectory()) continue;
            count++;
            for (FsNode child : current.getChildren()) pending.push(child);
        }
        return count;
    }
    public String pathOf(FsNode node) {
        if (node == null) throw new IllegalArgumentException("Item inválido.");
        List<String> parts = new ArrayList<>();
        for (FsNode current = node; current != null && current != root; current = current.getParent()) parts.add(current.getName());
        Collections.reverse(parts);
        return parts.isEmpty() ? "/" : "/" + String.join("/", parts);
    }

    /** Todos os arquivos (não diretórios) da árvore. */
    public List<FsNode> listFiles() {
        List<FsNode> files = new ArrayList<>();
        collectFiles(root, files);
        return files;
    }

    private void validateParentAndName(FsNode parent, String name) {
        if (parent == null || !parent.isDirectory()) throw new IllegalArgumentException("Selecione um diretório válido.");
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\")) throw new IllegalArgumentException("Informe um nome válido, sem barras.");
        String normalized = name.trim();
        if (parent.getChildren().stream().anyMatch(child -> child.getName().equalsIgnoreCase(normalized))) throw new IllegalArgumentException("Já existe um item com esse nome na pasta.");
    }

    /** Reserva os {@code count} primeiros blocos livres (o chamador já validou que existem). */
    private int[] takeFreeBlocks(int count) {
        int[] result = new int[count];
        int block = 0;
        for (int i = 0; i < count; i++) {
            block = bitmap.nextClearBit(block);
            result[i] = block++;
        }
        for (int b : result) bitmap.set(b);
        usedBlocks += count;
        return result;
    }

    /** Início da primeira sequência livre com {@code count} blocos, ou -1. */
    private int findContiguousStart(BitSet map, int count) {
        if (count == 0) return 0;
        int start = map.nextClearBit(0);
        while (start < blockCount && (long) start + count <= blockCount) {
            int nextUsed = map.nextSetBit(start);
            int end = nextUsed < 0 || nextUsed > blockCount ? blockCount : nextUsed;
            if (end - start >= count) return start;
            if (nextUsed < 0) return -1;
            start = map.nextClearBit(nextUsed);
        }
        return -1;
    }

    private boolean isFreeRange(int from, int count) {
        int nextUsed = bitmap.nextSetBit(from);
        return nextUsed < 0 || nextUsed >= from + count;
    }

    private void mark(int block) { bitmap.set(block); usedBlocks++; }
    private void unmark(int block) { bitmap.clear(block); usedBlocks--; }
    private void markRange(int start, int count) { bitmap.set(start, start + count); usedBlocks += count; }
    private void unmarkRange(int start, int count) { bitmap.clear(start, start + count); usedBlocks -= count; }

    private User findUser(String username) {
        if (username == null) return null;
        return users.stream().filter(user -> user.username().equalsIgnoreCase(username.trim())).findFirst().orElse(null);
    }
    private void ensureDeletePermission(FsNode node) {
        Deque<FsNode> pending = new ArrayDeque<>();
        pending.push(node);
        while (!pending.isEmpty()) {
            FsNode current = pending.pop();
            if (!current.isDirectory() && !current.hasPermission(currentUser, Permission.DELETE)) {
                throw new IllegalStateException("O usuário atual não possui permissão para excluir " + current.getName() + ".");
            }
            for (FsNode child : current.getChildren()) pending.push(child);
        }
    }
    private void releaseRecursively(FsNode node) {
        Deque<FsNode> pending = new ArrayDeque<>();
        pending.push(node);
        while (!pending.isEmpty()) {
            FsNode current = pending.pop();
            for (FsNode child : current.getChildren()) pending.push(child);
            for (int i = 0; i < current.getBlockCount(); i++) unmark(current.getBlock(i));
            if (current.getIndexBlock() != null) unmark(current.getIndexBlock());
        }
    }

    private long dataBlocksFor(long sizeBytes) {
        return sizeBytes == 0 ? 0 : (sizeBytes - 1) / blockSize + 1;
    }

    private void collectFiles(FsNode node, List<FsNode> files) {
        Deque<FsNode> pending = new ArrayDeque<>();
        pending.push(node);
        while (!pending.isEmpty()) {
            FsNode current = pending.pop();
            if (!current.isDirectory()) { files.add(current); continue; }
            List<FsNode> children = current.getChildren();
            for (int i = children.size() - 1; i >= 0; i--) pending.push(children.get(i));
        }
    }
}
