package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.jutsu.katon.Hanabi;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoShibai;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 終いの二つの火。空いっぱいの四尺玉と、手元の線香花火 */
final class Senkou {
    private static final Vec3 UP = Hi.UP;
    private static final FxRamp TAMA = FxRamp.stops(0F, 0x7A1404, 0.35F, 0xE8480C, 0.65F, 0xFF9A30, 0.88F, 0xFFDF94, 1F, 0xFFFBE8), KOYORI = FxRamp.stops(0F, 0x4A1430, 0.4F, 0xB84A78, 0.75F, 0xF4B8C8, 1F, 0xFFFFFF);

    private static final ResourceLocation MOTSU = NkId.of("senkou_motsu");

    private Senkou() {}

    static void register() {
        FxRegistry.register("yasha/tama/uchiage", Senkou::uchiage);
        FxRegistry.register("yasha/tama/kage", Senkou::kage);
        FxRegistry.register("yasha/tama/fuhatsu", Senkou::fuhatsu);
        FxRegistry.register("yasha/tama/yon_kaesu", Senkou::kaesu);
        FxRegistry.register("yasha/tama/yonshaku", Senkou::yonshaku);
        FxRegistry.register("yasha/tama/senkou", Senkou::senkou);
    }

    // ------------------------------------------------------------ 四尺玉

    /** 打ち上げ。地が鳴り、煙の柱が残る */
    private static void uchiage(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = c.ground(9);
        Hi.sound(c, at, "uchiage_oo", 1.5F, 1);
        FxScreen.shake(1.0F, 14, at, 50);
        c.draw(16, (d, t, a) -> {
            float q = CoreCurve.out(t);
            TamaFx.wa(d, g, at, 1 + 7 * q, 0.5F * (1 - t) + 0.05F, TamaFx.hikari(Hi.KIN, 1 - t));
            d.billboard(Hi.ten(Hi.KIN).heat(1.7F).alpha(1 - t), at.add(0, 1.2, 0), 3.6F * (0.6F + 0.5F * q), 0);
            d.at(at).cylinder(FxStyle.tile("flame", "noise").ramp(Hi.KIN).heat(1.3F).glow(1).bloom(1).uvA(3, 1).uvB(2, 1).scrollA(0, -0.2F).edge(0, 0.4F).erode(0.1F + 0.9F * t).soft(0.4F), 0.9F, 0.5F, 9 * q);
        });
        Hi.ko(c, Hi.KIN, at.add(0, 0.6, 0), UP, 26, 0.4F, 1.6F).burst(70);
        for (int i = 0; i < 3; i++) Hi.kemuri(c, at.add(0, 0.6 + 1.6 * i, 0), 0.8F, 1.0F, 2.2F).inherit(new Vec3(0, 0.10 + 0.05 * i, 0)).after(1 + i * 2).burst(9);
        c.light(FxAnchor.at(at.add(0, 2, 0)), 16, 0xFFB860, 4, 16);
    }

    /** 落ちてくる大玉の影。輪が狭まりきる頃が、打つ時 */
    private static void kage(FxContext c) {
        int n = Math.round(c.param(0, 60));
        float r = c.param(1, 3.4F);
        Vec3 at = c.pos;
        FxGround g = c.ground(r * 2 + 2);
        c.draw(n, (d, t, a) -> {
            float uteru = CoreCurve.clamp((t - 0.80F) / 0.08F), iki = 0.7F + 0.3F * Mth.sin(a * (0.2F + 0.9F * t));
            d.at(at.add(0, 0.05, 0)).ring(FxStyle.tile("noise").ramp(FxRamp.INK).glow(0).lit(0).alpha(0.18F + 0.34F * t).edge(0, 0.3F).soft(0.4F), 0, r * (0.35F + 0.55F * t));
            FxRamp q = uteru > 0.5F ? Hi.KIN : Hi.BENI;
            TamaFx.wa(d, g, at, r, 0.09F + 0.10F * uteru, TamaFx.hikari(q, iki));
            TamaFx.wa(d, g, at, r * (2.0F - 1.0F * t), 0.07F, TamaFx.hikari(q, 0.35F + 0.65F * t));
            if (uteru > 0) for (int i = 0; i < 14; i++) {
                float w = i * Mth.TWO_PI / 14 + a * 0.05F, h = 1.6F + 1.4F * Hi.hash(i * 3 + (int) (a * 0.5F));
                Vec3 p = at.add(Mth.cos(w) * r, 0.05, Mth.sin(w) * r);
                d.beam(TamaFx.hikari(Hi.KIN, 0.8F * uteru).edge(0.35F, 0.45F), p, p.add(0, h, 0), 0.045F);
            }
        });
    }

    private static void fuhatsu(FxContext c) {
        Vec3 at = c.pos;
        Hi.sound(c, at, "fuhatsu", 1.4F, 1);
        FxScreen.shake(1.1F, 14, at, 36);
        FxGround g = c.ground(8);
        c.draw(16, (d, t, a) -> TamaFx.wa(d, g, at, 1 + 5 * CoreCurve.out(t), 0.5F * (1 - t) + 0.04F, TamaFx.hikari(Hi.BENI, 1 - t)));
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.12, 0)).ring(1.6F, 0.8F).outward().lift(0.03F).speed(0.18F, 0.46F).drag(0.86F).life(18, 36).size(0.6F, 1.4F).alpha(Curve.HOLD_FADE).playSpeed().burst(36);
        c.debris(at.add(0, 0.3, 0), UP, 60, 0.5F, 20, 0.3F);
        Hi.kemuri(c, at.add(0, 1.4, 0), 1.0F, 0.8F, 1.6F).burst(12);
    }

    /** 下から打ち返す。一打ごとに、玉の中の火が明るくなる */
    private static void kaesu(FxContext c) {
        Vec3 at = c.pos;
        int n = Math.round(c.param(0, 1));
        Hi.sound(c, at, "yon_kaesu", 1.6F, 0.9F + 0.08F * n);
        FxRamp r = n >= 3 ? Hi.GIN : Hi.KIN;
        c.draw(16, (d, t, a) -> {
            float q = CoreCurve.out(t);
            d.billboard(Hi.ten(r).heat(1.8F).alpha(1 - t), at, 3.4F * (0.7F + 0.5F * q), 0);
            d.billboard(Hi.ya(r, 7 + n).heat(1.5F).alpha(1 - t), at, (6.5F + 1.5F * n) * (0.6F + 0.4F * q), 10);
            for (int i = 0; i < 2; i++) d.at(at.add(0, -1.0 + 0.5 * i, 0)).rotX(8 * i).ring(TamaFx.hikari(i == 0 ? r : Hi.BENI, 1 - t), (1 + 7 * q) * (1 - 0.25F * i), (1.4F + 7.6F * q) * (1 - 0.25F * i));
            d.warpRing(at, 9, t, 0.18F, 2.0F * (1 - t));
        });
        Hi.ko(c, Hi.KIN, at, UP, 50, 0.3F, 1.4F).burst(110);
        c.light(FxAnchor.at(at), 18, 0xFFD080, 4, 16);
        Stage.shine(() -> at, 40, 0xFFD080, 1.8F, 1, 3, 20).shade(0.05F);
        FxScreen.shake(1.0F, 12, at, 40);
        if (c.entity() == Minecraft.getInstance().player) {
            Sakuga.hold(n >= 3 ? 6 : 4, 0.05F);
            FxScreen.speedLines(0.9F, 10, 0xFFF0C8);
            FxScreen.impact(2, false);
        }
    }

    /** 三度目。昇って、昇って、消えて、一拍。空がぜんぶ花になる */
    private static void yonshaku(FxContext c) {
        int n = Math.round(c.param(0, 52));
        Vec3 o = c.pos;
        c.after(Math.max(1, n - 9), () -> Stage.hush(9));
        c.after(n, () -> saku(c, o));
        // 見上げる背中 → 静かな引き → 金の雨の下へ
        LocalPlayer p = Minecraft.getInstance().player;
        TamaButai b = TamaButai.of(c);
        if (p == null || b == null || !b.mine() || c.entity() == null) return;
        Vec3 y = c.entity().position(), f = p.position().subtract(y).multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x), g = p.position();
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(2, n, () -> o, 0.9F).gaze(n + 66, 14, null, 0);
        l.cut(n + 6).from(() -> g.add(f.scale(4.6)).add(r.scale(1.7)).add(0, 0.7, 0)).to(() -> g.add(f.scale(5.4)).add(r.scale(1.9)).add(0, 0.5, 0)).look(() -> y.add(0, 2.4, 0)).lookTo(() -> y.add(0, 9.5, 0)).fov(0.06F, 0.34F).free();
        l.cut(66).from(() -> g.add(f.scale(58)).add(r.scale(10)).add(0, 13, 0)).to(() -> g.add(f.scale(66)).add(r.scale(11)).add(0, 11, 0)).look(() -> o.add(0, -13, 0)).lookTo(() -> o.add(0, -17, 0)).fov(0.26F, 0.30F).free();
        l.out(8).play();
    }

    private static void saku(FxContext c, Vec3 o) {
        float r = 46;
        int[] su = {290, 150, 92, 52, 26};
        float[] ro = {1, 0.74F, 0.52F, 0.33F, 0.16F};
        FxRamp[] iro = {Hi.KIN, Hi.BENI, Hi.FUJI, Hi.TAKE, Hi.GIN}, kawari = {Hi.KIN, Hi.MOMO, Hi.RURI, Hi.KIN, Hi.GIN};
        Hanabi[] h = new Hanabi[5];
        FxStyle[] ten = new FxStyle[5], ten2 = new FxStyle[5], ito = new FxStyle[5];
        for (int i = 0; i < 5; i++) {
            h[i] = Hanabi.tama(o, su[i], r * ro[i], 0.05F, 7 + i * 5).air(0.115F + 0.018F * i, i == 0 ? 0.24F : 0.08F);
            ten[i] = Hi.ten(iro[i]);
            ten2[i] = Hi.ten(kawari[i]);
            ito[i] = Hi.o(iro[i]);
        }
        FxStyle glow = Hi.ten(Hi.GIN), ray = Hi.ya(Hi.KIN, 29), sen = Hi.sen(Hi.KIN), ring = FxStyle.brushRing(0.95F, 0.018F).ramp(Hi.KIN).glow(0.8F).bloom(0.8F).soft(0);
        c.draw(150, (d, t, a) -> {
            Hanabi.shin(d, o, glow, ray, 24, a * 0.6F, 0.2F);
            if (a < 11) {
                float q = a / 11;
                d.billboard(ring.brush(1, 0).heat(1.2F - 0.6F * q).erode(0.05F + 0.95F * q * q), o, 66 * CoreCurve.out(q), 0);
                d.warpRing(o, 70, q, 0.10F, 1.8F * (1 - q));
            }
            for (int k = 4; k >= 0; k--) {
                boolean soto = k == 0;
                float kie = soto ? 84 : 40 - 3 * k, naga = soto ? 62 : 20, g = CoreCurve.smooth((a - kie) / naga), kw = CoreCurve.smooth((a - 18 - 2 * k) / 5F), cool = CoreCurve.clamp(a / 100);
                if (g >= 1) continue;
                for (int i = 0; i < h[k].n; i++) {
                    float q = Hi.hash(i * 5 + 9 + k), own = CoreCurve.clamp(g * 1.35F - 0.35F * q);
                    if (own >= 1) continue;
                    if (soto) h[0].tail(d, ito[0].heat(1.45F - 0.72F * cool).erode(0.02F + 0.98F * own), i, a, 40 - 18 * CoreCurve.smooth((a - 40) / 50F), 0.66F - 0.22F * cool, 10);
                    else if (a < 24) h[k].tail(d, ito[k].heat(1.1F).erode(CoreCurve.clamp((a - 8) / 16F)), i, a, 8, 0.36F, 4);
                    float tw = !soto && a > kie - 6 && Hi.hash((int) (a * 1.4F) * 19 + i) < 0.4F ? 0.2F : 1;
                    if (!soto || a < 40) d.billboard((kw > 0.5F ? ten2[k] : ten[k]).heat(1.2F).alpha((1 - own) * tw * (soto ? 1 - CoreCurve.smooth((a - 30) / 10F) : 1)), h[k].at(i, a), (soto ? 1.3F : 1.6F) * (1 + 0.25F * kw), 0);
                    // 先割れ。冠が、金の粉に弾けつづける
                    float w = a - 32 - 40 * Hi.hash(i * 13 + 5);
                    if (soto && w > 0 && w < 9) d.billboard(sen.frameAt(w / 9), h[0].at(i, a), 2.8F + 1.8F * q, i * 53);
                }
            }
        });
        Stage.shine(() -> o.add(0, -20, 0), 190, 0xFFDC98, 3.4F, 1, 12, 110).shade(0.02F);
        FxScreen.flash(0xFFF2D0, 0.34F, 9);
        c.after(3, () -> {
            Minecraft mc = Minecraft.getInstance();
            Hi.sound(c, mc.player == null ? o : mc.player.position().add(0, 6, 0), "yonshaku", 1.8F, 1);
            FxScreen.shake(1.4F, 26);
        });
        // 遅れて、小さな花が輪に並ぶ
        for (int i = 0; i < 12; i++) {
            float q = i * Mth.TWO_PI / 12;
            Vec3 p = o.add(Mth.cos(q) * 40, -9 + 3 * Mth.sin(q * 3), Mth.sin(q) * 40);
            int k = i;
            c.after(34 + (i * 5) % 12 * 2, () -> {
                Hi.sora(c, p, k % 2 == 0 ? Hi.Hana.BOTAN : Hi.Hana.SENRIN, 9, Hi.NANAIRO[k % 7], Hi.NANAIRO[(k + 2) % 7], k * 11);
                if (k % 3 == 0) Hi.sound(c, p, "don", 0.6F, 1.2F);
            });
        }
        // 金の雨が、足元まで降りてくる
        Vec3 g = o.add(0, -TamaoShibai.YON_TEN - 16, 0);
        c.emit(FxStyle.spark()).ramp(Hi.KIN).glow(1).bloom(1).at(g.add(0, 19, 0)).box(20, 6, 20).dir(new Vec3(0, -1, 0), 8).speed(0.16F, 0.36F).gravity(0.004F).drag(0.985F).life(60, 100).size(0.03F, 0.075F).streak(2.2F).dieOnHit().alpha(Curve.HOLD_FADE)
            .onHit(new FxContext(c.raw).emit(Hi.sen(Hi.KIN)).life(5, 9).size(0.25F, 0.5F).speed(0, 0), 1).after(26).rate(5, 110);
    }

    // ------------------------------------------------------------ 線香花火

    /** 玉緒の手と、相手の手に、一本ずつ。五つの姿を経て、玉が落ちる。暗くなって、もういない */
    private static void senkou(FxContext c) {
        Entity e = c.entity(), foe = c.targetEntity();
        if (e == null) return;
        hitotsu(c, e, 0, 0);
        // 立ち止まっていれば、相手もしゃがんで、手を伸ばす
        if (foe instanceof Player p) c.every(1, n -> {
            HumanAnimator m = HumanAnimator.of(p);
            boolean ima = m.playing("senkou_motsu"), yoi = n < Sora.SENKOU_OWARI - Sora.SENKOU_TOMOSU + 16 && p.isAlive() && p.onGround() && Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) < 0.03;
            if (yoi && !ima && n % 5 == 0) m.play(p, MOTSU, 1);
            else if (!yoi && ima) m.stop(MOTSU);
        });
        // 相手の方が、ほんの少し長くもつ
        if (foe != null) hitotsu(c, foe, 6, 5);
        int t0 = Sora.SENKOU_TOMOSU;
        Hi.sound(c, e.position(), "suru", 0.8F, 1);
        c.after(8, () -> Hi.sound(c, e.position(), "senkou_tsubomi", 0.9F, 1));
        c.after(Sora.SENKOU_BOTAN - t0, () -> Hi.sound(c, e.position(), "senkou_botan", 1, 1));
        c.after(Sora.SENKOU_MATSUBA - t0, () -> Hi.sound(c, e.position(), "senkou_matsuba", 1, 1));
        c.after(Sora.SENKOU_YANAGI - t0, () -> Hi.sound(c, e.position(), "senkou_yanagi", 0.9F, 1));
        c.after(Sora.SENKOU_CHIRU - t0, () -> Hi.sound(c, e.position(), "senkou_chiru", 0.8F, 1));
        c.after(Sora.SENKOU_OWARI - t0, () -> {
            Hi.sound(c, e.position(), "senkou_ochiru", 1, 1);
            if (TamaButai.of(c) != null && TamaButai.of(c).mine()) FxScreen.vignette(0x02030A, 1, 26, 40);
        });
    }

    /** 線香花火を一本。okure=遅れて灯る tick */
    private static void hitotsu(FxContext c, Entity e, int okure, int nagai) {
        int t0 = Sora.SENKOU_TOMOSU, bo = Sora.SENKOU_BOTAN - t0, ma = Sora.SENKOU_MATSUBA - t0, ya = Sora.SENKOU_YANAGI - t0, chi = Sora.SENKOU_CHIRU - t0, ow = Sora.SENKOU_OWARI - t0 + nagai;
        int seed = c.random.nextInt(999);
        FxStyle matsu = FxStyle.sprite("matsuba").ramp(Hi.KIN).glow(1).bloom(1).soft(0), sen = Hi.sen(Hi.KIN), ten = Hi.ten(TAMA), ito = Hi.o(Hi.KIN);
        Vec3[] ima = {null};
        c.draw(1 + okure, ow + 16, (d, t, a) -> {
            Vec3 te;
            if (Tsutsuguchi.ichininshou(e)) {
                Vec3 f = e.getViewVector(d.partial()), r = f.cross(UP).normalize();
                te = e.getEyePosition(d.partial()).add(f.scale(0.75)).add(r.scale(-0.22)).add(0, -0.10, 0);
            } else te = Tsutsuguchi.hone(e, "hand_l", d.partial()).add(Vec3.directionFromRotation(0, e.getYRot()).scale(0.10));
            float fu = a - ow, yure = 0.012F * Mth.sin(a * 0.13F + seed);
            Vec3 saki = te.add(yure, -0.34, yure * 0.6);
            if (fu < 0) ima[0] = saki;
            // こより
            FxPath p = new FxPath();
            for (int j = 0; j <= 6; j++) p.add(te.lerp(saki, j / 6F).add(yure * 0.6 * Mth.sin(j), 0, 0), 0.0085F * (1.2F - 0.6F * j / 6F));
            d.ribbon(FxStyle.strip().ramp(KOYORI).heat(0.62F).glow(0.12F).lit(0.5F).edge(0, 0.1F).solid(true).soft(0), p);
            if (fu >= 0) {
                // 落ちる玉
                if (fu < 9) {
                    Vec3 q = ima[0].add(0, -0.022 * fu * fu * 0.5, 0);
                    d.billboard(ten.heat(1.3F - 0.10F * fu).alpha(1 - fu / 9), q, 0.05F, 0);
                }
                return;
            }
            // 火の玉。膨らみ、震え、だんだん痩せる
            float tsu = CoreCurve.clamp(a / bo), yase = CoreCurve.clamp((a - ya) / (ow - ya)), big = 0.016F + 0.016F * tsu - 0.012F * yase, furu = 0.0025F * (1 + tsu);
            Vec3 q = saki.add(furu * Mth.sin(a * 3.1F), -big * 0.6 + furu * Mth.cos(a * 2.7F), 0);
            d.at(q).sphere(FxStyle.tile("flame", "noise").ramp(TAMA).heat(1.05F - 0.35F * yase).glow(1).bloom(0.8F).uvA(2, 1).edge(0, 0).soft(0), big);
            float iki = 0.85F + 0.15F * Hi.hash((int) (a * 1.3F) + seed);
            d.billboard(ten.heat(1.2F).alpha((0.5F - 0.25F * yase) * iki), q, big * 4.2F, 0);
            int koma = (int) (a * 0.9F);
            if (a >= bo && a < ma) {
                // 牡丹: 太く短い火花が、ぱっ、ぱっと
                float k = CoreCurve.clamp((a - bo) / 10F);
                for (int i = 0; i < 4; i++) if (Hi.hash(koma * 7 + i * 31 + seed) < 0.75F) d.billboard(sen.frameAt(0.15F + 0.45F * Mth.frac(a * 0.9F + i * 0.4F)).heat(1.3F), q, (0.11F + 0.08F * Hi.hash(koma + i)) * k, Hi.hash(koma * 3 + i) * 360);
            } else if (a >= ma && a < ya) {
                // 松葉: 枝分かれした火花が、四方へ
                float k = CoreCurve.clamp((a - ma) / 8F) * (1 - 0.35F * CoreCurve.clamp((a - ya + 12) / 12F));
                for (int i = 0; i < 5; i++) {
                    float u = Mth.frac(a * 0.16F + i * 0.21F), rot = Hi.hash((int) (a * 0.16F + i * 0.21F) * 13 + i * 7 + seed) * 360, l = 0.17F + 0.16F * Hi.hash((int) (a * 0.16F + i * 0.21F) * 5 + i);
                    d.billboard(matsu.frameAt(0.06F + 0.80F * u).heat(1.35F - 0.4F * u), q, l * k, rot);
                }
                d.billboard(sen.frameAt(0.3F * Mth.frac(a)).heat(1.3F), q, 0.12F * k, rotOf(koma));
            } else if (a >= ya && a < chi) {
                // 柳: 勢いが落ちて、しだれる
                float k = 1 - 0.5F * CoreCurve.clamp((a - chi + 14) / 14F);
                for (int i = 0; i < 9; i++) {
                    float u = Mth.frac(a * 0.075F + i * 0.11F), g = i * 2.4F + (int) (a * 0.075F + i * 0.11F) * 1.7F + seed, l = 0.13F + 0.07F * Hi.hash(i * 3 + seed);
                    FxPath w = new FxPath();
                    for (int j = 0; j <= 6; j++) {
                        float s = Math.max(0, u - 0.35F * (1 - j / 6F)), x = 1 - (1 - s) * (1 - s);
                        w.add(q.add(Mth.cos(g) * l * x, 0.05 * Mth.sin(Math.min(1, s * 2) * Mth.PI) - 0.24 * s * s, Mth.sin(g) * l * x), 0.0065F * (0.3F + 0.7F * j / 6F));
                    }
                    d.ribbon(ito.frame((a + i) % 6).heat(1.2F - 0.5F * u).erode(CoreCurve.clamp((u - 0.6F) / 0.4F)).alpha(k), w);
                }
            } else if (a >= chi) {
                // 散り菊: 小さく、ぽつ、ぽつ
                float k = 1 - CoreCurve.clamp((a - chi) / (ow - chi)) * 0.7F;
                for (int i = 0; i < 3; i++) if (Hi.hash(koma / 2 * 7 + i * 17 + seed) < 0.5F * k) d.billboard(sen.frameAt(0.2F + 0.5F * Mth.frac(a * 0.45F + i * 0.3F)).heat(1.0F), q, 0.07F, Hi.hash(koma / 2 + i) * 360);
            }
            float hikari = a < bo ? 0.5F : a < ma ? 1.0F : a < ya ? 1.35F : a < chi ? 0.8F : 0.5F * (1 - 0.5F * yase);
            d.light(q, 4.6F, 0xFFA850, hikari * iki * 1.5F);
        });
        Stage.shine(() -> ima[0] == null ? e.position().add(0, 0.6, 0) : ima[0], 2.6F, 0xFFA850, 0.9F, 12, ow - 4, 6).shade(0.25F);
    }

    private static float rotOf(int k) {
        return Hi.hash(k * 5) * 360;
    }
}
