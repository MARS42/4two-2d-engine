# Core Loop & Platform Layer

Packages: `com.fourtwo.engine.core`, `com.fourtwo.engine.platform`.
Runtime ownership flows top-down: `Application` owns `Window`, `Input`, `ActionMap`, and `GameLoop`, driving user-supplied `Application.RuntimeHooks`.

## Fixed-Timestep Loop (`core`)

`GameLoop` decouples deterministic simulation ticks (`DEFAULT_FIXED_DT = 1.0 / 60.0`) from variable display refresh rates while clamping spiral-of-death frame spikes (`DEFAULT_MAX_FRAME_DT = 0.25`).

### Frame & Tick Sequence (`GameLoop.stepFrame`)

1. **Delta clamp**: `rawDt = max(0.0, (now - lastTimeNs) / 1e9)`, `clampedDt = min(rawDt, maxFrameDtSeconds)`.
2. **Input hook**: `callbacks.onInput((float) clampedDt)`.
3. **Simulation ticks**:
   - **If `paused`**: runs 1 tick only if `stepOneTick()` set `stepRequested`, then clears `stepRequested`.
   - **If running**: `accumulator += clampedDt * timeScale`; executes `runSingleTick` while `accumulator >= fixedDtSeconds`.
   - Each `runSingleTick` runs strictly in order:
     1. `callbacks.onPreTick()`
     2. `callbacks.onFixedUpdate(fixedDtSeconds)`
     3. `callbacks.onPostUpdate(fixedDtSeconds)`
     4. `callbacks.onPostTick()`
4. **Interpolation factor**: `float alpha = paused ? 1.0f : (float) (accumulator / fixedDtSeconds)`.
5. **Render & frame end**: `callbacks.onRender(alpha)` -> `callbacks.onEndFrame()`.
6. **Telemetry**: updates 1-second FPS window and writes `LoopStats` (`recordFrame(...)`, zero heap allocations).

### Key `core` Types

| Class / Interface | Responsibility | Key API |
|-------------------|----------------|---------|
| `TimeSource` / `SystemTimeSource` | Monotonic nanosecond clock for deterministic headless tests | `long nanoTime()` |
| `EngineConfig` | Validated top-level config record (`maxFrameDtSeconds >= fixedDtSeconds`) | `EngineConfig.defaults(title, w, h)` |
| `GameLoop` | Accumulator, `alpha`, pause, single-step, `timeScale` in `[0.0, 4.0]` | `run(...)`, `stepFrame(...)`, `setPaused(boolean)`, `stepOneTick()`, `setTimeScale(double)` |
| `LoopCallbacks` | 7 ordered lifecycle hooks called by `GameLoop` | `onInput`, `onPreTick`, `onFixedUpdate`, `onPostUpdate`, `onPostTick`, `onRender`, `onEndFrame` |
| `LoopStats` | Zero-allocation runtime metrics | `fps()`, `lastFrameMs()`, `fixedTicksLastFrame()`, `totalTicks()`, `totalFrames()`, `lastAlpha()`, `timeScale()`, `isPaused()` |
| `Application` & `RuntimeHooks` | Wires `Window`, `Input`, `ActionMap`, `GameLoop`; polls events, calls `input.endTick()` / `input.endFrame()`, swaps buffers, guarantees `onDispose()` + `Window.close()` | `new Application(config).run(hooks)` |

### `stepOneTick()` Semantics

- Calling `stepOneTick()` forces `paused = true` (if currently unpaused) and sets `stepRequested = true` so the next `stepFrame` runs exactly one tick and renders with `alpha = 1.0f`.
- Calling `setPaused(false)` clears any pending `stepRequested`.

## Platform, Window & OpenGL Diagnostics (`platform`)

### `Window` & `WindowConfig`

`Window` (`AutoCloseable`) creates a GLFW window with an **OpenGL 3.3 Core** context compatible with Linux (Wayland/X11), Windows, and macOS:

| Platform / Feature | Rule in `Window` & Build | Reason |
|--------------------|--------------------------|--------|
| OpenGL Profile | `GLFW_CONTEXT_VERSION_MAJOR = 3`, `MINOR = 3`, `GLFW_OPENGL_CORE_PROFILE` | Baseline across Linux, Windows, macOS |
| macOS Forward Compat | `GLFW_OPENGL_FORWARD_COMPAT = GLFW_TRUE` | Required by macOS for 3.3 Core |
| macOS Retina / Cocoa | `GLFW_COCOA_RETINA_FRAMEBUFFER = GLFW_TRUE` + `-XstartOnFirstThread` (`sandbox-app/build.gradle.kts`) | Native HiDPI backing store + Cocoa main-thread constraint |
| Logical vs Framebuffer | `logicalWidth()/Height()` (`glfwGetWindowSize`) vs `framebufferWidth()/Height()` (`glfwGetFramebufferSize`) | Separate camera/mouse coordinates from `glViewport(0, 0, fbw, fbh)` |
| Linux XWayland Frame | Prefers `GLFW_PLATFORM_X11` when both `WAYLAND_DISPLAY` and `DISPLAY` are set (`-Dengine.glfw.platform=wayland\|x11\|auto`) | Ensures native title bars/decorations when Wayland `libdecor` plugins fail |
| Wayland Positioning | `Window.setPosition(x, y)` checks `glfwGetPlatform() != GLFW_PLATFORM_WAYLAND` | Wayland forbids client `glfwSetWindowPos` |
| Teardown (`close()`) | Frees `glDebugCallback`, `Callbacks.glfwFreeCallbacks`, `glfwDestroyWindow`, `glfwTerminate`, error callback | Idempotent, zero off-heap leaks |

`WindowConfig.defaults(title, width, height)` sets `vsync = true`, `debugGl = true`, `resizable = true`, `visible = true`.

### `GlDebug`

- `GlDebug.installIfSupported(boolean debugEnabled)`: enables `GL_DEBUG_OUTPUT` and `GL_DEBUG_OUTPUT_SYNCHRONOUS` when `GL.getCapabilities().GL_KHR_debug` is present (Linux/Windows); filters `GL_DEBUG_SEVERITY_NOTIFICATION`; returns `null` when unsupported (macOS).
- `GlDebug.checkError(boolean debugEnabled, String context)`: drains `glGetError()` and throws `IllegalStateException` if non-zero (portable fallback on macOS).

## Input Latches, Capture Gate & ActionMap (`platform`)

### Why Frame Edges and Tick Edges Are Separate

On high-refresh-rate monitors (e.g., 144 Hz+), many render frames run `0` fixed simulation ticks. Clearing press/release edges at frame end would silently drop gameplay input before the next `FIXED_UPDATE` tick runs.

| Edge Channel | Cleared By | Consumers |
|--------------|------------|-----------|
| `*Frame` (`isKeyJustPressedFrame`, `isMouseJustPressedFrame`, `scrollDeltaX/Y`) | `Input.endFrame()` (end of every render frame in `Application`) | `INPUT` phase: UI, quit, pause, camera zoom |
| `*Tick` (`isKeyJustPressedTick`, `isMouseJustPressedTick`, `*ReleasedTick`) | `Input.endTick()` (end of `onPostTick()` in `Application`) | `FIXED_UPDATE` / `POST_UPDATE` simulation actions |

- `Input` uses fixed primitive arrays (`MAX_KEYS = 512`, `MAX_MOUSE_BUTTONS = 16`) with zero heap allocations.
- **Callback ordering**: `Input.installCallbacks(window.handle())` MUST run before `new ImGuiLayer(window)` (`Application.run` executes it before `hooks.onInit`).

### `InputCaptureGate` & `ActionMap`

- `InputCaptureGate`: shared flags (`isMouseCaptured()`, `isKeyboardCaptured()`). `ImGuiLayer.beginFrame(captureGate)` sets them from `ImGuiIO.getWantCaptureMouse()` / `getWantCaptureKeyboard()`. `Input` gates all key/mouse/scroll queries (returning `false` / `0.0` when captured), while `mouseX()` / `mouseY()` remain readable.
- `ActionMap`: binds `String` action names to primitive `int[]` key (`bindKey(action, keyCode)`) and mouse button (`bindMouse(action, button)`) arrays. Queries (`isDown`, `justPressedFrame`, `justPressedTick`, `justReleasedTick`) perform zero heap allocations.
