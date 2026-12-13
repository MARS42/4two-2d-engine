package com.fourtwo.engine.graphics;

import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class Camera2DTest {

    @Test
    void screenToWorldMapsLogicalCoordinatesAcrossZoomAndTranslation() {
        Camera2D camera = new Camera2D(1280.0f, 720.0f);
        camera.setPosition(150.0f, -80.0f);
        camera.setZoom(2.5f);

        Vector2f worldOut = new Vector2f();
        camera.screenToWorld(640.0f, 360.0f, 1280, 720, worldOut);
        assertEquals(150.0f, worldOut.x, 1e-3f);
        assertEquals(-80.0f, worldOut.y, 1e-3f);

        // Round-trip an arbitrary world point through viewProjection -> logical screen -> screenToWorld.
        Vector4f clip = new Vector4f(235.0f, 40.0f, 0.0f, 1.0f).mul(camera.viewProjection());
        float logicalX = (clip.x * 0.5f + 0.5f) * 1280.0f;
        float logicalY = (0.5f - clip.y * 0.5f) * 720.0f;

        camera.screenToWorld(logicalX, logicalY, 1280, 720, worldOut);
        assertEquals(235.0f, worldOut.x, 1e-2f);
        assertEquals(40.0f, worldOut.y, 1e-2f);
    }

    @Test
    void cleanCameraReusesSameMatrixInstance() {
        Camera2D camera = new Camera2D(800.0f, 600.0f);
        var first = camera.viewProjection();
        var second = camera.viewProjection();
        assertSame(first, second);
    }
}
