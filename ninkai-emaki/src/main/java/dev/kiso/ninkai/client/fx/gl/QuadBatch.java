package dev.kiso.ninkai.client.fx.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import java.util.Arrays;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;

/**
 * 四角形を溜めて奥から手前へ1回で描く。頂点は並べ替えず索引だけを並べ替えるので、数万枚でも軽い。
 * 頂点の意味は shaders/core/fx_quad.vsh と対。
 */
public final class QuadBatch {
    public static final int STRIDE = 56;
    private static final int QUAD = STRIDE * 4;

    private long mem;
    private int capacity;
    private int quads;
    private int[] keys = new int[1024];
    private int[] ext = new int[1024];
    private int[] order = new int[1024];
    private int[] scratch = new int[1024];
    private final int[] counts = new int[256];
    private long idxMem;
    private int idxCapacity;
    private int vao, vbo, ibo;
    /** 統計（FxDebug 用） */
    public int lastQuads, lastDraws;

    public int size() {
        return quads;
    }

    public boolean isEmpty() {
        return quads == 0;
    }

    public void clear() {
        quads = 0;
    }

    /** 1枚ぶんの領域を返す。直後に4頂点を書き、最後に {@link #key} で奥行きを決める */
    public long quad() {
        if (quads == capacity) {
            int cap = Math.max(1024, capacity * 2);
            mem = MemoryUtil.nmemRealloc(mem, (long) cap * QUAD);
            if (mem == 0) throw new OutOfMemoryError("ninkai fx");
            capacity = cap;
            keys = Arrays.copyOf(keys, cap);
            ext = Arrays.copyOf(ext, cap);
        }
        return mem + (long) quads * QUAD;
    }

    /** @param distance カメラからの距離（重なり順の補正を足した値） @param extTexture 個別テクスチャのGL番号。0=共用の束だけ */
    public void key(float distance, int extTexture) {
        // 対数で16bitに詰める。近くほど細かく並ぶ
        float d = Math.max(distance, 0F) + 1F;
        int bits = Float.floatToRawIntBits(d) - Float.floatToRawIntBits(1F);
        keys[quads] = 0xFFFF - Math.min(bits >> 11, 0xFFFF);
        ext[quads] = extTexture;
        quads++;
    }

    public static void vertex(long p, float x, float y, float z, float u0, float v0, float u1, float v1,
                              int tint, int p0, int p1, int normal, int p2, float pu, float pv, int light) {
        MemoryUtil.memPutFloat(p, x);
        MemoryUtil.memPutFloat(p + 4, y);
        MemoryUtil.memPutFloat(p + 8, z);
        MemoryUtil.memPutFloat(p + 12, u0);
        MemoryUtil.memPutFloat(p + 16, v0);
        MemoryUtil.memPutFloat(p + 20, u1);
        MemoryUtil.memPutFloat(p + 24, v1);
        MemoryUtil.memPutInt(p + 28, tint);
        MemoryUtil.memPutInt(p + 32, p0);
        MemoryUtil.memPutInt(p + 36, p1);
        MemoryUtil.memPutInt(p + 40, normal);
        MemoryUtil.memPutInt(p + 44, p2);
        MemoryUtil.memPutInt(p + 48, unorm16(pu) | unorm16(pv) << 16);
        MemoryUtil.memPutInt(p + 52, light);
    }

    private static int unorm16(float v) {
        return (int) (Math.max(0F, Math.min(1F, v)) * 65535F + 0.5F);
    }

    /** 奥行き順に並べて描く。{@code bindExt} は個別テクスチャの差し替え */
    public void draw(java.util.function.IntConsumer bindExt) {
        lastQuads = quads;
        lastDraws = 0;
        if (quads == 0) return;
        sort();
        if (vao == 0) createBuffers();
        GlStateManager._glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
        GL15C.nglBufferData(GL15C.GL_ARRAY_BUFFER, (long) quads * QUAD, mem, GL15C.GL_STREAM_DRAW);
        if (idxCapacity < quads) {
            idxCapacity = capacity;
            idxMem = MemoryUtil.nmemRealloc(idxMem, (long) idxCapacity * 24);
            if (idxMem == 0) throw new OutOfMemoryError("ninkai fx");
        }
        long q = idxMem;
        for (int i = 0; i < quads; i++) {
            int b = order[i] * 4;
            MemoryUtil.memPutInt(q, b);
            MemoryUtil.memPutInt(q + 4, b + 1);
            MemoryUtil.memPutInt(q + 8, b + 2);
            MemoryUtil.memPutInt(q + 12, b + 2);
            MemoryUtil.memPutInt(q + 16, b + 3);
            MemoryUtil.memPutInt(q + 20, b);
            q += 24;
        }
        GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GL15C.nglBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, (long) quads * 24, idxMem, GL15C.GL_STREAM_DRAW);
        // 個別テクスチャが変わる所でだけ分割する。0（共用）はどのテクスチャの途中にも混ぜられる
        int start = 0, current = 0;
        for (int i = 0; i < quads; i++) {
            int t = ext[order[i]];
            if (t != 0 && t != current) {
                if (current != 0) {
                    range(start, i);
                    start = i;
                }
                bindExt.accept(t);
                current = t;
            }
        }
        range(start, quads);
        GlStateManager._glBindVertexArray(0);
    }

    private void range(int from, int to) {
        if (to <= from) return;
        GL15C.glDrawElements(GL15C.GL_TRIANGLES, (to - from) * 6, GL15C.GL_UNSIGNED_INT, (long) from * 24);
        lastDraws++;
    }

    private void sort() {
        if (order.length < quads) {
            order = new int[capacity];
            scratch = new int[capacity];
        }
        int[] a = order, b = scratch;
        for (int i = 0; i < quads; i++) a[i] = i;
        for (int shift = 0; shift < 16; shift += 8) {
            Arrays.fill(counts, 0);
            for (int i = 0; i < quads; i++) counts[keys[i] >> shift & 255]++;
            int sum = 0;
            for (int i = 0; i < 256; i++) {
                int c = counts[i];
                counts[i] = sum;
                sum += c;
            }
            for (int i = 0; i < quads; i++) {
                int v = a[i];
                b[counts[keys[v] >> shift & 255]++] = v;
            }
            int[] t = a;
            a = b;
            b = t;
        }
    }

    private void createBuffers() {
        vao = GlStateManager._glGenVertexArrays();
        vbo = GlStateManager._glGenBuffers();
        ibo = GlStateManager._glGenBuffers();
        GlStateManager._glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
        attr(0, 3, GL15C.GL_FLOAT, false, 0);
        attr(1, 2, GL15C.GL_FLOAT, false, 12);
        attr(2, 2, GL15C.GL_FLOAT, false, 20);
        attr(3, 4, GL15C.GL_UNSIGNED_BYTE, true, 28);
        attr(4, 4, GL15C.GL_UNSIGNED_BYTE, true, 32);
        iattr(5, 36);
        attr(6, 4, GL15C.GL_BYTE, true, 40);
        attr(7, 4, GL15C.GL_UNSIGNED_BYTE, true, 44);
        attr(8, 2, GL15C.GL_UNSIGNED_SHORT, true, 48);
        iattr(9, 52);
    }

    private static void attr(int i, int n, int type, boolean norm, long off) {
        GL20C.glEnableVertexAttribArray(i);
        GL20C.glVertexAttribPointer(i, n, type, norm, STRIDE, off);
    }

    private static void iattr(int i, long off) {
        GL20C.glEnableVertexAttribArray(i);
        GL30C.glVertexAttribIPointer(i, 4, GL15C.GL_UNSIGNED_BYTE, STRIDE, off);
    }
}
