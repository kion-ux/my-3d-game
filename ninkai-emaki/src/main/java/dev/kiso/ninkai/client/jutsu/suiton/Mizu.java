package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁みなが使う水の絵筆。水は「背景を曲げて映す胴」＋「藍の縞」＋「泡の爪」の3枚で描く。光らせない。
 * 模様は {@code tools/fx/suiton.py}: nami=波の胴を走る藍の縞（u=流れ）、tsume=波頭の泡の爪（v=0 根元 → 1 爪の先）。
 */
public final class Mizu {
    static final Vec3 UP = new Vec3(0, 1, 0);
    /** 藍: 深い紺 → 藍 → 浅葱 → 生成りの泡 */
    static final FxRamp AI = FxRamp.stops(0F, 0x050D24, 0.16F, 0x0C2350, 0.34F, 0x1A4C8C, 0.52F, 0x3A86B8, 0.68F, 0x84C6D8, 0.84F, 0xDDF0EA, 1F, 0xFFFDF4);
    /** 雫: 影でも藍が残る */
    static final FxRamp SHIZUKU = FxRamp.stops(0F, 0x174A86, 0.30F, 0x4E9CC6, 0.60F, 0xB4E0EA, 0.82F, 0xF0FAF6, 1F, 0xFFFFFF);
    /** 濡れた地面の暗さ */
    static final FxRamp NURE = FxRamp.stops(0F, 0x04070D, 0.5F, 0x0B1524, 1F, 0x1C3048);
    static final FxRamp KIRI = FxRamp.stops(0F, 0x6F8794, 0.35F, 0x9DB2BC, 0.7F, 0xCBD8DC, 1F, 0xF4F8F6);

    private Mizu() {}

    /** 透ける胴。背景を曲げて映し、藍の縞が流れる。u が流れの向き */
    static FxStyle body(float u, float v, float su, float sv) {
        return FxStyle.tile("nami", "noise").uvA(u, v).scrollA(su, sv).uvB(u * 0.6F + 0.5F, v * 0.6F + 0.5F).scrollB(su * 1.4F, sv * 1.4F).warp(0.10F).ramp(AI).heat(1.05F).glow(0).bloom(0).refract().alpha(0.62F).lit(0.35F).edgeSoft(0.06F).soft(0.12F);
    }

    /** 縞だけの塗り。胴の上に重ねる薄い流れや、濃い帯に使う */
    static FxStyle lines(float u, float v, float su, float sv) {
        return FxStyle.tile("nami").uvA(u, v).scrollA(su, sv).ramp(AI).heat(1.1F).glow(0.03F).bloom(0).lit(0.30F).edgeSoft(0.04F).soft(0.08F);
    }

    /** 波頭の泡の爪。n = u 方向の繰り返し（1枚に爪が6本） */
    static FxStyle claws(float n, float flow) {
        return FxStyle.tile("tsume").uvA(n, 0.985F).scrollA(flow, 0).ramp(AI).glow(0.02F).bloom(0.05F).lit(0.25F).edgeSoft(0.03F).soft(0.05F);
    }

    /** 飛ぶ雫。向きへ伸びる */
    public static FxEmitter drops(FxContext c, float size) {
        return c.emit(FxStyle.spark()).ramp(SHIZUKU).glow(0.12F).bloom(0.05F).lit(0.25F).gravity(0.045F).drag(0.985F).life(14, 26).size(size * 0.55F, size * 1.25F).sizeCurve(Curve.of(0, 1, 0.7F, 0.9F, 1, 0.2F)).heat(0.98F).streak(0.45F).dieOnHit();
    }

    /** 丸く光る大粒 */
    public static FxEmitter beads(FxContext c, float size) {
        return c.emit("water_droplet").ramp(AI).glow(0.03F).bloom(0).lit(0.3F).gravity(0.045F).drag(0.985F).life(16, 30).size(size * 0.7F, size * 1.3F).sizeCurve(Curve.of(0, 0.7F, 0.15F, 1, 0.8F, 1, 1, 0.3F)).randomStart().dieOnHit();
    }

    /** 水煙。少なく、大きく、薄く */
    public static FxEmitter haze(FxContext c, float size) {
        return c.emit("smoke_steam").ramp(KIRI).matte().soft(0.8F).drag(0.88F).gravity(0.001F).life(18, 34).size(size * 0.7F, size * 1.2F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.5F)).alpha(0.42F, Curve.PUFF).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 1)).rotation(-60, 60);
    }

    /** 濡れ跡と、縁に残る光 */
    static void wet(FxContext c, Vec3 at, Vec3 normal, float size, int life) {
        c.decal(FxStyle.sprite("ink_blot").ramp(NURE).glow(0).bloom(0).lit(1).alpha(0.50F).frameAt(0.99F), at, normal, size, c.rand(0, 360), life);
        c.decal(FxStyle.sprite("ink_splash_" + (1 + c.random.nextInt(5))).ramp(NURE).glow(0).bloom(0).lit(1).alpha(0.42F).frameAt(0.7F), at, normal, size * 1.35F, c.rand(0, 360), life - 20);
    }

    /** 地面に広がる波紋 */
    public static void ripple(FxContext c, Vec3 at, float size, int delay, int life) {
        if (size < 1.6F) {
            FxStyle s = FxStyle.sprite("water_ripple").ramp(SHIZUKU).glow(0.05F).bloom(0).lit(0.4F).alpha(0.85F);
            c.draw(delay, life, (d, t, age) -> d.decal(s.frameAt(t), at, size, 0, 0.7F));
            return;
        }
        // 大きな輪は泡の爪で描く。地面の起伏に沿って走り、ちぎれて消える
        dev.kiso.ninkai.client.fx.FxGround g = dev.kiso.ninkai.client.fx.FxGround.around(c.level, at, size * 0.6F + 1);
        FxStyle s = claws(Math.max(2, Math.round(size * 1.1F)), 0.006F).lit(0.4F);
        c.draw(delay, life, (d, t, age) -> {
            float r = size * 0.52F * CoreCurve.out((age + 1.5F) / (life * 0.9F));
            d.groundRing(s.erode(CoreCurve.smooth((t - 0.15F) / 0.85F)), at, r * 0.92F - 0.04F, r + 0.16F + 0.05F * size * (1 - t), 0.05F, g);
        });
    }

    /**
     * 王冠のしぶき。面に当たった水が輪になって立ち上がり、縁が泡の爪にちぎれて雫になる。
     * @param n 面の向き
     */
    public static void crown(FxContext c, Vec3 at, Vec3 n, float size, float claws, boolean onWall) {
        crown(c, at, n, size, claws, onWall, true);
    }

    /** @param ato 濡れ跡を残すか。いくつも重なる所や、もう濡れている所では残さない */
    public static void crown(FxContext c, Vec3 at, Vec3 n, float size, float claws, boolean onWall, boolean ato) {
        float yaw = c.rand(0, 360), wob = c.rand(0, 6.28F);
        FxStyle wall = body(claws * 0.8F, 0.55F, 0.015F, -0.10F).alpha(0.70F).heat(1.12F), rim = claws(claws, 0.010F), rim2 = claws(Math.max(2, claws - 1), -0.014F).heat(0.84F);
        c.draw(19, (d, t, age) -> {
            float up = CoreCurve.out((age + 0.7F) / 4.5F), fall = CoreCurve.in((age - 5) / 13F), h = size * 1.30F * up * (1 - 0.80F * fall), r = size * (0.26F + 0.34F * CoreCurve.out(age / 9F)), er = CoreCurve.smooth((age - 7F) / 11F);
            for (int k = 1; k >= 0; k--) {
                float q = k == 0 ? 1 : 0.62F, tall = k == 0 ? 1 : 1.12F, spin = yaw + k * 40 + age * (k == 0 ? 1.4F : -2);
                int kk = k;
                // 高さの揃わない縁。どこも同じ高さだと桶に見える
                java.util.function.DoubleUnaryOperator peak = u -> 0.80 + 0.13 * Math.sin(u * 3 * Mth.TWO_PI + wob + kk) + 0.09 * Math.sin(u * 7 * Mth.TWO_PI - wob);
                d.at(at).standOn(n).rotY(spin).lathe(wall.erode(0.03F + 0.97F * er), 28, 5, (u, v, o) -> o.set(r * q * (0.86F + 0.42F * v * v), h * q * tall * 0.56F * v * (float) peak.applyAsDouble(u), 1, 0.62F + 0.85F * v * v));
                d.at(at).standOn(n).rotY(spin).lathe((kk == 0 ? rim : rim2).erode(0.01F + 0.99F * er), 36, 6, (u, v, o) -> {
                    float p = (float) peak.applyAsDouble(u), w = 0.16F + 0.84F * v;
                    o.set(r * q * (1.24F + 0.95F * w * w), h * q * tall * (0.47F * p + (0.72F * w - (0.22F + 0.35F * fall) * w * w) * p), 1, 1);
                });
            }
        });
        drops(c, 0.05F * size + 0.02F).at(at.add(n.scale(0.15 * size))).sphere(size * 0.3F).dir(n, 48).speed(0.14F * size + 0.06F, 0.30F * size + 0.10F).burst(Math.round(10 + 12 * size));
        beads(c, 0.05F * size + 0.02F).at(at.add(n.scale(0.2 * size))).sphere(size * 0.25F).dir(n, 34).speed(0.14F * size + 0.05F, 0.24F * size + 0.12F).after(1).burst(Math.round(5 + 5 * size));
        haze(c, size * 0.8F).at(at.add(n.scale(0.3 * size))).sphere(size * 0.3F).dir(n, 60).speed(0.02F, 0.07F * size + 0.02F).after(1).burst(3);
        if (ato) wet(c, at, n, size * (onWall ? 0.8F : 1.0F), 170);
        if (!onWall) {
            ripple(c, at, size * 1.5F, 1, 20);
            ripple(c, at, size * 1.1F, 6, 18);
        }
    }

    /** 骨の今の場所。取れなければ fallback */
    static Vec3 point(FxPose p, boolean ok, Vec3 fallback) {
        return ok && !p.view ? p.pos() : fallback;
    }

    /** 小さな丸い水滴のように震える半径の倍率。ax=軸方向 -1..1、an=周り */
    static float jelly(float ax, float an, float age, float seed, float power) {
        float p2 = 1.5F * ax * ax - 0.5F, side = 1 - ax * ax;
        return 1 + power * (0.90F * p2 * Mth.sin(age * 0.92F + seed) + 0.75F * side * Mth.cos(2 * an + seed) * Mth.sin(age * 0.67F + seed * 1.7F) + 0.45F * side * ax * Mth.cos(3 * an - age * 0.21F) * Mth.sin(age * 1.31F + seed * 2.3F));
    }

    /** 手前の窓の照り返し */
    static FxStyle glint() {
        return FxStyle.sprite("mizu_hikari").ramp(SHIZUKU).glow(0.35F).bloom(0.25F).soft(0).bias(0.4F);
    }

    /** 玉の照り返しを、カメラから見た左上に貼る */
    static void shine(FxDraw d, FxStyle s, Vec3 at, float r) {
        d.billboard(s, at, r * 1.02F, 0);
    }
}
