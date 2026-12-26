package dev.kiso.ninkai.client.jutsu.yoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.yoton.Nagare;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 地形を流れる熔岩（{@link Nagare}）の絵。丸く盛り上がった縁、灼けた面、その上を運ばれて回り、割れ、裏返る黒い殻の板。
 * 冷えるにつれて面は黒い岩になり、割れ目だけが紅く残る。
 */
final class NagareFx {
    /** 1枚の布で受け持つ升の数と、1升の細かさ */
    private static final int BLOCK = 6, FINE = 2;
    /** 殻の板の型 */
    private static final float[][][] ITA = new float[7][2][];

    static {
        for (int k = 0; k < ITA.length; k++) ITA[k] = ita(k);
    }

    private static final class Raft {
        float x, z, y, turn, spin, size, life, age, flip = -1, tiltX, tiltZ, fast;
        int kind;
    }

    final Nagare f;
    private final FxContext c;
    private final double baseY;
    private final List<Raft> rafts = new ArrayList<>();
    private final FxStyle skin = FxStyle.tile("you_hada", "noise").uvA(1, 1).uvB(1, 1).warp(0.08F).calm(0).ramp(Yougan.KARA).glow(0.40F).bloom(0.6F).lit(0.45F).soft(0).solid(true), top = Yougan.hada().bloom(0.3F), side = Yougan.kuti();
    private final int most;
    /** 板を浮かべる勢い。0 で新しい板を出さない */
    float busy = 1;
    /** 面全体の消え際 0..1 */
    float gone;

    NagareFx(FxContext c, Nagare f, double baseY, int most) {
        this.c = c;
        this.f = f;
        this.baseY = baseY;
        this.most = most;
    }

    /** 不揃いな五〜七角の殻。上は黒い皮、横は灼けた割れ口 */
    private static float[][] ita(int k) {
        int n = 5 + k % 3;
        float[][] p = new float[n][2];
        for (int i = 0; i < n; i++) {
            float a = (i + 0.55F * (Yougan.hash(k * 31 + i * 7) - 0.5F)) / n * Mth.TWO_PI, r = 0.72F + 0.42F * Yougan.hash(k * 17 + i * 13);
            p[i][0] = Mth.cos(a) * r * (k % 2 == 0 ? 1.25F : 1);
            p[i][1] = Mth.sin(a) * r;
        }
        List<Float> t = new ArrayList<>(), s = new ArrayList<>();
        float ou = Yougan.hash(k * 5), ov = Yougan.hash(k * 9);
        for (int i = 1; i + 1 < n; i += 2) {
            int[] q = {0, i, i + 1, Math.min(i + 2, n - 1)};
            for (int j : q) add(t, p[j][0], 0.10F + 0.05F * Yougan.hash(k + j * 3), p[j][1], ou + p[j][0] * 0.17F, ov + p[j][1] * 0.17F, 0.80F + 0.20F * Yougan.hash(k * 3 + i));
            // 裏返った時に見える、まだ灼けた腹
            for (int j = 3; j >= 0; j--) add(s, p[q[j]][0] * 0.9F, -0.13F, p[q[j]][1] * 0.9F, ou + p[q[j]][0] * 0.2F, 0.55F + p[q[j]][1] * 0.18F, 1);
        }
        for (int i = 0; i < n; i++) {
            float[] a = p[i], b = p[(i + 1) % n];
            add(s, a[0], 0.10F + 0.05F * Yougan.hash(k + i * 3), a[1], i * 0.21F, 0.05F, 0.9F);
            add(s, b[0], 0.10F + 0.05F * Yougan.hash(k + (i + 1) % n * 3), b[1], (i + 1) * 0.21F, 0.05F, 0.9F);
            add(s, b[0] * 0.9F, -0.13F, b[1] * 0.9F, (i + 1) * 0.21F, 0.78F, 1);
            add(s, a[0] * 0.9F, -0.13F, a[1] * 0.9F, i * 0.21F, 0.78F, 1);
        }
        return new float[][] {pack(t), pack(s)};
    }

    private static void add(List<Float> l, float... v) {
        for (float x : v) l.add(x);
    }

    private static float[] pack(List<Float> l) {
        float[] f = new float[l.size()];
        for (int i = 0; i < f.length; i++) f[i] = l.get(i);
        return f;
    }

    // ------------------------------------------------------------ 毎 tick

    void tick() {
        rafts.removeIf(r -> r.age > r.life || !f.wet(f.cell(r.x, r.z)));
        for (Raft r : rafts) {
            r.age++;
            int k = f.cell(r.x, r.z);
            float vx = f.vx[k], vz = f.vz[k], soft = CoreCurve.clamp((f.heat[k] - 0.2F) * 2.5F), sp = Mth.sqrt(vx * vx + vz * vz);
            r.x += vx * soft * r.fast;
            r.z += vz * soft * r.fast;
            r.turn += r.spin * soft * (0.4F + sp * 8);
            if (r.flip < 0 && r.age > 12 && sp > 0.05F && c.random.nextFloat() < 0.010F) r.flip = 0;
            if (r.flip >= 0 && r.flip < 1) {
                r.flip = Math.min(1, r.flip + 0.07F);
                if (r.flip > 0.4F && r.flip < 0.48F) Yougan.hinoko(c, new Vec3(r.x, r.y + 0.1, r.z), 0.3F, 0.16F, 3);
            }
        }
        if (busy <= 0 || f.maxX() < 0) return;
        int tries = Math.round(26 * busy);
        for (int q = 0; q < tries && rafts.size() < most; q++) {
            int i = f.minX() + c.random.nextInt(f.maxX() - f.minX() + 1), j = f.minZ() + c.random.nextInt(f.maxZ() - f.minZ() + 1), k = j * f.n + i;
            if (f.depth[k] < 0.26F || f.heat[k] < 0.25F || f.age[k] < 3) continue;
            Raft r = new Raft();
            r.x = f.ox + i + c.random.nextFloat();
            r.z = f.oz + j + c.random.nextFloat();
            r.turn = c.rand(0, 360);
            r.spin = c.rand(-3, 3);
            float h = c.random.nextFloat();
            r.size = 0.22F + 0.55F * h * h;
            r.life = c.rand(50, 130);
            r.kind = c.random.nextInt(ITA.length);
            r.tiltX = c.rand(-9, 9);
            r.tiltZ = c.rand(-9, 9);
            r.fast = c.rand(0.55F, 0.95F);
            rafts.add(r);
        }
        // 縁から立つ陽炎と、弾ける泡
        if (f.time % 3 == 0) {
            int i = f.minX() + c.random.nextInt(f.maxX() - f.minX() + 1), j = f.minZ() + c.random.nextInt(f.maxZ() - f.minZ() + 1), k = j * f.n + i;
            if (f.depth[k] > 0.3F && f.heat[k] > 0.45F) {
                Vec3 p = new Vec3(f.ox + i + 0.5, f.ground[k] + f.depth[k], f.oz + j + 0.5);
                c.emit("lava_bubble").ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).lit(0).soft(0.2F).at(p.add(0, 0.12, 0)).speed(0, 0).life(12, 18).size(0.22F, 0.48F).heat(Curve.of(0, 1.0F, 1, 0.65F)).burst(1);
                Yougan.hinoko(c, p, 0.2F, 0.20F, 2);
            }
        }
    }

    /** 今の面の高さ。乾いていれば NaN。partial は補間 */
    private double level(int k, float partial) {
        return f.depth[k] <= 0.02F ? Double.NaN : f.ground[k] + Mth.lerp(partial, f.was[k], f.depth[k]);
    }

    // ------------------------------------------------------------ 描く

    void draw(FxDraw d, float partial) {
        if (f.maxX() < 0 || gone >= 1) return;
        float now = f.time - 1 + partial;
        for (int bz = (f.minZ() - 1) / BLOCK; bz * BLOCK <= f.maxZ() + 1; bz++) {
            for (int bx = (f.minX() - 1) / BLOCK; bx * BLOCK <= f.maxX() + 1; bx++) {
                if (!any(bx * BLOCK - 1, bz * BLOCK - 1)) continue;
                patch(d, bx * BLOCK, bz * BLOCK, partial, now);
            }
        }
        for (Raft r : rafts) raft(d, r, partial);
    }

    private boolean any(int i0, int j0) {
        for (int j = Math.max(0, j0); j < Math.min(f.n, j0 + BLOCK + 3); j++) for (int i = Math.max(0, i0); i < Math.min(f.n, i0 + BLOCK + 3); i++) if (f.depth[j * f.n + i] > 0.02F) return true;
        return false;
    }

    private void patch(FxDraw d, int i0, int j0, float partial, float now) {
        double x0 = f.ox + i0, z0 = f.oz + j0;
        // 模様は世界の升に貼る。1枚の絵が 6 ブロック
        d.at(x0, baseY, z0).litFrom(new Vec3(x0 + 3, baseY + 1.2, z0 + 3)).cloth(skin.erode(gone), BLOCK * FINE, BLOCK * FINE, (u, v, o) -> {
            float x = u * BLOCK, z = v * BLOCK;
            // 升目に見えないよう、読む場所を世界の座標で揺らす
            float wx = (float) (x0 % 512) + x, wz = (float) (z0 % 512) + z;
            float px = i0 + x - 0.5F + 0.34F * Mth.sin(wz * 1.9F + 1.3F * Mth.sin(wx * 0.7F)), pz = j0 + z - 0.5F + 0.34F * Mth.sin(wx * 2.1F + 1.1F * Mth.sin(wz * 0.8F));
            int i = Mth.floor(px), j = Mth.floor(pz);
            float tx = px - i, tz = pz - j, depth = 0, w = 0, hot = 0, young = 0, fast = 0;
            double g = 0, hi = -1e9;
            for (int k = 0; k < 4; k++) {
                int a = i + (k & 1), b = j + (k >> 1);
                if (a < 0 || b < 0 || a >= f.n || b >= f.n) continue;
                int q = b * f.n + a;
                float we = ((k & 1) == 0 ? 1 - tx : tx) * ((k >> 1) == 0 ? 1 - tz : tz), dd = Mth.lerp(partial, f.was[q], f.depth[q]);
                if (dd <= 0.02F) continue;
                depth += we * dd;
                w += we;
                g += we * f.ground[q];
                if (we > 0.12F) hi = Math.max(hi, f.ground[q]);
                hot += we * f.heat[q];
                young += we * Math.max(0, 1 - f.age[q] / 22F);
                fast += we * Math.min(1, (Math.abs(f.vx[q]) + Math.abs(f.vz[q])) * 3.2F);
            }
            if (w <= 0.001F) {
                o.set(x, 0, z);
                o.erode = 1;
                o.alpha = 0;
                return;
            }
            g /= w;
            hot /= w;
            young /= w;
            fast /= w;
            // 段の縁では、低い方の升へ垂れ落ちる
            if (hi - g > 0.3) g = Mth.lerp(0.65, g, hi);
            float thick = depth < 0.34F ? Mth.sqrt(depth * 0.34F) : depth;
            float swell = 0.035F * Mth.sin(wx * 1.7F + now * 0.06F) * Mth.cos(wz * 1.4F - now * 0.05F) * hot;
            o.set(x, (float) (g - baseY) + thick + swell + 0.015F, z);
            float melt = CoreCurve.clamp(hot * 1.15F - 0.12F), torn = Math.max(young, fast * 0.75F) * melt;
            // 縁は冷えた土手、先頭と速い所だけが新しく千切れて明るい
            float rim = CoreCurve.clamp(1 - (w - 0.55F) / 0.4F);
            o.heat = (0.62F + 0.95F * melt * melt + 1.35F * torn) * (1 - 0.40F * rim * (1 - young)) * (0.92F + 0.10F * Mth.sin(now * 0.13F + wx + wz * 0.7F));
            o.erode = CoreCurve.clamp((0.62F - w) / 0.42F);
        });
    }

    private void raft(FxDraw d, Raft r, float partial) {
        int k = f.cell(r.x, r.z);
        if (!f.wet(k)) return;
        double y = level(k, partial);
        if (Double.isNaN(y)) return;
        r.y = (float) y;
        float t = r.age + partial, born = CoreCurve.smooth(t / 9), die = CoreCurve.smooth((t - r.life + 14) / 14), s = r.size * (0.3F + 0.7F * born) * (1 - die) * (1 - gone);
        if (s < 0.03F) return;
        float hot = f.heat[k], roll = r.flip < 0 ? 0 : CoreCurve.smooth(r.flip) * 180, up = r.flip > 0 && r.flip < 1 ? Mth.sin(r.flip * Mth.PI) * 0.45F * r.size : 0;
        d.at(r.x, y + 0.03 + up, r.z).litFrom(new Vec3(r.x, y + 1.1, r.z)).rotY(r.turn).rotX(r.tiltX * hot + roll).rotZ(r.tiltZ * hot + 3 * Mth.sin(t * 0.17F + r.kind)).scale(s, Math.min(1, s * 2.2F), s);
        float h = 0.50F + 0.45F * hot + 0.7F * (1 - born);
        d.mesh(top.heat(h), ITA[r.kind][0]);
        d.mesh(side.heat(0.45F + 0.75F * hot + (r.flip > 0 && r.flip < 1 ? 0.4F : 0)), ITA[r.kind][1]);
    }

    /** いちばん熱い所の近くに置く灯り */
    void light(FxDraw d, Vec3 near, float reach, float power) {
        d.light(near.add(0, 1.0, 0), reach, Yougan.GLOW, power);
    }
}
