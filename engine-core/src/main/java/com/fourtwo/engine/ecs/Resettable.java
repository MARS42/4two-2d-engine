package com.fourtwo.engine.ecs;

/**
 * Contract for pooled mutable ECS components and EventBus payloads so instances can be
 * reused across ticks with zero heap allocations.
 */
@FunctionalInterface
public interface Resettable {
    void reset();
}
