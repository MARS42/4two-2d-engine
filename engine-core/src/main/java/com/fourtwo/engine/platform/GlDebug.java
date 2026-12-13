package com.fourtwo.engine.platform;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLDebugMessageCallback;
import org.lwjgl.opengl.KHRDebug;
import org.lwjgl.system.Callback;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL11.GL_NO_ERROR;
import static org.lwjgl.opengl.GL11.glEnable;
import static org.lwjgl.opengl.GL11.glGetError;

/**
 * Cross-platform OpenGL diagnostic helper. Uses {@code GL_KHR_debug} when supported
 * (Linux/Windows) and falls back cleanly to {@code glGetError()} assertions (macOS).
 */
public final class GlDebug {

    private GlDebug() {
    }

    /**
     * Installs an OpenGL debug callback if debug mode is active and the driver exposes
     * {@code GL_KHR_debug}. Caller owns and must free the returned callback handle if non-null.
     */
    public static Callback installIfSupported(boolean debugEnabled) {
        if (!debugEnabled || !GL.getCapabilities().GL_KHR_debug) {
            return null;
        }
        glEnable(KHRDebug.GL_DEBUG_OUTPUT);
        glEnable(KHRDebug.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        GLDebugMessageCallback callback = GLDebugMessageCallback.create((source, type, id, severity, length, message, userParam) -> {
            if (severity == KHRDebug.GL_DEBUG_SEVERITY_NOTIFICATION) {
                return;
            }
            String text = GLDebugMessageCallback.getMessage(length, message);
            System.err.printf("[GL_KHR_debug] severity=0x%X type=0x%X id=%d: %s%n", severity, type, id, text);
        });
        KHRDebug.glDebugMessageCallback(callback, MemoryUtil.NULL);
        return callback;
    }

    /**
     * Drains {@code glGetError()} when {@code debugEnabled} is true and throws if an error occurred.
     */
    public static void checkError(boolean debugEnabled, String context) {
        if (!debugEnabled) {
            return;
        }
        int err = glGetError();
        if (err != GL_NO_ERROR) {
            StringBuilder errors = new StringBuilder();
            errors.append("0x").append(Integer.toHexString(err));
            while ((err = glGetError()) != GL_NO_ERROR) {
                errors.append(", 0x").append(Integer.toHexString(err));
            }
            throw new IllegalStateException("OpenGL error during " + context + ": " + errors);
        }
    }
}
