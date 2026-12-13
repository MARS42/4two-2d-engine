package com.fourtwo.engine.ecs;

import java.util.Arrays;
import java.util.function.Supplier;

/**
 * Sparse-set backed component store recycling {@link Resettable} component instances in an
 * internal pool to eliminate steady-state heap allocations.
 */
public final class PooledComponentStore<T extends Resettable> implements ComponentStorage {

    private final SparseSet set;
    private final Supplier<T> factory;
    private Object[] denseData;
    private Object[] pool;
    private int poolSize;

    public PooledComponentStore(int initialCapacity, Supplier<T> factory) {
        int cap = Math.max(16, initialCapacity);
        this.set = new SparseSet(cap);
        this.factory = factory;
        this.denseData = new Object[cap];
        this.pool = new Object[cap];
        for (int i = 0; i < cap; i++) {
            this.pool[i] = factory.get();
        }
        this.poolSize = cap;
    }

    @SuppressWarnings("unchecked")
    public T add(int entity) {
        int existing = set.denseIndexOf(entity);
        if (existing >= 0) {
            return (T) denseData[existing];
        }
        int insertIdx = set.size();
        set.add(entity);
        if (insertIdx >= denseData.length) {
            denseData = Arrays.copyOf(denseData, denseData.length * 2);
        }
        T instance = obtainFromPool();
        instance.reset();
        denseData[insertIdx] = instance;
        return instance;
    }

    @SuppressWarnings("unchecked")
    public T get(int entity) {
        int denseIdx = set.denseIndexOf(entity);
        if (denseIdx < 0) {
            throw new IllegalArgumentException("Entity does not own component: " + entity);
        }
        return (T) denseData[denseIdx];
    }

    @Override
    public boolean has(int entity) {
        return set.contains(entity);
    }

    @Override
    public boolean remove(int entity) {
        int lastIdxBefore = set.size() - 1;
        int removedIdx = set.removeAndReturnSwappedDenseIndex(entity);
        if (removedIdx < 0) {
            return false;
        }
        Object removed = denseData[removedIdx];
        if (removedIdx != lastIdxBefore) {
            denseData[removedIdx] = denseData[lastIdxBefore];
        }
        denseData[lastIdxBefore] = null;
        returnToPool(removed);
        return true;
    }

    @Override
    public int size() {
        return set.size();
    }

    @Override
    public int entityAtDense(int denseIdx) {
        return set.entityAtDense(denseIdx);
    }

    @Override
    public int denseIndexOf(int entity) {
        return set.denseIndexOf(entity);
    }

    @Override
    public void forEachEntity(EntityConsumer consumer) {
        set.forEach(consumer);
    }

    @SuppressWarnings("unchecked")
    private T obtainFromPool() {
        if (poolSize > 0) {
            Object obj = pool[--poolSize];
            pool[poolSize] = null;
            return (T) obj;
        }
        return factory.get();
    }

    private void returnToPool(Object obj) {
        if (poolSize == pool.length) {
            pool = Arrays.copyOf(pool, pool.length * 2);
        }
        pool[poolSize++] = obj;
    }
}
