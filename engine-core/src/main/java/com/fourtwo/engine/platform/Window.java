package com.fourtwo.engine.platform;

import org.lwjgl.glfw.Callbacks;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.Callback;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;

import static org.lwjgl.glfw.GLFW.GLFW_COCOA_RETINA_FRAMEBUFFER;
import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MAJOR;
import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MINOR;
import static org.lwjgl.glfw.GLFW.GLFW_FALSE;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_CORE_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_DEBUG_CONTEXT;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_FORWARD_COMPAT;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_PLATFORM;
import static org.lwjgl.glfw.GLFW.GLFW_PLATFORM_WAYLAND;
import static org.lwjgl.glfw.GLFW.GLFW_PLATFORM_X11;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZABLE;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.GLFW_VISIBLE;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDefaultWindowHints;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetFramebufferSize;
import static org.lwjgl.glfw.GLFW.glfwGetPlatform;
import static org.lwjgl.glfw.GLFW.glfwGetWindowSize;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwInitHint;
import static org.lwjgl.glfw.GLFW.glfwMakeContextCurrent;
import static org.lwjgl.glfw.GLFW.glfwPlatformSupported;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSetErrorCallback;
import static org.lwjgl.glfw.GLFW.glfwSetFramebufferSizeCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowPos;
import static org.lwjgl.glfw.GLFW.glfwSetWindowShouldClose;
import static org.lwjgl.glfw.GLFW.glfwSetWindowSizeCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowTitle;
import static org.lwjgl.glfw.GLFW.glfwSwapBuffers;
import static org.lwjgl.glfw.GLFW.glfwSwapInterval;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import static org.lwjgl.opengl.GL11.glViewport;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * Encapsulates GLFW window lifecycle and an OpenGL 3.3 Core context compatible with
 * Linux (Wayland/X11), Windows, and macOS (Retina & forward-compatible core profile).
 */
public final class Window implements AutoCloseable {

    private final long handle;
    private final boolean debugGl;
    private final GLFWErrorCallback errorCallback;
    private final Callback glDebugCallback;

    private int logicalWidth;
    private int logicalHeight;
    private int framebufferWidth;
    private int framebufferHeight;
    private boolean closed;

    public Window(WindowConfig config) {
        this.debugGl = config.debugGl();
        this.errorCallback = GLFWErrorCallback.createPrint(System.err);
        this.errorCallback.set();

        configureGlfwPlatformHint();

        if (!glfwInit()) {
            this.errorCallback.free();
            throw new IllegalStateException("Failed to initialize GLFW");
        }

        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        glfwWindowHint(GLFW_COCOA_RETINA_FRAMEBUFFER, GLFW_TRUE);
        glfwWindowHint(GLFW_VISIBLE, config.visible() ? GLFW_TRUE : GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, config.resizable() ? GLFW_TRUE : GLFW_FALSE);
        if (config.debugGl()) {
            glfwWindowHint(GLFW_OPENGL_DEBUG_CONTEXT, GLFW_TRUE);
        }

        this.handle = glfwCreateWindow(config.width(), config.height(), config.title(), NULL, NULL);
        if (this.handle == NULL) {
            glfwTerminate();
            glfwSetErrorCallback(null);
            this.errorCallback.free();
            throw new IllegalStateException("Failed to create GLFW OpenGL 3.3 Core window");
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer lw = stack.mallocInt(1);
            IntBuffer lh = stack.mallocInt(1);
            IntBuffer fbw = stack.mallocInt(1);
            IntBuffer fbh = stack.mallocInt(1);
            glfwGetWindowSize(this.handle, lw, lh);
            glfwGetFramebufferSize(this.handle, fbw, fbh);
            this.logicalWidth = Math.max(1, lw.get(0));
            this.logicalHeight = Math.max(1, lh.get(0));
            this.framebufferWidth = Math.max(1, fbw.get(0));
            this.framebufferHeight = Math.max(1, fbh.get(0));
        }

        glfwSetWindowSizeCallback(this.handle, (win, width, height) -> {
            this.logicalWidth = Math.max(1, width);
            this.logicalHeight = Math.max(1, height);
        });

        glfwSetFramebufferSizeCallback(this.handle, (win, width, height) -> {
            this.framebufferWidth = Math.max(1, width);
            this.framebufferHeight = Math.max(1, height);
            glViewport(0, 0, this.framebufferWidth, this.framebufferHeight);
        });

        glfwMakeContextCurrent(this.handle);
        glfwSwapInterval(config.vsync() ? 1 : 0);
        GL.createCapabilities();
        glViewport(0, 0, this.framebufferWidth, this.framebufferHeight);
        this.glDebugCallback = GlDebug.installIfSupported(config.debugGl());
        GlDebug.checkError(config.debugGl(), "Window initialization");
    }

    public long handle() {
        return handle;
    }

    public boolean isDebugGl() {
        return debugGl;
    }

    public int logicalWidth() {
        return logicalWidth;
    }

    public int logicalHeight() {
        return logicalHeight;
    }

    public int framebufferWidth() {
        return framebufferWidth;
    }

    public int framebufferHeight() {
        return framebufferHeight;
    }

    public void pollEvents() {
        glfwPollEvents();
    }

    public void swapBuffers() {
        glfwSwapBuffers(handle);
    }

    public boolean shouldClose() {
        return glfwWindowShouldClose(handle);
    }

    public void requestClose() {
        glfwSetWindowShouldClose(handle, true);
    }

    public void setTitle(String title) {
        glfwSetWindowTitle(handle, title);
    }

    /**
     * Moves the window when supported by the windowing backend. Wayland prohibits
     * client-initiated window positioning and is treated as a safe no-op.
     */
    public void setPosition(int x, int y) {
        if (glfwGetPlatform() != GLFW_PLATFORM_WAYLAND) {
            glfwSetWindowPos(handle, x, y);
        }
    }

    /**
     * On Linux sessions running both Wayland and XWayland, prefer X11 by default so
     * native window decorations work reliably even when Wayland {@code libdecor} plugins
     * fail to initialize. Override with {@code -Dengine.glfw.platform=wayland|x11|auto}.
     */
    private static void configureGlfwPlatformHint() {
        String osName = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (!osName.contains("linux")) {
            return;
        }
        String mode = System.getProperty("engine.glfw.platform", "auto").toLowerCase(java.util.Locale.ROOT);
        if ("wayland".equals(mode) && glfwPlatformSupported(GLFW_PLATFORM_WAYLAND)) {
            glfwInitHint(GLFW_PLATFORM, GLFW_PLATFORM_WAYLAND);
            return;
        }
        if ("x11".equals(mode) && glfwPlatformSupported(GLFW_PLATFORM_X11)) {
            glfwInitHint(GLFW_PLATFORM, GLFW_PLATFORM_X11);
            return;
        }
        String waylandDisplay = System.getenv("WAYLAND_DISPLAY");
        String x11Display = System.getenv("DISPLAY");
        if (waylandDisplay != null && !waylandDisplay.isBlank()
                && x11Display != null && !x11Display.isBlank()
                && glfwPlatformSupported(GLFW_PLATFORM_X11)) {
            glfwInitHint(GLFW_PLATFORM, GLFW_PLATFORM_X11);
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (glDebugCallback != null) {
            glDebugCallback.free();
        }
        Callbacks.glfwFreeCallbacks(handle);
        glfwDestroyWindow(handle);
        glfwTerminate();
        glfwSetErrorCallback(null);
        errorCallback.free();
    }
}
