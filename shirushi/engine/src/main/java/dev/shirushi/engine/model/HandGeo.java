package dev.shirushi.engine.model;

import dev.shirushi.engine.rig.HumanRig;
import dev.shirushi.engine.rig.Pose;
import dev.shirushi.engine.rig.Skeleton;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 掌と五本の指。色はスキンの「腕のいちばん下の数画素」から指一本ごとに拾うので、
 * 素肌でも手袋でもそのスキンの手になる。指の間は頂点色で陰を付け、束ねても一本ずつ見分けられる。
 */
public final class HandGeo {
    private static final float T = 64f;

    private HandGeo() {}

    /** 右手（left=鏡像）の展開図での位置。zは-2..2、xは内外。 */
    private static final class Uv {
        final boolean right; final float w;

        Uv(boolean right, boolean slim) { this.right = right; this.w = slim ? 3 : 4; }

        // 右腕: 外側 40-44, 前 44-(44+w), 内側 -(+4), 後 …   左腕: 内側 32-36, 前 36-(36+w), 外側 …, 後 …
        float outer(float z) { return right ? 42 + z : 36 + w + 2 - z; }

        float inner(float z) { return right ? 44 + w + 2 - z : 34 + z; }

        /** o: 外側0→内側1 */
        float front(float o) { return right ? 44 + o * w : 36 + (1 - o) * w; }

        float back(float o) { return right ? 44 + w + 4 + (1 - o) * w : 36 + w + 4 + o * w; }

        float v(float row) { return (right ? 20 : 52) + row; }
    }

    public static void emit(VertexSink out, Pose p, boolean right, boolean slim, int argb, int light, int overlay) {
        Skeleton sk = p.sk;
        String s = right ? "_r" : "_l";
        float k = right ? -1 : 1;
        Uv uv = new Uv(right, slim);
        Matrix4f hand = p.world[right ? HumanRig.HAND_R : HumanRig.HAND_L];
        float cx = 6 * k, out0 = cx + 0.92f * k, in0 = cx - 0.82f * k; // 手の甲側 / 掌側
        // 手首（前腕の断面から細く絞る）
        slab(out, hand, uv, k, cx + 1.25f * k, cx - 1.15f * k, HumanRig.WRIST_Y + 0.55f, out0, in0, HumanRig.WRIST_Y - 0.35f, -1.55f, 1.55f, -1.85f, 1.9f, 8.0f, 9.0f, 0.86f, 0.95f, argb, light, overlay);
        // 掌
        slab(out, hand, uv, k, out0, in0, HumanRig.WRIST_Y - 0.35f, out0 - 0.04f * k, in0, HumanRig.KNUCKLE_Y - 0.12f, -1.85f, 1.9f, -1.98f, 1.98f, 9.0f, 10.0f, 0.95f, 1.0f, argb, light, overlay);
        // 四本の指
        for (int f = 0; f < 4; f++) {
            float z = HumanRig.fingerZ(f), half = HumanRig.FINGER_W * 0.5f * (f == 3 ? 0.90f : 1f);
            for (int j = 0; j < 3; j++) {
                int bone = sk.bone(HumanRig.FINGERS[f] + (j + 1) + s);
                Vector3f pv = sk.pivot[bone];
                float len = HumanRig.FINGER_LEN[f][j], taper = j == 2 ? 0.80f : 0.95f, t0 = 0.52f - j * 0.035f;
                float top = pv.y + (j == 0 ? 0.32f : 0.20f), bot = pv.y - len - (j == 2 ? 0 : 0.10f);
                segment(out, p.world[bone], uv, k, cx, z, t0, half, t0 * taper, half * taper, top, bot, z, 10f + j * 0.66f, 10f + (j + 1) * 0.66f, 0.90f + j * 0.03f, 0.97f + j * 0.02f, j == 2, argb, light, overlay);
            }
        }
        // 親指（前寄りの列の色）
        for (int j = 0; j < 3; j++) {
            int bone = sk.bone("thumb" + (j + 1) + s);
            Vector3f pv = sk.pivot[bone];
            float len = HumanRig.THUMB_LEN[j], w0 = j == 0 ? 0.66f : j == 1 ? 0.55f : 0.52f, w1 = j == 2 ? 0.40f : w0 * 0.92f;
            segment(out, p.world[bone], uv, k, pv.x, pv.z, w0, w0, w1, w1, pv.y + (j == 0 ? 0.5f : 0.2f), pv.y - len - (j == 2 ? 0 : 0.1f), 1.5f, 9f + j, 10f + j, 0.92f, 1.0f, j == 2, argb, light, overlay);
        }
    }

    /** 掌などの、外と内で色の違う台形の板。 */
    private static void slab(VertexSink o, Matrix4f m, Uv uv, float k, float xoT, float xiT, float yT, float xoB, float xiB, float yB,
                             float z0T, float z1T, float z0B, float z1B, float r0, float r1, float sT, float sB, int argb, int light, int ov) {
        float v0 = uv.v(r0) / T, v1 = uv.v(r1) / T;
        int cT = SkinBody.shade(argb, sT), cB = SkinBody.shade(argb, sB);
        // 甲
        quad(o, m, xoT, yT, z0T, uv.outer(z0T) / T, v0, cT, xoB, yB, z0B, uv.outer(z0B) / T, v1, cB, xoB, yB, z1B, uv.outer(z1B) / T, v1, cB, xoT, yT, z1T, uv.outer(z1T) / T, v0, cT, k, 0, 0, k > 0, light, ov);
        // 掌
        quad(o, m, xiT, yT, z1T, uv.inner(z1T) / T, v0, cT, xiB, yB, z1B, uv.inner(z1B) / T, v1, cB, xiB, yB, z0B, uv.inner(z0B) / T, v1, cB, xiT, yT, z0T, uv.inner(z0T) / T, v0, cT, -k, 0, 0, k > 0, light, ov);
        int e0 = SkinBody.shade(argb, sT * 0.92f), e1 = SkinBody.shade(argb, sB * 0.92f);
        float f0 = uv.front(0.25f) / T, f1 = uv.front(0.75f) / T, b0 = uv.back(0.25f) / T, b1 = uv.back(0.75f) / T;
        quad(o, m, xoT, yT, z1T, f0, v0, e0, xoB, yB, z1B, f0, v1, e1, xiB, yB, z1B, f1, v1, e1, xiT, yT, z1T, f1, v0, e0, 0, 0, 1, k > 0, light, ov);
        quad(o, m, xiT, yT, z0T, b1, v0, e0, xiB, yB, z0B, b1, v1, e1, xoB, yB, z0B, b0, v1, e1, xoT, yT, z0T, b0, v0, e0, 0, 0, -1, k > 0, light, ov);
        int d = SkinBody.shade(argb, 0.78f);
        quad(o, m, xoB, yB, z1B, f0, v1, d, xoB, yB, z0B, f0, v1, d, xiB, yB, z0B, f1, v1, d, xiB, yB, z1B, f1, v1, d, 0, -1, 0, k > 0, light, ov);
        quad(o, m, xoT, yT, z0T, f0, v0, d, xoT, yT, z1T, f0, v0, d, xiT, yT, z1T, f1, v0, d, xiT, yT, z0T, f1, v0, d, 0, 1, 0, k > 0, light, ov);
    }

    /** 指の一節。uz は色を拾う列（前後位置）。 */
    private static void segment(VertexSink o, Matrix4f m, Uv uv, float k, float cx, float cz, float hx0, float hz0, float hx1, float hz1, float yT, float yB,
                                float uz, float r0, float r1, float sT, float sB, boolean tip, int argb, int light, int ov) {
        float v0 = uv.v(Math.min(r0, 11.9f)) / T, v1 = uv.v(Math.min(r1, 11.98f)) / T;
        float ob = uv.outer(uz - 0.42f) / T, of = uv.outer(uz + 0.42f) / T, ib = uv.inner(uz - 0.42f) / T, jf = uv.inner(uz + 0.42f) / T;
        int bt = SkinBody.shade(argb, sT), bb = SkinBody.shade(argb, sB);
        int pt = SkinBody.shade(argb, sT * 0.95f), pb = SkinBody.shade(argb, sB * 0.95f);
        int st = SkinBody.shade(argb, sT * 0.74f), sb = SkinBody.shade(argb, sB * 0.80f);
        float xo0 = cx + hx0 * k, xi0 = cx - hx0 * k, xo1 = cx + hx1 * k, xi1 = cx - hx1 * k, za0 = cz - hz0, zb0 = cz + hz0, za1 = cz - hz1, zb1 = cz + hz1;
        quad(o, m, xo0, yT, za0, ob, v0, bt, xo1, yB, za1, ob, v1, bb, xo1, yB, zb1, of, v1, bb, xo0, yT, zb0, of, v0, bt, k, 0, 0, k > 0, light, ov);
        quad(o, m, xi0, yT, zb0, jf, v0, pt, xi1, yB, zb1, jf, v1, pb, xi1, yB, za1, ib, v1, pb, xi0, yT, za0, ib, v0, pt, -k, 0, 0, k > 0, light, ov);
        quad(o, m, xo0, yT, zb0, of, v0, st, xo1, yB, zb1, of, v1, sb, xi1, yB, zb1, of, v1, sb, xi0, yT, zb0, of, v0, st, 0, 0, 1, k > 0, light, ov);
        quad(o, m, xi0, yT, za0, ob, v0, st, xi1, yB, za1, ob, v1, sb, xo1, yB, za1, ob, v1, sb, xo0, yT, za0, ob, v0, st, 0, 0, -1, k > 0, light, ov);
        int e = SkinBody.shade(argb, tip ? 1.0f : 0.8f);
        quad(o, m, xo1, yB, zb1, of, v1, e, xo1, yB, za1, ob, v1, e, xi1, yB, za1, ob, v1, e, xi1, yB, zb1, of, v1, e, 0, -1, 0, k > 0, light, ov);
        int tc = SkinBody.shade(argb, 0.86f);
        quad(o, m, xo0, yT, za0, ob, v0, tc, xo0, yT, zb0, of, v0, tc, xi0, yT, zb0, of, v0, tc, xi0, yT, za0, ob, v0, tc, 0, 1, 0, k > 0, light, ov);
    }

    /** 右手(k=-1)の表が反時計回りになる順で渡す。左手は鏡像なので並びを逆にする。 */
    private static void quad(VertexSink o, Matrix4f m, float ax, float ay, float az, float au, float av, int ac, float bx, float by, float bz, float bu, float bv, int bc,
                             float cx, float cy, float cz, float cu, float cv, int cc, float dx, float dy, float dz, float du, float dv, int dc,
                             float nx, float ny, float nz, boolean flip, int light, int ov) {
        Vector3f n = m.transformDirection(new Vector3f(nx, ny, nz)).normalize(), p = new Vector3f();
        if (!flip) {
            v(o, m, p, ax, ay, az, au, av, ac, n, light, ov); v(o, m, p, bx, by, bz, bu, bv, bc, n, light, ov);
            v(o, m, p, cx, cy, cz, cu, cv, cc, n, light, ov); v(o, m, p, dx, dy, dz, du, dv, dc, n, light, ov);
        } else {
            v(o, m, p, dx, dy, dz, du, dv, dc, n, light, ov); v(o, m, p, cx, cy, cz, cu, cv, cc, n, light, ov);
            v(o, m, p, bx, by, bz, bu, bv, bc, n, light, ov); v(o, m, p, ax, ay, az, au, av, ac, n, light, ov);
        }
    }

    private static void v(VertexSink o, Matrix4f m, Vector3f p, float x, float y, float z, float u, float v, int c, Vector3f n, int light, int ov) {
        m.transformPosition(p.set(x, y, z));
        o.vertex(p.x, p.y, p.z, u, v, c, light, ov, n.x, n.y, n.z);
    }
}
