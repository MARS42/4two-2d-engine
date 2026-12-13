package com.fourtwo.engine.assets;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssetManagerTest {

    private static final class FakeAsset implements AutoCloseable {
        final String name;
        final List<String> closeLog;
        int closeCount;

        FakeAsset(String name, List<String> closeLog) {
            this.name = name;
            this.closeLog = closeLog;
        }

        @Override
        public void close() {
            closeCount++;
            closeLog.add(name);
        }
    }

    private static final class OtherAsset implements AutoCloseable {
        @Override
        public void close() {
        }
    }

    @Test
    void cacheHitTypeCheckAndReverseOrderIdempotentDisposal() {
        List<String> closeLog = new ArrayList<>();
        AssetManager assets = new AssetManager();

        FakeAsset a = new FakeAsset("first", closeLog);
        FakeAsset b = new FakeAsset("second", closeLog);
        FakeAsset c = new FakeAsset("third", closeLog);

        assets.register("a", a);
        assets.register("b", b);
        assets.register("c", c);

        assertTrue(assets.contains("b"));
        assertSame(b, assets.get("b", FakeAsset.class));
        assertThrows(IllegalArgumentException.class, () -> assets.get("missing", FakeAsset.class));
        assertThrows(IllegalArgumentException.class, () -> assets.get("a", OtherAsset.class));

        assets.close();
        assertEquals(List.of("third", "second", "first"), closeLog);

        // Idempotent second close must not re-close already disposed assets.
        assets.close();
        assertEquals(1, a.closeCount);
        assertEquals(1, b.closeCount);
        assertEquals(1, c.closeCount);
    }
}
