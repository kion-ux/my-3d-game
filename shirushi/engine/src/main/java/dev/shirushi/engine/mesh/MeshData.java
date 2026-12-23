package dev.shirushi.engine.mesh;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 組み立て中の三角形メッシュ。頂点は 位置3 uv2 色4 法線3 データ4 の16要素。 */
public final class MeshData {
    public static final int FLOATS = 16;
    public final FloatArrayList verts = new FloatArrayList();
    public final IntArrayList indices = new IntArrayList();
    private float r = 1, g = 1, b = 1, a = 1, d0, d1, d2, d3;

    public MeshData color(float r, float g, float b, float a) { this.r = r; this.g = g; this.b = b; this.a = a; return this; }

    /** 以後の頂点に付ける任意データ（部品番号・乱数・根元からの割合など）。 */
    public MeshData data(float d0, float d1, float d2, float d3) { this.d0 = d0; this.d1 = d1; this.d2 = d2; this.d3 = d3; return this; }

    public int vertexCount() { return verts.size() / FLOATS; }

    public int vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        int i = vertexCount();
        verts.add(x); verts.add(y); verts.add(z); verts.add(u); verts.add(v);
        verts.add(r); verts.add(g); verts.add(b); verts.add(a);
        verts.add(nx); verts.add(ny); verts.add(nz);
        verts.add(d0); verts.add(d1); verts.add(d2); verts.add(d3);
        return i;
    }

    public MeshData tri(int a, int b, int c) { indices.add(a); indices.add(b); indices.add(c); return this; }

    public MeshData quad(int a, int b, int c, int d) { return tri(a, b, c).tri(c, d, a); }

    /** 面法線つきの独立した三角（角の立った岩や氷に使う）。 */
    public void flatTri(Vector3f a, Vector3f b, Vector3f c) {
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() < 1e-12f) return;
        n.normalize();
        int i = vertex(a.x, a.y, a.z, 0, 0, n.x, n.y, n.z);
        vertex(b.x, b.y, b.z, 1, 0, n.x, n.y, n.z);
        vertex(c.x, c.y, c.z, 0, 1, n.x, n.y, n.z);
        tri(i, i + 1, i + 2);
    }

    public Vector3f pos(int i, Vector3f out) { int o = i * FLOATS; return out.set(verts.getFloat(o), verts.getFloat(o + 1), verts.getFloat(o + 2)); }

    /** 共有頂点の法線を面積加重で計算し直す。 */
    public MeshData smoothNormals() {
        int n = vertexCount();
        float[] acc = new float[n * 3];
        Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
        for (int i = 0; i < indices.size(); i += 3) {
            int ia = indices.getInt(i), ib = indices.getInt(i + 1), ic = indices.getInt(i + 2);
            pos(ia, a); pos(ib, b); pos(ic, c);
            b.sub(a); c.sub(a); b.cross(c);
            for (int k : new int[]{ia, ib, ic}) { acc[k * 3] += b.x; acc[k * 3 + 1] += b.y; acc[k * 3 + 2] += b.z; }
        }
        for (int i = 0; i < n; i++) {
            a.set(acc[i * 3], acc[i * 3 + 1], acc[i * 3 + 2]);
            if (a.lengthSquared() > 0) a.normalize(); else a.set(0, 1, 0);
            int o = i * FLOATS;
            verts.set(o + 9, a.x); verts.set(o + 10, a.y); verts.set(o + 11, a.z);
        }
        return this;
    }

    /** 他のメッシュを変換して足し込む。 */
    public MeshData append(MeshData m, Matrix4f xf) {
        int base = vertexCount();
        Vector3f p = new Vector3f(), n = new Vector3f();
        float[] s = m.verts.elements();
        for (int i = 0; i < m.vertexCount(); i++) {
            int o = i * FLOATS;
            xf.transformPosition(p.set(s[o], s[o + 1], s[o + 2]));
            xf.transformDirection(n.set(s[o + 9], s[o + 10], s[o + 11]));
            if (n.lengthSquared() > 0) n.normalize();
            verts.add(p.x); verts.add(p.y); verts.add(p.z); verts.add(s[o + 3]); verts.add(s[o + 4]);
            for (int k = 5; k < 9; k++) verts.add(s[o + k]);
            verts.add(n.x); verts.add(n.y); verts.add(n.z);
            for (int k = 12; k < 16; k++) verts.add(s[o + k]);
        }
        for (int i = 0; i < m.indices.size(); i++) indices.add(base + m.indices.getInt(i));
        return this;
    }

    public MeshData append(MeshData m) { return append(m, new Matrix4f()); }
}
