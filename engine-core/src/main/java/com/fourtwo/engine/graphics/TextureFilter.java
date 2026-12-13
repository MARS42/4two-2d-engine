package com.fourtwo.engine.graphics;

import static org.lwjgl.opengl.GL11.GL_LINEAR;
import static org.lwjgl.opengl.GL11.GL_NEAREST;

/**
 * Texture sampling filters supported on OpenGL 3.3 Core textures.
 */
public enum TextureFilter {
    NEAREST(GL_NEAREST),
    LINEAR(GL_LINEAR);

    private final int glEnum;

    TextureFilter(int glEnum) {
        this.glEnum = glEnum;
    }

    public int glEnum() {
        return glEnum;
    }
}
