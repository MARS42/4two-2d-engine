package com.fourtwo.engine.core;

import com.fourtwo.engine.platform.ActionMap;
import com.fourtwo.engine.platform.Input;
import com.fourtwo.engine.platform.Window;

/**
 * Top-level engine runtime owner wiring {@link Window}, {@link Input}, {@link ActionMap},
 * and {@link GameLoop} with deterministic resource teardown.
 */
public final class Application {

    private final EngineConfig config;

    public Application(EngineConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("config must not be null");
        }
        this.config = config;
    }

    public void run(RuntimeHooks hooks) {
        try (Window window = new Window(config.windowConfig())) {
            Input input = new Input();
            input.installCallbacks(window.handle());
            ActionMap actions = new ActionMap(input);
            GameLoop loop = new GameLoop(new SystemTimeSource(), config.fixedDtSeconds(), config.maxFrameDtSeconds());

            hooks.onInit(window, input, actions, loop);
            try {
                int maxFrames = config.maxSmokeFrames();
                loop.run(
                        () -> !window.shouldClose() && (maxFrames <= 0 || loop.stats().totalFrames() < maxFrames),
                        new LoopCallbacks() {
                            @Override
                            public void onInput(float frameDt) {
                                window.pollEvents();
                                hooks.onInput(frameDt);
                            }

                            @Override
                            public void onPreTick() {
                                hooks.onPreTick();
                            }

                            @Override
                            public void onFixedUpdate(double fixedDt) {
                                hooks.onFixedUpdate(fixedDt);
                            }

                            @Override
                            public void onPostUpdate(double fixedDt) {
                                hooks.onPostUpdate(fixedDt);
                            }

                            @Override
                            public void onPostTick() {
                                hooks.onPostTick();
                                input.endTick();
                            }

                            @Override
                            public void onRender(float alpha) {
                                hooks.onRender(alpha);
                                window.swapBuffers();
                            }

                            @Override
                            public void onEndFrame() {
                                hooks.onEndFrame();
                                input.endFrame();
                            }
                        }
                );
            } finally {
                hooks.onDispose();
            }
        }
    }

    public interface RuntimeHooks {
        void onInit(Window window, Input input, ActionMap actions, GameLoop loop);

        void onInput(float frameDt);

        void onPreTick();

        void onFixedUpdate(double fixedDt);

        void onPostUpdate(double fixedDt);

        void onPostTick();

        void onRender(float alpha);

        void onEndFrame();

        void onDispose();
    }
}
