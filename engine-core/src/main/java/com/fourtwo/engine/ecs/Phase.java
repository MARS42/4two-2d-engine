package com.fourtwo.engine.ecs;

/**
 * Ordered execution phases enforced by {@link SystemScheduler}.
 */
public enum Phase {
    INPUT,
    FIXED_UPDATE,
    POST_UPDATE,
    RENDER
}
