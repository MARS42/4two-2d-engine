package com.fourtwo.engine.platform;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputTest {

    private static final int KEY_SPACE = 32;
    private static final int KEY_W = 87;
    private static final int MOUSE_LEFT = 0;
    private static final int ACTION_PRESS = 1;
    private static final int ACTION_RELEASE = 0;

    @Test
    void frameAndTickEdgesRespectZeroTickAndMultiTickFrames() {
        Input input = new Input();

        input.onKeyEvent(KEY_SPACE, ACTION_PRESS);
        assertTrue(input.isKeyDown(KEY_SPACE));
        assertTrue(input.isKeyJustPressedFrame(KEY_SPACE));
        assertTrue(input.isKeyJustPressedTick(KEY_SPACE));

        // 144 Hz frame with 0 fixed ticks: frame edge clears, tick edge survives.
        input.endFrame();
        assertFalse(input.isKeyJustPressedFrame(KEY_SPACE));
        assertTrue(input.isKeyJustPressedTick(KEY_SPACE));
        assertTrue(input.isKeyDown(KEY_SPACE));

        // Another 0-tick frame: tick edge still persists until consumed by a tick.
        input.endFrame();
        assertTrue(input.isKeyJustPressedTick(KEY_SPACE));

        // First fixed tick consumes tick edge; a second catch-up tick does not re-fire.
        input.endTick();
        assertFalse(input.isKeyJustPressedTick(KEY_SPACE));
        assertTrue(input.isKeyDown(KEY_SPACE));
    }

    @Test
    void releaseEdgesTrackFrameAndTickSymmetrically() {
        Input input = new Input();

        input.onKeyEvent(KEY_W, ACTION_PRESS);
        input.endFrame();
        input.endTick();

        input.onKeyEvent(KEY_W, ACTION_RELEASE);
        assertFalse(input.isKeyDown(KEY_W));
        assertTrue(input.isKeyJustReleasedFrame(KEY_W));
        assertTrue(input.isKeyJustReleasedTick(KEY_W));

        input.endFrame();
        assertFalse(input.isKeyJustReleasedFrame(KEY_W));
        assertTrue(input.isKeyJustReleasedTick(KEY_W));

        input.endTick();
        assertFalse(input.isKeyJustReleasedTick(KEY_W));
    }

    @Test
    void inputCaptureGateBlocksGameplayMouseOrKeyboardWithoutDroppingState() {
        Input input = new Input();
        InputCaptureGate gate = input.captureGate();
        ActionMap actions = new ActionMap(input);
        actions.bindMouse("dig", MOUSE_LEFT);
        actions.bindKey("jump", KEY_SPACE);

        input.onMouseButtonEvent(MOUSE_LEFT, ACTION_PRESS);
        input.onKeyEvent(KEY_SPACE, ACTION_PRESS);

        gate.setMouseCaptured(true);
        assertFalse(input.isMouseDown(MOUSE_LEFT));
        assertFalse(input.isMouseJustPressedFrame(MOUSE_LEFT));
        assertFalse(input.isMouseJustPressedTick(MOUSE_LEFT));
        assertFalse(actions.isDown("dig"));
        assertFalse(actions.justPressedTick("dig"));

        // Keyboard remains active while only mouse is captured.
        assertTrue(input.isKeyDown(KEY_SPACE));
        assertTrue(actions.justPressedTick("jump"));

        gate.setKeyboardCaptured(true);
        assertFalse(input.isKeyDown(KEY_SPACE));
        assertFalse(actions.isDown("jump"));
        assertFalse(actions.justPressedTick("jump"));

        // Releasing the gate restores held state.
        gate.setMouseCaptured(false);
        gate.setKeyboardCaptured(false);
        assertTrue(actions.isDown("dig"));
        assertTrue(actions.isDown("jump"));
    }

    @Test
    void actionMapSupportsMultipleBindingsAndScrollAccumulation() {
        Input input = new Input();
        ActionMap actions = new ActionMap(input);
        actions.bindKey("jump", KEY_SPACE);
        actions.bindKey("jump", KEY_W);
        actions.bindMouse("dig", MOUSE_LEFT);

        input.onKeyEvent(KEY_W, ACTION_PRESS);
        assertTrue(actions.isDown("jump"));
        assertTrue(actions.justPressedFrame("jump"));
        assertTrue(actions.justPressedTick("jump"));
        assertFalse(actions.isDown("unknown"));

        input.onScroll(0.0, 1.5);
        input.onScroll(0.0, 2.0);
        assertEquals(3.5, input.scrollDeltaY(), 1e-6);

        input.endFrame();
        assertEquals(0.0, input.scrollDeltaY(), 1e-6);
    }
}
