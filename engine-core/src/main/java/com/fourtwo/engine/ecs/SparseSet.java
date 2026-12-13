package com.fourtwo.engine.ecs;

import java.util.Arrays;

/**
 * Constant-time {@code O(1)} sparse-set mapping between packed {@link Entity} handles and
 * contiguous dense indices, supporting swap-and-pop deletion without gaps.
 */
public final class SparseSet {

    private int[] sparse;
    private int[] dense;
    private int size;

    public SparseSet(int initialCapacity) {
        int cap = Math.max(16, initialCapacity);
        this.sparse = new int[cap];
        Arrays.fill(this.sparse, -1);
        this.dense = new int[cap];
    }

    public boolean add(int entity) {
        if (entity == Entity.NULL_ENTITY) {
            return false;
        }
        if (contains(entity)) {
            return false;
        }
        int index = Entity.index(entity);
        ensureSparseCapacity(index);
        if (size == dense.length) {
            dense = Arrays.copyOf(dense, dense.length * 2);
        }
        sparse[index] = size;
        dense[size] = entity;
        size++;
        return true;
    }

    /**
     * Removes {@code entity} via swap-and-pop.
     *
     * @return dense index that was overwritten (useful for keeping parallel arrays aligned),
     * or {@code -1} if the entity was not present.
     */
    public int removeAndReturnSwappedDenseIndex(int entity) {
        if (!contains(entity)) {
            return -1;
        }
        int index = Entity.index(entity);
        int denseIdx = sparse[index];
        int lastIdx = size - 1;
        if (denseIdx != lastIdx) {
            int movedEntity = dense[lastIdx];
            dense[denseIdx] = movedEntity;
            sparse[Entity.index(movedEntity)] = denseIdx;
        }
        sparse[index] = -1;
        size--;
        return denseIdx;
    }

    public boolean remove(int entity) {
        return removeAndReturnSwappedDenseIndex(entity) >= 0;
    }

    public boolean contains(int entity) {
        if (entity == Entity.NULL_ENTITY) {
            return false;
        }
        int index = Entity.index(entity);
        if (index >= sparse.length) {
            return false;
        }
        int denseIdx = sparse[index];
        return denseIdx >= 0 && denseIdx < size && dense[denseIdx] == entity;
    }

    public int denseIndexOf(int entity) {
        if (!contains(entity)) {
            return -1;
        }
        return sparse[Entity.index(entity)];
    }

    public int entityAtDense(int denseIdx) {
        return dense[denseIdx];
    }

    public int size() {
        return size;
    }

    public void forEach(EntityConsumer consumer) {
        for (int i = 0; i < size; i++) {
            consumer.accept(dense[i]);
        }
    }

    private void ensureSparseCapacity(int index) {
        if (index < sparse.length) {
            return;
        }
        int newLen = sparse.length;
        while (newLen <= index) {
            newLen *= 2;
        }
        int oldLen = sparse.length;
        sparse = Arrays.copyOf(sparse, newLen);
        Arrays.fill(sparse, oldLen, newLen, -1);
    }
}
