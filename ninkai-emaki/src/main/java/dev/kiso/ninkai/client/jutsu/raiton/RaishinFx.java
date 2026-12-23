package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuAnchor;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷針の見た目。
 * 題: 縫い針と糸。針は折れない真っすぐな紫白、穴から稲妻の糸を引く。刺さった針どうしが糸で縫い合わされる。
 * 流れ: 拳に3本の針が生える 3tick → 一直線に飛ぶ 4tick前後（残像） → 刺さって震え、糸が張る 40tick → 砕ける。
 * 見せ場: 3本の針が残像を引いて並んで飛ぶ所と、相手を縫い止めた糸の三角。一人称では拳から扇に生えた針が的を挟む。
 */
final class RaishinFx {
    /** 紫の針: 茄子紺 → 菫 → 藤 → 白 */
    static final FxRamp SUMIRE = FxRamp.stops(0F, 0x16042E, 0.20F, 0x46109A, 0.40F, 0x8F2CF0, 0.60F, 0xCB86FF, 0.80F, 0xF1DBFF, 1F, 0xFFFFFF);
    private static final String STUCK = "raiton/raishin/stuck";

    private RaishinFx() {}

    static void register() {
        FxRegistry.register("raiton/raishin/hold", RaishinFx::hold);
        FxRegistry.registerEntity("raiton/raishin/needle", (JutsuProjectile e) -> new Needle(e));
        FxRegistry.registerEntity(STUCK, (JutsuAnchor e) -> new Stuck(e));
        FxRegistry.register("raiton/raishin/prick", RaishinFx::prick);
        FxRegistry.register("raiton/raishin/sew", RaishinFx::sew);
    }

    /** 針1本ぶんの素材 */
    private static final class Steel {
        final FxStyle body = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.85F).ramp(SUMIRE).heat(1.05F).glow(0.10F).bloom(0.7F).soft(0);
        final FxStyle core = FxStyle.tile("flow", "noise").uvA(1, 1).calm(1).ramp(SUMIRE).heat(1.45F).glow(0.4F).bloom(0.9F).soft(0).bias(0.05F);
        final FxStyle eye = RaiBolt.paint(SUMIRE).heat(1.7F), thread = RaiBolt.paint(SUMIRE).heat(1.45F);

        Steel front() {
            body.front();
            core.front();
            eye.front();
            thread.front();
            return this;
        }

        /** tip=針先 dir=針先の向き。長さの後ろ 1/6 が糸を通す穴 */
        void draw(FxDraw d, Vec3 tip, Vec3 dir, float len, float r, float erode) {
            Vec3 mid = tip.subtract(dir.scale(len * 0.46));
            d.at(mid).standOn(dir).crystal(body.erode(erode), r, len * 0.84F, 6);
            d.at(mid).standOn(dir).crystal(core.erode(erode), r * 0.42F, len * 0.80F, 4);
            Vec3 e = tail(tip, dir, len), side = RaiBolt.across(dir, 1);
            FxPath loop = new FxPath();
            for (int i = 0; i <= 12; i++) {
                float a = i / 12F * Mth.TWO_PI;
                loop.add(e.add(dir.scale(Mth.cos(a) * len * 0.095)).add(side.scale(Mth.sin(a) * r * 1.55)), r * 0.42F);
            }
            d.ribbon(eye.erode(erode), loop);
        }

        /** 針穴の真ん中 */
        static Vec3 tail(Vec3 tip, Vec3 dir, float len) {
            return tip.subtract(dir.scale(len * 0.905));
        }
    }

    // ------------------------------------------------------------ 拳の指の間に3本

    /** entity=術者 params=[右手か, tick] */
    private static void hold(FxContext c) {
        boolean right = c.param(0, 1) > 0.5F, fp = FxAnchor.firstPerson(c.entity());
        FxAnchor hand = c.bone(right ? "hand_r" : "hand_l");
        FxPose p = new FxPose();
        Steel st = new Steel().front();
        FxStyle glow = FxStyle.glow().ramp(SUMIRE).heat(0.8F).bloom(0.5F).soft(0).front();
        float u = fp ? 0.27F : 1;
        int life = Math.round(c.param(1, 4)), seed = c.raw.seed();
        c.draw(life, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            Vec3 f = p.forward(), side = RaiBolt.across(f, 0), up = RaiBolt.across(f, 1), at = p.pos().subtract(f.scale(0.04 * u));
            float k = CoreCurve.back(Math.min(1, (age + 1) / 2.4F)), len = 0.95F * u * k;
            o.billboard(glow.alpha(0.7F), at, 0.42F * u, 0);
            Vec3 before = null;
            for (int i = -1; i <= 1; i++) {
                Vec3 dir = f.add(side.scale(i * 0.42)).add(up.scale(i == 0 ? 0.12 : 0)).normalize(), tip = at.add(side.scale(i * 0.07 * u)).add(dir.scale(len * 0.95));
                st.draw(o, tip, dir, len, 0.034F * u, 0);
                if (before != null) RaiBolt.line(o, st.thread, RaiBolt.kink(before, tip, 5, 0.05 * u, seed + i * 9 + (int) age * 3), 0.014F * u, 0.014F * u, 0, 1);
                before = tip;
            }
            o.light(at, fp ? 1.6F : 4, 0xB070FF, 1.2F);
        });
        c.emit(FxStyle.spark()).ramp(SUMIRE).glow(1).bloom(1).at(hand).local().sphere(0.1F * u).outward().speed(0.03F * u, 0.12F * u).drag(0.86F).life(4, 9).size(0.016F * u, 0.03F * u).streak(1.4F / u).burst(8);
    }

    // ------------------------------------------------------------ 飛ぶ針

    private static final class Needle extends BodyFx<JutsuProjectile> {
        private static final float LEN = 1.75F, R = 0.066F;
        private final Steel st = new Steel();
        private final FxStyle glow = FxStyle.glow().ramp(SUMIRE).heat(0.7F).bloom(0.4F).soft(0.5F);
        private final Vec3 start;
        private Vec3 last, way;

        Needle(JutsuProjectile e) {
            super(e);
            last = start = e.position();
            way = c.dir;
        }

        @Override
        protected void update() {
            Vec3 at = e.position(), v = e.velocity(), from = last;
            if (v.lengthSqr() > 1.0E-4) way = v.normalize();
            last = at;
            if (from.distanceToSqr(at) < 0.01) return;
            // 通った跡に残る一直線の残像。端から千切れて消える
            FxStyle trace = RaiBolt.paint(SUMIRE).heat(1.15F).warp(0.5F).uvB(5, 1);
            Vec3 tail = from.subtract(way.scale(LEN * 0.9));
            Vec3 head = way;
            if (at.distanceTo(start) > LEN) c.draw(8, (d, t, age) -> d.beam(trace.erode(0.10F + 0.90F * t).alpha(0.9F), tail, at.subtract(head.scale(LEN * 0.9)), 0.042F * (1 - 0.6F * t)));
            c.emit(FxStyle.spark()).ramp(SUMIRE).glow(1).bloom(0.8F).at(from).line(at, 0.04F).dir(way.scale(-1), 70).speed(0.02F, 0.08F).drag(0.88F).life(5, 11).size(0.014F, 0.026F).streak(1.6F).burst(4);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial;
            Vec3 at = e.at(partial).add(way.scale(0.2));
            float gone = (float) at.distanceTo(start), len = Math.min(LEN, 0.6F + gone);
            Vec3 tail = Steel.tail(at, way, len);
            // 糸: 穴から後ろへ、手もとより後ろへは伸びない
            float drawn = Math.min(2.6F, gone - len);
            if (drawn > 0.3F) {
                Vec3 end = tail.subtract(way.scale(drawn)).add(0, -0.10 * drawn, 0);
                Vec3[] thread = RaiBolt.kink(tail, end, 13, 0.07, e.seed() + (int) (a * 1.3F) * 7);
                RaiBolt.line(d, st.thread, thread, 0.024F, 0.006F, 0, 1);
            }
            st.draw(d, at, way, len, R, 0);
            d.billboard(glow.alpha(0.55F), at.subtract(way.scale(0.4)), 0.42F, 0);
            if (Math.abs(e.fxParam()) < 0.1F) d.light(at, 4.5F, 0x7A5CFF, 0.8F);
        }
    }

    // ------------------------------------------------------------ 刺さって残る針

    private static final class Stuck extends BodyFx<JutsuAnchor> {
        private static final float LEN = 1.65F, R = 0.062F;
        private final Steel st = new Steel();
        private final FxStyle arc = RaiBolt.paint(SUMIRE).heat(1.5F), bead = FxStyle.glow().ramp(SUMIRE).heat(1.3F).bloom(1).soft(0);
        private boolean broken;

        Stuck(JutsuAnchor e) {
            super(e);
        }

        /** 針の軸（針穴の側へ向く） */
        private Vec3 out() {
            return Vec3.directionFromRotation(e.getXRot(), e.getYRot());
        }

        private Vec3 tip(float partial) {
            return tip(e, partial);
        }

        private static Vec3 tip(JutsuAnchor e, float partial) {
            Vec3 o = Vec3.directionFromRotation(e.getXRot(), e.getYRot());
            Entity h = e.host();
            float w = h == null ? 0 : h.getBbWidth() * 0.5F;
            Vec3 side = RaiBolt.across(o, 0);
            // 相手の体では表面に、横へずらして刺す。地形では先だけ埋まる
            return e.at(partial).add(o.scale(h == null ? -0.16 : w * 0.72)).add(side.scale(e.fxParam() * w * 0.62));
        }

        /** 縫い目の順に、次に刺さった針 */
        private JutsuAnchor next() {
            JutsuAnchor best = null;
            for (JutsuEntity q : JutsuEntity.all(e.level())) {
                if (q instanceof JutsuAnchor n && n.getId() > e.getId() && (best == null || n.getId() < best.getId()) && n.fxKind().equals(e.fxKind()) && n.getOwner() == e.getOwner() && n.position().distanceToSqr(e.position()) < 14) best = n;
            }
            return best;
        }

        @Override
        protected void update() {
            if (e.ending() && !broken) {
                broken = true;
                c.emit(FxStyle.spark()).ramp(SUMIRE).glow(1).bloom(1).at(tip(1).add(out().scale(0.5))).sphere(0.25F).outward().speed(0.04F, 0.16F).gravity(0.02F).drag(0.93F).life(8, 16).size(0.016F, 0.034F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(10);
            }
            if (age % 9 == 4 && !e.ending()) c.emit("bolt_crawl").ramp(SUMIRE).glow(0.5F).bloom(0.8F).at(tip(1).add(0, 0.05, 0)).speed(0, 0.01F).life(5, 8).size(0.28F, 0.45F).rotation(0, 360).randomStart().burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, gone = e.fade(partial), er = CoreCurve.smooth(gone);
            Vec3 o = out(), tip = tip(partial), axis = o.scale(-1);
            // 刺さった勢いで柄が震える
            float shiver = 0.22F * (float) Math.exp(-a * 0.32F) * Mth.sin(a * 5.2F) + 0.012F * Mth.sin(a * 9);
            axis = axis.add(RaiBolt.across(o, 0).scale(shiver)).normalize();
            st.draw(d, tip, axis, LEN, R, er);
            Vec3 eye = Steel.tail(tip, axis, LEN);
            int beat = (int) (a / 2);
            // 針穴から地面や体へ時おり落ちる細い放電
            if (gone <= 0 && e.host() == null && RaiBolt.hash(e.seed() + beat) > 0.62F) {
                Vec3 to = tip.add(RaiBolt.across(o, 0).scale(RaiBolt.swing(e.seed() + beat * 3) * 0.5)).add(RaiBolt.across(o, 1).scale(RaiBolt.swing(e.seed() + beat * 5) * 0.5));
                RaiBolt.line(d, arc, RaiBolt.kink(eye, to, 6, 0.10, e.seed() + beat), 0.018F, 0.006F, 0, 1);
            }
            // 隣の針まで張られた稲妻の糸
            JutsuAnchor n = next();
            if (n != null) {
                Vec3 to = Steel.tail(tip(n, partial), Vec3.directionFromRotation(n.getXRot(), n.getYRot()).scale(-1), LEN);
                float taut = Math.min(1, n.age(partial) / 3F) * (1 - Math.max(er, n.fade(partial)));
                RaiBolt.line(d, st.thread.erode(Math.max(er, n.fade(partial))), RaiBolt.kink(eye, to, 7, 0.03 + 0.04 * RaiBolt.hash(beat), e.seed() + n.getId() * 7 + beat), 0.022F, 0.022F, 0, taut);
                if (taut > 0.5F) d.billboard(bead.alpha(0.9F), eye.lerp(to, (a * 0.11F + e.getId() * 0.37F) % 1F), 0.12F, 0);
            }
            st.thread.erode(0);
            if (gone <= 0 && n == null) d.light(eye, 3.5F, 0x7A5CFF, 0.6F);
        }
    }

    // ------------------------------------------------------------ 刺さった瞬間

    /** pos=刺さった点 dir=針の来た方 params=[地形か] */
    private static void prick(FxContext c) {
        Vec3 n = c.dir, a = RaiBolt.across(n, 0), b = RaiBolt.across(n, 1), at = c.pos.add(n.scale(0.06));
        FxStyle ray = RaiBolt.paint(SUMIRE).heat(1.8F).bias(0.2F), ring = FxStyle.ring(0.84F, 0.12F).ramp(SUMIRE).bloom(0.8F).soft(0), star = FxStyle.flare().ramp(SUMIRE).heat(1.3F).bloom(1).soft(0).bias(0.3F);
        float roll = c.rand(0, 1.5F);
        c.draw(7, (d, t, age) -> {
            float g = CoreCurve.out(age / 2F), gone = CoreCurve.smooth((t - 0.3F) / 0.7F);
            for (int i = 0; i < 4; i++) {
                float an = roll + i * Mth.HALF_PI, len = (i % 2 == 0 ? 0.85F : 0.45F) * g;
                Vec3 q = a.scale(Mth.cos(an)).add(b.scale(Mth.sin(an))).add(n.scale(0.35)).normalize();
                d.beam(ray, at.add(q.scale(len * (0.12 + 0.85 * gone))), at.add(q.scale(len)), 0.036F * (1 - t));
            }
            if (age < 3) d.billboard(star, at, 0.7F * (1 - age / 3), 0);
            if (c.param(0, 0) > 0.5F) d.at(at).face(n).quad(ring.a(0.84F, 0.14F * (1 - t)).alpha(1 - t), 0.15F + 0.6F * CoreCurve.out(t), 0.15F + 0.6F * CoreCurve.out(t));
            d.light(at, 4, 0x8A66FF, 1.0F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(SUMIRE).glow(1).bloom(1).at(at).dir(n, 55).speed(0.10F, 0.34F).gravity(0.022F).drag(0.93F).bounce(0.4F).life(8, 17).size(0.018F, 0.036F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(9);
        if (c.param(0, 0) > 0.5F) {
            FxRamp dust = c.dustRamp(at);
            c.emit("smoke_poof_small").ramp(dust).matte().soft(0.3F).at(at).dir(n, 40).speed(0.05F, 0.14F).drag(0.84F).life(10, 18).size(0.14F, 0.28F).rotation(-40, 40).burst(4);
            c.decal(FxStyle.sprite("rock_crack_1").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.9F).frame(11.9F), at, n, 0.75F, c.rand(0, 360), 90);
            c.decal(FxStyle.tile("crack", "noise").uvA(1.4F, 1.4F).ramp(SUMIRE).heat(1.3F).glow(0.8F).bloom(0.9F).erode(0.15F), at, n, 0.65F, c.rand(0, 360), 34);
            c.debris(at.add(n.scale(0.1)), n, 0.6F, 0.18F, 2, 0.10F);
        }
    }

    /** 3本目が刺さった: 糸が体を巻いて締まる。target=相手 */
    private static void sew(FxContext c) {
        Entity t = c.targetEntity();
        if (t == null) return;
        float w = t.getBbWidth() * 0.62F + 0.05F, h = t.getBbHeight();
        FxStyle thread = RaiBolt.paint(SUMIRE).heat(1.7F), core = RaiBolt.light(SUMIRE);
        int seed = c.raw.seed();
        c.draw(18, (d, u, age) -> {
            Vec3 o = t.getPosition(d.partial());
            float tight = Mth.lerp(CoreCurve.back(age / 5F), w + 1.1F, w), er = CoreCurve.smooth((u - 0.6F) / 0.4F);
            int beat = (int) (age / 2);
            Vec3[] p = new Vec3[43];
            for (int i = 0; i < p.length; i++) {
                float q = i / (p.length - 1F), an = q * Mth.TWO_PI * 2.3F + 0.5F - age * 0.05F, r = tight * (1 + 0.07F * RaiBolt.swing(seed + i * 3 + beat * 5));
                p[i] = o.add(Mth.sin(an) * r, h * (0.18 + 0.66 * q) + 0.05 * RaiBolt.swing(seed + i * 7 + beat), Mth.cos(an) * r);
            }
            RaiBolt.line(d, thread.erode(er), p, 0.050F, 0.050F, 0, CoreCurve.out(age / 4F));
            RaiBolt.line(d, core.erode(er).alpha(0.8F), p, 0.014F, 0.014F, 0, CoreCurve.out(age / 4F));
            d.light(o.add(0, h * 0.5, 0), 6, 0x8A66FF, 1.1F * (1 - u));
        });
        c.ghost(t, FxContext.ghostStyle(SUMIRE, 0.45F).heat(1.4F).fresnel(0.8F, 0.35F), 6);
        c.after(5, () -> c.emit("bolt_spark").ramp(SUMIRE).glow(0.6F).bloom(1).at(t.position().add(0, h * 0.5, 0)).ring(w, 0.2F).outward().speed(0.03F, 0.10F).life(6, 11).size(0.16F, 0.30F).rotation(0, 360).burst(7));
    }
}
