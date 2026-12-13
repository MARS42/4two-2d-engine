# 4two-2d-engine Agent Guide

Headless-first Java 25 + LWJGL 3.4.3 + OpenGL 3.3 Core 2D game engine (`:engine-core`, `:sandbox-app`).

## Verified Stack & Versions

| Component | Version / Spec | Source |
|-----------|---------------|--------|
| JDK Toolchain | Java 25 LTS (`JavaLanguageVersion.of(25)`) | `build.gradle.kts` |
| Gradle Wrapper | Gradle 9.9.4 | `gradle/wrapper/gradle-wrapper.properties` |
| LWJGL | 3.4.3 (`lwjgl`, `lwjgl-glfw`, `lwjgl-opengl`, `lwjgl-stb`) | `gradle/libs.versions.toml` |
| Graphics API | OpenGL 3.3 Core (`#version 330 core`) | `Window.java`, `ImGuiLayer.java` |
| Math | JOML 1.10.9 | `gradle/libs.versions.toml` |
| Debug UI | imgui-java 1.92.7.1 (`binding`, `lwjgl3`, OS natives) | `gradle/libs.versions.toml` |
| Testing | JUnit 5.14.5 (`junit-jupiter`, `junit-platform-launcher` 1.14.5) | `gradle/libs.versions.toml` |

## Canonical Commands & JVM Flags

```bash
./gradlew build                                           # Compile + full test suite
./gradlew test                                            # Unit, JFR 0-alloc, and boundary tests
./gradlew :sandbox-app:run                                # Interactive sandbox (1280x720)
./gradlew :sandbox-app:run -PappArgs="--smoke-frames=10"  # Hidden window + DEBUG_MEMORY_ALLOCATOR
```

- **Test JVM flags** (`build.gradle.kts`): `--enable-native-access=ALL-UNNAMED`.
- **Runtime JVM flags** (`sandbox-app/build.gradle.kts`): `--enable-native-access=ALL-UNNAMED`, `-XX:+UseZGC`, `-XX:+UseCompactObjectHeaders`, `-Xms256m`, `-Xmx512m`, plus automatic `-XstartOnFirstThread` on macOS (`isMacOs`).
- **JDK 25 / LWJGL 3.4.3 note**: LWJGL 3.4.3 emits a harmless JDK 25 `sun.misc.Unsafe::objectFieldOffset` warning unless `--sun-misc-unsafe-memory-access=allow` is added.

## Non-Negotiable Architectural Invariants

1. **Zero allocations in `FIXED_UPDATE`**: ECS queries, `TransformStore`/`VelocityStore` SoA arrays, `PooledComponentStore`, `SystemScheduler`, and `EventBus` channels (`TICK`/`FRAME`) must allocate 0 bytes in steady state (verified by JFR tests).
2. **Strict package boundaries** (enforced by `ArchitectureBoundaryTest`):
   - `com.fourtwo.engine.ecs` and `com.fourtwo.engine.events`: ZERO imports from `org.lwjgl.*`, `imgui.*`, `platform`, `graphics`, `assets`, or `debug`.
   - Whole codebase (`engine-core` and `sandbox-app`): ZERO `java.awt.*`, `javax.swing.*`, or `javax.imageio.*` imports.
   - `platform`, `graphics`, and `assets`: NEVER import `com.fourtwo.engine.debug` or `imgui.*`.
3. **Logical vs framebuffer size separation**: Use `Window.logicalWidth()` / `logicalHeight()` for `Camera2D` viewport, projection, and mouse picking (`screenToWorld`); use `Window.framebufferWidth()` / `framebufferHeight()` strictly for `glViewport`.
4. **Tick-latched vs frame-latched inputs & events**:
   - Fixed simulation (`FIXED_UPDATE`/`POST_UPDATE`) MUST read `Input`/`ActionMap` `*Tick` edges (`justPressedTick`/`justReleasedTick`) and `EventLifetime.TICK` channels (swapped in `onPostTick()` before `input.endTick()`).
   - UI/camera/render (`INPUT`/`RENDER`) read `*Frame` edges (`justPressedFrame`) and `EventLifetime.FRAME` channels (swapped in `onEndFrame()` before `input.endFrame()`).
5. **`R8UI` integer texture invariants**: `TextureSpec.r8ui(w, h)` enforces `GL_R8UI`, `GL_RED_INTEGER`, `GL_UNSIGNED_BYTE`, `GL_UNPACK_ALIGNMENT = 1`, and `TextureFilter.NEAREST` for min/mag. Shaders sampling `R8UI` MUST use `usampler2D` and `texelFetch`.
6. **Cross-platform window/GL rules**: OpenGL 3.3 Core + `GLFW_OPENGL_FORWARD_COMPAT = GLFW_TRUE` + `GLFW_COCOA_RETINA_FRAMEBUFFER = GLFW_TRUE`; never call `glfwSetWindowPos` on Wayland (`Window.setPosition` guards it); call `Input.installCallbacks` before `new ImGuiLayer(window)`.

## Architecture Documentation Routing

| Subsystem | Packages / Topics | Reference |
|-----------|-------------------|-----------|
| Core loop & Platform | `GameLoop`, `Application`, `TimeSource`, `Window`, `GlDebug`, `Input`, `ActionMap` | [core-and-platform.md](docs/architecture/core-and-platform.md) |
| ECS & EventBus | `Entity`, `SparseSet`, SoA stores, `World.query`, `EcsCommandBuffer`, `SystemScheduler`, `EventBus` | [ecs-and-events.md](docs/architecture/ecs-and-events.md) |
| Rendering, Assets, Debug & Modules | `ShaderProgram`, `Texture2D`, `Camera2D`, `SpriteBatch`, `AssetManager`, `ImGuiLayer`, `:module-terrain` recipe | [rendering-and-modules.md](docs/architecture/rendering-and-modules.md) |
