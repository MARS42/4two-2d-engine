package com.fourtwo.engine.graphics;

import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL20.GL_COMPILE_STATUS;
import static org.lwjgl.opengl.GL20.GL_FRAGMENT_SHADER;
import static org.lwjgl.opengl.GL20.GL_LINK_STATUS;
import static org.lwjgl.opengl.GL20.GL_TRUE;
import static org.lwjgl.opengl.GL20.GL_VERTEX_SHADER;
import static org.lwjgl.opengl.GL20.glAttachShader;
import static org.lwjgl.opengl.GL20.glCompileShader;
import static org.lwjgl.opengl.GL20.glCreateProgram;
import static org.lwjgl.opengl.GL20.glCreateShader;
import static org.lwjgl.opengl.GL20.glDeleteProgram;
import static org.lwjgl.opengl.GL20.glDeleteShader;
import static org.lwjgl.opengl.GL20.glDetachShader;
import static org.lwjgl.opengl.GL20.glGetProgramInfoLog;
import static org.lwjgl.opengl.GL20.glGetProgrami;
import static org.lwjgl.opengl.GL20.glGetShaderInfoLog;
import static org.lwjgl.opengl.GL20.glGetShaderi;
import static org.lwjgl.opengl.GL20.glGetUniformLocation;
import static org.lwjgl.opengl.GL20.glLinkProgram;
import static org.lwjgl.opengl.GL20.glShaderSource;
import static org.lwjgl.opengl.GL20.glUniform1i;
import static org.lwjgl.opengl.GL20.glUniformMatrix4fv;
import static org.lwjgl.opengl.GL20.glUseProgram;

/**
 * OpenGL 3.3 Core shader program wrapper with cached uniform locations and
 * stack-allocated matrix uploads.
 */
public final class ShaderProgram implements AutoCloseable {

    private final int programId;
    private final Map<String, Integer> uniformLocations = new HashMap<>();
    private boolean closed;

    public ShaderProgram(String vertexSource, String fragmentSource) {
        int vertexId = compileShader(GL_VERTEX_SHADER, vertexSource);
        int fragmentId;
        try {
            fragmentId = compileShader(GL_FRAGMENT_SHADER, fragmentSource);
        } catch (RuntimeException ex) {
            glDeleteShader(vertexId);
            throw ex;
        }

        int prog = glCreateProgram();
        glAttachShader(prog, vertexId);
        glAttachShader(prog, fragmentId);
        glLinkProgram(prog);

        glDetachShader(prog, vertexId);
        glDetachShader(prog, fragmentId);
        glDeleteShader(vertexId);
        glDeleteShader(fragmentId);

        if (glGetProgrami(prog, GL_LINK_STATUS) != GL_TRUE) {
            String log = glGetProgramInfoLog(prog);
            glDeleteProgram(prog);
            throw new IllegalStateException("Shader program link failed:\n" + log);
        }
        this.programId = prog;
    }

    public int id() {
        return programId;
    }

    public void bind() {
        glUseProgram(programId);
    }

    public void unbind() {
        glUseProgram(0);
    }

    public int uniformLocation(String name) {
        Integer cached = uniformLocations.get(name);
        if (cached != null) {
            return cached;
        }
        int loc = glGetUniformLocation(programId, name);
        uniformLocations.put(name, loc);
        return loc;
    }

    public void setUniformInt(String name, int value) {
        int loc = uniformLocation(name);
        if (loc >= 0) {
            glUniform1i(loc, value);
        }
    }

    public void setUniformMat4(String name, Matrix4fc matrix) {
        int loc = uniformLocation(name);
        if (loc < 0) {
            return;
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer buf = stack.mallocFloat(16);
            matrix.get(buf);
            glUniformMatrix4fv(loc, false, buf);
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        glDeleteProgram(programId);
    }

    private static int compileShader(int type, String source) {
        int id = glCreateShader(type);
        glShaderSource(id, source);
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) != GL_TRUE) {
            String log = glGetShaderInfoLog(id);
            glDeleteShader(id);
            String kind = type == GL_VERTEX_SHADER ? "vertex" : "fragment";
            throw new IllegalStateException("Failed to compile " + kind + " shader:\n" + log);
        }
        return id;
    }
}
