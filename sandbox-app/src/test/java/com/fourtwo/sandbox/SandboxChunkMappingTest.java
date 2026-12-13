package com.fourtwo.sandbox;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SandboxChunkMappingTest {

    @Test
    void mapsWorldCoordinatesToClampedChunkSubRegions() {
        int[] rect = new int[4];

        // Outside the [-128, 128) chunk quad.
        assertFalse(SandboxMain.mapWorldToChunkRegion(-128.1f, 0.0f, rect));
        assertFalse(SandboxMain.mapWorldToChunkRegion(128.0f, 0.0f, rect));

        // Center (0, 0) maps to texel (32, 32) -> 7x7 brush [29..36).
        assertTrue(SandboxMain.mapWorldToChunkRegion(0.0f, 0.0f, rect));
        assertArrayEquals(new int[]{29, 29, 7, 7}, rect);

        // Bottom-left corner (-128, -128) maps to texel (0, 0) -> clamped [0..4) x [0..4).
        assertTrue(SandboxMain.mapWorldToChunkRegion(-128.0f, -128.0f, rect));
        assertArrayEquals(new int[]{0, 0, 4, 4}, rect);
    }
}
