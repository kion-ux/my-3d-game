package dev.shirushi.lab;

import dev.shirushi.engine.gl.Tex;
import dev.shirushi.engine.model.VertexSink;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.lwjgl.opengl.GL32C.*;

/** 地形と生き物の描画。陰影の付け方は Minecraft に合わせてある。 */
final class SceneDraw implements VertexSink {
    private static final int STRIDE = 36; // pos3f uv2f col4ub nor3f
    private final int program, vao, vbo;
    private long buf = MemoryUtil.nmemAllocChecked(1 << 20);
    private long cap = 1 << 20;
    private int count;

    SceneDraw() {
        program = link("scene");
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
    }

    static int link(String name) {
        int v = compile(GL_VERTEX_SHADER, name + ".vert"), f = compile(GL_FRAGMENT_SHADER, name + ".frag"), p = glCreateProgram();
        glAttachShader(p, v); glAttachShader(p, f);
        glBindAttribLocation(p, 0, "aPos"); glBindAttribLocation(p, 1, "aUv"); glBindAttribLocation(p, 2, "aColor"); glBindAttribLocation(p, 3, "aNormal");
        glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(p));
        return p;
    }

    private static int compile(int type, String file) {
        try (var in = SceneDraw.class.getResourceAsStream("/lab/shaders/" + file)) {
            int s = glCreateShader(type);
            glShaderSource(s, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            glCompileShader(s);
            if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) throw new IllegalStateException(file + ": " + glGetShaderInfoLog(s));
            return s;
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    @Override public void vertex(float x, float y, float z, float u, float v, int argb, int light, int overlay, float nx, float ny, float nz) {
        if ((count + 1L) * STRIDE > cap) { cap *= 2; buf = MemoryUtil.nmemReallocChecked(buf, cap); }
        long p = buf + (long) count++ * STRIDE;
        MemoryUtil.memPutFloat(p, x); MemoryUtil.memPutFloat(p + 4, y); MemoryUtil.memPutFloat(p + 8, z);
        MemoryUtil.memPutFloat(p + 12, u); MemoryUtil.memPutFloat(p + 16, v);
        MemoryUtil.memPutInt(p + 20, (argb & 0xFF00FF00) | ((argb >> 16) & 255) | ((argb & 255) << 16));
        MemoryUtil.memPutFloat(p + 24, nx); MemoryUtil.memPutFloat(p + 28, ny); MemoryUtil.memPutFloat(p + 32, nz);
    }

    int count() { return count; }

    /** 積んだ四角をまとめて描く。shade: 0=地形(色に陰影込み) 1=生き物(二方向の平行光) 2=自己発光 */
    void flush(Tex tex, Matrix4f view, Matrix4f proj, Matrix4f model, float[] light, float[] fog, int shade, boolean cull) {
        if (count == 0) return;
        glUseProgram(program);
        try (MemoryStack st = MemoryStack.stackPush()) {
            glUniformMatrix4fv(glGetUniformLocation(program, "uView"), false, view.get(st.mallocFloat(16)));
            glUniformMatrix4fv(glGetUniformLocation(program, "uProj"), false, proj.get(st.mallocFloat(16)));
            glUniformMatrix4fv(glGetUniformLocation(program, "uModel"), false, model.get(st.mallocFloat(16)));
        }
        glUniform3f(glGetUniformLocation(program, "uLight"), light[0], light[1], light[2]);
        glUniform4f(glGetUniformLocation(program, "uFog"), fog[0], fog[1], fog[2], fog[3]);
        glUniform1i(glGetUniformLocation(program, "uShade"), shade);
        glUniform1i(glGetUniformLocation(program, "uTex"), 0);
        tex.bind(0);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        nglBufferData(GL_ARRAY_BUFFER, (long) count * STRIDE, buf, GL_STREAM_DRAW);
        glEnableVertexAttribArray(0); glVertexAttribPointer(0, 3, GL_FLOAT, false, STRIDE, 0);
        glEnableVertexAttribArray(1); glVertexAttribPointer(1, 2, GL_FLOAT, false, STRIDE, 12);
        glEnableVertexAttribArray(2); glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, STRIDE, 20);
        glEnableVertexAttribArray(3); glVertexAttribPointer(3, 3, GL_FLOAT, false, STRIDE, 24);
        glEnable(GL_DEPTH_TEST); glDepthFunc(GL_LEQUAL); glDepthMask(true);
        if (cull) { glEnable(GL_CULL_FACE); glCullFace(GL_BACK); } else glDisable(GL_CULL_FACE);
        if (shade == 2) { glEnable(GL_BLEND); glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA); } else glDisable(GL_BLEND);
        int quads = count / 4;
        int[] idx = new int[quads * 6];
        for (int i = 0; i < quads; i++) { int b = i * 4, o = i * 6; idx[o] = b; idx[o + 1] = b + 1; idx[o + 2] = b + 2; idx[o + 3] = b + 2; idx[o + 4] = b + 3; idx[o + 5] = b; }
        int ibo = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, idx, GL_STREAM_DRAW);
        glDrawElements(GL_TRIANGLES, idx.length, GL_UNSIGNED_INT, 0);
        glBindVertexArray(0);
        glDeleteBuffers(ibo);
        count = 0;
    }

    static Matrix4f camRelative(Vector3d cam) { return new Matrix4f().translation((float) -cam.x, (float) -cam.y, (float) -cam.z); }
}
