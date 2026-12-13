package com.fourtwo.engine.core;

import java.util.function.BooleanSupplier;

/**
 * Fixed-timestep accumulator loop decoupling deterministic simulation ticks from render
 * frame rate, with spiral-of-death delta clamping, interpolation alpha, pause, and single-step.
 */
public final class GameLoop {

    public static final double DEFAULT_FIXED_DT = 1.0 / 60.0;
    public static final double DEFAULT_MAX_FRAME_DT = 0.25;

    private final TimeSource timeSource;
    private final double fixedDtSeconds;
    private final double maxFrameDtSeconds;
    private final LoopStats stats = new LoopStats();

    private long lastTimeNs;
    private double accumulator;
    private double timeScale = 1.0;
    private boolean paused;
    private boolean stepRequested;

    private double fpsTimerSec;
    private int fpsCounter;
    private int currentFps;

    public GameLoop(TimeSource timeSource, double fixedDtSeconds, double maxFrameDtSeconds) {
        if (timeSource == null) {
            throw new IllegalArgumentException("timeSource must not be null");
        }
        if (fixedDtSeconds <= 0.0) {
            throw new IllegalArgumentException("fixedDtSeconds must be positive");
        }
        if (maxFrameDtSeconds < fixedDtSeconds) {
            throw new IllegalArgumentException("maxFrameDtSeconds must be >= fixedDtSeconds");
        }
        this.timeSource = timeSource;
        this.fixedDtSeconds = fixedDtSeconds;
        this.maxFrameDtSeconds = maxFrameDtSeconds;
        this.lastTimeNs = timeSource.nanoTime();
    }

    public void run(BooleanSupplier shouldContinue, LoopCallbacks callbacks) {
        this.lastTimeNs = timeSource.nanoTime();
        while (shouldContinue.getAsBoolean()) {
            stepFrame(callbacks);
        }
    }

    public void stepFrame(LoopCallbacks callbacks) {
        long now = timeSource.nanoTime();
        double rawDt = Math.max(0.0, (now - lastTimeNs) / 1_000_000_000.0);
        lastTimeNs = now;

        double clampedDt = Math.min(rawDt, maxFrameDtSeconds);
        callbacks.onInput((float) clampedDt);

        int ticksExecuted = 0;
        if (paused) {
            if (stepRequested) {
                stepRequested = false;
                runSingleTick(callbacks);
                ticksExecuted = 1;
            }
        } else {
            accumulator += clampedDt * timeScale;
            while (accumulator >= fixedDtSeconds) {
                runSingleTick(callbacks);
                accumulator -= fixedDtSeconds;
                ticksExecuted++;
            }
        }

        float alpha = paused ? 1.0f : (float) (accumulator / fixedDtSeconds);
        callbacks.onRender(alpha);
        callbacks.onEndFrame();

        fpsTimerSec += rawDt;
        fpsCounter++;
        if (fpsTimerSec >= 1.0) {
            currentFps = (int) Math.round(fpsCounter / fpsTimerSec);
            fpsTimerSec = 0.0;
            fpsCounter = 0;
        }

        stats.recordFrame(currentFps, rawDt * 1000.0, ticksExecuted, alpha, timeScale, paused);
    }

    private void runSingleTick(LoopCallbacks callbacks) {
        callbacks.onPreTick();
        callbacks.onFixedUpdate(fixedDtSeconds);
        callbacks.onPostUpdate(fixedDtSeconds);
        callbacks.onPostTick();
    }

    public LoopStats stats() {
        return stats;
    }

    public double fixedDtSeconds() {
        return fixedDtSeconds;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
        if (!paused) {
            stepRequested = false;
        }
    }

    public void stepOneTick() {
        if (!paused) {
            paused = true;
        }
        stepRequested = true;
    }

    public double timeScale() {
        return timeScale;
    }

    public void setTimeScale(double timeScale) {
        if (timeScale < 0.0 || timeScale > 4.0) {
            throw new IllegalArgumentException("timeScale must be in [0.0, 4.0]");
        }
        this.timeScale = timeScale;
    }
}
