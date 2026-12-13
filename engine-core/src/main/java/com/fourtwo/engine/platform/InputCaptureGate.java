package com.fourtwo.engine.platform;

/**
 * Shared gate controlled by debug/UI layers (e.g., Dear ImGui) so gameplay systems
 * ignore pointer or keyboard input while a UI widget owns focus.
 */
public final class InputCaptureGate {

    private boolean mouseCaptured;
    private boolean keyboardCaptured;

    public boolean isMouseCaptured() {
        return mouseCaptured;
    }

    public void setMouseCaptured(boolean mouseCaptured) {
        this.mouseCaptured = mouseCaptured;
    }

    public boolean isKeyboardCaptured() {
        return keyboardCaptured;
    }

    public void setKeyboardCaptured(boolean keyboardCaptured) {
        this.keyboardCaptured = keyboardCaptured;
    }
}
