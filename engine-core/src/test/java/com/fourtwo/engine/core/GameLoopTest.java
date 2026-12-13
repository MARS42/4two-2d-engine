package com.fourtwo.engine.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameLoopTest {

    private static final double FIXED_DT = 1.0 / 60.0;
    private static final double MAX_FRAME_DT = 0.25;

    private static final class FakeClock implements TimeSource {
        long nanos;

        @Override
        public long nanoTime() {
            return nanos;
        }

        void advanceMillis(double ms) {
            nanos += Math.round(ms * 1_000_000.0);
        }
    }

    private static final class RecordingCallbacks implements LoopCallbacks {
        final List<String> order = new ArrayList<>();
        int inputCount;
        int fixedTickCount;
        int renderCount;
        float lastAlpha;

        @Override
        public void onInput(float frameDt) {
            inputCount++;
            order.add("INPUT");
        }

        @Override
        public void onPreTick() {
            order.add("PRE_TICK");
        }

        @Override
        public void onFixedUpdate(double fixedDt) {
            fixedTickCount++;
            order.add("FIXED_UPDATE");
        }

        @Override
        public void onPostUpdate(double fixedDt) {
            order.add("POST_UPDATE");
        }

        @Override
        public void onPostTick() {
            order.add("POST_TICK");
        }

        @Override
        public void onRender(float alpha) {
            renderCount++;
            lastAlpha = alpha;
            order.add("RENDER");
        }

        @Override
        public void onEndFrame() {
            order.add("END_FRAME");
        }
    }

    @Test
    void subStepFrameRunsZeroTicksAndProducesAlpha() {
        FakeClock clock = new FakeClock();
        GameLoop loop = new GameLoop(clock, FIXED_DT, MAX_FRAME_DT);
        RecordingCallbacks cb = new RecordingCallbacks();

        clock.advanceMillis(8.0);
        loop.stepFrame(cb);

        assertEquals(1, cb.inputCount);
        assertEquals(0, cb.fixedTickCount);
        assertEquals(1, cb.renderCount);
        assertEquals(0.48f, cb.lastAlpha, 0.01f);
        assertEquals(List.of("INPUT", "RENDER", "END_FRAME"), cb.order);
    }

    @Test
    void fiftyMillisExecutesThreeFixedTicksInOrder() {
        FakeClock clock = new FakeClock();
        GameLoop loop = new GameLoop(clock, FIXED_DT, MAX_FRAME_DT);
        RecordingCallbacks cb = new RecordingCallbacks();

        clock.advanceMillis(50.0);
        loop.stepFrame(cb);

        assertEquals(3, cb.fixedTickCount);
        assertEquals(1, cb.renderCount);
        assertTrue(cb.lastAlpha >= 0.0f && cb.lastAlpha < 0.01f);
        assertEquals(List.of(
                "INPUT",
                "PRE_TICK", "FIXED_UPDATE", "POST_UPDATE", "POST_TICK",
                "PRE_TICK", "FIXED_UPDATE", "POST_UPDATE", "POST_TICK",
                "PRE_TICK", "FIXED_UPDATE", "POST_UPDATE", "POST_TICK",
                "RENDER", "END_FRAME"
        ), cb.order);
    }

    @Test
    void hugeDeltaIsClampedToPreventSpiralOfDeath() {
        FakeClock clock = new FakeClock();
        GameLoop loop = new GameLoop(clock, FIXED_DT, MAX_FRAME_DT);
        RecordingCallbacks cb = new RecordingCallbacks();

        // 2.0 seconds clamped to 0.25s => floor(0.25 / (1/60)) = 15 ticks
        clock.advanceMillis(2000.0);
        loop.stepFrame(cb);

        assertEquals(15, cb.fixedTickCount);
        assertEquals(15, loop.stats().fixedTicksLastFrame());
    }

    @Test
    void pauseStopsTicksAndSingleStepAdvancesExactlyOneTick() {
        FakeClock clock = new FakeClock();
        GameLoop loop = new GameLoop(clock, FIXED_DT, MAX_FRAME_DT);
        RecordingCallbacks cb = new RecordingCallbacks();

        loop.setPaused(true);
        clock.advanceMillis(50.0);
        loop.stepFrame(cb);

        assertEquals(0, cb.fixedTickCount);
        assertEquals(1.0f, cb.lastAlpha, 1e-6f);

        loop.stepOneTick();
        clock.advanceMillis(16.0);
        loop.stepFrame(cb);

        assertEquals(1, cb.fixedTickCount);
        assertTrue(loop.isPaused());

        // Subsequent frame while still paused executes 0 ticks again.
        clock.advanceMillis(30.0);
        loop.stepFrame(cb);
        assertEquals(1, cb.fixedTickCount);
    }
}
