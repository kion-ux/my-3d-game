package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kagedokei.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGlyph;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 影時計の見た目。文字盤は円を描かず、十二の字と刻みだけ。針は地の起伏に沿って走る */
final class KagedokeiFx {
    private static final String JI = "子丑寅卯辰巳午未申酉戌亥";
    private static final double MOJI = 7.7, KIZAMI = 6.45;
    /** 針の影 / 灯った字 */
    private static final FxRamp HARI = FxRamp.stops(0F, 0x020204, 0.25F, 0x0A0814, 0.55F, 0x4A309A, 0.8F, 0xB48CFF, 1F, 0xF6EEFF), TOMORU = FxRamp.stops(0F, 0x04030A, 0.4F, 0x1E1440, 0.7F, 0x8A5CF0, 1F, 0xF0E4FF);

    private KagedokeiFx() {}

    static void register() {
        FxRegistry.register("eiton/kagedokei/hari", KagedokeiFx::hari);
        FxRegistry.register("eiton/kagedokei/taoreru", KagedokeiFx::taoreru);
    }

    /** 目で見る針の角度。カチ、と行き過ぎて戻る */
    private static float miru(float t) {
        float a = kaku(t);
        for (int k : KACHI) if (t > k && t < HASHIRU) a += 7 * Mth.sin((t - k) * 2.4F) * (float) Math.exp(-(t - k) * 0.85);
        return a;
    }

    private static Vec3 hou(float yaw) {
        return Vec3.directionFromRotation(0, yaw);
    }

    private static FxStyle hada() {
        return FxStyle.sprite("tokei_hari").ramp(HARI).glow(0.12F).bloom(0.18F).lit(0).soft(0);
    }

    private static void hari(FxContext c) {
        Entity me = c.entity();
        Vec3 at = c.pos, f = c.dir;
        float yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG);
        // 子は北。北の字から順に、地に彫られていく
        double[] yuka = new double[12];
        Vec3[] ji = new Vec3[12], ki = new Vec3[12];
        for (int i = 0; i < 12; i++) {
            Vec3 h = hou(180 + 30 * i);
            Vec3 a = at.add(h.scale(MOJI)), b = at.add(h.scale(KIZAMI));
            ji[i] = new Vec3(a.x, Kage.takasa(c.level, a, at.y), a.z);
            ki[i] = new Vec3(b.x, Kage.takasa(c.level, b, at.y), b.z);
            yuka[i] = ji[i].y;
        }
        FxStyle[] moji = new FxStyle[12];
        for (int i = 0; i < 12; i++) moji[i] = FxGlyph.style(JI.charAt(i), TOMORU).lit(0).bloom(0.2F).soft(0);
        FxStyle sen = FxStyle.sprite("tokei_kizami").ramp(TOMORU).lit(0).bloom(0.2F).soft(0), ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0);
        FxStyle hada = hada(), ato = FxStyle.tile("noise", "smoke").uvA(3, 2).uvB(2, 2).scrollA(0, 0.02F).calm(0.45F).ramp(Kage.SUMI).glow(0).bloom(0).lit(0).soft(0).edge(0.06F, 0).edgeSoft(0.05F).bias(0.12F);
        NkSounds.play(c.level, at, "eiton.kagedokei.kizamu", 1.4F, 1F);
        c.draw(OWARI, (d, t, age) -> {
            boolean iru = me == null || !me.isRemoved();
            float out = CoreCurve.smooth((age - TAORERU - 5) / 9), a = miru(age);
            for (int i = 0; i < 12; i++) {
                float in = CoreCurve.clamp((age - 0.35F * i) / 2.6F);
                if (in <= 0 || out >= 1) continue;
                // 針が通ると灯り、ゆっくり冷める
                float q = Mth.positiveModulo(180 + 30 * i - yaw, 360), to = toki(q), hi = age > to ? (float) Math.exp(-(age - to) * 0.13) : 0, kane = age > HITOMAWARI ? (float) Math.exp(-(age - HITOMAWARI) * 0.22) : 0;
                float netsu = 0.55F + 1.0F * Math.max(hi, kane), muki = 180 - (180 + 30 * i);
                float dai = (i % 3 == 0 ? 1.12F : 0.82F) * (1 + 0.16F * hi * hi);
                d.decal(moji[i].heat(netsu).glow(0.15F + 0.7F * Math.max(hi, kane)).erode(Math.max(1 - in, out)), ji[i], dai, muki, 1.1F);
                d.decal(sen.frame(i % 3).heat(netsu).glow(0.15F + 0.7F * Math.max(hi, kane)).erode(Math.max(1 - in, out)), ki[i], new Vec3(0, 1, 0), i % 3 == 0 ? 0.55F : 0.36F, i % 3 == 0 ? 0.55F : 0.36F, muki, 1.1F);
            }
            if (age > OKIRU || !iru) return;
            float nobi = CoreCurve.back((age - 2.5F) / 4F);
            d.decal(ike, at, 0.85F * CoreCurve.back(age / 3), 0, 0.9F);
            if (nobi <= 0) return;
            // 走った跡: 扇に残る薄い影と、先が引く弧
            float mae = kaku(Math.max(0, age - 2.6F)), haba = a - mae;
            if (haba > 3) {
                int n = Mth.clamp((int) (haba / 5), 2, 40);
                d.at(at).cloth(ato, 5, n, (u, v, o) -> {
                    double r = NAGASA * (0.12 + 0.86 * u);
                    Vec3 h = hou(yaw + a - haba * v);
                    o.set((float) (h.x * r), (float) (0.055 + okofuku(yuka, 180 + a + yaw - haba * v - 180, r / MOJI, at.y)), (float) (h.z * r));
                    o.erode = Mth.clamp(0.28F + 0.72F * v, 0, 1);
                });
                FxStyle ha = FxStyle.strip().ramp(HARI).heat(1.35F).glow(0.6F).bloom(0.6F).soft(0);
                d.at(at).cloth(ha, 2, n, (u, v, o) -> {
                    double r = NAGASA * (0.965 + (u - 0.5) * 0.05 * (1 - v));
                    Vec3 h = hou(yaw + a - haba * v);
                    o.set((float) (h.x * r), (float) (0.09 + okofuku(yuka, a + yaw - haba * v, r / MOJI, at.y)), (float) (h.z * r));
                    o.alpha = 1 - v;
                });
            }
            Vec3 h = hou(yaw + a);
            Kage.Michi m = new Kage.Michi(c.level, at, at.add(h.scale(NAGASA)));
            // 走る時は、しなって遅れる先
            double shinari = -0.010 * (kaku(age) - kaku(age - 1));
            d.at(at).cloth(hada, 2, 36, (u, v, o) -> {
                double z = NAGASA * v * nobi, x = (u - 0.5) + shinari * z * z * 0.12;
                o.set((float) (h.x * z + m.r.x * x), (float) (m.up(z) + 0.075 + m.base.y - at.y), (float) (h.z * z + m.r.z * x));
            });
        });
        // カチ
        for (int k : KACHI) c.after(k, () -> {
            NkSounds.play(c.level, at.add(0, 0.6, 0), "eiton.kagedokei.kachi", 1.7F, 1F);
            FxScreen.shake(0.07F, 2, at, 14);
            chiri(c, at, yaw + kaku(k), yuka, 3, 0.10F);
        });
        c.after(HASHIRU - 1, () -> NkSounds.play(c.level, at.add(0, 0.6, 0), "eiton.kagedokei.mawaru", 1.9F, 1F));
        for (int i = HASHIRU + 1; i <= HITOMAWARI; i++) {
            int k = i;
            c.after(i, () -> {
                for (int j = 0; j < 3; j++) chiri(c, at, yaw + Mth.lerp(j / 3F, kaku(k - 1), kaku(k)), yuka, 2, 0.10F + 0.018F * (k - HASHIRU));
            });
        }
        c.after(HITOMAWARI, () -> {
            NkSounds.play(c.level, at.add(0, 1, 0), "eiton.kagedokei.kane", 2.4F, 1F);
            FxScreen.shake(0.16F, 6, at, 24);
            FxStyle wa = FxStyle.brushRing(0.9F, 0.06F).ramp(HARI).heat(1.3F).glow(0.5F).bloom(0.5F).soft(0);
            // 鐘の響きが、足もとから刻みまで二度広がる
            c.draw(16, (d, t, age) -> {
                for (int i = 0; i < 2; i++) {
                    float q = CoreCurve.clamp((age - 3.5F * i) / 11);
                    if (q > 0 && q < 1) d.decal(wa.alpha((1 - q) * (1 - 0.4F * i)).erode(q * 0.75F), at, 1 + 8.6F * CoreCurve.out(q), 40 * i, 1.6F);
                }
            });
        });
    }

    /** 針が角度 q を通る時刻 */
    private static float toki(float q) {
        if (q < 1) return 3;
        if (q <= 90) return KACHI[Math.min(2, (int) Math.ceil(q / 30 - 0.01) - 1)];
        return HASHIRU + (HITOMAWARI - HASHIRU) * (float) Math.pow((q - 90) / 270, 1 / 1.7);
    }

    /** 十二の字の高さから、間の地面の高さを継ぐ */
    private static double okofuku(double[] yuka, double yaw, double k, double moto) {
        double q = Mth.positiveModulo((yaw - 180) / 30, 12);
        int i = (int) q % 12;
        return (Mth.lerp(q - Math.floor(q), yuka[i], yuka[(i + 1) % 12]) - moto) * Math.min(1, k);
    }

    private static void chiri(FxContext c, Vec3 at, float yaw, double[] yuka, int n, float power) {
        Vec3 h = hou(yaw), p = at.add(h.scale(NAGASA * 0.88)).add(0, okofuku(yuka, yaw, 1, at.y) + 0.1, 0), s = new Vec3(-h.z, 0.35, h.x);
        c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p).ring(0.3F, 0.5F).dir(s, 26).speed(power * 0.6F, power * 1.3F).drag(0.88F).life(8, 15).size(0.25F, 0.65F).alpha(Curve.HOLD_FADE).playSpeed().burst(n);
        c.emit("ink_blot").ramp(Kage.SUMI).glow(0).at(p).dir(s, 30).speed(power, power * 2).gravity(0.035F).life(8, 15).size(0.03F, 0.09F).streak(1.1F).burst(n);
    }

    /** 針が跳ね起き、まっすぐ立って、倒れる */
    private static void taoreru(FxContext c) {
        Entity me = c.entity();
        Vec3 at = c.pos, g = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-g.z, 0, g.x);
        int ochi = TAORERU - OKIRU;
        Kage.Michi m = new Kage.Michi(c.level, at, at.add(g.scale(NAGASA)));
        FxStyle hada = hada(), kage = Kage.obiHada(), ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0);
        NkSounds.play(c.level, at.add(0, 1, 0), "eiton.kagedokei.hane", 1.8F, 1F);
        c.draw(ochi + 13, (d, t, age) -> {
            if (me != null && me.isRemoved()) return;
            // 0=寝ている 90=立っている
            float okiru = CoreCurve.back(age / 2.2F), otosu = CoreCurve.clamp((age - 3.4F) / (ochi - 3.4F)), kaku = age < 3.4F ? 90 * okiru + 5 * Mth.sin(age * 5) * (1 - okiru) : 96 * (1 - otosu * otosu * otosu), out = CoreCurve.smooth((age - ochi - 4) / 8F);
            if (out >= 1) return;
            double a = Math.toRadians(kaku), cs = Math.cos(a), sn = Math.sin(a), furue = age > ochi ? 0.10 * Mth.sin((age - ochi) * 3.4F) * Math.exp(-(age - ochi) * 0.6) : 0;
            d.decal(ike, at, 0.95F * (1 - out), 0, 0.9F);
            // 立った針の、そのまた影が、倒れる先を示す
            if (age > 1 && age < ochi) Kage.obi(d, m, 0.3, 0.3 + (NAGASA - 0.3) * CoreCurve.out((age - 1) / 2.2F), 0.16, age, kage);
            float haba = 1.0F + 0.35F * (float) Math.exp(-Math.max(0, age - ochi) * 0.4) * (age > ochi ? 1 : 0);
            for (int k = 0; k < 2; k++) {
                // 厚み: 縦にもう一枚を差し込み、どこから見ても刃に見せる
                boolean tate = k == 1;
                if (tate && age > ochi) break;
                d.at(at).cloth(hada.erode(out).glow(0.12F + 0.5F * otosu), 2, 36, (u, v, o) -> {
                    double z = NAGASA * v, w = (u - 0.5) * haba, sori = age < ochi ? 0.9 * otosu * (1 - otosu) * v * v * 3.0 : 0, up = z * sn + sori, mae = z * cs - sori * 0.4;
                    double x = tate ? 0 : w, n = tate ? w * 0.55 : 0;
                    up += n * cs + furue * v;
                    mae -= n * sn;
                    double y = Math.max(up, age >= ochi - 1 ? m.up(Math.max(0, mae)) : -9) + 0.085;
                    o.set((float) (g.x * mae + r.x * x), (float) (y + m.base.y - at.y), (float) (g.z * mae + r.z * x));
                });
            }
        });
        c.after(ochi, () -> {
            NkSounds.play(c.level, at.add(g.scale(5)), "eiton.kagedokei.taoreru", 2.4F, 1F);
            FxScreen.shake(0.50F, 9, at.add(g.scale(5)), 30);
            for (int i = 1; i <= 8; i++) {
                double z = i * NAGASA / 8.4;
                Vec3 p = m.at(z, 0);
                float k = 0.6F + 0.09F * i;
                for (int s = -1; s <= 1; s += 2) c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p.add(r.scale(s * 0.3))).ring(0.2F, 0.5F).dir(r.scale(s).add(0, 0.45, 0), 24).speed(0.12F * k, 0.34F * k).drag(0.87F).life(10, 20).size(0.4F * k, 1.1F * k).alpha(Curve.HOLD_FADE).playSpeed().burst(3);
                if (i % 2 == 0) c.debris(p, new Vec3(0, 1, 0), 0.7F, 0.30F, 3, 0.15F);
            }
            c.decal(FxStyle.sprite("rock_crack_2").ramp(Kage.SUMI).glow(0), m.at(NAGASA * 0.86, 0), 1.35F, 20, 46);
            FxStyle ware = FxStyle.sprite("tokei_kizami").frame(1).ramp(Kage.SUMI).glow(0).lit(0).soft(0);
            c.draw(46, (d, t, age) -> d.decal(ware.erode(CoreCurve.smooth((age - 26) / 20)), m.at(NAGASA * 0.5, 0), new Vec3(0, 1, 0), 0.70F, (float) NAGASA * 0.5F, 180 - (float) (Mth.atan2(-g.x, g.z) * Mth.RAD_TO_DEG) + 180, 1.4F));
            Vec3 saki = m.at(NAGASA * 0.9, 0);
            Kage.shizuku(c, saki, g.add(0, 0.7, 0), 44, 0.45F, 16);
            FxStyle wa = FxStyle.ring(0.84F, 0.08F).ramp(HARI).heat(1.1F).glow(0.4F).bloom(0.4F).soft(0);
            c.draw(8, (d, t, age) -> d.decal(wa.alpha(1 - t).erode(t * 0.7F), saki, 0.6F + 2.4F * CoreCurve.out(t), 0, 1.4F));
        });
    }
}
