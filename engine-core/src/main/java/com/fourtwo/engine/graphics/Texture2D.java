package com.fourtwo.engine.graphics;

import com.fourtwo.engine.platform.GlDebug;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11.GL_UNPACK_ALIGNMENT;
import static org.lwjgl.opengl.GL11.glBindTexture;
import static org.lwjgl.opengl.GL11.glDeleteTextures;
import static org.lwjgl.opengl.GL11.glGenTextures;
import static org.lwjgl.opengl.GL11.glPixelStorei;
import static org.lwjgl.opengl.GL11.glTexImage2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL11.glTexSubImage2D;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;

/**
 * OpenGL 3.3 Core 2D texture supporting {@link TextureFormat#RGBA8} sprites and
 * {@link TextureFormat#R8UI} integer chunk maps with partial sub-region updates.
 */
public final class Texture2D implements AutoCloseable {

    private final TextureSpec spec;
    private final int textureId;
    private boolean closed;

    public Texture2D(TextureSpec spec, ByteBuffer initialOffHeapData) {
        if (spec == null) {
            throw new IllegalArgumentException("spec must not be null");
        }
        if (initialOffHeapData != null) {
            validateBuffer(initialOffHeapData, spec.width(), spec.height(), spec.format());
        }
        this.spec = spec;
        this.textureId = glGenTextures();

        glBindTexture(GL_TEXTURE_2D, textureId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, spec.minFilter().glEnum());
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, spec.magFilter().glEnum());
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

        TextureFormat fmt = spec.format();
        glPixelStorei(GL_UNPACK_ALIGNMENT, fmt.unpackAlignment());
        glTexImage2D(
                GL_TEXTURE_2D,
                0,
                fmt.internalFormat(),
                spec.width(),
                spec.height(),
                0,
                fmt.uploadFormat(),
                fmt.pixelType(),
                initialOffHeapData
        );
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glBindTexture(GL_TEXTURE_2D, 0);
        GlDebug.checkError(true, "Texture2D creation (" + fmt + ")");
    }

    public void updateSubRegion(int x, int y, int width, int height, ByteBuffer offHeapData) {
        if (closed) {
            throw new IllegalStateException("Texture2D is already closed");
        }
        if (x < 0 || y < 0 || width <= 0 || height <= 0
                || x + width > spec.width() || y + height > spec.height()) {
            throw new IllegalArgumentException(
                    "Sub-region out of bounds: (" + x + "," + y + " " + width + "x" + height
                            + ") for texture " + spec.width() + "x" + spec.height());
        }
        TextureFormat fmt = spec.format();
        validateBuffer(offHeapData, width, height, fmt);

        glBindTexture(GL_TEXTURE_2D, textureId);
        glPixelStorei(GL_UNPACK_ALIGNMENT, fmt.unpackAlignment());
        glTexSubImage2D(
                GL_TEXTURE_2D,
                0,
                x,
                y,
                width,
                height,
                fmt.uploadFormat(),
                fmt.pixelType(),
                offHeapData
        );
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glBindTexture(GL_TEXTURE_2D, 0);
        GlDebug.checkError(true, "Texture2D.updateSubRegion (" + fmt + ")");
    }

    public void bind(int unit) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(GL_TEXTURE_2D, textureId);
    }

    public int id() {
        return textureId;
    }

    public TextureSpec spec() {
        return spec;
    }

    public int width() {
        return spec.width();
    }

    public int height() {
        return spec.height();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        glDeleteTextures(textureId);
    }

    private static void validateBuffer(ByteBuffer buf, int w, int h, TextureFormat fmt) {
        if (buf == null || !buf.isDirect()) {
            throw new IllegalArgumentException("Texture upload requires a non-null direct off-heap ByteBuffer");
        }
        int required = w * h * fmt.bytesPerPixel();
        if (buf.remaining() < required) {
            throw new IllegalArgumentException(
                    "Insufficient buffer bytes: expected >= " + required + ", got " + buf.remaining());
        }
    }
}
