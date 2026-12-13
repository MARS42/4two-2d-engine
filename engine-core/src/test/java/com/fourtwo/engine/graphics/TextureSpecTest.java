package com.fourtwo.engine.graphics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.GL_RGBA8;
import static org.lwjgl.opengl.GL30.GL_R8UI;
import static org.lwjgl.opengl.GL30.GL_RED_INTEGER;

class TextureSpecTest {

    @Test
    void integerR8uiFormatEnforcesNearestFilterAndTightUnpackAlignment() {
        assertTrue(TextureFormat.R8UI.isInteger());
        assertEquals(GL_R8UI, TextureFormat.R8UI.internalFormat());
        assertEquals(GL_RED_INTEGER, TextureFormat.R8UI.uploadFormat());
        assertEquals(GL_UNSIGNED_BYTE, TextureFormat.R8UI.pixelType());
        assertEquals(1, TextureFormat.R8UI.bytesPerPixel());
        assertEquals(1, TextureFormat.R8UI.unpackAlignment());

        assertFalse(TextureFormat.RGBA8.isInteger());
        assertEquals(GL_RGBA8, TextureFormat.RGBA8.internalFormat());
        assertEquals(GL_RGBA, TextureFormat.RGBA8.uploadFormat());
        assertEquals(4, TextureFormat.RGBA8.bytesPerPixel());

        TextureSpec valid = new TextureSpec(64, 64, TextureFormat.R8UI, TextureFilter.NEAREST, TextureFilter.NEAREST);
        assertEquals(64, valid.width());

        assertThrows(IllegalArgumentException.class, () ->
                new TextureSpec(64, 64, TextureFormat.R8UI, TextureFilter.LINEAR, TextureFilter.NEAREST));
        assertThrows(IllegalArgumentException.class, () ->
                new TextureSpec(64, 64, TextureFormat.R8UI, TextureFilter.NEAREST, TextureFilter.LINEAR));
    }
}
