package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.util.Mth;

/**
 * 二つ折りの小片（花びら・懐紙）を何百枚もまとめて描く。1枚ずつ場所と向きを決めて {@link #put} し、最後に {@link #draw} する。
 * 座標は {@code draw} に渡す FxDraw の局所座標。
 */
final class Hanabira {
    /** 桜: 蘇芳の影 → 紅梅 → 桜 → 白 */
    static final FxRamp SAKURA = FxRamp.stops(0F, 0x6E1A40, 0.16F, 0xB8447A, 0.34F, 0xE884AA, 0.54F, 0xF9B4CA, 0.76F, 0xFFDCE4, 1F, 0xFFFAF8);
    private static final int KINDS = 4;
    final int n;
    /** 1枚ごとの乱数。0..1 */
    final float[] a, b, c, e;
    private final float[][] mesh = new float[KINDS][];
    private final int[] used = new int[KINDS];
    private final FxStyle[] style = new FxStyle[KINDS];

    Hanabira(int n, String sprite, FxRamp ramp, long seed) {
        this.n = n;
        Random r = new Random(seed * 7919L + 17);
        a = new float[n];
        b = new float[n];
        c = new float[n];
        e = new float[n];
        for (int i = 0; i < n; i++) {
            // 偏りのない散らばり
            a[i] = Mth.frac(i * 0.6180340F + r.nextFloat() * 0.02F);
            b[i] = r.nextFloat();
            c[i] = r.nextFloat();
            e[i] = r.nextFloat();
        }
        for (int k = 0; k < KINDS; k++) {
            mesh[k] = new float[(n / KINDS + 1) * 48];
            style[k] = FxStyle.sprite(sprite).frame(k).ramp(ramp).glow(0).bloom(0).lit(0.55F).soft(0).solid(true);
        }
    }

    FxStyle style(int k) {
        return style[k];
    }

    void begin() {
        Arrays.fill(used, 0);
    }

    /**
     * @param lx  長さの向き（根元→先。正規化しなくてよい） ux 面の向きの目安。roll 長さの軸まわりの回転(rad)
     * @param len 長さの半分 wide 幅の半分 fold 折れの深さ（len に対する割合） shade 明るさ 0..1
     */
    void put(int i, float x, float y, float z, float lx, float ly, float lz, float ux, float uy, float uz, float roll, float len, float wide, float fold, float shade) {
        if (len < 0.004F) return;
        float q = Mth.invSqrt(lx * lx + ly * ly + lz * lz + 1.0E-9F);
        lx *= q;
        ly *= q;
        lz *= q;
        float wx = uy * lz - uz * ly, wy = uz * lx - ux * lz, wz = ux * ly - uy * lx, w2 = wx * wx + wy * wy + wz * wz;
        if (w2 < 1.0E-5F) {
            wx = lz;
            wy = 0;
            wz = -lx;
            w2 = wx * wx + wz * wz + 1.0E-9F;
        }
        q = Mth.invSqrt(w2);
        wx *= q;
        wy *= q;
        wz *= q;
        float nx = ly * wz - lz * wy, ny = lz * wx - lx * wz, nz = lx * wy - ly * wx, cs = Mth.cos(roll), sn = Mth.sin(roll);
        float vx = wx * cs + nx * sn, vy = wy * cs + ny * sn, vz = wz * cs + nz * sn;
        nx = nx * cs - wx * sn;
        ny = ny * cs - wy * sn;
        nz = nz * cs - wz * sn;
        int k = i % KINDS, p = used[k];
        float[] m = mesh[k];
        if (p + 48 > m.length) return;
        used[k] = p + 48;
        // 面の陰は描画側で掛かる。影が鼠色に沈まないよう、あらかじめ持ち上げておく
        shade *= 1.32F;
        lx *= len;
        ly *= len;
        lz *= len;
        vx *= wide;
        vy *= wide;
        vz *= wide;
        float f = -fold * len;
        nx *= f;
        ny *= f;
        nz *= f;
        // 左半分・右半分。真ん中の筋が沈む
        p = vert(m, p, x + lx - vx, y + ly - vy, z + lz - vz, 0, 0, shade);
        p = vert(m, p, x + lx + nx, y + ly + ny, z + lz + nz, 0.5F, 0, shade);
        p = vert(m, p, x - lx + nx, y - ly + ny, z - lz + nz, 0.5F, 1, shade);
        p = vert(m, p, x - lx - vx, y - ly - vy, z - lz - vz, 0, 1, shade);
        shade *= 0.90F;
        p = vert(m, p, x + lx + nx, y + ly + ny, z + lz + nz, 0.5F, 0, shade);
        p = vert(m, p, x + lx + vx, y + ly + vy, z + lz + vz, 1, 0, shade);
        p = vert(m, p, x - lx + vx, y - ly + vy, z - lz + vz, 1, 1, shade);
        vert(m, p, x - lx + nx, y - ly + ny, z - lz + nz, 0.5F, 1, shade);
    }

    private static int vert(float[] m, int p, float x, float y, float z, float u, float v, float s) {
        m[p] = x;
        m[p + 1] = y;
        m[p + 2] = z;
        m[p + 3] = u;
        m[p + 4] = v;
        m[p + 5] = s;
        return p + 6;
    }

    void draw(FxDraw d) {
        for (int k = 0; k < KINDS; k++) {
            // 余りは一点につぶして見えなくする
            Arrays.fill(mesh[k], used[k], mesh[k].length, 0);
            if (used[k] > 0) d.mesh(style[k], mesh[k]);
        }
    }

    /** 五弁の桜の形。q=0..1 の通し番号から、花の面の中の場所（半径1）を out[0..1] に入れ、花弁の軸の角度(rad)を返す */
    static float flower(float q, float r1, float r2, float[] out) {
        int k = (int) (q * 5) % 5;
        float ax = k * Mth.TWO_PI / 5, t = (float) Math.sqrt(0.04F + 0.96F * r1);
        // 花弁の幅は先ほど広く、先端に切れ込み
        float s = (r2 * 2 - 1), w = 0.35F * (float) Math.pow(Mth.sin(Mth.PI * Mth.clamp(0.10F + 0.80F * (float) Math.pow(t, 1.15), 0, 1)), 0.75), tip = 1 - 0.20F * (float) Math.exp(-(s * s) / 0.05F) * t * t * t;
        float along = t * tip, side = s * w, sn = Mth.sin(ax), cs = Mth.cos(ax);
        out[0] = sn * along + cs * side;
        out[1] = cs * along - sn * side;
        return ax + s * 0.5F;
    }
}
