package com.fourtwo.engine.ecs;

import java.util.Arrays;

/**
 * Primitive queue buffering structural ECS mutations requested during active sparse-set
 * iteration and flushing them deterministically at phase boundaries.
 */
public final class EcsCommandBuffer {

    private int[] destroyEntities = new int[64];
    private int destroyCount;

    private int[] removeEntities = new int[64];
    private ComponentStorage[] removeStores = new ComponentStorage[64];
    private int removeCount;

    public void destroyEntity(int entity) {
        if (entity == Entity.NULL_ENTITY) {
            return;
        }
        if (destroyCount == destroyEntities.length) {
            destroyEntities = Arrays.copyOf(destroyEntities, destroyEntities.length * 2);
        }
        destroyEntities[destroyCount++] = entity;
    }

    public void removeComponent(int entity, ComponentStorage store) {
        if (entity == Entity.NULL_ENTITY || store == null) {
            return;
        }
        if (removeCount == removeEntities.length) {
            int newCap = removeEntities.length * 2;
            removeEntities = Arrays.copyOf(removeEntities, newCap);
            removeStores = Arrays.copyOf(removeStores, newCap);
        }
        removeEntities[removeCount] = entity;
        removeStores[removeCount] = store;
        removeCount++;
    }

    public void flush(World world) {
        for (int i = 0; i < removeCount; i++) {
            removeStores[i].remove(removeEntities[i]);
            removeStores[i] = null;
        }
        removeCount = 0;

        for (int i = 0; i < destroyCount; i++) {
            world.destroyEntityImmediate(destroyEntities[i]);
        }
        destroyCount = 0;
    }

    public int pendingCount() {
        return destroyCount + removeCount;
    }
}
