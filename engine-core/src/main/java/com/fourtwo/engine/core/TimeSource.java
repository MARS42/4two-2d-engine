package com.fourtwo.engine.core;

/**
 * Monotonic nanosecond clock abstraction enabling deterministic headless loop testing.
 */
@FunctionalInterface
public interface TimeSource {
    long nanoTime();
}
