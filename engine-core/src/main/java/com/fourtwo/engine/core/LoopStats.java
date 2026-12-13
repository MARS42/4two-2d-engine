package com.fourtwo.engine.core;

/**
 * Mutable zero-allocation runtime metrics updated by {@link GameLoop}.
 */
public final class LoopStats {

    private int fps;
    private double lastFrameMs;
    private int fixedTicksLastFrame;
    private long totalTicks;
    private long totalFrames;
    private float lastAlpha;
    private double timeScale = 1.0;
    private boolean paused;

    void recordFrame(int fps, double lastFrameMs, int fixedTicksLastFrame, float lastAlpha, double timeScale, boolean paused) {
        this.fps = fps;
        this.lastFrameMs = lastFrameMs;
        this.fixedTicksLastFrame = fixedTicksLastFrame;
        this.totalTicks += fixedTicksLastFrame;
        this.totalFrames++;
        this.lastAlpha = lastAlpha;
        this.timeScale = timeScale;
        this.paused = paused;
    }

    public int fps() {
        return fps;
    }

    public double lastFrameMs() {
        return lastFrameMs;
    }

    public int fixedTicksLastFrame() {
        return fixedTicksLastFrame;
    }

    public long totalTicks() {
        return totalTicks;
    }

    public long totalFrames() {
        return totalFrames;
    }

    public float lastAlpha() {
        return lastAlpha;
    }

    public double timeScale() {
        return timeScale;
    }

    public boolean isPaused() {
        return paused;
    }
}
