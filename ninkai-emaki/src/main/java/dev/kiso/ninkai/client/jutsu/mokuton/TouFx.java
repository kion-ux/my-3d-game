package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.Gojuunotou.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 五重塔・心柱の見た目。
 * 題: 宮大工の槌音と、逢魔が時の塔。朱の柱、白壁、檜皮の屋根、金の相輪。
 * 流れ: 墨縄が地に弾かれ、槌音三つ(3・8・13) → 部材が空から飛んで一層ずつ嵌まる(13・24・33・40・46) → 相輪が載る(53) → 静けさ
 *       → 心柱が抜けて落ちる(61-65) → 塔が根元から外へほどけ、五重の花びらを持つ木の蓮が咲く(68-80) → 葉になって散る(92-)。
 * 見せ場: 塔の中から見上げる井桁の吹き抜けに、心柱が吊り下りてくる1枚と、金の相輪を蕊にした大蓮の1枚。
 */
final class TouFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 層ごとの大きさ、一層の高さ（ブロック）、基壇の高さ、心柱の柱だけの長さ */
    private static final float[] S = {1, 0.90F, 0.81F, 0.72F, 0.64F};
    private static final float SOU_H = 54 / 16F, KIDAN = 11 / 16F, HASHIRA = 150 / 16F;
    private static final float TSURI = KIDAN + SOU_H * 4.07F + 0.62F - HASHIRA, SHIZUMU = -1.1F;
    /** 蓮の花びら: 層ごとの傾き・大きさ・付け根の半径・高さ */
    private static final float[] KATAMUKI = {76, 60, 45, 30, 13}, OOKISA = {1.5F, 1.38F, 1.22F, 1.05F, 0.86F}, NEMOTO = {1.0F, 0.94F, 0.88F, 0.78F, 0.69F};
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x0A0606, 0.45F, 0x2A0E0A, 0.8F, 0xA83018, 1F, 0xF08050);
    private static final FxRamp KIKUZU = FxRamp.stops(0F, 0x3A2416, 0.4F, 0x8A5C34, 0.75F, 0xD0A060, 1F, 0xF8E4B0);
    private static final FxRamp KIN = FxRamp.stops(0F, 0x4A2808, 0.35F, 0xB87420, 0.65F, 0xF0C04A, 0.88F, 0xFFECA8, 1F, 0xFFFDF0);
    private static final FxRamp NE = FxRamp.stops(0F, 0x6A4A18, 0.4F, 0xD8A848, 0.75F, 0xFFE8A8, 1F, 0xFFFFFF);
    /** 朱から若葉までの、塔が変わった葉の色 */
    private static final FxRamp SHU_HA = FxRamp.stops(0F, 0x4A0E0C, 0.35F, 0xB8341C, 0.65F, 0xF07A48, 0.88F, 0xFFD090, 1F, 0xFFF8E0);
    /** 逢魔が時: 藍の天に、低く残る橙 */
    private static final SkyTone OUMA = SkyTone.of(0x141C48, 0x5A5290, 0xF6B06C).cloud(0.45F, 0x3A3468, 0xFFC890).streak(0xFFD8A0, 0.22F).glow(0xFFD090, 0.55F).stars(0.35F).land(0xFFD8B0, 0.30F, 0.16F);
    private static final Kage KAGE = Kage.of(0xF2A44A, 0x160A10, 0xFFF2C8, 2).flip(1);

    private TouFx() {}

    static void register() {
        FxRegistry.register("mokuton/gojuunotou/tatsu", TouFx::tatsu);
    }

    /** 塔ひとつ分の模型 */
    private static final class Tou {
        final Vec3 at;
        final float yaw;
        final FxModel[][] men = new FxModel[5][4];
        final FxModel[] hana = new FxModel[5];
        final FxModel hashira = new FxModel("jutsu/tou_shinbashira");
        final FxStyle hada, ki;
        final float[] y = new float[5];

        Tou(Vec3 at, Vec3 way) {
            this.at = at;
            yaw = (float) Math.toDegrees(Math.atan2(way.x, way.z));
            float h = KIDAN;
            for (int k = 0; k < 5; k++) {
                y[k] = h;
                h += SOU_H * S[k];
                for (int q = 0; q < 4; q++) {
                    men[k][q] = new FxModel("jutsu/tou_men").wind(0.2F);
                    men[k][q].body.visible("itadaki", k == 4).visible("kidan", k == 0);
                }
                hana[k] = new FxModel("jutsu/tou_hanabira");
            }
            hada = men[0][0].plain().lit(0.85F).soft(0);
            ki = hana[0].plain().lit(0.8F).soft(0);
            hashira.body.visible("sourin", false);
        }

        /** 層の下の高さ。嵌まる時の沈みと、心柱が打った時の縮み */
        double takasa(int k, float t) {
            double s = 0;
            for (int j = k; j < 5; j++) {
                float a = t - sou(j) - HAMARU;
                if (a > 0 && a < 7) s -= 0.10 * Math.sin(Math.PI * Math.min(1, a / 3)) * (j == k ? 1 : 0.4);
            }
            float b = t - OTOSU;
            if (b > 0) s -= 0.05 * (k + 1) * Math.exp(-b / 4) * Math.cos(b * 1.6);
            return at.y + y[k] + s;
        }

        void tou(FxDraw d, float t) {
            float o = CoreCurve.clamp((t - HIRAKU) / 9F);
            if (o >= 1) return;
            float hiraki = o * o * (0.4F + 0.6F * o);
            for (int k = 0; k < 5; k++) {
                float a = t - sou(k);
                if (a <= 0.05F) continue;
                // 吊られた心柱が打ったあと、下の層から順にほどける
                float w = CoreCurve.clamp((t - HIRAKU - 0.5F * k) / 7F), kieru = CoreCurve.smooth((w - 0.35F) / 0.65F);
                if (kieru >= 1) continue;
                Vec3 p = new Vec3(at.x, takasa(k, t) - w * w * y[k] * 0.55, at.z);
                float he = 37 / 16F * S[k], furue = t > NUKU && t < HIRAKU + 2 ? 0.5F * Mth.sin(t * 5 + k * 2) * CoreCurve.clamp((t - NUKU) / 2F) : 0;
                for (int q = 0; q < 4; q++) {
                    d.push().at(p).litFrom(at.add(0, y[k] + 1, 0)).rotY(yaw + 180 + 90 * q + 22 * hiraki * (k % 2 == 0 ? 1 : -1) + furue);
                    if (w > 0) d.move(0, 0, he).rotX(62 * w * w).move(0, 0, -he + 1.2F * w);
                    men[k][q].draw(d, S[k], hada.erode(kieru));
                    d.pop();
                }
            }
        }

        /** 心柱の下の切り口の高さ */
        double shita(float t) {
            if (t < TSURU) return 40;
            float n = CoreCurve.out(CoreCurve.clamp((t - TSURU) / 15F));
            double h = Mth.lerp(n, 30, TSURI);
            if (t > SOURIN) h -= 0.12 * Math.exp(-(t - SOURIN) / 2.5F) * Math.sin(Math.min(3.14, (t - SOURIN) * 1.3));
            if (t > NUKU) {
                float f = CoreCurve.clamp((t - NUKU) / (OTOSU - NUKU));
                h = Mth.lerp(f * f * f, TSURI + 0.25 * Math.sin(Math.PI * Math.min(1, f * 2)), SHIZUMU);
            }
            if (t > OTOSU) h = SHIZUMU + 0.16 * Math.exp(-(t - OTOSU) / 5) * Math.sin((t - OTOSU) * 1.9);
            return h;
        }

        void hashira(FxDraw d, float t) {
            if (t < TSURU) return;
            float kare = CoreCurve.clamp((t - CHIRU - 12) / 14F);
            if (kare >= 1) return;
            float n = t - TSURU, yure = t < NUKU ? 2.6F * (float) Math.exp(-n / 26) : t > OTOSU ? 1.5F * (float) Math.exp(-(t - OTOSU) / 5) : 0;
            Vec3 p = at.add(0, shita(t), 0);
            d.push().at(p).litFrom(at.add(0, Math.max(2, p.y - at.y + 4), 0)).rotY(yaw).move(0, HASHIRA, 0).rotX(yure * Mth.sin(n * 0.17F)).rotZ(yure * Mth.cos(n * 0.13F)).move(0, -HASHIRA, 0);
            hashira.draw(d, 1, hada.erode(kare));
            d.pop();
        }

        /** 大蓮: 外の輪から順に開き、散る時は先から葉になる */
        void hana(FxDraw d, float t) {
            if (t < HIRAKU + 1) return;
            float chiri = CoreCurve.clamp((t - CHIRU) / 15F);
            if (chiri >= 1) return;
            for (int k = 0; k < 5; k++) {
                float a = t - HIRAKU - 1 - 1.1F * k, saku = CoreCurve.back(CoreCurve.clamp(a / 10F)), nobi = CoreCurve.out(CoreCurve.clamp(a / 7F));
                if (nobi <= 0.02F) continue;
                float iki = 1.6F * Mth.sin(t * 0.09F + k), th = Mth.lerp(saku, 2 + k, KATAMUKI[k] + iki) + 26 * chiri * chiri;
                for (int q = 0; q < 8; q++) {
                    float e = CoreCurve.clamp(chiri * 1.7F - 0.7F * Te.hash(k * 8 + q));
                    if (e >= 1) continue;
                    d.push().at(at.add(0, 0.30 + 0.25 * k + 1.6 * e * e, 0)).litFrom(at.add(0, 3, 0)).rotY(yaw + 45 * q + 22.5F * (k % 2)).move(0, 0, NEMOTO[k]).rotX(th);
                    hana[k].draw(d, OOKISA[k] * nobi, ki.erode(e));
                    d.pop();
                }
            }
        }

        Vec3 saki(float t) {
            return at.add(0, shita(t) + HASHIRA + 5.4, 0);
        }
    }

    private static void tatsu(FxContext c) {
        Vec3 at = c.pos, way = c.dir.multiply(1, 0, 1).normalize(), side = way.cross(UP);
        Tou tou = new Tou(at, way);
        c.draw(CHIRU + 28, (d, u, t) -> {
            tou.tou(d, t);
            tou.hashira(d, t);
            tou.hana(d, t);
            float hi = CoreCurve.clamp((t - HIRAKU) / 6F) * (1 - CoreCurve.clamp((t - CHIRU) / 16F));
            if (hi > 0) d.light(at.add(0, 4, 0), 13, 0xFFC890, 0.7F * hi);
        });
        sumi(c, at, way, side);
        for (int k = 0; k < 5; k++) {
            int n = k;
            c.after(Math.max(0, sou(k) - 1), () -> {
                for (FxModel m : tou.men[n]) m.play("kumu");
            });
            c.after(sou(k) + HAMARU, () -> hamaru(c, tou, n));
            c.after(HIRAKU, () -> {
                for (FxModel m : tou.men[n]) m.play("hiraku");
            });
        }
        c.after(SOURIN - 6, () -> {
            tou.hashira.body.visible("sourin", true);
            tou.hashira.play("noru");
        });
        c.after(SOURIN, () -> {
            Vec3 p = tou.saki(SOURIN).subtract(0, 3, 0);
            c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(0.6F).at(p).sphere(0.4F).outward().speed(0.10F, 0.34F).gravity(0.02F).life(10, 22).size(0.03F, 0.07F).burst(22);
            neiro(c, p, 1.2F, 7);
        });
        c.after(OTOSU, () -> otosu(c, at));
        c.after(HIRAKU, () -> hiraku(c, at));
        c.after(CHIRU, () -> chiru(c, tou));
        if (!(c.entity() instanceof LivingEntity who)) return;
        Vec3 me = who.position();
        Stage.sky(at, 110, OUMA, 9, CHIRU, 28).glowAt(at.add(way.scale(80)).add(side.scale(-34)).add(0, 14, 0));
        cuts(c, who, me, at, way, side, tou);
    }

    /** 墨縄: 槌音のたびに、朱の墨の線が地に弾かれる。四辺、対角、柱の印 */
    private static void sumi(FxContext c, Vec3 at, Vec3 way, Vec3 side) {
        FxStyle sen = FxStyle.strip().ramp(SUMI).matte().soft(0);
        double r = 3.4;
        Vec3[] k = {at.add(way.scale(r)).add(side.scale(r)), at.add(way.scale(r)).add(side.scale(-r)), at.add(way.scale(-r)).add(side.scale(-r)), at.add(way.scale(-r)).add(side.scale(r))};
        int[][] hiki = {{0, 1, TSUCHI1}, {1, 2, TSUCHI1}, {2, 3, TSUCHI1}, {3, 0, TSUCHI1}, {0, 2, TSUCHI2}, {1, 3, TSUCHI2}};
        for (int[] h : hiki) {
            FxPath p = new FxPath();
            Vec3 a = k[h[0]], b = k[h[1]];
            c.draw(h[2] - 2, 26, (d, t, age) -> {
                float n = CoreCurve.out(Math.min(1, age / 2.4F)), hazumi = age < 2.4F ? 0.5F : 0.5F * (float) Math.exp(-(age - 2.4F) / 1.6F) * Mth.cos((age - 2.4F) * 2.6F);
                p.clear();
                for (int i = 0; i <= 10; i++) {
                    float s = i / 10F * n;
                    Vec3 q = a.lerp(b, s);
                    p.add(new Vec3(q.x, Te.ground(c.level, q.add(0, 2, 0), at.y) + 0.06 + Math.max(0, hazumi * Mth.sin(Mth.PI * s)), q.z), 0.055F);
                }
                d.ribbon(sen.alpha(1 - CoreCurve.smooth((t - 0.6F) / 0.4F)), p);
            });
        }
        for (int t : new int[] {TSUCHI1, TSUCHI2, TSUCHI3}) c.after(t, () -> {
            FxGround g = c.ground(6);
            FxStyle wa = FxStyle.tile("smoke", "noise").uvA(9, 0.8F).uvB(7, 1).ramp(KIKUZU).matte().alpha(0.7F).edgeSoft(0.4F);
            c.draw(9, (d, u, age) -> d.groundRing(wa.erode(0.4F + 0.6F * u), at, 0.6F + 3.6F * CoreCurve.out(u), 1.2F + 4.4F * CoreCurve.out(u), 0.4F * (1 - u) + 0.05F, g));
            for (Vec3 q : k) c.emit("smoke_poof").ramp(Te.DUST).matte().soft(0.5F).at(q.add(0, 0.2, 0)).ring(0.3F, 0.2F).outward().speed(0.04F, 0.12F).lift(0.02F).drag(0.86F).life(10, 18).size(0.25F, 0.5F).burst(2);
            FxScreen.shake(0.25F, 5, at, 24);
        });
    }

    /** 一層が嵌まる: 継ぎ目から木屑、四隅の風鐸から音の輪 */
    private static void hamaru(FxContext c, Tou tou, int k) {
        Vec3 mid = tou.at.add(0, tou.y[k] + 2.6 * S[k], 0);
        c.emit("rock_pebble").ramp(KIKUZU).matte().at(mid).ring(2.6F * S[k], 0.3F).outward().speed(0.06F, 0.22F).gravity(0.03F).drag(0.96F).life(14, 26).size(0.03F, 0.08F).playSpeed().randomStart().burst(16);
        c.emit("smoke_poof_small").ramp(KIKUZU).matte().soft(0.5F).at(mid).ring(2.8F * S[k], 0.2F).outward().speed(0.05F, 0.14F).drag(0.86F).life(9, 16).size(0.2F, 0.42F).burst(8);
        FxScreen.shake(0.22F + 0.03F * k, 5, tou.at, 26);
        double r = 73.5 / 16 * S[k] * 1.414, h = tou.y[k] + 37 / 16.0 * S[k];
        for (int q = 0; q < 4; q++) {
            double a = Math.toRadians(tou.yaw + 45 + 90 * q);
            neiro(c, tou.at.add(Math.sin(a) * r, h, Math.cos(a) * r), 0.55F, q);
        }
        // 音が塔の芯へ降りて、敵を縫う
        FxStyle ito = FxStyle.strip().ramp(NE).glow(0.6F).bloom(0.3F).soft(0);
        for (int q = 0; q < 4; q++) {
            double a = Math.toRadians(tou.yaw + 45 + 90 * q);
            Vec3 from = tou.at.add(Math.sin(a) * 2.1 * S[k], h, Math.cos(a) * 2.1 * S[k]), to = tou.at.add(Math.sin(a) * 0.5, 0.2, Math.cos(a) * 0.5);
            c.draw(9, (d, t, age) -> {
                float head = CoreCurve.out(Math.min(1, age / 3F)), foot = CoreCurve.in(Math.min(1, age / 9F));
                if (head > foot) d.beam(ito.alpha(0.9F * (1 - t)), from.lerp(to, foot), from.lerp(to, head), 0.030F);
            });
        }
    }

    private static void neiro(FxContext c, Vec3 p, float size, int seed) {
        FxStyle wa = FxStyle.ring(0.90F, 0.06F).ramp(NE).glow(0.5F).bloom(0.25F).soft(0);
        for (int i = 0; i < 2; i++) {
            float s = size * (1 + 0.5F * i);
            c.draw(i * 3, 11, (d, t, age) -> d.billboard(wa.alpha(0.55F * (1 - t) * (1 - t)), p, s * (0.25F + 1.5F * CoreCurve.out(t)), seed * 40));
        }
    }

    private static void otosu(FxContext c, Vec3 at) {
        FxGround g = c.ground(10);
        FxStyle dust = FxStyle.tile("smoke", "noise").uvA(9, 0.8F).uvB(12, 1).warp(0.3F).ramp(Te.DUST).matte().alpha(0.9F).edgeSoft(0.4F);
        c.draw(18, (d, t, k) -> d.groundRing(dust.erode(0.3F + 0.7F * t), at, 1.0F + 7.4F * CoreCurve.out(t), 2.4F + 9.0F * CoreCurve.out(t), 1.8F * (1 - t) + 0.1F, g));
        FxStyle hikari = FxStyle.glow().ramp(KIN).glow(1).heat(0.8F).bloom(0.9F).soft(0.3F);
        c.draw(5, (d, t, k) -> d.billboard(hikari.alpha(0.9F * (1 - t)), at.add(0, 0.8, 0), 3.4F + 2 * t, 0));
        c.debris(at.add(0, 0.3, 0), UP, 62, 0.46F, 22, 0.26F);
        c.emit("rock_pebble").ramp(KIKUZU).matte().at(at.add(0, 0.4, 0)).ring(1.0F, 0.4F).upward(50).speed(0.25F, 0.60F).gravity(0.045F).bounce(0.3F).life(24, 44).size(0.05F, 0.13F).playSpeed().randomStart().burst(26);
        // 吹き抜けを逆巻いて上がる風
        for (int i = 0; i < 5; i++) {
            int n = i;
            c.after(i / 2, () -> c.emit("smoke_poof").ramp(KIKUZU).matte().soft(0.5F).at(at.add(0, 2.2 + 3 * n, 0)).ring(2.6F * S[n], 0.3F).outward().speed(0.16F, 0.34F).drag(0.84F).life(12, 22).size(0.4F, 0.9F).rotation(-40, 40).burst(8));
        }
        FxScreen.shake(1.15F, 16, at, 38);
    }

    /** ほどける: 屋根と壁は朱と若葉の葉になって、花びらの外へ吹かれる */
    private static void hiraku(FxContext c, Vec3 at) {
        for (int k = 0; k < 5; k++) {
            int n = k;
            c.after(2 + k / 2, () -> {
                Vec3 p = at.add(0, 1.2 + 2.3 * n * S[n], 0);
                Te.leaves(c, "leaf_1", n % 2 == 0 ? SHU_HA : Te.AO).at(p).ring(3.4F * S[n], 0.8F).outward().speed(0.18F, 0.52F).drag(0.92F).life(34, 70).size(0.10F, 0.22F).burst(26);
                Te.leaves(c, "leaf_2", n % 2 == 0 ? Te.AO : SHU_HA).at(p).ring(2.6F * S[n], 0.6F).upward(50).speed(0.12F, 0.40F).drag(0.93F).life(34, 70).size(0.07F, 0.15F).burst(16);
            });
        }
        FxStyle wa = FxStyle.ring(0.90F, 0.06F).ramp(KIN).glow(0.6F).bloom(0.4F).soft(0.2F);
        c.draw(3, 14, (d, t, age) -> d.push().at(at.add(0, 1.2, 0)).rotX(-90).quad(wa.alpha(0.6F * (1 - t)).erode(0.7F * t), 3 + 9 * CoreCurve.out(t), 3 + 9 * CoreCurve.out(t)).pop());
        FxScreen.shake(0.6F, 12, at, 30);
    }

    private static void chiru(FxContext c, Tou tou) {
        RandomSource r = c.random;
        for (int k = 0; k < 5; k++) for (int q = 0; q < 8; q++) {
            double a = Math.toRadians(tou.yaw + 45 * q + 22.5 * (k % 2)), th = Math.toRadians(KATAMUKI[k]), len = 5.2 * OOKISA[k];
            int n = k;
            c.after((int) (8 * Te.hash(k * 8 + q)), () -> {
                double s = NEMOTO[n] + Math.sin(th) * len * (0.4 + 0.5 * r.nextDouble());
                Vec3 o = new Vec3(Math.sin(a), 0, Math.cos(a)), p = tou.at.add(o.scale(s)).add(0, 0.5 + 0.25 * n + Math.cos(th) * len * 0.6, 0);
                Te.leaves(c, "leaf_" + (1 + r.nextInt(3)), n % 2 == 0 ? SHU_HA : Te.AO).at(p).sphere(1.1F).dir(o.add(0, 0.7, 0), 40).speed(0.06F, 0.26F).drag(0.95F).life(40, 90).size(0.09F, 0.20F).burst(7);
            });
        }
    }

    // ------------------------------------------------------------ カット

    private static void cuts(FxContext c, LivingEntity who, Vec3 me, Vec3 at, Vec3 way, Vec3 side, Tou tou) {
        CutList l = CutList.of(who, JutsuRank.A);
        int naka = sou(2) - 1, soto = SOURIN - 9;
        // 一: 術者の肩ごし。槌を打つ拳の向こうに、一層目が組み上がる
        l.cut(naka).from(CutList.at(me.subtract(way.scale(3.4)).add(side.scale(1.9)).add(0, 1.0, 0))).to(CutList.at(me.subtract(way.scale(2.5)).add(side.scale(1.5)).add(0, 0.7, 0)))
            .look(CutList.at(at.add(0, 2.4, 0))).lookTo(CutList.at(at.add(0, 5.2, 0))).fov(0.06F, 0.16F).roll(-3, 0).ease(CutList::out).free();
        // 二: 塔の中、敵の足もとから。井桁が一つずつ空を塞ぎ、心柱が下りてくる
        l.cut(soto - naka).from(CutList.at(at.subtract(way.scale(1.5)).add(side.scale(0.8)).add(0, 0.35, 0))).to(CutList.at(at.subtract(way.scale(1.1)).add(side.scale(1.2)).add(0, 0.35, 0)))
            .look(CutList.at(at.add(way.scale(0.5)).add(0, 7, 0))).lookTo(CutList.at(at.add(way.scale(0.1)).add(0, 9, 0))).fov(0.34F, 0.22F).roll(-10, 14).ease(CutList::linear).free();
        // 三: 引き。相輪が載って、音が消え、心柱が抜ける
        Vec3 b = at.subtract(way.scale(13.5)).add(side.scale(9.5));
        l.cut(HIRAKU - 1 - soto).from(CutList.at(b.add(0, 1.2, 0))).to(CutList.at(b.add(way.scale(1.8)).add(side.scale(-1.2)).add(0, 1.0, 0)))
            .look(CutList.at(at.add(0, 10.5, 0))).lookTo(CutList.at(at.add(0, 8.4, 0))).fov(0.20F, 0.12F).roll(2, -2).ease(CutList::linear).free();
        // 四: 高みから、花がひらく
        Vec3 h = at.subtract(way.scale(12)).add(side.scale(-6));
        l.cut(CHIRU + 6 - HIRAKU + 1).from(CutList.at(h.add(0, 6.5, 0))).to(CutList.at(h.add(way.scale(-1.5)).add(side.scale(4)).add(0, 12.5, 0)))
            .look(CutList.at(at.add(0, 3.2, 0))).lookTo(CutList.at(at.add(0, 2.4, 0))).fov(0.10F, 0.20F).roll(5, -3).ease(CutList::out).free();
        l.out(9);
        l.gaze(2, 6, () -> at.add(0, 1.6, 0), 0.8F).gaze(sou(1) + 4, 8, () -> at.add(0, 5, 0), 0.8F, 2, 0).gaze(sou(3), 8, () -> at.add(0, 9.5, 0), 0.85F, -2, 0.1F).gaze(SOURIN - 6, 7, () -> at.add(0, 15.5, 0), 0.9F, 0, 0.2F)
            .gaze(NUKU, 4, () -> at.add(0, 3, 0), 0.9F).gaze(HIRAKU + 2, 8, () -> at.add(0, 4, 0), 0.8F, 0, 0.3F).gaze(CHIRU + 6, 9, null, 0);
        l.play();
        if (!c.mine()) return;
        c.after(SOURIN + 3, () -> Stage.hush(NUKU - SOURIN - 3));
        c.after(OTOSU, () -> Stage.kage(KAGE, () -> at.add(0, 1.5, 0)));
    }
}
