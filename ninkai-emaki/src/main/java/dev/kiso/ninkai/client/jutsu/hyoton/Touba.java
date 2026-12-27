package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 氷の五重塔。基壇 → 五つの重（壁・組物・反った屋根・高欄・軒の氷柱・雪） → 相輪 の順に、一重ずつ下から押し上がって育つ。
 * 高さは大きさ1で {@link #H} ブロック。正面は +Z。各重の屋根は、畳んだ傘のように壁へ沿って閉じた姿から、行き過ぎて開く。
 */
final class Touba {
    static final int KAI = 5;
    static final float H = 43.6F, KIDAN = 1.9F;
    private static final float[] HW = {4.2F, 3.8F, 3.4F, 3.05F, 2.7F, 0.1F}, RW = {9.0F, 8.35F, 7.7F, 7.05F, 6.5F}, WALL = {3.5F, 2.2F, 2.1F, 2.0F, 1.9F};
    private static final float BRK = 1.15F, DROP = 0.45F;
    private static final float[] SIDE = {1.10F, 0.80F, 0.70F, 0.92F};

    /** 氷の部分と雪の部分。重ごとに分ける（0..4=重 5=相輪 6=基壇） */
    private final Kata[] ice = new Kata[7], snow = new Kata[7];
    private final float[] built = new float[7];
    private final Kata suzu = new Kata();
    private final int seed;

    Touba(int seed) {
        this.seed = seed;
        for (int i = 0; i < 7; i++) {
            ice[i] = new Kata();
            snow[i] = new Kata();
            built[i] = -1;
        }
    }

    static FxStyle hada() {
        return FxStyle.ghost(NkId.of("textures/nk/jutsu/koori_touba.png")).flow("koori", 0.30F).uvB(7, 7).ramp(Koori.ATSUI).heat(1.5F).glow(0.03F).bloom(0.22F).lit(0).soft(0.05F).edgeSoft(0.08F).alpha(0.90F).refract().solid(true);
    }

    static FxStyle yuki() {
        return FxStyle.ghost(NkId.of("textures/nk/jutsu/koori_touba.png")).ramp(Koori.YUKI).heat(1.04F).glow(0.14F).bloom(0.12F).lit(0).soft(0.05F).edgeSoft(0.10F).solid(true);
    }

    static float pitch(int i) {
        return WALL[i] + BRK + rise(i);
    }

    private static float rise(int i) {
        return i == KAI - 1 ? 3.6F : 2.15F;
    }

    private static float inner(int i) {
        return i == KAI - 1 ? 0.62F : HW[i + 1] + 0.62F;
    }

    /** i 重の床の高さ（全部育った時） */
    static float floor(int i) {
        float y = KIDAN;
        for (int k = 0; k < i; k++) y += pitch(k);
        return y;
    }

    // ------------------------------------------------------------ 屋根の形

    /** s=-1..1 左右、q=0 棟側..1 軒先。out: x y z（正面の面） */
    private static void roof(int i, float s, float q, float open, float[] out) {
        float in = inner(i), r = Mth.lerp(q, in, RW[i]), top = WALL[i] + BRK + rise(i), as = Math.abs(s);
        float dy = -(rise(i) + DROP) * (1 - (float) Math.pow(1 - q, 1.6)) + (float) Math.pow(as, 3.4) * q * q * 1.05F, dr = r - in;
        if (open != 1) {
            float f = (1 - open) * 2.05F, c = Mth.cos(f), n = Mth.sin(f), a = dr * c - dy * n;
            dy = dr * n + dy * c;
            dr = a;
        }
        float w = Math.max(0.1F, in + dr);
        out[0] = s * w;
        out[1] = top + dy;
        out[2] = w;
    }

    /** 崩れる時の大きな塊: 0..19=重ごとに 屋根の左右・軸の左右、20=相輪、21=基壇 */
    static final int KATAMARI = 22;

    static int katamari(float x, float y, float z) {
        if (y < KIDAN - 0.05F) return 21;
        if (y >= floor(KAI) - 0.5F) return 20;
        int i = KAI - 1;
        while (i > 0 && y < floor(i) - 0.35F) i--;
        // 割れ目は重ごとに斜めの向きを変える
        float a = 0.5F + i * 1.9F, side = x * Mth.cos(a) + z * Mth.sin(a) + 0.8F * Mth.sin(y * 1.7F + i);
        return i * 4 + (y - floor(i) > WALL[i] + 0.1F ? 0 : 2) + (side > 0 ? 1 : 0);
    }

    /** 正面の面の点を、k=0..3 の面へ回して置く */
    private static void side(int k, float[] p, int o) {
        float x = p[o], z = p[o + 2];
        switch (k) {
            case 1 -> { p[o] = z; p[o + 2] = -x; }
            case 2 -> { p[o] = -x; p[o + 2] = -z; }
            case 3 -> { p[o] = -z; p[o + 2] = x; }
            default -> { }
        }
    }

    private final float[] P = new float[12], T = new float[3];

    private void corner(int n, float x, float y, float z) {
        P[n * 3] = x;
        P[n * 3 + 1] = y;
        P[n * 3 + 2] = z;
    }

    /** P の4点を面 k へ回して1枚。絵の区画の中の u0..u1 v0..v1（v1 が a b の側） */
    private void face(Kata g, int k, float rx, float ry, float rw, float rh, float ua, float ub, float uc, float ud, float vLow, float vHigh, float low, float high) {
        for (int n = 0; n < 4; n++) side(k, P, n * 3);
        float h = SIDE[k];
        g.put(P[0], P[1], P[2], (rx + ua * rw) / 512, (ry + vLow * rh) / 512, low * h);
        g.put(P[3], P[4], P[5], (rx + ub * rw) / 512, (ry + vLow * rh) / 512, low * h);
        g.put(P[6], P[7], P[8], (rx + uc * rw) / 512, (ry + vHigh * rh) / 512, high * h);
        g.put(P[9], P[10], P[11], (rx + ud * rw) / 512, (ry + vHigh * rh) / 512, high * h);
    }

    private void wall(Kata g, int k, float x0, float x1, float y0, float y1, float z0, float z1, float rx, float ry, float rw, float rh, float low, float high) {
        corner(0, x0, y0, z0);
        corner(1, x1, y0, z0);
        corner(2, x1, y1, z1);
        corner(3, x0, y1, z1);
        face(g, k, rx, ry, rw, rh, 0, 1, 1, 0, 1, 0, low, high);
    }

    // ------------------------------------------------------------ 組み立て

    /** @param open 屋根の開き 0..1（少し行き過ぎてよい） */
    private void storey(int i, float open) {
        Kata g = ice[i].clear(), w = snow[i].clear();
        float hw = HW[i], y1 = WALL[i], top = y1 + BRK;
        boolean first = i == 0;
        for (int k = 0; k < 4; k++) {
            // 壁: 中央に扉、左右に連子窓。柱は手前に立つ
            float b = hw * 0.36F, zi = hw - 0.16F;
            wall(g, k, -b, b, 0, y1, zi, zi, 0, 192, 96, 128, 0.95F, 1.05F);
            wall(g, k, -hw, -b, 0, y1, zi, zi, 96, 192, 96, 128, 0.85F, 1);
            wall(g, k, b, hw, 0, y1, zi, zi, 96, 192, 96, 128, 0.85F, 1);
            for (int c = 0; c < 4; c++) {
                float x = c == 0 ? -hw + 0.17F : c == 1 ? -b : c == 2 ? b : hw - 0.17F, r = 0.20F;
                wall(g, k, x - r, x + r, 0, y1, hw + 0.05F, hw + 0.05F, 192, 192, 32, 128, 1.05F, 1.15F);
                wall(g, k, x + r, x + r + 0.001F, 0, y1, zi, zi, 192, 192, 8, 128, 0.7F, 0.7F);
            }
            // 頭貫: 柱の上を通る明るい帯
            wall(g, k, -hw - 0.12F, hw + 0.12F, y1 - 0.26F, y1, hw + 0.14F, hw + 0.14F, 224, 272, 160, 24, 1.5F, 1.9F);
            // 組物: 三段にせり出す
            for (int j = 0; j < 3; j++) {
                float a = hw + 0.12F + j * 0.36F, e = a + 0.36F, lo = y1 + j * BRK / 3, hi = y1 + (j + 1) * BRK / 3;
                wall(g, k, -a, a, lo, hi, a, a, 256, 128 + (2 - j) * 21, 256, 21, 1.05F, 1.2F);
                corner(0, -e, hi, e);
                corner(1, e, hi, e);
                corner(2, a, hi, a);
                corner(3, -a, hi, a);
                face(g, k, 224, 272, 160, 48, 0, 1, 1, 0, 1, 0, 0.55F, 0.45F);
            }
            roofs(g, w, i, k, open);
            // 高欄と縁
            if (!first) {
                float z = hw + 0.60F;
                wall(g, k, -z, z, -0.02F, 0.62F, z, z, 224, 192, 160, 32, 1.15F, 1.35F);
                corner(0, -z, 0, z);
                corner(1, z, 0, z);
                corner(2, hw, 0.02F, hw);
                corner(3, -hw, 0.02F, hw);
                face(g, k, 224, 272, 160, 48, 0, 1, 1, 0, 1, 0, 1.3F, 0.9F);
            }
        }
    }

    private void roofs(Kata g, Kata w, int i, int k, float open) {
        int cols = 10, rows = 5;
        float[] a = new float[3], b = new float[3], c = new float[3], e = new float[3];
        float rw = RW[i];
        for (int j = 0; j < rows; j++) {
            float q0 = j / (float) rows, q1 = (j + 1F) / rows;
            for (int x = 0; x < cols; x++) {
                float s0 = x * 2F / cols - 1, s1 = (x + 1) * 2F / cols - 1;
                roof(i, s0, q1, open, a);
                roof(i, s1, q1, open, b);
                roof(i, s1, q0, open, c);
                roof(i, s0, q0, open, e);
                float ua = 0.5F + 0.5F * s0 * Mth.lerp(q1, inner(i), rw) / rw, ub = 1 - (0.5F - 0.5F * s1 * Mth.lerp(q1, inner(i), rw) / rw), uc = 0.5F + 0.5F * s1 * Mth.lerp(q0, inner(i), rw) / rw, ud = 0.5F + 0.5F * s0 * Mth.lerp(q0, inner(i), rw) / rw;
                set(a, b, c, e, 0);
                face(g, k, 0, 0, 256, 192, ua, ub, uc, ud, q1, q0, 0.95F + 0.35F * q1, 0.95F + 0.35F * q0);
                // 軒裏: 上の面より少し薄く、下へ
                if (j % 2 == 0 || j == rows - 1) continue;
                float r0 = Math.max(0.24F, (j - 1F) / rows), r1 = Math.min(1, (j + 1F) / rows);
                roof(i, s0, r0, open, a);
                roof(i, s1, r0, open, b);
                roof(i, s1, r1, open, c);
                roof(i, s0, r1, open, e);
                set(a, b, c, e, -0.36F);
                face(g, k, 256, 0, 256, 128, 0.5F + 0.5F * s0 * Mth.lerp(r0, inner(i), rw) / rw, 0.5F + 0.5F * s1 * Mth.lerp(r0, inner(i), rw) / rw, 0.5F + 0.5F * s1 * Mth.lerp(r1, inner(i), rw) / rw, 0.5F + 0.5F * s0 * Mth.lerp(r1, inner(i), rw) / rw, r0, r1, 0.55F, 0.95F);
            }
        }
        for (int x = 0; x < cols; x++) {
            float s0 = x * 2F / cols - 1, s1 = (x + 1) * 2F / cols - 1;
            // 軒先の小口: 白く硬い縁
            roof(i, s0, 1, open, a);
            roof(i, s1, 1, open, b);
            corner(0, a[0], a[1] - 0.38F, a[2]);
            corner(1, b[0], b[1] - 0.38F, b[2]);
            corner(2, b[0], b[1] + 0.02F, b[2] + 0.01F);
            corner(3, a[0], a[1] + 0.02F, a[2] + 0.01F);
            face(g, k, 0, 320, 64, 64, 0, 1, 1, 0, 1, 0, 0.55F, 0.80F);
            // 氷柱: 太さも長さも不揃い
            for (int n = 0; n < 2; n++) {
                int id = seed + i * 131 + k * 37 + x * 7 + n * 3;
                float f = (n + 0.2F + 0.6F * Koori.hash(id)) / 2, len = (0.35F + 1.75F * (float) Math.pow(Koori.hash(id + 1), 2.2)) * CoreCurve.clamp((open - 0.75F) * 4), r = 0.05F + 0.055F * len;
                if (len < 0.1F) continue;
                float px = Mth.lerp(f, a[0], b[0]), py = Mth.lerp(f, a[1], b[1]) - 0.34F, pz = Mth.lerp(f, a[2], b[2]) - 0.08F;
                for (int m = 0; m < 2; m++) {
                    float sg = m == 0 ? -1 : 1;
                    corner(0, px, py - len, pz);
                    corner(1, px, py - len, pz);
                    corner(2, m == 0 ? px : px + r, py, m == 0 ? pz + r : pz - r * 0.4F);
                    corner(3, m == 0 ? px - r : px, py, m == 0 ? pz - r * 0.4F : pz + r);
                    face(g, k, 224, 272, 60, 48, 0.4F, 0.6F, 1, 0, 1, 0, 2.3F, sg < 0 ? 1.0F : 1.5F);
                }
            }
        }
        // 隅棟: 角を走る太い稜と、先で跳ねる鬼板
        for (int j = 0; j < rows; j++) {
            roof(i, 1, j / (float) rows, open, a);
            roof(i, 1, (j + 1F) / rows, open, b);
            float t = 0.17F, h = 0.34F;
            corner(0, b[0] - t, b[1], b[2] + t * 0.4F);
            corner(1, b[0], b[1] + h, b[2]);
            corner(2, a[0], a[1] + h, a[2]);
            corner(3, a[0] - t, a[1], a[2] + t * 0.4F);
            face(g, k, 0, 320, 64, 64, 0, 1, 1, 0, 1, 0, 0.62F, 0.55F);
            corner(0, b[0], b[1] + h, b[2]);
            corner(1, b[0] + t * 0.4F, b[1], b[2] - t);
            corner(2, a[0] + t * 0.4F, a[1], a[2] - t);
            corner(3, a[0], a[1] + h, a[2]);
            face(g, k, 0, 320, 64, 64, 0, 1, 1, 0, 1, 0, 0.90F, 0.75F);
        }
        roof(i, 1, 1, open, a);
        roof(i, 1, 0.90F, open, b);
        corner(0, b[0], b[1] + 0.1F, b[2]);
        corner(1, a[0] + 0.10F, a[1] + 0.05F, a[2] + 0.10F);
        corner(2, a[0] + 0.42F, a[1] + 0.85F, a[2] + 0.42F);
        corner(3, a[0] - 0.05F, a[1] + 0.50F, a[2] - 0.05F);
        face(g, k, 0, 320, 64, 64, 0, 1, 1, 0, 1, 0, 0.6F, 1.0F);
        // 雪: 棟側に厚く、軒へ向かって不揃いに途切れる
        float th = 0.30F * CoreCurve.smooth((open - 0.7F) / 0.3F);
        if (th < 0.02F) return;
        int sr = 3;
        for (int x = 0; x < cols; x++) {
            float s0 = x * 2F / cols - 1, s1 = (x + 1) * 2F / cols - 1;
            for (int j = 0; j <= sr; j++) {
                float m0 = snowEdge(i, k, x), m1 = snowEdge(i, k, x + 1);
                float q0a = m0 * j / sr, q0b = m1 * j / sr, q1a = m0 * Math.min(sr, j + 1F) / sr, q1b = m1 * Math.min(sr, j + 1F) / sr;
                boolean lip = j == sr;
                roof(i, s0, lip ? m0 : q1a, open, a);
                roof(i, s1, lip ? m1 : q1b, open, b);
                roof(i, s1, q0b, open, c);
                roof(i, s0, q0a, open, e);
                float up = th * (1 - 0.35F * Koori.hash(i * 7 + k * 5 + x)), un = lip ? 0.0F : j == sr - 1 ? up * 0.86F : up;
                corner(0, a[0], a[1] + un, a[2] + (lip ? 0.04F : 0));
                corner(1, b[0], b[1] + un, b[2] + (lip ? 0.04F : 0));
                corner(2, c[0], c[1] + (lip ? up * 0.86F : up), c[2]);
                corner(3, e[0], e[1] + (lip ? up * 0.86F : up), e[2]);
                float u0 = (x % 5) / 5F, u1 = u0 + 0.2F;
                face(w, k, 384, 192, 128, 128, u0, u1, u1, u0, (j % 4 + 1) / 4F, (j % 4) / 4F, lip ? 0.70F : 0.62F + 0.40F * (j + 1) / sr, lip ? 0.84F : 0.62F + 0.40F * j / sr);
            }
        }
    }

    private float snowEdge(int i, int k, int x) {
        return 0.62F + 0.32F * Koori.hash(seed + i * 19 + (x % 10 == 0 ? (k * 10 + x) % 40 : k * 10 + x) * 3);
    }

    private void set(float[] a, float[] b, float[] c, float[] e, float dy) {
        corner(0, a[0], a[1] + dy, a[2]);
        corner(1, b[0], b[1] + dy, b[2]);
        corner(2, c[0], c[1] + dy, c[2]);
        corner(3, e[0], e[1] + dy, e[2]);
    }

    /** 相輪: 露盤・伏鉢・受花・九輪・水煙・竜車・宝珠 */
    private void sorin() {
        Kata g = ice[5].clear(), w = snow[5].clear();
        g.at(0, 0, 0).cell(224, 224, 160, 48, 512).paint(1, 1.25F, 1).box(0, 0.35F, 0, 0.95F, 0.45F, 0.95F);
        g.cell(192, 192, 32, 128, 512).paint(1, 1.15F, 1).lathe(0, 0, 10, 0, 0.90F, 0.8F, 0.82F, 1.15F, 0.50F, 1.45F, 0.22F, 1.5F);
        g.lathe(0, 0, 10, 0.5F, 0.20F, 1.5F, 0.80F, 1.95F, 0.16F, 1.85F);
        g.lathe(0, 0, 6, 0, 0.16F, 1.5F, 0.12F, 11.0F);
        for (int j = 0; j < 9; j++) {
            float y = 2.45F + j * 0.62F, r = 1.35F - j * 0.065F;
            g.paint(1, 1.35F, 1).lathe(0, 0, 14, j * 0.37F, r, y, r * 1.02F, y + 0.13F, r * 0.80F, y + 0.15F, r * 0.80F, y + 0.02F, r, y);
            for (int s = 0; s < 4; s++) {
                float a = s * Mth.HALF_PI + j * 0.2F, x = Mth.sin(a), z = Mth.cos(a), t = 0.05F;
                g.paint(1, 0.9F, 1).quad(x * 0.12F - z * t, y + 0.08F, z * 0.12F + x * t, x * r * 0.84F - z * t, y + 0.08F, z * r * 0.84F + x * t, x * r * 0.84F + z * t, y + 0.12F, z * r * 0.84F - x * t, x * 0.12F + z * t, y + 0.12F, z * 0.12F - x * t);
            }
        }
        // 水煙: 四方へ立つ、透かし彫りの炎の形
        g.cell(0, 320, 64, 64, 512);
        float[] prof = {0.10F, 0, 0.62F, 0.30F, 1.02F, 0.95F, 0.72F, 1.45F, 0.95F, 1.95F, 0.38F, 2.35F, 0.12F, 3.0F}, in = {0.10F, 0, 0.30F, 0.42F, 0.62F, 0.95F, 0.34F, 1.40F, 0.50F, 1.85F, 0.16F, 2.25F, 0.02F, 2.7F};
        for (int s = 0; s < 4; s++) {
            float a = s * Mth.HALF_PI + 0.35F, x = Mth.sin(a), z = Mth.cos(a);
            for (int j = 0; j + 3 < prof.length; j += 2) {
                g.paint(1, 0.55F + 0.10F * j / 2, 1).quad(x * in[j], 8.0F + in[j + 1], z * in[j], x * prof[j], 8.0F + prof[j + 1], z * prof[j], x * prof[j + 2], 8.0F + prof[j + 3], z * prof[j + 2], x * in[j + 2], 8.0F + in[j + 3], z * in[j + 2]);
            }
        }
        g.cell(192, 192, 32, 128, 512).paint(1, 1.5F, 1).lathe(0, 0, 8, 0, 0.12F, 10.7F, 0.34F, 10.95F, 0.12F, 11.2F, 0.40F, 11.55F, 0.30F, 11.95F, 0.02F, 12.5F);
        w.at(0, 0, 0).cell(384, 192, 128, 128, 512).paint(1, 1, 1).lathe(0, 0, 10, 0, 1.0F, 0.82F, 0.86F, 1.02F, 0.6F, 1.1F);
    }

    /** 基壇: 石積みの氷。正面に階段、裾から霜柱と氷の岩が突き出す。床より下へ3ブロック根を張る */
    private void kidan() {
        Kata g = ice[6].clear(), w = snow[6].clear();
        float r = HW[0] + 2.1F;
        for (int k = 0; k < 4; k++) {
            wall(g, k, -r, r, 0, KIDAN, r, r, 224, 224, 160, 48, 0.95F, 1.15F);
            wall(g, k, -r, r, -3, 0, r, r, 224, 272, 160, 48, 0.5F, 0.8F);
            corner(0, -r, KIDAN, r);
            corner(1, r, KIDAN, r);
            corner(2, 0, KIDAN, 0);
            corner(3, 0, KIDAN, 0);
            face(w, k, 384, 192, 128, 128, 0, 1, 1, 0, 1, 0, 0.95F, 0.9F);
            wall(w, k, -r - 0.05F, r + 0.05F, KIDAN - 0.16F, KIDAN + 0.02F, r + 0.06F, r + 0.02F, 384, 192, 128, 32, 0.75F, 0.95F);
        }
        for (int j = 0; j < 5; j++) {
            float y = KIDAN * (4 - j) / 5, z = r + 0.42F * j;
            g.at(0, 0, 0).cell(224, 272, 160, 48, 512).paint(1, 1.1F, 1).box(0, y + KIDAN / 10 - 0.02F, z + 0.21F, 1.5F, KIDAN / 10, 0.21F);
        }
        g.cell(224, 272, 100, 48, 512);
        for (int j = 0; j < 46; j++) {
            float a = j * 2.39996F, q = Koori.hash(seed + j * 3), s = r * 1.12F / Math.max(Math.abs(Mth.sin(a)), Math.abs(Mth.cos(a))) + 0.3F + 1.9F * q, l = 0.7F + 2.9F * (float) Math.pow(Koori.hash(seed + j * 7), 2.4);
            float x = Mth.sin(a) * s, z = Mth.cos(a) * s;
            if (Math.abs(x) < 2.1F && z > 0) continue;
            g.paint(1, 1.0F, 1).toge(new Vector3f(x, -1.2F, z), new Vector3f(x + Mth.sin(a) * l * 0.55F, l, z + Mth.cos(a) * l * 0.55F), 0.18F + 0.17F * l, 5, 2, 0.05F, 0.5F, 0, seed + j);
        }
    }

    private void ensure(int part, float open) {
        if (built[part] == open) return;
        built[part] = open;
        if (part < KAI) storey(part, open);
        else if (part == 5) sorin();
        else kidan();
    }

    // ------------------------------------------------------------ 描く

    /** 育ち具合 g[0..6] = 五つの重・相輪・基壇（0..1、少し行き過ぎてよい）を、床の高さと開きに直して描く */
    void draw(FxDraw d, Vec3 base, Vec3 facing, float size, float[] g, float time, FxStyle hada, FxStyle yuki, Vec3 sun, float gain) {
        d.at(base).face(facing).scale(size);
        float y = 0;
        if (g[6] <= 0.01F) return;
        ensure(6, 1);
        d.push().scale(1, Math.min(1.05F, g[6]), 1);
        Koori.facets(d, hada, ice[6], sun, gain);
        Koori.facets(d, yuki, snow[6], sun, 0);
        d.pop();
        y = KIDAN * g[6];
        suzu.clear().cell(192, 192, 32, 128, 512).paint(1, 1.3F, 1);
        for (int i = 0; i < KAI; i++) {
            if (g[i] <= 0.01F) return;
            float up = CoreCurve.clamp(g[i] / 0.55F), open = g[i] >= 1 ? 1 + (g[i] - 1) : CoreCurve.smooth((g[i] - 0.35F) / 0.65F);
            ensure(i, open);
            d.push().move(0, y, 0).scale(1, up, 1);
            Koori.facets(d, hada, ice[i], sun, gain);
            Koori.facets(d, yuki, snow[i], sun, 0);
            d.pop();
            if (g[i] > 0.9F) bells(i, y, time);
            y += (WALL[i] + BRK) * up + rise(i) * up;
        }
        if (g[5] > 0.01F) {
            ensure(5, 1);
            d.push().move(0, y - 0.35F, 0).scale(Math.min(1, 0.4F + 0.6F * g[5]), g[5], Math.min(1, 0.4F + 0.6F * g[5]));
            Koori.facets(d, hada, ice[5], sun, gain);
            Koori.facets(d, yuki, snow[5], sun, 0);
            d.pop();
        }
        Koori.facets(d, hada, suzu, sun, gain);
    }

    /** 軒の四隅の風鐸。舌が揺れるのに、音はしない */
    private void bells(int i, float y, float time) {
        float[] p = new float[3];
        for (int k = 0; k < 4; k++) {
            roof(i, 1, 1, 1, p);
            side(k, p, 0);
            float a = 0.20F * Mth.sin(time * 0.17F + i * 1.3F + k * 2.1F), b = 0.16F * Mth.cos(time * 0.13F + i * 0.7F + k);
            suzu.mat().translation(p[0] * 0.985F, y + p[1] - 0.40F, p[2] * 0.985F).rotateX(a).rotateZ(b).scale(1.35F);
            suzu.lathe(0, 0, 6, 0, 0.03F, 0, 0.17F, -0.10F, 0.20F, -0.42F, 0.27F, -0.56F);
            suzu.quad(-0.14F, -1.10F, 0, 0.14F, -1.10F, 0, 0.09F, -0.60F, 0.02F, -0.09F, -0.60F, 0.02F, 1.9F, 1.2F);
        }
        suzu.mat().identity();
    }

    // ------------------------------------------------------------ 罅と崩れ

    /** 宝珠から基壇まで、正面の面をなぞって落ちる一筋の罅（大きさ1の局所座標） */
    float[][] crack() {
        java.util.ArrayList<float[]> l = new java.util.ArrayList<>();
        float top = floor(KAI) - 0.35F;
        for (int j = 0; j < 6; j++) l.add(new float[]{0.16F * (Koori.hash(seed + j) - 0.5F), top + 12.4F - j * 2.2F, 0.22F});
        float x = 0.2F;
        float[] p = new float[3];
        for (int i = KAI - 1; i >= 0; i--) {
            float y = floor(i);
            for (int j = 0; j <= 4; j++) {
                float q = j / 4F, r = Mth.lerp(q, inner(i), RW[i]);
                x += (Koori.hash(seed + i * 17 + j * 5) - (x > 0 ? 0.68F : 0.32F)) * 1.15F * (0.4F + q);
                roof(i, Mth.clamp(x / r, -0.7F, 0.7F), q, 1, p);
                l.add(new float[]{p[0], y + p[1] + 0.34F, p[2] + 0.05F});
            }
            for (int j = 0; j <= 2; j++) {
                x = Mth.clamp(x + (Koori.hash(seed + i * 23 + j * 9) - 0.5F) * 0.9F, -HW[i] * 0.8F, HW[i] * 0.8F);
                l.add(new float[]{x, y + (WALL[i] + 0.3F) * (1 - j / 2F), HW[i] + 0.22F});
            }
        }
        l.add(new float[]{x, KIDAN, HW[0] + 2.2F});
        l.add(new float[]{x + 0.3F, 0, HW[0] + 2.35F});
        return l.toArray(new float[0][]);
    }

    /** 描かずに、型だけを今の育ち具合に合わせる */
    void settle(float[] g) {
        ensure(6, 1);
        for (int i = 0; i < KAI; i++) if (g[i] > 0.01F) ensure(i, g[i] >= 1 ? g[i] : CoreCurve.smooth((g[i] - 0.35F) / 0.65F));
        if (g[5] > 0.01F) ensure(5, 1);
    }

    /** 今の育ち具合のまま、氷と雪を世界の大きさの1つの型にまとめる（割るため） */
    void collect(Kata outIce, Kata outSnow, float[] g) {
        float y = KIDAN;
        add(outIce, ice[6], 0, g[6]);
        add(outSnow, snow[6], 0, g[6]);
        for (int i = 0; i < KAI; i++) {
            if (g[i] <= 0.01F) return;
            float up = CoreCurve.clamp(g[i] / 0.55F);
            add(outIce, ice[i], y, up);
            add(outSnow, snow[i], y, up);
            y += pitch(i) * up;
        }
        if (g[5] > 0.01F) add(outIce, ice[5], y - 0.35F, g[5]);
    }

    private static void add(Kata out, Kata in, float dy, float sy) {
        for (int i = 0; i < in.n; i += 9) {
            out.shade = in.v[i + 5];
            out.alpha = in.v[i + 7];
            out.erode = in.v[i + 8];
            out.put(in.v[i], in.v[i + 1] * sy + dy, in.v[i + 2], in.v[i + 3], in.v[i + 4], in.v[i + 6]);
        }
    }

    /** 罅の道すじを世界の点に直す */
    static FxPath trace(FxPath out, float[][] c, Vec3 base, Vec3 facing, float size, float progress, float width) {
        out.clear();
        float last = progress * (c.length - 1);
        double rx = facing.z, rz = -facing.x;
        for (int i = 0; i < c.length && i <= last + 1; i++) {
            float x = c[i][0], y = c[i][1], z = c[i][2];
            if (i > last) {
                float f = last - (i - 1);
                x = Mth.lerp(f, c[i - 1][0], x);
                y = Mth.lerp(f, c[i - 1][1], y);
                z = Mth.lerp(f, c[i - 1][2], z);
            }
            out.add(base.x + (rx * x + facing.x * z) * size, base.y + y * size, base.z + (rz * x + facing.z * z) * size, width * (0.6F + 0.8F * Koori.hash(i * 7)), 1);
        }
        return out;
    }
}
