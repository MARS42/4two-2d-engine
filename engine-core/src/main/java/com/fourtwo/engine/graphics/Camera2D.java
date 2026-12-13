package com.fourtwo.engine.graphics;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * 2D orthographic camera reusing mutable JOML matrices with zero per-frame allocations
 * and exact logical-screen-to-world picking under HiDPI/Retina scaling.
 */
public final class Camera2D {

    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f view = new Matrix4f();
    private final Matrix4f viewProjection = new Matrix4f();
    private final Matrix4f inverseViewProjection = new Matrix4f();
    private final Vector3f scratch = new Vector3f();

    private float viewportWidth;
    private float viewportHeight;
    private float x;
    private float y;
    private float zoom = 1.0f;
    private boolean dirty = true;

    public Camera2D(float logicalViewportWidth, float logicalViewportHeight) {
        setViewport(logicalViewportWidth, logicalViewportHeight);
    }

    public void setViewport(float logicalWidth, float logicalHeight) {
        float w = Math.max(1.0f, logicalWidth);
        float h = Math.max(1.0f, logicalHeight);
        if (w != viewportWidth || h != viewportHeight) {
            this.viewportWidth = w;
            this.viewportHeight = h;
            this.dirty = true;
        }
    }

    public void setPosition(float x, float y) {
        if (x != this.x || y != this.y) {
            this.x = x;
            this.y = y;
            this.dirty = true;
        }
    }

    public void translate(float dx, float dy) {
        if (dx != 0.0f || dy != 0.0f) {
            this.x += dx;
            this.y += dy;
            this.dirty = true;
        }
    }

    public void setZoom(float zoom) {
        float clamped = Math.max(0.05f, Math.min(50.0f, zoom));
        if (clamped != this.zoom) {
            this.zoom = clamped;
            this.dirty = true;
        }
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float zoom() {
        return zoom;
    }

    public Matrix4fc viewProjection() {
        updateIfDirty();
        return viewProjection;
    }

    public Vector2f screenToWorld(float logicalMouseX, float logicalMouseY, int windowLogicalW, int windowLogicalH, Vector2f dest) {
        updateIfDirty();
        float ndcX = (logicalMouseX / Math.max(1, windowLogicalW)) * 2.0f - 1.0f;
        float ndcY = 1.0f - (logicalMouseY / Math.max(1, windowLogicalH)) * 2.0f;
        scratch.set(ndcX, ndcY, 0.0f).mulPosition(inverseViewProjection);
        dest.set(scratch.x, scratch.y);
        return dest;
    }

    private void updateIfDirty() {
        if (!dirty) {
            return;
        }
        float halfW = (viewportWidth / zoom) * 0.5f;
        float halfH = (viewportHeight / zoom) * 0.5f;
        projection.setOrtho(-halfW, halfW, -halfH, halfH, -1.0f, 1.0f);
        view.identity().translate(-x, -y, 0.0f);
        projection.mul(view, viewProjection);
        viewProjection.invert(inverseViewProjection);
        dirty = false;
    }
}
