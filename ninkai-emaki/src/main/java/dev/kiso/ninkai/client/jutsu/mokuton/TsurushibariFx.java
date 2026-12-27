package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.Tsurushibari.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.function.Function;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 蔓縛りの見た目。題: 朝顔の一日。芽が五つ(0) → 節ごとに伸びて巻きつく(5-11) → 吸い上げるたびにつぼみが膨らむ → 満ちて、五色に開く(45) → 枯れて落ち葉になる(55-75)。
 */
final class TsurushibariFx {
    /** 茎: 青 → 枯れ色へ 6 段 */
    private static final FxRamp[] KUKI = new FxRamp[6];
    /** 朝顔の色: 藍・紅・瑠璃・薄紅・紫。1 が白い喉 */
    private static final FxRamp[] HANA = {
        FxRamp.stops(0F, 0x141C5A, 0.30F, 0x2C46B4, 0.60F, 0x5C86E8, 0.80F, 0xD8E6FF, 1F, 0xFFFFFF),
        FxRamp.stops(0F, 0x5A0E2C, 0.30F, 0xB4245A, 0.60F, 0xE85A8C, 0.80F, 0xFFDCE8, 1F, 0xFFFFFF),
        FxRamp.stops(0F, 0x0C3A5A, 0.30F, 0x1E7CB4, 0.60F, 0x5CC0E8, 0.80F, 0xDCF6FF, 1F, 0xFFFFFF),
        FxRamp.stops(0F, 0x7A3A5A, 0.30F, 0xD47AA0, 0.60F, 0xF4B0C8, 0.80F, 0xFFF0F4, 1F, 0xFFFFFF),
        FxRamp.stops(0F, 0x2E1250, 0.30F, 0x6A32A8, 0.60F, 0xA470DC, 0.80F, 0xF0E2FF, 1F, 0xFFFFFF)};
    private static final FxRamp INOCHI = FxRamp.stops(0F, 0x1C4A20, 0.5F, 0x8EDC6A, 1F, 0xF4FFE0);
    private static final int HON = 5, FUSHI = 9;

    static {
        int[] a = {0x16300F, 0x3C7A22, 0x74B23A, 0xBEE06E}, b = {0x24170C, 0x5E4220, 0x9A7438, 0xD8BC78};
        for (int i = 0; i < KUKI.length; i++) {
            float t = i / (KUKI.length - 1F);
            KUKI[i] = FxRamp.stops(0F, FxRamp.mix(a[0], b[0], t), 0.35F, FxRamp.mix(a[1], b[1], t), 0.7F, FxRamp.mix(a[2], b[2], t), 1F, FxRamp.mix(a[3], b[3], t));
        }
    }

    private TsurushibariFx() {}

    static void register() {
        FxRegistry.register("mokuton/tsurushibari/kizashi", TsurushibariFx::kizashi);
        FxRegistry.register("mokuton/tsurushibari/shibaru", TsurushibariFx::shibaru);
        FxRegistry.register("mokuton/tsurushibari/kara", c -> {
            Vec3 at = c.pos;
            maku(c, null, at, 0.22F, 1.5F, 4, 0);
        });
    }

    private static FxStyle kuki(int i) {
        return FxStyle.tile("flow", "noise").uvA(6, 1).uvB(9, 2).calm(0.55F).ramp(KUKI[i]).glow(0.03F).lit(0.7F).soft(0).solid(true);
    }

    /** 土が五か所で盛り上がり、双葉が顔を出す */
    private static void kizashi(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = c.ground(3);
        for (int i = 0; i < HON; i++) {
            Vec3 p = root(at, i, g);
            Te.burst(c, p, 0.7F, 2);
            float s = 0.30F + 0.08F * Te.hash(i);
            int n = i;
            c.draw(i % 3, 7, (d, t, age) -> Te.sprout(d, p, CoreCurve.back(age / 2.6F), age + n * 7, s, 1 - CoreCurve.smooth((age - 5) / 2)));
        }
        FxStyle ring = FxStyle.brushRing(0.86F, 0.06F).ramp(INOCHI).glow(0.4F).bloom(0.4F).soft(0.2F);
        c.draw(9, (d, t, age) -> d.decal(ring.brush(CoreCurve.out(t * 1.6F), 0.1F).erode(CoreCurve.smooth(t * 1.4F - 0.4F)), at, 1.5F, 40 * t, 1.4F));
    }

    private static Vec3 root(Vec3 at, int i, FxGround g) {
        float a = (i + 0.35F * (Te.hash(i * 5 + (int) (at.x * 3)) - 0.5F)) * Mth.TWO_PI / HON, r = 1.05F + 0.35F * Te.hash(i * 7 + 2);
        double x = at.x + Mth.cos(a) * r, z = at.z + Mth.sin(a) * r;
        return new Vec3(x, g.height(x, z), z);
    }

    private static void shibaru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity foe)) return;
        float wide = foe.getBbWidth() * 0.56F + 0.13F, high = foe.getBbHeight();
        maku(c, foe, c.target, wide, high, SHIBARU, foe.getId());
        FxScreen.shake(0.22F, 5, c.target, 12);
        Entity me = c.targetEntity();
        // 吸い上げた力は、根を伝って術者へ
        FxStyle life = FxStyle.glow().ramp(INOCHI).glow(1).bloom(0.7F);
        for (int n = 1; n <= 4; n++) c.after(n * SUU, () -> {
            if (!foe.isAlive()) return;
            Vec3 b = foe.position();
            c.emit(life).at(b.add(0, high * 0.6, 0)).ring(wide + 0.1F, 0.1F).upward(170).speed(0.02F, 0.06F).attract(() -> c.target, 0.012F, 0.3F).orbit(9).drag(0.97F).life(12, 20).size(0.03F, 0.075F).alpha(Curve.BELL).burst(10);
        });
    }

    /** 巻きつく五本。foe が null なら、何もない所を握って枯れる */
    private static void maku(FxContext c, LivingEntity foe, Vec3 at, float wide, float high, int hold, int seed) {
        FxGround g = c.ground(3);
        Vec3[] roots = new Vec3[HON];
        for (int i = 0; i < HON; i++) {
            roots[i] = root(at, i, g);
            Te.burst(c, roots[i], 0.55F, 1);
        }
        FxPath path = new FxPath();
        Ha leaves = new Ha(HON * FUSHI * 2 + 8);
        FxStyle leaf = Ha.style();
        FxStyle[] kuki = new FxStyle[KUKI.length], hana = new FxStyle[HANA.length];
        for (int i = 0; i < KUKI.length; i++) kuki[i] = kuki(i);
        for (int i = 0; i < HANA.length; i++) hana[i] = FxStyle.tile("flow", "noise").uvA(5, 1).uvB(3, 1).calm(0.80F).ramp(HANA[i]).glow(0.10F).bloom(0.15F).lit(0.45F).soft(0).solid(true);
        int life = hold + 26;
        // 直前の姿で、枯れ落ちる葉の出どころを決める
        Vec3[] last = new Vec3[HON * 3];
        c.draw(life, (d, u, age) -> {
            boolean on = foe != null && foe.isAlive() && age < hold + 2;
            Vec3 b = foe != null ? foe.getPosition(d.partial()) : at;
            if (foe != null && !on) b = b.lerp(at, 0.3);
            float dry = CoreCurve.smooth((age - hold + 2) / 12), fall = CoreCurve.smooth((age - hold - 8) / 16);
            int ramp = Math.min(KUKI.length - 1, (int) (dry * KUKI.length));
            // 吸うたびに締まる
            float beat = 0;
            for (int n = 1; n <= 4; n++) if (age >= n * SUU) beat = Math.max(beat, (float) Math.exp(-(age - n * SUU) * 0.45F));
            if (age >= hold) beat = 0;
            float r = wide * (1 - 0.10F * beat) + 0.10F * dry;
            leaves.clear(at);
            for (int i = 0; i < HON; i++) {
                // 節ごとに、伸びては休む
                float grown = 0;
                for (int k = 0; k < FUSHI; k++) grown += CoreCurve.out((age + 1.6F - k * 0.72F - i * 0.25F) / 0.85F) / FUSHI;
                if (grown <= 0.02F) continue;
                int dir = i % 2 == 0 ? 1 : -1;
                float h0 = Te.hash(seed + i * 3), turns = dir * (3.6F + 1.8F * h0), top = 0.52F + 0.42F * Te.hash(seed + i * 11 + 1);
                Vec3 from = roots[i];
                double a0 = Math.atan2(from.z - b.z, from.x - b.x);
                int steps = 30;
                path.clear();
                Function<Float, Vec3> way = way(from, b, a0, turns, r, high * top, dry, fall, i);
                int upto = Math.max(2, Math.round(steps * grown));
                for (int j = 0; j <= upto; j++) {
                    float s = Math.min(grown, j / (float) steps), node = s * FUSHI, bulge = 1 + 0.42F * (float) Math.exp(-Mth.square((node - Math.round(node)) * 9));
                    float w = 0.062F * (1 - 0.55F * s) * bulge * Mth.clamp((grown - s) * 14 + 0.25F, 0, 1) * (1 + 0.25F * beat * Mth.sin(node * 2 - age));
                    Vec3 p = way.apply(s);
                    path.add(p.x, p.y, p.z, w * (1 - 0.35F * dry), 1);
                }
                d.tube(kuki[ramp].erode(fall), path, 6);
                for (int k = 1; k < FUSHI; k++) {
                    float s = k / (float) FUSHI, pop = CoreCurve.back((grown - s) * FUSHI * 1.1F);
                    if (grown <= s || pop <= 0) continue;
                    Vec3 p = way.apply(s), q = way.apply(Math.min(1, s + 0.02F)), t = q.subtract(p);
                    t = t.lengthSqr() < 1.0E-8 ? new Vec3(0, 1, 0) : t.normalize();
                    Vec3 mid = new Vec3(b.x, p.y, b.z), out = p.subtract(mid);
                    out = out.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : out.normalize();
                    for (int e = 0; e < 2; e++) {
                        float h = Te.hash(seed + i * 31 + k * 7 + e), sg = e == 0 ? 1 : -1, wag = 0.12F * Mth.sin(age * 0.5F + h * 9) + 0.35F * beat;
                        Vec3 along = out.scale(0.75 + wag).add(t.scale(0.5 * sg)).add(0, 0.35 - 1.5 * dry, 0);
                        leaves.put(p, along, new Vec3(0, 1, 0).add(out.scale(0.6)), (0.30F + 0.14F * h) * pop * (1 - fall), (0.20F + 0.08F * h) * pop * (1 - fall), 0.10F + 0.35F * dry, dry > 0.35F + 0.4F * h ? 5 : h > 0.6F ? 4 : h > 0.3F ? 0 : 2, 1 - 0.35F * dry);
                    }
                    if (k == 3 || k == 5 || k == 7) last[i * 3 + (k - 3) / 2] = p;
                }
                // つぼみ。吸うたびに膨らみ、満ちて開く
                if (foe != null) for (int k = 0; k < 2; k++) {
                    float s = (k == 0 ? 5.5F : 8.0F) / FUSHI;
                    if (grown < s) continue;
                    float fed = 0;
                    for (int n = 1; n <= 4; n++) fed += CoreCurve.back((age - n * SUU) / 4) / 4;
                    float open = CoreCurve.back((age - 4 * SUU - 1 - (i + k) % 3) / 5) * (1 - 0.8F * dry);
                    if (fed <= 0.02F) continue;
                    Vec3 p = way.apply(s), out = p.subtract(b.x, p.y, b.z);
                    out = out.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : out.normalize();
                    asagao(d, p.add(out.scale(0.03)), out.add(0, 0.35 - dry, 0).normalize(), (0.12F + 0.16F * fed) * (1 - fall), open, hana[(i + k * 2 + seed) % HANA.length].erode(fall), kuki[ramp]);
                }
            }
            leaves.draw(d, leaf.erode(fall));
            if (foe != null) d.light(b.add(0, high * 0.5, 0), 3.5F, 0xB8F08A, 0.35F + 0.5F * beat);
        });
        // 解ける: 枯れて、落ち葉になる
        c.after(hold + 4, () -> {
            for (Vec3 p : last) if (p != null) Te.leaves(c, "leaf_1", Te.KARE).at(p).sphere(0.15F).outward().speed(0.03F, 0.09F).life(24, 44).size(0.08F, 0.15F).burst(2);
        });
        if (foe != null) c.after(4 * SUU + 4, () -> c.emit(FxStyle.glow()).ramp(INOCHI).glow(1).bloom(0.7F).at(foe.position().add(0, high * 0.6, 0)).sphere(wide + 0.2F, 0.9F).outward().speed(0.03F, 0.09F).lift(0.02F).drag(0.93F).life(12, 24).size(0.025F, 0.06F).alpha(Curve.BELL).burst(16));
    }

    /** 根もと → 相手の足もとへ弧を描き → 螺旋に登る */
    private static Function<Float, Vec3> way(Vec3 from, Vec3 b, double a0, float turns, float r, float top, float dry, float fall, int i) {
        double far = Math.max(r + 0.1, from.subtract(b).multiply(1, 0, 1).length());
        return s -> {
            float stalk = CoreCurve.clamp(s / 0.24F), wrap = CoreCurve.clamp((s - 0.24F) / 0.76F);
            double an = a0 + stalk * 0.5 * Math.signum(turns) + wrap * turns, rr = Mth.lerp(CoreCurve.smooth(stalk), far, r);
            // 先はくるりと浮く
            rr += 0.16 * wrap * wrap * wrap;
            double y = Mth.lerp(stalk, from.y - 0.05, b.y + 0.12) + 0.34 * Math.sin(stalk * Math.PI) + wrap * top * (1 - 0.22 * dry) - fall * wrap * top * 0.55 + 0.03 * Math.sin(wrap * 21 + i);
            return new Vec3(b.x + Math.cos(an) * rr, Math.max(y, from.y - 0.05), b.z + Math.sin(an) * rr);
        };
    }

    /** 朝顔。nor の側へ漏斗に開く。open 0=巻いたつぼみ 1=満開 */
    static void asagao(FxDraw d, Vec3 at, Vec3 nor, float size, float open, FxStyle petal, FxStyle green) {
        if (size < 0.02F) return;
        float k = CoreCurve.clamp(open), over = Math.max(0, open - 1);
        d.push().at(at).standOn(nor);
        d.lathe(green, 5, 3, (i, v, rim) -> rim.set(size * (0.10F + 0.10F * Mth.sin(v * Mth.PI)), size * 0.34F * v, 1, 0.5F));
        d.move(0, size * 0.22F, 0).rotY(size * 900).lathe(petal, 20, 6, (i, v, rim) -> {
            // 五つの白い筋が、喉から縁へ星になって走る
            float star = (float) Math.pow(0.5F + 0.5F * Mth.cos(i * Mth.TWO_PI * 5), 3), lobe = 1 + 0.07F * k * v * Mth.cos(i * Mth.TWO_PI * 5);
            float bud = Mth.sin(Math.min(1, v * 1.02F) * Mth.PI) * 0.26F + 0.03F, wide = 0.12F + 1.0F * (float) Math.pow(v, 2.1) * (1 + 0.2F * over);
            float y = Mth.lerp(k, v * 1.35F, 0.95F * (1 - (1 - v) * (1 - v)) - 0.16F * v * v * v);
            rim.set(size * Mth.lerp(k, bud, wide) * lobe, size * y, 1, Mth.lerp(k, 0.55F - 0.25F * v + 0.2F * star, Math.max(0.55F * star * (1.25F - v), v < 0.42F ? 1 : 1 - 0.80F * (v - 0.42F) / 0.58F)));
        });
        d.pop();
    }
}
