package com.fourtwo.engine.platform;

/**
 * Immutable configuration for creating a GLFW/OpenGL window.
 */
public record WindowConfig(
        String title,
        int width,
        int height,
        boolean vsync,
        boolean debugGl,
        boolean resizable,
        boolean visible
) {
    public WindowConfig {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Window title must not be blank");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Window dimensions must be positive");
        }
    }

    public static WindowConfig defaults(String title, int width, int height) {
        return new WindowConfig(title, width, height, true, true, true, true);
    }
}
