package com.fourtwo.engine.assets;

import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * Loads UTF-8 text and binary classpath resources into off-heap {@link ByteBuffer}s without
 * touching {@code java.awt.*} or {@code javax.imageio.*}.
 */
public final class ClasspathFileLoader {

    private ClasspathFileLoader() {
    }

    public static String readText(String resourcePath) {
        String normalized = normalize(resourcePath);
        try (InputStream in = ClasspathFileLoader.class.getClassLoader().getResourceAsStream(normalized)) {
            if (in == null) {
                throw new IllegalArgumentException("Classpath resource not found: " + resourcePath);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read resource: " + resourcePath, ex);
        }
    }

    /**
     * Reads a classpath resource into a native off-heap {@link ByteBuffer} allocated via
     * {@link MemoryUtil#memAlloc(int)}. Caller owns and must free it with {@link MemoryUtil#memFree}.
     */
    public static ByteBuffer readBytesOffHeap(String resourcePath) {
        String normalized = normalize(resourcePath);
        try (InputStream in = ClasspathFileLoader.class.getClassLoader().getResourceAsStream(normalized)) {
            if (in == null) {
                throw new IllegalArgumentException("Classpath resource not found: " + resourcePath);
            }
            byte[] bytes = in.readAllBytes();
            ByteBuffer buffer = MemoryUtil.memAlloc(bytes.length);
            buffer.put(bytes).flip();
            return buffer;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read binary resource: " + resourcePath, ex);
        }
    }

    private static String normalize(String path) {
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Resource path must not be blank");
        }
        return path.startsWith("/") ? path.substring(1) : path;
    }
}
