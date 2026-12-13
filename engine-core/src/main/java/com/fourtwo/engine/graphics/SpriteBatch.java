package com.fourtwo.engine.graphics;

import com.fourtwo.engine.platform.GlDebug;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_TRIANGLES;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_INT;
import static org.lwjgl.opengl.GL11.glDrawElements;
import static org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15.GL_ELEMENT_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15.GL_STATIC_DRAW;
import static org.lwjgl.opengl.GL15.GL_STREAM_DRAW;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL15.glBufferData;
import static org.lwjgl.opengl.GL15.glBufferSubData;
import static org.lwjgl.opengl.GL15.glDeleteBuffers;
import static org.lwjgl.opengl.GL15.glGenBuffers;
import static org.lwjgl.opengl.GL15.nglBufferData;
import static org.lwjgl.opengl.GL20.glEnableVertexAttribArray;
import static org.lwjgl.opengl.GL20.glVertexAttribPointer;
import static org.lwjgl.opengl.GL30.glBindVertexArray;
import static org.lwjgl.opengl.GL30.glDeleteVertexArrays;
import static org.lwjgl.opengl.GL30.glGenVertexArrays;

/**
 * OpenGL 3.3 Core batched 2D quad renderer using a static IBO, off-heap staging buffer,
 * and VBO buffer orphaning to avoid pipeline stalls across multiple flushes per frame.
 */
public final class SpriteBatch implements AutoCloseable {

    public static final int DEFAULT_MAX_QUADS = 4096;
    private static final int VERTICES_PER_QUAD = 4;
    private static final int INDICES_PER_QUAD = 6;
    private static final int VERTEX_STRIDE_BYTES = 20;

    private static final String DEFAULT_VERT_SRC = """
            #version 330 core
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aUv;
            layout(location = 2) in vec4 aColor;
            uniform mat4 uViewProj;
            out vec2 vUv;
            out vec4 vColor;
            void main() {
                vUv = aUv;
                vColor = aColor;
                gl_Position = uViewProj * vec4(aPos, 0.0, 1.0);
            }
            """;

    private static final String DEFAULT_FRAG_SRC = """
            #version 330 core
            in vec2 vUv;
            in vec4 vColor;
            uniform sampler2D uTexture;
            out vec4 FragColor;
            void main() {
                FragColor = texture(uTexture, vUv) * vColor;
            }
            """;

    private final int maxQuads;
    private final int vboCapacityBytes;
    private final ByteBuffer stagingBuffer;
    private final int vaoId;
    private final int vboId;
    private final int iboId;
    private final ShaderProgram defaultShader;
    private final Texture2D whiteTexture;
    private final RenderStats stats = new RenderStats();

    private ShaderProgram activeShader;
    private Texture2D activeTexture;
    private Matrix4fc activeViewProj;
    private int quadCount;
    private boolean drawing;
    private boolean closed;

    public SpriteBatch() {
        this(DEFAULT_MAX_QUADS);
    }

    public SpriteBatch(int maxQuads) {
        if (maxQuads <= 0) {
            throw new IllegalArgumentException("maxQuads must be positive");
        }
        this.maxQuads = maxQuads;
        this.vboCapacityBytes = maxQuads * VERTICES_PER_QUAD * VERTEX_STRIDE_BYTES;
        this.stagingBuffer = MemoryUtil.memAlloc(vboCapacityBytes).order(ByteOrder.nativeOrder());

        this.vaoId = glGenVertexArrays();
        this.vboId = glGenBuffers();
        this.iboId = glGenBuffers();

        glBindVertexArray(vaoId);

        glBindBuffer(GL_ARRAY_BUFFER, vboId);
        nglBufferData(GL_ARRAY_BUFFER, vboCapacityBytes, MemoryUtil.NULL, GL_STREAM_DRAW);

        IntBuffer indices = MemoryUtil.memAllocInt(maxQuads * INDICES_PER_QUAD);
        try {
            int offset = 0;
            for (int i = 0; i < maxQuads; i++) {
                indices.put(offset);
                indices.put(offset + 1);
                indices.put(offset + 2);
                indices.put(offset + 2);
                indices.put(offset + 3);
                indices.put(offset);
                offset += 4;
            }
            indices.flip();
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, iboId);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices, GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(indices);
        }

        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, VERTEX_STRIDE_BYTES, 0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, VERTEX_STRIDE_BYTES, 8);
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, VERTEX_STRIDE_BYTES, 16);

        glBindVertexArray(0);

        this.defaultShader = new ShaderProgram(DEFAULT_VERT_SRC, DEFAULT_FRAG_SRC);
        ByteBuffer whitePixel = MemoryUtil.memAlloc(4);
        try {
            whitePixel.put((byte) 0xFF).put((byte) 0xFF).put((byte) 0xFF).put((byte) 0xFF).flip();
            this.whiteTexture = new Texture2D(TextureSpec.rgba8(1, 1, TextureFilter.NEAREST), whitePixel);
        } finally {
            MemoryUtil.memFree(whitePixel);
        }
        GlDebug.checkError(true, "SpriteBatch initialization");
    }

    public static int packRgba(int r, int g, int b, int a) {
        return ((a & 0xFF) << 24) | ((b & 0xFF) << 16) | ((g & 0xFF) << 8) | (r & 0xFF);
    }

    public void begin(Matrix4fc viewProjection) {
        begin(viewProjection, defaultShader);
    }

    public void begin(Matrix4fc viewProjection, ShaderProgram shader) {
        if (drawing) {
            throw new IllegalStateException("SpriteBatch.begin() called while already drawing");
        }
        this.drawing = true;
        this.activeViewProj = viewProjection;
        this.activeShader = shader != null ? shader : defaultShader;
        this.activeTexture = whiteTexture;
        this.quadCount = 0;
        this.stagingBuffer.clear();
    }

    public void draw(Texture2D texture, float x, float y, float w, float h, int abgrColor) {
        drawRegion(texture, x, y, w, h, 0.0f, 0.0f, 1.0f, 1.0f, abgrColor);
    }

    public void drawRegion(
            Texture2D texture,
            float x, float y, float w, float h,
            float u0, float v0, float u1, float v1,
            int abgrColor
    ) {
        Texture2D resolved = texture != null ? texture : whiteTexture;
        prepareBatchFor(resolved);

        putVertex(x, y, u0, v0, abgrColor);
        putVertex(x + w, y, u1, v0, abgrColor);
        putVertex(x + w, y + h, u1, v1, abgrColor);
        putVertex(x, y + h, u0, v1, abgrColor);
        quadCount++;
    }

    public void drawCenteredRotated(
            Texture2D texture,
            float cx, float cy, float w, float h,
            float angleRadians,
            int abgrColor
    ) {
        Texture2D resolved = texture != null ? texture : whiteTexture;
        prepareBatchFor(resolved);

        float hw = w * 0.5f;
        float hh = h * 0.5f;
        if (angleRadians == 0.0f) {
            putVertex(cx - hw, cy - hh, 0.0f, 0.0f, abgrColor);
            putVertex(cx + hw, cy - hh, 1.0f, 0.0f, abgrColor);
            putVertex(cx + hw, cy + hh, 1.0f, 1.0f, abgrColor);
            putVertex(cx - hw, cy + hh, 0.0f, 1.0f, abgrColor);
        } else {
            float cos = (float) Math.cos(angleRadians);
            float sin = (float) Math.sin(angleRadians);
            putVertex(cx + (-hw * cos - (-hh) * sin), cy + (-hw * sin + (-hh) * cos), 0.0f, 0.0f, abgrColor);
            putVertex(cx + (hw * cos - (-hh) * sin), cy + (hw * sin + (-hh) * cos), 1.0f, 0.0f, abgrColor);
            putVertex(cx + (hw * cos - hh * sin), cy + (hw * sin + hh * cos), 1.0f, 1.0f, abgrColor);
            putVertex(cx + (-hw * cos - hh * sin), cy + (-hw * sin + hh * cos), 0.0f, 1.0f, abgrColor);
        }
        quadCount++;
    }

    public void flush() {
        if (quadCount == 0) {
            return;
        }
        stagingBuffer.flip();

        activeShader.bind();
        activeShader.setUniformMat4("uViewProj", activeViewProj);
        activeShader.setUniformInt("uTexture", 0);
        activeTexture.bind(0);

        glBindVertexArray(vaoId);
        glBindBuffer(GL_ARRAY_BUFFER, vboId);
        // Orphan the streaming VBO before uploading to avoid driver synchronization stalls.
        nglBufferData(GL_ARRAY_BUFFER, vboCapacityBytes, MemoryUtil.NULL, GL_STREAM_DRAW);
        glBufferSubData(GL_ARRAY_BUFFER, 0, stagingBuffer);

        glDrawElements(GL_TRIANGLES, quadCount * INDICES_PER_QUAD, GL_UNSIGNED_INT, 0);
        stats.recordFlush(quadCount);

        stagingBuffer.clear();
        quadCount = 0;
    }

    public void end() {
        if (!drawing) {
            throw new IllegalStateException("SpriteBatch.end() called without matching begin()");
        }
        flush();
        glBindVertexArray(0);
        activeShader.unbind();
        drawing = false;
    }

    public Texture2D whiteTexture() {
        return whiteTexture;
    }

    public RenderStats stats() {
        return stats;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        whiteTexture.close();
        defaultShader.close();
        glDeleteBuffers(iboId);
        glDeleteBuffers(vboId);
        glDeleteVertexArrays(vaoId);
        MemoryUtil.memFree(stagingBuffer);
    }

    private void prepareBatchFor(Texture2D resolvedTexture) {
        if (!drawing) {
            throw new IllegalStateException("SpriteBatch.draw() called outside begin()/end()");
        }
        if (activeTexture != resolvedTexture || quadCount >= maxQuads) {
            flush();
            activeTexture = resolvedTexture;
        }
    }

    private void putVertex(float x, float y, float u, float v, int abgrColor) {
        stagingBuffer.putFloat(x);
        stagingBuffer.putFloat(y);
        stagingBuffer.putFloat(u);
        stagingBuffer.putFloat(v);
        stagingBuffer.putInt(abgrColor);
    }
}
