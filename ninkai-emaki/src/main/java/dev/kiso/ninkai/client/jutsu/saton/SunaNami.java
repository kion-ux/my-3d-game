package dev.kiso.ninkai.client.jutsu.saton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 砂の大波の彫刻。背 → 峰 → 垂れる先 → 洞の天井 → 洞の奥 → 裾 をひと続きの面で作り、
 * 平ら(0) → 盛り上がり(1) → 巻き(2) → 覆いかぶさり(3) → つぶれ(4) の間をなめらかに変わる。
 * 面には砂紋と渦（tools/fx/saton.py sunanami）、先には渦の爪。光は自分で当てる（左後ろの高い所から）。
 * 座標は局所: +Z=進む向き、+X=進む向きの左、原点の高さ=地面。
 */
final class SunaNami {
    static final FxRamp SUNA = FxRamp.stops(0F, 0x1E1820, 0.13F, 0x3A2D2E, 0.28F, 0x6E5743, 0.42F, 0xA88A60, 0.56F, 0xCDB180, 0.72F, 0xE6D2A2, 0.86F, 0xF6E9C6, 1F, 0xFFFBEC);
    static final float WIDTH = 46;
    private static final int COLS = 96, ROWS = 46, TSUME = 25;
    /** 断面の鍵。{前, 上} を 13 点ずつ */
    private static final float[][] KATA = {
        {-13, 0, -9, 0.05F, -6, 0.10F, -4, 0.14F, -2, 0.18F, -0.6F, 0.2F, 0.6F, 0.2F, 1.6F, 0.18F, 2.6F, 0.15F, 3.8F, 0.12F, 5, 0.08F, 6.6F, 0.04F, 8, 0},
        {-12, 0, -8.4F, 2.0F, -5.8F, 5.0F, -3.8F, 8.5F, -1.9F, 11.0F, -0.4F, 11.6F, 0.6F, 11.2F, 1.2F, 10.4F, 1.6F, 9.0F, 2.2F, 6.5F, 3.2F, 4.0F, 5, 1.5F, 8, 0},
        {-10.5F, 0, -7.0F, 3.0F, -4.7F, 7.2F, -2.7F, 11.4F, 0.1F, 14.5F, 3.4F, 15.2F, 6.9F, 13.0F, 5.5F, 11.9F, 2.9F, 12.0F, 0.6F, 9.6F, 0.3F, 5.6F, 2.5F, 1.9F, 7, 0},
        {-10, 0, -6.4F, 2.6F, -3.8F, 5.8F, -1.0F, 8.8F, 2.8F, 10.2F, 7.6F, 8.8F, 11.6F, 3.2F, 9.7F, 3.5F, 6.6F, 6.7F, 3.7F, 6.3F, 2.2F, 3.8F, 3.4F, 1.4F, 6.6F, 0},
        {-10, 0, -7, 0.9F, -4.0F, 1.9F, -0.8F, 2.5F, 3.2F, 2.5F, 8.0F, 1.8F, 14, 0.2F, 12, 0.2F, 9, 0.5F, 6, 0.6F, 4, 0.4F, 5, 0.2F, 7, 0}};
    private static final float[][] KZ = new float[KATA.length][ROWS + 1], KY = new float[KATA.length][ROWS + 1];
    /** 行 → 鍵の番号 0..12 */
    private static final float[] KAGI = new float[ROWS + 1];
    private static final int SAKI;

    static {
        // 巻いた形の道のりで行を等分する（絵の砂紋が伸び縮みしない）
        int fine = 480;
        float[] len = new float[fine + 1];
        for (int i = 1; i <= fine; i++) {
            float a = (i - 1) * 12F / fine, b = i * 12F / fine;
            len[i] = len[i - 1] + (float) Math.hypot(kata(2, 0, b) - kata(2, 0, a), kata(2, 1, b) - kata(2, 1, a));
        }
        int k = 0, saki = 0;
        for (int j = 0; j <= ROWS; j++) {
            float want = len[fine] * j / ROWS;
            while (k < fine && len[k] < want) k++;
            KAGI[j] = k * 12F / fine;
            if (Math.abs(KAGI[j] - 6) < Math.abs(KAGI[saki] - 6)) saki = j;
        }
        KAGI[saki] = 6;
        SAKI = saki;
        for (int s = 0; s < KATA.length; s++) {
            for (int j = 0; j <= ROWS; j++) {
                KZ[s][j] = kata(s, 0, KAGI[j]);
                KY[s][j] = kata(s, 1, KAGI[j]);
            }
        }
    }

    /** Catmull-Rom */
    private static float kata(int s, int axis, float t) {
        int i = Mth.clamp((int) t, 0, 11);
        float f = t - i, a = KATA[s][Math.max(0, i - 1) * 2 + axis], b = KATA[s][i * 2 + axis], c = KATA[s][(i + 1) * 2 + axis], d = KATA[s][Math.min(12, i + 2) * 2 + axis];
        return 0.5F * (2 * b + (c - a) * f + (2 * a - 5 * b + 4 * c - d) * f * f + (3 * b - a - 3 * c + d) * f * f * f);
    }

    /** 地面の高さ（局所座標） */
    interface Jimen {
        float at(float x, float z);
    }

    private static final int W = COLS + 1, H = ROWS + 1;
    private final float[] px = new float[W * H], py = new float[W * H], pz = new float[W * H], hot = new float[W * H], eat = new float[W * H];
    private final FxStyle skin = FxStyle.ghost(NkId.of("textures/jutsu/saton/sunanami.png")).ramp(SUNA).glow(0).bloom(0).lit(0.30F).soft(0).solid(true).edgeSoft(0.1F);
    private final FxStyle nail = FxStyle.ghost(NkId.of("textures/jutsu/saton/sunazume.png")).ramp(SUNA).glow(0).bloom(0).lit(0.30F).soft(0).solid(true).edgeSoft(0.1F);
    private final FxStyle fall = FxStyle.tile("flow", "noise").uvA(9, 1.2F).scrollA(0, -0.045F).uvB(5, 1).scrollB(0.002F, -0.03F).ramp(SUNA).heat(1.35F).glow(0).bloom(0).lit(0.3F).soft(1).edge(0.03F, 0.30F).alpha(0.62F);
    /** 光の来る向き（局所座標） */
    private float lx = 0.46F, ly = 0.78F, lz = -0.42F;
    /** 波が避けて通る所（術者。局所座標） */
    float hitoX, hitoZ = -999;

    static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    private static float bump(float x, float c, float w) {
        float d = (x - c) / w;
        return (float) Math.exp(-d * d);
    }

    /**
     * @param root 波頭の根の位置（前後）
     * @param form 形 0..4
     * @param size 大きさ
     * @param high 高さだけの割合（天井の低い所）
     * @param gone 消え具合
     * @param dir  +1=前へ進む -1=逆さまに戻る波（形は同じで、向きだけ裏返す）
     */
    void draw(FxDraw d, Jimen g, float root, float form, float size, float high, float gone, float age, int dir) {
        if (form <= 0.01F || gone >= 1) return;
        float half = WIDTH / 2 * size;
        for (int i = 0; i < W; i++) {
            float c = i * 2F / COLS - 1, x = c * half, q = x / size, e = (float) Math.pow(Math.max(0, 1 - Math.abs(c * c * c)), 0.62);
            // 真ん中から先に巻き、端は遅れる
            float s = Mth.clamp(form < 1 ? form : Math.max(1, form - (form < 3.2F ? 0.55F : 0.2F) * c * c + 0.10F * Mth.sin(q * 0.5F + 1) * (form > 1.4F && form < 3 ? 1 : 0)), 0, 4);
            int a = Math.min(3, (int) s);
            float f = s - a, crest = 1 + 0.075F * Mth.sin(q * 0.29F + 0.7F) + 0.05F * Mth.sin(q * 0.71F + 2), lag = -5.5F * (float) Math.pow(Math.abs(c), 2.3) + 0.9F * Mth.sin(q * 0.34F + 1.3F);
            // 襞。谷は鋭く、峰は丸い
            float fold = Math.abs(Mth.sin(q * 1.18F + 0.5F * Mth.sin(q * 0.4F))), finger = (float) Math.pow(Math.abs(Mth.cos((q / WIDTH + 0.5F) * TSUME * Mth.PI)), 1.6);
            float base = g.at(x * dir, (root + 1.5F * size) * dir);
            for (int j = 0; j < H; j++) {
                float z = Mth.lerp(f, KZ[a][j], KZ[a + 1][j]), y = Mth.lerp(f, KY[a][j], KY[a + 1][j]);
                int m = Math.max(0, j - 1), n = Math.min(ROWS, j + 1);
                float tz = Mth.lerp(f, KZ[a][n] - KZ[a][m], KZ[a + 1][n] - KZ[a + 1][m]), ty = Mth.lerp(f, KY[a][n] - KY[a][m], KY[a + 1][n] - KY[a + 1][m]), tl = Mth.invSqrt(tz * tz + ty * ty + 1e-6F);
                tz *= tl;
                ty *= tl;
                float k = KAGI[j], mid = CoreCurve.smooth(k / 2.5F) * CoreCurve.smooth((12 - k) / 2.5F) * Math.min(1, s), rib = (fold - 0.6F) * 0.62F * mid * (1 - 0.7F * bump(k, 6, 1.0F));
                // 面の外向き = 進む向きの左手
                z += -ty * rib;
                y += tz * rib;
                // 垂れる先は指に分かれる
                float tip = bump(k, 6, 0.75F) * Mth.clamp(s - 1, 0, 1) * (s > 3 ? 4 - s : 1);
                z += tip * (finger * 1.5F - 0.6F);
                y -= tip * (finger * 0.7F - 0.2F);
                y *= crest * e * high;
                z = z * (0.55F + 0.45F * e) + lag * Math.min(1, s);
                float wx = x * dir, wz = (root + z * size) * dir, wy = Math.max(0, y) * size;
                float ground = Mth.lerp(CoreCurve.smooth(y / 4), g.at(wx, wz), base);
                float burn = gone;
                if (hitoZ > -900) {
                    float dx = wx - hitoX, dz = wz - hitoZ, r = Mth.sqrt(dx * dx + dz * dz), low = CoreCurve.smooth((7.5F - wy) / 2.5F);
                    wx += Math.signum(dx + 0.001F) * 1.5F * (float) Math.exp(-r * r / 9) * low;
                    burn = Math.max(burn, CoreCurve.smooth((3.4F - r) / 1.7F) * low);
                }
                int o = j * W + i;
                px[o] = wx;
                py[o] = ground + wy - 0.12F;
                pz[o] = wz;
                eat[o] = burn;
            }
        }
        float curl = Mth.clamp(form - 1, 0, 1) * (form > 3 ? 4 - form : 1);
        for (int j = 0; j < H; j++) {
            float k = KAGI[j], cave = bump(k, 8.8F, 1.7F) * curl, lip = bump(k, 6.0F, 0.55F) * curl, foot = CoreCurve.smooth((k - 10.4F) / 1.6F);
            for (int i = 0; i < W; i++) {
                int o = j * W + i, l = j * W + Math.max(0, i - 1), r = j * W + Math.min(COLS, i + 1), b = Math.max(0, j - 1) * W + i, t = Math.min(ROWS, j + 1) * W + i;
                hot[o] = light(px[r] - px[l], py[r] - py[l], pz[r] - pz[l], px[t] - px[b], py[t] - py[b], pz[t] - pz[b], dir) * (1 - 0.52F * cave) + 0.42F * lip + 0.10F * foot;
            }
        }
        d.cloth(skin, COLS, ROWS, (u, v, n) -> {
            int o = Math.round(v * ROWS) * W + Math.round(u * COLS);
            n.set(px[o], py[o], pz[o]);
            n.heat = hot[o];
            n.erode = eat[o];
        });
        claws(d, form, size, gone, age, dir);
        if (form > 1.5F && form < 3.6F) falls(d, g, form, size, gone, dir);
    }

    /** 面の向きから明るさ。a=横 b=縦 の差 */
    private float light(float ax, float ay, float az, float bx, float by, float bz, int dir) {
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, k = Mth.invSqrt(nx * nx + ny * ny + nz * nz + 1e-9F);
        // 断面は背→先→裾の順なので、横×縦の向きは面の内側を指す
        nx *= -k;
        ny *= -k;
        nz *= -k;
        float sun = Math.max(0, (nx * lx + nz * lz) * dir + ny * ly), front = Math.max(0, nz * dir);
        return 0.40F + 1.02F * sun + 0.22F * front * (0.4F + 0.6F * Math.max(0, -nx * dir)) + 0.10F * Math.max(0, ny);
    }

    // ------------------------------------------------------------ 渦の爪

    private static final int DAN = 15;
    private final float[] cx = new float[DAN + 1], cy = new float[DAN + 1], cz = new float[DAN + 1], ex = new float[DAN + 1], ey = new float[DAN + 1], ez = new float[DAN + 1];

    private void claws(FxDraw d, float form, float size, float gone, float age, int dir) {
        float grow = CoreCurve.smooth((form - 1.25F) / 0.7F) * (1 - CoreCurve.smooth((form - 3.2F) / 0.6F));
        if (grow <= 0.02F) return;
        float reach = Mth.clamp(form - 2.2F, 0, 0.8F);
        for (int n = 0; n < TSUME; n++) {
            float u = (n + 0.5F) / TSUME, h = hash(n + 5), h2 = hash(n + 41), edge = 1 - Math.abs(u * 2 - 1);
            // 指の先が最も出ている列
            float at = Mth.clamp((float) n / TSUME + (n == 0 ? 0.5F / TSUME : 0), 0, 1) * COLS;
            int i = Mth.clamp(Math.round(at), 1, COLS - 1), o = SAKI * W + i, b = (SAKI - 2) * W + i;
            float tx = 0, ty = py[o] - py[b], tz = pz[o] - pz[b], k = Mth.invSqrt(ty * ty + tz * tz + 1e-6F);
            float big = size * (1.6F + 1.5F * h) * (0.35F + 0.65F * CoreCurve.smooth(edge * 4)) * grow;
            float yaw = (h2 - 0.5F) * 2.0F + (n % 2 == 0 ? 0.55F : -0.55F), sway = 0.06F * Mth.sin(age * 0.22F + n * 1.7F);
            float er = Math.max(gone, eat[o]);
            claw(d, px[o], py[o], pz[o], tx, ty * k, tz * k, yaw, big, big * 0.34F, (5.6F + 1.6F * h) * (1 - 0.55F * reach) + sway, er, dir);
            // 小さな爪を二つ、根元の両脇に
            for (int q = -1; q <= 1; q += 2) {
                int j = Mth.clamp(i + q * 2, 0, COLS), oo = SAKI * W + j;
                float small = big * (0.40F + 0.22F * hash(n * 3 + q + 9));
                claw(d, px[oo], py[oo] + 0.05F, pz[oo], q * 0.25F, ty * k, tz * k, yaw * 0.4F + q * 0.9F, small, small * 0.34F, (6.2F + h2) * (1 - 0.5F * reach) + sway * 2, er, dir);
            }
        }
    }

    /**
     * 先へ行くほどきつく巻く、厚みのある帯。
     * @param yaw  巻く面のひねり（0=まっすぐ下へ、±で横へ開く）
     * @param turn 巻く角度の合計（ラジアン）
     */
    void claw(FxDraw d, float x, float y, float z, float tx, float ty, float tz, float yaw, float len, float wide, float turn, float gone, int dir) {
        // t=伸びる向き b=巻き込む向き（下・手前） s=幅の向き
        float l = Mth.invSqrt(tx * tx + ty * ty + tz * tz + 1e-6F);
        tx *= l;
        ty *= l;
        tz *= l;
        float bx = 0, by = -Math.abs(tz) - 0.05F, bz = ty * Math.signum(tz == 0 ? 1 : tz);
        float dot = bx * tx + by * ty + bz * tz;
        bx -= dot * tx;
        by -= dot * ty;
        bz -= dot * tz;
        l = Mth.invSqrt(bx * bx + by * by + bz * bz + 1e-6F);
        bx *= l;
        by *= l;
        bz *= l;
        float sx = by * tz - bz * ty, sy = bz * tx - bx * tz, sz = bx * ty - by * tx, co = Mth.cos(yaw), si = Mth.sin(yaw);
        float qx = bx * co + sx * si, qy = by * co + sy * si, qz = bz * co + sz * si, wx = sx * co - bx * si, wy = sy * co - by * si, wz = sz * co - bz * si;
        float an = -0.45F, step = len * 1.9F / DAN, sum = 0;
        for (int i = 0; i <= DAN; i++) sum += 0.35F + 2.2F * (float) Math.pow(i / (float) DAN, 1.7);
        cx[0] = x - tx * len * 0.16F;
        cy[0] = y - ty * len * 0.16F;
        cz[0] = z - tz * len * 0.16F;
        for (int i = 0; i <= DAN; i++) {
            float s = i / (float) DAN, c = Mth.cos(an), n = Mth.sin(an), go = step * (1.25F - 0.85F * s);
            ex[i] = tx * n - qx * c;
            ey[i] = ty * n - qy * c;
            ez[i] = tz * n - qz * c;
            if (i < DAN) {
                cx[i + 1] = cx[i] + (tx * c + qx * n) * go;
                cy[i + 1] = cy[i] + (ty * c + qy * n) * go;
                cz[i + 1] = cz[i] + (tz * c + qz * n) * go;
            }
            an += turn * (0.35F + 2.2F * (float) Math.pow(s, 1.7)) / sum;
        }
        d.cloth(nail, 4, DAN, (u, v, o) -> {
            int i = Math.round(v * DAN);
            float c = u * 2 - 1, w = wide * (0.9F * (float) Math.pow(1 - v, 0.6) + 0.12F) * (0.7F + 0.3F * CoreCurve.smooth(v * 5)), up = (1 - c * c) * w * 0.55F;
            o.set(cx[i] + wx * c * w + ex[i] * up, cy[i] + wy * c * w + ey[i] * up, cz[i] + wz * c * w + ez[i] * up);
            float nx = ex[i] + wx * c * 0.9F, ny = ey[i] + wy * c * 0.9F, nz = ez[i] + wz * c * 0.9F;
            o.heat = 0.62F + 0.85F * Math.max(0, (nx * lx + nz * lz) * dir + ny * ly) + 0.45F * v * v;
            o.erode = Mth.clamp(gone * (0.7F + 0.6F * v), 0, 1);
        });
    }

    /** 垂れる先から、砂が幕になって落ちる */
    private void falls(FxDraw d, Jimen g, float form, float size, float gone, int dir) {
        float open = CoreCurve.smooth((form - 1.5F) / 0.4F) * (1 - CoreCurve.smooth((form - 3) / 0.6F));
        fall.alpha(0.62F * open).erode(Math.max(gone, 0.22F));
        d.cloth(fall, COLS / 2, 7, (u, v, n) -> {
            int i = Math.round(u * COLS), o = SAKI * W + i;
            float h = hash(i * 3 + 7), long_ = 0.45F + 0.55F * h, low = g.at(px[o], pz[o]), t = v * long_;
            float y = Mth.lerp(t, py[o] - 0.2F, low), back = t * t * 1.6F * size;
            n.set(px[o] + 0.3F * Mth.sin(v * 6 + i), y, pz[o] - back * dir);
            n.heat = 1.1F - 0.5F * v;
            n.alpha = (1 - v * v) * (0.35F + 0.65F * hash(i + 77));
            n.erode = eat[o];
        });
    }

    /** 垂れる先のどこか（0..1）の、局所座標 */
    Vec3 saki(float u) {
        int o = SAKI * W + Mth.clamp(Math.round(u * COLS), 0, COLS);
        return new Vec3(px[o], py[o], pz[o]);
    }

    /** 峰のどこか */
    Vec3 mine(float u) {
        int o = Math.max(0, SAKI - 5) * W + Mth.clamp(Math.round(u * COLS), 0, COLS);
        return new Vec3(px[o], py[o], pz[o]);
    }

    /** 裾のどこか */
    Vec3 suso(float u) {
        int o = ROWS * W + Mth.clamp(Math.round(u * COLS), 0, COLS);
        return new Vec3(px[o], py[o], pz[o]);
    }
}
