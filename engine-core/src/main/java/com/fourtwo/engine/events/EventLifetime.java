package com.fourtwo.engine.events;

/**
 * Defines when an event channel swaps its double buffers.
 * <ul>
 *   <li>{@link #TICK}: swaps at fixed-tick boundaries so events emitted from high-Hz input frames are never dropped on 0-tick frames.</li>
 *   <li>{@link #FRAME}: swaps once per render frame for UI, debug, and window resize events.</li>
 * </ul>
 */
public enum EventLifetime {
    TICK,
    FRAME
}
