package dev.kiso.ninkai.client.jutsu.hiden.hiryuu;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.hiden.hiryuu.Hirin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 緋輪: 頭上の火の輪が、三重の波になって地を渡る */
final class HirinFx {
    private HirinFx() {}

    static void register() {
        FxRegistry.register("hiden/hirin/spin", c -> spin(c, Hirin.SWEEP + 3, 1F));
        FxRegistry.register("hiden/hirin/open", HirinFx::open);
    }

    /** 頭上で回る槍の、緋と金の筆の輪。三人称は穂先と石突から、一人称は目の上に */
    static void spin(FxContext c, int ticks, float k) {
        Entity e = c.entity();
        BrushTrail red = HiryuusouFx.hi(9), gold = HiryuusouFx.kin(7), red2 = HiryuusouFx.hi(6);
        c.draw(ticks + 10, (d, t, age) -> {
            Vec3 a = HiryuusouFx.spot(e, "tip"), b = HiryuusouFx.spot(e, "ishi");
            if (a != null && b != null && age < ticks) {
                Vec3 s = a.subtract(b).normalize();
                float w = CoreCurve.smooth(age / 4);
                if (!HiryuusouFx.eye(c)) {
                    red.add(d.time(), a.subtract(s.scale(0.3)), s, 0.52F * w * k);
                    gold.add(d.time(), a.subtract(s.scale(1.05)), s, 0.15F * w * k);
                    red2.add(d.time(), b, s, 0.20F * w * k);
                } else red.add(d.time(), a.subtract(s.scale(0.2)), s, 0.20F * w * k);
                d.light(a, 6, 0xFF7A30, 1.2F * w);
            } else {
                red.lift();
                gold.lift();
                red2.lift();
            }
            red.draw(d);
            gold.draw(d);
            red2.draw(d);
        });
    }

    private static void open(FxContext c) {
        Vec3 at = c.pos;
        boolean eye = HiryuusouFx.eye(c);
        FxScreen.shake(0.34F, 8, at, 24);
        for (int n = 0; n < Hirin.RINGS; n++) ring(c, at.add(0, 0.05, 0), Hirin.reach(n) + 0.4F, Hirin.SPREAD + 3, eye && n == 0 ? 0.55F : 1F, n * Hirin.GAP);
        Stage.shine(() -> at.add(0, 0.6, 0), 14, 0xFF7A30, 0.55F, 2, 12, 12);
        c.debris(at.add(0, 0.2, 0), new Vec3(0, 1, 0), 1.2F, 0.3F, 10, 0.10F);
        c.decal(FxStyle.brushRing(0.86F, 0.16F).brush(1, 0).ramp(FxRamp.stops(0F, 0x0A0506, 1F, 0x2A0C0C)).glow(0).bloom(0).alpha(0.75F), at, 7.6F, c.rand(0, 360), 130);
        c.emit("fire_ember").ramp(HiryuusouFx.HONO).glow(1).bloom(0.9F).at(at.add(0, 0.4, 0)).ring(3, 2.5F).upward(30).speed(0.05F, 0.18F).gravity(-0.003F).turbulence(0.012F, 0.6F).drag(0.95F).life(20, 46).size(0.05F, 0.16F).sizeCurve(Curve.SHRINK).rotation(0, 360).after(4).burst(26);
    }

    /** 炎の輪ひとつ。背丈の違う火の舌が並んで外へ走り、後ろへ寝て、焦げた赤になって千切れる */
    static void ring(FxContext c, Vec3 at, float reach, int ticks, float k, int delay) {
        int lap = Math.max(5, Math.round(reach * 0.9F)), n1 = Math.max(9, Math.round(reach * 2.6F / (0.6F + 0.4F * k)));
        FxStyle wall = flames(lap),
            hot = FxStyle.tile("fude", "noise").uvA(Math.round(reach), 0.5F).uvB(Math.round(reach * 2), 1).calm(0.2F).ramp(HiryuusouFx.KIN).glow(0.6F).bloom(0.9F).edge(0, 0.34F).edgeSoft(0.14F).soft(0.1F);
        FxGround ground = c.with(at, c.dir, 1).ground(reach + 1.5F);
        float turn = c.rand(0, 1);
        c.draw(delay, ticks, (d, t, age) -> {
            float u = CoreCurve.clamp((age + 0.6F) / ticks), r = reach * (float) Math.sqrt(u), gone = CoreCurve.smooth((u - 0.45F) / 0.55F), h = (1.25F + 1.35F * Mth.sin(u * Mth.PI) * k) * (1 - 0.45F * gone) * k;
            // 舌の1本ずつが背丈の違う炎の壁。先ほど赤く、後ろへ寝て、ちぎれる
            for (int w = 1; w >= 0; w--) wall(d, wall.heat((w == 0 ? 1.55F : 1.2F) - 0.95F * gone), at, ground, Math.max(0.05F, r - w * (0.5F + 0.9F * u)), h * (w == 0 ? 1 : 0.66F), n1, gone, age, turn * 9 + w * 2.3F, 0.42F);
            d.groundRing(hot.heat(1.35F - 0.9F * gone).erode(gone), at, r - 0.12F, r + 0.30F, 0.06F, ground);
            for (int i = 0; i < 3; i++) d.light(at.add(Math.cos(i * 2.1 + turn * 6) * r, 0.6, Math.sin(i * 2.1 + turn * 6) * r), 5, 0xFF6A28, 1.5F * (1 - gone));
        });
        // 縁から千切れる火の舌
        c.emit("fire_tongue").ramp(HiryuusouFx.HONO).glow(0.4F).bloom(0.7F).at(at.add(0, 0.35, 0)).ring(reach * 0.55F, 0.6F).outward().speed(reach * 0.018F, reach * 0.05F).lift(0.02F).drag(0.91F).life(7, 14).size(0.25F * k, 0.6F * k).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.5F)).rotation(-25, 25).after(delay + 2).burst(Math.round(reach * 2.2F));
        c.emit(FxStyle.spark()).ramp(HiryuusouFx.HONO).glow(1).bloom(1).at(at.add(0, 0.3, 0)).ring(reach * 0.4F, 0.5F).outward().speed(reach * 0.03F, reach * 0.09F).lift(0.05F).gravity(0.014F).drag(0.92F).life(9, 20).size(0.03F, 0.08F).streak(1.8F).core().after(delay + 1).burst(Math.round(reach * 2));
    }

    private static FxStyle flames(int lap) {
        return FxStyle.tile("flame", "noise").uvA(lap, 0.55F).scrollA(0.01F, 0.07F).uvB(lap * 2, 0.8F).scrollB(-0.02F, 0.11F).warp(0.30F).calm(0.22F).ramp(HiryuusouFx.HONO).glow(0.18F).bloom(0.55F).edge(0, 0).edgeSoft(0.10F).soft(0.2F);
    }

    /** 背丈の違う火の舌が n1 本並ぶ、円い壁。lean=後ろ(内)へ寝る量 */
    private static void wall(FxDraw d, FxStyle s, Vec3 at, FxGround ground, float base, float tall, int n1, float gone, float age, float ph, float lean) {
        int n2 = n1 * 2 - 3;
        d.at(at).lathe(s, Math.min(216, n1 * 8), 5, (a, v, o) -> {
            float an = a * Mth.TWO_PI, big = 1 - Math.abs(Mth.sin(a * n1 * Mth.PI + ph + 0.10F * age + 0.5F * Mth.sin(an * 3 + ph))), fine = 1 - Math.abs(Mth.sin(a * n2 * Mth.PI - ph * 1.7F - 0.16F * age));
            float size = 0.55F + 0.45F * Mth.sin(an * 5 + ph * 1.3F) * Mth.sin(an * 2 - ph), y = tall * (0.20F + 0.80F * Math.max(big * big * size, 0.45F * fine * fine)), rr = base + 0.10F * v - lean * y * v * v;
            o.set(rr, (float) (ground.height(at.x + Mth.sin(an) * rr, at.z + Mth.cos(an) * rr) - at.y) - 0.05F + y * v, 1, 1.25F - 0.85F * v);
            o.erode = Mth.clamp(0.04F + 0.62F * v * v + 0.96F * gone * (0.6F + 0.4F * v), 0, 1);
            o.du = 0.02F * v;
        });
    }

    /** 焼け跡の縁で低く燃え続ける輪。ところどころ途切れながら、内へ縮んで消える */
    static void smolder(FxContext c, Vec3 at, float r, int delay, int ticks) {
        int n = Math.max(12, Math.round(r * 2.2F));
        FxStyle s = flames(Math.max(5, Math.round(r * 0.9F)));
        FxGround ground = c.with(at, c.dir, 1).ground(r + 1.5F);
        float ph = c.rand(0, 9);
        c.draw(delay, ticks, (d, t, age) -> {
            float in = CoreCurve.smooth(age / 8), gone = 0.16F + 0.84F * CoreCurve.smooth((t - 0.35F) / 0.65F);
            wall(d, s.heat(1.35F - 0.65F * t), at, ground, r * (1 - 0.10F * t), 1.5F * in * (1 - 0.5F * t), n, gone, age, ph, 0.12F);
            for (int i = 0; i < 3; i++) d.light(at.add(Math.cos(i * 2.1 + ph) * r, 0.8, Math.sin(i * 2.1 + ph) * r), 7, 0xFF6A28, 1.4F * (1 - t) * (0.85F + 0.15F * Mth.sin(age * 1.7F + i)));
        });
    }
}
