package dev.kiso.ninkai.client.keshin;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 緋扇の舞扇。広さ5ブロック。折り目のある扇面・漆の骨・親骨の金具・要・房を、開き具合から毎回組み立てる */
final class Ougi {
    /** 扇の骨の長さ、紙の内の端、開き切った角度 */
    static final float LONG = 2.95F, INNER = 1.20F, WIDE = 164;
    private static final int RIBS = 13;
    /** 扇の絵 1024×640: 表 0-256 裏 256-512 骨 512-576 金具と房 576-640 */
    private static final float V = 256F / 640, BONE = 512F / 640, KANE = 576F / 640;

    private Ougi() {}

    /**
     * @param m 扇の座標（要が原点、+Y が真ん中の骨の先、+Z が表）からカメラ相対へ
     * @param open 0=閉じる 1=開き切る
     * @param swing 房の揺れ（扇の座標での向き）
     */
    static void draw(Nui.Fude f, Matrix4f m, float open, Vector3f swing) {
        if (f.gone()) return;
        open = Mth.clamp(open, 0.02F, 1.04F);
        float all = WIDE * open * Mth.DEG_TO_RAD, step = all / (RIBS - 1), fold = 0.05F + 0.20F * (float) Math.sqrt(1 - Math.min(1, open)) + 0.05F * open;
        Vector3f p = new Vector3f(), n = new Vector3f();
        int parts = RIBS * 2 - 2;                                     // 山折りと谷折りを交互に
        for (int i = 0; i < parts; i++) {
            float a0 = -all / 2 + i * step / 2, a1 = a0 + step / 2, z0 = i % 2 == 0 ? -fold : fold, z1 = -z0;
            // 面の傾き: 折りの向きで照りが交互に変わる
            float w = Math.max(0.02F, step / 2 * (INNER + LONG) / 2), tilt = Mth.clamp((z0 - z1) / w, -1.4F, 1.4F), am = (a0 + a1) / 2;
            n.set(Mth.cos(am) * tilt * -1, -Mth.sin(am) * tilt * -1, 1).normalize();
            float nx = -n.x, ny = -n.y;
            for (int k = 0; k < 4; k++) {
                float a = k == 0 || k == 3 ? a0 : a1, z = k == 0 || k == 3 ? z0 : z1, r = k < 2 ? LONG : INNER;
                // -X が左から右へ。表から見て絵が正しく読めるように
                p.set(-Mth.sin(a) * r, Mth.cos(a) * r, z * (r / LONG));
                put(f, m, p, nx, ny, n.z, (i + (k == 0 || k == 3 ? 0 : 1)) / (float) parts, k < 2 ? 0.002F : V - 0.002F);
            }
        }
        // 骨。紙の裏を通り、要へ集まる
        for (int i = 0; i < RIBS; i++) {
            float a = -all / 2 + i * step;
            boolean guard = i == 0 || i == RIBS - 1;
            rib(f, m, p, a, guard ? 0.115F : 0.050F, guard ? 0.075F : 0.028F, guard ? LONG + 0.06F : INNER + 0.25F, guard ? (i == 0 ? 0.02F : -0.02F) : (i % 2 == 0 ? -1 : 1) * 0.012F, i);
        }
        // 要の金具
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 8; i++) {
                float a = i * Mth.PI / 4, b = a + Mth.PI / 4 * s;
                put(f, m, p.set(0, 0, 0.13F * s), 0, 0, s, 0.1F, KANE + 0.05F);
                put(f, m, p.set(0, 0, 0.13F * s), 0, 0, s, 0.1F, KANE + 0.05F);
                put(f, m, p.set(Mth.cos(a) * 0.14F, Mth.sin(a) * 0.14F, 0.09F * s), Mth.cos(a) * 0.6F, Mth.sin(a) * 0.6F, 0.8F * s, 0.1F, KANE + 0.05F);
                put(f, m, p.set(Mth.cos(b) * 0.14F, Mth.sin(b) * 0.14F, 0.09F * s), Mth.cos(b) * 0.6F, Mth.sin(b) * 0.6F, 0.8F * s, 0.1F, KANE + 0.05F);
            }
        }
        // 房: 要から垂れる組紐と、広がる糸
        Vector3f q = new Vector3f(swing).normalize(), at = new Vector3f(), side = new Vector3f(1, 0, 0).cross(q).normalize(), across = new Vector3f(q).cross(side).normalize();
        for (int s = 0; s < 2; s++) {
            Vector3f u = s == 0 ? side : across;
            strip(f, m, p, at.set(q).mul(0.10F), q, u, 0.035F, 0.035F, 0.75F, 0.52F, 0.54F);
            strip(f, m, p, at.set(q).mul(0.85F), q, u, 0.085F, 0.15F, 0.85F, 0.56F, 0.98F);
        }
    }

    private static void strip(Nui.Fude f, Matrix4f m, Vector3f p, Vector3f at, Vector3f dir, Vector3f u, float w0, float w1, float len, float u0, float u1) {
        for (int k = 0; k < 4; k++) {
            boolean end = k == 1 || k == 2;
            float s = (k < 2 ? -1 : 1) * (end ? w1 : w0);
            p.set(at).fma(end ? len : 0, dir).fma(s, u);
            put(f, m, p, 0.2F, 0.2F, 0.95F, u0 + (u1 - u0) * (k < 2 ? 0.1F : 0.9F), KANE + (end ? 0.095F : 0.005F));
        }
    }

    private static void rib(Nui.Fude f, Matrix4f m, Vector3f p, float a, float w, float t, float len, float z, int no) {
        float s = Mth.sin(a), c = Mth.cos(a), u0 = no / 16F, u1 = u0 + 0.0625F;
        float[][] side = {{-w, t, w, t, 0, 1}, {w, -t, -w, -t, 0, -1}, {w, t, w, -t, 1, 0}, {-w, -t, -w, t, -1, 0}};
        for (float[] q : side) {
            for (int k = 0; k < 4; k++) {
                boolean end = k == 1 || k == 2;
                float x = k < 2 ? q[0] : q[2], h = k < 2 ? q[1] : q[3], r = end ? -0.16F : len, taper = end ? 0.8F : 1;
                // 骨の幅の向き = (-cos, -sin)
                p.set(-s * r - c * x * taper, c * r - s * x * taper, z + h);
                put(f, m, p, -c * q[4], -s * q[4], q[5], k < 2 ? u0 : u1, BONE + (end ? 0.096F : 0.004F));
            }
        }
    }

    private static final Vector3f T = new Vector3f(), D = new Vector3f();

    private static void put(Nui.Fude f, Matrix4f m, Vector3f p, float nx, float ny, float nz, float u, float v) {
        m.transformPosition(p, T);
        m.transformDirection(nx, ny, nz, D).normalize();
        f.v(T.x, T.y, T.z, u, v, D.x, D.y, D.z);
    }
}
