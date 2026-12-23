package dev.shirushi.engine.gl;

import dev.shirushi.engine.mesh.MeshData;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL32C.*;

/** 一度だけGPUへ送る形状。頂点の並びは VertexStream と同じ。 */
public final class GpuMesh implements AutoCloseable {
    private final int vao, vbo, ibo;
    public final int indexCount;

    public GpuMesh(MeshData m) {
        int n = m.vertexCount();
        indexCount = m.indices.size();
        long vp = MemoryUtil.nmemAllocChecked((long) n * VertexStream.STRIDE);
        float[] a = m.verts.elements();
        for (int i = 0; i < n; i++) {
            int o = i * MeshData.FLOATS;
            VertexStream.write(vp + (long) i * VertexStream.STRIDE, a[o], a[o + 1], a[o + 2], a[o + 3], a[o + 4],
                    a[o + 5], a[o + 6], a[o + 7], a[o + 8], a[o + 9], a[o + 10], a[o + 11], a[o + 12], a[o + 13], a[o + 14], a[o + 15]);
        }
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        ibo = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        nglBufferData(GL_ARRAY_BUFFER, (long) n * VertexStream.STRIDE, vp, GL_STATIC_DRAW);
        VertexStream.attribs();
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, ibo);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, m.indices.toIntArray(), GL_STATIC_DRAW);
        glBindVertexArray(0);
        MemoryUtil.nmemFree(vp);
    }

    public void draw() {
        glBindVertexArray(vao);
        glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_INT, 0L);
        glBindVertexArray(0);
    }

    @Override public void close() { glDeleteVertexArrays(vao); glDeleteBuffers(vbo); glDeleteBuffers(ibo); }
}
