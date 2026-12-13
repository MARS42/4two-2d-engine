package com.fourtwo.engine.platform;

import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RELEASE;
import static org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback;
import static org.lwjgl.glfw.GLFW.glfwSetKeyCallback;
import static org.lwjgl.glfw.GLFW.glfwSetMouseButtonCallback;
import static org.lwjgl.glfw.GLFW.glfwSetScrollCallback;

/**
 * Allocation-free input state tracker maintaining separate frame-latched edges (for UI/camera)
 * and tick-latched edges (for fixed-timestep simulation so high-Hz 0-tick frames never drop input).
 */
public final class Input {

    public static final int MAX_KEYS = 512;
    public static final int MAX_MOUSE_BUTTONS = 16;

    private final InputCaptureGate captureGate = new InputCaptureGate();

    private final boolean[] keysDown = new boolean[MAX_KEYS];
    private final boolean[] keysPressedFrame = new boolean[MAX_KEYS];
    private final boolean[] keysReleasedFrame = new boolean[MAX_KEYS];
    private final boolean[] keysPressedTick = new boolean[MAX_KEYS];
    private final boolean[] keysReleasedTick = new boolean[MAX_KEYS];

    private final boolean[] mouseDown = new boolean[MAX_MOUSE_BUTTONS];
    private final boolean[] mousePressedFrame = new boolean[MAX_MOUSE_BUTTONS];
    private final boolean[] mouseReleasedFrame = new boolean[MAX_MOUSE_BUTTONS];
    private final boolean[] mousePressedTick = new boolean[MAX_MOUSE_BUTTONS];
    private final boolean[] mouseReleasedTick = new boolean[MAX_MOUSE_BUTTONS];

    private double mouseX;
    private double mouseY;
    private double scrollDeltaX;
    private double scrollDeltaY;

    public InputCaptureGate captureGate() {
        return captureGate;
    }

    /**
     * Installs GLFW input callbacks onto {@code windowHandle}. Must be invoked before
     * initializing ImGui's GLFW backend so ImGui chains callbacks cleanly.
     */
    public void installCallbacks(long windowHandle) {
        glfwSetKeyCallback(windowHandle, (win, key, scancode, action, mods) -> onKeyEvent(key, action));
        glfwSetMouseButtonCallback(windowHandle, (win, button, action, mods) -> onMouseButtonEvent(button, action));
        glfwSetCursorPosCallback(windowHandle, (win, xpos, ypos) -> onCursorPos(xpos, ypos));
        glfwSetScrollCallback(windowHandle, (win, xoffset, yoffset) -> onScroll(xoffset, yoffset));
    }

    public void onKeyEvent(int key, int action) {
        if (key < 0 || key >= MAX_KEYS) {
            return;
        }
        if (action == GLFW_PRESS) {
            keysDown[key] = true;
            keysPressedFrame[key] = true;
            keysPressedTick[key] = true;
        } else if (action == GLFW_RELEASE) {
            keysDown[key] = false;
            keysReleasedFrame[key] = true;
            keysReleasedTick[key] = true;
        }
    }

    public void onMouseButtonEvent(int button, int action) {
        if (button < 0 || button >= MAX_MOUSE_BUTTONS) {
            return;
        }
        if (action == GLFW_PRESS) {
            mouseDown[button] = true;
            mousePressedFrame[button] = true;
            mousePressedTick[button] = true;
        } else if (action == GLFW_RELEASE) {
            mouseDown[button] = false;
            mouseReleasedFrame[button] = true;
            mouseReleasedTick[button] = true;
        }
    }

    public void onCursorPos(double xpos, double ypos) {
        this.mouseX = xpos;
        this.mouseY = ypos;
    }

    public void onScroll(double xoffset, double yoffset) {
        this.scrollDeltaX += xoffset;
        this.scrollDeltaY += yoffset;
    }

    public void endFrame() {
        clearArray(keysPressedFrame);
        clearArray(keysReleasedFrame);
        clearArray(mousePressedFrame);
        clearArray(mouseReleasedFrame);
        scrollDeltaX = 0.0;
        scrollDeltaY = 0.0;
    }

    public void endTick() {
        clearArray(keysPressedTick);
        clearArray(keysReleasedTick);
        clearArray(mousePressedTick);
        clearArray(mouseReleasedTick);
    }

    public boolean isKeyDown(int key) {
        return !captureGate.isKeyboardCaptured() && key >= 0 && key < MAX_KEYS && keysDown[key];
    }

    public boolean isKeyJustPressedFrame(int key) {
        return !captureGate.isKeyboardCaptured() && key >= 0 && key < MAX_KEYS && keysPressedFrame[key];
    }

    public boolean isKeyJustReleasedFrame(int key) {
        return !captureGate.isKeyboardCaptured() && key >= 0 && key < MAX_KEYS && keysReleasedFrame[key];
    }

    public boolean isKeyJustPressedTick(int key) {
        return !captureGate.isKeyboardCaptured() && key >= 0 && key < MAX_KEYS && keysPressedTick[key];
    }

    public boolean isKeyJustReleasedTick(int key) {
        return !captureGate.isKeyboardCaptured() && key >= 0 && key < MAX_KEYS && keysReleasedTick[key];
    }

    public boolean isMouseDown(int button) {
        return !captureGate.isMouseCaptured() && button >= 0 && button < MAX_MOUSE_BUTTONS && mouseDown[button];
    }

    public boolean isMouseJustPressedFrame(int button) {
        return !captureGate.isMouseCaptured() && button >= 0 && button < MAX_MOUSE_BUTTONS && mousePressedFrame[button];
    }

    public boolean isMouseJustReleasedFrame(int button) {
        return !captureGate.isMouseCaptured() && button >= 0 && button < MAX_MOUSE_BUTTONS && mouseReleasedFrame[button];
    }

    public boolean isMouseJustPressedTick(int button) {
        return !captureGate.isMouseCaptured() && button >= 0 && button < MAX_MOUSE_BUTTONS && mousePressedTick[button];
    }

    public boolean isMouseJustReleasedTick(int button) {
        return !captureGate.isMouseCaptured() && button >= 0 && button < MAX_MOUSE_BUTTONS && mouseReleasedTick[button];
    }

    public float mouseX() {
        return (float) mouseX;
    }

    public float mouseY() {
        return (float) mouseY;
    }

    public double scrollDeltaX() {
        return captureGate.isMouseCaptured() ? 0.0 : scrollDeltaX;
    }

    public double scrollDeltaY() {
        return captureGate.isMouseCaptured() ? 0.0 : scrollDeltaY;
    }

    private static void clearArray(boolean[] array) {
        for (int i = 0; i < array.length; i++) {
            array[i] = false;
        }
    }
}
