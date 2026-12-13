package com.fourtwo.engine.ecs;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchitectureBoundaryTest {

    private static final List<String> FORBIDDEN_HEADLESS_IMPORTS = List.of(
            "import org.lwjgl",
            "import imgui",
            "import com.fourtwo.engine.platform",
            "import com.fourtwo.engine.graphics",
            "import com.fourtwo.engine.assets",
            "import com.fourtwo.engine.debug"
    );

    private static final List<String> FORBIDDEN_AWT_IMPORTS = List.of(
            "import java.awt",
            "import javax.swing",
            "import javax.imageio"
    );

    private static final List<String> FORBIDDEN_DEBUG_IMPORTS = List.of(
            "import com.fourtwo.engine.debug",
            "import imgui"
    );

    @Test
    void ecsAndEventsRemainHeadlessAndAwtIsBannedEverywhere() throws IOException {
        Path engineCoreSrc = resolveExisting(
                Path.of("src/main/java"),
                Path.of("engine-core/src/main/java")
        );
        assertTrue(Files.isDirectory(engineCoreSrc), "Could not locate engine-core/src/main/java");

        checkPackageForbiddenImports(engineCoreSrc.resolve("com/fourtwo/engine/ecs"), FORBIDDEN_HEADLESS_IMPORTS);
        checkPackageForbiddenImports(engineCoreSrc.resolve("com/fourtwo/engine/events"), FORBIDDEN_HEADLESS_IMPORTS);
        checkPackageForbiddenImports(engineCoreSrc.resolve("com/fourtwo/engine/platform"), FORBIDDEN_DEBUG_IMPORTS);
        checkPackageForbiddenImports(engineCoreSrc.resolve("com/fourtwo/engine/graphics"), FORBIDDEN_DEBUG_IMPORTS);
        checkPackageForbiddenImports(engineCoreSrc.resolve("com/fourtwo/engine/assets"), FORBIDDEN_DEBUG_IMPORTS);
        checkPackageForbiddenImports(engineCoreSrc, FORBIDDEN_AWT_IMPORTS);

        Path sandboxSrc = resolveExisting(
                Path.of("../sandbox-app/src/main/java"),
                Path.of("sandbox-app/src/main/java")
        );
        if (Files.isDirectory(sandboxSrc)) {
            checkPackageForbiddenImports(sandboxSrc, FORBIDDEN_AWT_IMPORTS);
        }
    }

    private static Path resolveExisting(Path... candidates) {
        for (Path candidate : candidates) {
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        return candidates[0];
    }

    private static void checkPackageForbiddenImports(Path root, List<String> forbiddenPrefixes) throws IOException {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String trimmed = lines.get(i).trim();
                    for (String prefix : forbiddenPrefixes) {
                        assertTrue(!trimmed.startsWith(prefix),
                                "Forbidden import '" + trimmed + "' in " + file + ":" + (i + 1));
                    }
                }
            }
        }
    }
}
