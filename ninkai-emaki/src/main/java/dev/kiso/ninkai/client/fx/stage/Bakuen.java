package dev.kiso.ninkai.client.fx.stage;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 奥義の爆発。白 → 明るい色 → 主の色 → 暗い色 → 煙 の5段、二重の衝撃波、煙の尾を引く破片。七つの場面の「溜め」と「爆発」。
 *
 * <pre>
 * Bakuen.suu(c, () -> 玉の場所, 14, 16, KAEN);   // 16 tick かけて、まわりの光と塵が一点へ吸い込まれる
 * Bakuen.saku(c, 地面の点, 9, KAEN);            // 半径 9 ブロックの爆発
 * </pre>
 * 地面の焦げ・ひび・破片のブロックは術ごとに足す（{@code c.decal} {@code c.debris}）。
 */
public final class Bakuen {
    /**
     * @param hot 芯と火花の色階段 @param cool 塊の色階段。0=冷めた煙 … 1=白熱。時間とともに上から下へ滑る @param light 照り返しの色
     */
    public record Iro(FxRamp hot, FxRamp cool, int light) {}

    /** 白 → 金 → 橙 → 赤 → 黒煙 */
    public static final Iro KAEN = new Iro(FxRamp.stops(0F, 0xB8240E, 0.3F, 0xFF6E1A, 0.6F, 0xFFB93E, 0.85F, 0xFFEBA0, 1F, 0xFFFFF4),
        FxRamp.stops(0F, 0x0A0607, 0.16F, 0x1C1113, 0.30F, 0x3E1A17, 0.44F, 0x8E1D14, 0.58F, 0xE0481A, 0.72F, 0xFF8E2A, 0.86F, 0xFFD66A, 1F, 0xFFFDEB), 0xFF7A30);
    /** 白 → 空色 → 青 → 藍 → 墨の雲 */
    public static final Iro RAI = new Iro(FxRamp.stops(0F, 0x2A2390, 0.3F, 0x4A6CF4, 0.6F, 0x86C0FF, 0.85F, 0xDDF2FF, 1F, 0xFFFFFF),
        FxRamp.stops(0F, 0x07070F, 0.16F, 0x10121F, 0.30F, 0x1E2342, 0.44F, 0x2E3A86, 0.58F, 0x4A6CDC, 0.72F, 0x86B6FA, 0.86F, 0xD6ECFF, 1F, 0xFFFFFF), 0x9CC0FF);

    private static final int LOBES = 12;

    private Bakuen() {}

    private static float out(float t) {
        float u = 1 - Mth.clamp(t, 0, 1);
        return 1 - u * u * u;
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ------------------------------------------------------------ 溜め

    /** 吸い込み。粒と光の筋が reach の外から at へ集まり、輪が縮む。最後の2tickは何も出さない */
    public static void suu(FxContext c, Supplier<Vec3> at, float reach, int ticks, Iro iro) {
        for (int i = 0; i < 3; i++) {
            int q = i;
            c.after(i * Math.max(1, ticks / 4), () -> {
                Vec3 p = at.get();
                if (p == null) return;
                c.emit(FxStyle.spark()).ramp(iro.hot).glow(1).bloom(0.9F).at(p).sphere(reach * (1 - 0.15F * q), 0.45F).inward().speed(reach * 0.004F, reach * 0.012F).attract(at, reach * 0.0075F, reach * 0.05F).orbit(new Vec3(0, 1, 0), 3)
                    .life(ticks * 0.45F, ticks * 0.75F).size(reach * 0.005F, reach * 0.011F).sizeCurve(Curve.of(0, 0, 0.4F, 1, 1, 0.8F)).streak(2.2F).core().burst(34);
            });
        }
        FxStyle ring = FxStyle.ring(0.90F, 0.05F).ramp(iro.hot).heat(0.9F).glow(1).bloom(0.8F).soft(0), glare = FxStyle.glow().ramp(iro.hot).heat(1.1F).bloom(0.8F).soft(0);
        c.draw(ticks, (d, t, age) -> {
            Vec3 p = at.get();
            if (p == null) return;
            for (int i = 0; i < 3; i++) {
                float k = t * 1.5F - i * 0.25F;
                if (k > 0 && k < 1) d.billboard(ring.alpha(0.75F * smooth(k * 3) * (1 - k * k)), p, reach * 0.8F * (1 - out(k) * 0.96F), 0);
            }
            // 光は縮みながら濃くなる
            d.billboard(glare.heat(0.8F + 0.8F * t).alpha(0.35F + 0.65F * t), p, reach * (0.24F - 0.17F * t * t), 0);
            d.warpLens(p, reach * 0.5F * (1 - 0.6F * t), 0.5F * t);
            d.light(p, reach * 1.4F, iro.light, 1.2F + 2.6F * t);
        });
    }

    // ------------------------------------------------------------ 爆発

    /** 爆発。r は火の玉の半径。衝撃波はその2.6倍まで届く */
    public static void saku(FxContext c, Vec3 at, float r, Iro iro) {
        saku(c, at, r, iro, true);
    }

    /** @param pillar 立ち昇る煙の柱を残すか。false なら、余韻の煙は術の側で描く */
    public static void saku(FxContext c, Vec3 at, float r, Iro iro, boolean pillar) {
        FxGround g = c.ground(r * 2.7F);
        Vec3 mid = at.add(0, r * 0.42, 0);
        // 一段目: 白。くっきりした玉が一気に開く
        FxStyle ball = FxStyle.disc().ramp(iro.hot).heat(2.2F).glow(1).bloom(1.3F).soft(0.6F), glare = FxStyle.glow().ramp(iro.hot).heat(1.2F).bloom(0.8F).soft(0);
        FxStyle ray = FxStyle.spokes(13, 0.10F, 0.85F).ramp(iro.hot).heat(1.3F).glow(1).bloom(0.9F).soft(0);
        c.draw(8, (d, t, age) -> {
            if (age < 3.5F) d.at(at).dome(ball.erode(smooth((age - 0.8F) / 2.4F)), r * (0.35F + 0.62F * out(age / 3)), r * (0.35F + 0.75F * out(age / 3)));
            d.billboard(ray.turn(age * 0.05F).alpha(1 - t), mid, r * (1.3F + 1.3F * out(t)), 0);
            d.billboard(glare.alpha((1 - t) * (1 - t) * 0.7F), mid, r * (2.4F + t), 0);
        });
        // 二〜四段目: 煮え立つ殻。明るい色から主の色へ冷めながら、内から欠けて煙に譲る
        FxStyle shell = FxStyle.tile("smoke", "flame").uvA(5, 2).scrollA(0.004F, -0.030F).uvB(4, 2).scrollB(-0.006F, -0.05F).warp(0.35F).calm(0.30F).ramp(iro.cool).glow(0.12F).bloom(0.5F).soft(1.2F).edgeSoft(0.22F);
        FxStyle inner = FxStyle.tile("flame", "noise").uvA(5, 2.4F).scrollA(0.01F, -0.06F).uvB(4, 2).scrollB(-0.01F, -0.08F).warp(0.4F).ramp(iro.hot).glow(0.45F).bloom(0.7F).soft(0.8F);
        float seed = c.rand(0, 6.28F);
        float[] lz = new float[LOBES], le = new float[LOBES], ls = new float[LOBES], la = new float[LOBES];
        for (int i = 0; i < LOBES; i++) {
            boolean low = i < 7;
            lz[i] = seed + (low ? i / 7F : i / 4F + 0.1F) * Mth.TWO_PI + c.rand(-0.25F, 0.25F);
            le[i] = low ? c.rand(0.12F, 0.42F) : i < LOBES - 1 ? c.rand(0.75F, 1.05F) : 1.5F;
            ls[i] = low ? c.rand(0.30F, 0.42F) : c.rand(0.36F, 0.50F);
            la[i] = low ? c.rand(0, 1.5F) : c.rand(1, 3);
        }
        c.draw(26, (d, t, age) -> {
            float k = out(age / 9), rr = r * (0.34F + 0.66F * k), h = r * (0.42F + 0.86F * k) + r * 0.016F * age, cool = Mth.clamp(1.24F - age * 0.053F, 0.24F, 1.24F);
            d.at(at.subtract(0, r * 0.12, 0)).rotY(age * 1.4F);
            if (age < 15) d.lathe(inner.heat(1.35F - age * 0.05F).erode(smooth((age - 5) / 10)), 26, 9, (u, v, o) -> o.set(rr * 0.84F * Mth.cos(Mth.HALF_PI * v), h * 0.84F * Mth.sin(Mth.HALF_PI * v), 1, 1));
            float er = pillar ? 0.10F + 0.72F * smooth((age - 11) / 15) : 0.10F + 0.90F * smooth((age - 8) / 15);
            shell.alpha(1 - smooth((age - 15) / 10));
            d.lathe(shell.heat(cool).erode(er), 34, 12, (u, v, o) -> {
                // もこもことした塊の輪郭。丸い肩を作ってから閉じる
                float a = u * Mth.TWO_PI, q = Mth.HALF_PI * v, lump = 1 + 0.09F * Mth.sin(a * 5 + seed + v * 5) + 0.06F * Mth.sin(a * 9 - seed * 2 + v * 11 - age * 0.10F);
                o.set(rr * lump * (float) Math.pow(Mth.cos(q), 0.72), h * Mth.sin(q) * (0.94F + 0.06F * lump), 1, 1.14F - 0.36F * v + 0.7F * (lump - 1));
            });
            // 殻から押し出される大きな瘤。下は熱く、上は冷えて、立体の陰影になる
            for (int i = 0; i < LOBES; i++) {
                float b = Mth.clamp((age - la[i]) / 8, 0, 1), big = r * ls[i] * (0.35F + 0.65F * out(b)) * (1 + 0.012F * age);
                if (b <= 0) continue;
                float far = rr * (0.42F + 0.36F * out(b)) * Mth.cos(le[i]), up = h * (0.10F + 0.92F * Mth.sin(le[i])) * (0.75F + 0.25F * out(b)) - big * 0.8F + age * r * 0.006F;
                d.at(at.add(Math.cos(lz[i]) * far, up, Math.sin(lz[i]) * far)).rotY(age * 1.4F + i * 71);
                float hot = cool * (1.08F - 0.14F * Mth.sin(le[i]));
                d.lathe(shell.heat(hot).erode(Math.min(1, er * (0.85F + 0.3F * ls[i]))), 18, 9, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, q = Mth.PI * v, lump = 1 + 0.08F * Mth.sin(a * 4 + seed + v * 6) + 0.05F * Mth.sin(a * 7 + v * 9 + seed);
                    o.set(big * lump * Mth.sin(q), big * (1 - Mth.cos(q)), 1, 1.30F - 0.62F * v);
                });
            }
        });
        // 塊: 殻を破って転がり出る。熱いうちは明るく、煙になるほど大きく暗く
        Curve cool = Curve.of(0, 1.02F, 0.14F, 0.80F, 0.32F, 0.56F, 0.55F, 0.32F, 1, 0.16F), tear = Curve.of(0, 0, 0.5F, 0.03F, 1, 1), puff = Curve.of(0, 0.42F, 0.25F, 0.92F, 1, 1.55F);
        if (pillar) c.emit("smoke_billow").ramp(iro.cool).glow(0.08F).bloom(0.28F).lit(0.25F).soft(1.2F).at(at.add(0, r * 0.30, 0)).ring(r * 0.50F, 0.6F).outward().speed(r * 0.030F, r * 0.068F).lift(r * 0.014F).drag(0.87F).gravity(-0.003F).life(30, 54).size(r * 0.24F, r * 0.40F)
            .sizeCurve(puff).heat(cool).erode(tear).alpha(0.97F, Curve.HOLD_FADE).rotation(-60, 60).after(2).burst(18);
        if (pillar) for (int i = 0; i < 3; i++) {
            c.emit("smoke_billow").ramp(iro.cool).glow(0.08F).bloom(0.25F).lit(0.25F).soft(1.2F).at(at.add(0, r * (0.7 + 0.42 * i), 0)).sphere(r * (0.34F + 0.05F * i)).upward(30).speed(r * 0.014F, r * 0.034F).drag(0.93F).gravity(-0.004F).turbulence(0.004F, 0.3F)
                .life(50, 88).size(r * (0.30F + 0.04F * i), r * (0.46F + 0.05F * i)).sizeCurve(puff).heat(cool).erode(tear).alpha(0.96F, Curve.HOLD_FADE).rotation(-45, 45).after(4 + i * 2).burst(6 + i);
        }
        // 二重の衝撃波: 速い光の輪と、遅れて走る土の壁
        FxStyle fast = FxStyle.tile("wind", "noise").uvA(18, 1).uvB(9, 1).scrollA(0.01F, 0).calm(0.6F).ramp(iro.hot).heat(1.2F).glow(0.7F).bloom(0.9F).edge(0, 0.42F).soft(0.3F);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(Math.max(6, Math.round(r * 2.2F)), 1).uvB(Math.max(4, Math.round(r * 1.5F)), 1).scrollA(0, -0.02F).ramp(c.dustRamp(at)).matte().edge(0, 0.46F).edgeSoft(0.2F).soft(0.6F);
        c.draw(10, (d, t, age) -> {
            float k = r * (0.5F + 2.1F * out(t));
            d.groundRing(fast.erode(t * t), at, k * 0.86F, k, r * 0.22F * (1 - t), g);
            d.warpRing(mid, r * 3.2F, t, 0.13F, 1.8F * (1 - t));
        });
        c.draw(4, 24, (d, t, age) -> {
            float k = r * (0.7F + 1.75F * out(t));
            d.groundRing(dust.erode(0.10F + 0.9F * t * t).alpha(0.95F * smooth(age / 3)), at, k * 0.74F, k, r * 0.17F * (1 - t) + 0.2F, g);
            if (age < 9) d.warpRing(mid, r * 2.8F, age / 9, 0.10F, 1.1F * (1 - age / 9));
        });
        // 煙の尾を引いて飛ぶ破片
        int n = 11;
        double[] az = new double[n], el = new double[n], sp = new double[n];
        for (int i = 0; i < n; i++) {
            az[i] = (i + c.rand(-0.35F, 0.35F)) * Math.PI * 2 / n;
            el[i] = c.rand(0.45F, 1.25F);
            sp[i] = r * c.rand(0.125F, 0.205F);
        }
        FxStyle tail = FxStyle.tile("smoke", "noise").uvA(2.5F, 1).uvB(3, 1).scrollA(-0.03F, 0).ramp(iro.cool).glow(0.1F).bloom(0.35F).edge(0.06F, 0.38F).edgeSoft(0.16F).soft(0);
        FxStyle coal = FxStyle.glow().ramp(iro.hot).heat(1.3F).glow(1).bloom(1).soft(0);
        c.draw(1, 26, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                FxPath p = new FxPath();
                double cx = Math.cos(az[i]) * Math.cos(el[i]) * sp[i], cz = Math.sin(az[i]) * Math.cos(el[i]) * sp[i], cy = Math.sin(el[i]) * sp[i], fall = r * 0.0040;
                double from = Math.max(0, age - 13), to = Math.min(age, 24);
                if (from >= to) continue;
                Vec3 head = at;
                for (int j = 0; j <= 9; j++) {
                    double q = from + (to - from) * j / 9.0, dr = (1 - Math.exp(-q * 0.075)) / 0.075;
                    head = new Vec3(mid.x + cx * dr, mid.y + cy * dr - fall * q * q, mid.z + cz * dr);
                    p.add(head.x, head.y, head.z, r * 0.050F * (float) (0.35 + 1.3 * (1 - j / 9.0)) * (1 - 0.4F * t), 1F);
                }
                d.ribbon(tail.heat(0.62F - 0.36F * t).alpha(1 - smooth((t - 0.45F) / 0.5F)).erode(0.10F + 0.45F * smooth((t - 0.35F) / 0.65F)), p);
                if (age < 20) d.billboard(coal.alpha(1 - age / 20), head, r * 0.085F * (1 - age / 26), 0);
            }
        });
        // 残る火の粉
        c.emit(FxStyle.spark()).ramp(iro.hot).glow(1).bloom(1.1F).at(mid).sphere(r * 0.3F).upward(80).speed(r * 0.05F, r * 0.17F).gravity(0.030F).drag(0.96F).bounce(0.35F).life(18, 46).size(0.05F, 0.12F).sizeCurve(Curve.SHRINK).streak(1.2F).core().burst(56);
        c.emit(FxStyle.glow()).ramp(iro.hot).glow(1).bloom(0.9F).at(mid).sphere(r * 1.4F).upward(40).speed(0.02F, 0.10F).gravity(-0.0016F).turbulence(0.007F, 0.5F).drag(0.98F).life(60, 130).size(0.03F, 0.075F).alpha(Curve.BELL).after(10).burst(60);
        c.draw(40, (d, t, age) -> d.light(mid, r * 3.4F, iro.light, (age < 3 ? 6F : 3.4F * (1 - t) * (1 - t)) * (0.92F + 0.08F * Mth.sin(age * 2.3F))));
        Stage.shine(() -> mid, r * 2.6F, iro.light, 1.6F, 1, 3, 18);
        Stage.bloom(c, () -> mid, r * 9, iro.light, 0.85F, 1, 2, 14);
        float near = FxScreen.near(at, 24 + r * 6);
        FxScreen.flash(0xFFFFFF, 0.65F * near, 4);
        FxScreen.shake(Math.min(1.3F, 0.5F + r * 0.08F), 22, at, 24 + r * 6);
        FxScreen.chroma(0.7F * near, 9);
        FxScreen.radialBlur(0.45F * near, 8);
    }
}
