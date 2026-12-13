package com.fourtwo.engine.ecs;

/**
 * Primitive callback invoked during ECS queries without boxing {@code int} entities.
 */
@FunctionalInterface
public interface EntityConsumer {
    void accept(int entity);
}
