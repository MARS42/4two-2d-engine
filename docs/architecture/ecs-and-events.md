# Headless ECS & Pooled EventBus

Packages: `com.fourtwo.engine.ecs`, `com.fourtwo.engine.events`.
Both packages are **100% headless** (enforced by `ArchitectureBoundaryTest`): zero imports from `org.lwjgl.*`, `imgui.*`, `platform`, `graphics`, `assets`, `debug`, or `java.awt.*`.

## Entity Encoding & Lifecycle

### `Entity` Bit Layout (32-bit `int`)

```text
 31                20 19                             0
+--------------------+--------------------------------+
|  generation (12b)  |           index (20b)          |
+--------------------+--------------------------------+
```

- `INDEX_BITS = 20`, `INDEX_MASK = 0xFFFFF`, `MAX_INDEX = INDEX_MASK - 1` (`1,048,574`).
- `GEN_SHIFT = 20`, `GEN_MASK = 0xFFF` (`4,096` generations per slot).
- `NULL_ENTITY = -1` (`0xFFFFFFFF`). Reserving index `0xFFFFF` guarantees `Entity.pack(index, generation)` never produces `-1`.
- Static helpers: `Entity.pack(index, generation)`, `Entity.index(entity)`, `Entity.generation(entity)`.

### `EntityManager`

- `create()`: pops a recycled slot from `freeList` if `freeCount > 0`, otherwise advances `nextIndex` (throws `IllegalStateException` above `Entity.MAX_INDEX`), and returns `Entity.pack(index, generations[index])`.
- `destroy(int entity)`: validates `isAlive(entity)`, increments `generations[index] = (generations[index] + 1) & Entity.GEN_MASK`, pushes `index` onto `freeList`, and decrements `activeCount`.
- `isAlive(int entity)`: checks `entity != NULL_ENTITY`, `index < nextIndex`, and `generations[index] == Entity.generation(entity)`.

## Sparse-Set Storage & SoA Fast Paths

### `SparseSet`

- Maintains `sparse[]` (entity index -> dense slot, `-1` when absent) and `dense[]` (dense slot -> packed `entity`).
- `O(1)` `add(int)`, `contains(int)`, `denseIndexOf(int)`, `entityAtDense(int)`, `forEach(EntityConsumer)`.
- **Swap-and-pop alignment**: `removeAndReturnSwappedDenseIndex(int entity)` overwrites the removed dense slot with the last element and returns the overwritten `denseIdx` (or `-1` if absent) so parallel SoA/object arrays swap the exact same slot with zero gaps.

### Built-In Stores (`ComponentStorage`)

All component stores implement `ComponentStorage` (`has`, `remove`, `size`, `entityAtDense`, `denseIndexOf`, `forEachEntity`).

| Store | Layout | Purpose & Hot-Path API |
|-------|--------|------------------------|
| `TransformStore` | SoA `float[]` (`x`, `y`, `prevX`, `prevY`, `rotation`, `prevRotation`, `scaleX`, `scaleY`) | `add(entity, x, y[, rot, sx, sy])`, `snapshotPrevious()` (`System.arraycopy` at pre-tick), `lerpX(denseIdx, alpha)`, `lerpY(denseIdx, alpha)`, `lerpRotation(denseIdx, alpha)` |
| `VelocityStore` | SoA `float[]` (`vx`, `vy`) | `add(entity, vx, vy)`, direct primitive `vx()` / `vy()` array access |
| `PooledComponentStore<T extends Resettable>` | `SparseSet` + `Object[] denseData` + pre-allocated `Object[] pool` | `add(entity)` obtains & `reset()`s a pooled instance; `get(entity)`; `remove(entity)` swap-and-pops and returns instance to pool |

## `World`, Queries, Commands & `SystemScheduler`

### `World`

- Owns `EntityManager`, built-in `TransformStore` (`transforms()`) and `VelocityStore` (`velocities()`), `EcsCommandBuffer` (`commands()`), `SystemScheduler` (`scheduler()`), and `EventBus` (`events()`).
- Custom stores register via `world.registerStore(Class<?> componentType, Supplier<S> factory)` and retrieve via `world.store(Class<?> componentType)`.
- `destroyEntityImmediate(int entity)` removes the entity from every registered `ComponentStorage` and recycles its ID in `EntityManager`.

### Smallest-Set Primitive Queries (`World.query`)

- `query(ComponentStorage a, ComponentStorage b, EntityConsumer)` and `query(a, b, c, EntityConsumer)`.
- Picks the store with the smallest `size()` as the iteration driver, loops `0 .. driver.size() - 1` using `driver.entityAtDense(i)`, checks `other.has(entity)` (`O(1)`), and invokes `EntityConsumer.accept(int entity)` — **zero iterators, zero `Integer` boxing**.

### `EcsCommandBuffer`

- Defers structural changes requested during active sparse-set iteration (`destroyEntity(int)`, `removeComponent(int, ComponentStorage)`).
- `World.runPhase(Phase, dt, alpha)` executes the phase's systems and automatically calls `commands.flush(this)` after every phase **except** `Phase.RENDER`.
- `flush(World)` removes queued components first (nulling `removeStores[i]` refs) and then calls `world.destroyEntityImmediate(...)`.

### `SystemScheduler` & `Phase`

- Execution order of `Phase`: `INPUT` -> `FIXED_UPDATE` -> `POST_UPDATE` -> `RENDER`.
- `EngineSystem(String name, Phase phase)`: subclasses implement `execute(World world, double dt, float alpha)`.
- `SystemScheduler.register(EngineSystem)` requires unique system names; `runPhase(...)` iterates via indexed `for` loops (zero iterator allocation) and records `System.nanoTime()` durations per system (`systemDurationNs(String)` / `systemDurationNs(int)`).

## Double-Buffered `EventBus` (`events`)

### Components & Pooling

- `EventPool<E extends Resettable>`: pre-allocates `Object[]` (`Math.max(8, initialCapacity)`). `obtain()` pops & calls `reset()`, `release(E)` calls `reset()` & returns to pool.
- `EventChannel<E extends Resettable>`: owns two `Object[]` buffers (`writeBuffer`, `readBuffer`) and an `EventPool<>(factory, cap * 2)`.
  - `obtain()` writes into `writeBuffer`.
  - `forEach(Consumer<E>)` reads `0 .. readCount - 1` from `readBuffer`.
  - `swap()` releases all `readBuffer` objects back to `pool` (nulling slots), swaps `readBuffer` <-> `writeBuffer`, sets `writeCount = 0`, and records `lastSwappedCount`.
- `EventBus`:
  - `register(Class<E> eventType, Supplier<E> factory, EventLifetime lifetime, int initialCapacity)`
  - `obtain(Class<E>)` / `forEach(Class<E>, Consumer<E>)`
  - `swapTickChannels()` / `swapFrameChannels()`
  - Observability: `channelCount()`, `channelAt(int)`, `totalEventsLastTick()`, `totalEventsLastFrame()`.

### `EventLifetime` & Tick/Frame Wiring

| Channel Lifetime | Swapped At | Purpose |
|------------------|------------|---------|
| `EventLifetime.TICK` | `onPostTick()` (`world.events().swapTickChannels()`) | Gameplay commands/collisions (never dropped on 0-tick render frames) |
| `EventLifetime.FRAME` | `onEndFrame()` (`world.events().swapFrameChannels()`) | Window resize, UI, debug telemetry |

Canonical loop wiring (matching `SandboxMain`):

1. `onInput(frameDt)` -> `world.runPhase(Phase.INPUT, frameDt, 0f)` (producers may `obtain()` `TICK` events from `*Tick` input edges)
2. `onPreTick()` -> `world.snapshotTransforms()`
3. `onFixedUpdate(fixedDt)` -> `world.runPhase(Phase.FIXED_UPDATE, fixedDt, 0f)`
4. `onPostUpdate(fixedDt)` -> `world.runPhase(Phase.POST_UPDATE, fixedDt, 0f)`
5. `onPostTick()` -> `world.events().swapTickChannels()`, then `input.endTick()`
6. `onRender(alpha)` -> interpolate `TransformStore` (`lerpX/Y/Rotation`) & draw
7. `onEndFrame()` -> `world.events().swapFrameChannels()`, then `input.endFrame()`
