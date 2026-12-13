package com.fourtwo.engine.ecs;

/**
 * Packed 32-bit entity handle: 20-bit index (up to 1,048,575 slots) + 12-bit generation
 * (4,096 recycle generations per slot). {@link #NULL_ENTITY} ({@code -1}) is never produced by {@link #pack}.
 */
public final class Entity {

    public static final int NULL_ENTITY = -1;
    public static final int INDEX_BITS = 20;
    public static final int INDEX_MASK = (1 << INDEX_BITS) - 1;
    public static final int MAX_INDEX = INDEX_MASK - 1;
    public static final int GEN_SHIFT = INDEX_BITS;
    public static final int GEN_MASK = (1 << 12) - 1;

    private Entity() {
    }

    public static int pack(int index, int generation) {
        if (index < 0 || index > MAX_INDEX) {
            throw new IllegalArgumentException("Entity index out of range: " + index);
        }
        return ((generation & GEN_MASK) << GEN_SHIFT) | (index & INDEX_MASK);
    }

    public static int index(int entity) {
        return entity & INDEX_MASK;
    }

    public static int generation(int entity) {
        return (entity >>> GEN_SHIFT) & GEN_MASK;
    }
}
