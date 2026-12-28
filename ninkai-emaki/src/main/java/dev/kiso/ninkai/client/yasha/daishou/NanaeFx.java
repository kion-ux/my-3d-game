package dev.kiso.ninkai.client.yasha.daishou;

import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import dev.kiso.ninkai.entity.yasha.daishou.Nanae;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 北斗七重塔の絵。空の北斗、星から落ちる七つの鐘、積み上がる塔、長い影、そして星へ帰る灯 */
final class NanaeFx {
    /** 七つ星の主題（D A Bb G A Eb D）の、音の高さ */
    private static final float[] NE = {1, 1.498F, 1.587F, 1.335F, 1.498F, 1.0595F, 2};
    private static final FxRamp HIKARI = FxRamp.stops(0F, 0x1A2A5A, 0.3F, 0x5A7AC8, 0.6F, 0xBCD4FF, 0.85F, 0xF4F8FF, 1F, 0xFFFFFF), TOMOSHI = FxRamp.stops(0F, 0x5A2A08, 0.35F, 0xC87820, 0.7F, 0xFFCE70, 1F, 0xFFFFFF);
    private static final FxStyle HOSHI = FxStyle.flare().ramp(HIKARI).glow(1).bloom(0.9F).soft(0), SUJI = FxStyle.tile("flow", "noise").ramp(HIKARI).glow(0.8F).bloom(0.6F).uvA(3, 1).uvB(5, 1).edge(0.05F, 0.35F).soft(0), O = FxStyle.tile("fude", "noise").ramp(HIKARI).glow(0.8F).bloom(0.6F).uvA(2, 1).uvB(3, 1).edge(0.10F, 0.35F).soft(0);
    private static final FxStyle KAGE = FxStyle.tile("noise").ramp(DaiButai.YAMI).glow(0).bloom(0).edge(0, 0.20F).soft(0), FUCHI = FxStyle.tile("fude", "noise").ramp(DaiButai.HIKU).glow(0.6F).bloom(0.5F).uvA(7, 1).uvB(9, 1).edge(0, 0.25F).soft(0), SEN = FxStyle.tile("flow", "noise").ramp(DaiButai.HIKU).glow(0.4F).bloom(0.25F).uvA(5, 1).uvB(7, 2).scrollA(-0.10F, 0).edge(0.02F, 0.08F).soft(0);
    private static final FxStyle KUSARI = FxStyle.tile("noise").ramp(DaiButai.TETSU).glow(0.05F).bloom(0).lit(0.8F).solid(true), KUDAKE = FxStyle.tile("smoke", "noise").ramp(DaiButai.TSUCHI).glow(0).bloom(0).lit(0.8F).uvA(6, 1).uvB(8, 1).edge(0, 0.34F).soft(0);
    private static final float OOKISA = 1.78F, TOU = 1.45F;

    /** いま演じている一幕 */
    private static final class Maku {
        DaiButai b;
        Vec3 home, f, r, aim;
        long since;
        float first, h, tsumu, strike, kire = -1, kimaru = -1, taore = -1;
        final FxModel[] kane = new FxModel[7];
        final float[] naru = new float[7];
        final FxModel tou = new FxModel("yasha/nanatsu").wind(0.2F);
        int clip;

        float time(float partial) {
            return b.who.level().getGameTime() - since + partial;
        }

        float ochi(int i) {
            return first + Nanae.OCHI[i] * h;
        }

        Vec3 star(int i) {
            // 挑む者の正面の空。奥へ向かうほど高い
            return home.add(f.scale(-62)).add(r.scale(Nanae.HOSHI[i][0] * 3.7)).add(0, 44 + Nanae.HOSHI[i][1] * 3.4, 0);
        }

        Vec3 naka() {
            return home.add(f.scale(-62)).add(0, 46, 0);
        }

        Vec3 seki(int i) {
            return Nanae.at(home, f, i);
        }

        /** 塔の根元と、前への傾き（度） */
        Vec3 ne(float t) {
            float up = CoreCurve.smooth((t - tsumu - 38) / 12F);
            Vec3 stand = home.add(f.scale(-7)), hand = home.add(aim.scale(1.0)).add(0, 1.5, 0);
            return stand.lerp(hand, up).add(0, 1.6 * Math.sin(Math.PI * up), 0);
        }

        float kata(float t) {
            float up = CoreCurve.smooth((t - tsumu - 38) / 12F), s = t - strike;
            if (s >= 0) return 88;
            if (s > -12) return Mth.lerp((float) Math.pow((s + 12) / 12F, 3.2), -32, 88);
            if (s > -26) return Mth.lerp(CoreCurve.smooth((s + 26) / 13F), -11, -32);
            return -11 * up + 1.6F * up * Mth.sin(t * 0.13F);
        }
    }

    private static Maku now;

    private NanaeFx() {}

    static void register() {
        FxRegistry.register("yasha/dai/nanae", NanaeFx::hajime);
        FxRegistry.register("yasha/dai/nanae_ochi", NanaeFx::ochi);
        FxRegistry.register("yasha/dai/nanae_narasu", NanaeFx::narasu);
        FxRegistry.register("yasha/dai/nanae_kireru", NanaeFx::kireru);
        FxRegistry.register("yasha/dai/nanae_sen", NanaeFx::sen);
        FxRegistry.register("yasha/dai/nanae_kimaru", c -> {
            Maku m = now;
            if (m == null) return;
            m.aim = c.dir;
            m.kimaru = m.time(0);
            NkSounds.play(c.level, m.home.add(0, 8, 0), "yasha.dai.nanae_furu", 1.4F, 1, 0);
            NkSounds.play(c.level, m.home, "yasha.dai.fuchi", 1, 0.6F, 0);
            if (m.b.mine()) c.after(Nanae.KIME - 5, () -> Stage.hush(4));
        });
        FxRegistry.register("yasha/dai/nanae_taore", NanaeFx::taore);
        YashaOugi.register("daishoubou.nanae", (butai, l, ticks) -> {
            DaiButai b = (DaiButai) butai;
            Vec3 h = b.who.position(), o = b.who.home(), f = b.toward(), r = new Vec3(-f.z, 0, f.x), sora = o.add(f.scale(-62)).add(0, 46, 0);
            l.gaze(1, 9, () -> b.at(0, 2.2, 0.2), 0.9F, 0, 0.1F).gaze(18, 10, () -> sora, 0.95F, -4, -0.10F).gaze(38, 8, () -> o.add(0, 9, 0), 0.8F, 3, 0.1F).gaze(48, 6, () -> now == null ? sora : now.seki(0).add(0, 2, 0), 0.8F, 0, -0.1F).gaze(ticks - 6, 8, null, 0);
            Stage.shine(KomaganeFx.oku(h, f, r, -1.8, 3.4, 4.0), 14, 0xC4D8FF, 0.7F, 2, ticks - 6, 10).shade(0);
            // 掌が、天へ上がる
            l.cut(17).from(KomaganeFx.oku(o, f, r, 1.5, 0.5, 4.2)).to(KomaganeFx.oku(o, f, r, 1.0, 0.7, 3.5)).look(() -> b.at(0, 1.6, 0)).lookTo(() -> b.at(0, 2.9, 0)).fov(0.04F, 0.10F).roll(-5, 0).free();
            // 挑む者の肩ごしに、暮れ切った空へ七つの星が灯る
            l.cut(24).from(l.me(1.0, 0.7, -3.4)).to(l.me(0.7, 0.5, -4.2)).look(() -> sora.add(0, -8, 0)).lookTo(() -> sora).fov(0.10F, 0.24F).roll(3, 0).wipe(Sakuga.Wipe.SUMI, 7, 0x0A1026);
            // 星の側から。遥か下の境内へ、最初の鐘が落ちていく
            l.cut(ticks - 41).from(spot(sora.add(r.scale(20)).add(f.scale(18)).add(0, 14, 0))).to(spot(sora.add(r.scale(17)).add(f.scale(24)).add(0, 6, 0))).look(spot(o.add(r.scale(6)).add(0, 4, 0))).fov(0.10F, 0.02F).roll(8, 2).wipe(Sakuga.Wipe.HARAI, 7, 0xBCD4FF).free();
            l.out(6);
        });
        YashaOugi.register("daishoubou.nanae.ato", (butai, l, ticks) -> {
            DaiButai b = (DaiButai) butai;
            Maku m = now;
            if (m == null) return;
            Vec3 o = m.home, f = m.f, r = m.r;
            l.gaze(1, 8, () -> o.add(0, 1.6, 0), 0.8F, 0, 0.1F).gaze(14, 10, () -> o.add(f.scale(-7)).add(0, 12, 0), 0.9F, 3, -0.1F).gaze(26, 12, () -> o.add(f.scale(-7)).add(0, 22, 0), 0.95F, -3, -0.12F).gaze(40, 8, () -> m.ne(m.time(0)).add(0, 14, 0), 0.9F, 0, -0.1F).gaze(ticks - 6, 8, null, 0);
            Stage.shine(() -> o.add(f.scale(6)).add(r.scale(5)).add(0, 14, 0), 40, 0xBCD0FF, 0.7F, 4, 150, 20).shade(0.1F);
            // 石畳すれすれ。鎖が走り、七つの鐘が引きずられていく
            l.cut(14).from(spot(o.add(r.scale(11)).add(f.scale(3.5)).add(0, 0.7, 0))).to(spot(o.add(r.scale(9.5)).add(f.scale(4)).add(0, 0.9, 0))).look(spot(o.add(0, 1.8, 0))).fov(0.12F, 0.18F).roll(-6, -2).free();
            // 足元から。一重ごとに、塔が空へ伸びる
            l.cut(24).from(spot(o.add(f.scale(5.5)).add(r.scale(-4)).add(0, 0.5, 0))).to(spot(o.add(f.scale(8.5)).add(r.scale(-5.5)).add(0, 0.4, 0))).look(spot(o.add(f.scale(-6)).add(0, 4, 0))).lookTo(spot(o.add(f.scale(-6)).add(0, 21, 0))).fov(0.20F, 0.42F).roll(4, -3).wipe(Sakuga.Wipe.KIRI, 5, 0xE8F0FF).free();
            // 引いて。星空を背に、塔を担ぐ小さな影
            l.cut(ticks - 38).from(spot(o.add(r.scale(25)).add(f.scale(17)).add(0, 1.6, 0))).to(spot(o.add(r.scale(27)).add(f.scale(19)).add(0, 2.2, 0))).look(spot(o.add(0, 12.5, 0))).fov(0.16F, 0.22F).roll(-2, 0).wipe(Sakuga.Wipe.HIKARI, 6, 0xFFE8C0).free();
            l.out(6);
        });
    }

    private static dev.kiso.ninkai.client.camera.CutList.Spot spot(Vec3 p) {
        return dev.kiso.ninkai.client.camera.CutList.at(p);
    }

    private static FxStyle e(String tex) {
        return FxStyle.texture(NkId.of("textures/nk/yasha/" + tex + ".png")).solid(true).glow(0.02F).bloom(0).lit(0.85F);
    }

    private static FxStyle hi(String tex) {
        return FxStyle.texture(NkId.of("textures/nk/yasha/" + tex + "_glow.png")).glow(1).bloom(0.7F).lit(0).soft(0);
    }

    private static void hajime(FxContext c) {
        DaiButai b = DaiButai.of(c);
        if (b == null) return;
        Maku m = now = new Maku();
        m.b = b;
        m.home = c.pos;
        m.f = m.aim = c.dir;
        m.r = new Vec3(c.dir.z, 0, -c.dir.x);
        m.since = b.who.level().getGameTime();
        m.first = c.param(0, 70);
        m.h = c.param(1, 12);
        m.tsumu = c.param(2, 220);
        m.strike = c.param(3, 330);
        for (int i = 0; i < 7; i++) {
            m.naru[i] = -1;
            m.kane[i] = new FxModel("yasha/tsurigane");
            int n = i;
            c.after(20 + 3 * i, () -> {
                if (now == m) NkSounds.play(c.level, m.home.add(m.f.scale(-14)).add(0, 12, 0), "yasha.dai.nanae_hoshi", 1.2F, NE[n], 0);
            });
            c.after(Math.max(1, Math.round(m.ochi(i)) - 20), () -> {
                if (now == m) NkSounds.play(c.level, m.seki(n).add(0, 14, 0), "yasha.dai.nageru", 0.7F, 0.66F, 0);
            });
            // 一重はまるごとに、鐘が鳴って土が輪に走る
            c.after(Math.round(m.tsumu + (5 + 4.2F * i) / 1.15F), () -> {
                if (now != m || m.kire >= 0) return;
                Vec3 at = m.home.add(m.f.scale(-7));
                NkSounds.play(c.level, at.add(0, 2 + 3.6 * n, 0), "yasha.dai.nanae_tsumu", 1.2F, NE[n] > 1.9F ? 1.26F : 0.8F + 0.08F * n, 0);
                NkSounds.play(c.level, at.add(0, 2 + 3.6 * n, 0), "yasha.dai.nanae_hoshi", 0.5F, NE[n], 0);
                FxScreen.shake(0.4F, 5, at, 26);
                DaiButai.hoop(c, at.add(0, 2 + 3.6 * n, 0), TOMOSHI, 2.6F - 0.2F * n, 6F - 0.4F * n, 9);
                if (n == 0) DaiButai.ochiru(c, 2.6F);
            });
        }
        FxStyle kane = e("tsurigane"), tou = e("nanatsu"), mado = hi("nanatsu");
        FxGround g = c.ground(20);
        FxAnchor te = FxAnchor.bone(b.who, "hand_r");
        FxPose pose = new FxPose();
        FxPath p = new FxPath();
        c.draw(-1, (d, t, a) -> {
            if (now != m) return;
            float q = m.time(d.partial());
            // 芸が途中で終わったら、灯は空へ帰る
            if (m.kire < 0 && m.taore < 0 && b.now() != DaiShibai.NANAE && q > 6) m.kire = q;
            float end = m.kire >= 0 ? m.kire + 46 : m.taore >= 0 ? m.taore + 120 : 99999;
            if (q > end || b.who.isRemoved()) {
                now = null;
                return;
            }
            sora(d, m, q);
            for (int i = 0; i < 7; i++) kane(d, m, i, q, kane, g);
            if (q >= m.tsumu && m.kire < 0) {
                kusari(d, m, q, te, pose, p);
                tou(d, m, q, tou, mado);
            }
        });
    }

    /** 空の北斗。灯った星どうしが、細い光で結ばれる */
    private static void sora(FxDraw d, Maku m, float q) {
        float back = m.kire >= 0 ? CoreCurve.clamp((q - m.kire - 18) / 16F) : m.taore >= 0 ? CoreCurve.clamp((q - m.taore - 78) / 16F) : 0;
        float out = m.kire >= 0 ? CoreCurve.clamp((q - m.kire - 34) / 12F) : m.taore >= 0 ? CoreCurve.clamp((q - m.taore - 104) / 16F) : 0;
        for (int i = 0; i < 7; i++) {
            float on = CoreCurve.clamp((q - 20 - 3 * i) / 4F), gone = CoreCurve.clamp((q - m.ochi(i) + 20) / 5F) * (1 - back), v = on * (1 - 0.72F * gone) * (1 - out);
            if (v <= 0.01F) continue;
            float pop = 1 + 1.4F * CoreCurve.clamp(1 - (q - 20 - 3 * i) / 8F) + 0.9F * back * (1 - CoreCurve.clamp((q - 90) / 9999F));
            Vec3 s = m.star(i);
            d.billboard(HOSHI.alpha(v), s, 5.4F * pop, 12 + 9 * i);
            d.billboard(HOSHI.alpha(0.7F * v), s, 2.8F * pop, 57 + 9 * i);
            if (i > 0) {
                float w = CoreCurve.clamp((q - 20 - 3 * i) / 5F);
                Vec3 e = m.star(i - 1);
                d.beam(SUJI.alpha(0.55F * v).erode(0.10F), e, e.lerp(s, w), 0.55F);
            }
        }
        Vec3 a = m.star(3), z = m.star(0);
        float w = CoreCurve.clamp((q - 41) / 5F);
        if (w > 0) d.beam(SUJI.alpha(0.55F * (1 - out) * (1 - 0.6F * CoreCurve.clamp((q - m.ochi(3) + 20) / 5F) * (1 - back))).erode(0.10F), a, a.lerp(z, w), 0.55F);
    }

    private static void kane(FxDraw d, Maku m, int i, float q, FxStyle kane, FxGround g) {
        float land = m.ochi(i), s = q - land;
        Vec3 at = m.seki(i);
        // 落ちる所の影と、締まっていく輪
        if (s < 0 && q > 30) {
            float in = CoreCurve.clamp((q - 30 - 2 * i) / 10F), close = CoreCurve.clamp(1 + s / 40F), r = Mth.lerp(close * close, 4.4F, 2.0F), set = s > -14 ? 1 : 0.55F;
            d.groundRing(KAGE.alpha(in * (0.30F + 0.50F * close)), at, 0, 0.7F + 1.3F * close, 0.13F, g);
            d.groundRing(FUCHI.erode(s > -14 ? 0.03F : 0.22F).alpha(in * set), at, r, r + (s > -14 ? 0.26F : 0.13F), 0.13F, g);
        }
        // 石の上の北斗
        if (i > 0 && q > 40 && q < m.tsumu && m.kire < 0) {
            Vec3 e = m.seki(i - 1), w = at.subtract(e), n = w.normalize();
            KomaganeFx.obi(d, O.alpha(0.55F * CoreCurve.clamp((q - 40 - 2 * i) / 8F)), e, n, new Vec3(-n.z, 0, n.x), 1.2F, (float) w.length() - 1.2F, -0.13F, 0.13F, g, 0);
        }
        if (s < -20) return;
        Vec3 up = new Vec3(0, 1, 0), p;
        float k = CoreCurve.clamp(1 + s / 20F), size = OOKISA;
        if (s < 0) {
            Vec3 star = m.star(i);
            float fall = (float) Math.pow(k, 1.5);
            p = star.lerp(at, fall);
            Vec3 tail = star.lerp(at, Math.max(0, fall - 0.42F));
            d.beam(O.alpha(0.9F), tail, p.add(0, 2.4, 0), 2.6F);
            d.beam(O.alpha(0.9F), star.lerp(at, Math.max(0, fall - 0.22F)), p.add(0, 1.6, 0), 1.3F);
            d.light(p, 9, 0xC4D8FF, 1.6F);
        } else {
            double w = 0.09 * Math.exp(-s / 9);
            float n = m.naru[i] >= 0 ? q - m.naru[i] : 999;
            w += 0.16 * Math.exp(-n / 7);
            up = new Vec3(w * Math.cos(s * 0.9), 1, w * Math.sin(s * 0.9)).normalize();
            p = at;
            float t0 = m.tsumu + 3 + 2.2F * i, fly = (q - t0) / 9F;
            if (m.kire >= 0) {
                // 星へ帰る
                float v = q - m.kire - 10 - 2 * i;
                if (v > 0) {
                    float u = CoreCurve.in(CoreCurve.clamp(v / 16F));
                    if (u >= 1) return;
                    p = at.lerp(m.star(i), u);
                    d.beam(O.alpha(0.8F), p.add(0, 1.5, 0), at.lerp(m.star(i), Math.max(0, u - 0.25F)), 1.6F);
                    size *= 1 - 0.7F * u;
                }
            } else if (m.taore >= 0 || fly >= 1) return;
            else if (fly > -0.6F) {
                // 鎖に引かれて、塔の足元へ跳ね、舞い上がる
                float u = CoreCurve.clamp(fly);
                Vec3 to = m.home.add(m.f.scale(-7)).add(0, 3 + 3.4 * i, 0);
                p = at.lerp(to, u * u).add(0, 2.5 * Math.sin(Math.PI * u), 0);
                up = up.add(to.subtract(at).normalize().scale(0.9 * Math.min(1, fly + 0.6))).normalize();
            }
        }
        d.at(p).standOn(up);
        m.kane[i].draw(d, size, kane);
        if (m.naru[i] >= 0) {
            float n = q - m.naru[i], v = 0.55F + 0.45F * (float) Math.exp(-n / 10);
            d.at(p.add(0, 0.12, 0)).ring(FxStyle.tile("fude", "noise").ramp(TOMOSHI).glow(0.9F).bloom(0.7F).uvA(6, 1).uvB(7, 1).edge(0, 0.3F).alpha(v), 1.35F, 1.62F);
            d.light(p.add(0, 0.8, 0), 4.5F, 0xFFD080, 1.4F * v);
        }
    }

    /** 右手の鎖が、残った鐘を貫いて引く */
    private static void kusari(FxDraw d, Maku m, float q, FxAnchor te, FxPose pose, FxPath p) {
        Vec3 h = te.resolve(d.partial(), pose) && !pose.view ? pose.pos() : m.b.at(0.5, 2.0, 0.6);
        float s = q - m.tsumu;
        if (s < 26) {
            for (int i = 0; i < 7; i++) {
                float t0 = 3 + 2.2F * i;
                if (s > t0 + 9) continue;
                Vec3 e = m.seki(i).add(0, 3.4, 0);
                p.clear();
                float out = CoreCurve.clamp((s + 2) / 5F);
                for (int j = 0; j <= 10; j++) {
                    float u = j / 10F * out;
                    p.add(h.lerp(e, u).add(0, -1.4 * u * (1 - u) * 4 * CoreCurve.clamp(1 - s / t0), 0), 0.13F);
                }
                d.at(Vec3.ZERO).chain(KUSARI, p, 0.42F);
            }
            return;
        }
        if (m.taore >= 0) return;
        Vec3 n = m.ne(q);
        if (h.distanceTo(n) < 0.6) return;
        p.clear();
        for (int j = 0; j <= 6; j++) p.add(h.lerp(n, j / 6F).add(0, -0.5 * Math.sin(Math.PI * j / 6F), 0), 0.16F);
        d.at(Vec3.ZERO).chain(KUSARI, p, 0.5F);
    }

    private static void tou(FxDraw d, Maku m, float q, FxStyle tou, FxStyle mado) {
        float s = q - m.tsumu, w = q - m.strike;
        int clip = m.taore >= 0 && w > 2.5F ? 4 : w > -26 ? 3 : s > 46 ? 2 : 1;
        if (clip != m.clip) {
            m.clip = clip;
            m.tou.play(clip == 1 ? "nanatsu/tsumu" : clip == 2 ? "nanatsu/yureru" : clip == 3 ? "nanatsu/furu" : "nanatsu/kuzure", clip == 1 ? 1.15F : 1);
        }
        float gone = m.taore < 0 ? 0 : CoreCurve.clamp((q - m.taore - 62) / 18F);
        if (gone >= 1) return;
        float th = m.kata(q);
        d.at(m.ne(q)).face(m.aim).rotX(th);
        m.tou.draw(d, TOU, tou.erode(gone * 1.05F), mado.alpha((0.75F + 0.25F * Mth.sin(q * 0.5F)) * (1 - gone)));
        Vec3 up = new Vec3(0, Math.cos(th * Mth.DEG_TO_RAD), 0).add(m.aim.scale(Math.sin(th * Mth.DEG_TO_RAD)));
        for (int i = 1; i < 7; i += 2) d.light(m.ne(q).add(up.scale(3.8 * i)), 8, 0xFFC068, 1.1F * (1 - gone));
        // 振り下ろす塔が、空に残す弧
        if (w > -11 && w < 5) {
            float from = m.kata(q - 4.5F);
            d.at(m.ne(q)).face(m.aim).rotY(-90).rotX(0);
            FxStyle o = FxStyle.tile("fude", "noise").ramp(HIKARI).glow(0.7F).bloom(0.5F).uvA(2, 1).uvB(4, 2).edge(0.10F, 0.22F).soft(0).erode(0.12F + 0.8F * CoreCurve.clamp((w - 0) / 5F)).alpha(0.75F);
            d.cloth(o, 14, 4, (u, v, z) -> {
                float an = Mth.lerp(u, from, th) * Mth.DEG_TO_RAD, R = Mth.lerp(v, 12, 29);
                z.set(Mth.sin(an) * R, Mth.cos(an) * R, 0);
                z.alpha = u * u;
            });
        }
    }

    private static void ochi(FxContext c) {
        int i = Math.round(c.param(0, 0));
        NkSounds.play(c.level, c.pos.add(0, 1.5, 0), "yasha.dai.nanae_ochi", 1.3F, NE[i] > 1.9F ? 1 : NE[i], 0);
        DaiButai.ochiru(c, 1.9F);
        c.light(9, 0xC4D8FF, 2.0F, 10);
        DaiButai.hoop(c, c.pos.add(0, 1.4, 0), HIKARI, 0.6F, 4.6F, 11);
        c.emit(FxStyle.spark().ramp(HIKARI)).glow(0.95F).bloom(0.7F).at(c.pos.add(0, 0.4, 0)).ring(1.6F, 0.3F).upward(36).speed(0.18F, 0.7F).gravity(0.02F).drag(0.94F).life(12, 28).size(0.02F, 0.05F).streak(2.2F).burst(46);
    }

    private static void narasu(FxContext c) {
        Maku m = now;
        int i = Math.round(c.param(0, 0)), n = Math.round(c.param(2, 1));
        boolean on = c.param(1, 0) > 0.5F;
        Vec3 at = c.pos.add(0, 1.5, 0).add(c.dir.scale(1.3));
        if (!on) {
            NkSounds.play(c.level, at, "yasha.dai.nibui", 1, 1.1F);
            c.emit(FxStyle.spark().ramp(DaiButai.TSUCHI)).matte().at(at).dir(c.dir, 40).speed(0.05F, 0.14F).gravity(0.03F).life(6, 12).size(0.02F, 0.05F).burst(12);
            return;
        }
        if (m != null) m.naru[i] = m.time(0);
        NkSounds.play(c.level, at, "yasha.dai.nanae_hoshi", 1.3F, NE[Math.min(6, n - 1)], 0);
        NkSounds.play(c.level, at, "yasha.dai.tsuku_ue", 0.9F, 0.9F + 0.08F * n, 0);
        c.emit(FxStyle.spark().ramp(TOMOSHI)).glow(0.95F).bloom(0.7F).at(at).sphere(0.2F).outward().speed(0.12F, 0.42F).gravity(0.012F).drag(0.92F).life(10, 22).size(0.02F, 0.05F).streak(2).burst(56);
        DaiButai.hoop(c, at, TOMOSHI, 0.3F, 3.4F, 11);
        c.light(7, 0xFFD080, 1.8F, 8);
        FxScreen.shake(0.35F, 5, at, 10);
        Ishidatami.beat(c.pos, 2);
    }

    /** 鎖が切れた。七つの鐘が鳴り交わし、星になって帰る */
    private static void kireru(FxContext c) {
        Maku m = now;
        if (m == null) return;
        m.kire = m.time(0);
        NkSounds.play(c.level, c.pos.add(0, 2, 0), "yasha.dai.koma_himo", 1.3F, 0.8F);
        for (int i = 0; i < 7; i++) {
            int n = i;
            c.after(4 + 3 * i, () -> {
                NkSounds.play(c.level, m.seki(n).add(0, 1.5, 0), "yasha.dai.nanae_hoshi", 1.2F, NE[n], 0);
                DaiButai.hoop(c, m.seki(n).add(0, 1.6, 0), TOMOSHI, 0.5F, 3.6F, 11);
            });
        }
        FxScreen.shake(0.7F, 10, c.pos, 30);
    }

    /** 塔の影。長い帯が、挑む者を追い、振り下ろす寸前に止まる */
    private static void sen(FxContext c) {
        Maku m = now;
        if (m == null) return;
        FxGround g = c.ground(30);
        float life = c.param(0, 46), lock = c.param(1, 15), len = (float) Nanae.NAGASA, w = (float) Nanae.HABA;
        NkSounds.play(c.level, m.home.add(0, 12, 0), "yasha.dai.jidai_haru", 0.8F, 0.6F);
        c.draw(Math.round(life) + 6, (d, t, a) -> {
            if (now != m || m.kire >= 0) return;
            if (m.kimaru < 0) {
                Vec3 e = m.b.toward();
                m.aim = m.aim.lerp(e, 0.35).normalize();
            }
            Vec3 f = m.aim, r = new Vec3(-f.z, 0, f.x), o = m.home;
            float in = CoreCurve.out(a / 9F), gone = CoreCurve.clamp((a - life) / 5F), set = m.kimaru >= 0 ? 1 : 0.55F, near = CoreCurve.clamp(a / life);
            KomaganeFx.obi(d, KAGE.alpha((0.30F + 0.50F * near) * (1 - gone)), o, f, r, 1.0F, 1 + len * in, -w * (0.4F + 0.6F * near), w * (0.4F + 0.6F * near), g, 0);
            if (m.kimaru >= 0) KomaganeFx.obi(d, SEN.erode(0.30F + 0.6F * gone).alpha(0.55F * (1 - gone)), o, f, r, 1.0F, 1 + len, -w, w, g, 0);
            for (int i = -1; i <= 1; i += 2) KomaganeFx.obi(d, FUCHI.erode(0.03F + 0.8F * gone).alpha(set * (1 - gone)), o, f, r, 1.0F, 1 + len * in, i * w - 0.10F, i * w + 0.10F, g, 0);
        });
    }

    private static void taore(FxContext c) {
        Maku m = now;
        Vec3 o = c.pos, f = c.dir, r = new Vec3(-f.z, 0, f.x);
        if (m != null) {
            m.aim = f;
            m.taore = m.time(0);
        }
        NkSounds.play(c.level, o.add(f.scale(6)), "yasha.dai.nanae_taore", 1.6F, 1, 0);
        FxScreen.shake(1.6F, 22, o.add(f.scale(8)), 50);
        FxGround g = c.ground(30);
        for (int i = 0; i < 9; i++) {
            Vec3 at = o.add(f.scale(2.5 + 3 * i));
            c.after(1 + i / 3, () -> {
                Ishidatami.beat(at, 5);
                for (int k = -1; k <= 1; k += 2) c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(at.add(r.scale(1.6 * k)).add(0, 0.3, 0)).dir(r.scale(k).add(0, 0.7, 0), 34).speed(0.18F, 0.85F).drag(0.90F).life(18, 46).size(0.5F, 1.7F).burst(9);
                c.emit(FxStyle.spark().ramp(DaiButai.TSUCHI)).matte().at(at.add(0, 0.3, 0)).box(1.4F, 0.2F, 1.4F).upward(38).speed(0.25F, 0.85F).gravity(0.032F).drag(0.96F).life(16, 40).size(0.05F, 0.15F).burst(26);
                c.emit(FxStyle.spark().ramp(TOMOSHI)).glow(0.95F).bloom(0.7F).at(at.add(0, 0.8, 0)).sphere(0.8F).outward().speed(0.15F, 0.6F).gravity(0.016F).drag(0.93F).life(12, 30).size(0.02F, 0.05F).streak(2).burst(18);
            });
        }
        // 両側へ走る土の壁
        c.draw(20, (d, t, a) -> {
            float q = 1.4F + 6.5F * CoreCurve.out(t), hi = 2.4F * (1 - t) * Math.min(1, a / 2F);
            for (int k = -1; k <= 1; k += 2) {
                Vec3 side = r.scale(k * q);
                d.at(o).cloth(KUDAKE.erode(0.10F + 0.9F * t).alpha(1 - 0.4F * t), 26, 3, (u, v, p) -> {
                    float x = 0.5F + 28 * u, w = 1 + 0.10F * v;
                    p.set((float) (f.x * x + side.x * w), hi * v * (0.7F + 0.3F * Mth.sin(u * 40)), (float) (f.z * x + side.z * w));
                });
            }
        });
        c.light(14, 0xFFD8A0, 3.2F, 14);
        for (int i = 0; i < 7; i++) {
            int n = i;
            c.after(62 + 3 * i, () -> {
                if (now == null) return;
                Vec3 from = o.add(f.scale(3 + 3.6 * n)).add(r.scale(n % 2 == 0 ? -2 : 2)).add(0, 0.8, 0), to = now.star(n);
                NkSounds.play(c.level, from, "yasha.dai.nanae_hoshi", 0.7F, NE[n], 0);
                c.draw(18, (d, t, a) -> {
                    float u = CoreCurve.in(t);
                    d.beam(O.alpha(0.9F), from.lerp(to, u), from.lerp(to, Math.max(0, u - 0.3F)), 1.3F);
                    d.billboard(HOSHI, from.lerp(to, u), 1.2F + 2.2F * t, a * 20);
                });
            });
        }
        DaiButai b = DaiButai.of(c);
        if (b == null || !b.mine()) return;
        Sakuga.arm(8);
        Sakuga.hold(4, 0.06F);
        FxScreen.flash(0xFFF0D0, 0.45F, 6);
        c.after(4, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 2, 0x0A0A1C, 0xFFE4A8));
        c.after(10, () -> Sakuga.look(Sakuga.Look.GENGA, 0, 1, 2, 0x140C10, 0xFFF4E0));
    }
}
