package dev.shirushi.engine.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.shirushi.engine.rig.Pose;
import dev.shirushi.engine.rig.Skeleton;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * 骨の重みで皮のように曲がる面。geo/*.json の "skins" から読む。
 * 二重四元数で混ぜるので、肘や指を深く曲げても細くつぶれない。
 */
public final class SkinMesh {
    private static final int STRIDE = 16;

    private static final class Part { int flags; int[] bones; float[] v; int[] q; float[] out; }

    private final List<Part> parts = new ArrayList<>();
    /** 使う骨（この模型の骨の番号）。 */
    private final Skeleton own;
    private final Matrix4f[] unrest;
    private final float texW, texH;
    private final float[][] dq;
    private final Matrix4f tmp = new Matrix4f();
    private final Quaternionf rot = new Quaternionf();

    private SkinMesh(Skeleton sk, float tw, float th) {
        own = sk; texW = tw; texH = th;
        Pose rest = new Pose(sk);
        rest.compute(new Matrix4f());
        unrest = new Matrix4f[sk.size()];
        for (int i = 0; i < unrest.length; i++) unrest[i] = rest.world[i].invert(new Matrix4f());
        dq = new float[sk.size()][8];
    }

    static SkinMesh parse(JsonArray a, Skeleton sk, int tw, int th) {
        SkinMesh m = new SkinMesh(sk, tw, th);
        for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            Part p = new Part();
            p.flags = o.get("flags").getAsInt();
            JsonArray b = o.getAsJsonArray("bones"), v = o.getAsJsonArray("v"), q = o.getAsJsonArray("q");
            p.bones = new int[b.size()];
            for (int i = 0; i < p.bones.length; i++) p.bones[i] = sk.bone(b.get(i).getAsString());
            p.v = new float[v.size()];
            for (int i = 0; i < p.v.length; i++) p.v[i] = v.get(i).getAsFloat();
            for (int i = 0; i < p.v.length; i += STRIDE) { p.v[i + 6] /= tw; p.v[i + 7] /= th; }
            p.q = new int[q.size()];
            for (int i = 0; i < p.q.length; i++) p.q[i] = q.get(i).getAsInt();
            p.out = new float[p.v.length / STRIDE * 6];
            m.parts.add(p);
        }
        return m;
    }

    public int quads() { int n = 0; for (Part p : parts) n += p.q.length / 4; return n; }

    /**
     * @param map この模型の骨番号 → pose の骨番号（同じ骨格なら null）
     * @param mirror 左右を返した腕として出す（pose 側の骨は map で左へ差し替えておく）
     */
    public void emit(VertexSink out, Pose pose, int[] map, boolean mirror, int argb, int light, int overlay, int require, int reject) {
        for (int i = 0; i < dq.length; i++) {
            int b = map == null ? i : map[i];
            if (b < 0) continue;
            if (mirror) {
                // 左右を返す： S·W·S·R⁻¹ を右手の頂点に掛けてから x を反転するのと同じ
                tmp.scaling(-1, 1, 1).mul(pose.world[b]).scale(-1, 1, 1).mul(unrest[i]);
            } else tmp.set(pose.world[b]).mul(unrest[i]);
            toDual(tmp, dq[i]);
        }
        float s = mirror ? -1 : 1;
        for (Part p : parts) {
            if ((p.flags & require) != require || (p.flags & reject) != 0) continue;
            blend(p);
            float[] v = p.v, o = p.out;
            for (int i = 0; i < p.q.length; i += 4) for (int k = 0; k < 4; k++) {
                int n = p.q[i + (mirror ? 3 - k : k)], a = n * 6, t = n * STRIDE + 6;
                out.vertex(o[a] * s, o[a + 1], o[a + 2], v[t], v[t + 1], argb, light, overlay, o[a + 3] * s, o[a + 4], o[a + 5]);
            }
            if ((p.flags & BoxModel.DOUBLE) != 0) for (int i = 0; i < p.q.length; i += 4) for (int k = 0; k < 4; k++) {
                int n = p.q[i + (mirror ? k : 3 - k)], a = n * 6, t = n * STRIDE + 6;
                out.vertex(o[a] * s, o[a + 1], o[a + 2], v[t], v[t + 1], argb, light, overlay, -o[a + 3] * s, -o[a + 4], -o[a + 5]);
            }
        }
    }

    private void toDual(Matrix4f m, float[] d) {
        m.getNormalizedRotation(rot);
        float x = rot.x, y = rot.y, z = rot.z, w = rot.w, tx = m.m30(), ty = m.m31(), tz = m.m32();
        d[0] = x; d[1] = y; d[2] = z; d[3] = w;
        d[4] = 0.5f * (tx * w + ty * z - tz * y);
        d[5] = 0.5f * (-tx * z + ty * w + tz * x);
        d[6] = 0.5f * (tx * y - ty * x + tz * w);
        d[7] = -0.5f * (tx * x + ty * y + tz * z);
    }

    private void blend(Part p) {
        float[] v = p.v, o = p.out;
        for (int i = 0, a = 0; i < v.length; i += STRIDE, a += 6) {
            float[] f = dq[p.bones[(int) v[i + 8]]];
            float w = v[i + 9];
            float x = f[0] * w, y = f[1] * w, z = f[2] * w, c = f[3] * w, dx = f[4] * w, dy = f[5] * w, dz = f[6] * w, dc = f[7] * w;
            for (int k = 1; k < 4; k++) {
                w = v[i + 9 + k * 2];
                if (w <= 0) break;
                float[] g = dq[p.bones[(int) v[i + 8 + k * 2]]];
                if (g[0] * f[0] + g[1] * f[1] + g[2] * f[2] + g[3] * f[3] < 0) w = -w;
                x += g[0] * w; y += g[1] * w; z += g[2] * w; c += g[3] * w; dx += g[4] * w; dy += g[5] * w; dz += g[6] * w; dc += g[7] * w;
            }
            float l = 1f / (float) Math.sqrt(x * x + y * y + z * z + c * c);
            x *= l; y *= l; z *= l; c *= l; dx *= l; dy *= l; dz *= l; dc *= l;
            float px = v[i], py = v[i + 1], pz = v[i + 2];
            // p' = p + 2 q×(q×p + w p) + t
            float ax = y * pz - z * py + c * px, ay = z * px - x * pz + c * py, az = x * py - y * px + c * pz;
            o[a] = px + 2 * (y * az - z * ay) + 2 * (c * dx - x * dc + y * dz - z * dy);
            o[a + 1] = py + 2 * (z * ax - x * az) + 2 * (c * dy - y * dc + z * dx - x * dz);
            o[a + 2] = pz + 2 * (x * ay - y * ax) + 2 * (c * dz - z * dc + x * dy - y * dx);
            float nx = v[i + 3], ny = v[i + 4], nz = v[i + 5];
            ax = y * nz - z * ny + c * nx; ay = z * nx - x * nz + c * ny; az = x * ny - y * nx + c * nz;
            o[a + 3] = nx + 2 * (y * az - z * ay);
            o[a + 4] = ny + 2 * (z * ax - x * az);
            o[a + 5] = nz + 2 * (x * ay - y * ax);
        }
    }
}
