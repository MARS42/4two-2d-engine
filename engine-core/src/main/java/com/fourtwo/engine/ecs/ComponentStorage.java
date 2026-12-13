package com.fourtwo.engine.ecs;

/**
 * Common storage contract shared by SoA fast-path stores and pooled component stores.
 */
public interface ComponentStorage {

    boolean has(int entity);

    boolean remove(int entity);

    int size();

    int entityAtDense(int denseIdx);

    int denseIndexOf(int entity);

    void forEachEntity(EntityConsumer consumer);
}
