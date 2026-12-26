package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Hyakkiyakou.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 百鬼夜行の舞台。時刻はすべて放ってからの tick で、拍は {@code Hyakkiyakou}（サーバー）と同じ数。 */
final class HyakkiyakouFx {
    private static final ResourceLocation KAMI = NkId.of("textures/jutsu/hyakki_kami.png"), TSUKI = NkId.of("textures/jutsu/hyakki_tsuki.png");
    static final SkyTone YORU = SkyTone.of(0x080616, 0x24102E, 0x7A2430).cloud(0.92F, 0x140A1E, 0xD85A40).swirl(0.9F).glow(0xFF6A40, 0.50F).streak(0x5A1E34, 0.40F).stars(0.35F).land(0xA48AC8, 0.55F, 0.30F).dim(0.55F);
    private static final Kage AKA = Kage.of(0xC8301E, 0x0A0610, 0xFFE2B0, 2).then(0xF4E6C8, 0x14080E, 0xD8401E, 1);
    /** 紙が空へ反り上がり始める所と、月に届く所 */
    private static final double SORA = 32, HATE = 116;
    /** 牛鬼が跳ぶ時刻と、宙にいる長さ */
    private static final int TOBU = 111, TOBI = 15;
    /** 巻き終えた紙が手へ縮み始める時刻 */
    private static final int OSAMU = 201;
    private static final int TSUKI_RGB = 0xFF7048, HI_RGB = 0xFFA850;

    private HyakkiyakouFx() {}

    static void register() {
        FxRegistry.register("eiton/hyakkiyakou/emaki", HyakkiyakouFx::emaki);
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    // ------------------------------------------------------------ 道

    /** 術者を 0 として前へ伸びる紙の道。地面の起伏をならして覚える */
    private static final class Michi {
        static final int USHIRO = -22, MAE = 50;
        final Vec3 base, f, r;
        final double[] y = new double[MAE - USHIRO + 1];

        Michi(FxContext c, Vec3 base, Vec3 f) {
            this.base = base;
            this.f = f;
            this.r = new Vec3(-f.z, 0, f.x);
            for (int i = 0; i < y.length; i++) {
                double top = -9;
                for (int k = -1; k <= 1; k++) {
                    Vec3 p = base.add(f.scale(i + USHIRO)).add(r.scale(k * 3.6));
                    HitResult h = c.level.clip(new ClipContext(p.add(0, 5, 0), p.add(0, -9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
                    // 木の上や屋根へは登らせない
                    double v = h.getType() == HitResult.Type.MISS ? -9 : h.getLocation().y - base.y;
                    if (v < 4.9) top = Math.max(top, v);
                }
                y[i] = top <= -9 ? Double.NaN : top;
            }
            for (int i = -USHIRO, last = 0; i < y.length; i++) if (Double.isNaN(y[i])) y[i] = last; else last = (int) y[i];
            for (int i = -USHIRO - 1; i >= 0; i--) if (Double.isNaN(y[i])) y[i] = y[i + 1];
            // 窪みは紙が渡し、段は坂になる
            for (int i = 1; i < y.length; i++) y[i] = Math.max(y[i], y[i - 1] - 0.5);
            for (int i = y.length - 2; i >= 0; i--) y[i] = Math.max(y[i], y[i + 1] - 0.5);
        }

        double up(double s) {
            double q = Mth.clamp(s - USHIRO, 0, y.length - 1.001);
            int i = (int) q;
            double v = Mth.lerp(q - i, y[i], y[i + 1]);
            return v + 0.05 + (s > SORA ? (s - SORA) * (s - SORA) * 0.0096 : 0);
        }

        Vec3 at(double s, double lat) {
            return base.add(f.scale(s)).add(r.scale(lat)).add(0, up(s), 0);
        }

        /** 道の向き（坂に沿う） */
        Vec3 muki(double s) {
            return at(s + 0.6, 0).subtract(at(s - 0.6, 0)).normalize();
        }
    }

    /** 紙の先端の位置（術者から前へ）と、後ろの端 */
    private static double saki(double t) {
        if (t < TORI + 6) return 1.2 + (HATE - 1.2) * Math.pow(CoreCurve.clamp((float) ((t - 2) / 26)), 1.7);
        double k = CoreCurve.clamp((float) ((t - TORI - 6) / 14));
        return Mth.lerp(1 - Math.pow(1 - k, 1.6), HATE, 1.0);
    }

    private static double ato(double t) {
        double k = CoreCurve.smooth((float) ((t - 6) / 14)), q = CoreCurve.smooth((float) ((t - TORI - 6) / 10));
        return -19 * k * (1 - q);
    }

    private static void kami(FxContext c, Michi m) {
        FxStyle washi = FxStyle.texture(KAMI).lit(0).soft(0).solid(true).tint(0xD6C4BE);
        c.draw(0, OWARI - 2, (d, t, age) -> {
            double a = ato(age), b = saki(age);
            if (age > OSAMU) {
                osameru(c, d, m, age, washi);
                return;
            }
            if (b - a < 0.5) return;
            int rows = Mth.clamp((int) ((b - a) / 1.3), 2, 104);
            d.at(m.base).cloth(washi.copy().window(0, (float) (a / 40), 1, (float) (b / 40)), 5, rows, (u, v, n) -> {
                double s = a + (b - a) * v, lat = (u - 0.5) * 10;
                // 走る先ほど大きく波打ち、空では風をはらむ
                double head = Math.exp(-(b - s) * 0.16) * (age < 30 || age > TORI + 6 ? 1 : 0), sky = CoreCurve.clamp((float) ((s - SORA) / 30));
                double wave = Math.sin(s * 0.42 - age * 0.55) * 0.55 * head + Math.sin(s * 0.13 + age * 0.09 + u * 1.4) * 1.5 * sky;
                double curl = Math.pow(Math.abs(u - 0.5) * 2, 6) * (0.10 + 0.05 * Math.sin(s * 1.3 + age * 0.12));
                n.set((float) (m.f.x * s + m.r.x * lat), (float) (m.up(s) + Math.max(0, wave) + curl), (float) (m.f.z * s + m.r.z * lat));
            });
            // 巻きの残り: 先は細り、巻き取る時は太る
            maki(d, m, b, 0.30 + 0.75 * Math.sqrt(Math.max(0, 1 - b / HATE)), age, washi);
            if (a < -0.5) maki(d, m, a, 0.30 + 0.45 * Math.sqrt(Math.max(0, 1 + a / 20)), -age, washi);
        });
        // 紙の走る風と塵
        c.after(4, () -> {
            for (int i = 0; i < 9; i++) {
                double s = 3 + i * 4;
                c.emit("dust_kick").ramp(c.dustRamp(m.at(s, 0))).matte().at(m.at(s, i % 2 == 0 ? 5.4 : -5.4)).dir(m.r.scale(i % 2 == 0 ? 1 : -1).add(0, 0.4, 0), 24).speed(0.08F, 0.22F).drag(0.88F).life(12, 22).size(0.6F, 1.3F).alpha(Curve.HOLD_FADE).playSpeed().after((int) (saki0(s))).burst(4);
            }
        });
    }

    /** 巻き終わった太い一巻きが、縮みながら術者の両手へ収まり、朱の紐が結ばれ、袖へ消える */
    private static void osameru(FxContext c, FxDraw d, Michi m, float t, FxStyle washi) {
        float k = CoreCurve.smooth((t - OSAMU) / 6), out = CoreCurve.clamp((t - OWARI + 5) / 3);
        if (c.entity() == null || out >= 1) return;
        Vec3 who = c.entity().getPosition(d.partial()), te = who.add(m.f.scale(0.50)).add(0, 1.10, 0);
        Vec3 p = m.at(1.2, 0).add(0, 1.05, 0).lerp(te, k).add(0, Math.sin(k * Math.PI) * 0.7, 0);
        double rad = Mth.lerp(k, 1.05, 0.085) * (1 - out), half = Mth.lerp(k, 5, 0.34) * (1 - out);
        FxStyle roll = washi.copy().window(0, 0, 1, 0.16F), jiku = washi.copy().window(0.01F, 0, 0.05F, 0.02F).tint(0xB04030), himo = jiku.copy().tint(0xE03A22);
        double spin = -t * 0.9 * (1 - k);
        tsutsu(d, m, p, rad, half, 0, spin, roll);
        tsutsu(d, m, p, rad * 0.45, half * 1.16, 0, spin, jiku);
        float tie = CoreCurve.clamp((t - MUSUBU + 9) / 6), bow = CoreCurve.back((t - MUSUBU) / 3);
        if (tie > 0) tsutsu(d, m, p, rad * 1.16 + 0.05 * (1 - tie), 0.022, 0, 0, himo);
        if (bow <= 0 || out > 0) return;
        for (int g = -1; g <= 1; g += 2) {
            int side = g;
            // 輪と垂れ
            d.at(p).cloth(himo, 1, 8, (u, v, n) -> {
                double a = v * Math.PI * 2, w = (u - 0.5) * 0.030, lx = side * (0.075 - 0.075 * Math.cos(a)) * bow, ly = 0.05 * Math.sin(a) * bow + 0.03 + 0.012 * Math.sin(t * 0.8 + side);
                n.set((float) (m.r.x * lx + m.f.x * (rad + 0.02 + w)), (float) (ly + rad * 0.4), (float) (m.r.z * lx + m.f.z * (rad + 0.02 + w)));
            });
            d.at(p).cloth(himo, 1, 5, (u, v, n) -> {
                double lx = side * (0.02 + 0.10 * v) * bow + (u - 0.5) * 0.03, ly = 0.03 - 0.20 * v * v * bow + 0.02 * Math.sin(t * 0.7 + v * 3);
                n.set((float) (m.r.x * lx + m.f.x * (rad + 0.02)), (float) ly, (float) (m.r.z * lx + m.f.z * (rad + 0.02)));
            });
        }
    }

    private static void tsutsu(FxDraw d, Michi m, Vec3 p, double rad, double half, double lat0, double spin, FxStyle s) {
        d.at(p).cloth(s, 1, 10, (u, v, n) -> {
            double g = v * Math.PI * 2 + spin, lat = lat0 + (u - 0.5) * 2 * half, fx = Math.cos(g) * rad;
            n.set((float) (m.f.x * fx + m.r.x * lat), (float) (Math.sin(g) * rad), (float) (m.f.z * fx + m.r.z * lat));
        });
    }

    /** s まで紙が届く時刻 */
    private static double saki0(double s) {
        return 2 + 26 * Math.pow(Math.max(0, (s - 1.2) / (HATE - 1.2)), 1 / 1.7);
    }

    private static void maki(FxDraw d, Michi m, double s, double rad, double spin, FxStyle washi) {
        Vec3 p = m.at(s, 0).subtract(m.base).add(0, rad, 0);
        FxStyle roll = washi.copy().window(0, 0, 1, (float) (rad * 6.3 / 40)), jiku = washi.copy().window(0.01F, 0, 0.05F, 0.02F).tint(0xB04030);
        for (int k = 0; k < 2; k++) {
            double r2 = k == 0 ? rad : 0.24, half = k == 0 ? 5 : 5.7;
            d.at(m.base).cloth(k == 0 ? roll : jiku, 1, 10, (u, v, n) -> {
                double g = v * Math.PI * 2 + spin * 0.5, lat = (u - 0.5) * 2 * half, fx = Math.cos(g) * r2;
                n.set((float) (p.x + m.f.x * fx + m.r.x * lat), (float) (p.y + Math.sin(g) * r2), (float) (p.z + m.f.z * fx + m.r.z * lat));
            });
        }
    }

    // ------------------------------------------------------------ 妖

    /** 行列の一体。s0=歩き出しの位置 lat=右への寄り okiru=紙から起きる時刻 */
    private static class Youkai {
        final Ayakashi a;
        final String clip;
        final float size;
        final double s0, lat, uku;
        final int okiru;
        float speed = 1;
        /** 足を止めている間（術者の顔をのぞく） */
        int tomaru = 9999, susumu = 9999;

        Youkai(String name, float size, double s0, double lat, double uku, int okiru) {
            a = new Ayakashi("jutsu/hyakki_" + name).play("hyakki_" + name + "/ayumu", 0.0001F);
            clip = "hyakki_" + name + "/ayumu";
            this.size = size;
            this.s0 = s0;
            this.lat = lat;
            this.uku = uku;
            this.okiru = okiru;
        }

        Youkai speed(float v) {
            speed = v;
            return this;
        }

        /** 牛鬼だけの跳躍: 列を一気に飛び越えて先頭へ */
        boolean tobu;

        double s(double t) {
            if (tobu && t > TOBU) {
                double q = CoreCurve.clamp((float) ((t - TOBU) / TOBI));
                return Mth.lerp(q, s0 + susumi(TOBU), 27 + susumi(TOBU + TOBI) - susumi(TOBU)) + Math.max(0, t - TOBU - TOBI) * STEP / HAKU;
            }
            if (t < tomaru) return s0 + susumi(t);
            double held = s0 + susumi(tomaru);
            return t < susumu ? held : held + (t - susumu) * STEP / HAKU * 2;
        }

        void draw(FxDraw d, Michi m, float t, Vec3 tsuki) {
            double s = s(t), fall = TORI + 2 + (22 - s) * 0.16;
            if (s > saki(t) - 0.4 || s < ato(t) + 0.4) return;
            float up = CoreCurve.clamp((t - okiru) / 9), thick = CoreCurve.smooth((t - okiru - 2.5F) / 7), down = CoreCurve.clamp((float) ((t - fall) / 6));
            float stand = CoreCurve.back(up) * (1 - down * down);
            thick *= 1 - CoreCurve.smooth((float) ((t - fall + 3) / 4));
            // 掌が落ちると、列がまるごと跳ね上がる
            float q = t - OTOSU - 1.5F, hop = q > 0 && q < 9 ? 4 * q / 9 * (1 - q / 9) * (0.9F + 0.6F * hash((int) (s0 * 10))) : 0;
            float tobi = tobu ? CoreCurve.clamp((t - TOBU) / TOBI) : 0;
            hop += 46 * tobi * (1 - tobi);
            // 大入道の手が来る前に、列が左右へ分かれて真ん中を空ける
            double yoke = CoreCurve.smooth((t - 128) / 14) * (1 - CoreCurve.smooth((float) ((t - fall + 14) / 10)));
            double x = lat + (lat == 0 ? 0 : Math.signum(lat)) * (tobu ? 0 : 5.2 * yoke);
            Vec3 p = m.at(s, x).add(0, uku * stand + hop + 0.03, 0);
            if (!Ayakashi.mieru(p.add(0, size, 0), size * 3)) return;
            Vec3 dir = m.muki(s);
            float turn = t > tomaru - 5 && t < susumu + 5 ? CoreCurve.smooth((t - tomaru + 5) / 6) * (1 - CoreCurve.smooth((t - susumu) / 5)) : 0;
            a.atsumi = Math.max(0.02F, thick);
            a.sumi = down * 0.75F;
            a.tsuki = thick > 0.6F ? tsuki : null;
            if (turn > 0) dir = dir.scale(1 - turn).add(m.r.scale(turn * (1 - turn) * 1.2)).add(m.base.subtract(p).multiply(1, 0, 1).normalize().scale(turn)).normalize();
            d.at(p).face(dir);
            if (tobi > 0 && tobi < 1) d.rotX(26 * (tobi - 0.42F) * 2);
            d.rotX(-90 * (1 - stand));
            if (hop > 0) d.rotZ(hop * 14 * (hash((int) (s0 * 7)) - 0.5F));
            a.draw(d, size);
        }
    }

    private static List<Youkai> retsu() {
        List<Youkai> l = new ArrayList<>();
        l.add(new Youkai("wa", 2.3F, 19.0, 0.6, 0, 34));
        l.add(new Youkai("musha", 2.7F, 11.6, -2.8, 0, 36));
        l.add(new Youkai("musha", 2.7F, 11.2, 2.8, 0, 37));
        l.add(new Youkai("chouchin", 2.7F, 7.8, -0.2, 1.7, 38));
        l.add(new Youkai("taiko", 2.3F, 4.3, 2.7, 0, 39));
        l.add(new Youkai("biwa", 2.4F, 4.0, -2.9, 0, 40));
        l.add(new Youkai("kozou", 2.2F, 0.5, -2.5, 0, 41));
        l.add(new Youkai("kasa", 2.2F, -1.0, 2.7, 0, 42));
        l.add(new Youkai("ushioni", 2.4F, -8.4, 0, 0, 43));
        l.add(new Youkai("zouri", 1.5F, 10.4, 0.4, 0, 38));
        l.add(new Youkai("zouri", 1.3F, 7.6, -3.8, 0, 40));
        l.add(new Youkai("tokkuri", 1.4F, 3.0, -4.6, 0, 42));
        l.add(new Youkai("zouri", 1.4F, 14.6, 3.2, 0, 36));
        l.add(new Youkai("tokkuri", 1.5F, 14.0, -3.2, 0, 37));
        return l;
    }

    /** 月から紙の道を下りて来る、影絵の先触れ。道の両脇には鬼火が月の方から順に灯る */
    private static void mukae(FxContext c, Michi m, Vec3 tsuki) {
        String[] name = {"chouchin", "kasa", "musha", "wa", "biwa", "ushioni", "musha", "taiko"};
        Ayakashi[] kage = new Ayakashi[name.length];
        for (int i = 0; i < name.length; i++) {
            kage[i] = new Ayakashi("jutsu/hyakki_" + name[i]).play("hyakki_" + name[i] + "/ayumu", 1.5F);
            kage[i].sumi = 1;
            kage[i].tsuki = tsuki;
        }
        FxStyle bi = FxStyle.sprite("shadow_flame").ramp(FxRamp.stops(0F, 0x3A0A28, 0.35F, 0xC03A20, 0.7F, 0xFF9A40, 1F, 0xFFF0B8)).glow(0.35F).bloom(0.5F).lit(0);
        c.draw(14, 30, (d, t, age) -> {
            float now = age + 14, out = CoreCurve.smooth((age - 23) / 6);
            for (int i = 0; i < kage.length; i++) {
                double s = HATE - 6 - i * 7.5 - age * 1.7 + 14 * (1 - CoreCurve.smooth(age / 10));
                if (s > saki(now) - 1 || s < 24) continue;
                Vec3 p = m.at(s, i % 2 == 0 ? -1.5 : 1.5).add(0, 0.25 * Math.abs(Mth.sin(now * 0.5F + i)), 0);
                d.at(p).face(m.muki(s).scale(-1)).scale(1, 1 - out, 1);
                kage[i].draw(d, 3.6F + 0.4F * (i % 3));
            }
            for (int i = 0; i < 24; i++) {
                double s = HATE - 8 - (i / 2) * 7.0;
                float on = CoreCurve.back(CoreCurve.clamp((age - 2 - (i / 2) * 1.35F) / 4)) * (1 - out);
                if (on <= 0.02F || s > saki(now) - 1) continue;
                d.billboard(bi.frameAt(Mth.frac(age * 0.055F + i * 0.37F)), m.at(s, i % 2 == 0 ? -5.6 : 5.6).add(0, 1.3 * on, 0), 1.7F * on, 0);
            }
        });
    }

    private static void gyouretsu(FxContext c, Michi m, List<Youkai> l, Vec3 tsuki) {
        Youkai kozou = l.get(6), cho = l.get(3);
        kozou.tomaru = 64;
        kozou.susumu = 88;
        l.get(8).tobu = true;
        cho.a.akari = 0.8F;
        cho.a.play("hyakki_chouchin/warau", 0.0001F);
        c.draw(6, OWARI - 8, (d, t, age) -> {
            float now = age + 6;
            for (Youkai y : l) y.draw(d, m, now, tsuki);
            // 提灯の火は本当に道を照らす
            float hi = CoreCurve.smooth((now - 42) / 8) * (1 - CoreCurve.smooth((now - TORI) / 8));
            if (hi > 0.02F) d.light(m.at(cho.s(now), cho.lat).add(0, 4, 0), 13, HI_RGB, hi * (2.2F + 0.4F * Mth.sin(now * 1.7F)));
            Vec3 w = m.at(l.getFirst().s(now), 0.6).add(0, 3, 0);
            if (hi > 0.02F) d.light(w, 9, 0xFF6A30, hi * 1.4F);
        });
        c.after(TATSU + 11, () -> cho.a.play("hyakki_chouchin/warau"));
        c.after(ARUKI, () -> {
            for (Youkai y : l) if (y != cho) y.a.play(y.clip, y.speed);
        });
        c.after(TATSU + 56, () -> cho.a.play(cho.clip));
        c.after(64, () -> kozou.a.play("hyakki_kozou/nozoku", 1.6F));
        c.after(90, () -> kozou.a.play(kozou.clip, 2));
        c.after(TOBU + TOBI, () -> {
            Vec3 p = m.at(l.get(8).s(TOBU + TOBI), 0);
            FxScreen.shake(0.45F, 9, p, 60);
            c.emit("dust_ring_side").ramp(c.dustRamp(p)).matte().at(p).ring(2.5F, 0.6F).outward().speed(0.2F, 0.4F).drag(0.88F).life(16, 26).size(1.4F, 2.6F).alpha(Curve.HOLD_FADE).playSpeed().burst(14);
        });
        // 起き上がる紙の埃
        for (Youkai y : l) c.after(y.okiru + 5, () -> c.emit("dust_kick").ramp(FxRamp.stops(0F, 0x6A5A48, 0.5F, 0xCDB88E, 0.8F, 0xF2E4C0, 1F, 0xFFF6DC)).matte().at(m.at(y.s0, y.lat)).ring(y.size * 0.9F, 0.4F).outward().speed(0.05F, 0.14F).drag(0.88F).life(10, 18).size(0.4F, 0.9F).alpha(Curve.HOLD_FADE).playSpeed().burst(5));
        // 拍ごとに地が鳴る
        for (int b = ARUKI; b < TORI; b += HAKU) {
            int t0 = b;
            c.after(b, () -> {
                FxScreen.shake(t0 % 20 == 10 ? 0.16F : 0.10F, 4, m.at(6 + susumi(t0), 0), 26);
                for (Youkai y : l) {
                    if (y.uku > 0 || y.size < 2) continue;
                    double g = y.lat + (t0 / HAKU % 2 == 0 ? -0.5 : 0.5);
                    c.emit("dust_kick").ramp(FxRamp.stops(0F, 0x4A3E3A, 0.5F, 0xA8947A, 0.8F, 0xDCC8A0, 1F, 0xF6E8C8)).matte().at(m.at(y.s(t0) + 0.5, g)).ring(0.5F, 0.4F).outward().lift(0.02F).speed(0.05F, 0.12F).drag(0.86F).life(8, 15).size(0.35F, 0.8F).alpha(Curve.HOLD_FADE).playSpeed().burst(3);
                }
            });
        }
        // 輪入道の火の粉
        c.every(2, i -> {
            if (i * 2 < ARUKI - 8 || i * 2 > TORI) return;
            Vec3 w = m.at(l.getFirst().s(i * 2), 0.6).add(0, 3.2, 0);
            c.emit("fire_spark").ramp(FxRamp.FIRE).glow(1).bloom(1).at(w).sphere(3.4F, 1).dir(m.f.scale(-1).add(0, 0.5, 0), 40).speed(0.05F, 0.16F).gravity(-0.003F).drag(0.95F).life(12, 26).size(0.06F, 0.14F).alpha(Curve.HOLD_FADE).burst(2);
        });
    }

    // ------------------------------------------------------------ 大入道

    /** 模型の 1px が何ブロックか、掌の落ちる所から足元までの長さ */
    private static final float TODOKU = 58 / 16F;

    private static void nyuudou(FxContext c, Vec3 te, Vec3 f, float size, Vec3 tsuki, Ayakashi n) {
        Vec3 foot = te.subtract(f.scale(TODOKU * size));
        n.play("oonyuudou/arawareru", 0.0001F);
        c.after(NYUUDOU, () -> n.play("oonyuudou/arawareru"));
        c.draw(NYUUDOU, OWARI - NYUUDOU - 8, (d, t, age) -> {
            float now = age + NYUUDOU, gone = CoreCurve.smooth((now - TORI - 2) / 7), tear = CoreCurve.clamp((now - TORI - 8) / 14);
            n.atsumi = Math.max(0.03F, 1 - gone);
            n.sumi = gone * 0.55F;
            n.kake = tear * tear;
            n.tsuki = tsuki;
            n.sen = 0.8F;
            Vec3 p = foot.add(0, -tear * tear * size * 2.2, 0);
            if (Ayakashi.mieru(foot.add(0, size * 2.2, 0), size * 4.5)) n.draw(d.at(p).face(f), size);
            else n.draw(d.at(p).face(f), size);
            Vec3 j = n.at("juzu");
            float on = CoreCurve.smooth((now - NYUUDOU - 12) / 10) * (1 - gone);
            if (j != null && on > 0.02F) {
                d.light(j.add(f.scale(size * 0.5)), size * 2.6F, HI_RGB, 2.4F * on);
                Vec3 k = n.at("kao");
                if (k != null) d.light(k.add(f.scale(size * 0.4)), size * 1.6F, 0xFFC890, 1.2F * on);
            }
        });
        // 落ちる掌の影が、地に広がる
        FxStyle kage = FxStyle.sprite("ink_blot").ramp(FxRamp.stops(0F, 0x04030A, 0.5F, 0x0A0714, 1F, 0x1A1226)).glow(0);
        c.draw(OTOSU - 9, 9, (d, t, age) -> d.decal(kage.alpha(0.55F + 0.4F * age / 9), te, size * (0.35F + 0.65F * CoreCurve.smooth(age / 9)), 0.4F, 4));
        // 起き上がる時に背の地面が割れる
        c.after(NYUUDOU, () -> {
            Vec3 p = foot;
            c.emit("smoke_billow").ramp(FxRamp.stops(0F, 0x05040A, 0.4F, 0x1A1428, 0.75F, 0x4A3E60, 1F, 0x8A7CA0)).glow(0).lit(0).at(p).ring(size * 1.6F, size * 0.4F).outward().lift(0.10F).speed(0.10F, 0.30F).drag(0.94F).life(40, 80).size(size * 0.5F, size * 1.0F).sizeCurve(Curve.of(0, 0.35F, 0.3F, 0.85F, 1, 1)).erode(Curve.of(0, 0.05F, 0.5F, 0.25F, 1, 1)).playSpeed().rate(1.2F, 26);
            FxScreen.shake(0.35F, 26, foot, 70);
        });
    }

    private static void tenohira(FxContext c, Michi m, Vec3 te, float size) {
        FxStyle ware = FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x040308, 0.6F, 0x0C0814, 1F, 0x2A1C30)).glow(0);
        c.draw(OTOSU, OWARI - OTOSU, (d, t, age) -> {
            float o = CoreCurve.back(age / 3), g = CoreCurve.smooth((age - 40) / 14);
            d.decal(ware.erode(g), te, size * 1.25F * o, 1.1F, 5);
        });
        c.after(OTOSU, () -> {
            FxRamp dust = c.dustRamp(te);
            c.emit("dust_ring_side").ramp(dust).matte().at(te.add(0, 0.4, 0)).ring(size * 0.5F, 0.6F).outward().speed(0.30F, 0.60F).drag(0.88F).life(20, 34).size(size * 0.22F, size * 0.42F).sizeCurve(Curve.of(0, 0.35F, 0.3F, 0.85F, 1, 1)).alpha(Curve.HOLD_FADE).playSpeed().burst(26);
            c.emit("rock_burst").ramp(dust).matte().at(te).ring(size * 0.45F, 0.5F).upward(26).speed(0.35F, 0.9F).gravity(0.04F).life(22, 40).size(0.5F, 1.4F).playSpeed().burst(18);
            c.emit("rock_chip_1").ramp(dust).matte().at(te).ring(size * 0.5F, 0.5F).upward(40).speed(0.4F, 1.1F).gravity(0.05F).bounce(0.4F).tumble().spin(-20, 20).life(40, 70).size(0.2F, 0.6F).burst(30);
            c.emit("shock_ring").ramp(FxRamp.stops(0F, 0x7A2A20, 0.5F, 0xF08A50, 1F, 0xFFF0D0)).glow(0.7F).bloom(0.6F).at(te.add(0, 0.5, 0)).flat().speed(0, 0).life(9, 9).size(size * 3.4F).sizeCurve(Curve.of(0, 0.35F, 0.3F, 0.85F, 1, 1)).playSpeed().burst(1);
            FxScreen.shake(1.0F, 22, te, 90);
            FxScreen.shake(0.3F, 40, te, 90);
        });
    }

    // ------------------------------------------------------------ 舞台

    static void emaki(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), base = c.pos, te = c.target;
        Michi m = new Michi(c, base, f);
        double far = te.subtract(base).multiply(1, 0, 1).length();
        // 手が的に届き、足元が術者の後ろへ来る大きさ
        float size = Mth.clamp((float) (far + 17) / TODOKU, 8, 13);
        double roof = c.level.clip(new ClipContext(base.add(0, 2, 0), base.add(0, 2 + size * 4.4, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation().y - base.y;
        size = Mth.clamp((float) roof / 4.3F, 2.6F, size);
        float sz = size;
        Vec3 tsuki = m.at(HATE + 3, 0).add(0, 4, 0), hi = tsuki.subtract(base);
        List<Youkai> l = retsu();
        Ayakashi n = new Ayakashi("jutsu/oonyuudou");
        kami(c, m);
        tsuki(c, tsuki);
        mukae(c, m, hi);
        gyouretsu(c, m, l, hi);
        nyuudou(c, te, f, sz, hi, n);
        tenohira(c, m, te, sz);
        Stage.sky(base.add(f.scale(10)), 220, YORU, 14, TORI - 6, 34).glowAt(tsuki);
        Stage.shine(() -> tsuki, 220, TSUKI_RGB, 0.42F, 16, TORI - 22, 26);
        if (c.mine()) {
            Stage.quiet(OWARI - 10);
            Stage.kage(AKA, () -> base.add(0, 1.4, 0));
            c.after(OTOSU - 5, () -> Stage.hush(5));
            c.after(OTOSU, () -> {
                Sakuga.hold(3, 0.06F);
            });
            c.after(OTOSU + 2, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 5, 5, 0x12060E, 0xF06A3C));
        }
        oto(c, m, te);
        if (c.entity() instanceof LivingEntity e) cuts(e, c, m, l, te, f, sz, tsuki, n);
    }

    /** 夕日の場所へ、版画の月が昇る */
    private static void tsuki(FxContext c, Vec3 at) {
        FxStyle s = FxStyle.texture(TSUKI).lit(0).soft(0).glow(0.12F).bloom(0.30F).bias(-20);
        c.draw(8, OWARI - 10, (d, t, age) -> {
            float in = CoreCurve.smooth(age / 22), out = CoreCurve.smooth((age + 8 - TORI - 8) / 18);
            double w = 56 * (0.86 + 0.14 * in);
            Vec3 p = at.add(0, -46 * (1 - in) - 50 * out, 0);
            d.at(p).faceCamera().quad(s.tint(0xFFFFFF), (float) w, (float) w);
        });
    }

    private static void oto(FxContext c, Michi m, Vec3 te) {
        boolean[] on = {true};
        c.after(TORI, () -> on[0] = false);
        c.after(ARUKI, () -> {
            if (c.entity() != null) {
                LoopSound.follow(c.entity(), "eiton.hyakkiyakou.taiko", 1.5F, () -> on[0] && c.entity() != null && c.entity().isAlive()).fade(1, 5);
                LoopSound.follow(c.entity(), "eiton.hyakkiyakou.fue", 1.1F, () -> on[0] && c.entity() != null && c.entity().isAlive()).fade(4, 8);
            }
        });
        c.after(TATSU, () -> NkSounds.play(c.level, m.at(4, 0), "eiton.hyakkiyakou.okiru", 2.6F, 1F));
        c.after(TATSU + 15, () -> NkSounds.play(c.level, m.at(8, 0), "eiton.hyakkiyakou.warau", 3F, 1F));
        c.after(NYUUDOU, () -> NkSounds.play(c.level, m.at(-6, 0), "eiton.hyakkiyakou.nyuudou", 5F, 1F));
        c.after(OTOSU - 12, () -> NkSounds.play(c.level, te, "eiton.hyakkiyakou.furiageru", 4F, 1F));
        c.after(TORI, () -> NkSounds.play(c.level, m.at(6, 0), "eiton.hyakkiyakou.tori", 5F, 1F));
        c.after(TORI + 6, () -> NkSounds.play(c.level, m.at(4, 0), "eiton.hyakkiyakou.maku", 3F, 1F));
    }

    // ------------------------------------------------------------ カット割り

    private static CutList.Spot spot(Michi m, double s, double lat, double up) {
        return CutList.at(m.at(s, lat).add(0, up, 0));
    }

    private static void cuts(LivingEntity e, FxContext c, Michi m, List<Youkai> l, Vec3 te, Vec3 f, float size, Vec3 tsuki, Ayakashi n) {
        CutList k = CutList.of(e, JutsuRank.S);
        Youkai cho = l.get(3), kozou = l.get(6), ushi = l.get(8);
        // 一: 道の先から。投げ開いた紙が足元へ走って来て、くぐり抜ける
        k.cut(13).from(spot(m, 8.5, 1.8, 0.7)).to(spot(m, 6.2, 1.5, 0.9)).look(k.me(0, 1.4, 0)).roll(7, 2).fov(-0.02F, -0.10F);
        // 二: 背から術者の頭を越え、紙の先を追って絵の上を飛ぶ。着く先に月
        k.cut(21).from(k.me(1.5, 0.8, -3.4)).to(spot(m, 25, -1.6, 5.2)).look(k.me(0, 2.2, 14)).lookTo(CutList.at(tsuki.add(0, -8, 0))).roll(-7, 5).fov(0.02F, 0.16F).ease(CutList::inOut).free().wipe(Sakuga.Wipe.HARAI, 7, 0xE8D8B0);
        // 三: 紙の上すれすれ。絵が起きて厚みを持つ
        k.cut(15).from(spot(m, 10.6, 5.6, 1.0)).to(spot(m, 9.4, 5.0, 1.8)).look(spot(m, 4.2, 0, 1.0)).lookTo(spot(m, 3.4, 0.4, 3.6)).roll(-6, -2).fov(0.06F, 0.0F).free();
        // 四: 骸骨武者のあいだから、提灯の笑い
        Vec3 ch = m.at(cho.s0, cho.lat).add(0, cho.uku + cho.size * 1.05, 0);
        k.cut(14).from(CutList.at(ch.add(f.scale(7.6)).add(m.r.scale(1.4)).add(0, -1.8, 0))).to(CutList.at(ch.add(f.scale(5.9)).add(m.r.scale(0.4)).add(0, -0.8, 0))).look(CutList.at(ch)).roll(9, -4).fov(0.02F, -0.04F).free().wipe(Sakuga.Wipe.KIRI, 5, HI_RGB);
        // 五: 真横からの絵巻。行列の尻から頭へ、巻物を繰るように流す。版画の刷りから色が起きる
        int lr = k.side(m.at(9, 0), -15, 4, 0, m.at(0, 0), m.at(18, 0)) > 0 ? -1 : 1;
        k.cut(33).from(spot(m, -4, lr * 14.5, 3.4)).to(spot(m, 23, lr * 14.0, 3.8)).look(spot(m, -3, 0, 3.6)).lookTo(spot(m, 24, 0, 3.7)).fov(-0.04F, -0.04F).ease(CutList::linear).free().wipe(Sakuga.Wipe.YABURE, 8, 0xE8D8B0);
        if (c.mine() && !Minecraft.getInstance().options.getCameraType().isFirstPerson()) c.after(63, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 9, 9, 0x14163A, 0xF2DDAE));
        // 六: 牛鬼の足のあいだから見上げる。そのまま頭上へ跳ぶ
        double us = ushi.s(104);
        k.cut(22).from(spot(m, us + 7.6, 0.6, 0.5)).to(spot(m, us + 5.6, 0.2, 0.45)).look(spot(m, us + 1.4, 0, 2.6)).lookTo(spot(m, us + 3.0, 0, 5.4)).roll(-10, -5).fov(0.14F, 0.12F).free();
        // 七: 術者の前から。背の地平に禿げ頭が昇り、目が開き、覆いかぶさる
        Vec3 foot = te.subtract(f.scale(TODOKU * size));
        k.cut(16).from(k.me(-1.8, 0.7, 5.6)).to(k.me(-1.0, 0.5, 6.6)).look(k.me(0, 2.8, -4)).lookTo(CutList.at(foot.add(f.scale(size * 0.9)).add(0, size * 3.2, 0))).roll(5, 0).fov(0.06F, 0.12F).free().wipe(Sakuga.Wipe.SUMI, 7, 0xC8301E);
        // 八: のぞき込む顔
        Vec3 kao = foot.add(f.scale(size * 45 / 16)).add(0, size * 26 / 16, 0);
        k.cut(16).from(CutList.at(kao.add(f.scale(size * 0.98)).add(m.r.scale(-size * 0.26)).add(0, -size * 1.12, 0))).to(CutList.at(kao.add(f.scale(size * 0.74)).add(m.r.scale(-size * 0.10)).add(0, -size * 0.98, 0))).look(() -> n.at("kao") == null ? kao : n.at("kao")).roll(-8, 4).fov(0.02F, -0.04F).free();
        // 九: 地に伏せて、落ちて来る掌を見上げる。打つと土煙の中を引く
        k.cut(12).from(CutList.at(te.add(f.scale(7.4)).add(m.r.scale(0.8)).add(0, 0.9, 0))).to(CutList.at(te.add(f.scale(6.4)).add(m.r.scale(0.4)).add(0, 0.6, 0))).look(CutList.at(te.add(f.scale(-size * 0.5)).add(0, size * 1.9, 0))).lookTo(CutList.at(te.add(0, 3.6, 0))).roll(5, -2).fov(0.16F, 0.12F).ease(CutList::in).free().wipe(Sakuga.Wipe.HARAI, 5, 0x8A1E18);
        // 横から。掌が地を打ち、土の輪が広がり、大入道の全身が見える
        k.cut(17).from(CutList.at(te.add(m.r.scale(lr * 13)).add(f.scale(1.5)).add(0, 1.0, 0))).to(CutList.at(te.add(m.r.scale(lr * 17.5)).add(f.scale(5)).add(0, 2.6, 0))).look(CutList.at(te.add(f.scale(-2)).add(0, 2.2, 0))).lookTo(CutList.at(te.add(f.scale(-size * 1.3)).add(0, size * 1.05, 0))).roll(-6, 0).fov(0.08F, 0.14F).free();
        // 十: 鶏の声。大入道も妖も平らな絵に戻って崩れ、紙がカメラの下をくぐって手元へ巻き戻る
        k.cut(11).from(spot(m, 27, lr * 13, 1.6)).to(spot(m, 24, lr * 11.5, 1.8)).look(CutList.at(foot.add(f.scale(size * 0.5)).add(0, size * 2.4, 0))).lookTo(CutList.at(foot.add(f.scale(size * 0.7)).add(0, size * 1.5, 0))).roll(4, 1).fov(0.10F, 0.06F).wipe(Sakuga.Wipe.HIKARI, 6, 0xFFC070).free();
        k.cut(13).from(spot(m, 11, lr * 6.6, 2.2)).to(spot(m, 7.2, lr * 5.2, 1.6)).look(k.me(0, 2.2, 0)).lookTo(k.me(0, 1.2, 0)).roll(-3, 0).fov(0.06F, 0.0F).free();
        // 十一: 紐を結ぶ
        k.cut(OWARI - 206).from(k.me(1.25, 1.25, 2.5)).to(k.me(1.35, 1.40, 1.25)).look(k.me(0, 1.2, 0.35)).roll(-3, 0).fov(-0.02F, -0.10F);
        k.out(8);
        // 一人称: 月 → 右を跳ねる唐傘 → 左からのぞく小僧 → 頭上をまたぎ、跳び越えていく牛鬼 → 真上から逆さにのぞく顔 → 落ちる掌
        k.gaze(6, 16, k.me(0, 9, 30), 0.85F).gaze(36, 8, k.me(1.6, 1.8, 6), 0.7F, 3, 0).gaze(52, 8, () -> l.get(7).a.at("eye"), 0.6F, -3, 0).gaze(64, 7, () -> kozou.a.at("eye"), 0.95F, -4, -0.2F)
            .gaze(90, 10, k.me(0, 3.6, 6), 0.8F, 3, 0).gaze(TOBU + 1, 7, () -> ushi.a.at("hara"), 0.75F, 0, 0.3F).gaze(125, 9, k.me(0, 16, 7), 0.95F, 0, -0.2F).gaze(136, 6, () -> n.at("kao"), 0.95F, 0, -0.3F)
            .gaze(150, 6, k.me(1.5, 12, 9), 0.75F, 4, 0).gaze(OTOSU - 2, 3, CutList.at(te.add(0, 1.5, 0)), 0.9F, 0, 0)
            .gaze(OTOSU + 1, 4, CutList.at(te.add(0, 3, 0)), 0.7F, -4, 1.2F).gaze(TORI + 4, 12, k.me(0, 3, 14), 0.6F).gaze(OWARI - 8, 10, null, 0);
        k.play();
    }
}
