Antes de escribir código, conviene fijar la frontera de responsabilidades en un proyecto multi-módulo (por ejemplo, `engine-core` y `sandbox-app` en Gradle):

* **Vive dentro del Core:** ventana y contexto gráfico, entrada (*input*), *Game Loop*, ECS, Bus de Eventos, renderizador 2D base (cámara, shaders, texturas y *batching*), gestor de recursos y panel de depuración.
* **Vive fuera del Core (módulos enchufables):** terreno destructible, físicas, iluminación, partículas, animaciones y audio.

---

## Plan de construcción del Core (Java + LWJGL 3)

Cada fase está ordenada por dependencias reales y cierra con un criterio concreto de verificación para que el motor sea ejecutable desde el primer día.

1. **Configurar proyecto multi-módulo, ventana e Input:** Dependencias base: LWJGL 3 (GLFW, OpenGL, STB) y JOML.
Crea dos módulos separados (`engine-core` y `sandbox`) para garantizar desde el inicio que el motor no dependa de código de juego. Configura los nativos de LWJGL según plataforma.

* **Window:** Encapsula la inicialización de GLFW y crea un contexto **OpenGL 3.3 Core** (máxima compatibilidad) o **4.5 Core** (recomendado en Linux/Windows por *Direct State Access*, que evita errores de estado global).
* **Input:** Captura callbacks de teclado y ratón en arreglos booleanos fijos (`currentKeys`, `previousKeys`) para consultar `isDown`, `justPressed` y `justReleased` sin crear objetos por evento. Añade una capa simple de mapeo de acciones (por ejemplo, `"excavar"` asociado a clic izquierdo).

**Verificación:** Ventana ejecutándose con VSync activo, limpiando color de fondo, reportando redimensionamiento y respondiendo a acciones mapeadas.


2. **Implementar el Game Loop con Fixed Timestep:** Aísla la simulación de la tasa de refresco del monitor.
Separa el ritmo de la simulación lógica del ritmo de dibujado usando un acumulador de tiempo:

* Define una constante `FIXED_DT` (por ejemplo, `1.0 / 60.0` segundos) para actualizar la lógica determinista.
* Limita el `deltaTime` máximo por frame (por ejemplo, a `0.25` segundos) para evitar la "espiral de la muerte" cuando pauses la ejecución en el debugger.
* Calcula el factor de interpolación `alpha = accumulator / FIXED_DT` y pásalo a la fase de renderizado para suavizar el movimiento visual en monitores de 120 o 144 Hz.

**Verificación:** Contadores en consola o título de ventana mostrando exactamente 60 ticks fijos por segundo mientras el render corre libre o bloqueado por VSync.


3. **Construir el ECS ligero basado en Sparse Sets:** Sin dependencia de OpenGL — validable al 100% con tests unitarios.
Evita construir un ECS por arquetipos complejos en la primera versión; un diseño con **Sparse Sets** ofrece inserción, borrado y consulta en tiempo constante con iteración contigua en memoria.

* **Entity:** Un primitivo `int` (empaquetando índice y generación en bits para detectar entidades ya destruidas sin usar referencias a objetos).
* **ComponentStore:** Dos arreglos `int[]` (`sparse` y `dense`) más un arreglo denso de datos (o varios arreglos paralelos *SoA* para componentes críticos como transformaciones).
* **World y SystemScheduler:** Permite registrar sistemas en fases ordenadas explícitamente: `INPUT`, `FIXED_UPDATE`, `POST_UPDATE` y `RENDER`.

**Verificación:** Tests unitarios creando, iterando y destruyendo 10,000 entidades con componentes `Transform` y `Velocity`, confirmando mediante un profiler (JFR o VisualVM) que el bucle de actualización no dispara asignaciones nuevas en el *heap*.


4. **Integrar el Bus de Eventos con doble buffer:** Resuelve la comunicación entre módulos sin acoplamiento.
Implementa un `EventBus` central dentro del `World` con colas tipadas por clase de evento:

* **Doble buffer:** Cada tipo de evento mantiene una cola de lectura (los eventos visibles durante el tick actual) y una de escritura (los nuevos eventos emitidos). Al terminar la fase, un simple `swap()` intercambia las referencias y limpia el buffer previo, evitando errores de modificación concurrente.
* **Pooling para eventos frecuentes:** Para eventos masivos (como colisiones o terreno excavado), el bus expone un método `emit` que devuelve una instancia mutable preasignada de un *pool* interno para rellenar sus campos, evitando `new` dentro del *Game Loop*.

**Verificación:** Un sistema de entrada emite un evento al pulsar una tecla y un segundo sistema independiente reacciona en el bus sin importar ni referenciar al primero.


5. **Levantar el Renderer 2D base y la Cámara:** Preparado desde ya para texturas dinámicas del terreno.
Antes de meter terreno o sprites complejos, construye la tubería gráfica mínima y reutilizable:

* **ShaderProgram y Texture2D:** Wrappers delgados sobre IDs de OpenGL. Deja soportada desde ahora la creación de texturas con formatos `GL_RGBA8` y `GL_R8UI`, además de un método `updateSubRegion(...)` sobre `glTexSubImage2D` para que el futuro terreno encaje sin refactorizar.
* **Camera2D:** Matriz ortográfica con **JOML** (reutilizando matrices mutables, nunca instanciando por frame), soporte de posición, zoom y conversión exacta `screenToWorld(mx, my)`.
* **SpriteBatch:** Un único VBO dinámico que acumula quads (posición, UV, color) y ejecuta un solo *draw call* por textura o shader, haciendo *flush* automático al llenarse.

**Verificación:** Escena en `sandbox` moviendo 5,000 entidades del ECS dibujadas por el `SpriteBatch` a 60 FPS constantes con menos de 5 *draw calls*, pudiendo desplazar la cámara y hacer zoom con el ratón.


6. **Añadir gestión de recursos y Debug Overlay (ImGui):** Cierra el Core con observabilidad real antes de escalar.
Sin visibilidad interna, depurar chunks, colisiones o fugas de memoria nativa se vuelve lento.

* **AssetManager:** Caché simple indexada por clave para texturas y shaders, con liberación determinista (`disposeAll()`) al cerrar la ventana para no dejar recursos OpenGL ni buffers *off-heap* abiertos.
* **Dear ImGui (`imgui-java`):** Se renderiza como última pasada sobre la escena. Muestra FPS, milisegundos consumidos por cada sistema del `SystemScheduler`, total de entidades activas, *draw calls* del último frame y conteo de eventos disparados en el bus.

**Verificación:** Panel flotante en vivo sobre la escena de pruebas mostrando las métricas reales de cada sistema y permitiendo pausar o avanzar el *Fixed Timestep* frame por frame.


---

## Estructura sugerida de paquetes para `engine-core`

Mantener esta organización desde el paso 1 evita dependencias circulares cuando el proyecto crezca:

```text
engine-core/
├── core/        # Application, GameLoop, Time, EngineConfig
├── platform/    # Window (GLFW), Input, ActionMap
├── ecs/         # World, Entity, ComponentStore (SparseSet), System, Phase
├── events/      # EventBus, EventPool, EventQueue
├── graphics/    # Renderer2D, SpriteBatch, Shader, Texture2D, Camera2D
├── assets/      # AssetManager, FileLoader
└── debug/       # ImGuiLayer, SystemProfiler

```

En cuanto termines el paso 6, el **Core queda cerrado**: tu siguiente paso será crear un módulo separado (por ejemplo, `module-terrain`) que solo registre componentes, sistemas y eventos sobre ese `World` para montar el terreno destructible por chunks que vimos antes.

