package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Shouryouuma.*;

/**
 * 口寄せ・精霊馬の見た目。
 * 題: 盆の迎え火。流れ: 胡瓜の馬と茄子の牛を置く(4) → 麻幹に火(8) → 煙が横へ流れ、胡瓜が見る間に大馬へ育つ(13) → 七騎の棹立ち(19) → 横一列で駆け抜ける(31〜53)
 * → 残っていれば折り返す(64) → 馬を降りて一礼 → 茄子が大牛に育ち、大将を揺らして夕焼け色の道を帰る。
 * 見せ場: 夕日を背にした七本の槍と、最後のゆっくりした背中。
 */
public final class ShouryouumaFx {
    private static final FxRamp SENZO = FxRamp.stops(0F, 0x0E1628, 0.28F, 0x2A4468, 0.55F, 0x6690B0, 0.8F, 0xBEDCE0, 1F, 0xF8FFF6);
    private static final FxRamp KEMURI = FxRamp.stops(0F, 0x5C4E56, 0.35F, 0x94868A, 0.7F, 0xCEC2BC, 1F, 0xF6EEE2);
    private static final FxRamp HONO = FxRamp.stops(0F, 0x4A140C, 0.3F, 0xC04A1C, 0.6F, 0xF6963A, 0.85F, 0xFFD88A, 1F, 0xFFFBE4);
    private static final FxRamp YUU = FxRamp.stops(0F, 0x7A2E2A, 0.35F, 0xD06A3A, 0.65F, 0xF4A65C, 1F, 0xFFE6B0);
    private static final FxRamp KYUURI = FxRamp.stops(0F, 0x0E2A16, 0.4F, 0x2C6A2E, 0.75F, 0x9AC45A, 1F, 0xE8F6B0);
    private static final SkyTone TASOGARE = SkyTone.of(0x2C2C54, 0xB4685C, 0xF6B868).glow(0xFFD490, 0.40F).cloud(0.40F, 0x6A4A62, 0xF8C08A).land(0xF2C49A, 0.30F, 0.18F);
    private static final Kage TUKI = Kage.of(0xF4BE72, 0x1E1420, 0xC2402A, 2).then(0x241826, 0xF8D090, 0xFFFFFF, 1);
    /** 模型の 16px を何ブロックにするか */
    private static final float UMA = 1.30F, USI = 1.85F, TIISAI = 0.20F;
    private static final int REI = 46, KAERU = 40, OWARI = 150;
    private static final Map<Integer, Jin> IMA = new HashMap<>();

    private ShouryouumaFx() {}

    public static void register() {
        Tuti.oku();
        FxRegistry.register("kuchiyose/shouryouuma/oku", c -> {
            if (!(c.entity() instanceof LivingEntity me)) return;
            Jin old = IMA.get(me.getId());
            if (old != null) old.kill();
            IMA.put(me.getId(), FxEngine.add(new Jin(c, me)));
        });
        FxRegistry.register("kuchiyose/shouryouuma/ori", c -> {
            Jin j = ima(c);
            if (j != null) j.ori = j.t + ORI - (KAKERU + HASIRI + 3);
        });
        FxRegistry.register("kuchiyose/shouryouuma/kaeri", c -> {
            Jin j = ima(c);
            if (j != null) j.kaeru();
        });
        FxRegistry.register("kuchiyose/shouryouuma/tuku", ShouryouumaFx::tuku);
    }

    private static Jin ima(FxContext c) {
        return c.entity() == null ? null : IMA.get(c.entity().getId());
    }

    private static final class Ki {
        final FxModel uma = new FxModel("jutsu/kyuuri_uma"), hito = new FxModel("jutsu/senzo").play("senzo/kisei");
        final FxStyle umaS = uma.plain(), umaK = uma.skin(KEMURI).glow(0.05F).lit(0.5F), hitoS = hito.skin(SENZO).glow(0.12F).bloom(0.12F).lit(0.35F).alpha(0.86F);
        double yoko, okure, y, yO;
        Vec3 ho, hoO;
        boolean tuita;
        int deru;
    }

    private static final class Jin extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final Ki[] ki = new Ki[KI];
        final FxModel ko = new FxModel("jutsu/kyuuri_uma"), nasu = new FxModel("jutsu/nasu_ushi");
        final FxStyle koS = ko.plain(), nasuS = nasu.plain(), nasuK = nasu.skin(KEMURI).glow(0.05F).lit(0.5F),
            ato = FxStyle.tile("slash", "noise").uvA(1, 1).ramp(SENZO).glow(0.25F).bloom(0.2F).lit(0.2F).edge(0.05F, 0.4F), tomosi = FxStyle.glow().ramp(HONO).glow(0.9F).bloom(0.8F);
        final FxPath michi = new FxPath();
        final Vec3 moto, f, s, umaOki, nasuOki, hiOki;
        final double mato;
        int t, ori = -1, kaeri = -1;
        /** 帰る所と、向き */
        double owariS;
        double usiY;

        Jin(FxContext c, LivingEntity me) {
            super(-1);
            this.c = c;
            this.me = me;
            f = c.dir.multiply(1, 0, 1).normalize();
            s = new Vec3(-f.z, 0, f.x);
            moto = c.target;
            mato = c.param(0, 14);
            Vec3 o = c.pos.add(f.scale(1.15));
            umaOki = tiheni(o.add(s.scale(0.34)));
            nasuOki = tiheni(o.add(s.scale(-0.40)).add(f.scale(0.10)));
            hiOki = tiheni(o.add(f.scale(0.55)));
            for (int i = 0; i < KI; i++) {
                Ki k = ki[i] = new Ki();
                int m = Math.abs(i - KI / 2);
                k.yoko = (i - KI / 2) * AIDA;
                k.okure = m * 0.45 + c.rand(0, 0.3F);
                k.deru = DERU + Math.round(m * 1.4F);
                k.y = k.yO = jimen(moto.add(s.scale(k.yoko)), moto.y);
            }
            butai();
        }

        private Vec3 tiheni(Vec3 p) {
            return new Vec3(p.x, jimen(p, c.pos.y), p.z);
        }

        private double jimen(Vec3 p, double y) {
            double g = Targets.groundY(c.level, p.x, y + 0.6, p.z, 3, 5);
            return Double.isNaN(g) ? y : g;
        }

        private void butai() {
            Stage.sky(moto.add(f.scale(10)).add(0, 6, 0), 90, TASOGARE, 14, KAKERU + HASIRI + 60, 40).glowAt(() -> moto.add(f.scale(80)).add(0, 7, 0));
            if (!c.mine()) return;
            CutList l = CutList.of(me, JutsuRank.A);
            // 一: 地べたの二つの飾りと、小さな火
            l.cut(17).from(() -> hiOki.add(f.scale(1.5)).add(s.scale(1.1)).add(0, 0.35, 0)).to(() -> hiOki.add(f.scale(1.9)).add(s.scale(1.6)).add(0, 0.55, 0)).look(() -> hiOki.add(f.scale(-0.5)).add(0, 0.30, 0)).lookTo(() -> hiOki.add(f.scale(-0.4)).add(0, 0.9, 0)).fov(-0.10F, 0.06F).roll(-4, 0).free();
            // 二: 正面の地べたから、七騎の棹立ち
            l.cut(KAKERU + 2 - 17).from(() -> moto.add(f.scale(9.4)).add(s.scale(-2.8)).add(0, 0.55, 0)).to(() -> moto.add(f.scale(8.0)).add(s.scale(-1.4)).add(0, 0.75, 0)).look(() -> moto.add(0, 1.9, 0)).lookTo(() -> moto.add(0, 2.5, 0)).fov(0.24F, 0.32F).roll(3, -2).free().wipe(Sakuga.Wipe.HARAI, 6, 0x2A1A22);
            // 三: 列の斜め後ろを追う
            l.cut(HASIRI + 1).from(() -> sin().add(f.scale(-7.5)).add(s.scale(5.4)).add(0, 3.0, 0)).to(() -> sin().add(f.scale(-3.2)).add(s.scale(8.4)).add(0, 2.2, 0)).look(() -> sin().add(f.scale(1.5)).add(0, 1.7, 0)).fov(0.26F, 0.34F).roll(-4, 2).free();
            l.gaze(2, 4, () -> hiOki, 0.6F).gaze(DERU + 2, 6, () -> moto.add(0, 2.3, 0), 0.7F, -2, 0).gaze(KAKERU, 6, () -> moto.add(f.scale(mato)).add(0, 1.2, 0), 0.8F, 2, 0.15F).gaze(KAKERU + HASIRI + 6, 8, null, 0);
            l.play();
        }

        /** 列の芯 */
        private Vec3 sin() {
            float p = kizami();
            Vec3 q = moto.add(f.scale(susunda(t + p)));
            return new Vec3(q.x, Mth.lerp(p, ki[KI / 2].yO, ki[KI / 2].y), q.z);
        }

        private static float kizami() {
            return net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        }

        private double susunda(float a) {
            if (ori >= 0 && a >= ori) return susumi(HASIRI + 7) - susumi(a - ori);
            return a < KAKERU ? 0 : susumi(a - KAKERU);
        }

        /** 0=行き 1=折り返し。間は向きを変える */
        private float muki(float a) {
            if (ori < 0) return 0;
            return 180 * CoreCurve.smooth((a - ori + 9) / 8F);
        }

        void kaeru() {
            if (kaeri >= 0) return;
            kaeri = t;
            owariS = susunda(t);
            usiY = jimen(moto.add(f.scale(owariS)), ki[KI / 2].y);
            for (Ki k : ki) k.hito.play("senzo/rei");
        }

        // -------------------------------------------------------- 毎tick

        @Override
        protected void tick() {
            t++;
            if (kaeri < 0 && t > ORI + HASIRI + 40 || kaeri >= 0 && t > kaeri + OWARI) {
                kill();
                IMA.remove(me.getId(), this);
                return;
            }
            if (t == OKU) {
                for (Vec3 p : new Vec3[]{umaOki, nasuOki}) c.emit("dust_kick").ramp(Tuti.iro(c, p)).matte().soft(0.3F).at(p.add(0, 0.03, 0)).ring(0.12F, 0.1F).outward().speed(0.02F, 0.05F).drag(0.85F).life(7, 11).size(0.07F, 0.13F).burst(4);
            }
            boolean moeru = t >= HI && (kaeri < 0 || t < kaeri + 60);
            if (moeru) {
                c.emit("fire_tongue").ramp(HONO).glow(0.3F).bloom(0.5F).at(hiOki.add(0, 0.12, 0)).sphere(0.12F).dir(new Vec3(0, 1, 0), 12).speed(0.02F, 0.06F).drag(0.92F).life(7, 12).size(0.09F, 0.19F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(t < DERU ? 3 : 1);
                if (t % 3 == 0) c.emit("smoke_trail").ramp(KEMURI).matte().soft(0.4F).at(hiOki.add(0, 0.35, 0)).sphere(0.05F).dir(new Vec3(0, 1, 0), 10).speed(0.03F, 0.06F).drag(0.96F).turbulence(0.006F, 0.4F).life(26, 40).size(0.10F, 0.20F).sizeCurve(Curve.of(0, 0.4F, 1, 1.6F)).erode(Curve.of(0, 0.15F, 0.4F, 0.4F, 1, 1)).burst(1);
            }
            // 迎え火の煙が地を這って横へ流れ、列になる
            if (t >= HI + 2 && t < DERU + 6) {
                double r = (t - HI - 1) / 9.0 * AIDA * 3.4;
                for (int q = -1; q <= 1; q += 2) {
                    Vec3 p = moto.add(s.scale(q * r));
                    c.emit("smoke_billow").ramp(KEMURI).matte().soft(0.8F).at(new Vec3(p.x, jimen(p, moto.y) + 0.35, p.z)).sphere(0.5F).dir(s.scale(q).add(0, 0.25, 0), 25).speed(0.05F, 0.14F).lift(0.008F).drag(0.90F).life(20, 32).size(0.55F, 1.0F).sizeCurve(Curve.of(0, 0.4F, 0.3F, 1, 1, 1.3F)).erode(Curve.of(0, 0.05F, 0.4F, 0.35F, 1, 1)).rotation(-40, 40).burst(2);
                }
            }
            double v = susunda(t) - susunda(t - 1);
            for (int i = 0; i < KI; i++) {
                Ki k = ki[i];
                k.yO = k.y;
                if (t == k.deru) sodatu(k);
                if (t == TATU + Math.abs(i - KI / 2)) k.uma.play("kyuuri_uma/saodati");
                if (t == KAKERU - 1 || t == ori) k.uma.play("kyuuri_uma/kakeru");
                if (kaeri >= 0) continue;
                double g = susunda(t) - k.okure * Math.min(1, Math.abs(v) + 0.3) * (ori >= 0 && t >= ori ? -1 : 1);
                Vec3 p = moto.add(f.scale(g)).add(s.scale(k.yoko));
                double y = jimen(p, k.y);
                k.y += Mth.clamp(y - k.y, -0.55, 0.9);
                // 的の手前で突く
                boolean iti = t >= KAKERU && ori < 0 && !k.tuita && g > mato - 5.5 - Math.abs(v) * 2;
                if (iti) {
                    k.tuita = true;
                    k.hito.play("senzo/tuku");
                } else if (ori >= 0 && t == ori + 5 + i % 3) k.hito.play("senzo/tuku");
                if (Math.abs(v) > 0.4 && (t + i) % 2 == 0) {
                    Vec3 q = new Vec3(p.x, k.y + 0.1, p.z);
                    c.emit("dust_kick").ramp(Tuti.iro(c, q)).matte().soft(0.5F).at(q).sphere(0.35F).dir(f.scale(-Math.signum(v)).add(0, 0.5, 0), 30).speed(0.06F, 0.20F).drag(0.87F).life(12, 20).size(0.26F, 0.55F).erode(Curve.of(0, 0.05F, 0.4F, 0.3F, 1, 1)).burst(2);
                    c.emit("rock_pebble").ramp(Tuti.iro(c, q)).matte().at(q).sphere(0.3F).dir(f.scale(-Math.signum(v)).add(0, 1.1, 0), 30).speed(0.12F, 0.30F).gravity(0.045F).life(10, 18).size(0.04F, 0.09F).playSpeed().randomStart().burst(1);
                }
            }
            if (c.mine() && (t > KAKERU && t < KAKERU + HASIRI || ori >= 0 && t > ori && t < ori + HASIRI)) FxScreen.shake(0.16F, 3, moto.add(f.scale(susunda(t))), 26);
            if (kaeri >= 0) kaerimiti();
        }

        private void sodatu(Ki k) {
            Vec3 p = new Vec3(moto.x, k.y, moto.z).add(s.scale(k.yoko));
            c.emit("smoke_poof").ramp(KEMURI).matte().soft(0.6F).at(p.add(0, 0.7, 0)).sphere(0.6F).outward().speed(0.06F, 0.16F).lift(0.012F).drag(0.87F).life(16, 26).size(0.45F, 0.85F).erode(Curve.of(0, 0.08F, 0.4F, 0.3F, 1, 1)).rotation(-40, 40).burst(4);
            c.emit("wind_leaf").ramp(KYUURI).matte().at(p.add(0, 0.9, 0)).sphere(0.4F).outward().lift(0.10F).speed(0.05F, 0.14F).drag(0.92F).gravity(0.012F).life(14, 24).size(0.12F, 0.22F).tumble().burst(3);
        }

        private void kaerimiti() {
            int a = t - kaeri;
            Vec3 e = moto.add(f.scale(owariS));
            if (a == REI - 8) {
                for (Ki k : ki) {
                    Vec3 p = new Vec3(e.x, k.y, e.z).add(s.scale(k.yoko));
                    c.emit("smoke_poof_small").ramp(KEMURI).matte().soft(0.4F).at(p.add(0, 0.6, 0)).sphere(0.4F).outward().speed(0.03F, 0.08F).lift(0.012F).drag(0.9F).life(14, 24).size(0.25F, 0.45F).erode(Curve.of(0, 0.1F, 1, 1)).burst(4);
                }
            }
            if (a == KAERU) {
                c.emit("smoke_billow").ramp(KEMURI).matte().soft(0.8F).at(new Vec3(e.x, usiY + 0.8, e.z)).sphere(1.2F).outward().speed(0.05F, 0.14F).lift(0.010F).drag(0.9F).life(20, 34).size(0.6F, 1.1F).erode(Curve.of(0, 0.05F, 0.4F, 0.35F, 1, 1)).rotation(-40, 40).burst(9);
                nasu.play("nasu_ushi/ayumu");
                ki[KI / 2].hito.play("senzo/yurari");
                for (int i = 0; i < KI; i++) if (i != KI / 2) ki[i].hito.play("senzo/ayumi");
            }
            // 精霊蜻蛉のような火の粉
            if (a > KAERU && a < OWARI - 30 && a % 3 == 0) {
                Vec3 u = usi(1);
                c.emit("light_sparkle").ramp(YUU).glow(0.8F).bloom(0.7F).at(u.add(0, 1.6, 0)).box(5F, 1.6F, 5F).dir(new Vec3(0, 1, 0), 60).speed(0.01F, 0.03F).turbulence(0.012F, 0.3F).life(24, 40).size(0.05F, 0.10F).burst(1);
            }
        }

        /** 牛の居る所。ゆっくり、夕日の方へ */
        private Vec3 usi(float p) {
            float a = Math.max(0, t + p - kaeri - KAERU - 6);
            Vec3 q = moto.add(f.scale(owariS + a * 0.055));
            return new Vec3(q.x, usiY, q.z);
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p;
            if (a < OKU - 1) return;
            float oku = CoreCurve.back(Mth.clamp((a - OKU + 1) / 2.5F, 0, 1));
            // 小さな飾り。胡瓜は、大馬になる前にぶるぶる震える
            if (a < DERU + 2) {
                float hue = a > HI ? Mth.sin(a * 5.3F) * Math.min(7, (a - HI) * 1.8F) : 0, k = 1 + 0.8F * CoreCurve.smooth((a - DERU + 2) / 4F);
                ko.draw(d.at(umaOki.add(0, 0.25 * (1 - oku), 0)).face(f).rotZ(hue), TIISAI * k, koS.erode(CoreCurve.smooth((a - DERU) / 2F)));
            }
            if (kaeri < 0 || a < kaeri + KAERU) {
                float hue = kaeri >= 0 && a > kaeri + KAERU - 10 ? Mth.sin(a * 4.7F) * 6 : 0;
                nasu.draw(d.at(nasuOki.add(0, 0.25 * (1 - oku), 0)).face(f).rotZ(hue), TIISAI, nasuS.erode(0));
            }
            if (kaeri < 0) for (int i = 0; i < KI; i++) kiba(d, i, a, p);
            else kaeru(d, a, p);
        }

        /** 駆ける一騎 */
        private void kiba(FxDraw d, int i, float a, float p) {
            Ki k = ki[i];
            float x = a - k.deru;
            if (x <= 0) return;
            float o = CoreCurve.back(Mth.clamp(x / 6F, 0, 1)), yure = x < 9 ? Mth.sin(x * 3.1F) * 5 * (1 - x / 9F) : 0;
            double v = Math.abs(susunda(a) - susunda(a - 1));
            Vec3 q = moto.add(f.scale(susunda(a) - k.okure * Math.min(1, v + 0.3) * (ori >= 0 && a >= ori ? -1 : 1))).add(s.scale(k.yoko));
            q = new Vec3(q.x, Mth.lerp(p, k.yO, k.y), q.z);
            float m = muki(a);
            d.at(q).face(f).rotY(m).rotZ(yure);
            k.uma.draw(d, UMA * Math.max(0.08F, o), k.umaS.erode(0));
            if (x < 5) k.uma.draw(d, UMA * Math.max(0.08F, o) * 1.004F, k.umaK.erode(x / 5F));
            Vec3 kura = k.uma.at("kura");
            if (kura == null || x < 3) return;
            float deru = CoreCurve.smooth((x - 3) / 7F);
            d.at(kura).face(f).rotY(m).move(0, -12.4F / 16F * UMA, 0);
            k.hito.draw(d, UMA, k.hitoS.erode(1 - 0.94F * deru));
            hi(d, k, deru);
            // 穂先の尾
            Vec3 h = k.hito.at("ho");
            if (h != null && v > 0.35) {
                michi.clear();
                Vec3 back = f.scale(m > 90 ? 1 : -1);
                for (int n = 0; n <= 6; n++) michi.add(h.add(back.scale((1 - n / 6.0) * Math.min(3.4, v * 2.6))), 0.07F * n / 6F);
                d.ribbon(ato.erode(0.15F), michi);
            }
        }

        /** 面頬の奥の灯 */
        private void hi(FxDraw d, Ki k, float w) {
            Vec3 at = k.hito.at("atama");
            if (at != null) d.billboard(tomosi.alpha(0.55F * w), at.add(0, 0.22, 0), 0.34F + 0.03F * Mth.sin(d.time() * 0.6F), 0);
        }

        /** 馬を降り、一礼し、茄子の牛で帰る */
        private void kaeru(FxDraw d, float a, float p) {
            float x = a - kaeri, usu = CoreCurve.smooth((x - (OWARI - 46)) / 40F);
            Vec3 e = moto.add(f.scale(owariS)), me0 = me.getPosition(p);
            for (int i = 0; i < KI; i++) {
                Ki k = ki[i];
                Vec3 q = new Vec3(e.x, k.y, e.z).add(s.scale(k.yoko));
                float m = muki(a), kie = CoreCurve.smooth((x - 2) / 9F);
                if (kie < 1) k.uma.draw(d.at(q).face(f).rotY(m), UMA * (1 - 0.6F * kie), k.umaS.erode(kie));
                boolean taisho = i == KI / 2;
                Vec3 mu = me0.subtract(q).multiply(1, 0, 1);
                Vec3 mae = mu.lengthSqr() < 1 ? f.scale(-1) : mu.normalize();
                if (x < KAERU + 6) {
                    float ori = CoreCurve.smooth(x / 7F);
                    d.at(q.add(0, 0.95 * (1 - ori), 0)).face(mae);
                    k.hito.draw(d, UMA, k.hitoS.erode(taisho ? 0.06F + 0.94F * CoreCurve.smooth((x - KAERU) / 6F) : 0.06F));
                    hi(d, k, 1);
                } else if (!taisho) { // 牛の両脇を歩いて、薄れていく
                    float ar = x - KAERU - 6;
                    Vec3 w = q.add(f.scale(ar * 0.055)).add(s.scale(-Math.signum(k.yoko) * Math.min(0.5, ar * 0.01)));
                    float u = CoreCurve.smooth((ar - 18 - 7 * Math.abs(i - KI / 2)) / 34F);
                    if (u >= 1) continue;
                    d.at(w).face(mae).rotY(Mth.wrapDegrees((float) kaku(mae, f)) * CoreCurve.smooth(ar / 10F));
                    k.hito.draw(d, UMA, k.hitoS.erode(0.06F + 0.94F * u));
                    hi(d, k, 1 - u);
                }
            }
            if (x < KAERU) return;
            float o = CoreCurve.back(Mth.clamp((x - KAERU) / 9F, 0, 1));
            Vec3 u = usi(p);
            // 夕焼け色の道
            for (int n = 0; n < 4; n++) {
                float w = CoreCurve.smooth((x - KAERU - 4 - n * 5) / 14F) * (1 - usu);
                if (w > 0) d.decal(FxStyle.sprite("light_streak").ramp(YUU).glow(0.35F).bloom(0.2F).alpha(0.55F * w), new Vec3(e.x, usiY, e.z).add(f.scale(1.5 + n * 3.2)), 3.4F, (float) (Mth.atan2(-f.z, f.x) * Mth.RAD_TO_DEG), 1.2F);
            }
            nasu.draw(d.at(u).face(f), USI * Math.max(0.1F, o), nasuS.erode(usu));
            if (x < KAERU + 6) nasu.draw(d.at(u).face(f), USI * Math.max(0.1F, o) * 1.004F, nasuK.erode((x - KAERU) / 6F));
            Vec3 kura = nasu.at("kura");
            if (kura != null && x > KAERU + 4) {
                Ki k = ki[KI / 2];
                d.at(kura).face(f).move(0, -12.0F / 16F * UMA, 0);
                k.hito.draw(d, UMA, k.hitoS.erode(0.06F + 0.94F * Math.max(usu, 1 - CoreCurve.smooth((x - KAERU - 4) / 7F))));
                hi(d, k, (1 - usu) * CoreCurve.smooth((x - KAERU - 6) / 6F));
            }
        }

        /** a から b へ、+Y まわりに何度回すか */
        private static double kaku(Vec3 a, Vec3 b) {
            return (Math.atan2(b.x, b.z) - Math.atan2(a.x, a.z)) * Mth.RAD_TO_DEG;
        }
    }

    // ------------------------------------------------------------ 槍が抜ける

    private static void tuku(FxContext c) {
        Vec3 at = c.target, f = c.dir;
        if (c.mine() && c.param(0, 0) > 0.5F) {
            Stage.kage(TUKI, () -> at);
            c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 4, 5, 0x221624, 0xF6D8A8));
        }
        FxStyle yari = FxStyle.tile("slash", "noise").uvA(1, 1).ramp(SENZO).glow(0.35F).bloom(0.4F).lit(0.2F).edge(0.04F, 0.3F), wa = FxStyle.brushRing(0.85F, 0.09F).ramp(KEMURI).glow(0.1F).lit(0.5F);
        c.draw(9, (d, t, age) -> {
            float g = CoreCurve.out(age / 3F), er = CoreCurve.smooth((age - 1.5F) / 7.5F);
            d.beam(yari.erode(0.05F + 0.95F * er), at.subtract(f.scale(2.2 - 1.6 * g)), at.add(f.scale(0.4 + 3.4 * g)), 0.34F * (1 - 0.5F * er));
            d.at(at).face(f).quad(wa.brush(1, 0.3F).erode(0.1F + 0.9F * t), 0.5F + 1.3F * CoreCurve.out(t), 0.5F + 1.3F * CoreCurve.out(t));
        });
        for (int i = 1; i <= 3; i++) c.emit("ink_splash_" + i).ramp(SENZO).glow(0.05F).lit(0.5F).at(at).sphere(0.2F).dir(f, 34).speed(0.16F, 0.40F).drag(0.84F).life(8, 14).size(0.35F, 0.7F).rotation(-180, 180).erode(Curve.of(0, 0.05F, 0.4F, 0.3F, 1, 1)).burst(1);
        FxScreen.shake(0.45F, 7, at, 20);
    }
}
