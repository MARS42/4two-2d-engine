package com.fourtwo.engine.debug;

import com.fourtwo.engine.core.GameLoop;
import com.fourtwo.engine.core.LoopStats;
import com.fourtwo.engine.ecs.SystemScheduler;
import com.fourtwo.engine.ecs.World;
import com.fourtwo.engine.events.EventBus;
import com.fourtwo.engine.events.EventChannel;
import com.fourtwo.engine.graphics.RenderStats;
import imgui.ImGui;
import imgui.flag.ImGuiCond;

/**
 * Live Dear ImGui diagnostic panel displaying frame/tick stats, ECS system timings,
 * draw call metrics, EventBus throughput, and fixed-timestep transport controls.
 */
public final class EngineDebugPanel {

    private final float[] timeScaleSlider = {1.0f};

    public void render(GameLoop loop, World world, RenderStats renderStats) {
        ImGui.setNextWindowPos(16.0f, 16.0f, ImGuiCond.FirstUseEver);
        ImGui.setNextWindowSize(340.0f, 400.0f, ImGuiCond.FirstUseEver);

        if (ImGui.begin("Engine Core Telemetry")) {
            LoopStats stats = loop.stats();
            ImGui.text("FPS: " + stats.fps() + " (" + formatMs(stats.lastFrameMs()) + " ms)");
            ImGui.text("Ticks/Frame: " + stats.fixedTicksLastFrame() + " | Total Ticks: " + stats.totalTicks());
            ImGui.text("Alpha: " + formatFloat(stats.lastAlpha()));

            ImGui.separator();
            boolean paused = loop.isPaused();
            if (ImGui.button(paused ? "Resume" : "Pause")) {
                loop.setPaused(!paused);
            }
            ImGui.sameLine();
            if (ImGui.button("Step 1 Tick")) {
                loop.stepOneTick();
            }
            timeScaleSlider[0] = (float) loop.timeScale();
            if (ImGui.sliderFloat("Time Scale", timeScaleSlider, 0.0f, 2.0f, "%.2fx")) {
                loop.setTimeScale(timeScaleSlider[0]);
            }

            ImGui.separator();
            ImGui.text("Entities: " + world.activeEntityCount() + " active, " + world.recycledEntityCount() + " recycled");
            ImGui.text("Renderer: " + renderStats.drawCalls() + " draw calls, " + renderStats.quadCount() + " quads");

            ImGui.separator();
            ImGui.text("Systems (ms):");
            SystemScheduler scheduler = world.scheduler();
            for (int i = 0, n = scheduler.systemCount(); i < n; i++) {
                double ms = scheduler.systemDurationNs(i) / 1_000_000.0;
                ImGui.text("  [" + scheduler.systemPhase(i) + "] " + scheduler.systemName(i) + ": " + formatMs(ms) + " ms");
            }

            ImGui.separator();
            EventBus events = world.events();
            ImGui.text("Events: tick=" + events.totalEventsLastTick() + ", frame=" + events.totalEventsLastFrame());
            for (int i = 0, n = events.channelCount(); i < n; i++) {
                EventChannel<?> ch = events.channelAt(i);
                ImGui.text("  " + ch.eventType().getSimpleName() + " (" + ch.lifetime() + "): " + ch.lastSwappedCount());
            }
        }
        ImGui.end();
    }

    private static String formatMs(double value) {
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }

    private static String formatFloat(float value) {
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }
}
