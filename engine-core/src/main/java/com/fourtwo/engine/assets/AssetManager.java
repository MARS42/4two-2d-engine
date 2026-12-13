package com.fourtwo.engine.assets;

import com.fourtwo.engine.graphics.ShaderProgram;
import com.fourtwo.engine.graphics.Texture2D;
import com.fourtwo.engine.graphics.TextureFilter;
import com.fourtwo.engine.graphics.TextureSpec;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Key-indexed cache for GPU and native assets supporting deterministic reverse-order
 * disposal via {@link #disposeAll()} / {@link #close()}.
 */
public final class AssetManager implements AutoCloseable {

    private final Map<String, AutoCloseable> assets = new HashMap<>();
    private final List<String> registrationOrder = new ArrayList<>();
    private boolean disposed;

    public <T extends AutoCloseable> T register(String key, T asset) {
        if (disposed) {
            throw new IllegalStateException("AssetManager is already disposed");
        }
        if (key == null || key.isBlank() || asset == null) {
            throw new IllegalArgumentException("Asset key and instance must not be blank/null");
        }
        if (assets.containsKey(key)) {
            throw new IllegalArgumentException("Duplicate asset key: " + key);
        }
        assets.put(key, asset);
        registrationOrder.add(key);
        return asset;
    }

    public boolean contains(String key) {
        return assets.containsKey(key);
    }

    public <T extends AutoCloseable> T get(String key, Class<T> type) {
        AutoCloseable asset = assets.get(key);
        if (asset == null) {
            throw new IllegalArgumentException("Asset not found: " + key);
        }
        if (!type.isInstance(asset)) {
            throw new IllegalArgumentException(
                    "Asset '" + key + "' has type " + asset.getClass().getSimpleName()
                            + ", expected " + type.getSimpleName());
        }
        return type.cast(asset);
    }

    public ShaderProgram loadShader(String key, String vertResourcePath, String fragResourcePath) {
        if (assets.containsKey(key)) {
            return get(key, ShaderProgram.class);
        }
        String vert = ClasspathFileLoader.readText(vertResourcePath);
        String frag = ClasspathFileLoader.readText(fragResourcePath);
        return register(key, new ShaderProgram(vert, frag));
    }

    public Texture2D loadTexture(String key, String resourcePath, TextureFilter filter) {
        if (assets.containsKey(key)) {
            return get(key, Texture2D.class);
        }
        ByteBuffer encoded = ClasspathFileLoader.readBytesOffHeap(resourcePath);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer channels = stack.mallocInt(1);
            STBImage.stbi_set_flip_vertically_on_load(true);
            ByteBuffer pixels = STBImage.stbi_load_from_memory(encoded, w, h, channels, 4);
            if (pixels == null) {
                throw new IllegalStateException(
                        "Failed to decode image '" + resourcePath + "': " + STBImage.stbi_failure_reason());
            }
            try {
                TextureSpec spec = TextureSpec.rgba8(w.get(0), h.get(0), filter);
                return register(key, new Texture2D(spec, pixels));
            } finally {
                STBImage.stbi_image_free(pixels);
            }
        } finally {
            MemoryUtil.memFree(encoded);
        }
    }

    public void disposeAll() {
        if (disposed) {
            return;
        }
        disposed = true;
        RuntimeException firstError = null;
        for (int i = registrationOrder.size() - 1; i >= 0; i--) {
            String key = registrationOrder.get(i);
            AutoCloseable asset = assets.get(key);
            if (asset != null) {
                try {
                    asset.close();
                } catch (Exception ex) {
                    if (firstError == null) {
                        firstError = new RuntimeException("Failed closing asset: " + key, ex);
                    }
                }
            }
        }
        assets.clear();
        registrationOrder.clear();
        if (firstError != null) {
            throw firstError;
        }
    }

    @Override
    public void close() {
        disposeAll();
    }
}
