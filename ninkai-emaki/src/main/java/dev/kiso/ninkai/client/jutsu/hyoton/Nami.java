package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.Arrays;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 立ち上がった形のまま凍った波。+Z へ張り出し、背は滑らか、腹は縦の襞（凍った滝の柱）、先からは氷柱の幕が垂れる。
 * 大きさ1で高さ1。形は一度だけ作り、立ち上がりは点を動かし、凍りは面の欠けを水と氷で入れ替えて見せる。
 */
final class Nami {
    /** 断面（前後, 高さ）。背の裾 → 頂 → 舌の先 → 裏側 → 腹の裾 */
    private static final float[][] CUT = {{-0.60F, -0.06F}, {-0.52F, 0.10F}, {-0.43F, 0.26F}, {-0.33F, 0.43F}, {-0.21F, 0.60F}, {-0.07F, 0.76F}, {0.10F, 0.90F}, {0.29F, 0.985F}, {0.48F, 0.99F}, {0.64F, 0.90F}, {0.73F, 0.76F},
        {0.60F, 0.745F}, {0.44F, 0.77F}, {0.30F, 0.72F}, {0.19F, 0.60F}, {0.12F, 0.45F}, {0.09F, 0.30F}, {0.11F, 0.15F}, {0.17F, -0.06F}};
    private static final int TIP = 10;
    final Kata kata = new Kata(), yuki = new Kata();
    /** 氷柱の始まり。ここから先の面は、凍ってから伸びる */
    private final int hang;
    private final float[] rest, order, root;
    private final float width;
    private final int seed;

    /** @param width 高さ1に対する幅 */
    Nami(float width, int cols, int seed, int turara) {
        this.width = width;
        this.seed = seed;
        kata.sheet(2.6F);
        int rows = CUT.length;
        float[] a = new float[3], b = new float[3], c = new float[3], d = new float[3];
        for (int j = 0; j + 1 < rows; j++) {
            boolean belly = j >= TIP;
            for (int i = 0; i < cols; i++) {
                float s0 = i * 2F / cols - 1, s1 = (i + 1) * 2F / cols - 1;
                at(s0, j, a);
                at(s1, j, b);
                at(s1, j + 1, c);
                at(s0, j + 1, d);
                kata.shade = belly ? 0.74F + 0.26F * Koori.hash(seed + i * 7 + j) : 0.86F + 0.14F * Koori.hash(seed + i * 5 + j * 3);
                // 深い所は青緑に沈み、頂と襞の稜は白い
                kata.quad(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], d[0], d[1], d[2], hot(j, i), hot(j + 1, i));
            }
        }
        // 頂の雪と飛沫の爪: 飛び散りかけた形で凍った白
        yuki.cell(384, 192, 128, 128, 512);
        for (int i = 0; i < cols; i++) {
            float s0 = i * 2F / cols - 1, s1 = (i + 1) * 2F / cols - 1;
            for (int j = 7; j < 10; j++) {
                if (j == 7 && Koori.hash(seed + i * 3) < 0.4F || j == 9 && Koori.hash(seed + i * 9) < 0.5F) continue;
                at(s0, j, a);
                at(s1, j, b);
                at(s1, j + 1, c);
                at(s0, j + 1, d);
                float u = 0.016F, z = j == 9 ? 0.012F : 0;
                yuki.paint(j == 9 ? 0.8F : 1, 1, 1).quad(a[0], a[1] + u, a[2] + z, b[0], b[1] + u, b[2] + z, c[0], c[1] + u * (j == 9 ? 0 : 1), c[2] + z, d[0], d[1] + u * (j == 9 ? 0 : 1), d[2] + z);
            }
        }
        for (int i = 0; i < cols * 2; i++) {
            float s = Koori.hash(seed + i * 31) * 1.9F - 0.95F, l = (0.05F + 0.13F * Koori.hash(seed + i * 37)) * edge(s);
            at(s, 8 + (int) (Koori.hash(seed + i * 41) * 2.4F), a);
            kata.shade = 1;
            kata.paint(1, 2.1F, 1).toge(new Vector3f(a[0], a[1] - 0.01F, a[2] - 0.02F), new Vector3f(a[0] + 0.05F * (Koori.hash(seed + i) - 0.5F), a[1] + l * (0.5F - Koori.hash(seed + i * 43)), a[2] + l), 0.016F + 0.09F * l, 4, 2, 0, 0.5F, 0, seed + i);
        }
        hang = kata.n;
        int ice = kata.n;
        // 氷柱の幕: 舌の先と裏側から垂れる。何本かは地に届いて柱になる
        float[] top = new float[turara];
        int[] from = new int[turara + 1];
        for (int i = 0; i < turara; i++) {
            from[i] = kata.n;
            float s = ((i + 0.5F) / turara * 2 - 1) * 0.94F + 0.05F * (Koori.hash(seed + i * 3) - 0.5F), h = Koori.hash(seed + i * 17);
            int j = i % 3 == 0 ? TIP : i % 3 == 1 ? TIP + 1 : TIP + 2;
            at(s, j, a);
            top[i] = a[1];
            float len = (0.06F + 0.40F * (float) Math.pow(h, 1.9)) * edge(s) * (j == TIP ? 1 : 1.15F);
            boolean post = h > 0.93F && Math.abs(s) < 0.8F;
            if (post) len = a[1] + 0.02F;
            kata.paint(1, 1.25F, 1).toge(new Vector3f(a[0], a[1] + 0.03F, a[2] - 0.01F), new Vector3f(a[0] + 0.012F * (h - 0.5F), a[1] - len, a[2] - 0.01F), 0.010F + 0.034F * (float) Math.sqrt(len) + (post ? 0.02F : 0), 5, post ? 5 : 3, post ? 0.9F : 0, 0.55F, 0.0035F, seed + i * 5);
        }
        from[turara] = kata.n;
        // 足元に押し上げられた氷の岩
        int foot = kata.n;
        for (int i = 0; i < cols; i++) {
            float s = i * 2F / cols - 1, l = 0.05F + 0.17F * (float) Math.pow(Koori.hash(seed + i * 53), 2);
            at(s, i % 2 == 0 ? CUT.length - 1 : 0, a);
            float z = i % 2 == 0 ? 1 : -1;
            kata.paint(1, 1.1F, 1).toge(new Vector3f(a[0], -0.06F, a[2]), new Vector3f(a[0] + 0.06F * (Koori.hash(seed + i * 3) - 0.5F), l, a[2] + z * l * 0.7F), 0.018F + 0.16F * l, 5, 2, 0.05F, 0.5F, 0.003F, seed + i * 59);
        }
        rest = Arrays.copyOf(kata.v, kata.n);
        order = new float[kata.n / 9];
        root = new float[kata.n / 9];
        Arrays.fill(root, Float.NaN);
        for (int i = 0; i < turara; i++) for (int k = from[i] / 9; k < from[i + 1] / 9; k++) root[k] = top[i];
        for (int k = 0; k < order.length; k++) order[k] = Mth.clamp(rest[k * 9 + 1], 0, 1);
        for (int k = ice / 9; k < foot / 9; k++) order[k] = 0.86F;
        yukiRest = Arrays.copyOf(yuki.v, yuki.n);
    }

    private final float[] yukiRest;

    private static float hot(int j, int i) {
        float y = CUT[j][1];
        return 0.62F + 0.75F * y * y + (j == TIP || j == TIP - 1 ? 0.5F : 0) + (j > TIP ? 0.18F * (i % 2) : 0);
    }

    private float edge(float s) {
        float a = Math.abs(s);
        return (float) Math.pow(Math.max(0, 1 - Math.pow(a, 3.2)), 0.55) * (0.90F + 0.10F * Mth.sin(s * 5.1F + seed)) * (0.95F + 0.05F * Mth.sin(s * 13.7F + seed * 2.3F));
    }

    /** s=-1..1 左右、j=断面の点 */
    private void at(float s, int j, float[] o) {
        float h = edge(s), y = CUT[j][1], z = CUT[j][0];
        // 腹の襞: 垂れて固まった水の柱が並ぶ。背のうねりは大きくゆるい
        float fold = j > TIP - 2 ? 0.050F * Math.abs(Mth.sin(s * width * 7.2F + 0.8F * Mth.sin(j * 0.55F + seed))) * (j > TIP ? 1 : 0.5F) : 0.022F * Mth.sin(s * width * 3.1F + j * 0.4F + seed);
        float back = 0.16F * s * s;
        o[0] = s * width * 0.5F * (1 + 0.06F * y);
        o[1] = y * (y < 0 ? 1 : Math.max(0.12F, h));
        o[2] = z * (0.45F + 0.55F * h) + fold + back + 0.035F * Mth.sin(s * 6.3F + seed);
    }

    /**
     * @param rise 立ち上がり 0..1（行き過ぎてよい） @param curl 前へ崩れかかる進み 0..1
     * @param ice 凍った割合 0..1（裾から頂へ） @param drip 氷柱の伸び 0..1
     */
    private void bend(float rise, float curl, float ice, float drip, boolean water, float age) {
        float[] v = kata.v;
        for (int k = 0; k < order.length; k++) {
            int o = k * 9;
            float x = rest[o], y = rest[o + 1], z = rest[o + 2], q = Math.max(0, y);
            float e = CoreCurve.clamp((ice * 1.25F - order[k] - 0.12F * Koori.hash(k / 4)) / 0.13F);
            if (!Float.isNaN(root[k])) {
                y = root[k] + (y - root[k]) * drip;
                q = Math.max(0, root[k]);
                if (water) e = 1;
                else if (drip < 0.02F) e = 0;
            }
            float live = 1 - ice;
            v[o] = x + 0.012F * live * Mth.sin(age * 0.9F + y * 9 + x * 4);
            v[o + 1] = y * rise + 0.014F * live * Mth.sin(age * 0.7F + x * 7);
            v[o + 2] = z * (0.55F + 0.45F * Math.min(1, rise)) - (1 - curl) * 0.52F * q * q;
            v[o + 8] = water ? e : 1 - e;
        }
    }

    void draw(FxDraw d, Vec3 at, Vec3 face, float size, float rise, float curl, float ice, float drip, float age, FxStyle mizu, FxStyle koori, FxStyle yukiStyle, Vec3 sun, float gain) {
        if (rise <= 0.01F) return;
        d.at(at).face(face).scale(size);
        if (ice < 0.98F) {
            bend(rise, curl, ice, drip, true, age);
            Koori.facets(d, mizu, kata, sun, 0.25F);
        }
        if (ice > 0.01F) {
            bend(rise, curl, ice, drip, false, age);
            Koori.facets(d, koori, kata, sun, gain);
        }
        float snow = CoreCurve.clamp((ice - 0.6F) / 0.4F);
        for (int o = 0; o < yuki.n; o += 9) {
            float y = yukiRest[o + 1], q = Math.max(0, y);
            yuki.v[o + 1] = y * rise;
            yuki.v[o + 2] = yukiRest[o + 2] * (0.55F + 0.45F * Math.min(1, rise)) - (1 - curl) * 0.52F * q * q;
            yuki.v[o + 8] = 1 - snow;
        }
        if (snow > 0) Koori.facets(d, yukiStyle, yuki, sun, 0);
    }

    /** 凍りきった形に合わせる（割るため） */
    void settle() {
        bend(1, 1, 1, 1, false, 0);
        for (int o = 0; o < kata.n; o += 9) kata.v[o + 8] = 0;
        System.arraycopy(yukiRest, 0, yuki.v, 0, yuki.n);
        for (int o = 0; o < yuki.n; o += 9) yuki.v[o + 8] = 0;
    }

    /** 頂から裾へ、腹の側を走る罅。局所座標 */
    float[][] crack() {
        int n = 15;
        float[][] l = new float[n][];
        float s = 0.12F;
        float[] p = new float[3];
        for (int i = 0; i < n; i++) {
            float j = 7 + (CUT.length - 1 - 7) * i / (n - 1F);
            s = Mth.clamp(s + (Koori.hash(seed + i * 7) - (s > 0 ? 0.62F : 0.38F)) * 0.17F, -0.5F, 0.5F);
            at(s, Math.round(j), p);
            l[i] = new float[]{p[0], p[1], p[2] + 0.03F};
        }
        return l;
    }

    int hanging() {
        return hang;
    }
}
