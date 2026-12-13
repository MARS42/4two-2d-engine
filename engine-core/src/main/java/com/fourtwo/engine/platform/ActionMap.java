package com.fourtwo.engine.platform;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Maps logical action names (e.g., {@code "dig"}, {@code "jump"}) to primitive key and mouse
 * button codes with zero heap allocations on hot-path queries.
 */
public final class ActionMap {

    private static final int KIND_DOWN = 0;
    private static final int KIND_PRESSED_FRAME = 1;
    private static final int KIND_PRESSED_TICK = 2;
    private static final int KIND_RELEASED_TICK = 3;

    private final Input input;
    private final Map<String, Binding> bindings = new HashMap<>();

    public ActionMap(Input input) {
        this.input = input;
    }

    public void bindKey(String action, int keyCode) {
        bindings.computeIfAbsent(action, k -> new Binding()).addKey(keyCode);
    }

    public void bindMouse(String action, int mouseButton) {
        bindings.computeIfAbsent(action, k -> new Binding()).addMouse(mouseButton);
    }

    public boolean isDown(String action) {
        return query(action, KIND_DOWN);
    }

    public boolean justPressedFrame(String action) {
        return query(action, KIND_PRESSED_FRAME);
    }

    public boolean justPressedTick(String action) {
        return query(action, KIND_PRESSED_TICK);
    }

    public boolean justReleasedTick(String action) {
        return query(action, KIND_RELEASED_TICK);
    }

    private boolean query(String action, int kind) {
        Binding binding = bindings.get(action);
        if (binding == null) {
            return false;
        }
        for (int i = 0; i < binding.keyCount; i++) {
            if (checkKey(binding.keys[i], kind)) {
                return true;
            }
        }
        for (int i = 0; i < binding.mouseCount; i++) {
            if (checkMouse(binding.mouseButtons[i], kind)) {
                return true;
            }
        }
        return false;
    }

    private boolean checkKey(int key, int kind) {
        return switch (kind) {
            case KIND_DOWN -> input.isKeyDown(key);
            case KIND_PRESSED_FRAME -> input.isKeyJustPressedFrame(key);
            case KIND_PRESSED_TICK -> input.isKeyJustPressedTick(key);
            case KIND_RELEASED_TICK -> input.isKeyJustReleasedTick(key);
            default -> false;
        };
    }

    private boolean checkMouse(int button, int kind) {
        return switch (kind) {
            case KIND_DOWN -> input.isMouseDown(button);
            case KIND_PRESSED_FRAME -> input.isMouseJustPressedFrame(button);
            case KIND_PRESSED_TICK -> input.isMouseJustPressedTick(button);
            case KIND_RELEASED_TICK -> input.isMouseJustReleasedTick(button);
            default -> false;
        };
    }

    private static final class Binding {
        int[] keys = new int[4];
        int keyCount;
        int[] mouseButtons = new int[2];
        int mouseCount;

        void addKey(int key) {
            for (int i = 0; i < keyCount; i++) {
                if (keys[i] == key) {
                    return;
                }
            }
            if (keyCount == keys.length) {
                keys = Arrays.copyOf(keys, keys.length * 2);
            }
            keys[keyCount++] = key;
        }

        void addMouse(int button) {
            for (int i = 0; i < mouseCount; i++) {
                if (mouseButtons[i] == button) {
                    return;
                }
            }
            if (mouseCount == mouseButtons.length) {
                mouseButtons = Arrays.copyOf(mouseButtons, mouseButtons.length * 2);
            }
            mouseButtons[mouseCount++] = button;
        }
    }
}
