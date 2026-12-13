package com.fourtwo.engine.ecs;

import java.util.Arrays;

/**
 * Allocates and recycles packed {@link Entity} IDs without heap churn.
 */
public final class EntityManager {

    private int[] generations;
    private int[] freeList;
    private int nextIndex;
    private int freeCount;
    private int activeCount;

    public EntityManager(int initialCapacity) {
        int cap = Math.max(16, initialCapacity);
        this.generations = new int[cap];
        this.freeList = new int[cap];
    }

    public int create() {
        int index;
        if (freeCount > 0) {
            index = freeList[--freeCount];
        } else {
            index = nextIndex++;
            if (index > Entity.MAX_INDEX) {
                throw new IllegalStateException("Maximum entity capacity exceeded: " + Entity.MAX_INDEX);
            }
            if (index >= generations.length) {
                generations = Arrays.copyOf(generations, Math.min(Entity.MAX_INDEX + 1, generations.length * 2));
            }
        }
        activeCount++;
        return Entity.pack(index, generations[index]);
    }

    public boolean destroy(int entity) {
        if (!isAlive(entity)) {
            return false;
        }
        int index = Entity.index(entity);
        generations[index] = (generations[index] + 1) & Entity.GEN_MASK;
        if (freeCount == freeList.length) {
            freeList = Arrays.copyOf(freeList, freeList.length * 2);
        }
        freeList[freeCount++] = index;
        activeCount--;
        return true;
    }

    public boolean isAlive(int entity) {
        if (entity == Entity.NULL_ENTITY) {
            return false;
        }
        int index = Entity.index(entity);
        return index < nextIndex && generations[index] == Entity.generation(entity);
    }

    public int activeCount() {
        return activeCount;
    }

    public int recycledCount() {
        return freeCount;
    }
}
