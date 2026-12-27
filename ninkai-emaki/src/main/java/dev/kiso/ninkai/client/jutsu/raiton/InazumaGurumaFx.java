package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.raiton.InazumaGuruma;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 稲妻車: 矢羽の歯が渡る雷の車輪。地を噛んで走り、敵の胸で空転し、弾けて、踵が落ちる */
final class InazumaGurumaFx {
    private static final FxRamp INA = TengenFx.INA;
    private static final int BLUE = 0xA8B4FF;
    private static final float S = 0.86F, HANKEI = 20.6F / 16 * S;

    private InazumaGurumaFx() {}

    static void register() {
        FxRegistry.registerEntity("raiton/inazuma_guruma/wa", (JutsuZone e) -> new Wa(e));
        FxRegistry.register("raiton/inazuma_guruma/kezuru", InazumaGurumaFx::kezuru);
        FxRegistry.register("raiton/inazuma_guruma/kakato", InazumaGurumaFx::kakato);
        FxRegistry.register("raiton/inazuma_guruma/otosu", InazumaGurumaFx::otosu);
    }

    private static FxStyle fuchi(FxModel m) {
        return m.skin(INA).heat(0.42F).glow(0).bloom(0).soft(0).fresnel(1, 0.62F);
    }

    private static final class Wa extends BodyFx<JutsuZone> {
        private final FxModel wa = new FxModel("jutsu/inazuma_guruma");
        private final FxStyle hada = wa.plain().lit(0).glow(0.12F).bloom(0.45F).soft(0), fuchi = fuchi(wa);
        private final FxStyle nuri = RaiBolt.paint(INA), te = RaiBolt.paint(INA).front(), zan = FxStyle.sprite("senri_wa").ramp(INA).glow(0.08F).heat(0.9F).bloom(0.25F).soft(0);
        private final FxStyle wadachi = FxStyle.sprite("guruma_wadachi").matte().soft(0);
        private final FxPose view = new FxPose();
        private Vec3 dir = Vec3.ZERO, last;
        private float mawari, mawariO, haya = 30;
        private double aruita;
        private int hajike = -1;

        Wa(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "raiton.inazuma_guruma.loop", 0.95F, () -> !e.ending() && hajike < 0).fade(2, 3);
        }

        @Override
        protected void update() {
            Entity w = e.host();
            if (w == null) return;
            Vec3 at = w.position(), v = last == null ? Vec3.ZERO : at.subtract(last);
            last = at;
            boolean fp = FxAnchor.firstPerson(w);
            int p = Math.round(e.fxParam());
            if (dir == Vec3.ZERO) dir = w.getLookAngle().multiply(1, 0, 1).normalize();
            if (v.horizontalDistance() > 0.12 && p == InazumaGuruma.RUN) dir = v.multiply(1, 0, 1).normalize();
            haya += ((p == InazumaGuruma.KEZURU ? 88 : 24 + 44 * (float) Math.min(1.1, v.length())) - haya) * 0.5F;
            mawariO = mawari;
            mawari += haya;
            if (p == InazumaGuruma.HAJIKE && hajike < 0) {
                hajike = age;
                Vec3 c0 = at.add(0, 1.02, 0);
                c.emit(FxStyle.spark()).ramp(INA).glow(1).bloom(0.8F).at(c0).ring(0.9F, 0.2F).outward().speed(0.14F, 0.55F).lift(0.05F).gravity(0.022F).drag(0.92F).bounce(0.4F).life(8, 18).size(0.018F, 0.045F).streak(1.5F).burst(fp ? 14 : 34);
                return;
            }
            if (e.ending() || p != InazumaGuruma.RUN) return;
            // 地を噛む火花と、後ろへ跳ね上がる土
            FxGround g = FxGround.around(c.level, at, 2);
            boolean nobori = v.y > 0.45, ji = Math.abs(g.height(at.x, at.z) - at.y) < 0.6;
            Vec3 kami = nobori ? at.add(dir.scale(0.9)).add(0, 1, 0) : at.add(0, 0.08, 0), ushiro = nobori ? new Vec3(0, -1, 0).add(dir.scale(-0.5)) : dir.scale(-1).add(0, 0.62, 0);
            if (nobori || ji) {
                c.emit(FxStyle.spark()).ramp(INA).glow(1).bloom(0.7F).at(kami).sphere(0.12F).dir(ushiro, 26).speed(0.22F, 0.62F).gravity(0.03F).drag(0.93F).bounce(0.4F).life(6, 14).size(0.016F, 0.04F).streak(1.6F).burst(fp ? 3 : 8);
                c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(kami).sphere(0.15F).dir(ushiro, 24).speed(0.12F, 0.34F).gravity(0.008F).drag(0.88F).life(9, 16).size(0.20F, 0.42F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(2);
                if (age % 3 == 0) c.debris(kami, ushiro.normalize(), 22, 0.26F, 2, 0.12F);
            }
            aruita += v.length();
            if (ji && !nobori && aruita > 0.92) {
                aruita = 0;
                Vec3 q = new Vec3(at.x, g.height(at.x, at.z) + 0.02, at.z);
                c.decal(wadachi, q, 0.62F, (float) Math.toDegrees(Math.atan2(dir.x, dir.z)), 70);
            }
            // 走った後ろに、輪の残像が千切れて残る
            if (!fp && age % 2 == 0) {
                Vec3 q = at.add(0, 1.02, 0), yoko = new Vec3(-dir.z, 0, dir.x);
                float a = mawari;
                c.draw(6, (d, t, k) -> d.at(q).face(yoko).rotZ(a).quad(zan.frame(Math.min(3, 1 + (int) (t * 3))).alpha(0.55F * (1 - t)), 1.42F * HANKEI, 1.42F * HANKEI));
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity w = e.host();
            if (w == null || w.isRemoved()) return;
            float t = Math.max(0, age - 1 + partial), rot = Mth.lerp(partial, mawariO, mawari);
            float out = hajike >= 0 ? CoreCurve.clamp((t - hajike) / 6) : 0;
            if (out >= 1) return;
            Vec3 at = w.getPosition(partial).add(0, 1.02, 0);
            if (FxAnchor.firstPerson(w)) {
                uchi(d.anchor(view.set(true, 0, 0, 0)), rot, CoreCurve.out(Math.min(1, t / 3)) * (1 - out), t);
                d.light(at, 5, BLUE, 0.7F * (1 - out));
                return;
            }
            float in = CoreCurve.clamp(t / 3.5F), s = S * (1 + 0.55F * (1 - CoreCurve.out(in)) + 0.75F * CoreCurve.out(out)), er = Math.max(1 - in, CoreCurve.smooth(out * 1.1F));
            boolean kezuru = Math.round(e.fxParam()) == InazumaGuruma.KEZURU;
            Vec3 yure = kezuru ? new Vec3(RaiBolt.swing((int) t * 7), RaiBolt.swing((int) t * 7 + 3), RaiBolt.swing((int) t * 7 + 5)).scale(0.05) : Vec3.ZERO;
            d.at(at.add(yure)).face(dir).rotX(rot);
            wa.draw(d, s, hada.erode(er), fuchi.erode(er));
            // 歯の先から、回りに遅れる短い雷
            int beat = (int) (t / 2), n = e.seed() + beat * 13;
            Vec3 up = new Vec3(0, 1, 0);
            for (int i = 0; i < 3; i++) {
                double a = RaiBolt.hash(n + i * 5) * Math.PI * 2, b = a - 0.7 - 0.5 * RaiBolt.hash(n + i * 5 + 1), r0 = HANKEI * 1.05, r1 = HANKEI * (1.35 + 0.35 * RaiBolt.hash(n + i * 5 + 2));
                Vec3 p = at.add(dir.scale(Math.sin(a) * r0)).add(up.scale(Math.cos(a) * r0)), q = at.add(dir.scale(Math.sin(b) * r1)).add(up.scale(Math.cos(b) * r1));
                RaiBolt.line(d, nuri, RaiBolt.kink(p, q, 5, 0.16, n + i * 31), 0.06F * (1 - out), 0.008F, 0, 1);
            }
            d.light(at, 7, BLUE, (1.1F + 0.3F * RaiBolt.swing(beat)) * (1 - out));
        }

        /** 一人称: 輪の内側。回さず、左右の輪と矢羽の歯が、上から下へ流れ落ちていく */
        private void uchi(FxDraw d, float rot, float k, float t) {
            if (k <= 0.02F) return;
            int beat = (int) (t / 2);
            for (int sx = -1; sx <= 1; sx += 2) {
                Vec3[] q = new Vec3[19];
                for (int i = 0; i < q.length; i++) {
                    float f = -52 + 104F * i / 18;
                    q[i] = naka(sx * (0.98F + 0.05F * RaiBolt.swing(i * 7 + beat * 31 + sx) + 0.35F * (1 - k)), f, i % 2 == 0 ? 0.93F : 1.02F);
                }
                RaiBolt.line(d, te, q, 0.050F * k, 0.050F * k, 0, 1);
            }
            float pitch = 360F / 11;
            for (int i = 0; i < 11; i++) {
                float f = Mth.wrapDegrees(i * pitch - rot);
                if (Math.abs(f) > 56 || Math.abs(f) < 25) continue;
                float a = CoreCurve.clamp((Math.abs(f) - 25) / 8) * k;
                Vec3[] q = {naka(-1.0F, f + 7, 1), naka(-0.55F, f + 2, 0.97F), naka(0, f - 6, 0.94F), naka(0.55F, f + 2, 0.97F), naka(1.0F, f + 7, 1)};
                RaiBolt.line(d, te, q, 0.052F * a, 0.052F * a, 0, 1);
            }
        }

        private static Vec3 naka(float x, float deg, float r) {
            float a = deg * Mth.DEG_TO_RAD;
            return new Vec3(x, Mth.sin(a) * r, -Mth.cos(a) * r);
        }
    }

    // ------------------------------------------------------------ 削る・跳ねる・踵

    private static void kezuru(FxContext c) {
        Vec3 back = c.dir.scale(-0.35).add(0, 1, 0);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        FxStyle nuri = RaiBolt.paint(INA);
        int seed = c.random.nextInt(9999);
        c.emit(FxStyle.spark()).ramp(INA).glow(1).bloom(0.8F).at(c.pos).sphere(0.12F).dir(back, 34).speed(0.28F, 0.80F).gravity(0.035F).drag(0.93F).bounce(0.4F).life(7, 16).size(0.018F, 0.045F).streak(1.7F).burst(fp ? 12 : 22);
        c.draw(4, (d, t, age) -> {
            for (int i = 0; i < 4; i++) {
                Vec3 o = back.add(new Vec3(RaiBolt.swing(seed + i * 5), 0.2 * RaiBolt.swing(seed + i * 5 + 1), RaiBolt.swing(seed + i * 5 + 2)).scale(0.8)).normalize();
                RaiBolt.line(d, nuri, RaiBolt.kink(c.pos, c.pos.add(o.scale(1.0 + 0.5 * RaiBolt.hash(seed + i))), 5, 0.16, seed + i * 17 + (int) age), 0.07F * (1 - t), 0.01F, CoreCurve.smooth(t * 1.4F - 0.4F), 1);
            }
            d.light(c.pos, 6, BLUE, 1.4F * (1 - t));
        });
    }

    /** 跳ね上がった体の右足が、光の筋を引いて振り下ろされる */
    private static void kakato(FxContext c) {
        Entity w = c.entity();
        if (w == null || FxAnchor.firstPerson(w)) return;
        FxAnchor ashi = c.bone("foot_r");
        FxPose p = new FxPose();
        List<Vec3> ato = new ArrayList<>();
        FxStyle nuri = RaiBolt.paint(INA), shin = RaiBolt.light(INA);
        int t0 = InazumaGuruma.OCHIRU - 3, t1 = InazumaGuruma.KAKATO;
        c.draw(t1 + 5, (d, t, age) -> {
            if (age < t0) return;
            if (age <= t1 && ashi.resolve(d.partial(), p) && (ato.isEmpty() || ato.get(ato.size() - 1).distanceTo(p.pos()) > 0.16)) ato.add(p.pos());
            if (ato.size() < 3) return;
            Vec3[] q = ato.toArray(new Vec3[0]);
            float out = CoreCurve.clamp((age - t1) / 5);
            RaiBolt.line(d, nuri, q, 0.02F, 0.20F * (1 - 0.6F * out), CoreCurve.smooth(out), 1);
            RaiBolt.line(d, shin, q, 0.01F, 0.08F * (1 - out), CoreCurve.smooth(out), 1);
        });
    }

    private static void otosu(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, 5);
        FxStyle nuri = RaiBolt.paint(INA), ha = FxStyle.sprite("senri_wa").ramp(INA).glow(0.2F).heat(1).bloom(0.5F).soft(0);
        float yaw = (float) Math.toDegrees(Math.atan2(c.dir.x, c.dir.z));
        int seed = c.random.nextInt(9999);
        c.decal(FxStyle.sprite("guruma_kakato").matte().soft(0), at.add(0, 0.02, 0), 2.6F, yaw, 110);
        // 踵の落ちた所から、地を這って裂ける雷。前へ長く、後ろへ短い
        c.draw(10, (d, t, age) -> {
            for (int i = 0; i < 9; i++) {
                double a = Math.toRadians(yaw) + (i - 4) * 0.62 + 0.18 * RaiBolt.swing(seed + i), l = (i == 4 ? 4.2 : 3.4 - 0.45 * Math.abs(i - 4)) * (0.85 + 0.3 * RaiBolt.hash(seed + i * 3));
                Vec3 e = at.add(Math.sin(a) * l, 0, Math.cos(a) * l);
                Vec3[] q = RaiBolt.kink(at, e, 9, 0.30, seed + i * 31 + (int) (age / 3) * 7);
                for (int j = 0; j < q.length; j++) q[j] = new Vec3(q[j].x, g.height(q[j].x, q[j].z) + 0.09, q[j].z);
                RaiBolt.line(d, nuri, q, 0.15F * (1 - t), 0.015F, CoreCurve.smooth((t - 0.35F) / 0.65F), CoreCurve.out(age / 3));
            }
            if (age < 6) d.at(at.add(0, 0.12, 0)).rotX(90).quad(ha.frame(Math.min(3, (int) (age * 0.7F))).alpha(1 - age / 6), 0.8F + 1.7F * CoreCurve.out(age / 6), 0.8F + 1.7F * CoreCurve.out(age / 6));
            d.light(at.add(0, 0.6, 0), 10, BLUE, 2.4F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(INA).glow(1).bloom(0.8F).at(at.add(0, 0.1, 0)).ring(0.3F, 0.1F).outward().speed(0.14F, 0.50F).lift(0.14F).gravity(0.03F).drag(0.93F).bounce(0.45F).life(8, 18).size(0.018F, 0.045F).streak(1.5F).burst(30);
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.1, 0)).ring(0.5F, 0.2F).outward().speed(0.20F, 0.46F).lift(0.02F).drag(0.86F).life(11, 20).size(0.40F, 0.85F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(16);
        c.debris(at.add(0, 0.1, 0), new Vec3(0, 1, 0), 50, 0.45F, 12, 0.2F);
    }
}
