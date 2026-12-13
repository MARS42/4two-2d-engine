package com.fourtwo.engine.ecs;

import java.util.Arrays;

/**
 * Structure-of-Arrays (SoA) component store for 2D transforms, storing previous-tick
 * coordinates alongside current values for smooth high-refresh-rate render interpolation.
 */
public final class TransformStore implements ComponentStorage {

    private final SparseSet set;
    private float[] x;
    private float[] y;
    private float[] prevX;
    private float[] prevY;
    private float[] rotation;
    private float[] prevRotation;
    private float[] scaleX;
    private float[] scaleY;

    public TransformStore(int initialCapacity) {
        int cap = Math.max(16, initialCapacity);
        this.set = new SparseSet(cap);
        this.x = new float[cap];
        this.y = new float[cap];
        this.prevX = new float[cap];
        this.prevY = new float[cap];
        this.rotation = new float[cap];
        this.prevRotation = new float[cap];
        this.scaleX = new float[cap];
        this.scaleY = new float[cap];
    }

    public int add(int entity, float px, float py) {
        return add(entity, px, py, 0.0f, 1.0f, 1.0f);
    }

    public int add(int entity, float px, float py, float rot, float sx, float sy) {
        int existing = set.denseIndexOf(entity);
        if (existing >= 0) {
            x[existing] = px;
            y[existing] = py;
            prevX[existing] = px;
            prevY[existing] = py;
            rotation[existing] = rot;
            prevRotation[existing] = rot;
            scaleX[existing] = sx;
            scaleY[existing] = sy;
            return existing;
        }
        int idx = set.size();
        set.add(entity);
        ensureCapacity(idx + 1);
        x[idx] = px;
        y[idx] = py;
        prevX[idx] = px;
        prevY[idx] = py;
        rotation[idx] = rot;
        prevRotation[idx] = rot;
        scaleX[idx] = sx;
        scaleY[idx] = sy;
        return idx;
    }

    public void snapshotPrevious() {
        int count = set.size();
        if (count == 0) {
            return;
        }
        System.arraycopy(x, 0, prevX, 0, count);
        System.arraycopy(y, 0, prevY, 0, count);
        System.arraycopy(rotation, 0, prevRotation, 0, count);
    }

    public float lerpX(int denseIdx, float alpha) {
        float px = prevX[denseIdx];
        return px + (x[denseIdx] - px) * alpha;
    }

    public float lerpY(int denseIdx, float alpha) {
        float py = prevY[denseIdx];
        return py + (y[denseIdx] - py) * alpha;
    }

    public float lerpRotation(int denseIdx, float alpha) {
        float pr = prevRotation[denseIdx];
        return pr + (rotation[denseIdx] - pr) * alpha;
    }

    public float[] x() {
        return x;
    }

    public float[] y() {
        return y;
    }

    public float[] prevX() {
        return prevX;
    }

    public float[] prevY() {
        return prevY;
    }

    public float[] rotation() {
        return rotation;
    }

    public float[] prevRotation() {
        return prevRotation;
    }

    public float[] scaleX() {
        return scaleX;
    }

    public float[] scaleY() {
        return scaleY;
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
            x[removedIdx] = x[lastIdxBefore];
            y[removedIdx] = y[lastIdxBefore];
            prevX[removedIdx] = prevX[lastIdxBefore];
            prevY[removedIdx] = prevY[lastIdxBefore];
            rotation[removedIdx] = rotation[lastIdxBefore];
            prevRotation[removedIdx] = prevRotation[lastIdxBefore];
            scaleX[removedIdx] = scaleX[lastIdxBefore];
            scaleY[removedIdx] = scaleY[lastIdxBefore];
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

    private void ensureCapacity(int required) {
        if (required <= x.length) {
            return;
        }
        int newCap = Math.max(required, x.length * 2);
        x = Arrays.copyOf(x, newCap);
        y = Arrays.copyOf(y, newCap);
        prevX = Arrays.copyOf(prevX, newCap);
        prevY = Arrays.copyOf(prevY, newCap);
        rotation = Arrays.copyOf(rotation, newCap);
        prevRotation = Arrays.copyOf(prevRotation, newCap);
        scaleX = Arrays.copyOf(scaleX, newCap);
        scaleY = Arrays.copyOf(scaleY, newCap);
    }
}
