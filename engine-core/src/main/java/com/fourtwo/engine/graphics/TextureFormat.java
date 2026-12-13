package com.fourtwo.engine.graphics;

import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_RGBA8;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL30.GL_R8UI;
import static org.lwjgl.opengl.GL30.GL_RED_INTEGER;

/**
 * Supported OpenGL 3.3 Core texture pixel formats. {@link #R8UI} enforces integer upload
 * ({@code GL_RED_INTEGER}) and 1-byte unpack alignment for chunk material maps.
 */
public enum TextureFormat {
    RGBA8(GL_RGBA8, GL_RGBA, GL_UNSIGNED_BYTE, 4, 4, false),
    R8UI(GL_R8UI, GL_RED_INTEGER, GL_UNSIGNED_BYTE, 1, 1, true);

    private final int internalFormat;
    private final int uploadFormat;
    private final int pixelType;
    private final int bytesPerPixel;
    private final int unpackAlignment;
    private final boolean integer;

    TextureFormat(int internalFormat, int uploadFormat, int pixelType, int bytesPerPixel, int unpackAlignment, boolean integer) {
        this.internalFormat = internalFormat;
        this.uploadFormat = uploadFormat;
        this.pixelType = pixelType;
        this.bytesPerPixel = bytesPerPixel;
        this.unpackAlignment = unpackAlignment;
        this.integer = integer;
    }

    public int internalFormat() {
        return internalFormat;
    }

    public int uploadFormat() {
        return uploadFormat;
    }

    public int pixelType() {
        return pixelType;
    }

    public int bytesPerPixel() {
        return bytesPerPixel;
    }

    public int unpackAlignment() {
        return unpackAlignment;
    }

    public boolean isInteger() {
        return integer;
    }
}
