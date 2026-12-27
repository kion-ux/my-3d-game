package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Sunadaki.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.saton.Sunadaki;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 砂遁・砂滝の見た目。時刻は Sunadaki（サーバー）と同じ数を読む。穴は砂時計のくびれ、山は点ごとに高さを持つ一枚の布 */
final class SunadakiFx {
    /** 金の砂: 焦げ茶の陰 → 飴 → 山吹 → 白金 */
    private static final FxRamp KIN = FxRamp.stops(0F, 0x4A2A0C, 0.28F, 0xA06A22, 0.55F, 0xDFA63E, 0.8F, 0xFAD983, 1F, 0xFFFBE4);
    /** 積もった砂: 乾いた麦わら色。落ちる筋の金より白い */
    private static final FxRamp TSUMORI = FxRamp.stops(0F, 0x6E5230, 0.3F, 0xB5905A, 0.58F, 0xDDBE84, 0.82F, 0xF3E0B2, 1F, 0xFFFBEA);
    private static final int M = 40;

    private SunadakiFx() {}

    static void register() {
        FxRegistry.register("saton/sunadaki/taki", SunadakiFx::taki);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    /** 流れの太さ */
    private static float futosa(float t) {
        if (t < FUTOI) return 0.045F + 0.05F * smooth((t - ANA) / (FUTOI - ANA));
        return 0.095F + 0.42F * smooth((t - FUTOI) / (float) (TOGIRE - FUTOI - 4));
    }

    private static void taki(FxContext c) {
        Entity e = c.param(1, 0) > 0.5F ? c.entity() : null;
        Vec3 at = c.pos;
        float high = c.param(0, 13), tall = c.param(2, 1.8F), peak = Math.max(1.42F, Math.min(tall * 0.80F, 3.0F));
        Vec3 ana = at.add(0, high, 0);
        // 埋まる場所: 足を取るまでは相手を追う（サーバーと同じ決まり）
        Vec3[] soko = {at};
        c.every(TORU + 1, t -> {
            if (e == null || !e.isAlive() || Math.hypot(e.getX() - at.x, e.getZ() - at.z) >= 5) return;
            Vec3 p = e.position();
            FxGround g = FxGround.around(c.level, p, 1);
            soko[0] = new Vec3(p.x, g.height(p.x, p.z), p.z);
        });
        ana(c, ana);
        nagare(c, e, ana, soko);
        c.after(TODOKU, () -> yama(c, soko, peak));
        NkSounds.play(c.level, ana, "saton.taki.ana", 4F, 1);
        c.after(TODOKU - 4, () -> NkSounds.play(c.level, soko[0].add(0, 1, 0), "saton.taki.sara", 3F, 1));
        c.after(FUTOI, () -> NkSounds.play(c.level, soko[0].add(0, 1, 0), "saton.taki.futoi", 4F, 1));
        c.after(DOSA, () -> dosa(c, soko[0], peak));
    }

    // ------------------------------------------------------------ 穴

    private static void ana(FxContext c, Vec3 ana) {
        FxStyle kuchi = FxStyle.texture(NkId.of("textures/jutsu/saton/sunadaki_ana.png")).lit(0.35F).glow(0.55F).bloom(0.1F).soft(0).edgeSoft(0.1F);
        FxStyle fuchi = FxStyle.tile("noise", "flow").uvA(6, 1).uvB(3, 1).scrollA(0.004F, 0.01F).ramp(KIN).glow(0).bloom(0).lit(0.8F).soft(0).solid(true);
        FxStyle hikari = FxStyle.glow().ramp(KIN).glow(1).bloom(0.3F);
        int life = DOSA + 16;
        c.draw(ANA - 2, life - ANA + 2, (d, t, age) -> {
            float on = CoreCurve.back(age / 6F), off = smooth((age - (life - ANA - 7)) / 8F), big = smooth((age + ANA - 2 - DOSA + 8) / 5F), r = 1.15F * on * (1 - off) * (1 + 0.95F * big);
            if (r < 0.02F) return;
            d.billboard(hikari.alpha(0.30F * on * (1 - off)), ana, 3.2F * r, 0);
            d.at(ana).rotY(age * 1.6F).floor(kuchi, r, r);
            // 縁: 崩れかけた砂の輪。内へ巻き込む
            d.at(ana).lathe(fuchi, 28, 7, (u, v, m) -> {
                float a = v * Mth.TWO_PI;
                m.set(r * (0.99F + 0.13F * Mth.cos(a)), r * 0.13F * Mth.sin(a) + 0.02F, 1, 0.45F + 0.4F * Mth.sin(a));
            });
        });
        // 縁からこぼれる粒
        c.emit("sand_grain").ramp(KIN).lit(0.7F).glow(0.3F).at(ana).ring(1.2F, 0.25F).speed(0, 0.02F).gravity(0.03F).life(12, 26).size(0.03F, 0.06F).pickFrame().after(ANA).rate(1.6F, DOSA);
    }

    // ------------------------------------------------------------ 流れ

    private static void nagare(FxContext c, Entity e, Vec3 ana, Vec3[] soko) {
        FxStyle naka = FxStyle.tile("flow", "noise").uvA(3.5F, 1).uvB(5, 1).scrollA(-0.42F, 0).scrollB(-0.30F, 0.01F).calm(0.45F).ramp(KIN).glow(0.18F).bloom(0.05F).lit(0.75F).soft(0).solid(true);
        FxStyle soto = FxStyle.tile("flow", "noise").uvA(3, 1).uvB(4, 1).scrollA(-0.36F, 0).warp(0.2F).calm(0.35F).ramp(KIN).glow(0.25F).bloom(0.1F).lit(0.7F).soft(0.2F).edge(0.34F, 0.36F).edgeSoft(0.25F);
        FxPath p = new FxPath();
        int kireru = TOGIRE;
        c.draw(ANA, DOSA + 6 - ANA, (d, t, q) -> {
            float age = q + ANA;
            double top = ana.y, low = teppen(e, soko[0], age), len = top - low;
            // 糸の先と、切れた尻
            double saki = Math.min(1, (age - ANA) * OCHI / len), ato = Math.max(0, (age - kireru) * OCHI * 1.2 / len);
            if (ato < saki) suji(d, p, naka, soto, ana, soko[0], low, (float) ato, (float) saki, futosa(age), age);
            // 残り全部: 大きな塊が、ひとかたまりで落ちる
            float o = age - (DOSA - 6);
            if (o > 0) {
                double h1 = Math.min(1, o / 6F * 1.02), h0 = Math.max(0, (o - 3.5F) / 6F);
                if (h1 - h0 <= 0.05) return;
                for (int pass = 0; pass < 2; pass++) {
                    p.clear();
                    for (int i = 0; i <= 18; i++) {
                        float u = i / 18F;
                        double k = Mth.lerp(u, h0, h1);
                        float w = 1.55F * (float) Math.pow(Math.sin(Math.PI * Math.min(0.98, 0.10 + 0.80 * u)), 0.6) * (0.9F + 0.14F * Mth.sin(i * 1.9F + age)) * (pass == 0 ? 1 : 1.22F);
                        p.add(Mth.lerp(k, ana.x, soko[0].x), Mth.lerp(k * k * 0.4 + k * 0.6, top, low - 0.4), Mth.lerp(k, ana.z, soko[0].z), w, 1);
                    }
                    d.tube(pass == 0 ? naka : soto.erode(0.15F), p, 14);
                }
            }
        });
        // 当たって割れる砂
        c.every(TOGIRE + 6, t -> {
            if (t < TODOKU - 2) return;
            float w = futosa(t);
            Vec3 h = new Vec3(soko[0].x, teppen(e, soko[0], t) + 0.05, soko[0].z);
            c.emit("sand_grain").ramp(KIN).lit(0.75F).glow(0.15F).at(h).sphere(w * 0.7F).upward(70).speed(0.05F, 0.10F + 0.26F * w).gravity(0.035F).bounce(0.3F).life(8, 18).size(0.025F, 0.05F + 0.05F * w).pickFrame().burst(4 + (int) (26 * w));
            if (t > FUTOI && t % 2 == 0) c.emit("smoke_sand").ramp(KIN).matte().at(h).sphere(0.3F).outward().speed(0.04F, 0.11F).drag(0.92F).life(12, 22).size(0.35F, 0.9F).sizeCurve(Curve.POP).alpha(0.35F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.3F, 0.12F, 1, 1)).burst(1);
        });
    }

    /** 砂が当たる高さ: 相手の頭、いなければ地面 */
    private static double teppen(Entity e, Vec3 soko, float age) {
        return e != null && e.isAlive() && Math.hypot(e.getX() - soko.x, e.getZ() - soko.z) < 1.6 ? e.getY() + e.getBbHeight() * 0.98 : soko.y + 1.4 * Sunadaki.yama(age);
    }

    private static void suji(FxDraw d, FxPath p, FxStyle naka, FxStyle soto, Vec3 ana, Vec3 soko, double low, float a, float b, float w, float age) {
        for (int pass = 0; pass < 2; pass++) {
            p.clear();
            for (int i = 0; i <= 26; i++) {
                float u = Mth.lerp(i / 26F, a, b), thin = (0.62F + 0.38F * (1 - u)) * (1 + 0.10F * Mth.sin(u * 40 - age * 2.3F));
                // 相手が動けば、糸は遅れてしなる
                double k = Math.pow(u, 1.6);
                p.add(Mth.lerp(k, ana.x, soko.x) + 0.02 * Mth.sin(u * 9 - age * 0.5F), Mth.lerp(u, ana.y, low), Mth.lerp(k, ana.z, soko.z), w * thin * (pass == 0 ? 1 : 1.45F) * Math.min(1, 0.3F + (26 - i) / 5F), 1);
            }
            if (pass == 0) d.tube(naka, p, 8);
            else if (w > 0.07F) d.tube(soto.erode(0.25F), p, 8);
        }
    }

    // ------------------------------------------------------------ 山

    private static void yama(FxContext c, Vec3[] soko, float peak) {
        // 細かな粒のむらだけを残して均す。形は頂点の明暗で見せる
        FxStyle hada = FxStyle.tile("noise").uvA(13, 13).calm(0.90F).ramp(TSUMORI).glow(0).bloom(0).lit(0.9F).soft(0).edgeSoft(0.10F);
        FxStyle chiri = FxStyle.tile("noise").uvA(44, 3).calm(0.5F).heat(0.9F).ramp(TSUMORI).glow(0).bloom(0).lit(0.9F).soft(0).edge(0.02F, 0.6F).edgeSoft(0.12F);
        FxGround[] g = {null};
        float[] take = new float[(M + 1) * (M + 1)];
        int life = DOSA + UMARU + KUZURE - TODOKU;
        float w0 = 0.78F, kaku = c.rand(0, 6);
        c.draw(life, (d, t, q) -> {
            float age = q + TODOKU, rate = Sunadaki.yama(age), end = smooth((age - DOSA - UMARU) / KUZURE);
            Vec3 o = soko[0];
            if (g[0] == null && age > TORU + 1) {
                g[0] = FxGround.around(c.level, o, (float) HIROSA + 1);
                for (int j = 0; j <= M; j++) for (int i = 0; i <= M; i++) take[j * (M + 1) + i] = (float) (g[0].height(o.x + (i / (float) M * 2 - 1) * HIROSA * 1.1, o.z + (j / (float) M * 2 - 1) * HIROSA * 1.1) - o.y);
            }
            // 落ちた瞬間だけ、山は一度ふくらんで沈む
            float boyon = age > DOSA ? 0.16F * (float) Math.exp(-(age - DOSA) * 0.35F) * Mth.cos((age - DOSA) * 0.9F) : 0, tall = peak * rate * (1 + boyon) * (1 - 0.9F * end), wide = (float) HIROSA * Mth.lerp((float) Math.pow(rate, 0.6), 0.22F, 1) * (1 + 0.18F * end);
            d.at(o).cloth(hada, M, M, (u, v, n) -> {
                float x = (u * 2 - 1) * (float) HIROSA * 1.1F, z = (v * 2 - 1) * (float) HIROSA * 1.1F, r = Mth.sqrt(x * x + z * z), a = (float) Mth.atan2(z, x);
                float edge = wide * (1 + 0.07F * Mth.sin(a * 3 + kaku) + 0.05F * Mth.sin(a * 7 + 2 * kaku)), k = r / edge, h = k >= 1 ? 0 : tall * Mth.cos(k * Mth.HALF_PI);
                // 流れ落ちる筋
                float suji = Mth.sin(a * 11 + 1.3F * Mth.sin(r * 2.1F - age * (age < DOSA + 6 ? 0.5F : 0.02F)));
                int m = Math.round(v * M) * (M + 1) + Math.round(u * M);
                n.set(x, take[m] + h + 0.045F * suji * Math.min(1, h) + 0.02F, z);
                // 日の側は明るく、裾は濃く
                n.heat = w0 + 0.22F * (-x - z) / Math.max(0.6F, r) * Math.min(1, r) * Mth.sin(Math.min(1, k) * Mth.HALF_PI) + 0.10F * suji * Mth.sin(Math.min(1, k) * Mth.PI) - 0.16F * k * k;
                // 裾は侵食で毛羽立たせず、地面の下へもぐらせて、すっきり切る
                if (k > 0.94F) n.y -= 0.9F * (k - 0.94F);
                n.erode = Math.max(k > 1.16F ? 1 : 0, smooth((end - 0.35F - 0.4F * SunaNami.hash(m)) / 0.3F));
            });
            // 裾にこぼれた薄い砂
            if (g[0] != null && end < 1) d.groundRing(chiri.alpha(0.8F).erode(0.30F + 0.70F * end), o, wide * 0.92F, wide * 1.13F, 0.03F, g[0]);
        });
        // 斜面を転げる粒。埋まっている間もときどき崩れる
        c.every(life - KUZURE, t -> {
            if (t > DOSA + 14 - TODOKU && t % 9 != 0) return;
            float rate = Sunadaki.yama(t + TODOKU), a = c.rand(0, Mth.TWO_PI), r = 0.4F + 0.5F * rate;
            Vec3 f = new Vec3(Mth.cos(a), 0, Mth.sin(a)), p = soko[0].add(f.scale(r)).add(0, peak * rate * 0.95F + 0.1, 0);
            c.emit("sand_grain").ramp(KIN).lit(0.8F).at(p).sphere(0.15F).dir(f.add(0, -0.2, 0), 20).speed(0.05F, 0.12F).gravity(0.02F).bounce(0.25F).life(12, 24).size(0.025F, 0.055F).pickFrame().burst(5);
        });
        c.after(life - KUZURE, () -> {
            NkSounds.play(c.level, soko[0].add(0, 0.6, 0), "saton.taki.kuzure", 3F, 1);
            c.emit("sand_grain").ramp(KIN).lit(0.8F).at(soko[0].add(0, 0.9, 0)).sphere(0.9F).outward().speed(0.06F, 0.2F).gravity(0.03F).bounce(0.3F).life(14, 26).size(0.03F, 0.08F).pickFrame().burst(70);
            c.emit("smoke_sand").ramp(KIN).matte().at(soko[0].add(0, 0.3, 0)).ring(2.4F, 1.5F).outward().speed(0.05F, 0.12F).drag(0.93F).life(18, 30).size(0.7F, 1.5F).sizeCurve(Curve.POP).alpha(0.4F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.3F, 0.12F, 1, 1)).burst(9);
        });
    }

    // ------------------------------------------------------------ どさっ

    private static void dosa(FxContext c, Vec3 at, float peak) {
        NkSounds.play(c.level, at.add(0, 1, 0), "saton.taki.dosa", 6F, 1);
        FxScreen.shake(0.55F, 9, at, 36);
        FxGround g = FxGround.around(c.level, at, 9);
        FxStyle kan = FxStyle.tile("flow", "noise").uvA(7, 1).uvB(4, 1).scrollA(0, -0.05F).warp(0.3F).calm(0.45F).ramp(KIN).glow(0.05F).bloom(0).lit(0.85F).soft(0.2F).edge(0.12F, 0.42F).edgeSoft(0.2F);
        // 冠: 砂が輪になって跳ね上がり、先から千切れる
        c.draw(13, (d, t, age) -> d.at(at.add(0, peak * 0.35, 0)).lathe(kan.erode(0.05F + 0.95F * t * t), 40, 8, (u, v, m) -> {
            float o = CoreCurve.out(t), s = 1.5F + 3.2F * o, up = 2.1F * Mth.sin(Math.min(1, t * 1.25F) * Mth.PI * 0.8F);
            m.set(s * (0.75F + 0.45F * v * v), up * v - 0.9F * t, 1, 0.55F + 0.35F * v);
            m.erode = 0.75F * v * v * t;
        }));
        FxStyle nami = FxStyle.tile("noise", "flow").uvA(9, 1).scrollA(0, -0.04F).calm(0.4F).ramp(KIN).glow(0).bloom(0).lit(0.8F).soft(0.3F).edge(0.16F, 0.36F);
        c.draw(16, (d, t, age) -> {
            float o = CoreCurve.out(t);
            d.groundRing(nami.alpha(0.9F).erode(t), at, 2.2F + 4.6F * o, 3.4F + 5.4F * o, 0.75F * (1 - t), g);
        });
        c.emit("sand_grain").ramp(KIN).lit(0.8F).at(at.add(0, peak, 0)).ring(1.2F, 0.8F).upward(50).speed(0.15F, 0.55F).gravity(0.04F).bounce(0.3F).life(14, 30).size(0.03F, 0.10F).streak(0.9F).pickFrame().burst(150);
        c.emit("smoke_sand").ramp(KIN).matte().at(at.add(0, 0.4, 0)).ring(2.4F, 0.8F).outward().speed(0.14F, 0.34F).drag(0.89F).lift(0.012F).life(18, 34).size(0.9F, 2.1F).sizeCurve(Curve.POP).alpha(0.6F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.3F, 0.1F, 1, 1)).burst(18);
        // 頭にも最後のひと盛り。ぱらぱらと落ちる
        c.emit("sand_grain").ramp(KIN).lit(0.8F).at(at.add(0, peak + 0.4, 0)).sphere(0.3F).speed(0, 0.02F).gravity(0.012F).life(20, 34).size(0.025F, 0.05F).pickFrame().after(8).rate(2, 22);
    }
}
