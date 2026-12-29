package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 氷遁に共通の氷の肌。本物の氷は水色の硝子ではなく、厚みに沈む青緑・乳白の罅・閉じ込められた泡・白く硬い縁でできている。 */
final class Koori {
    /** 厚い氷: 底は黒に近い青緑、中ほどは澄んだ浅葱、罅と縁は乳白 */
    static final FxRamp ATSUI = FxRamp.stops(0F, 0x04161F, 0.16F, 0x0A3344, 0.32F, 0x185E70, 0.46F, 0x3E97A6, 0.60F, 0x8CCAD4, 0.75F, 0xD2EEF1, 0.90F, 0xF8FEFF, 1F, 0xFFFFFF);
    /** 薄い氷・硝子の欠片: 影は藍、照りは白 */
    static final FxRamp USUI = FxRamp.stops(0F, 0x123048, 0.22F, 0x2B6484, 0.42F, 0x6FB2CB, 0.62F, 0xBCE3EE, 0.82F, 0xF2FCFF, 1F, 0xFFFFFF);
    /** 霜と結晶: 銀 */
    static final FxRamp SHIMO = FxRamp.stops(0F, 0x4A7698, 0.30F, 0x8FBAD4, 0.55F, 0xCFE6F2, 0.78F, 0xF4FBFF, 1F, 0xFFFFFF);
    /** 雪: 影は青く沈む */
    static final FxRamp YUKI = FxRamp.stops(0F, 0x35506E, 0.30F, 0x6D8CAB, 0.52F, 0xA9C2D8, 0.72F, 0xDCE9F3, 0.88F, 0xF8FCFF, 1F, 0xFFFFFF);
    /** 雪煙 */
    static final FxRamp KEMURI = FxRamp.stops(0F, 0x5B7894, 0.30F, 0x92AEC6, 0.60F, 0xCBDCE9, 1F, 0xF9FCFF);

    /** 氷の縁に出る淡い虹 */
    static final FxRamp NIJI = FxRamp.stops(0F, 0xFF7F9E, 0.18F, 0xFFC27A, 0.34F, 0xF4FF9A, 0.50F, 0x86FFC8, 0.66F, 0x7CD0FF, 0.82F, 0xB09AFF, 1F, 0xFFB4F0);

    private Koori() {}

    static FxStyle niji() {
        return FxStyle.glow().ramp(NIJI).heat(1).glow(0.8F).bloom(0.5F).lit(0).soft(0).bias(0.01F);
    }

    static float hash(int i) {
        int h = i * 374761393;
        h = (h ^ h >>> 13) * 1274126177;
        return (h >>> 8 & 0xFFFF) / 65535F;
    }

    /** 透ける厚い氷。1 ブロックを 1/4 枚で敷く型（{@link Kata#sheet}）に使う */
    static FxStyle hada() {
        return FxStyle.tile("koori", "noise").uvB(0.31F, 0.27F).calm(0.10F).ramp(ATSUI).heat(1.25F).glow(0.04F).bloom(0.22F).lit(0).soft(0.04F).edgeSoft(0.10F).alpha(0.74F).refract().solid(true);
    }

    /** 背景を曲げない薄い氷。中にある術の物（椿・灯り）を見せたい時に */
    static FxStyle usu() {
        return FxStyle.tile("koori", "noise").uvB(0.31F, 0.27F).ramp(USUI).heat(1.3F).glow(0.06F).bloom(0.25F).lit(0).soft(0.04F).edgeSoft(0.10F).alpha(0.42F).fresnel(0.55F, 0.35F);
    }

    static FxStyle rikka(int i) {
        return FxStyle.sprite("rikka_" + (Math.floorMod(i, 5) + 1)).ramp(SHIMO).heat(1.1F).glow(0.12F).bloom(0.35F).lit(0).soft(0.05F);
    }

    static FxStyle shimo(int i) {
        return FxStyle.sprite("shimo_" + (Math.floorMod(i, 3) + 1)).ramp(SHIMO).heat(1.05F).glow(0.10F).lit(0.35F);
    }

    /** 地を割るように育つ霜の羽。grow tick で開き、life tick で縁から欠けて消える */
    static void hana(FxContext c, Vec3 at, float size, int delay, int grow, int life) {
        FxStyle s = shimo(c.random.nextInt(3));
        float yaw = c.rand(0, 360), h = c.rand(0.64F, 0.86F);
        c.draw(delay, grow + life, (d, t, age) -> d.decal(s.heat(h).erode(1 - smoothOut(age / grow)).alpha(1 - Mth.clamp((age - grow - life + 14) / 14, 0, 1)), at, size, yaw, 1.4F));
    }

    static float smoothOut(float t) {
        t = Mth.clamp(t, 0, 1);
        return 1 - (1 - t) * (1 - t);
    }

    /** 氷が割れる粒: 細かな破片・粉雪・きらめき。size=広がり(ブロック) */
    static void kona(FxContext c, Vec3 at, Vec3 dir, float size, int n) {
        c.emit("ice_shard").ramp(USUI).glow(0.35F).bloom(0.4F).at(at).sphere(size * 0.3F).dir(dir, 70).speed(0.08F * size, 0.26F * size).gravity(0.035F).drag(0.95F).bounce(0.25F).life(16, 34).size(0.05F, 0.14F).spin(-20, 20).rotation(0, 360).pickFrame().burst(n);
        c.emit("smoke_poof").ramp(KEMURI).matte().glow(0).soft(1).at(at).sphere(size * 0.35F).outward().speed(0.03F * size, 0.09F * size).lift(0.01F).drag(0.88F).life(14, 26).size(size * 0.28F, size * 0.55F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).heat(Curve.of(0, 1.2F, 1, 0.8F)).erode(Curve.of(0, 0.05F, 0.4F, 0.3F, 1, 1)).rotation(0, 360).burst(Math.max(3, n / 3));
        c.emit(FxStyle.flare()).ramp(SHIMO).glow(1).bloom(1).at(at).sphere(size * 0.5F).outward().speed(0.04F * size, 0.16F * size).gravity(0.008F).drag(0.92F).life(10, 26).size(0.05F, 0.13F).alpha(Curve.BELL).burst(n / 2);
    }

    /** 白い息 */
    static void iki(FxContext c, Vec3 mouth, Vec3 f, float size) {
        c.emit("mist_loop").ramp(KEMURI).matte().glow(0).soft(0.4F).at(mouth).dir(f, 14).speed(0.025F, 0.055F).lift(0.006F).drag(0.93F).life(18, 30).size(size * 0.5F, size).sizeCurve(Curve.of(0, 0.25F, 0.4F, 0.9F, 1, 1.5F)).alpha(0.55F, Curve.of(0, 0, 0.15F, 1, 1, 0)).rotation(0, 360).randomStart().burst(4);
    }

    /** 地に近い所の雪煙の輪 */
    static void yukikemuri(FxContext c, Vec3 at, float r, int n, float speed) {
        yukikemuri(c, at, r, n, speed, 1);
    }

    /** lit=まわりの明るさを受ける割合。絵の世界の中では 0 にして、白いまま見せる */
    static void yukikemuri(FxContext c, Vec3 at, float r, int n, float speed, float lit) {
        c.emit("smoke_billow").ramp(KEMURI).matte().glow(0).lit(lit).soft(1.4F).at(at.add(0, 0.25, 0)).ring(r, 0.5F).outward().speed(speed * 0.5F, speed).lift(0.012F).drag(0.88F).life(18, 34).size(r * 0.22F + 0.25F, r * 0.38F + 0.45F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.45F)).heat(Curve.of(0, 1.15F, 1, 0.85F)).alpha(0.8F, Curve.of(0, 0.9F, 0.6F, 0.8F, 1, 0)).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-40, 40).burst(n);
    }

    static FxDraw facets(FxDraw d, FxStyle s, Kata k, Vec3 sun, float gain) {
        return d.facets(s, k.v, k.n, (float) sun.x, (float) sun.y, (float) sun.z, gain);
    }
}
