package com.fourtwo.engine.graphics;

/**
 * Validated texture creation specification enforcing OpenGL invariants (e.g., integer
 * {@link TextureFormat#R8UI} textures require {@link TextureFilter#NEAREST}).
 */
public record TextureSpec(
        int width,
        int height,
        TextureFormat format,
        TextureFilter minFilter,
        TextureFilter magFilter
) {
    public TextureSpec {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Texture dimensions must be positive: " + width + "x" + height);
        }
        if (format == null || minFilter == null || magFilter == null) {
            throw new IllegalArgumentException("Texture format and filters must not be null");
        }
        if (format.isInteger() && (minFilter != TextureFilter.NEAREST || magFilter != TextureFilter.NEAREST)) {
            throw new IllegalArgumentException("Integer texture format " + format + " requires NEAREST filtering");
        }
    }

    public static TextureSpec rgba8(int width, int height, TextureFilter filter) {
        return new TextureSpec(width, height, TextureFormat.RGBA8, filter, filter);
    }

    public static TextureSpec r8ui(int width, int height) {
        return new TextureSpec(width, height, TextureFormat.R8UI, TextureFilter.NEAREST, TextureFilter.NEAREST);
    }
}
