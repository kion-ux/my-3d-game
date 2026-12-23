package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・静電の見た目。
 * 題: 線香花火の松葉。指先で弾けた静電気が、触れた所で松葉の火花を咲かせ、最後に火の玉がぽとりと落ちる。
 * 流れ: 指先のはぜ 2tick → 髪ほどの稲妻 5tick → 松葉が次々に開く 12tick → 青白から橙へ冷め、玉が落ちて弾ける 20tick。
 * 見せ場: 相手の胸に咲いた青白い松葉と、指先からの糸のような一筋。一人称では右下の指先から的の胸へ届く。
 */
final class SeidenFx {
    /** 静電の色: 藍 → 空色 → 青白 */
    private static final FxRamp ICE = FxRamp.stops(0F, 0x0C1A52, 0.22F, 0x1F56C8, 0.42F, 0x4FA8FF, 0.62F, 0xA9E2FF, 0.82F, 0xEFFBFF, 1F, 0xFFFFFF);
    /** 冷めた松葉の色: 焦げ茶 → 橙 → 淡い黄 */
    private static final FxRamp EMBER = FxRamp.stops(0F, 0x3A0E06, 0.25F, 0xB8420E, 0.5F, 0xFF9A2E, 0.75F, 0xFFD988, 1F, 0xFFFBEA);
    private static final int SPARK = 2;

    private SeidenFx() {}

    static void register() {
        FxRegistry.register("raiton/seiden/zap", SeidenFx::zap);
    }

    /** pos=触れた点 entity=術者 target=相手 scale=勢い params=[濡れ] */
    private static void zap(FxContext c) {
        Entity e = c.entity(), t = c.targetEntity();
        boolean fp = e != null && FxAnchor.firstPerson(e), wet = c.param(0, 0) > 0.5F;
        float s = c.scale;
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        Vec3 off = t == null ? Vec3.ZERO : c.pos.subtract(t.position());
        int seed = c.raw.seed();
        FxStyle hair = RaiBolt.paint(ICE).front(), core = RaiBolt.light(ICE).front();
        FxStyle tipGlow = FxStyle.glow().ramp(ICE).heat(0.9F).bloom(0.8F).soft(0).front();
        // 指先のはぜ
        c.draw(6, (d, u, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            Vec3 h = RaiBolt.world(p);
            float k = fp ? 0.30F : 1F;
            d.billboard(tipGlow.alpha(0.9F * (1 - u)), h, 0.34F * k, 0);
            for (int i = 0; i < 5; i++) {
                int q = seed + i * 41 + (int) age * 7;
                Vec3 out = new Vec3(RaiBolt.swing(q), RaiBolt.swing(q + 1), RaiBolt.swing(q + 2)).normalize().scale((0.22 + 0.26 * RaiBolt.hash(q + 3)) * k);
                RaiBolt.line(d, hair, RaiBolt.kink(h, h.add(out), 4, 0.05 * k, q), 0.022F * k, 0.004F, 0, 1);
            }
            d.light(h, 4, 0x9CD8FF, 1.2F * (1 - u));
        });
        // 指先から相手へ、髪ほどの稲妻。1tickごとに打ち直し、途中で一度切れる
        c.draw(SPARK, 6, (d, u, age) -> {
            int beat = (int) age;
            if (beat == 2 || beat == 4 || !hand.resolve(d.partial(), p)) return;
            Vec3 a = RaiBolt.world(p), b = at(c, t, off, d.partial());
            float w = 0.040F * s * (beat == 0 ? 1.35F : beat == 5 ? 0.5F : 0.9F);
            Vec3[] line = RaiBolt.kink(a, b, Mth.clamp((int) (a.distanceTo(b) * 4), 6, 20), 0.15, seed + beat * 97);
            RaiBolt.line(d, hair, line, fp ? w * 0.22F : w * 0.8F, w * 1.2F, 0, Math.min(1, 0.5F + age));
            RaiBolt.line(d, core, line, fp ? w * 0.08F : w * 0.3F, w * 0.4F, 0, 1);
            RaiBolt.forks(d, hair, line, 3, 0.5 * s, 0.07, w * 0.55F, seed + beat * 13);
        });
        c.after(SPARK, () -> bloom(c, t, off, s, wet));
    }

    private static Vec3 at(FxContext c, Entity t, Vec3 off, float partial) {
        return t == null || t.isRemoved() ? c.pos : t.getPosition(partial).add(off);
    }

    /** 触れた所に咲く松葉 */
    private static void bloom(FxContext c, Entity t, Vec3 off, float s, boolean wet) {
        Entity e = c.entity();
        int seed = c.raw.seed(), n = wet ? 34 : 24;
        Vec3 here = at(c, t, off, 1), back = e == null ? c.dir.scale(-1) : e.getEyePosition().subtract(here).normalize();
        FxStyle cold = RaiBolt.paint(ICE).heat(1.7F), warm = RaiBolt.paint(EMBER).heat(1.6F);
        FxStyle bead = FxStyle.disc().ramp(EMBER).glow(0.4F).heat(1.25F).bloom(1).soft(0).bias(0.35F), halo = FxStyle.glow().ramp(ICE).heat(0.9F).bloom(0.6F).soft(0);
        FxStyle star = FxStyle.flare().ramp(ICE).heat(1.3F).bloom(1).soft(0).bias(0.4F);
        c.draw(22, (d, u, age) -> {
            Vec3 o = at(c, t, off, d.partial());
            if (age < 4) {
                d.billboard(star, o, s * 0.95F * (1 - age / 4F), 45);
                d.billboard(star, o, s * 1.35F * (1 - age / 4F), 0);
            }
            d.billboard(halo.alpha(0.55F * (1 - u)), o, s * (0.75F - 0.3F * u), 0);
            float drop = CoreCurve.smooth((age - 17) / 4F);
            d.billboard(bead, o, s * (0.085F + 0.022F * Mth.sin(age * 2.6F)) * (1 - 0.4F * drop), 0);
            for (int i = 0; i < n; i++) {
                boolean first = i < n / 2;
                float birth = first ? RaiBolt.hash(seed + i) * 0.8F : 1.5F + RaiBolt.hash(seed + i * 3) * 14F, k = RaiBolt.life(age, birth, first ? 5.5F : 3.6F + 2 * RaiBolt.hash(seed + i * 5));
                if (k <= 0 || k >= 1) continue;
                Vec3 dir = new Vec3(RaiBolt.swing(seed + i * 7), RaiBolt.swing(seed + i * 11), RaiBolt.swing(seed + i * 13)).normalize().add(back.scale(0.55)).add(0, 0.18, 0).normalize();
                pine(d, first || age < 8 ? cold : warm, o, dir, s * (first ? 0.62F + 0.55F * RaiBolt.hash(seed + i * 17) : 0.34F + 0.42F * RaiBolt.hash(seed + i * 17)), k, s * (first ? 0.030F : 0.022F), seed + i * 19);
            }
            d.light(o, 5 + 2 * s, age < 8 ? 0x9CD8FF : 0xFFB060, (age < 2 ? 2.6F : 1.3F * (1 - u)) * (0.8F + 0.2F * Mth.sin(age * 4)));
        });
        // 冷めた火の玉がぽとりと落ち、地面で小さく弾ける
        c.after(19, () -> {
            Vec3 o = at(c, t, off, 1);
            c.emit(FxStyle.disc()).ramp(EMBER).glow(0.4F).bloom(1).at(o).speed(0, 0.01F).gravity(0.035F).life(26, 30).size(0.06F * s).heat(Curve.of(0, 1.25F, 1, 0.7F)).dieOnHit().core()
                .onHit(c.emit(FxStyle.spark()).ramp(EMBER).glow(1).bloom(1).upward(70).speed(0.06F, 0.16F).gravity(0.02F).drag(0.92F).life(6, 12).size(0.02F, 0.035F).sizeCurve(Curve.SHRINK).streak(1.2F), 7).burst(1);
        });
        // 弾けた細かな火の粉
        c.emit(FxStyle.spark()).ramp(ICE).glow(1).bloom(1).at(here).sphere(0.05F).dir(back.add(0, 0.4, 0), 80).speed(0.12F, 0.42F * s).gravity(0.022F).drag(0.92F).bounce(0.4F).life(8, 18).size(0.018F, 0.036F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(wet ? 20 : 12);
        if (t != null) {
            // 一瞬、全身が青白く透けて毛が逆立つ
            c.ghost(t, FxContext.ghostStyle(ICE, 0.5F).heat(1.5F).bloom(0.5F).fresnel(0.8F, 0.35F), 5);
            c.emit(FxStyle.spark()).ramp(ICE).glow(0.9F).bloom(0.6F).at(here).body(t).upward(24).speed(0.05F, 0.10F).drag(0.8F).life(5, 10).size(0.014F, 0.024F).streak(3.2F).sizeCurve(Curve.SHRINK).burst(16);
            // 足もとの塵が跳ねる
            double y = Targets.groundY(c.level, t.getX(), t.getY(), t.getZ(), 1, 2);
            if (!Double.isNaN(y)) {
                Vec3 foot = new Vec3(t.getX(), y, t.getZ());
                c.emit("dust_kick").ramp(c.dustRamp(foot)).matte().at(foot.add(0, 0.06, 0)).ring(0.35F, 0.3F).speed(0.05F, 0.11F).lift(0.02F).drag(0.85F).life(9, 15).size(0.16F, 0.28F).burst(5);
                c.emit("rock_pebble").ramp(c.dustRamp(foot)).matte().at(foot).ring(0.5F, 0.6F).upward(14).speed(0.09F, 0.17F).gravity(0.03F).life(9, 15).size(0.025F, 0.05F).playSpeed().randomStart().burst(8);
            }
        }
        if (wet) {
            c.emit("water_droplet").ramp(FxRamp.WATER).glow(0.1F).at(here).sphere(0.35F).outward().speed(0.12F, 0.30F).lift(0.08F).gravity(0.03F).drag(0.96F).life(12, 22).size(0.05F, 0.10F).burst(20);
            FxStyle ring = FxStyle.ring(0.84F, 0.13F).ramp(ICE).bloom(0.8F).soft(0);
            for (int i = 0; i < 2; i++) c.draw(i * 3, 9, (d, u, age) -> d.billboard(ring.a(0.84F, 0.13F * (1 - u)).alpha(1 - u), at(c, t, off, d.partial()), s * (0.3F + 1.1F * CoreCurve.out(u)), 0));
        }
    }

    /** 松葉1本。伸びた先で細い葉が放射に割れ、根元から離れて消える。k=一生の進み */
    private static void pine(dev.kiso.ninkai.client.fx.FxDraw d, FxStyle s, Vec3 o, Vec3 dir, float len, float k, float w, int seed) {
        float g = CoreCurve.out(Math.min(1, k * 2.8F)), gone = CoreCurve.smooth((k - 0.42F) / 0.55F);
        Vec3 sag = new Vec3(0, -0.10 * len * k * k * 3, 0), tip = o.add(dir.scale(len * g)).add(sag), mid = o.add(dir.scale(len * g * 0.5)).add(sag.scale(0.3));
        RaiBolt.line(d, s, new Vec3[] {o, mid, tip}, w * (1 - 0.6F * gone), w * 0.55F, 0.10F + 0.80F * gone, 1);
        if (k < 0.16F) return;
        float open = CoreCurve.out((k - 0.16F) / 0.3F);
        int n = 5 + (int) (RaiBolt.hash(seed) * 3);
        for (int i = 0; i < n; i++) {
            Vec3 q = dir.scale(0.55).add(RaiBolt.across(dir, 0).scale(RaiBolt.swing(seed + i * 5 + 1))).add(RaiBolt.across(dir, 1).scale(RaiBolt.swing(seed + i * 5 + 2))).normalize();
            Vec3 end = tip.add(q.scale(len * (0.22 + 0.20 * RaiBolt.hash(seed + i * 5 + 3)) * open)).add(sag.scale(0.4));
            RaiBolt.line(d, s, new Vec3[] {tip, end}, w * 0.75F, w * 0.12F, 0.9F * gone, 1);
        }
    }
}
