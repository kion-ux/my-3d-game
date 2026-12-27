package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.SunaByoubu.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 砂遁・砂屏風の見た目 */
final class SunaByoubuFx {
    private static final FxRamp SUNA = SunaNami.SUNA;
    /** 一枚の幅と高さ（ブロック） */
    private static final float HABA = 0.66F, TAKE = 2.18F;

    private SunaByoubuFx() {}

    static void register() {
        FxRegistry.registerEntity("saton/sunabyoubu/byoubu", (JutsuZone z) -> new Byoubu(z));
        FxRegistry.registerEntity("saton/sunabyoubu/nami", (JutsuZone z) -> new Nami(z));
        FxRegistry.register("saton/sunabyoubu/ukeru", SunaByoubuFx::ukeru);
    }

    private static Vec3 muki(float yaw) {
        return Vec3.directionFromRotation(0, yaw);
    }

    // ------------------------------------------------------------ 立つ・回る・倒れる

    private static final class Byoubu extends BodyFx<JutsuZone> {
        private final FxModel waku = new FxModel("jutsu/byoubu");
        private final FxStyle fuchi = waku.plain().lit(1).glow(0).bloom(0), e0 = FxStyle.sprite("byoubu_e").ramp(SUNA).glow(0).bloom(0).lit(1).soft(0).solid(true).edgeSoft(0.10F);
        private float yaw, yawO, hayasa, hayasaO, kuzure, kuzureO, mai = MAI, maiO = MAI;
        private int tatta, taoreta = -1;
        private FxGround g;

        Byoubu(JutsuZone z) {
            super(z);
            yaw = yawO = muke();
        }

        private float muke() {
            return Math.round(e.fxParam()) % 360;
        }

        @Override
        protected void update() {
            Entity who = e.owner();
            if (who == null) return;
            int code = Math.round(e.fxParam());
            boolean down = code >= 2520;
            yawO = yaw;
            hayasaO = hayasa;
            maiO = mai;
            float d = Mth.wrapDegrees(muke() - yaw), step = Mth.clamp(d * 0.42F, -34, 34);
            yaw += step;
            // 速く回る時は折りたたまれ、止まると開く
            hayasa = Mth.lerp(0.45F, hayasa, Math.min(1, Math.abs(step) / 22));
            mai = Mth.lerp(0.35F, mai, code % 2520 / 360);
            if (down && taoreta < 0) taoreta = 0;
            else if (!down && taoreta >= 0) {
                taoreta = -1;
                tatta = 0;
            }
            if (taoreta >= 0) taoreta++;
            else tatta++;
            if (age % 3 == 0 || g == null) g = FxGround.around(c.level, who.position(), 4);
            Vec3 at = who.position(), f = muki(yaw), r = new Vec3(-f.z, 0, f.x);
            boolean mine = FxAnchor.firstPerson(who);
            // 立ち上がる時と、立ち回る時に、裾から砂が流れる
            if (taoreta < 0 && !e.ending()) {
                int n = tatta < TATSU ? 7 : hayasa > 0.25F ? 6 : age % 3 == 0 ? 1 : 0;
                for (int i = 0; i < n; i++) {
                    Vec3 p = at.add(f.scale(KYORI)).add(r.scale(c.rand(-1.9F, 1.9F)));
                    p = new Vec3(p.x, g.height(p.x, p.z) + 0.05, p.z);
                    c.emit("sand_grain").ramp(SUNA).matte().heat(1.35F).at(p).sphere(0.1F).dir(r.scale(-Math.signum(step)).add(0, 0.4, 0), 40).speed(0.03F, 0.12F).gravity(0.02F).life(8, 16).size(0.03F, 0.07F).pickFrame().burst(2);
                }
                // 絵から零れ落ちる砂。薄くなるほど多い
                if (age % 2 == 0) {
                    float x = c.rand(-1.9F, 1.9F);
                    c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(at.add(f.scale(KYORI + 0.08)).add(r.scale(x)).add(0, c.rand(0.3F, mine ? 1.1F : 1.9F), 0)).sphere(0.05F).upward(180).speed(0, 0.02F).gravity(0.016F).life(10, 20).size(0.02F, 0.05F).pickFrame().burst(1 + Math.round((MAI - mai) * 0.5F));
                }
            }
            if (e.ending() && e.fade(1) < 0.7F) for (int i = 0; i < MAI; i++) {
                Vec3 p = at.add(f.scale(KYORI)).add(r.scale((i - 2.5) * 0.6));
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.35F).at(p.add(0, 1.8 * (1 - e.fade(1)), 0)).box(0.3F, 0.3F, 0.1F).upward(180).speed(0, 0.04F).gravity(0.026F).life(10, 20).size(0.03F, 0.09F).pickFrame().burst(4);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity who = e.owner();
            if (who == null || g == null) return;
            float t = Math.max(0, tatta - 1 + partial), fall = taoreta < 0 ? -1 : taoreta - 1 + partial, ya = Mth.rotLerp(partial, yawO, yaw), sp = Mth.lerp(partial, hayasaO, hayasa), usui = 1 - Mth.lerp(partial, maiO, mai) / MAI, fade = e.fade(partial);
            if (fall > TAOSU + 7) return;
            Vec3 at = who.getPosition(partial), f = muki(ya), r = new Vec3(-f.z, 0, f.x);
            // 自分の目からは、縁ごしに向こうが見える高さまで沈める
            float hikuku = FxAnchor.firstPerson(who) ? 0.92F : 0, ori = 24 + 44 * sp, kage = 0.92F;
            float w = HABA * Mth.cos(ori * Mth.DEG_TO_RAD);
            for (int i = 0; i < MAI; i++) {
                // 右から順に立つ
                float born = CoreCurve.back((t - i * 1.3F) / 6F), x = (i - (MAI - 1) / 2F) * w;
                if (born <= 0) continue;
                // 屏風は緩く弧を描いて、主を抱く
                Vec3 p = at.add(f.scale(KYORI - 0.075 * x * x)).add(r.scale(x));
                float y = (float) g.height(p.x, p.z), gone = CoreCurve.in(fade * 1.15F - 0.06F * Math.abs(i - 2.5F)), tao = fall < 0 ? 0 : CoreCurve.in(Mth.clamp((fall - 0.5F * Math.abs(i - 2.5F)) / (TAOSU - 1), 0, 1));
                int yama = i % 2 == 0 ? 1 : -1;
                float er = Mth.clamp(usui * 0.86F + gone + CoreCurve.smooth((fall - TAOSU) / 7F), 0, 1);
                d.at(p.x, y - hikuku - TAKE * (1 - born) - 0.7 * gone - 0.04, p.z).face(f).rotX(88 * tao).rotY(yama * ori);
                waku.draw(d, 1, fuchi.erode(Math.max(0, er * 1.25F - 0.55F)));
                // 絵。表と裏に同じ絵が透ける
                int koma = (int) (d.time() * 0.16F) & 3;
                float hi = 1.12F + 0.10F * yama;
                FxStyle s = e0.frame(MAI - 1 - i + MAI * koma + 0.01F).heat(hi * kage).erode(er);
                d.push().move(0, 2.10F * 0.5F + 0.03, 0.012).quad(s, 0.27F, 0.98F).pop();
                d.push().move(0, 2.10F * 0.5F + 0.03, -0.012).quad(s, 0.27F, 0.98F).pop();
            }
        }
    }

    // ------------------------------------------------------------ 受ける

    /** 当たった所の絵が円く崩れ、裏へ砂が押し出される */
    private static void ukeru(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x), p = who.position().add(f.scale(KYORI + 0.06)).add(r.scale(c.param(0, 0))).add(0, FxAnchor.firstPerson(who) ? 1.05 : 1.25, 0);
        float k = 0.6F + 0.8F * c.param(1, 0.4F);
        FxStyle wa = FxStyle.tile("flow", "noise").uvA(5, 1).ramp(SUNA).heat(1.35F).glow(0).bloom(0).lit(0.8F).edge(0, 0.4F);
        c.draw(10, (d, t, age) -> {
            float q = (0.15F + 0.85F * CoreCurve.out(t)) * k;
            d.at(p.add(f.scale(0.06))).standOn(f).ring(wa.erode(0.05F + 0.95F * t), q * 0.55F, q);
        });
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(p).sphere(0.2F * k).dir(f.add(0, 0.3, 0), 55).speed(0.06F, 0.22F).gravity(0.026F).life(12, 24).size(0.03F, 0.09F).pickFrame().burst(Math.round(26 * k));
        c.emit("smoke_sand").ramp(SUNA).matte().at(p).sphere(0.2F * k).dir(f, 60).speed(0.02F, 0.08F).drag(0.88F).life(12, 22).size(0.3F * k, 0.65F * k).alpha(0.65F, Curve.HOLD_FADE).burst(4);
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.3F).at(p.add(0, -0.3, 0)).box(0.35F, 0.5F, 0.35F).upward(180).speed(0, 0.03F).gravity(0.02F).life(12, 22).size(0.03F, 0.07F).pickFrame().after(2).rate(6, 9);
    }

    // ------------------------------------------------------------ 倒れた屏風の、低い波

    /** 折れ目の形を残したまま走る波。山折りの所が高く、谷折りの所が先に立つ */
    private static final class Nami extends BodyFx<JutsuZone> {
        private final FxStyle s = FxStyle.tile("noise", "flow").uvA(6, 2).uvB(4, 1.5F).scrollB(0, -0.05F).calm(0.6F).ramp(SUNA).solid(true).glow(0).bloom(0).lit(0.95F).soft(0).edgeSoft(0.35F), shibuki = FxStyle.tile("flow", "noise").uvA(5, 1).scrollA(0.03F, 0).ramp(SUNA).heat(1.5F).glow(0).bloom(0).lit(0.8F).edgeSoft(0.3F);
        private FxGround g = FxGround.around(c.level, e.position(), 7);
        private Vec3 f = Vec3.ZERO, was = e.position();

        Nami(JutsuZone z) {
            super(z);
            FxScreen.shake(0.35F, 8, z.position(), 16);
        }

        @Override
        protected void update() {
            Vec3 go = e.position().subtract(was).multiply(1, 0, 1);
            if (go.lengthSqr() > 1e-3) f = go.normalize();
            was = e.position();
            if (age % 2 == 0) g = FxGround.around(c.level, e.position().add(f.scale(1)), 7);
            if (f == Vec3.ZERO || e.fade(1) > 0.6F) return;
            Vec3 r = new Vec3(-f.z, 0, f.x);
            for (int i = 0; i < 5; i++) {
                float x = c.rand(-2.2F, 2.2F);
                Vec3 p = e.position().add(r.scale(x)).add(f.scale(0.9));
                p = new Vec3(p.x, g.height(p.x, p.z) + 0.6, p.z);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(p).sphere(0.2F).dir(f.add(0, 0.8, 0), 26).speed(0.15F, 0.4F).gravity(0.032F).life(10, 22).size(0.03F, 0.10F).streak(1.2F).pickFrame().burst(4);
                if (i < 2) c.emit("smoke_sand").ramp(SUNA).matte().at(p.subtract(f.scale(1.4)).add(0, -0.4, 0)).sphere(0.3F).dir(f, 40).speed(0.03F, 0.10F).drag(0.9F).life(14, 26).size(0.5F, 1.0F).alpha(0.6F, Curve.HOLD_FADE).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (f == Vec3.ZERO) return;
            Vec3 at = e.at(partial), r = new Vec3(-f.z, 0, f.x);
            float t = Math.max(0, age - 1 + partial), k = e.fxScale(), fade = e.fade(partial), up = CoreCurve.back((t + 1) / 5F) * (1 - 0.8F * CoreCurve.smooth(fade)), er = CoreCurve.smooth(fade * 1.1F);
            d.at(at.x, at.y, at.z).cloth(s, 36, 18, (u, v, o) -> nami(o, at, r, u, v, t, k, up, er, 0));
            d.at(at.x, at.y, at.z).cloth(shibuki, 36, 3, (u, v, o) -> nami(o, at, r, u, 0.60F + 0.13F * v, t, k, up, Math.max(er, 0.15F + 0.75F * v), 0.05F + 0.24F * v));
        }

        private void nami(FxDraw.Node o, Vec3 at, Vec3 r, float u, float v, float t, float k, float up, float er, float uki) {
            float x = (u - 0.5F) * 2, fold = Math.abs(((u * MAI) % 2) - 1), hashi = CoreCurve.smooth((1 - Math.abs(x)) * 5);
            // v: 0=尾 → 0.62=峰 → 1=足もと
            float saki = v < 0.62F ? v / 0.62F : 1 - (v - 0.62F) / 0.38F, h = (0.55F + 0.62F * fold) * k * up * (0.35F + 0.65F * hashi) * (float) Math.pow(saki, v < 0.62F ? 1.7 : 0.75);
            double z = Mth.lerp(v, -2.7F, 0.75F) * k + (v > 0.45F ? 0.55 * CoreCurve.smooth((v - 0.45F) / 0.2F) * (v < 0.72F ? 1 : 1 - (v - 0.72F) / 0.28F) : 0) - 0.5 * (1 - fold) + 0.35;
            double px = r.x * -x * -2.35 * k + f.x * z, pz = r.z * -x * -2.35 * k + f.z * z, yuka = g.height(at.x + px, at.z + pz) - at.y;
            o.set((float) px, (float) yuka + h + uki + 0.02F, (float) pz);
            // 面には、屏風の波の筋が残っている
            o.heat = 0.86F + 0.14F * Mth.sin(v * 34 - t * 0.9F + 2.5F * fold) + 0.22F * (fold - 0.5F) + (v > 0.56F && v < 0.68F ? 0.30F : 0) - (v > 0.70F ? 0.24F : 0);
            o.erode = Mth.clamp(er + 0.8F * CoreCurve.smooth((0.14F - v) / 0.14F) + 0.5F * (1 - hashi), 0, 1);
        }
    }
}
