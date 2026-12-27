package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.raiton.Raigasa;
import java.util.ArrayDeque;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 雷受け傘: 開く → 肩の前で回る。攻めが紙を滑って骨の先の玉になる → 強く回して弾き飛ばす → パチンとたたむ */
final class RaigasaFx {
    private static final FxRamp INA = TengenFx.INA;
    private static final int BLUE = 0xA8B4FF;
    /** 模型の寸法(ブロック): 縁の半径と高さ、頂の高さ */
    private static final float FUCHI = 24F / 16, FUCHI_Y = 16.6F / 16, ITADAKI = 25F / 16;

    private RaigasaFx() {}

    static void register() {
        ChargeFx.register("raiton/raigasa", (c, nodes, level) -> {});     // 手に持つ物が主役。共通の溜めの雷は出さない
        FxRegistry.registerEntity("raiton/raigasa/kasa", (JutsuZone e) -> new Kasa(e));
        FxRegistry.registerEntity("raiton/raigasa/tama", (JutsuProjectile e) -> new Tama(e));
        FxRegistry.register("raiton/raigasa/uke", RaigasaFx::uke);
        FxRegistry.register("raiton/raigasa/hanatsu", RaigasaFx::hanatsu);
        FxRegistry.register("raiton/raigasa/hajike", RaigasaFx::hajike);
    }

    /** 光の玉。藍で縁取った雫の中に、小さな稲妻が閉じこめられている */
    private static FxStyle tama() {
        return FxStyle.sprite("raigasa_tama").ramp(INA).glow(0.12F).heat(1).bloom(0.45F).soft(0);
    }

    private static final class Kasa extends BodyFx<JutsuZone> {
        private final FxModel kasa = new FxModel("jutsu/raigasa").wind(0.2F).play("hiraku");
        private final FxStyle kami = kasa.plain().lit(0.70F).glow(0.02F).bloom(0.05F).soft(0), sukashi = kasa.plain().lit(0.25F).glow(0.10F).bloom(0.1F).soft(0).front();
        private final FxStyle tama = tama(), suji = RaiBolt.light(INA), nuri = RaiBolt.paint(INA), halo = FxStyle.glow().ramp(INA).heat(0.9F).bloom(0.7F).soft(0);
        private final FxPose pose = new FxPose();
        private final Vector3f jiku = new Vector3f(), look = new Vector3f();
        private final int[] umare = new int[Raigasa.MAX];
        private float mawari, mawariO, haya = 34, katamuki, katamukiO;
        private int hanashi = -1, kazu;
        private boolean tojita;

        Kasa(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "raiton.raigasa.loop", 0.55F, () -> !e.ending() && hanashi < 0).fade(6, 4);
        }

        @Override
        protected void update() {
            Entity w = e.host();
            if (w == null) return;
            int p = Math.round(e.fxParam());
            if (p >= Raigasa.HANASHITA && hanashi < 0) hanashi = age;
            if (hanashi < 0) for (int n = Math.min(p, Raigasa.MAX); kazu < n; kazu++) umare[kazu] = age;
            else if (kazu < p - Raigasa.HANASHITA && age == hanashi) for (; kazu < Math.min(Raigasa.MAX, p - Raigasa.HANASHITA); kazu++) umare[kazu] = age - 4;
            int h = hanashi < 0 ? -1 : age - hanashi;
            // 開いた勢いで回り、ゆっくりと巡る。放す時は一度止まって逆へひねり、一気に回る
            float want = h < 0 ? 8.5F : h < 3 ? -16 : h < Raigasa.TATAMU - 2 ? 64 * (1 - (h - 3) / 18F) : 0;
            haya += (want - haya) * (h < 0 ? 0.16F : h == 3 ? 1 : 0.6F);
            mawariO = mawari;
            mawari += haya;
            float lean = h < 0 ? 0 : h < Raigasa.TATAMU ? 1 : 2;
            katamukiO = katamuki;
            katamuki += (lean - katamuki) * (lean > 1 ? 0.42F : 0.55F);
            if (!tojita && (h == Raigasa.TATAMU - 4 || e.ending())) {
                tojita = true;
                kasa.play("tojiru");
            }
            if (h == Raigasa.TATAMU + 4 && kasa.at("itadaki") != null && !FxAnchor.firstPerson(w)) {
                // 水を切る: 閉じた傘の先から、雷の雫がぱらりと落ちる
                c.emit(FxStyle.spark()).ramp(INA).glow(0.8F).bloom(0.6F).at(kasa.at("itadaki")).sphere(0.12F).dir(new Vec3(0, -0.4, 0).add(w.getLookAngle().multiply(1, 0, 1)), 40).speed(0.10F, 0.26F).gravity(0.03F).bounce(0.35F).life(8, 16).size(0.018F, 0.04F).streak(1.2F).burst(10);
            }
        }

        @Override
        public void render(FxDraw world, float partial) {
            Entity w = e.host();
            if (w == null || w.isInvisible() || w.isRemoved() || !FxAnchor.bone(w, "hand_r").resolve(partial, pose)) return;
            float t = Math.max(0, age - 1 + partial), gone = e.ending() ? e.fade(partial) : 0, k = Mth.lerp(partial, katamukiO, katamuki), spin = Mth.lerp(partial, mawariO, mawari);
            boolean fp = pose.view;
            float s = fp ? 0.80F : 1;
            jiku(w, partial, fp, k);
            pose.rot.set(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), jiku));
            FxDraw d = world.anchor(pose).rotY(spin);
            kasa.draw(d, s, (fp ? sukashi : kami).erode(CoreCurve.smooth(gone)));
            if (hanashi >= 0 && t > hanashi + Raigasa.HANATSU + 0.5F) return;
            // 骨の先の玉と、そこへ滑っていく光の筋
            for (int i = 0; i < kazu; i++) {
                float life = t - umare[i];
                if (life < 0) continue;
                double a = Math.toRadians(45 * i);
                float sx = (float) Math.sin(a), sz = (float) -Math.cos(a);
                if (life < 6) {
                    FxPath q = new FxPath();
                    float to = CoreCurve.out(Math.min(1, life / 4)), from = CoreCurve.clamp((life - 1.5F) / 4);
                    for (int j = 0; j <= 6; j++) {
                        float r = Mth.lerp(Mth.lerp(j / 6F, from, to), 0.22F, 1), y = (25 - 0.20F * r * 23 - 0.0062F * r * r * 529) / 16 + (fp ? -0.05F : 0.05F);
                        double b = a - (1 - r) * 1.5 + 0.05 * RaiBolt.swing(i * 31 + j);
                        q.add(d.toWorld((float) Math.sin(b) * r * FUCHI * s, y * s, (float) -Math.cos(b) * r * FUCHI * s), (0.03F + 0.04F * j / 6F) * s);
                    }
                    FxDraw o = fp ? world.anchor(moto) : world;
                    o.ribbon(suji, q);
                }
                float pop = CoreCurve.clamp((life - 3) / 3);
                if (pop <= 0) continue;
                float big = (1 + 0.5F * Mth.sin(Mth.PI * pop) + 0.06F * Mth.sin(t * 1.7F + i * 2)) * CoreCurve.out(pop) * s;
                d.push();
                d.move(sx * FUCHI * s, (FUCHI_Y - 0.10F) * s, sz * FUCHI * s);
                d.billboard(tama.frame((int) (t / 3 + i) & 3).alpha(1 - gone), 0.17F * big, 0);
                d.pop();
                if (!fp && kazu > 2) {
                    // 隣の玉へ、時おり細い雷が渡る
                    int beat = (int) (t / 2) * 13 + i;
                    if (RaiBolt.hash(beat) > 0.72F && t - umare[(i + 1) % kazu] > 6) {
                        double n = a + Math.toRadians(45);
                        Vec3 p = d.toWorld(sx * FUCHI, FUCHI_Y - 0.1F, sz * FUCHI), g = d.toWorld((float) Math.sin(n) * FUCHI, FUCHI_Y - 0.1F, (float) -Math.cos(n) * FUCHI);
                        RaiBolt.line(world, nuri, RaiBolt.kink(p, g, 6, 0.12, beat * 7), 0.02F, 0.035F, 0, 1);
                    }
                }
            }
            if (!fp && kazu > 0) world.light(d.toWorld(0, FUCHI_Y, 0), 6, BLUE, 0.16F * kazu * (1 - gone));
        }

        private final FxPose moto = new FxPose().set(true, 0, 0, 0);

        /** 傘の軸。0=受ける 1=放つ 2=たたんで下げる の間をなめらかに */
        private void jiku(Entity w, float partial, boolean fp, float k) {
            float a = Math.min(1, k), b = Math.max(0, k - 1);
            if (fp) {
                jiku.set(-0.16F, 1, 0.02F).lerp(new Vector3f(0.50F, 0.80F, -0.50F), a).lerp(new Vector3f(0.55F, -0.10F, -0.85F), b).normalize();
                return;
            }
            Vec3 v = w.getViewVector(partial), f = v.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
            look.set((float) v.x, (float) v.y, (float) v.z);
            Vec3 uke = f.scale(0.78).add(r.scale(-0.16)).add(0, 0.72 + 0.5 * v.y, 0), sage = f.scale(0.75).add(r.scale(0.55)).add(0, -0.62, 0);
            jiku.set((float) uke.x, (float) uke.y, (float) uke.z).normalize().lerp(look, a).lerp(new Vector3f((float) sage.x, (float) sage.y, (float) sage.z), b).normalize();
        }
    }

    /** 飛ぶ玉。後ろへ折れた尾を引く */
    private static final class Tama extends BodyFx<JutsuProjectile> {
        private final FxStyle tama = tama(), nuri = RaiBolt.paint(INA);
        private final ArrayDeque<Vec3> ato = new ArrayDeque<>();

        Tama(JutsuProjectile e) {
            super(e);
        }

        @Override
        protected void update() {
            ato.addFirst(e.position());
            if (ato.size() > 7) ato.removeLast();
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = age - 1 + partial, gone = e.ending() ? e.fade(partial) : 0;
            Vec3 at = e.getPosition(partial);
            if (ato.size() > 2) {
                Vec3[] q = new Vec3[ato.size()];
                int i = 0;
                for (Vec3 p : ato) {
                    double j = i == 0 ? 0 : 0.09;
                    int n = e.seed() + (age - i) * 17;
                    q[i++] = i == 1 ? at : p.add(RaiBolt.swing(n) * j, RaiBolt.swing(n + 5) * j, RaiBolt.swing(n + 9) * j);
                }
                RaiBolt.line(d, nuri.alpha(1 - gone), q, 0.13F, 0.01F, 0, 1);
            }
            d.billboard(tama.frame((int) (t / 2) & 3).alpha(1 - gone), at, 0.26F, 0);
            d.light(at, 4, BLUE, 0.7F * (1 - gone));
        }
    }

    // ------------------------------------------------------------ 受ける・弾き飛ばす・はじける

    /** 攻めが紙に触れた所: 短い飛沫だけ。光は紙の上を滑って骨の先へ行く */
    private static void uke(FxContext c) {
        FxStyle wa = FxStyle.sprite("senri_wa").ramp(INA).glow(0.16F).heat(1).bloom(0.4F).soft(0);
        float s = c.scale;
        c.draw(6, (d, t, age) -> d.at(c.pos).face(c.dir).billboard(wa.frame(Math.min(3, (int) (t * 4))).alpha(1 - t * t), (0.25F + 0.35F * CoreCurve.out(t)) * s, 0));
        c.emit(FxStyle.spark()).ramp(INA).glow(0.9F).bloom(0.7F).at(c.pos).ring(0.2F, 0.1F).outward().speed(0.12F * s, 0.34F * s).gravity(0.02F).drag(0.9F).life(5, 11).size(0.016F, 0.034F).streak(1.4F).burst(10);
    }

    /** 回る傘の縁から、稲妻の飛沫が渦になって離れる */
    private static void hanatsu(FxContext c) {
        Entity w = c.entity();
        boolean fp = w != null && FxAnchor.firstPerson(w);
        Vec3 f = c.dir, r = RaiBolt.across(f, 0), u = f.cross(r).normalize();
        FxStyle nuri = RaiBolt.paint(INA);
        int seed = c.random.nextInt(9999);
        if (!fp) c.draw(9, (d, t, age) -> {
            for (int i = 0; i < 8; i++) {
                double a0 = i * Math.PI / 4 + age * 0.34;
                Vec3[] q = new Vec3[9];
                for (int j = 0; j < 9; j++) {
                    double a = a0 - j * 0.16, rad = 1.35 + 1.9 * CoreCurve.out(t) * (1 - j * 0.04) + 0.10 * RaiBolt.swing(seed + i * 31 + j + (int) (age / 2) * 7);
                    q[j] = c.pos.add(r.scale(Math.cos(a) * rad)).add(u.scale(Math.sin(a) * rad)).add(f.scale(0.5 * t * (9 - j) * 0.2));
                }
                RaiBolt.line(d, nuri.alpha(1), q, 0.09F * (1 - t), 0.015F, CoreCurve.smooth((t - 0.4F) / 0.6F) * 0.9F, 1);
            }
        });
        Vec3 g = w == null ? c.pos : w.position();
        c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.1, 0)).ring(0.9F, 0.3F).tangent().speed(0.18F, 0.34F).lift(0.01F).drag(0.88F).life(9, 16).size(0.25F, 0.5F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(12);
        c.light(fp ? 5 : 8, BLUE, fp ? 0.8F : 1.6F, 7);
    }

    private static void hajike(FxContext c) {
        FxStyle wa = FxStyle.sprite("senri_wa").ramp(INA).glow(0.20F).heat(1).bloom(0.5F).soft(0), nuri = RaiBolt.paint(INA);
        int seed = c.random.nextInt(9999);
        c.draw(7, (d, t, age) -> {
            d.billboard(wa.frame(Math.min(3, (int) (t * 4))).alpha(1 - t * t), c.pos, 0.30F + 0.42F * CoreCurve.out(t), seed % 360);
            for (int i = 0; i < 5; i++) {
                Vec3 o = new Vec3(RaiBolt.swing(seed + i * 7), RaiBolt.swing(seed + i * 7 + 2), RaiBolt.swing(seed + i * 7 + 4)).normalize();
                RaiBolt.line(d, nuri, RaiBolt.kink(c.pos, c.pos.add(o.scale(0.95)), 5, 0.14, seed + i * 31 + (int) (age / 2)), 0.055F * (1 - t), 0.01F, CoreCurve.smooth((t - 0.3F) / 0.7F), CoreCurve.out(t * 3));
            }
        });
        c.emit(FxStyle.spark()).ramp(INA).glow(0.9F).bloom(0.7F).at(c.pos).sphere(0.12F).outward().speed(0.12F, 0.40F).gravity(0.022F).drag(0.92F).bounce(0.4F).life(6, 14).size(0.016F, 0.038F).streak(1.3F).burst(12);
        c.light(5, BLUE, 1.2F, 5);
    }
}
