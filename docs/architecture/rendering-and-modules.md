# Rendering, Assets, Debug UI & External Modules

Packages: `com.fourtwo.engine.graphics`, `com.fourtwo.engine.assets`, `com.fourtwo.engine.debug`.
Boundary rule: `graphics` and `assets` NEVER import `debug` or `imgui.*`; none of the packages import `java.awt.*`, `javax.swing.*`, or `javax.imageio.*`.

## OpenGL 3.3 Core Renderer (`graphics`)

### `ShaderProgram`

- Compiles `#version 330 core` vertex and fragment shaders, links the program, and immediately detaches + deletes shader objects (`glDetachShader` / `glDeleteShader`).
- Caches `glGetUniformLocation` in `Map<String, Integer>`.
- `setUniformInt(String, int)` and `setUniformMat4(String, Matrix4fc)` (`MemoryStack.stackPush()` `FloatBuffer(16)` for zero heap allocations). Implements `AutoCloseable` (`glDeleteProgram`).

### `Texture2D`, `TextureSpec` & `TextureFormat`

| `TextureFormat` | GL Internal Format | GL Upload Format | Pixel Type | BPP | `GL_UNPACK_ALIGNMENT` | Required Filter |
|-----------------|--------------------|------------------|------------|-----|-----------------------|-----------------|
| `RGBA8` | `GL_RGBA8` | `GL_RGBA` | `GL_UNSIGNED_BYTE` | 4 | `4` | `NEAREST` or `LINEAR` |
| `R8UI` | `GL_R8UI` | `GL_RED_INTEGER` | `GL_UNSIGNED_BYTE` | 1 | `1` | `TextureFilter.NEAREST` (enforced by `TextureSpec`) |

- Factory helpers: `TextureSpec.rgba8(w, h, filter)` and `TextureSpec.r8ui(w, h)`.
- `Texture2D(TextureSpec spec, ByteBuffer initialOffHeapData)` sets `GL_CLAMP_TO_EDGE`, applies `fmt.unpackAlignment()`, uploads via `glTexImage2D`, restores alignment `4`, and calls `GlDebug.checkError`.
- `updateSubRegion(int x, int y, int width, int height, ByteBuffer offHeapData)`: validates bounds and direct off-heap `ByteBuffer` (`remaining >= width * height * bytesPerPixel`), sets `fmt.unpackAlignment()`, calls `glTexSubImage2D`, restores alignment `4`.
- **`R8UI` shader contract**: fragment shaders sampling `R8UI` textures MUST declare `uniform usampler2D uTexture;` and read integer texels via `texelFetch(uTexture, texel, 0).r` (see `sandbox-app/src/main/resources/shaders/r8ui_palette.frag`).

### `Camera2D`

- Reuses mutable JOML matrices (`projection`, `view`, `viewProjection`, `inverseViewProjection`) and `Vector3f scratch` behind a `dirty` flag (zero per-frame allocations).
- `setViewport(float logicalWidth, float logicalHeight)`, `setPosition(x, y)`, `translate(dx, dy)`, `setZoom(float)` (clamped `[0.05f, 50.0f]`), `viewProjection()`.
- `screenToWorld(float logicalMouseX, float logicalMouseY, int windowLogicalW, int windowLogicalH, Vector2f dest)`: MUST receive **logical** window dimensions (`Window.logicalWidth()/logicalHeight()`), matching GLFW cursor coordinates across Retina/Wayland HiDPI scaling.

### `SpriteBatch` & `RenderStats`

- **Vertex format (`VERTEX_STRIDE_BYTES = 20`)**:
  - `location = 0`: `vec2 aPos` (`2 * GL_FLOAT`, offset `0`, 8 bytes)
  - `location = 1`: `vec2 aUv` (`2 * GL_FLOAT`, offset `8`, 8 bytes)
  - `location = 2`: `vec4 aColor` (`4 * GL_UNSIGNED_BYTE` normalized, offset `16`, 4 bytes; packed via `SpriteBatch.packRgba(r, g, b, a)`)
- **Static IBO + VBO Buffer Orphaning**:
  - Pre-builds static `GL_ELEMENT_ARRAY_BUFFER` (`GL_STATIC_DRAW`, `6 * maxQuads` `GL_UNSIGNED_INT` indices, `DEFAULT_MAX_QUADS = 4096`).
  - Stages vertices in an off-heap native-order `ByteBuffer` (`MemoryUtil.memAlloc`).
  - On `flush()`: binds shader + texture unit `0`, uploads `uViewProj` and `uTexture`, then orphans the VBO with `nglBufferData(GL_ARRAY_BUFFER, vboCapacityBytes, MemoryUtil.NULL, GL_STREAM_DRAW)` before `glBufferSubData` to avoid GPU pipeline sync stalls.
- Provides built-in `#version 330 core` `defaultShader` and 1x1 `whiteTexture()` (`RGBA8`, `NEAREST`).
- `RenderStats`: `reset()`, `recordExternalDrawCall(int quads)`, `drawCalls()`, `quadCount()`, `flushCount()`.

## Assets & Reverse-Order Disposal (`assets`)

- `ClasspathFileLoader`: `readText(String)` (UTF-8) and `readBytesOffHeap(String)` (`MemoryUtil.memAlloc`; caller owns and must `MemoryUtil.memFree`).
- `AssetManager` (`AutoCloseable`):
  - `register(key, AutoCloseable)`, `contains(key)`, `get(key, Class<T>)`.
  - `loadShader(key, vertResourcePath, fragResourcePath)` -> `ShaderProgram`.
  - `loadTexture(key, resourcePath, TextureFilter)` -> decodes via `STBImage` (`stbi_set_flip_vertically_on_load(true)`, `stbi_load_from_memory(..., 4)`), creates `Texture2D`, frees encoded `ByteBuffer` and `stbi_image_free(pixels)`.
  - `disposeAll()` / `close()`: iterates `registrationOrder` in **reverse order** (`size - 1` down to `0`) for deterministic LIFO GPU/native cleanup.

## Dear ImGui Overlay (`debug`)

- `ImGuiLayer` (`AutoCloseable`):
  - Construct `new ImGuiLayer(window)` **after** `Input.installCallbacks(window.handle())`.
  - Disables `.ini` persistence (`io.setIniFilename(null)`).
  - **Callback & leak workaround**: passes `installCallbacks = false` to `imGuiGlfw.init(window.handle(), false)` and calls `imGuiGlfw.installCallbacks(window.handle())` explicitly afterwards (avoids `imgui-java 1.92.7.1`'s `ImGuiImplGlfw.initImpl()` duplicate `glfwSetMonitorCallback` 1,024-byte leak).
  - Initializes GL3 backend with `"#version 330 core"`.
  - `beginFrame(InputCaptureGate)`: starts GL3/GLFW/ImGui frame and updates `captureGate.setMouseCaptured(io.getWantCaptureMouse())` and `captureGate.setKeyboardCaptured(io.getWantCaptureKeyboard())`.
  - `endFrame()`: `ImGui.render()` -> `imGuiGl3.renderDrawData(ImGui.getDrawData())`.
  - `close()`: shuts down GL3 & GLFW backends, clears & frees any remaining `glfwSetMonitorCallback(null)` handle, then `ImGui.destroyContext()`.
- `EngineDebugPanel.render(GameLoop, World, RenderStats)`: renders FPS/frame time, ticks/frame, `alpha`, Pause/Resume, Step 1 Tick, Time Scale slider, entity counts, `RenderStats`, per-system `SystemScheduler` timings, and `EventBus` channel counts.

## Recipe: Adding `:module-terrain` Without Modifying `:engine-core`

Follow these steps to plug an external module into `World` and `SpriteBatch` with zero edits to `:engine-core`:

1. **Wire Gradle subproject**:
   - Add `":module-terrain"` to `settings.gradle.kts` (`include(":engine-core", ":module-terrain", ":sandbox-app")`).
   - Create `module-terrain/build.gradle.kts`:
     ```kotlin
     plugins { `java-library` }
     dependencies { api(project(":engine-core")) }
     ```
   - Add `implementation(project(":module-terrain"))` in `sandbox-app/build.gradle.kts`. (Root `subprojects` automatically supplies Java 25 toolchain and JUnit 5.)
2. **Keep terrain simulation headless**:
   - Implement chunk storage via `ComponentStorage` (SoA arrays + `SparseSet` or `PooledComponentStore<T extends Resettable>`) and dirty notifications via pooled `Resettable` events (e.g., `TerrainDirtyEvent implements Resettable`).
   - Place zero `org.lwjgl.*`, `imgui.*`, `platform`, `graphics`, `assets`, or `debug` imports in terrain ECS/simulation packages.
3. **Register module stores, events, and systems on `World`**:
   - Expose a module entry point (e.g., `TerrainModule.register(World world)`):
     - `world.registerStore(TerrainChunk.class, () -> new PooledComponentStore<>(64, TerrainChunk::new));`
     - `world.events().register(TerrainDirtyEvent.class, TerrainDirtyEvent::new, EventLifetime.TICK, 64);`
     - `world.scheduler().register(new TerrainSimulationSystem(...));` in `Phase.FIXED_UPDATE` or `Phase.POST_UPDATE`.
4. **Keep GPU upload/rendering in a separate adapter**:
   - Allocate one `Texture2D(TextureSpec.r8ui(chunkW, chunkH), initialOffHeapBytes)` and one `ShaderProgram` (`usampler2D` + `texelFetch`) per chunk/palette, registered with `AssetManager` for automatic reverse-order disposal.
   - In render/post-update host hook, consume `TerrainDirtyEvent` via `world.events().forEach(...)` and push dirty rectangles with `chunkTexture.updateSubRegion(x, y, w, h, offHeapPatchBuffer)`.
   - Draw chunks via `batch.begin(camera.viewProjection(), r8uiShader); batch.draw(chunkTexture, ...); batch.end();`.
5. **Verify**:
   - Add a JFR 0-allocation test and an import-boundary test in `module-terrain/src/test/...`.
   - Run `./gradlew build` and `./gradlew :sandbox-app:run -PappArgs="--smoke-frames=10"` to confirm 0 GL errors and 0 off-heap leaks.
