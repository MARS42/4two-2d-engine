package com.fourtwo.engine.core;

/**
 * Default {@link TimeSource} backed by {@link System#nanoTime()}.
 */
public final class SystemTimeSource implements TimeSource {

    @Override
    public long nanoTime() {
        return System.nanoTime();
    }
}
