package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxBeasts;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxSerpent;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.jutsu.pack.suiton.SuiryuuShouten;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 絵巻の昇り龍。藍の鱗に白い波頭の鬣、腹の中を泡が昇る水の龍。
 * 流れ: 泉が湧く(0-3) → 水柱を割って龍が立ち(3-6) → 術者を一巻きして昇り(26) → 天で身をよじって吼える(34) → 真っ逆さまに呑み込み(52)、長い胴が大波の輪の中へ流れ込む(65) → 潮が噴き、にわか雨と水浸しが残る
 * 見せ場: 三人称は空いっぱいに弧を描いた龍が口を開けて落ちてくる一枚。一人称は右の泉から立った龍が背後を回り、頭上を越えて天へ抜ける一枚。
 */
final class SuiryuuShoutenFx {
    private static final Vec3 UP = Mizu.UP;
    /** 龍の体。Mizu.AI より影を深く取り、鱗の彫りを見せる */
    static final FxRamp RYUU = FxRamp.stops(0F, 0x03091E, 0.18F, 0x0A2656, 0.36F, 0x1B5A96, 0.52F, 0x3E98BE, 0.68F, 0x93D2DC, 0.84F, 0xE6F6EE, 1F, 0xFFFFFF);

    private SuiryuuShoutenFx() {}

    static void register() {
        FxRegistry.register("suiton/suiryuu_shouten/call", SuiryuuShoutenFx::call);
        FxRegistry.register("suiton/suiryuu_shouten/spring", SuiryuuShoutenFx::spring);
        FxRegistry.registerEntity("suiton/suiryuu_shouten/ryuu", (JutsuSerpent e) -> new Ryuu(e));
        FxRegistry.register("suiton/suiryuu_shouten/omen", SuiryuuShoutenFx::omen);
        FxRegistry.register("suiton/suiryuu_shouten/swallow", SuiryuuShoutenFx::swallow);
        FxRegistry.register("suiton/suiryuu_shouten/geyser", SuiryuuShoutenFx::geyser);
    }

    // ------------------------------------------------------------ 泉

    /** 地の下を水が集まり、土が黒く濡れて盛り上がる */
    private static void call(FxContext c) {
        FxGround g = c.ground(6);
        FxStyle ring = Mizu.claws(9, -0.02F), damp = FxStyle.glow().ramp(Mizu.NURE).glow(0).bloom(0).lit(1);
        c.draw(6, (d, t, age) -> {
            d.decal(damp.alpha(0.6F * CoreCurve.out(age / 3F)), c.pos, 2.6F, 0, 1.6F);
            for (int k = 0; k < 2; k++) {
                float r = (4.6F - 1.4F * k) * (1 - CoreCurve.in(age / 3.6F)) + 0.5F;
                d.groundRing(ring.erode(CoreCurve.clamp((age - 3) / 3F)), c.pos, r, r + 0.7F, 0.18F, g);
            }
        });
        Mizu.drops(c, 0.05F).at(c.pos.add(0, 0.2, 0)).ring(3.6F, 0.8F).inward().speed(0.5F, 0.8F).lift(0.04F).life(6, 9).streak(1).burst(26);
        FxScreen.shake(0.25F, 6, c.pos, 14);
    }

    /** 龍が割って出る水柱。胴が抜け切るまで口が開いている */
    private static void spring(FxContext c) {
        Vec3 at = c.pos;
        Mizu.crown(c, at, UP, 2.4F, 7, false);
        c.debris(at, UP, 0.5F, 0.6F, 20, 0.22F);
        Mizu.drops(c, 0.10F).at(at).sphere(1.0F).dir(UP, 16).speed(0.5F, 1.0F).life(22, 36).burst(46);
        Mizu.haze(c, 1.7F).at(at.add(0, 0.8, 0)).ring(1.4F, 0.5F).outward().speed(0.08F, 0.20F).lift(0.05F).burst(7);
        mouth(c, at, 1.35F, 17, 12);
        FxScreen.shake(0.55F, 12, at, 24);
        if (FxScreen.near(at, 14) > 0.35F) {
            FxScreen.speedLines(0.35F, 7, 0xDDF0F6);
            FxScreen.mode(FxScreen.Grade.STORM, 8, 58, 26).power = 0.55F;
        }
    }

    /** 胴が通っている間、その根元で渦を巻く水の口。まくれた縁から泡の爪が立つ */
    private static void mouth(FxContext c, Vec3 at, float r, int hold, int out) {
        FxGround g = FxGround.around(c.level, at, r * 3 + 1);
        float yaw = c.rand(0, 360);
        FxStyle wall = Mizu.lines(5, 0.8F, 0.05F, -0.03F).ramp(RYUU).lit(0.35F), rim = Mizu.claws(9, 0.02F), rim2 = Mizu.claws(7, -0.02F).heat(0.86F), skirt = Mizu.claws(12, 0.015F).lit(0.4F);
        c.draw(hold + out, (d, t, age) -> {
            float up = CoreCurve.back((age + 0.8F) / 5F), fall = CoreCurve.in((age - hold) / (float) out), er = CoreCurve.smooth((age - hold - 1) / (out - 1F)), h = r * 1.15F * up * (1 - 0.9F * fall) * (1 + 0.10F * Mth.sin(age * 0.8F)), w = r * (1 + 0.35F * fall);
            for (int k = 1; k >= 0; k--) {
                float q = 1 + 0.32F * k, high = 1 - 0.38F * k, wob = k * 2.4F + age * 0.12F;
                d.at(at).rotY(yaw - age * (13 - 4 * k)).lathe(wall.erode(er), 32, 5, (u, v, o) -> {
                    o.set(w * q * (0.92F + 0.65F * (1 - v) * (1 - v) + 0.30F * v * v), h * high * v * (1 + 0.18F * Mth.sin(u * 3 * Mth.TWO_PI + wob)), 1, 0.55F + 0.65F * v);
                    o.du = 0.22F * v;
                });
                d.at(at).rotY(yaw - age * (13 - 4 * k)).lathe((k == 0 ? rim : rim2).erode(er), 36, 6, (u, v, o) -> {
                    float p = 1 + 0.18F * Mth.sin(u * 3 * Mth.TWO_PI + wob);
                    o.set(w * q * (1.20F + 0.85F * v), h * high * p + h * 0.75F * (v - 1.05F * v * v), 1, 1);
                    o.du = 0.10F * v;
                });
            }
            float s = w * (2.1F + 0.2F * Mth.sin(age * 0.5F)) * CoreCurve.out((age + 1) / 5F);
            d.groundRing(skirt.erode(CoreCurve.clamp(0.25F + er)), at, s * 0.72F, s, 0.10F, g);
        });
        c.every(hold, i -> {
            Mizu.drops(c, 0.06F).at(at.add(0, 0.6, 0)).ring(r * 1.3F, 0.3F).tangent().speed(0.10F, 0.22F).lift(0.24F).burst(5);
            if (i % 3 == 0) Mizu.beads(c, 0.07F).at(at.add(0, 0.6, 0)).ring(r * 1.2F, 0.3F).outward().speed(0.08F, 0.18F).lift(0.24F).burst(3);
            if (i % 4 == 0) Mizu.haze(c, 1.1F).at(at.add(0, 0.7, 0)).ring(r * 1.4F, 0.4F).outward().speed(0.04F, 0.10F).lift(0.03F).burst(1);
        });
    }

    // ------------------------------------------------------------ 龍

    private static final class Ryuu extends BodyFx<JutsuSerpent> {
        private final FxModel head = new FxModel("jutsu/suiryuu").play("fly");
        private final FxSerpent body;
        private int clip;
        private boolean drawn;

        Ryuu(JutsuSerpent e) {
            super(e);
            FxStyle mane = Mizu.claws(1, 0.03F).heat(1.0F).edgeSoft(0.04F).soft(0);
            body = FxBeasts.suiryuu(head, SuiryuuShouten.LENGTH, SuiryuuShouten.GIRTH, RYUU)
                .fin(new FxSerpent.Fin(mane).angle(38).height(0.95F).range(0F, 0.90F).rake(0.9F).flutter(0.14F, 1.6F, 0.28F).tile(3.2F))
                .fin(new FxSerpent.Fin(mane).angle(-38).height(0.95F).range(0F, 0.90F).rake(0.9F).flutter(0.14F, 1.6F, 0.28F).tile(3.2F))
                .swim(0.42F, 8.5F, 0.16F);
            LoopSound.follow(e, "suiton.suiryuu_shouten.loop", 1.9F, () -> !e.ending()).fade(3, 8);
        }

        @Override
        protected void update() {
            int want = (int) e.fxParam();
            if (want != clip) {
                clip = want;
                head.play(want == SuiryuuShouten.ROAR ? "roar" : want == SuiryuuShouten.BITE ? "bite" : "fly");
                if (want == SuiryuuShouten.ROAR) roar();
            }
            if (!drawn) return;
            float len = body.shown();
            Vec3 way = body.heading(), v = e.velocity();
            boolean dying = e.ending();
            // 体の中を頭から尾へ流れる泡。胴の手前に出して、透けて見えるようにする
            for (int i = 0; i < 3; i++) {
                float s = c.rand(0.5F, Math.max(0.6F, len * 0.85F)), r = body.radiusAt(s);
                c.emit("water_droplet").ramp(Mizu.SHIZUKU).glow(0.10F).bloom(0).lit(0.3F).bias(r + 0.35F).at(body.at(s)).sphere(r * 0.55F).inherit(v.scale(0.55)).speed(0, 0.04F).gravity(-0.004F).drag(0.93F).life(8, 14).size(0.05F, 0.15F).sizeCurve(Curve.of(0, 0.3F, 0.3F, 1, 1, 0.2F)).pickFrame().burst(1);
            }
            // 鱗を伝って千切れるしぶきと、下へ降る雫
            for (int i = 0; i < 3; i++) {
                float s = c.rand(0, len);
                Mizu.drops(c, 0.055F).at(body.at(s)).sphere(body.radiusAt(s) * 1.1F, 1).outward().speed(0.03F, 0.12F).inherit(v.scale(0.25)).life(18, 34).burst(dying ? 9 : 3);
            }
            if (age % 2 == 0) {
                Mizu.beads(c, 0.075F).at(body.at(c.rand(0.2F * len, len))).sphere(0.6F).outward().speed(0.02F, 0.10F).inherit(v.scale(0.2)).burst(2);
                Mizu.haze(c, 0.95F).at(body.at(c.rand(0, len))).sphere(0.5F).outward().speed(0.02F, 0.06F).burst(1);
            }
            // 疾走する頭が切る水の筋
            if (v.length() > 1.2) Mizu.drops(c, 0.07F).at(e.position().add(way.scale(1.5))).sphere(1.0F, 1).dir(way.scale(-1), 34).speed(0.15F, 0.4F).inherit(v.scale(0.5)).life(8, 14).streak(1).burst(6);
            if (!dying && age > 3 && age % 3 == 0) FxScreen.shake(0.13F, 5, e.position(), 11);
        }

        /** 天の一声: 口から輪になって走る波紋と、一面に飛ぶ水煙 */
        private void roar() {
            c.draw(3, 14, (d, t, age) -> {
                Vec3 m = head.at("mouth");
                if (m == null) return;
                d.warpRing(m, 9, t, 0.16F, 1.3F * (1 - t));
                FxStyle s = Mizu.claws(11, 0.01F).glow(0.05F).erode(CoreCurve.smooth(t * 1.1F));
                for (int k = 0; k < 2; k++) {
                    float r = 1.1F + (3.6F - 1.1F * k) * CoreCurve.out(t);
                    d.at(m.add(body.heading().scale(1.0 + 2.4 * CoreCurve.out(t) + k))).standOn(body.heading()).rotY(k * 20).lathe(s, 36, 2, (u, v, o) -> o.set(r + 0.75F * v * (1 - 0.4F * t), 0.25F * v, 1, 1));
                }
            });
            c.after(3, () -> {
                Vec3 m = head.at("mouth");
                if (m == null) return;
                Mizu.haze(c, 1.5F).at(m).sphere(0.5F).dir(body.heading(), 40).speed(0.2F, 0.45F).burst(8);
                Mizu.drops(c, 0.08F).at(m).sphere(0.4F).dir(body.heading(), 40).speed(0.35F, 0.8F).burst(34);
                FxScreen.shake(0.6F, 14, m, 34);
                if (FxScreen.near(m, 26) > 0.3F) {
                    FxScreen.radialBlur(0.22F, 9);
                    FxScreen.chroma(0.25F, 8);
                }
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            body.follow(e, partial).dying(CoreCurve.smooth(e.fade(partial))).draw(d);
            drawn = true;
            if (e.ending()) return;
            // 水を通った光が、下の地面に揺れる
            d.light(body.at(body.shown() * 0.3F), 9, 0x6FB8D8, 0.30F);
            if (e.velocity().length() > 1.6) d.warpHeat(e.at(partial), 2.6F, 0.35F);
        }
    }

    // ------------------------------------------------------------ 呑み込む

    /** 落ちてくる所の地面に、龍の影と、逆巻いて湧く泡 */
    private static void omen(FxContext c) {
        int n = Math.max(4, (int) c.param(0, 11));
        FxGround g = c.ground(7);
        FxStyle dark = FxStyle.glow().ramp(Mizu.NURE).glow(0).bloom(0).lit(1), ring = Mizu.claws(13, 0.04F).lit(0.4F);
        c.draw(n, (d, t, age) -> {
            d.decal(dark.alpha(0.30F + 0.55F * t), c.pos, 2.4F + 2.4F * t, 0, 2);
            for (int k = 0; k < 2; k++) {
                float q = CoreCurve.clamp(t * 1.5F - 0.3F * k), r = 5.2F - 3.0F * CoreCurve.in(q);
                if (q > 0) d.groundRing(ring.erode(0.62F - 0.42F * q), c.pos, r - 0.75F, r, 0.10F + 0.12F * q, g);
            }
        });
        Mizu.drops(c, 0.05F).at(c.pos.add(0, 0.1, 0)).ring(2.6F, 2.0F).upward(12).speed(0.12F, 0.30F).rate(5, n);
        Mizu.beads(c, 0.05F).at(c.pos.add(0, 0.1, 0)).ring(2.0F, 1.6F).upward(10).speed(0.14F, 0.28F).rate(1.5F, n);
    }

    /** 頭から地へ突き入る。大波の輪が一つ、逆巻いて走り、口では胴が流れ込み続ける */
    private static void swallow(FxContext c) {
        Vec3 at = c.pos;
        int pour = Math.max(4, (int) c.param(0, 13));
        FxGround g = FxGround.around(c.level, at, 14);
        Mizu.crown(c, at, UP, 4.6F, 11, false);
        mouth(c, at, 1.75F, pour, 12);
        surge(c, at, g, 10.5F, 20, 2.3F);
        Mizu.drops(c, 0.13F).at(at.add(0, 0.4, 0)).sphere(1.6F).dir(UP, 40).speed(0.55F, 1.15F).life(24, 40).burst(70);
        Mizu.beads(c, 0.15F).at(at.add(0, 0.4, 0)).sphere(1.4F).dir(UP, 34).speed(0.45F, 0.9F).burst(26);
        c.debris(at.add(0, 0.4, 0), UP, 0.7F, 0.75F, 30, 0.26F);
        Mizu.haze(c, 2.6F).at(at.add(0, 0.9, 0)).ring(2.6F, 0.8F).outward().speed(0.16F, 0.36F).lift(0.05F).burst(10);
        Mizu.wet(c, at, UP, 6.5F, 260);
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 1.6, 0), 14, t, 0.20F, 1.9F * (1 - t)));
        c.light(13, 0x9CD6EC, 0.8F, 9);
        FxScreen.shake(1.0F, 18, at, 34);
        float near = FxScreen.near(at, 26);
        if (near > 0.25F) {
            FxScreen.impact(1, false);
            FxScreen.radialBlur(0.35F * near, 9);
            FxScreen.chroma(0.45F * near, 8);
        }
    }

    /** 走りながら前へ巻く波の輪 */
    private static void surge(FxContext c, Vec3 at, FxGround g, float reach, int life, float high) {
        int n = Math.round(reach * 1.7F);
        float wob = c.rand(0, 6.28F);
        FxStyle wall = Mizu.lines(n * 0.8F, 0.8F, 0.012F, -0.05F).ramp(RYUU).alpha(0.95F).lit(0.35F), rim = Mizu.claws(n, 0.008F), rim2 = Mizu.claws(n - 3, -0.008F).heat(0.86F), wash = Mizu.claws(n, -0.005F).lit(0.4F);
        c.draw(life + 6, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.7F) / life), run = 1.8F + (reach - 1.8F) * k, h = high * CoreCurve.back((age + 1) / 4.5F) * (float) Math.pow(1 - CoreCurve.clamp(age / (life + 2F)), 0.8), er = CoreCurve.smooth((age - life * 0.42F) / (life * 0.62F));
            d.at(at).lathe(wall.erode(er), 60, 8, (u, v, o) -> {
                float an = u * Mth.TWO_PI, p = 1 + 0.16F * Mth.sin(5 * an + wob) + 0.08F * Mth.sin(11 * an - wob), r = run * (1 + 0.03F * Mth.sin(5 * an + wob)) - 2.4F * (1 - v) + 0.45F * (float) Math.pow(v, 4);
                o.set(Math.max(0.3F, r), ground(g, at, an, r) + h * p * (float) Math.pow(v, 1.9) + 0.05F, 1, 0.52F + 0.72F * v);
            });
            for (int i = 1; i >= 0; i--) {
                boolean hang = i == 0;
                d.at(at).lathe((hang ? rim : rim2).erode(er), 64, 6, (u, v, o) -> {
                    float an = u * Mth.TWO_PI, p = 1 + 0.16F * Mth.sin(5 * an + wob) + 0.08F * Mth.sin(11 * an - wob), w = 0.55F + 0.55F * h, r = run * (1 + 0.03F * Mth.sin(5 * an + wob)) + 0.42F + (hang ? w * (0.95F * v - 0.1F * v * v) : w * 0.45F * v * v);
                    o.set(r, Math.max(ground(g, at, an, r) + 0.06F, ground(g, at, an, run) + h * p + (hang ? w * (0.45F * v - 1.15F * v * v) : w * (0.85F * v - 0.45F * v * v))), 1, 1);
                });
            }
            d.groundRing(wash.erode(CoreCurve.clamp(0.35F + er)), at, Math.max(0.2F, run - 3.4F), Math.max(0.5F, run - 1.9F), 0.08F, g);
        });
        c.every(Math.round(life * 0.6F), i -> {
            float r = 1.8F + (reach - 1.8F) * CoreCurve.out((i + 1F) / life);
            Mizu.drops(c, 0.075F).at(at.add(0, 1.0 * (1 - i / (float) life) + 0.3, 0)).ring(r + 0.6F, 0.4F).outward().speed(0.14F, 0.34F).lift(0.14F).burst(12);
        });
    }

    private static float ground(FxGround g, Vec3 at, float an, float r) {
        return (float) Mth.clamp(g.height(at.x + Mth.sin(an) * r, at.z + Mth.cos(an) * r) - at.y, -3, 3);
    }

    /** 尾が消えた後、地の底から返る潮。にわか雨が残る */
    private static void geyser(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, 10);
        float yaw = c.rand(0, 360);
        FxStyle jet = Mizu.lines(4, 1.4F, 0.02F, -0.13F).ramp(RYUU).lit(0.35F), plume = Mizu.claws(7, 0.012F), plume2 = Mizu.claws(5, -0.012F).heat(0.86F);
        c.draw(24, (d, t, age) -> {
            float up = CoreCurve.back((age + 0.8F) / 4.5F), fall = CoreCurve.in((age - 8) / 14F), h = 6.5F * up * (1 - 0.9F * fall), er = CoreCurve.smooth((age - 9) / 14F);
            for (int k = 1; k >= 0; k--) {
                float q = 1 + 0.40F * k, tall = 1 - 0.36F * k;
                d.at(at.add(0, -0.8, 0)).rotY(yaw + age * (k == 0 ? 9 : -6)).lathe(jet.erode(CoreCurve.clamp(0.08F * k + er)), 28, 10, (u, v, o) -> {
                    o.set(q * (0.62F + 0.85F * (1 - v) * (1 - v) + 0.35F * v * v) * (1 + 0.10F * Mth.sin(u * 3 * Mth.TWO_PI + v * 8 - age * 0.6F)) * (1 + 0.5F * fall), h * tall * v, 1, 0.52F + 0.72F * v);
                    o.du = 0.5F * v;
                });
                d.at(at.add(0, h * tall - 1.1, 0)).rotY(yaw - age * 4 + k * 50).lathe((k == 0 ? plume : plume2).erode(er), 32, 6, (u, v, o) -> {
                    float lump = 1 + 0.16F * Mth.sin(u * 3 * Mth.TWO_PI + q * 3), w = 1.9F + 1.4F * CoreCurve.out(age / 8F);
                    o.set(q * 0.75F + w * v * lump, w * (0.95F * v - (0.75F + 1.4F * fall) * v * v) * lump, 1, 1);
                });
            }
        });
        Mizu.crown(c, at, UP, 2.4F, 7, false);
        Mizu.drops(c, 0.10F).at(at).sphere(1.0F).dir(UP, 18).speed(0.5F, 0.95F).life(24, 40).burst(40);
        Mizu.haze(c, 1.7F).at(at.add(0, 0.7, 0)).ring(1.8F, 0.5F).outward().speed(0.08F, 0.2F).lift(0.03F).burst(6);
        // にわか雨。落ちた所に波紋
        Mizu.drops(c, 0.06F).at(at.add(0, 9, 0)).ring(4.0F, 4.0F).dir(new Vec3(0, -1, 0), 4).speed(0.25F, 0.4F).life(30, 46).streak(1.3F).after(5).rate(5, 44);
        for (int i = 0; i < 16; i++) {
            float an = c.rand(0, 6.28F), r = Mth.sqrt(c.random.nextFloat()) * 7;
            double x = at.x + Mth.sin(an) * r, z = at.z + Mth.cos(an) * r;
            Mizu.ripple(c, new Vec3(x, g.height(x, z) + 0.18, z), c.rand(0.5F, 1.1F), 14 + i * 3, 18);
        }
        FxScreen.shake(0.5F, 12, at, 24);
    }
}
