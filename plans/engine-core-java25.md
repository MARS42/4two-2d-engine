# 2D Engine Core Implementation Plan (Java 25 + LWJGL 3)

This plan grounds `plans/engine-base.md` into an execution-ready specification for **Java 25 LTS**, **Gradle 9.1+**, and **LWJGL 3.4+** targeting **Linux, Windows, and macOS (Intel & Apple Silicon)**. It preserves the original modular boundary and expands the roadmap to **7 phases** (adding dedicated AI-agent context documentation in `AGENTS.md` + `docs/architecture/`) while resolving key technical gaps around Java 25 native access, cross-platform OpenGL 3.3 Core constraints, Wayland/macOS Retina HiDPI coordinates, high-refresh-rate input latching, zero-boxing ECS iteration, tick-aligned event buffering, `GL_R8UI` integer textures, and VBO streaming.

## Architecture Boundary

- **In `:engine-core`:** Application lifecycle, fixed-timestep loop, GLFW windowing, latched input & action mapping, headless Sparse-Set ECS, pooled EventBus, 2D OpenGL renderer (`ShaderProgram`, `Texture2D`, `Camera2D`, `SpriteBatch`), deterministic `AssetManager`, and Dear ImGui debug overlay.
- **In `:sandbox-app`:** Runnable testbed scenes validating each phase; depends on `:engine-core` (never the reverse).
- **Out of scope (future pluggable modules):** Destructible chunk terrain (`:module-terrain`), physics, 2D lighting, particles, sprite animations, and audio.

---

## Key Corrections vs `plans/engine-base.md`

| Area | Gap in `plans/engine-base.md` | Grounded Decision |
|------|-------------------------------|-------------------|
| **Java 25 & Build** | No Gradle baseline or JDK 25 native-access flags; mixes `:sandbox` and `:sandbox-app` names. | Standardize on **Gradle 9.1+ Wrapper**, **LWJGL 3.4.3+**, module names `:engine-core` and `:sandbox-app`, and mandatory JVM flags (`--enable-native-access=ALL-UNNAMED`, `-XX:+UseZGC`, `-XX:+UseCompactObjectHeaders`). |
| **Off-Heap Memory** | Mentions zero heap allocations in ECS/Events, but omits LWJGL native buffer rules. | Forbid per-frame `BufferUtils` or primitive array wrappers; use `MemoryStack.stackPush()` for transient native calls and explicit `AutoCloseable` off-heap buffers (`MemoryUtil` / `java.lang.foreign.Arena`) for persistent GPU staging. |
| **OpenGL Profile & `GL_R8UI`** | Recommends OpenGL 3.3 or 4.5 ambiguously, then pairs `GL_R8UI` with generic `SpriteBatch` textures. | Lock **OpenGL 3.3 Core (`#version 330 core`)** across Linux, Windows, and macOS (Apple freezes OpenGL at 4.1, ruling out 4.5 DSA and 4.3 `GL_KHR_debug`). Encapsulate bind-to-edit state inside `graphics/`. Separate texture descriptors: `GL_R8UI` requires `GL_RED_INTEGER`, `GL_NEAREST` filtering, `GL_UNPACK_ALIGNMENT = 1`, and `usampler2D`. |
| **macOS, Wayland & HiDPI** | Assumes 1:1 window-to-pixel sizing, unrestricted window positioning, and omits macOS main-thread/Cocoa rules. | Separate logical window size (cursor events) from pixel framebuffer size (`glViewport`) for both Wayland and macOS Retina; guard window position APIs on Wayland; enforce `-XstartOnFirstThread` on macOS and ban `java.awt.*` / `ImageIO` to prevent Cocoa AppKit deadlocks. |
| **Input & Interpolation** | Per-frame `previousKeys = currentKeys` drops `justPressed` on 144 Hz frames with 0 fixed ticks (or fires twice on multi-tick frames); `alpha` has no previous state to interpolate. | Maintain separate **frame-latched** and **tick-latched** input transitions; store `prevX, prevY, prevRotation` alongside current transform data so `RENDER` interpolates `lerp(prev, curr, alpha)`. |
| **Sparse-Set ECS** | Generic object arrays and standard Java iterators cause `Integer` auto-boxing and mid-loop mutation bugs. | Drive multi-component queries from the smallest dense `int[]` via a primitive `@FunctionalInterface` (`EntityConsumer`), use pre-allocated pools/SoA primitive arrays, and defer structural mutations through an `EcsCommandBuffer`. |
| **EventBus, VBO & ImGui** | Swapping events on every phase drops events when `FIXED_UPDATE` runs 0 times; single dynamic VBO stalls on multi-texture flushes; ImGui hijacks GLFW input callbacks. | Align simulation event queues to **tick boundaries**; use VBO orphaning/ring-buffering plus a static quad index buffer (IBO); chain GLFW callbacks and gate gameplay input via `ImGui.getIO().getWantCaptureMouse()` / `getWantCaptureKeyboard()`. |

> [!IMPORTANT]
> **Cross-Platform OpenGL & macOS Constraints:** Because macOS caps OpenGL at **4.1 Core**, the engine standardizes on **OpenGL 3.3 Core (`#version 330 core`)** everywhere so a single rendering codepath runs identically on Linux, Windows, and macOS (Intel & Apple Silicon). Never use OpenGL 4.5 DSA functions, never touch `java.awt.*` / `javax.swing.*` / `ImageIO` (deadlocks macOS Cocoa when `-XstartOnFirstThread` is active), and guard `GL_KHR_debug` behind runtime capability checks with a debug-mode `glGetError()` fallback on macOS.

---

## Baseline Stack & JVM Configuration

| Component | Target Version | Notes |
|-----------|----------------|-------|
| **JDK** | Java 25 LTS (Toolchain `25`) | Verified locally (`OpenJDK 25.0.5`). |
| **Build System** | Gradle 9.1+ (`./gradlew`) | Required for Java 25 bytecode support. Use Gradle Version Catalog (`gradle/libs.versions.toml`). |
| **LWJGL 3** | `3.4.3` (via `lwjgl-bom`) | Modules: `lwjgl`, `lwjgl-glfw`, `lwjgl-opengl`, `lwjgl-stb` + OS/arch natives (`natives-linux*`, `natives-windows*`, `natives-macos`, `natives-macos-arm64`). |
| **Math** | JOML `1.10.8+` | Mutable vectors/matrices in hot paths; read-only `*fc` interfaces (`Vector2fc`, `Matrix4fc`) at API boundaries. |
| **Debug UI** | `io.github.spair:imgui-java` `1.92.7+` | `imgui-java-binding`, `imgui-java-lwjgl3`, plus `imgui-java-natives-{linux,windows,macos}` (`macos` artifact is a universal `x86_64` + `arm64` binary). |
| **Testing** | JUnit Jupiter `5.12+` | Headless unit tests for `core`, `ecs`, `events`, and math utilities. |

### Recommended JVM Flags (`:sandbox-app` & Benchmarks)

```text
--enable-native-access=ALL-UNNAMED
-XX:+UseZGC
-XX:+UseCompactObjectHeaders
-Xms512m -Xmx512m
```

*(In Gradle's `JavaExec` / `applicationDefaultJvmArgs`, automatically append `-XstartOnFirstThread` whenever `os.name` is macOS.)*

---

## Implementation Phases

### Phase 1 — Multi-Module Gradle Setup, Window & Latched Input

Establish the build, native platform layer, and allocation-free input pipeline.

- **Gradle Multi-Module:** Root `settings.gradle.kts` with `:engine-core` and `:sandbox-app`, shared `gradle/libs.versions.toml`, Java 25 toolchain, conditional `-XstartOnFirstThread` on macOS, and automatic OS/arch native artifact mapping (`natives-macos-arm64` vs `natives-macos` for LWJGL; universal `imgui-java-natives-macos` for ImGui).
- **`Window` (`platform`):**
  - Initialize GLFW on the main thread with error callback and strict **OpenGL 3.3 Core** hints (`GLFW_CONTEXT_VERSION_MAJOR = 3`, `GLFW_CONTEXT_VERSION_MINOR = 3`, `GLFW_OPENGL_PROFILE = GLFW_OPENGL_CORE_PROFILE`, `GLFW_OPENGL_FORWARD_COMPAT = GLFW_TRUE` — mandatory for macOS, plus `GLFW_COCOA_RETINA_FRAMEBUFFER = GLFW_TRUE`).
  - Enable `GL_KHR_debug` callback in debug mode when `GL.getCapabilities().GL_KHR_debug` is true (Linux/Windows), falling back cleanly to explicit debug `glGetError()` checks on macOS.
  - Track **logical window size** (`glfwSetWindowSizeCallback`) separately from **framebuffer pixel size** (`glfwSetFramebufferSizeCallback`) for Linux Wayland and macOS Retina HiDPI correctness.
  - Guard `glfwSetWindowPos` behind platform capability checks (`glfwGetPlatform() != GLFW_PLATFORM_WAYLAND`).
- **`Input` & `ActionMap` (`platform`):**
  - Fixed boolean/float arrays for keys, mouse buttons, cursor logical coordinates, and scroll deltas.
  - Maintain **two edge trackers**:
    1. *Frame edges* (cleared once per render frame — for UI/debug toggles and camera controls).
    2. *Tick edges* (latched on GLFW press/release callbacks and cleared only after a `FIXED_UPDATE` tick consumes them — guarantees clicks are never lost at 120/144 Hz or duplicated during multi-tick catch-up).
  - Add `InputCaptureGate` (boolean flags `mouseCaptured`, `keyboardCaptured`, defaulting to `false` until Phase 6 wires ImGui) so gameplay actions ignore UI interactions.
  - `ActionMap` binds logical string/enum IDs (e.g., `ActionId` enum or interned ID) to keys or mouse buttons without per-event object allocation.

**Verification Checklist:**
- [ ] `./gradlew build` and `./gradlew :sandbox-app:run` succeed on Java 25 with zero restricted-native-access warnings.
- [ ] Window opens with an OpenGL 3.3+ Core context (Wayland/X11, Windows, macOS Retina), VSync active, clears background color, and updates `glViewport` accurately from framebuffer pixel dimensions on resize/DPI scale changes.
- [ ] `ActionMap` accurately reports `isDown`, `justPressedFrame`, and `justPressedTick` without heap allocations per event.

---

### Phase 2 — Fixed-Timestep Game Loop & Clock Abstraction

Decouple deterministic simulation ticks from variable render frame rates.

- **`TimeSource` & `EngineClock` (`core`):**
  - Wrap `System.nanoTime()` behind a `TimeSource` interface so loop timing can be unit-tested deterministically without `Thread.sleep`.
- **`GameLoop` (`core`):**
  - Constants: `FIXED_DT = 1.0 / 60.0` (`16_666_667L` ns) and `MAX_FRAME_DT = 0.25` seconds (spiral-of-death clamp).
  - Frame sequence:
    1. Poll OS events (`window.pollEvents()`) -> run `INPUT` phase once per frame.
    2. Accumulate clamped `frameDt`.
    3. While `!paused || stepRequested` and `accumulator >= FIXED_DT`:
       - Snapshot interpolation state (`PRE_TICK` hook).
       - Run `FIXED_UPDATE` and `POST_UPDATE` phases with `FIXED_DT`.
       - Advance tick-latched input and tick-scoped event queues.
       - `accumulator -= FIXED_DT` (consume `stepRequested` if paused).
    4. Compute `alpha = (float) (accumulator / FIXED_DT)` (or `1.0f` when paused).
    5. Run `RENDER` phase with `alpha` -> swap buffers & advance frame-latched input.
  - Built-in pause and single-step (`stepOneTick()`) hooks ready for Phase 6 debug controls.

**Verification Checklist:**
- [ ] Headless unit tests feeding synthetic `TimeSource` deltas prove: 0 ticks on sub-16.6ms frames, exact multi-tick catch-up, clamping at `0.25s`, and accurate `alpha` in `[0.0, 1.0)`.
- [ ] Running `:sandbox-app` logs/displays steady 60 simulation ticks/sec independent of VSync On (60/120/144 Hz) or VSync Off.

---

### Phase 3 — Zero-Boxing Sparse-Set ECS & Command Buffer (Headless)

Build the entity/component runtime with **zero** GLFW or OpenGL imports.

- **`Entity` (`ecs`):**
  - Packed 32-bit `int` handle: **20 bits index** (up to 1,048,576 active entities) + **12 bits generation** (4,096 recycle generations per slot), with `-1` (`NULL_ENTITY`) sentinel.
  - `EntityManager` recycles destroyed indices via an `int[]` free-list and increments generation on destroy.
- **Storage (`ecs`):**
  - `SparseSet`: paged or dynamically grown `int[] sparse` (entity index -> dense index) + `int[] dense` (dense index -> packed entity ID) with `O(1)` insert, swap-and-pop removal, and `contains(int entity)`.
  - Two storage flavors sharing the `ComponentStorage` lifecycle contract:
    1. `PooledComponentStore<T>`: pre-allocates/recycles mutable component instances (`T` implementing `Resettable`) so adding/removing components in the loop performs zero `new` allocations.
    2. `TransformStore` (SoA fast path): contiguous `float[] x, y, prevX, prevY, rotation, prevRotation, scaleX, scaleY` with a single `snapshotPrevious()` `System.arraycopy` pass before each fixed tick.
- **Primitive Queries (`ecs`):**
  - Expose primitive functional callbacks (`EntityConsumer`, `BiComponentQuery`) that iterate `int[] dense` of the **smallest** store in the query and check `contains` on sibling stores. Never box `int` into `java.lang.Integer`.
- **`EcsCommandBuffer`, `World` & `SystemScheduler` (`ecs`):**
  - Systems register into explicit ordered phases: `INPUT`, `FIXED_UPDATE`, `POST_UPDATE`, `RENDER`.
  - Structural changes (`destroyEntity`, `add`, `remove`) requested during system iteration record into `EcsCommandBuffer` (backed by primitive `int[]` ring/command arrays) and flush deterministically at the end of `INPUT`, `FIXED_UPDATE`, and `POST_UPDATE`.
  - Record per-system execution time in nanoseconds (`long[] systemDurationsNs`) for Phase 6 profiling.

**Verification Checklist:**
- [ ] 100% headless JUnit suite testing entity creation, generation invalidation, swap-and-pop removal, multi-component queries (smallest-set selection), and deferred `EcsCommandBuffer` mutations during active iteration.
- [ ] JFR (`jdk.ObjectAllocationSample` / `ObjectAllocationInNewTLAB`) benchmark over 1,000 ticks updating 10,000 `Transform + Velocity` entities confirms **0 bytes allocated** inside the steady-state tick loop.

---

### Phase 4 — Pooled Double-Buffered EventBus (Headless)

Decouple engine and gameplay systems without allocations or lost high-Hz events.

- **`EventBus`, `EventChannel<E>` & `EventPool<E>` (`events`):**
  - Each registered event type `Class<E>` owns two pre-allocated backing arrays (`readBuffer` and `writeBuffer`) and a resettable object pool.
  - Zero-allocation emission: `E evt = eventBus.obtain(CollisionEvent.class)` (or `emit(Class<E>, Consumer<E>)`) claims the next pre-allocated slot in `writeBuffer`, resets it, and populates fields in place.
- **Deterministic Queue Lifetimes:**
  - **`TICK` channels (default for gameplay/input-to-sim/physics/terrain):** `swap()` executes **once at the end of each `FIXED_UPDATE` + `POST_UPDATE` tick** (or latches `INPUT` emissions until the next fixed tick runs). Guarantees events emitted from `INPUT` on a 144 Hz monitor are never wiped on frames where 0 fixed ticks execute.
  - **`FRAME` channels (for UI/render/window resize notifications):** `swap()` executes once at the end of each render frame.
- **Observability counters:** Track `emittedLastTick` / `emittedLastFrame` per channel without string formatting on hot paths.

**Verification Checklist:**
- [ ] Headless JUnit tests verifying producer/consumer isolation, zero concurrent-modification errors when a handler emits new events, and retention of `INPUT`-emitted `TICK` events across 0-tick render frames.
- [ ] JFR allocation check confirming 0 heap allocations when emitting and reading 10,000 pooled events per tick.

---

### Phase 5 — 2D OpenGL Renderer, `Texture2D` (`RGBA8` + `R8UI`), `Camera2D` & `SpriteBatch`

Build the minimal GPU pipeline ready for both sprites and future chunk-based pixel terrain.

- **`ShaderProgram` (`graphics`):**
  - Compiles/links vertex + fragment GLSL (`#version 330 core` — no 4.3+ explicit uniform locations in shaders), caches uniform locations via `glGetUniformLocation` in primitive maps at link time, fails fast with full info logs, and implements `AutoCloseable`.
- **`Texture2D` & `TextureSpec` (`graphics`):**
  - Encapsulates OpenGL 3.3 bind-to-edit calls (`glGenTextures`, `glActiveTexture`, `glBindTexture`, `glTexImage2D`) with previous/active unit discipline so callers never touch raw GL state.
  - Explicit `TextureFormat` enum enforcing OpenGL 3.3 invariants:
    - `RGBA8`: internal `GL_RGBA8`, upload format `GL_RGBA`, type `GL_UNSIGNED_BYTE`, configurable `NEAREST`/`LINEAR` filter.
    - `R8UI` (terrain material IDs / masks): internal `GL_R8UI`, upload format `GL_RED_INTEGER`, type `GL_UNSIGNED_BYTE`, **enforced `GL_NEAREST` min/mag filter**, and `glPixelStorei(GL_UNPACK_ALIGNMENT, 1)` during uploads.
  - `updateSubRegion(int x, int y, int width, int height, ByteBuffer offHeapData)` wrapping `glBindTexture` + `glTexSubImage2D` with bounds assertions and native-buffer validation (`Buffer.isDirect()`).
- **`Camera2D` (`graphics`):**
  - Ortho projection + view matrix managed via pre-allocated JOML `Matrix4f` instances (recomputed only when dirty).
  - Exact `screenToWorld(float logicalMouseX, float logicalMouseY, int windowLogicalW, int windowLogicalH, Vector2f dest)` mapping logical cursor coordinates accurately under both Wayland fractional scaling and macOS Retina `2x` scaling.
- **`SpriteBatch` (`graphics`):**
  - Vertex layout: `vec2 position`, `vec2 uv`, `uint packedAbgrColor` (20 bytes/vertex, 80 bytes/quad).
  - Pre-generated static Index Buffer (`IBO`: `0,1,2, 2,3,0` pattern) + off-heap staging `ByteBuffer`.
  - **Streamed VBO without GPU stalls (OpenGL 3.3 compatible):** Use buffer orphaning (`nglBufferData(GL_ARRAY_BUFFER, capacityBytes, MemoryUtil.NULL, GL_STREAM_DRAW)` followed by `glBufferSubData`) or a 3-slot VBO ring so multiple flushes per frame (e.g., switching from terrain shader/texture to sprite atlas) never stall the driver.
  - Interpolates `TransformStore` (`lerp(prev, curr, alpha)`) during `RENDER` submission and records `drawCalls` + `quadCount` stats per frame.

**Verification Checklist:**
- [ ] `:sandbox-app` renders 5,000 moving interpolated entities at steady VSync FPS with `< 5` draw calls, smooth sub-tick visual motion on high-Hz displays, and working mouse pan/zoom + cursor-to-world picking on HiDPI/Retina.
- [ ] Dedicated `:sandbox-app` test texture verifies dynamic `Texture2D.updateSubRegion` on both `RGBA8` and `R8UI` (sampled via a `#version 330 core` `usampler2D` palette shader) with zero OpenGL errors (`GL_KHR_debug` or `glGetError()`).

---

### Phase 6 — Deterministic `AssetManager` & Dear ImGui Debug Overlay

Close Core v1 with deterministic native resource teardown and live runtime observability.

- **`AssetManager` (`assets`):**
  - Typed key-indexed cache for `Texture2D`, `ShaderProgram`, and native buffers; loads images via `STBImage` using `MemoryStack` for width/height/channels pointers and `stbi_image_free` immediately after GPU upload.
  - Deterministic `close()` / `disposeAll()` invoked in reverse-registration order before `glfwDestroyWindow()`, ensuring zero leaked GL handles or off-heap `MemoryUtil` allocations on exit.
- **`ImGuiLayer` & `EngineDebugPanel` (`debug`):**
  - Initialize `ImGuiImplGlfw` (with callback chaining **after** `Input` callbacks so both receive events) and `ImGuiImplGl3` passing explicit GLSL version `"#version 330 core"` (mandatory so ImGui compiles cleanly on macOS Core Profile).
  - At the start of each frame, push `ImGui.getIO().getWantCaptureMouse()` and `getWantCaptureKeyboard()` into `InputCaptureGate` so clicking ImGui widgets never triggers game actions underneath.
  - Live overlay panels:
    - Frame FPS, frame time graph, fixed ticks/frame, and `alpha`.
    - Per-system execution time (ms) from `SystemScheduler`.
    - Active/recycled entity counts, `SpriteBatch` draw calls & quads, and `EventBus` channel throughput.
    - Simulation transport controls: **Pause**, **Step 1 Tick**, and time-scale slider.

**Verification Checklist:**
- [ ] Live ImGui overlay displays real-time system timings, entity count, draw calls, and event counts over the 5,000-entity sandbox scene.
- [ ] Clicking **Pause** and **Step 1 Tick** inside ImGui advances simulation by exactly 1 deterministic tick without firing `"excavar"` or camera clicks in the scene behind the panel.
- [ ] Closing the window cleanly disposes all GPU/off-heap assets with LWJGL `Configuration.DEBUG_MEMORY_ALLOCATOR.set(true)` reporting **0 leaked bytes**.

---

### Phase 7 — Agent Context & Component Documentation (`AGENTS.md` + `docs/architecture/`)

Equip AI coding agents with accurate, token-efficient architectural context before building pluggable modules (`:module-terrain`, physics, lighting).

- **Execution Route (Lightweight Writer Agent):**
  - Delegate authoring to a bounded lightweight writer subagent (`Model: "flash"`), inspecting the actual implemented public APIs in `:engine-core` and `:sandbox-app` so documentation reflects real types and signatures rather than stale assumptions.
- **Two-Tier Progressive Disclosure (Respecting Always-On Token Budgets):**
  - Standalone `AGENTS.md` files are loaded **always-on** on every turn and share a strict context budget (`24 KB` per-file cap; `20,000`-token aggregate rules budget). Avoid dumping verbose prose into a single monolithic file:
  1. **Root `AGENTS.md` (Always-On Project Constitution, target `< 6 KB` / `~120` lines):**
     - Exact stack & versions (Java 25, Gradle 9.1+, LWJGL 3.4.3, OpenGL 3.3 Core / `#version 330 core`, JOML, `imgui-java`).
     - Canonical commands (`./gradlew build`, `./gradlew test`, `./gradlew :sandbox-app:run`) and mandatory JVM flags (`--enable-native-access=ALL-UNNAMED`, `-XX:+UseZGC`, `-XX:+UseCompactObjectHeaders`, macOS `-XstartOnFirstThread`).
     - Non-negotiable invariants: zero allocations in `FIXED_UPDATE`, zero LWJGL/GL imports in `ecs`/`events`, zero `java.awt.*`/`ImageIO` imports anywhere, logical window vs framebuffer pixel coordinates, tick-latched vs frame-latched inputs/events, and `GL_R8UI` (`GL_RED_INTEGER` + `GL_NEAREST` + `usampler2D`) rules.
     - Concise routing table pointing agents to `docs/architecture/*.md` when deeper subsystem details are needed.
  2. **`docs/architecture/` (On-Demand Subsystem Contracts):**
     - `core-and-platform.md`: `GameLoop` fixed-timestep/interpolation sequence, `TimeSource`, `Window` HiDPI/Wayland/macOS rules, and `Input` / `InputCaptureGate` / `ActionMap`.
     - `ecs-and-events.md`: `Entity` bit packing, `SparseSet` / `PooledComponentStore` / `TransformStore` SoA APIs, primitive queries, `EcsCommandBuffer`, phase ordering, and `EventBus` (`TICK` vs `FRAME` channels).
     - `rendering-and-modules.md`: `ShaderProgram`, `Texture2D` (`RGBA8` & `R8UI` sub-region updates), `Camera2D`, `SpriteBatch` VBO streaming, `AssetManager` disposal, and a step-by-step recipe showing how an external module (like `:module-terrain`) plugs into `World` without modifying `:engine-core`.

**Verification Checklist:**
- [ ] Root `AGENTS.md` is auto-discovered at workspace root, stays well under `6 KB`, and every command/class name listed in it matches the compiled codebase.
- [ ] Each file in `docs/architecture/` accurately documents public contracts and extension points verified against `:engine-core` sources.

---

## Package Structure & Dependency Direction

```text
engine-core/src/main/java/com/fourtwo/engine/
├── core/        # Application, GameLoop, TimeSource, EngineConfig
├── ecs/         # World, Entity, SparseSet, PooledComponentStore, TransformStore, EcsCommandBuffer, SystemScheduler, Phase
├── events/      # EventBus, EventChannel, EventPool, EventLifetime
├── platform/    # Window, Input, InputCaptureGate, ActionMap
├── graphics/    # ShaderProgram, Texture2D, TextureFormat, Camera2D, SpriteBatch, RenderStats
├── assets/      # AssetManager, ClasspathFileLoader
└── debug/       # ImGuiLayer, EngineDebugPanel, RenderStatsView
```

### Internal Import Invariants (Enforced in Code Review & Tests)

1. `ecs` and `events` depend **only** on the JDK standard library (and optionally JOML value types). They **must never** import `org.lwjgl.*`, `imgui.*`, `platform`, `graphics`, `assets`, or `debug`.
2. **Zero AWT/Swing across the entire project:** Never import `java.awt.*`, `javax.swing.*`, or `javax.imageio.*` (deadlocks macOS Cocoa under `-XstartOnFirstThread`).
3. `platform`, `graphics`, and `assets` must never depend on `debug` (`imgui-java` stays isolated to `debug` and `core` wiring so shipping builds can disable it cleanly).
4. `:engine-core` has **zero** knowledge of `:sandbox-app` or future `:module-terrain` types.

---

## Core v1 Exit Gate (Ready for `:module-terrain`)

- [ ] Headless JUnit test suite (`ecs`, `events`, `core` loop clock) runs in `< 2s` without a display server (CI-safe on Linux, Windows, and macOS).
- [ ] Steady-state JFR profile shows zero heap allocations inside `FIXED_UPDATE` across 10,000 entities and pooled events.
- [ ] LWJGL `DEBUG_MEMORY_ALLOCATOR` and OpenGL validation (`GL_KHR_debug` on Linux/Windows, `glGetError()` assertions on macOS) report zero off-heap leaks and zero OpenGL errors on startup, resize, `R8UI` sub-texture upload, and shutdown.
- [ ] `AGENTS.md` (`< 6 KB`) and `docs/architecture/*.md` are published and verified against `:engine-core` public APIs so future agents can build `:module-terrain` without re-exploring the core from scratch.
