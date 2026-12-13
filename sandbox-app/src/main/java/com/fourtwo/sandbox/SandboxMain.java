package com.fourtwo.sandbox;

import com.fourtwo.engine.assets.AssetManager;
import com.fourtwo.engine.core.Application;
import com.fourtwo.engine.core.EngineConfig;
import com.fourtwo.engine.core.GameLoop;
import com.fourtwo.engine.debug.EngineDebugPanel;
import com.fourtwo.engine.debug.ImGuiLayer;
import com.fourtwo.engine.ecs.EngineSystem;
import com.fourtwo.engine.ecs.Phase;
import com.fourtwo.engine.ecs.Resettable;
import com.fourtwo.engine.ecs.TransformStore;
import com.fourtwo.engine.ecs.VelocityStore;
import com.fourtwo.engine.ecs.World;
import com.fourtwo.engine.events.EventLifetime;
import com.fourtwo.engine.graphics.Camera2D;
import com.fourtwo.engine.graphics.ShaderProgram;
import com.fourtwo.engine.graphics.SpriteBatch;
import com.fourtwo.engine.graphics.Texture2D;
import com.fourtwo.engine.graphics.TextureSpec;
import com.fourtwo.engine.platform.ActionMap;
import com.fourtwo.engine.platform.GlDebug;
import com.fourtwo.engine.platform.Input;
import com.fourtwo.engine.platform.Window;
import com.fourtwo.engine.platform.WindowConfig;
import org.joml.Vector2f;
import org.lwjgl.system.Configuration;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;
import static org.lwjgl.opengl.GL11.GL_BLEND;
import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.glBlendFunc;
import static org.lwjgl.opengl.GL11.glClear;
import static org.lwjgl.opengl.GL11.glClearColor;
import static org.lwjgl.opengl.GL11.glEnable;

/**
 * Sandbox scene validating fixed-timestep ECS movement, 5,000 interpolated quads in
 * {@link SpriteBatch}, {@link Camera2D} pan/zoom/picking, {@code R8UI} sub-texture updates,
 * {@link AssetManager} disposal, and the {@link ImGuiLayer} debug telemetry overlay.
 */
public final class SandboxMain {

    private static final int ENTITY_COUNT = 5_000;
    private static final int CHUNK_SIZE = 64;
    private static final float CHUNK_WORLD_X = -128.0f;
    private static final float CHUNK_WORLD_Y = -128.0f;
    private static final float CHUNK_WORLD_SIZE = 256.0f;
    private static final int DIG_HALF_SIZE = 3;
    private static final float WORLD_HALF_W = 600.0f;
    private static final float WORLD_HALF_H = 340.0f;

    public static final class DigCommandEvent implements Resettable {
        float worldX;
        float worldY;

        @Override
        public void reset() {
            worldX = 0.0f;
            worldY = 0.0f;
        }
    }

    private SandboxMain() {
    }

    public static void main(String[] args) {
        int smokeFrames = parseSmokeFrames(args);
        if (smokeFrames > 0) {
            Configuration.DEBUG_MEMORY_ALLOCATOR.set(true);
        }

        EngineConfig config = new EngineConfig(
                new WindowConfig(
                        "4two 2D Engine Sandbox (Java 25 + GL 3.3 Core)",
                        1280,
                        720,
                        true,
                        true,
                        true,
                        smokeFrames == 0
                ),
                GameLoop.DEFAULT_FIXED_DT,
                GameLoop.DEFAULT_MAX_FRAME_DT,
                smokeFrames
        );

        new Application(config).run(new SandboxRuntime(smokeFrames));
    }

    private static int parseSmokeFrames(String[] args) {
        for (String arg : args) {
            if (arg.startsWith("--smoke-frames=")) {
                return Integer.parseInt(arg.substring("--smoke-frames=".length()));
            }
        }
        return 0;
    }

    private static final class SandboxRuntime implements Application.RuntimeHooks {
        private final int smokeFrames;

        private Window window;
        private Input input;
        private ActionMap actions;
        private GameLoop loop;
        private World world;
        private Camera2D camera;
        private AssetManager assets;
        private SpriteBatch batch;
        private ShaderProgram r8uiShader;
        private Texture2D r8uiChunkTexture;
        private ByteBuffer r8uiPatchBuffer;
        private ImGuiLayer imGuiLayer;
        private EngineDebugPanel debugPanel;

        private final Vector2f cursorWorld = new Vector2f();
        private final int[] digRect = new int[4];
        private float lastMouseX;
        private float lastMouseY;
        private boolean draggingPan;
        private int lastDrawCalls;
        private int lastQuads;

        SandboxRuntime(int smokeFrames) {
            this.smokeFrames = smokeFrames;
        }

        @Override
        public void onInit(Window window, Input input, ActionMap actions, GameLoop loop) {
            this.window = window;
            this.input = input;
            this.actions = actions;
            this.loop = loop;

            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

            actions.bindKey("quit", GLFW_KEY_ESCAPE);
            actions.bindKey("pause", GLFW_KEY_SPACE);
            actions.bindMouse("dig", GLFW_MOUSE_BUTTON_LEFT);
            actions.bindMouse("pan", GLFW_MOUSE_BUTTON_RIGHT);

            this.camera = new Camera2D(window.logicalWidth(), window.logicalHeight());
            this.assets = new AssetManager();
            this.batch = assets.register("sprite-batch", new SpriteBatch(8192));
            this.r8uiShader = assets.loadShader(
                    "r8ui-palette",
                    "shaders/r8ui_palette.vert",
                    "shaders/r8ui_palette.frag"
            );

            ByteBuffer initialChunk = MemoryUtil.memAlloc(CHUNK_SIZE * CHUNK_SIZE);
            try {
                for (int y = 0; y < CHUNK_SIZE; y++) {
                    for (int x = 0; x < CHUNK_SIZE; x++) {
                        byte material = (byte) (((x / 8 + y / 8) % 2 == 0) ? 1 : 2);
                        if (y > CHUNK_SIZE - 8) {
                            material = 3;
                        }
                        initialChunk.put(material);
                    }
                }
                initialChunk.flip();
                this.r8uiChunkTexture = assets.register(
                        "r8ui-chunk",
                        new Texture2D(TextureSpec.r8ui(CHUNK_SIZE, CHUNK_SIZE), initialChunk)
                );
            } finally {
                MemoryUtil.memFree(initialChunk);
            }

            this.r8uiPatchBuffer = MemoryUtil.memAlloc(8 * 8);
            for (int i = 0; i < 64; i++) {
                this.r8uiPatchBuffer.put((byte) 3);
            }
            this.r8uiPatchBuffer.flip();
            this.r8uiChunkTexture.updateSubRegion(4, 4, 8, 8, this.r8uiPatchBuffer);

            this.imGuiLayer = new ImGuiLayer(window);
            this.debugPanel = new EngineDebugPanel();

            this.world = new World(ENTITY_COUNT + 64);
            this.world.events().register(DigCommandEvent.class, DigCommandEvent::new, EventLifetime.TICK, 64);

            for (int i = 0; i < ENTITY_COUNT; i++) {
                int entity = world.createEntity();
                float px = ((i % 100) - 50) * 11.0f;
                float py = ((i / 100) - 25) * 12.0f;
                float vx = ((i % 7) - 3) * 35.0f + 20.0f;
                float vy = ((i % 5) - 2) * 35.0f - 15.0f;
                world.transforms().add(entity, px, py, (i % 6) * 0.2f, 6.0f, 6.0f);
                world.velocities().add(entity, vx, vy);
            }

            world.scheduler().register(new EngineSystem("input-dispatch", Phase.INPUT) {
                @Override
                public void execute(World w, double dt, float alpha) {
                    if (actions.justPressedFrame("quit")) {
                        window.requestClose();
                    }
                    if (actions.justPressedFrame("pause")) {
                        loop.setPaused(!loop.isPaused());
                    }
                    double scroll = input.scrollDeltaY();
                    if (scroll != 0.0) {
                        camera.setZoom(camera.zoom() * (scroll > 0.0 ? 1.1f : 0.9f));
                    }
                    float mx = input.mouseX();
                    float my = input.mouseY();
                    if (actions.isDown("pan")) {
                        if (draggingPan) {
                            float dx = (lastMouseX - mx) / camera.zoom();
                            float dy = (my - lastMouseY) / camera.zoom();
                            camera.translate(dx, dy);
                        }
                        draggingPan = true;
                    } else {
                        draggingPan = false;
                    }
                    lastMouseX = mx;
                    lastMouseY = my;

                    camera.screenToWorld(mx, my, window.logicalWidth(), window.logicalHeight(), cursorWorld);
                    if (actions.isDown("dig") || actions.justPressedTick("dig")) {
                        DigCommandEvent evt = w.events().obtain(DigCommandEvent.class);
                        evt.worldX = cursorWorld.x;
                        evt.worldY = cursorWorld.y;
                    }
                }
            });

            world.scheduler().register(new EngineSystem("motion", Phase.FIXED_UPDATE) {
                @Override
                public void execute(World w, double dt, float alpha) {
                    TransformStore t = w.transforms();
                    VelocityStore v = w.velocities();
                    float fdt = (float) dt;
                    float[] x = t.x();
                    float[] y = t.y();
                    float[] rot = t.rotation();
                    float[] vx = v.vx();
                    float[] vy = v.vy();

                    w.query(t, v, entity -> {
                        int ti = t.denseIndexOf(entity);
                        int vi = v.denseIndexOf(entity);
                        float nx = x[ti] + vx[vi] * fdt;
                        float ny = y[ti] + vy[vi] * fdt;
                        if (nx < -WORLD_HALF_W || nx > WORLD_HALF_W) {
                            vx[vi] = -vx[vi];
                            nx = Math.max(-WORLD_HALF_W, Math.min(WORLD_HALF_W, nx));
                        }
                        if (ny < -WORLD_HALF_H || ny > WORLD_HALF_H) {
                            vy[vi] = -vy[vi];
                            ny = Math.max(-WORLD_HALF_H, Math.min(WORLD_HALF_H, ny));
                        }
                        x[ti] = nx;
                        y[ti] = ny;
                        rot[ti] += 1.5f * fdt;
                    });
                }
            });

            world.scheduler().register(new EngineSystem("dig-terrain-patch", Phase.POST_UPDATE) {
                @Override
                public void execute(World w, double dt, float alpha) {
                    w.events().forEach(DigCommandEvent.class, evt -> {
                        if (!mapWorldToChunkRegion(evt.worldX, evt.worldY, digRect)) {
                            return;
                        }
                        int x0 = digRect[0];
                        int y0 = digRect[1];
                        int width = digRect[2];
                        int height = digRect[3];
                        int byteCount = width * height;
                        r8uiPatchBuffer.clear();
                        for (int i = 0; i < byteCount; i++) {
                            r8uiPatchBuffer.put((byte) 0);
                        }
                        r8uiPatchBuffer.flip();
                        r8uiChunkTexture.updateSubRegion(x0, y0, width, height, r8uiPatchBuffer);
                    });
                }
            });
        }

        @Override
        public void onInput(float frameDt) {
            camera.setViewport(window.logicalWidth(), window.logicalHeight());
            world.runPhase(Phase.INPUT, frameDt, 0.0f);
        }

        @Override
        public void onPreTick() {
            world.snapshotTransforms();
        }

        @Override
        public void onFixedUpdate(double fixedDt) {
            world.runPhase(Phase.FIXED_UPDATE, fixedDt, 0.0f);
        }

        @Override
        public void onPostUpdate(double fixedDt) {
            world.runPhase(Phase.POST_UPDATE, fixedDt, 0.0f);
        }

        @Override
        public void onPostTick() {
            world.events().swapTickChannels();
        }

        @Override
        public void onRender(float alpha) {
            glClearColor(0.07f, 0.09f, 0.13f, 1.0f);
            glClear(GL_COLOR_BUFFER_BIT);

            batch.stats().reset();

            batch.begin(camera.viewProjection(), r8uiShader);
            batch.draw(r8uiChunkTexture, CHUNK_WORLD_X, CHUNK_WORLD_Y, CHUNK_WORLD_SIZE, CHUNK_WORLD_SIZE,
                    SpriteBatch.packRgba(255, 255, 255, 255));
            batch.end();

            batch.begin(camera.viewProjection());
            TransformStore t = world.transforms();
            float[] sx = t.scaleX();
            float[] sy = t.scaleY();
            Texture2D white = batch.whiteTexture();
            int n = t.size();
            for (int i = 0; i < n; i++) {
                float px = t.lerpX(i, alpha);
                float py = t.lerpY(i, alpha);
                float rot = t.lerpRotation(i, alpha);
                int color = SpriteBatch.packRgba(120 + (i % 135), 180, 240 - (i % 120), 220);
                batch.drawCenteredRotated(white, px, py, sx[i], sy[i], rot, color);
            }
            batch.drawCenteredRotated(white, cursorWorld.x, cursorWorld.y, 12.0f, 12.0f, 0.0f,
                    SpriteBatch.packRgba(255, 230, 90, 255));
            batch.end();

            lastDrawCalls = batch.stats().drawCalls();
            lastQuads = batch.stats().quadCount();

            imGuiLayer.beginFrame(input.captureGate());
            debugPanel.render(loop, world, batch.stats());
            imGuiLayer.endFrame();

            GlDebug.checkError(window.isDebugGl(), "SandboxMain render + ImGui");
        }

        @Override
        public void onEndFrame() {
            world.events().swapFrameChannels();
        }

        @Override
        public void onDispose() {
            if (smokeFrames > 0) {
                System.out.printf(
                        "SandboxMain smoke summary: frames=%d ticks=%d entities=%d drawCalls=%d quads=%d%n",
                        loop.stats().totalFrames(),
                        loop.stats().totalTicks(),
                        world.activeEntityCount(),
                        lastDrawCalls,
                        lastQuads
                );
            }
            imGuiLayer.close();
            MemoryUtil.memFree(r8uiPatchBuffer);
            assets.close();
        }
    }

    static boolean mapWorldToChunkRegion(float worldX, float worldY, int[] outRect) {
        float u = (worldX - CHUNK_WORLD_X) / CHUNK_WORLD_SIZE;
        float v = (worldY - CHUNK_WORLD_Y) / CHUNK_WORLD_SIZE;
        if (u < 0.0f || u >= 1.0f || v < 0.0f || v >= 1.0f) {
            return false;
        }
        int cx = (int) (u * CHUNK_SIZE);
        int cy = (int) (v * CHUNK_SIZE);
        int x0 = Math.max(0, cx - DIG_HALF_SIZE);
        int y0 = Math.max(0, cy - DIG_HALF_SIZE);
        int x1 = Math.min(CHUNK_SIZE, cx + DIG_HALF_SIZE + 1);
        int y1 = Math.min(CHUNK_SIZE, cy + DIG_HALF_SIZE + 1);
        outRect[0] = x0;
        outRect[1] = y0;
        outRect[2] = x1 - x0;
        outRect[3] = y1 - y0;
        return outRect[2] > 0 && outRect[3] > 0;
    }
}
