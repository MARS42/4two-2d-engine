package com.fourtwo.engine.debug;

import com.fourtwo.engine.platform.InputCaptureGate;
import com.fourtwo.engine.platform.Window;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.gl3.ImGuiImplGl3;
import imgui.glfw.ImGuiImplGlfw;
import org.lwjgl.glfw.GLFWMonitorCallback;

import static org.lwjgl.glfw.GLFW.glfwSetMonitorCallback;

/**
 * Dear ImGui lifecycle wrapper using OpenGL 3.3 Core ({@code #version 330 core}) and
 * chaining GLFW callbacks after {@link com.fourtwo.engine.platform.Input}.
 */
public final class ImGuiLayer implements AutoCloseable {

    private final ImGuiImplGlfw imGuiGlfw = new ImGuiImplGlfw();
    private final ImGuiImplGl3 imGuiGl3 = new ImGuiImplGl3();
    private boolean closed;

    /**
     * Initializes ImGui context and backends. MUST be invoked after
     * {@link com.fourtwo.engine.platform.Input#installCallbacks(long)} so GLFW callbacks chain.
     */
    public ImGuiLayer(Window window) {
        ImGui.createContext();
        ImGuiIO io = ImGui.getIO();
        io.setIniFilename(null);
        // Pass installCallbacks=false and call installCallbacks() afterwards to work around an
        // upstream imgui-java 1.92.7.1 initImpl() duplicate glfwSetMonitorCallback() leak.
        if (!imGuiGlfw.init(window.handle(), false)) {
            ImGui.destroyContext();
            throw new IllegalStateException("Failed to initialize ImGuiImplGlfw");
        }
        imGuiGlfw.installCallbacks(window.handle());
        if (!imGuiGl3.init("#version 330 core")) {
            imGuiGlfw.shutdown();
            ImGui.destroyContext();
            throw new IllegalStateException("Failed to initialize ImGuiImplGl3 (#version 330 core)");
        }
    }

    public void beginFrame(InputCaptureGate captureGate) {
        imGuiGl3.newFrame();
        imGuiGlfw.newFrame();
        ImGui.newFrame();
        if (captureGate != null) {
            ImGuiIO io = ImGui.getIO();
            captureGate.setMouseCaptured(io.getWantCaptureMouse());
            captureGate.setKeyboardCaptured(io.getWantCaptureKeyboard());
        }
    }

    public void endFrame() {
        ImGui.render();
        imGuiGl3.renderDrawData(ImGui.getDrawData());
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        imGuiGl3.shutdown();
        imGuiGlfw.shutdown();
        GLFWMonitorCallback remainingMonitorCb = glfwSetMonitorCallback(null);
        if (remainingMonitorCb != null) {
            remainingMonitorCb.free();
        }
        ImGui.destroyContext();
    }
}
