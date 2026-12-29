package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 名無の舞台の素材: 星の光・夜の水・雫・刃の跡 */
final class Mizu {
    static final Vec3 UP = new Vec3(0, 1, 0);
    /** 星の光。夜の藍から白へ */
    static final FxRamp HOSHI = FxRamp.stops(0F, 0x0A1238, 0.28F, 0x2C4CB4, 0.55F, 0x8FB2FF, 0.80F, 0xE6EFFF, 1F, 0xFFFFFF);
    /** 星を溶かした水 */
    static final FxRamp MIZU = FxRamp.stops(0F, 0x040A20, 0.30F, 0x12285E, 0.58F, 0x4C78C8, 0.82F, 0xBAD4FF, 1F, 0xFFFFFF);
    static final FxRamp KURO = FxRamp.stops(0F, 0x010104, 0.5F, 0x04060F, 0.85F, 0x10152A, 1F, 0x2C3658);
    static final FxRamp SHU = FxRamp.stops(0F, 0x3A0614, 0.35F, 0xB01E3A, 0.65F, 0xFF5C6E, 0.88F, 0xFFC4C4, 1F, 0xFFFFFF);
    static final FxRamp SHIRO = FxRamp.stops(0F, 0x707A92, 0.45F, 0xC4CCDC, 0.8F, 0xF4F6FA, 1F, 0xFFFFFF);
    /** 七つの習い（{@code Narai} の順）と、六人の夜叉（北斗の順）は同じ色を分け合う */
    static final int[] IRO = Hoshizora.IRO;
    static final FxRamp[] NANA = new FxRamp[7];

    static {
        for (int i = 0; i < 7; i++) NANA[i] = iro(IRO[i]);
    }

    private Mizu() {}

    static FxRamp iro(int c) {
        return FxRamp.stops(0F, FxRamp.mix(0x060A1C, c, 0.25F), 0.4F, FxRamp.mix(0x1C2A5C, c, 0.6F), 0.7F, c, 0.9F, FxRamp.mix(c, 0xFFFFFF, 0.7F), 1F, 0xFFFFFF);
    }

    static FxRamp narai(int i) {
        return i < 0 || i > 6 ? HOSHI : NANA[i];
    }

    static int rgb(int i) {
        return i < 0 || i > 6 ? 0xCFDCFF : IRO[i];
    }

    // ------------------------------------------------------------ 道具

    static FxContext of(Entity e, Vec3 at, Vec3 dir) {
        return new FxContext(new FxPayload(NkId.of("yasha"), at, dir, at, 1, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }

    static void sound(FxContext c, Vec3 at, String id, float volume, float pitch) {
        NkSounds.play(c.level, at, "yasha.nana." + id, volume, pitch);
    }

    static float hash(int i) {
        return Mth.frac(Mth.sin(i * 12.9898F + 4.1F) * 43758.547F);
    }

    static float u(float t) {
        return CoreCurve.clamp(t);
    }

    static float sm(float t) {
        return CoreCurve.smooth(CoreCurve.clamp(t));
    }

    static float out(float t) {
        return CoreCurve.out(CoreCurve.clamp(t));
    }

    /** 水の面の、すぐ上の点。水が無ければ、その足元 */
    static Vec3 men(Vec3 p) {
        return new Vec3(p.x, Suikyou.aru() ? Suikyou.men() + 0.03 : p.y + 0.04, p.z);
    }

    /** 骨の場所。描かれていなければ胸の前 */
    static Vec3 hone(Entity e, String bone, float partial) {
        FxPose p = new FxPose();
        return FxAnchor.bone(e, bone).resolve(partial, p) && !p.view ? p.pos() : e.getPosition(partial).add(0, e.getBbHeight() * 0.7, 0);
    }

    /** 忍刀の、握りから先への向きと、その先 */
    static Vec3 kissaki(Entity e, float partial) {
        FxPose p = new FxPose();
        if (!FxAnchor.bone(e, "item_r").resolve(partial, p) || p.view) return e.getPosition(partial).add(0, e.getBbHeight() * 0.7, 0);
        return p.pos().add(p.forward().scale(1.05));
    }

    static Vec3 migi(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    // ------------------------------------------------------------ 塗り

    /** 光の帯 */
    static FxStyle obi(FxRamp r, float alpha) {
        return FxStyle.strip().ramp(r).glow(0.95F).bloom(0.6F).edge(0, 0.42F).alpha(alpha).soft(0);
    }

    /** 毛筋の通った刃の跡 */
    static FxStyle ha(FxRamp r) {
        return FxStyle.tile("fude", "noise").ramp(r).glow(0.95F).bloom(0.7F).uvA(2, 1).uvB(3, 1).calm(0.35F).edge(0.05F, 0.30F).edgeSoft(0.12F).soft(0);
    }

    /** 夜の水。暗く透けて、縁と筋だけが星の白に光る */
    private static final FxRamp MAKU = FxRamp.stops(0F, 0x040A22, 0.40F, 0x10265E, 0.66F, 0x2F5CB4, 0.84F, 0x8CB8F4, 0.95F, 0xE4F0FF, 1F, 0xFFFFFF);

    /** 立ち上がる水の幕 */
    static FxStyle maku(FxRamp r, float erode, float alpha) {
        return FxStyle.tile("flow", "water").ramp(r == HOSHI ? MAKU : r).heat(r == HOSHI ? 1 : 0.86F).glow(0.42F).bloom(0.18F).lit(0.35F).uvA(3, 1.2F).uvB(2, 1.4F).scrollA(0.004F, -0.05F).scrollB(-0.003F, -0.03F).edge(0.04F, 0.16F).edgeSoft(0.45F).erode(erode).alpha(alpha * 0.92F).soft(0.1F);
    }

    /** 縦に垂れる、光の糸の幕。l=横の長さ */
    static FxStyle itomaku(FxRamp r, float l, float gone, float alpha) {
        return FxStyle.tile("hikarimaku", "noise").ramp(r).heat(1.15F).glow(0.95F).bloom(0.45F).uvA(Math.max(1, l * 0.34F), 0.8F).uvB(l * 0.3F, 0.6F).scrollA(0.0016F, -0.03F).edge(0, 0.42F).edgeSoft(0.5F).erode(0.04F + 0.94F * gone).alpha(alpha).soft(0);
    }

    /** 星を縫い込んだ、夜の布 */
    static FxStyle yozora(float u, float v, float gone, float alpha) {
        return FxStyle.tile("yozora").ramp(YORU).heat(1.08F).glow(0.40F).bloom(0.30F).lit(0.25F).uvA(u, v).edge(0.01F, 0.05F).erode(gone).alpha(alpha).soft(0);
    }

    /** 夜の衣の色 */
    static final FxRamp YORU = FxRamp.stops(0F, 0x01030E, 0.30F, 0x060F34, 0.46F, 0x16296E, 0.60F, 0x5C78D0, 0.80F, 0xD6E2FF, 1F, 0xFFFFFF);

    /** 狙いの朱。むらを均した、静かな塗り */
    static FxStyle shuji(float alpha) {
        return FxStyle.tile("noise").ramp(SHU).calm(0.82F).glow(0.7F).bloom(0.08F).uvA(6, 1).uvB(3, 1).alpha(alpha).edge(0, 0.015F).soft(0);
    }

    static FxStyle ten(FxRamp r, float alpha) {
        return FxStyle.glow().ramp(r).heat(1.2F).glow(1).bloom(0.6F).alpha(alpha).soft(0);
    }

    static FxStyle hoshi(FxRamp r, float alpha) {
        return FxStyle.flare().ramp(r).heat(1.5F).glow(1).bloom(1).alpha(alpha).soft(0);
    }

    /** 水に寝かせた輪 */
    static void wa(FxDraw d, Vec3 at, float r, float w, FxStyle s) {
        float uchi = Math.max(0, r - w), soto = r + w;
        d.at(at).lathe(s, Mth.clamp(Math.round(20 + r * 9), 24, 120), 1, (u, v, o) -> o.set(Mth.lerp(v, uchi, soto), 0, 1, 1));
    }

    /** 水に寝かせた、まっすぐな帯 */
    static void kawa(FxDraw d, Vec3 a, Vec3 b, float w, FxStyle s) {
        Vec3 f = b.subtract(a);
        double l = f.length();
        if (l > 0.05) d.at(a.add(f.scale(0.5))).face(f.scale(1 / l)).floor(s, w, (float) l / 2);
    }

    /** 三日月の弧。o を芯に、right と up の張る面で from から to（度）まで。中が厚く、両の端が細い */
    static void mikazuki(FxDraw d, FxStyle s, Vec3 o, Vec3 right, Vec3 up, float r, float w, float from, float to) {
        FxPath p = new FxPath();
        int n = Math.max(10, Math.round(Math.abs(to - from) / 7 * Mth.clamp(r / 4, 1, 3)));
        for (int i = 0; i <= n; i++) {
            float q = i / (float) n, a = Mth.lerp(q, from, to) * Mth.DEG_TO_RAD, k = (float) Math.pow(Mth.sin(q * Mth.PI), 0.7);
            Vec3 v = o.add(right.scale(Mth.cos(a) * r)).add(up.scale(Mth.sin(a) * r));
            p.add(v.x, v.y, v.z, w * k, Math.min(1, k * 2.4F));
        }
        d.ribbon(s, p);
    }

    // ------------------------------------------------------------ 粒

    /** 星の粒 */
    static FxEmitter tsubu(FxContext c, FxRamp ramp, Vec3 at, float r, float slow, float fast) {
        return c.emit(FxStyle.spark().ramp(ramp)).glow(1).bloom(0.7F).at(at).sphere(r).outward().speed(slow, fast).drag(0.91F).turbulence(0.006F, 0.5F).life(12, 30).size(0.014F, 0.046F).streak(1.4F);
    }

    /** 光を含んだ雫。落ちて輪になる */
    static FxEmitter shizuku(FxContext c, Vec3 at, float r, Vec3 dir, float spread, float slow, float fast) {
        return c.emit("water_droplet").ramp(HOSHI).glow(0.55F).bloom(0.2F).at(at).sphere(r).dir(dir, spread).speed(slow, fast).gravity(0.036F).drag(0.985F).life(16, 40).size(0.026F, 0.085F).streak(1.2F).pickFrame();
    }

    /** 水しぶき。王冠・霧・雫・輪 */
    static void shibuki(FxContext c, Vec3 at, float k) {
        Vec3 g = men(at);
        Suikyou.wa(g, 0.5F + 0.6F * k);
        float from = c.rand(0, 360);
        c.draw(9 + Math.round(4 * k), (d, t, a) -> {
            float q = out(t), r = (0.25F + 0.75F * q) * k;
            d.at(g.add(0, -0.04, 0)).rotY(from).wave(maku(HOSHI, 0.18F + 0.80F * t * t, 0.9F * (1 - t * t)).uvA(5, 1), r, 0.12F * k + 0.3F * k * t, 0.95F * k * Mth.sin(Math.min(1, t * 1.15F) * Mth.PI * 0.86F));
        });
        c.emit("water_spray").ramp(MIZU).glow(0.35F).lit(0.5F).at(g).ring(0.35F * k, 0.6F).upward(18).speed(0.06F * k, 0.20F * k).gravity(0.022F).drag(0.95F).life(12, 24).size(0.25F * k, 0.75F * k).alpha(0.6F, Curve.HOLD_FADE).playSpeed().burst(Math.round(5 * k));
        shizuku(c, g.add(0, 0.05, 0), 0.3F * k, UP, 38, 0.10F * k, 0.34F * k).burst(Math.round(12 * k));
    }

    /** 火花の代わりに、刃から散る星 */
    static void hibana(FxContext c, FxRamp r, Vec3 at, Vec3 dir, float power, int n) {
        c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.9F).at(at).sphere(0.08F).dir(dir, 65).speed(0.12F * power, 0.50F * power).gravity(0.018F).drag(0.92F).life(8, 20).size(0.012F, 0.034F).streak(2.4F).burst(n);
    }

    // ------------------------------------------------------------ 刃

    /** まっすぐ駆け抜けた太刀筋。a から b へ、腰の高さ。水の中にも同じ筋が走る */
    static void suji(FxContext c, FxRamp r, int rgb, Vec3 a0, Vec3 b0, float takasa, float w, int life) {
        Vec3 a = a0.add(0, takasa, 0), b = b0.add(0, takasa, 0), f = b.subtract(a).normalize();
        c.draw(life, (d, t, g) -> {
            float go = out(g / 2.5F), gone = u((g - 3) / (life - 3));
            Vec3 p = a.lerp(b, go), k = a.lerp(b, gone * 0.75);
            d.beam(ha(r).uvA(Math.max(1, (float) a.distanceTo(b) * 0.25F), 1).heat(1.25F).erode(0.05F + 0.92F * gone).edge(0.12F, 0.34F), k, p, w * (1 - 0.55F * gone));
            d.beam(obi(r, (1 - gone) * (1 - gone)).heat(1.6F).edge(0.3F, 0.45F), k, p.add(f.scale(0.3)), w * 0.22F);
            if (g < 5) d.billboard(hoshi(r, 1 - g / 5F), p, 1.1F * (1 - 0.12F * g), 0);
        });
        Hikari.oku(life, (h, g, t) -> h.suji(a.lerp(b, 0.75 * u((g - 3) / (life - 3))), a.lerp(b, out(g / 2.5F)), w * 0.9F * (1 - t), rgb, 1 - t * t));
        c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.7F).at(a).line(b, 0.12F).dir(f, 40).speed(0.02F, 0.14F).drag(0.9F).gravity(0.003F).life(10, 26).size(0.012F, 0.034F).streak(1.6F).burst(Math.round((float) a.distanceTo(b) * 3));
        // 走った跡の水が、二筋に割れて立つ
        Vec3 g0 = men(a0), g1 = men(b0);
        for (int s = -1; s <= 1; s += 2) {
            int q = s;
            Vec3 m = migi(f).scale(s);
            c.draw(12, (d, t, g) -> {
                FxPath p = new FxPath();
                float go = out(g / 3), h = 0.62F * Mth.sin(u(t * 1.2F) * Mth.PI) * (1 - 0.3F * t);
                int n = 10;
                for (int i = 0; i <= n; i++) {
                    float v = i / (float) n * go;
                    Vec3 z = g0.lerp(g1, v).add(m.scale(0.12 + 0.8 * t * (1 - 0.5 * v)));
                    p.add(z.x, z.y + h * 0.5, z.z, h * (0.4F + 0.6F * v), 1);
                }
                d.ribbon(maku(HOSHI, 0.25F + 0.72F * t, 0.85F * (1 - t)).uvA(4, 1).lit(0.2F), p);
            });
        }
        for (int i = 0; i < 5; i++) Suikyou.wa(a0.lerp(b0, i / 4.0), 0.34F);
    }
}
