package dev.kiso.ninkai.client.fx.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;

/** 投影デカールと灯りの箱を溜めて1回で描く。頂点の意味は shaders/core/fx_box.vsh と対。 */
public final class BoxBatch {
    private static final int STRIDE = 92;
    private static final int VERTS = 36;
    // 箱の6面。裏面だけを描くので巻き方向は外向きで揃える
    private static final int[] FACES = {
        0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6, 0, 1, 5, 0, 5, 4,
        2, 6, 7, 2, 7, 3, 0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5};

    private long mem;
    private int capacity;
    private int boxes;
    private int vao, vbo;

    public int size() {
        return boxes;
    }

    public boolean isEmpty() {
        return boxes == 0;
    }

    public void clear() {
        boxes = 0;
    }

    /** 中心と3つの半軸（カメラ相対）。残りは素材ごとの値 */
    public void add(float cx, float cy, float cz, float xx, float xy, float xz, float yx, float yy, float yz, float zx, float zy, float zz,
                    float r0, float r1, float r2, float r3, int tint, int p0, int p1, int lit) {
        if (boxes == capacity) {
            capacity = Math.max(64, capacity * 2);
            mem = MemoryUtil.nmemRealloc(mem, (long) capacity * STRIDE * VERTS);
            if (mem == 0) throw new OutOfMemoryError("ninkai fx");
        }
        float lx = 1F / (xx * xx + xy * xy + xz * xz), ly = 1F / (yx * yx + yy * yy + yz * yz), lz = 1F / (zx * zx + zy * zy + zz * zz);
        long p = mem + (long) boxes * STRIDE * VERTS;
        for (int f : FACES) {
            float sx = (f & 1) == 0 ? -1 : 1, sy = (f & 2) == 0 ? -1 : 1, sz = (f & 4) == 0 ? -1 : 1;
            put3(p, cx + xx * sx + yx * sy + zx * sz, cy + xy * sx + yy * sy + zy * sz, cz + xz * sx + yz * sy + zz * sz);
            put3(p + 12, cx, cy, cz);
            put3(p + 24, xx * lx, xy * lx, xz * lx);
            put3(p + 36, yx * ly, yy * ly, yz * ly);
            put3(p + 48, zx * lz, zy * lz, zz * lz);
            put3(p + 60, r0, r1, r2);
            MemoryUtil.memPutFloat(p + 72, r3);
            MemoryUtil.memPutInt(p + 76, tint);
            MemoryUtil.memPutInt(p + 80, p0);
            MemoryUtil.memPutInt(p + 84, p1);
            MemoryUtil.memPutInt(p + 88, lit);
            p += STRIDE;
        }
        boxes++;
    }

    private static void put3(long p, float x, float y, float z) {
        MemoryUtil.memPutFloat(p, x);
        MemoryUtil.memPutFloat(p + 4, y);
        MemoryUtil.memPutFloat(p + 8, z);
    }

    public void draw() {
        if (boxes == 0) return;
        if (vao == 0) {
            vao = GlStateManager._glGenVertexArrays();
            vbo = GlStateManager._glGenBuffers();
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            for (int i = 0; i < 5; i++) attr(i, 3, GL11C.GL_FLOAT, false, i * 12L);
            attr(5, 4, GL11C.GL_FLOAT, false, 60);
            attr(6, 4, GL11C.GL_UNSIGNED_BYTE, true, 76);
            attr(7, 4, GL11C.GL_UNSIGNED_BYTE, true, 80);
            GL20C.glEnableVertexAttribArray(8);
            GL30C.glVertexAttribIPointer(8, 4, GL11C.GL_UNSIGNED_BYTE, STRIDE, 84);
            attr(9, 4, GL11C.GL_UNSIGNED_BYTE, true, 88);
        }
        GlStateManager._glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
        GL15C.nglBufferData(GL15C.GL_ARRAY_BUFFER, (long) boxes * STRIDE * VERTS, mem, GL15C.GL_STREAM_DRAW);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, boxes * VERTS);
        GlStateManager._glBindVertexArray(0);
    }

    private static void attr(int i, int n, int type, boolean norm, long off) {
        GL20C.glEnableVertexAttribArray(i);
        GL20C.glVertexAttribPointer(i, n, type, norm, STRIDE, off);
    }
}
