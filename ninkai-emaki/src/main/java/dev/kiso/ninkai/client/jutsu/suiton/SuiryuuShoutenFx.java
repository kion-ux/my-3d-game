package dev.kiso.ninkai.client.jutsu.suiton;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.Minecraft;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.camera.CutList;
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
 * 題: 絵巻の昇り龍。藍の鱗に白い波頭の鬣、嵐の空で宝珠に雨を集める水の龍。全長58。
 * 流れ: 指先へ雫が集まる(0-5) → 影絵と共に背後の泉を割って立ち(5-8) → 頭上をかすめて嵐の空へ昇り(25) → 雨を宝珠に吸い集めて吼える(32-39) → 音が消え、真っ逆さまに呑み込む(48) → 長い胴が流れ込み(66) → 潮が噴き、空が晴れて虹が掛かる
 * 見せ場: 三人称は、空いっぱいにうねった龍が口を開けて落ちてくる一枚。一人称は、頭上を越えていく鱗の腹と爪を見上げる一枚。
 */
final class SuiryuuShoutenFx {
    private static final Vec3 UP = Mizu.UP;
    /** 龍の体。Mizu.AI より影を深く取り、鱗の彫りを見せる */
    static final FxRamp RYUU = FxRamp.stops(0F, 0x03091E, 0.18F, 0x0A2656, 0.36F, 0x1B5A96, 0.52F, 0x3E98BE, 0.68F, 0x93D2DC, 0.84F, 0xE6F6EE, 1F, 0xFFFFFF);

    /** 頭だけの色。口の中の一番明るい所を、深い水の青緑に落とす（大口の奥が白い板に見えないように） */
    private static final FxRamp KAO = FxRamp.stops(0F, 0x03091E, 0.18F, 0x0A2656, 0.36F, 0x1B5A96, 0.52F, 0x3E98BE, 0.68F, 0x93D2DC, 0.80F, 0xD2ECE6, 0.88F, 0x3F9DBB, 0.945F, 0x1D6F98, 0.975F, 0xE4F6F0, 1F, 0xFFFFFF);
    /** いま舞っている龍（術者ごと）。カットと視線が頭を追う */
    private static final java.util.Map<Entity, Ryuu> RYUUS = new java.util.WeakHashMap<>();
    /** 虹。藤 → 藍 → 浅葱 → 萌黄 → 山吹 → 朱。和絵具の濁りを残す */
    private static final FxRamp NIJI = FxRamp.stops(0F, 0x7D63A8, 0.2F, 0x4C78BC, 0.4F, 0x63B9B4, 0.58F, 0xA9C46A, 0.78F, 0xE8BE5A, 1F, 0xDB6A52);
    /** 龍の呼ぶ嵐。藍墨の雲が宝珠の光へ巻き込まれ、地平だけが浅葱に明るい */
    private static final SkyTone ARASHI = SkyTone.of(0x061019, 0x163A55, 0x9CC9CB).cloud(0.95F, 0x0A1722, 0x8FC4CC).swirl(0.75F).glow(0xCFF2EE, 0.55F).streak(0xDDF5F0, 0.14F)
        .land(0x86B6C2, 0.55F, 0.28F).dim(0.30F).haze(0.10F);
    private static final Kage AO = Kage.of(0x17607C, 0x040B12, 0xE6F8F4, 2).flip(1);
    private static final int BURST = SuiryuuShouten.BURST, DIVE = SuiryuuShouten.DIVE, STRIKE = SuiryuuShouten.STRIKE;

    private SuiryuuShoutenFx() {}

    static void register() {
        FxRegistry.register("suiton/suiryuu_shouten/call", SuiryuuShoutenFx::call);
        FxRegistry.register("suiton/suiryuu_shouten/well", SuiryuuShoutenFx::well);
        FxRegistry.register("suiton/suiryuu_shouten/spring", SuiryuuShoutenFx::spring);
        FxRegistry.registerEntity("suiton/suiryuu_shouten/ryuu", (JutsuSerpent e) -> new Ryuu(e));
        FxRegistry.register("suiton/suiryuu_shouten/omen", SuiryuuShoutenFx::omen);
        FxRegistry.register("suiton/suiryuu_shouten/swallow", SuiryuuShoutenFx::swallow);
        FxRegistry.register("suiton/suiryuu_shouten/geyser", SuiryuuShoutenFx::geyser);
    }

    // ------------------------------------------------------------ 合図と舞台

    /** 術者: 指先へ雫が集まって灯り、空が嵐に変わる。カットと視線もここで組む */
    private static void call(FxContext c) {
        float k = c.param(0, 1);
        boolean open = k > 0.7F;
        Vec3 home = c.pos, fwd = c.dir, goal = c.target;
        double far = goal.subtract(home).horizontalDistance();
        Vec3 eye = home.add(fwd.scale(far + 26)).add(0, 12 + 26 * k, 0), over = home.add(fwd.scale(5)).add(0, 3 + 10 * k, 0);
        if (k > 0.3F) {
            Stage.sky(home.add(fwd.scale(far * 0.5)), 150, ARASHI, 9, 58, 60).glowAt(eye);
            Stage.shine(() -> eye, 130, 0xBFEDEB, 1.2F, 8, BURST + STRIKE - 10, 5);
        }
        // 右手の先に灯る水の玉。雫が渦を巻いて寄る
        FxAnchor hand = c.bone("hand_r");
        boolean first = FxAnchor.firstPerson(c.entity());
        Mizu.drops(c, first ? 0.018F : 0.04F).at(hand).local().sphere(first ? 0.5F : 1.5F, 0.6F).inward().speed(first ? 0.06F : 0.16F, first ? 0.10F : 0.26F).orbit(UP, 22).gravity(0).life(5, 8).streak(0.6F).rate(6, 9);
        c.light(hand, 5, 0x9FE4EE, 0.8F, 14);
        c.after(BURST + 2, () -> {
            if (c.mine()) Stage.kage(AO, () -> over);
            Mizu.haze(c, 1.0F).at(home.add(0, 0.3, 0)).ring(0.9F, 0.3F).outward().speed(0.10F, 0.18F).burst(5);
        });
        if (k > 0.3F) rain(c, home.add(fwd.scale(Math.min(far * 0.5, 9))), 12, 58);
        c.after(BURST + STRIKE - 4, () -> {
            if (!c.mine() || c.entity() == null || !c.entity().isAlive()) return;
            Stage.hush(4);
            c.after(2, () -> Sakuga.hold(2, 0.05F));
        });
        if (!open || !(c.entity() instanceof LivingEntity e)) return;
        CutList cuts = CutList.of(e, JutsuRank.A);
        // 龍の頭を追う点。地に潜った後は、呑み込んだ穴の上に留まる
        java.util.function.Supplier<Vec3> face = () -> {
            Ryuu r = RYUUS.get(c.entity());
            Vec3 p = r == null || r.gone() ? null : r.face;
            if (p == null) return over;
            if (p.y < goal.y + 4 || r.sunk()) return goal.add(0, 4, 0);
            // 落ちる間は、顔の少し先を見る
            if (!r.diving()) return p;
            Vec3 ahead = p.add(goal.subtract(p).normalize().scale(4.5));
            return new Vec3(ahead.x, Math.max(ahead.y, goal.y + 4), ahead.z);
        };
        // 1枚目: 低い所から術者を見上げ、背後に立った龍が頭上を越えていく
        cuts.cut(23).from(cuts.me(4.6, 0.35, 9.0)).to(cuts.me(3.8, 0.3, 7.6)).look(cuts.me(0, 2.4, -2)).lookTo(cuts.me(0.2, 5.6, -1)).fov(0.12F, 0.24F).roll(-4, 3);
        // 2枚目: 天で身を返す顔のそばから、落ちる龍と並んで地面まで降りるひと続きの絵
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x), sky = home.add(fwd.scale(far + 1)).add(right.scale(16)).add(0, 20, 0), low = goal.add(right.scale(19.5)).add(fwd.scale(-9)).add(0, 1.5, 0);
        double drop = (BURST + DIVE + 1 - 23) / 41.0, land = (BURST + STRIKE + 1 - 23) / 41.0;
        cuts.cut(41).from(CutList.at(sky)).to(CutList.at(low)).look(face).ease(t -> {
            if (t < drop) return 0.10 * t / drop;
            double q = Math.min(1, (t - drop) / (land - drop));
            return 0.10 + 0.86 * q * q * (3 - 2 * q) + 0.04 * Math.max(0, (t - land) / (1 - land));
        }).fov(0.16F, 0.20F).free().wipe(Sakuga.Wipe.SUMI, 7, 0x2F8FA8);
        // 一人称: 頭上を見上げ、天の龍を追い、的へ戻る。着弾で押される
        cuts.gaze(BURST + 2, 6, () -> over, 0.66F, 4, 0).gaze(BURST + 11, 8, face, 0.70F, 0, 0).gaze(BURST + STRIKE, 4, () -> goal.add(0, 2, 0), 0.5F, 0, 0.7F).gaze(BURST + STRIKE + 12, 14, null, 0);
        cuts.play();
    }

    /** 嵐の雨。大粒が斜めに走り、地に当たって輪になる */
    private static void rain(FxContext c, Vec3 mid, float r, int ticks) {
        FxGround g = FxGround.around(c.level, mid, r);
        Mizu.drops(c, 0.045F).at(mid.add(0, 13, 0)).ring(r * 0.5F, r).dir(new Vec3(0.10, -1, 0.06), 2).speed(0.9F, 1.25F).life(13, 17).streak(1.5F).alpha(0.8F, Curve.of(0, 0.5F, 1, 1)).after(6).rate(6, ticks);
        c.every(ticks, i -> {
            if (i < 8 || i % 2 != 0) return;
            float an = c.rand(0, 6.28F), q = Mth.sqrt(c.random.nextFloat()) * r;
            double x = mid.x + Mth.sin(an) * q, z = mid.z + Mth.cos(an) * q;
            Mizu.ripple(c, new Vec3(x, g.height(x, z) + 0.05, z), c.rand(0.25F, 0.5F), 0, 9);
        });
    }

    // ------------------------------------------------------------ 泉

    /** 地の下を水が集まり、土が黒く濡れて盛り上がる */
    private static void well(FxContext c) {
        FxGround g = c.ground(9);
        float s = c.scale;
        FxStyle ring = Mizu.claws(11, -0.02F), damp = FxStyle.glow().ramp(Mizu.NURE).glow(0).bloom(0).lit(1);
        c.draw(BURST + 3, (d, t, age) -> {
            d.decal(damp.alpha(0.6F * CoreCurve.out(age / 4F)), c.pos, 4.4F * s, 0, 2F);
            for (int k = 0; k < 3; k++) {
                float r = ((7.6F - 1.9F * k) * (1 - CoreCurve.in(age / (BURST + 0.6F))) + 0.6F) * s;
                d.groundRing(ring.erode(CoreCurve.clamp((age - BURST) / 3F)), c.pos, r, r + 0.95F * s, 0.24F, g);
            }
        });
        Mizu.drops(c, 0.06F).at(c.pos.add(0, 0.2, 0)).ring(6F * s, 1.2F).inward().speed(0.7F, 1.1F).lift(0.05F).life(7, 10).streak(1).burst(36);
        FxScreen.shake(0.3F, BURST + 2, c.pos, 18);
    }

    /** 龍が割って出る水柱。胴が抜け切るまで口が開いている */
    private static void spring(FxContext c) {
        Vec3 at = c.pos;
        float s = c.scale;
        Mizu.crown(c, at, UP, 4.6F * s, 11, false);
        c.debris(at, UP, 0.6F, 0.8F, 34, 0.28F);
        Mizu.drops(c, 0.13F).at(at).sphere(1.6F * s).dir(UP, 18).speed(0.7F, 1.4F).life(24, 40).burst(56);
        Mizu.haze(c, 2.6F * s).at(at.add(0, 0.8, 0)).ring(2.4F * s, 0.8F).outward().speed(0.12F, 0.30F).lift(0.06F).burst(8);
        mouth(c, at, 2.35F * s, 24, 11);
        surge(c, at, FxGround.around(c.level, at, 11), 8.5F * s, 16, 1.5F * s);
        FxScreen.shake(0.8F, 16, at, 34);
        if (FxScreen.near(at, 18) > 0.35F) FxScreen.speedLines(0.35F, 8, 0xDDF0F6);
    }

    /** 胴が通っている間、その根元で渦を巻く水の口。まくれた縁から泡の爪が立つ */
    static void mouth(FxContext c, Vec3 at, float r, int hold, int out) {
        FxGround g = FxGround.around(c.level, at, r * 3 + 1);
        float yaw = c.rand(0, 360);
        FxStyle wall = Mizu.lines(1.1F, 0.55F, -0.05F, 0).ramp(RYUU).lit(0.35F).edge(0.02F, 0.06F), rim = Mizu.claws(9, 0.02F), rim2 = Mizu.claws(7, -0.02F).heat(0.86F), skirt = Mizu.claws(12, 0.015F).lit(0.4F);
        c.draw(hold + out, (d, t, age) -> {
            float up = CoreCurve.back((age + 0.8F) / 5F), fall = CoreCurve.in((age - hold) / (float) out), er = CoreCurve.smooth((age - hold - 1) / (out - 1F)), h = r * 1.15F * up * (1 - 0.9F * fall) * (1 + 0.10F * Mth.sin(age * 0.8F)), w = r * (1 + 0.35F * fall);
            for (int k = 1; k >= 0; k--) {
                float q = 1 + 0.32F * k, high = 1 - 0.38F * k, wob = k * 2.4F + age * 0.12F;
                // 壁は、裾から縁へ斜めに巻き上がる五枚の帯。横縞の輪にしない
                for (int j = 0; j < 5; j++) {
                    float a0 = j * Mth.TWO_PI / 5;
                    d.at(at).rotY(yaw - age * (13 - 4 * k)).cloth(wall.erode(er), 14, 6, (u, v, o) -> {
                        float an = a0 + u * 1.5F + v * Mth.TWO_PI / 5 * 1.06F, p = 1 + 0.18F * Mth.sin(an * 3 + wob), rr = w * q * (0.92F + 0.65F * (1 - u) * (1 - u) + 0.30F * u * u);
                        o.set(Mth.sin(an) * rr, h * high * p * u, Mth.cos(an) * rr);
                        o.heat = 0.55F + 0.65F * u;
                    });
                }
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
        private final float girth;
        private final FxStyle shell = Mizu.body(3, 1.4F, 0.05F, 0.03F).alpha(0.80F).heat(1.25F), swirl = Mizu.claws(5, 0.04F), core = FxStyle.glow().ramp(Mizu.SHIZUKU).glow(1).bloom(1.1F).alpha(0.75F);
        private int clip;
        private boolean drawn;
        private Vec3 pearl;
        /** 描いている今の頭の場所 */
        private Vec3 face;

        boolean gone() { return e.isRemoved(); }
        boolean diving() { return clip == SuiryuuShouten.BITE; }
        boolean sunk() { return age > STRIKE; }

        Ryuu(JutsuSerpent e) {
            super(e);
            girth = e.radius();
            FxStyle mane = Mizu.claws(1, 0.03F).heat(1.0F).edgeSoft(0.04F).soft(0), drip = Mizu.claws(1, 0.05F).heat(0.9F).edgeSoft(0.04F).soft(0);
            body = FxBeasts.suiryuu(head, e.length(), girth, RYUU)
                .fin(new FxSerpent.Fin(mane).angle(38).height(girth * 0.95F).range(0F, 0.92F).rake(0.9F).flutter(0.16F, 0.9F, 0.24F).tile(girth * 3.4F))
                .fin(new FxSerpent.Fin(mane).angle(-38).height(girth * 0.95F).range(0F, 0.92F).rake(0.9F).flutter(0.16F, 0.9F, 0.24F).tile(girth * 3.4F))
                .fin(new FxSerpent.Fin(drip).angle(118).height(girth * 0.55F).range(0.06F, 0.88F).rake(1.5F).flutter(0.22F, 1.2F, 0.30F).tile(girth * 2.6F))
                .fin(new FxSerpent.Fin(drip).angle(-118).height(girth * 0.55F).range(0.06F, 0.88F).rake(1.5F).flutter(0.22F, 1.2F, 0.30F).tile(girth * 2.6F))
                .head(head, head.skin(KAO).flow("water", 0.35F).uvB(1.1F, 0.8F).scrollB(0.01F, 0.05F))
                .swim(girth * 0.55F, e.length() * 0.30F, 0.15F);
            RYUUS.values().removeIf(Ryuu::gone);
            if (e.getOwner() != null) RYUUS.put(e.getOwner(), this);
            LoopSound.follow(e, "suiton.suiryuu_shouten.loop", 2.6F, () -> !e.ending()).fade(3, 8);
        }

        @Override
        protected void update() {
            int want = (int) e.fxParam();
            if (want != clip) {
                clip = want;
                head.play(want == SuiryuuShouten.ROAR ? "roar" : want == SuiryuuShouten.BITE ? "bite" : "fly");
                if (want == SuiryuuShouten.ROAR) roar();
                if (want == SuiryuuShouten.BITE) plunge();
            }
            if (!drawn) return;
            float len = body.shown();
            Vec3 way = body.heading(), v = e.velocity();
            boolean dying = e.ending(), sunk = age > STRIKE + 1;
            // 鱗を伝って千切れるしぶきと、下へ降る雫。長い胴のどこからも落ちる
            for (int i = 0; i < 4; i++) {
                float s = c.rand(0, len);
                Mizu.drops(c, 0.09F).at(body.at(s)).sphere(body.radiusAt(s) * 1.1F, 1).outward().speed(0.04F, 0.16F).inherit(v.scale(0.12)).life(22, 38).burst(dying ? 8 : 2);
            }
            if (age % 2 == 0) {
                float s = c.rand(0, len);
                Mizu.beads(c, 0.13F).at(body.at(s)).sphere(body.radiusAt(s)).outward().speed(0.02F, 0.12F).inherit(v.scale(0.1)).burst(2);
                Mizu.haze(c, girth * 1.15F).at(body.at(c.rand(0, len))).sphere(girth * 0.8F).outward().speed(0.03F, 0.09F).burst(1);
            }
            // 疾走する頭が切る水の筋
            if (!sunk && v.length() > 1.2) Mizu.drops(c, 0.12F).at(e.position().add(way.scale(girth * 1.6))).sphere(girth * 1.2F, 1).dir(way.scale(-1), 30).speed(0.2F, 0.5F).inherit(v.scale(0.5)).life(8, 13).streak(1.1F).burst(6);
            // 頭上を過ぎる胴の唸り
            if (!dying && age > 3 && age % 3 == 0) FxScreen.shake(0.20F, 5, body.at(Math.min(len, 6)), 20);
        }

        /** 宝珠: 天に散った雨が鼻先の一点へ渦を巻いて集まり、玉が締まっていく */
        private Vec3 pearl() {
            Vec3 m = head.at("mouth");
            return m == null ? e.position() : m.add(body.heading().scale(girth * (age < DIVE ? 1.45F : 0.35F)));
        }

        /** 真っ逆さま: 顎で宝珠を咥え、空気の輪を抜く */
        private void plunge() {
            Vec3 way = body.heading();
            c.draw(12, (d, t, age) -> {
                Vec3 p = pearl();
                d.warpRing(p, girth * 6, t, 0.16F, 1.5F * (1 - t));
            });
            c.light(FxAnchor.at(e.position(), way), 14, 0xCFF6F4, 1.2F, 8);
            FxScreen.shake(0.35F, 9, e.position(), 46);
        }

        /** 天の一声: 口から輪になって走る波紋と、一面に飛ぶ水煙 */
        private void roar() {
            c.draw(3, 14, (d, t, age) -> {
                Vec3 m = head.at("mouth");
                if (m == null) return;
                d.warpRing(m, girth * 9, t, 0.16F, 1.3F * (1 - t));
                FxStyle s = Mizu.claws(11, 0.01F).glow(0.05F).erode(CoreCurve.smooth(t * 1.1F));
                for (int k = 0; k < 2; k++) {
                    float r = girth * (1.1F + (3.6F - 1.1F * k) * CoreCurve.out(t));
                    d.at(m.add(body.heading().scale(girth * (1.0 + 2.4 * CoreCurve.out(t) + k)))).standOn(body.heading()).rotY(k * 20).lathe(s, 36, 2, (u, v, o) -> o.set(r + girth * 0.75F * v * (1 - 0.4F * t), girth * 0.25F * v, 1, 1));
                }
            });
            c.after(3, () -> {
                Vec3 m = head.at("mouth");
                if (m == null) return;
                Mizu.haze(c, girth * 1.6F).at(m).sphere(girth * 0.6F).dir(body.heading(), 40).speed(0.3F, 0.6F).burst(8);
                // 雨が宝珠へ吸い寄せられる
                Mizu.drops(c, 0.11F).at(m).sphere(13, 0.35F).tangent().speed(0.25F, 0.5F).gravity(0).drag(0.97F).attract(this::pearl, 0.16F, 0.9F).life(12, 18).streak(1.0F).rate(14, 6);
                Mizu.beads(c, 0.15F).at(m).sphere(10, 0.4F).tangent().speed(0.2F, 0.4F).gravity(0).drag(0.97F).attract(this::pearl, 0.13F, 0.9F).life(12, 18).rate(4, 6);
                FxScreen.shake(0.7F, 14, m, 60);
                if (FxScreen.near(m, 50) > 0.3F) {
                    FxScreen.radialBlur(0.22F, 9);
                    FxScreen.chroma(0.25F, 8);
                }
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            body.follow(e, partial).dying(CoreCurve.smooth(e.fade(partial))).draw(d);
            drawn = true;
            face = e.at(partial);
            if (e.ending()) return;
            float a = age + partial;
            // 水を通った光が、下の地面に揺れる
            d.light(body.at(body.shown() * 0.3F), 14, 0x6FB8D8, 0.35F);
            if (e.velocity().length() > 1.6) d.warpHeat(e.at(partial), girth * 2.8F, 0.35F);
            float in = CoreCurve.back((a - SuiryuuShouten.ROAR_AT - 1) / 5F), tight = CoreCurve.smooth((a - DIVE + 3) / 4F);
            if (in <= 0 || a > STRIKE + 0.5F) return;
            pearl = pearl();
            float r = girth * 0.66F * in * (1 - 0.42F * tight), beat = 1 + 0.06F * Mth.sin(a * 1.7F);
            d.billboard(core.alpha(0.35F + 0.55F * tight), pearl, r * (1.7F + 0.8F * tight) * beat, 0);
            d.at(pearl).rotY(a * 9).sphere(shell, r * beat);
            for (int k = 0; k < 2; k++) {
                float q = r * (1.25F + 0.35F * k);
                d.at(pearl).standOn(body.heading()).rotY(a * (k == 0 ? 26 : -19) + k * 70).lathe(swirl.erode(0.12F + 0.5F * tight), 30, 3, (u, v, o) -> o.set(q * (1 + 0.55F * v), q * (0.30F * v - 0.1F), 1, 1));
            }
            d.light(pearl, 12, 0xCFF6F4, 0.8F);
        }
    }

    // ------------------------------------------------------------ 呑み込む

    /** 落ちてくる所の地面に、龍の影と、逆巻いて湧く泡 */
    private static void omen(FxContext c) {
        int n = Math.max(4, (int) c.param(0, 19));
        FxGround g = c.ground(10);
        FxStyle dark = FxStyle.glow().ramp(Mizu.NURE).glow(0).bloom(0).lit(1), ring = Mizu.claws(15, 0.03F).lit(0.4F), grip = Mizu.claws(7, 0.03F).lit(0.35F);
        c.draw(n, (d, t, age) -> {
            // 落ちてくる物の影が、小さく濃く締まっていく
            d.decal(dark.alpha(0.25F + 0.60F * t), c.pos, 9.5F - 4.6F * t, 0, 2.4F);
            for (int k = 0; k < 3; k++) {
                float q = CoreCurve.clamp(t * 1.5F - 0.24F * k), r = 8.2F - 4.4F * CoreCurve.in(q);
                if (q > 0) d.groundRing(ring.erode(0.62F - 0.42F * q), c.pos, r - 0.95F, r, 0.12F + 0.16F * q, g);
            }
            // 足を取る水。輪の中から爪が立ち上がって絡む
            float up = CoreCurve.back((age - 1) / 6F);
            if (up > 0) for (int i = 0; i < 2; i++) {
                int k = i;
                float r = 1.5F + 1.1F * k, h = (1.05F - 0.25F * k) * up * (1 + 0.15F * Mth.sin(age * 0.7F + k * 2));
                d.at(c.pos).rotY(age * (k == 0 ? 11 : -8)).lathe(grip.erode(0.05F), 32, 4, (u, v, o) -> o.set(r * (1.15F - 0.45F * v), h * v * (1 + 0.22F * Mth.sin(u * 3 * Mth.TWO_PI + k)) + 0.04F, 1, 0.7F + 0.3F * v));
            }
        });
        Mizu.drops(c, 0.06F).at(c.pos.add(0, 0.1, 0)).ring(3.4F, 3.0F).upward(12).speed(0.14F, 0.36F).rate(5, n);
        Mizu.beads(c, 0.07F).at(c.pos.add(0, 0.1, 0)).ring(2.6F, 2.0F).upward(10).speed(0.16F, 0.32F).rate(1.5F, n);
    }

    /** 頭から地へ突き入る。白い芯 → 浅葱 → 藍 → 黒い泥水 → 霧の五段。二重の大波が走り、口では胴が流れ込み続ける */
    private static void swallow(FxContext c) {
        Vec3 at = c.pos;
        int pour = Math.max(4, (int) c.param(0, 18));
        float s = 0.55F + 0.45F * Math.min(1, c.param(1, 1) * 1.4F), yaw = c.rand(0, 360);
        FxGround g = FxGround.around(c.level, at, 20 * s);
        // 芯: 不揃いな星
        FxStyle star = FxStyle.glow().ramp(Mizu.SHIZUKU).glow(1).bloom(1.2F);
        c.draw(4, (d, t, age) -> {
            for (int i = 0; i < 9; i++) {
                float an = yaw + i * 40 + 13 * Mth.sin(i * 5), len = (4.5F + 4.5F * Math.abs(Mth.sin(i * 2.7F))) * s * CoreCurve.out((age + 1) / 2.4F);
                Vec3 dir = new Vec3(Mth.sin(an * Mth.DEG_TO_RAD), 0.25 + 0.9 * Math.abs(Math.sin(i * 1.9)), Mth.cos(an * Mth.DEG_TO_RAD)).normalize();
                d.beam(star.alpha(0.9F * (1 - t)), at.add(0, 0.8, 0), at.add(0, 0.8, 0).add(dir.scale(len)), 0.34F * s * (1 - t));
            }
            d.billboard(star.alpha(0.8F * (1 - t)), at.add(0, 1.2, 0), 3.8F * s, 0);
        });
        // 牙を剥いたような潮の柱が、高さも向きも不揃いに跳ね上がる
        float[] seed = new float[22];
        for (int i = 0; i < seed.length; i++) seed[i] = c.random.nextFloat();
        FxStyle water = Mizu.lines(1.3F, 0.7F, -0.07F, 0).ramp(RYUU).lit(0.35F).edge(0.02F, 0.10F), claw = Mizu.claws(2, -0.03F);
        c.draw(30, (d, t, age) -> {
            for (int i = 0; i < 11; i++) {
                float late = age - 1.6F * seed[i], up = CoreCurve.back((late + 1) / 5.5F), fall = CoreCurve.in((late - 6) / 17F), er = CoreCurve.smooth((late - 11 - 4 * seed[21 - i]) / 11F);
                if (up <= 0 || er >= 1) continue;
                float big = i % 3 == 0 ? 1.35F : 0.80F + 0.35F * seed[i];
                tongue(d, water, claw, at, yaw * Mth.DEG_TO_RAD + (i + 0.55F * seed[21 - i]) * Mth.TWO_PI / 11, 2.0F * s, (3.6F + 3.4F * seed[i + 5]) * s, 8.2F * big * s, 1.05F * big * s, up, fall, er);
            }
        });
        Mizu.crown(c, at, UP, 3.4F * s, 9, false);
        mouth(c, at, 2.5F * s, pour, 13);
        surge(c, at, g, 17F * s, 24, 3.4F * s);
        c.after(5, () -> surge(c, at, g, 11.5F * s, 20, 2.1F * s));
        // 泥を巻いた黒い水煙が立ち、外は白い霧に変わる
        FxRamp silt = FxRamp.stops(0F, 0x0A1420, 0.35F, 0x23404F, 0.65F, 0x6E929B, 1F, 0xD5E4E2);
        c.emit("smoke_billow").ramp(silt).matte().soft(1).at(at.add(0, 1.0, 0)).ring(3.2F * s, 1.2F).outward().speed(0.22F, 0.42F).lift(0.16F).drag(0.88F).life(26, 42).size(1.5F * s, 3.1F * s).sizeCurve(Curve.of(0, 0.35F, 0.3F, 1, 1, 1.35F)).heat(Curve.of(0, 0.5F, 1, 1.0F)).alpha(0.80F, Curve.PUFF).erode(Curve.of(0, 0, 0.45F, 0.12F, 1, 1)).rotation(-50, 50).burst(11);
        Mizu.drops(c, 0.13F).at(at.add(0, 0.4, 0)).sphere(2.2F * s).dir(UP, 42).speed(0.7F, 1.6F).life(26, 44).streak(0.3F).burst(80);
        Mizu.beads(c, 0.22F).at(at.add(0, 0.4, 0)).sphere(2.0F * s).dir(UP, 34).speed(0.6F, 1.2F).burst(28);
        c.debris(at.add(0, 0.4, 0), UP, 0.8F, 0.95F, 46, 0.34F);
        Mizu.wet(c, at, UP, 9F * s, 280);
        c.draw(12, (d, t, age) -> d.warpRing(at.add(0, 1.6, 0), 24 * s, t, 0.20F, 2.2F * (1 - t)));
        c.draw(4, 12, (d, t, age) -> d.warpRing(at.add(0, 1.2, 0), 15 * s, t, 0.16F, 1.4F * (1 - t)));
        c.light(20, 0x9CD6EC, 1.5F, 11);
        FxScreen.shake(1.3F, 24, at, 50);
        float near = FxScreen.near(at, 40);
        if (near > 0.2F) {
            FxScreen.impact(1, false);
            FxScreen.radialBlur(0.40F * near, 10);
            FxScreen.chroma(0.5F * near, 9);
        }
    }

    /** 一本の潮。根元から跳ね上がり、先が爪に裂けて外へ垂れる。断面は丸く、筋は先へ向かって走る */
    static void tongue(FxDraw d, FxStyle water, FxStyle claw, Vec3 at, float an, float r0, float reach, float high, float wide, float up, float fall, float er) {
        float sx = Mth.cos(an), sz = -Mth.sin(an), fx = Mth.sin(an), fz = Mth.cos(an);
        FxDraw.Cloth path = (u, v, o) -> {
            float t = u * up, r = r0 + reach * (0.25F * t + 0.75F * t * t) * (1 + 0.35F * fall), y = high * (1.95F * t - (1.05F + 0.95F * fall) * t * t), w = wide * (0.95F * (float) Math.pow(1 - u, 0.75) + 0.30F) * (1 + 0.12F * Mth.sin(u * 13 + an * 3)), ph = (v - 0.5F) * 4.4F;
            float off = w * Mth.sin(ph), back = w * 0.75F * Mth.cos(ph);
            o.set(fx * (r + back) + sx * off, y + 0.35F * back, fz * (r + back) + sz * off);
            o.heat = (0.52F + 0.60F * u) * (0.66F + 0.50F * Math.max(0, Mth.cos(ph)));
        };
        d.at(at).cloth(water.erode(er), 16, 8, path);
        // 両脇と先から千切れる泡の爪
        for (int k = -1; k <= 1; k += 2) {
            int side = k;
            d.at(at).cloth(claw.erode(er), 18, 4, (u, v, o) -> {
                float q = 0.22F + 0.78F * u;
                path.at(q, side < 0 ? 0.24F : 0.76F, o);
                float w = wide * (0.65F + 0.75F * u) * v;
                o.x += sx * side * w * 0.95F + fx * w * 0.35F;
                o.z += sz * side * w * 0.95F + fz * w * 0.35F;
                o.y += w * (0.42F - 0.85F * v);
                o.heat = 1;
            });
        }
    }

    /** 走りながら前へ巻く波の輪 */
    static void surge(FxContext c, Vec3 at, FxGround g, float reach, int life, float high) {
        int n = Math.round(reach * 1.7F);
        float wob = c.rand(0, 6.28F);
        FxStyle wall = Mizu.lines(0.9F, Math.round(n * 0.5F), -0.06F, 0).ramp(RYUU).alpha(0.97F).lit(0.35F).edgeSoft(0), rim = Mizu.claws(n, 0.008F), rim2 = Mizu.claws(n - 3, -0.008F).heat(0.86F), wash = Mizu.claws(n, -0.005F).lit(0.4F);
        c.draw(life + 6, (d, t, age) -> {
            float k = CoreCurve.out((age + 0.7F) / life), run = 1.8F + (reach - 1.8F) * k, h = high * CoreCurve.back((age + 1) / 4.5F) * (float) Math.pow(1 - CoreCurve.clamp(age / (life + 2F)), 0.8), er = CoreCurve.smooth((age - life * 0.42F) / (life * 0.62F));
            // 背はなだらかに登り、前の面は根元からえぐれて波頭へ立つ
            for (int f = 0; f < 2; f++) {
                boolean front = f == 1;
                d.at(at).cloth(wall.erode(er), 9, 72, (u, v, o) -> {
                    float an = v * Mth.TWO_PI + (front ? -0.05F : 0.10F) * u, p = 1 + 0.16F * Mth.sin(5 * an + wob) + 0.08F * Mth.sin(11 * an - wob), crest = run * (1 + 0.03F * Mth.sin(5 * an + wob)) + 0.42F;
                    float r = Math.max(0.3F, front ? crest + 0.30F * h * (1 - u) - 0.42F * h * Mth.sin(Mth.PI * (float) Math.pow(u, 0.8)) : crest - (1.6F + 0.75F * h) * (1 - u));
                    o.set(Mth.sin(an) * r, ground(g, at, an, r) + h * p * (float) Math.pow(u, front ? 1.15 : 1.5) + 0.05F, Mth.cos(an) * r);
                    o.heat = front ? 0.34F + 0.80F * u * u : 0.50F + 0.74F * u;
                });
            }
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

    static float ground(FxGround g, Vec3 at, float an, float r) {
        return (float) Mth.clamp(g.height(at.x + Mth.sin(an) * r, at.z + Mth.cos(an) * r) - at.y, -3, 3);
    }

    /** 尾が消えた後、地の底から返る潮。にわか雨が残る */
    private static void geyser(FxContext c) {
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, 10);
        float yaw = c.rand(0, 360);
        float s = 0.55F + 0.45F * Math.min(1, c.param(0, 1) * 1.4F);
        float[] seed = new float[14];
        for (int i = 0; i < seed.length; i++) seed[i] = c.random.nextFloat();
        FxStyle rope = Mizu.lines(1.7F, 0.8F, -0.10F, 0).ramp(RYUU).lit(0.35F).edge(0.02F, 0.08F), claw = Mizu.claws(3, -0.04F);
        // 真ん中の一本が天を突き、五本が遅れて五弁に折れる
        c.draw(34, (d, t, age) -> {
            for (int i = 0; i < 6; i++) {
                boolean mid = i == 5;
                float late = age - (mid ? 0 : 1.5F + 2.2F * seed[i]), up = CoreCurve.back((late + 0.8F) / 6F), fall = CoreCurve.in((late - 9) / 18F), er = CoreCurve.smooth((late - 13) / 16F);
                if (up <= 0 || er >= 1) continue;
                tongue(d, rope, claw, at.add(0, -1.4, 0), yaw * Mth.DEG_TO_RAD + age * 0.035F + i * Mth.TWO_PI / 5, mid ? 0 : 1.0F * s, (mid ? 1.4F : 4.2F + 1.6F * seed[i + 6]) * s, (mid ? 17F : 10.5F + 2.5F * seed[i]) * s, (mid ? 1.75F : 1.25F) * s, up, fall, er);
            }
        });
        Mizu.crown(c, at, UP, 4.4F * s, 10, false);
        Mizu.drops(c, 0.11F).streak(0.3F).at(at).sphere(1.8F * s).dir(UP, 16).speed(0.8F, 1.45F).life(28, 46).burst(56);
        Mizu.haze(c, 2.6F * s).at(at.add(0, 0.8, 0)).ring(3.0F * s, 0.9F).outward().speed(0.12F, 0.26F).lift(0.04F).burst(7);
        if (c.param(0, 1) > 0.6F) c.after(20, () -> rainbow(c, at));
        // にわか雨。落ちた所に波紋
        Mizu.drops(c, 0.07F).at(at.add(0, 12, 0)).ring(5.5F, 5.5F).dir(new Vec3(0, -1, 0), 4).speed(0.25F, 0.4F).life(30, 46).streak(1.3F).after(5).rate(5, 44);
        for (int i = 0; i < 16; i++) {
            float an = c.rand(0, 6.28F), r = Mth.sqrt(c.random.nextFloat()) * 9;
            double x = at.x + Mth.sin(an) * r, z = at.z + Mth.cos(an) * r;
            Mizu.ripple(c, new Vec3(x, g.height(x, z) + 0.18, z), c.rand(0.5F, 1.1F), 14 + i * 3, 18);
        }
        FxScreen.shake(0.7F, 14, at, 34);
    }

    /** 雨上がりの虹。古くから虹は天へ帰る龍の姿とされた。龍の通った空を、端から端へ渡って消える */
    private static void rainbow(FxContext c, Vec3 at) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), n = new Vec3(eye.x - at.x, 0, eye.z - at.z);
        Vec3 to = n.lengthSqr() < 4 ? c.dir.scale(-1) : n.normalize(), side = new Vec3(-to.z, 0, to.x), mid = at.add(to.scale(-13)).add(0, -2.5, 0);
        FxStyle band = FxStyle.tile("noise").uvA(5, 0.6F).scrollA(0.002F, 0).calm(0.88F).ramp(NIJI).glow(0.45F).bloom(0.1F).lit(0).edge(0.06F, 0.30F).edgeSoft(0.2F).soft(1.5F);
        float dir = c.random.nextBoolean() ? 1 : -1;
        c.draw(110, (d, t, age) -> {
            float run = CoreCurve.smooth(age / 26F) * 1.25F, out = CoreCurve.smooth((age - 62) / 46F) * 1.25F, breath = 0.62F * Mth.clamp(age / 12F, 0, 1) * (1 - 0.35F * CoreCurve.clamp((age - 70) / 40F));
            d.at(mid).cloth(band, 56, 8, (u, v, o) -> {
                float a = Mth.PI * u, r = 13F + 2.7F * v;
                o.set((float) side.x * Mth.cos(a) * r * dir, Mth.sin(a) * r, (float) side.z * Mth.cos(a) * r * dir);
                o.heat = v;
                o.alpha = breath * CoreCurve.smooth(Mth.sin(a) * 2.6F);
                o.erode = Math.max(CoreCurve.clamp((u - run) * 5 + 1), CoreCurve.clamp((out - u) * 4));
            });
        });
    }
}
