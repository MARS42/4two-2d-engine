package com.fourtwo.engine.ecs;

import java.util.Arrays;

/**
 * Structure-of-Arrays (SoA) component store for 2D linear velocities.
 */
public final class VelocityStore implements ComponentStorage {

    private final SparseSet set;
    private float[] vx;
    private float[] vy;

    public VelocityStore(int initialCapacity) {
        int cap = Math.max(16, initialCapacity);
        this.set = new SparseSet(cap);
        this.vx = new float[cap];
        this.vy = new float[cap];
    }

    public int add(int entity, float velX, float velY) {
        int existing = set.denseIndexOf(entity);
        if (existing >= 0) {
            vx[existing] = velX;
            vy[existing] = velY;
            return existing;
        }
        int idx = set.size();
        set.add(entity);
        if (idx >= vx.length) {
            int newCap = vx.length * 2;
            vx = Arrays.copyOf(vx, newCap);
            vy = Arrays.copyOf(vy, newCap);
        }
        vx[idx] = velX;
        vy[idx] = velY;
        return idx;
    }

    public float[] vx() {
        return vx;
    }

    public float[] vy() {
        return vy;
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
        if (removedIdx != lastIdxBefore) {
            vx[removedIdx] = vx[lastIdxBefore];
            vy[removedIdx] = vy[lastIdxBefore];
        }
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
}
