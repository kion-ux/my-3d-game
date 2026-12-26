package dev.kiso.ninkai.client.jutsu.eiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.eiton.Kagemogumi;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 影潜みの見た目。体は地面の下へ沈み、本人と同じ動きの影だけが地を駆ける */
final class KagemogumiFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private KagemogumiFx() {}

    static void register() {
        FxRegistry.registerEntity("eiton/kagemogumi/kage", (JutsuZone e) -> new Hitokage(e));
        FxRegistry.register("eiton/kagemogumi/ukabu", KagemogumiFx::ukabu);
        FxRegistry.register("eiton/kagemogumi/fuiuchi", KagemogumiFx::fuiuchi);
    }

    private static final class Hitokage extends BodyFx<JutsuZone> {
        private final Kage.Ato ato = new Kage.Ato(9);
        private final FxStyle obi = Kage.obiHada(), ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0), wa = FxStyle.ring(0.86F, 0.08F).ramp(Kage.HA).heat(0.7F).glow(0.1F).bloom(0.1F).soft(0);
        /** 影の伸びる向き。ゆっくり追いつく */
        private Vec3 muki = null;
        private Vec3 last;
        private double michi;

        Hitokage(JutsuZone e) {
            super(e);
        }

        private Entity who() {
            return e.host() != null ? e.host() : e.owner();
        }

        @Override
        protected void update() {
            Entity w = who();
            if (w == null) return;
            if (age == 0) {
                Vec3 at = ashi(w, 1);
                Kage.mizu(c, at, 1.5F, 0, 20);
                c.after(4, () -> Kage.shizuku(c, at.add(0, 0.1, 0), UP, 24, 0.32F, 10));
                long t0 = c.level.getGameTime();
                Kage.shizumeru(w, p -> {
                    if (e.isRemoved() || e.ending()) return Float.NaN;
                    float t = c.level.getGameTime() - t0 + p;
                    return t < Kagemogumi.SHIZUMU ? 2.2F * CoreCurve.in(CoreCurve.clamp((t - 0.5F) / (Kagemogumi.SHIZUMU - 0.5F))) : Kage.NAI;
                });
                if (FxAnchor.firstPerson(w)) {
                    FxScreen.vignette(0x020204, 0.9F, 6, 12);
                    c.after(5, () -> FxScreen.wave(0.6F, 2, 8));
                }
                LoopSound.follow(w, "eiton.kagemogumi.suberu", 0.8F, () -> !e.isRemoved() && !e.ending()).fade(8, 8);
            }
            Vec3 at = ashi(w, 1);
            if (last != null) michi += at.distanceTo(last);
            // 走ると、影の縁から波紋が後ろへ残る
            if (last != null && e.fxParam() > 0 && !e.ending() && michi > 1.5) {
                michi = 0;
                Vec3 p = at;
                c.draw(12, (d, t, a) -> d.decal(wa.alpha(1 - t).erode(t * 0.7F), p, 0.5F + 0.9F * CoreCurve.out(t), 0, 0.8F));
                c.emit("ink_blot").ramp(Kage.SUMI).glow(0).at(p).ring(0.4F, 0.5F).outward().lift(0.09F).speed(0.03F, 0.08F).gravity(0.03F).life(7, 12).size(0.04F, 0.10F).sizeCurve(Curve.SHRINK).burst(5);
            }
            last = at;
            ato.add(at);
        }

        private Vec3 ashi(Entity w, float partial) {
            Vec3 p = w.getPosition(partial);
            return new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity w = who();
            if (w == null || w.isRemoved()) return;
            float t = age + d.partial(), in = CoreCurve.smooth(t / 6), k = in * (1 - CoreCurve.smooth(1 - e.fade(d.partial())));
            if (k <= 0.02F) return;
            Vec3 at = ashi(w, d.partial());
            // 本人の目の前へ伸びる。走る手足が、自分の画面でも見える
            Vec3 want = Vec3.directionFromRotation(0, w.getViewYRot(d.partial()));
            muki = muki == null ? want : muki.lerp(want, 0.12).normalize();
            ato.draw(d, at, 0.42F * k, d.partial(), obi);
            d.decal(ike, at, 0.95F * k * (1 + 0.04F * Mth.sin(t * 0.5F)), t * 0.01F, 0.8F);
            Kage.kage(d, Kage.utsushi(w, d.partial()), at, muki, 0.95 * k + 0.05 * Mth.sin(t * 0.35F), 0, 0);
        }
    }

    private static void ukabu(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        long t0 = c.level.getGameTime();
        Kage.shizumeru(e, p -> {
            float t = c.level.getGameTime() - t0 + p;
            return t > Kagemogumi.UKABU + 1 ? Float.NaN : 2.0F * (1 - CoreCurve.back(CoreCurve.clamp(t / Kagemogumi.UKABU)));
        });
        Kage.mizu(c, c.pos, 1.7F, 0, 22);
        Kage.shizuku(c, c.pos.add(0, 0.2, 0), UP, 26, 0.46F, 16);
        c.emit("ink_blot").ramp(Kage.SUMI).glow(0).at(c.bone("body")).sphere(0.42F, 0.8F).upward(180).speed(0.01F, 0.04F).gravity(0.04F).life(8, 15).size(0.05F, 0.14F).sizeCurve(Curve.SHRINK).streak(1.2F).after(2).rate(3.2F, 9);
        if (FxAnchor.firstPerson(e)) {
            FxScreen.vignette(0x020204, 0.8F, 1, 8);
            FxScreen.wave(0.6F, 1, 8);
        }
    }

    /** 影から出て最初の一撃: 黒い三日月が、相手の背へ抜ける */
    private static void fuiuchi(FxContext c) {
        float s = c.scale, yaw = (float) (Mth.atan2(c.dir.x, c.dir.z) * Mth.RAD_TO_DEG);
        FxStyle h = FxStyle.sprite("kage_ha").ramp(Kage.HA).glow(0.2F).bloom(0.4F).lit(0).soft(0);
        c.draw(9, (d, t, age) -> {
            float out = CoreCurve.out(age / 2F);
            d.at(c.pos.add(c.dir.scale(-0.6 + 2.6 * out))).rotY(yaw).rotY(90).rotZ(-90).scale(1, 1, 1);
            d.quad(h.erode(CoreCurve.smooth((age - 2.5F) / 6F)), 0.42F * s, 1.6F * s);
        });
        Kage.shizuku(c, c.pos, c.dir.add(0, 0.2, 0), 34, 0.5F, 14);
        c.emit(FxStyle.spark()).ramp(Kage.HA).glow(1).bloom(1).at(c.pos).dir(c.dir, 40).speed(0.2F, 0.6F).gravity(0.015F).drag(0.92F).life(7, 14).size(0.03F, 0.07F).sizeCurve(Curve.SHRINK).streak(1.7F).burst(18);
        FxScreen.shake(0.3F, 6, c.pos, 18);
    }
}
