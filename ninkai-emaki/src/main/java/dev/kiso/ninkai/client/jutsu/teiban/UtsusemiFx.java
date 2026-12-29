package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 蝉の抜け殻。
 * 斬られた体は、飴色に透ける薄い殻になって一瞬だけその形のまま立つ。背から縦に割れて左右へ剥がれ、
 * 中に立っていたのは、上着を着せられた丸太（顔は、へのへのもへじ）。丸太は傾いて倒れ、二度弾んで転がる。
 * 術で抜けた時だけ、割れ目から蝉が一匹這い出し、ひと鳴きして飛んでいく。
 */
public final class UtsusemiFx {
    private static final FxRamp AME = FxRamp.stops(0F, 0x4A2208, 0.35F, 0xA8641C, 0.7F, 0xF0C068, 1F, 0xFFF6D8), KEMURI = FxRamp.stops(0F, 0x6A6A72, 0.45F, 0xC4C4C8, 1F, 0xFFFFFF), KI = FxRamp.stops(0F, 0x2C190C, 0.5F, 0x9A6A38, 1F, 0xF0CC90);
    /** 丸太の半径・半分の丈・立っている間・残る長さ */
    private static final float R = 0.27F, NAGASA = 0.75F;
    private static final int TATU = 5, NOKORU = 78;

    private UtsusemiFx() {}

    public static void register() {
        FxRegistry.register("ninpo/utsusemi/kamae", UtsusemiFx::kamae);
        FxRegistry.register("ninpo/utsusemi/poof", UtsusemiFx::nukeru);
        FxRegistry.register("ninpo/utsusemi/semi", UtsusemiFx::semi);
    }

    // ------------------------------------------------------------ 構え

    /** 体の上に、薄い飴色の殻が一枚浮く。息をするように、縁だけが光る */
    private static void kamae(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        int life = Math.round(c.param(0, 20));
        if (FxAnchor.firstPerson(e)) {
            FxScreen.vignette(0xC8862C, 0.20F, life - 8, 8);
            return;
        }
        c.draw(life, (d, t, a) -> {
            FxCapture g = FxCapture.entity(e, d.partial());
            if (g.isEmpty() || e.isRemoved()) return;
            float deru = CoreCurve.smooth(a / 5) * Mth.clamp((life - a) / 4, 0, 1), take = e.getBbHeight(), iki = 0.75F + 0.25F * Mth.sin(a * 0.8F);
            // 足元から頭へ、殻が張っていく
            d.at(e.getPosition(d.partial()).add(0, -0.02 * take, 0)).scale(1.045F).captured(FxStyle.ghost(g.texture).ramp(AME).heat(0.95F).glow(0.65F).bloom(0.2F).fresnel(1, 0.62F).alpha(0.75F * deru * iki), g, (x, y, z) -> Mth.clamp((y / take - a / 7F) * 3, 0, 1));
        });
        c.emit("chakra_mote").ramp(AME).glow(0.6F).bloom(0.2F).at(e.position().add(0, 0.1, 0)).ring(0.45F, 0.1F).lift(0.05F).speed(0.01F, 0.03F).drag(0.95F).life(12, 22).size(0.03F, 0.06F).burst(8);
    }

    // ------------------------------------------------------------ 抜ける

    private static void nukeru(FxContext c) {
        Vec3 at = c.pos, muki = new Vec3(c.dir.x, 0, c.dir.z).lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : new Vec3(c.dir.x, 0, c.dir.z).normalize();
        double g = Targets.groundY(c.level, at.x, at.y + 0.6, at.z, 1, 8), yuka = Double.isNaN(g) ? at.y - 3 : g;
        Vec3 mune = at.add(0, 0.95, 0);
        // 斬られた所の、ひと筋の白
        float kata = c.rand(-34, -20);
        FxStyle suji = FxStyle.tile("slash", "noise").ramp(FxRamp.WHITE).glow(0.9F).bloom(0.4F).lit(0).edgeSoft(0.3F).soft(0);
        Vec3 yoko = new Vec3(-muki.z, 0, muki.x);
        FxPath k = new FxPath();
        c.draw(6, (d, t, a) -> {
            k.clear();
            float saki = CoreCurve.out((a + 0.8F) / 2.4F);
            for (int i = 0; i <= 14; i++) {
                float u = (i / 14F) * saki, x = (u - 0.5F) * 1.9F;
                k.add(mune.add(muki.scale(0.36 + 0.10 * Mth.sin(u * Mth.PI))).add(yoko.scale(x)).add(0, x * Mth.sin(kata * Mth.DEG_TO_RAD), 0), 0.075F * Mth.sin(i / 14F * Mth.PI) * (1 - t));
            }
            d.ribbon(suji.alpha(1 - t * t), k);
        });
        kara(c, at, muki);
        // 煙は低く、横へ。丸太を隠しすぎない
        c.emit("smoke_poof_small").ramp(KEMURI).matte().at(at.add(0, 0.25, 0)).ring(0.35F, 0.3F).outward().lift(0.02F).speed(0.10F, 0.22F).drag(0.83F).life(12, 24).size(0.24F, 0.46F).alpha(0.62F, Curve.HOLD_FADE).burst(14);
        c.emit("smoke_poof_small").ramp(KEMURI).matte().at(mune).sphere(0.35F).outward().speed(0.05F, 0.14F).drag(0.84F).life(8, 15).size(0.18F, 0.34F).alpha(0.5F, Curve.HOLD_FADE).burst(8);
        for (String s : new String[] {"leaf_1", "leaf_2"}) c.emit(s).ramp(FxRamp.stops(0F, 0x24361A, 0.5F, 0x5F7F36, 1F, 0xC6D67E)).matte().tumble().at(mune).sphere(0.4F).outward().lift(0.03F).speed(0.06F, 0.18F).gravity(0.006F).drag(0.92F).turbulence(0.012F, 0.7F).life(26, 46).size(0.06F, 0.11F).burst(6);
        FxEngine.add(new Maruta(c, at, muki, yuka));
    }

    /** 飴色の抜け殻。背の真ん中から割れ、左右へ開いて剥がれ、薄片になって散る */
    private static void kara(FxContext c, Vec3 at, Vec3 muki) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        FxCapture g = FxCapture.entity(e, 1);
        if (g.isEmpty()) return;
        // 写した体は今の向きで立っている。抜けた時の向きへ戻す
        float ima = Mth.rotLerp(1, e.yBodyRotO, e.yBodyRot), moto = (float) (Mth.atan2(muki.z, muki.x) * Mth.RAD_TO_DEG) - 90, mawasi = ima - moto, take = e.getBbHeight();
        Vec3 mae = Vec3.directionFromRotation(0, ima), migi = new Vec3(-mae.z, 0, mae.x);
        FxStyle usu = FxStyle.ghost(g.texture).ramp(AME).heat(0.80F).glow(0.30F).bloom(0.08F).fresnel(0.55F, 0.4F), fuchi = FxStyle.ghost(g.texture).ramp(AME).heat(1.1F).glow(0.8F).bloom(0.3F).fresnel(1, 0.6F);
        for (int s = -1; s <= 1; s += 2) {
            int q = s;
            c.draw(24, (d, t, a) -> {
                float hiraku = CoreCurve.smooth((a - 2) / 9), ware = CoreCurve.smooth((a - 1) / 4), kie = CoreCurve.smooth((a - 9) / 14);
                // 割れ目は首の後ろから上下へ走る
                FxDraw.Eaten f = (x, y, z) -> {
                    double yo = (x * migi.x + z * migi.z) * q, us = x * mae.x + z * mae.z;
                    if (yo < -0.012) return 1;
                    float sen = us < 0.05 ? Mth.clamp(1 - (float) (yo / (0.05 + 0.10 * ware)), 0, 1) * Mth.clamp((ware * 1.5F - Math.abs(y / take - 0.78F)) * 4, 0, 1) : 0;
                    return Math.max(sen, kie * (0.55F + 0.45F * (1 - y / take)));
                };
                d.at(at).rotY(mawasi).move(migi.x * q * 0.30 * hiraku, -0.10 * hiraku * hiraku, migi.z * q * 0.30 * hiraku).rotY(-q * 26 * hiraku).captured(usu.alpha(0.80F * (1 - kie)), g, f).captured(fuchi.alpha(0.70F * (1 - kie)), g, f);
            });
        }
        c.after(2, () -> c.emit("light_sparkle").ramp(AME).glow(0.7F).bloom(0.3F).at(at.add(muki.scale(-0.25)).add(0, 1.3, 0)).sphere(0.2F).outward().speed(0.05F, 0.15F).drag(0.88F).life(6, 14).size(0.05F, 0.11F).burst(8));
        c.after(8, () -> c.emit("kinpaku").ramp(AME).glow(0.25F).bloom(0.05F).lit(0.6F).tumble().at(at.add(0, 1.0, 0)).box(0.45F, 0.8F, 0.35F).outward().speed(0.02F, 0.08F).gravity(0.008F).drag(0.94F).turbulence(0.008F, 0.6F).life(22, 44).size(0.03F, 0.075F).burst(26));
    }

    /** 上着を着た丸太。立ち、傾き、倒れて二度弾み、転がって、煙に戻る */
    private static final class Maruta extends FxNode {
        final FxContext c;
        final Vec3 at, muki;
        final double yuka;
        final FxModel m = new FxModel("jutsu/utsusemi_maruta");
        final FxStyle s;
        final float yaw, mawari;
        /** 倒れきる時 */
        final int taoreru;

        Maruta(FxContext c, Vec3 at, Vec3 muki, double yuka) {
            super(NOKORU);
            this.c = c;
            this.at = at;
            this.muki = muki;
            this.yuka = yuka;
            s = m.plain().soft(0);
            yaw = (float) Math.atan2(muki.x, muki.z) * Mth.RAD_TO_DEG;
            mawari = c.random.nextBoolean() ? 1 : -1;
            taoreru = TATU + 9 + (int) Math.round(Math.sqrt(Math.max(0, at.y - yuka) * 2 / 0.06));
        }

        @Override
        protected void tick() {
            if (age == taoreru || age == taoreru + 8) {
                boolean hatu = age == taoreru;
                Vec3 p = atama(0.4F).with(net.minecraft.core.Direction.Axis.Y, yuka);
                NkSounds.play(c.level, p, "ninpo.utsusemi.korogaru", hatu ? 1.0F : 0.5F, hatu ? 1 : 1.16F, 0.04F);
                c.emit("dust_kick").ramp(c.dustRamp(p)).matte().soft(0.4F).at(p.add(0, 0.08, 0)).box(0.8F, 0.05F, 0.8F).outward().lift(0.02F).speed(0.05F, 0.13F).drag(0.86F).life(12, 22).size(0.18F, 0.32F).alpha(0.65F, Curve.HOLD_FADE).burst(hatu ? 12 : 5);
                if (hatu) {
                    c.emit("rock_chip_3").ramp(KI).matte().at(p.add(0, 0.2, 0)).upward(60).speed(0.08F, 0.18F).gravity(0.03F).bounce(0.3F).life(16, 28).size(0.025F, 0.05F).burst(9);
                    FxScreen.shake(0.14F, 5, p, 9);
                }
            }
            if (age == NOKORU - 3) c.emit("smoke_poof_small").ramp(KEMURI).matte().at(atama(0).add(0, 0.05, 0)).box(0.7F, 0.15F, 0.7F).outward().speed(0.04F, 0.12F).drag(0.86F).life(12, 22).size(0.24F, 0.44F).alpha(0.7F, Curve.HOLD_FADE).burst(14);
        }

        /** 倒れる角度 */
        private float katamuki(float a) {
            float q = Mth.clamp((a - TATU) / (taoreru - TATU), 0, 1), h = a - taoreru;
            float hane = h > 0 && h < 8 ? 7 * Mth.sin(h / 8 * Mth.PI) : h >= 8 && h < 13 ? 2.2F * Mth.sin((h - 8) / 5 * Mth.PI) : 0;
            return 90 * q * q * q - hane + 3 * Mth.sin(a * 0.9F) * Mth.clamp(1 - a / TATU, 0, 1);
        }

        private Vec3 atama(float k) {
            float r = katamuki(Math.max(age, taoreru)) * Mth.DEG_TO_RAD;
            return at.add(muki.scale(-(R + (NAGASA * (1 + k)) * Mth.sin(r)))).add(0, 0.2, 0);
        }

        @Override
        public void render(FxDraw d, float a) {
            float r = katamuki(a), h = a - taoreru, koro = h > 0 ? 46 * CoreCurve.out(h / 26) * mawari : 0, deru = CoreCurve.back(Mth.clamp((a + 1) / 4, 0, 1));
            if (a > NOKORU - 2) return;
            // 足もとの縁を軸に、斬られた勢いで後ろへ倒れる
            double oti = Math.max(yuka, at.y - 0.03 * Math.max(0, a - 2) * Math.max(0, a - 2));
            float rad = r * Mth.DEG_TO_RAD, s_ = Mth.sin(rad), c_ = Mth.cos(rad);
            Vec3 naka = new Vec3(at.x, oti, at.z).add(muki.scale(R * (c_ - 1) - NAGASA * s_)).add(0, NAGASA * c_ + R * s_, 0).add(new Vec3(-muki.z, 0, muki.x).scale(koro * 0.0047));
            d.at(naka).rotY(yaw).rotX(-r).rotY(koro);
            m.draw(d, deru, s);
        }
    }

    // ------------------------------------------------------------ 蝉

    /** 割れ目から這い出した一匹。羽をふるわせ、輪を描いて空へ */
    private static void semi(FxContext c) {
        FxEngine.add(new Semi(c));
    }

    private static final class Semi extends FxNode {
        final FxContext c;
        final FxModel m = new FxModel("jutsu/utsusemi_semi");
        final FxStyle s;
        final Vec3 moto;
        final float w;

        Semi(FxContext c) {
            super(64);
            this.c = c;
            moto = c.pos.add(0, 1.62, 0);
            s = m.plain().soft(0).glow(0.15F);
            w = c.rand(0, 6.28F);
        }

        /** 初めの一秒は丸太のあった宙で羽化し、そのあと舞い上がる */
        private Vec3 iti(float a) {
            float q = Math.max(0, a - 9), r = 0.05F + 0.034F * q, an = w + q * 0.20F + 0.0016F * q * q;
            return moto.add(r * Mth.cos(an) + 0.03 * Mth.sin(a * 0.9F), 0.05 * Mth.sin(a * 0.5F) + 0.0024 * q * q + 0.012 * q, r * Mth.sin(an));
        }

        @Override
        protected void tick() {
            if (age == 8) NkSounds.play(c.level, iti(8), "ninpo.utsusemi.semi", 0.9F, 1, 0.03F);
            if (age > 9 && age % 3 == 0) c.emit("chakra_mote").ramp(AME).glow(0.7F).bloom(0.25F).at(iti(age)).sphere(0.03F).speed(0, 0.01F).gravity(0.001F).life(10, 18).size(0.02F, 0.045F).burst(1);
        }

        @Override
        public void render(FxDraw d, float a) {
            float deru = CoreCurve.smooth((a - 3) / 5), kie = Mth.clamp((64 - a) / 6, 0, 1);
            if (deru <= 0.01F) return;
            Vec3 p = iti(a), v = iti(a + 0.5F).subtract(iti(a - 0.5F));
            double h = Math.max(1.0E-4, v.horizontalDistance());
            d.at(p).rotY((float) Math.atan2(v.x, v.z) * Mth.RAD_TO_DEG).rotX((float) -Math.atan2(v.y, h) * Mth.RAD_TO_DEG * 0.7F).rotZ(a > 9 ? 16 : 0);
            m.draw(d, 0.95F * deru * kie, s);
            // 羽ばたきの残像
            if (a > 7) {
                FxStyle hane = FxStyle.glow().ramp(AME).glow(0.35F).bloom(0.1F).soft(0);
                for (int k = -1; k <= 1; k += 2) d.push().move(k * 0.10 * deru, 0.05 + 0.03 * Mth.sin(a * 5 + k), 0.02).rotZ(k * (18 + 30 * Mth.sin(a * 5))).rotX(-90).quad(hane.alpha(0.38F * kie), 0.10F * deru, 0.06F * deru).pop();
            }
        }
    }
}
