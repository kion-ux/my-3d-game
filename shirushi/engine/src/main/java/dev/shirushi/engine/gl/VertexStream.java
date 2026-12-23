package dev.shirushi.engine.gl;

import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL32C.*;

/**
 * 毎フレーム作り直す頂点列。全エフェクト共通の44バイト頂点。
 * 位置3f / uv2f / 色4half(HDR可) / 法線4half / 任意データ4half
 */
public final class VertexStream implements AutoCloseable {
    public static final int STRIDE = 44;
    private static int quadIbo, quadCapacity;

    private long ptr;
    private int capacity;
    private int count;
    private int vao, vbo;

    public VertexStream(int initialVertices) {
        capacity = Math.max(64, initialVertices);
        ptr = MemoryUtil.nmemAllocChecked((long) capacity * STRIDE);
    }

    static short half(float f) { return Float.floatToFloat16(f); }

    public int count() { return count; }

    public void clear() { count = 0; }

    public VertexStream vertex(float x, float y, float z, float u, float v,
                               float r, float g, float b, float a,
                               float nx, float ny, float nz,
                               float d0, float d1, float d2, float d3) {
        if (count == capacity) {
            capacity *= 2;
            ptr = MemoryUtil.nmemReallocChecked(ptr, (long) capacity * STRIDE);
        }
        write(ptr + (long) count * STRIDE, x, y, z, u, v, r, g, b, a, nx, ny, nz, d0, d1, d2, d3);
        count++;
        return this;
    }

    static void write(long p, float x, float y, float z, float u, float v, float r, float g, float b, float a,
                      float nx, float ny, float nz, float d0, float d1, float d2, float d3) {
        MemoryUtil.memPutFloat(p, x); MemoryUtil.memPutFloat(p + 4, y); MemoryUtil.memPutFloat(p + 8, z);
        MemoryUtil.memPutFloat(p + 12, u); MemoryUtil.memPutFloat(p + 16, v);
        MemoryUtil.memPutShort(p + 20, half(r)); MemoryUtil.memPutShort(p + 22, half(g));
        MemoryUtil.memPutShort(p + 24, half(b)); MemoryUtil.memPutShort(p + 26, half(a));
        MemoryUtil.memPutShort(p + 28, half(nx)); MemoryUtil.memPutShort(p + 30, half(ny));
        MemoryUtil.memPutShort(p + 32, half(nz)); MemoryUtil.memPutShort(p + 34, (short) 0);
        MemoryUtil.memPutShort(p + 36, half(d0)); MemoryUtil.memPutShort(p + 38, half(d1));
        MemoryUtil.memPutShort(p + 40, half(d2)); MemoryUtil.memPutShort(p + 42, half(d3));
    }

    static void attribs() {
        glEnableVertexAttribArray(0); glVertexAttribPointer(0, 3, GL_FLOAT, false, STRIDE, 0);
        glEnableVertexAttribArray(1); glVertexAttribPointer(1, 2, GL_FLOAT, false, STRIDE, 12);
        glEnableVertexAttribArray(2); glVertexAttribPointer(2, 4, GL_HALF_FLOAT, false, STRIDE, 20);
        glEnableVertexAttribArray(3); glVertexAttribPointer(3, 4, GL_HALF_FLOAT, false, STRIDE, 28);
        glEnableVertexAttribArray(4); glVertexAttribPointer(4, 4, GL_HALF_FLOAT, false, STRIDE, 36);
    }

    private void upload() {
        if (vao == 0) {
            vao = glGenVertexArrays();
            vbo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            attribs();
        } else {
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
        }
        nglBufferData(GL_ARRAY_BUFFER, (long) count * STRIDE, ptr, GL_STREAM_DRAW);
    }

    /** 四頂点ごとに一枚の四角として描き、空にする。 */
    public void drawQuads() {
        if (count >= 4) {
            upload();
            bindQuadIndices(count / 4);
            glDrawElements(GL_TRIANGLES, count / 4 * 6, GL_UNSIGNED_INT, 0L);
            glBindVertexArray(0);
        }
        count = 0;
    }

    /** 三頂点ごとに一枚の三角として描き、空にする。 */
    public void drawTriangles() {
        if (count >= 3) {
            upload();
            glDrawArrays(GL_TRIANGLES, 0, count);
            glBindVertexArray(0);
        }
        count = 0;
    }

    /** VAOを束ねた状態で呼ぶこと。 */
    static void bindQuadIndices(int quads) {
        if (quadIbo == 0) quadIbo = glGenBuffers();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, quadIbo);
        if (quads > quadCapacity) {
            quadCapacity = Math.max(quads, Math.max(4096, quadCapacity * 2));
            long mem = MemoryUtil.nmemAllocChecked(quadCapacity * 24L);
            for (int i = 0; i < quadCapacity; i++) {
                long p = mem + i * 24L;
                int b = i * 4;
                MemoryUtil.memPutInt(p, b); MemoryUtil.memPutInt(p + 4, b + 1); MemoryUtil.memPutInt(p + 8, b + 2);
                MemoryUtil.memPutInt(p + 12, b + 2); MemoryUtil.memPutInt(p + 16, b + 3); MemoryUtil.memPutInt(p + 20, b);
            }
            nglBufferData(GL_ELEMENT_ARRAY_BUFFER, quadCapacity * 24L, mem, GL_STATIC_DRAW);
            MemoryUtil.nmemFree(mem);
        }
    }

    @Override public void close() {
        if (ptr != 0) { MemoryUtil.nmemFree(ptr); ptr = 0; }
        if (vao != 0) { glDeleteVertexArrays(vao); glDeleteBuffers(vbo); vao = vbo = 0; }
    }
}
