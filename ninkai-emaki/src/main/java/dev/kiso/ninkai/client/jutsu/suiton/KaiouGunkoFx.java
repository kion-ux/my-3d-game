package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.camera.CutList;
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
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.suiton.KaiouGunko;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 海の太鼓に呼ばれ、月夜の海を割って跳ぶ六頭の鯱。皇（一頭だけ倍の大きさ）が満月を横切る。
 * 流れ: 柏手(3) → 足元から海が湧いて丘になり、外縁の大波が沖へ走って見渡すかぎりの海になる(4-34) → 太鼓が一打ちごとに輪の波を走らせる → 術者は水柱の上 → 皇が月の前を跳ぶ(21-55) → 六頭が一列になって術者を跳び越える(54-114) → 群れの狩りと二度目の渡り(-240) → 海が一点へ引く(18) → 六頭が螺旋に昇る巨大な水柱
 * 見せ場: 三人称は、水柱に立つ術者の上に架かる六頭の弧と、その奥の満月。一人称は、足元の爪の縁と、頭上いっぱいに跳ぶ白い腹。
 */
final class KaiouGunkoFx {
    /** 月夜。天は藍を煮詰めた黒、地平だけ月明かりの浅葱 */
    private static final SkyTone TSUKIYO = SkyTone.of(0x040A1C, 0x0F2C54, 0x4F8696).cloud(0.30F, 0x0B1B34, 0x9DC2C4).stars(0.75F).glow(0xE9E0BE, 0.45F).land(0x8FB4C4, 0.50F, 0.12F).dim(0.42F).haze(0.10F);
    private static final Kage GEKKOU = Kage.of(0xEFE6C6, 0x050D22, 0x2C7C96, 2).flip(1);
    private static final FxRamp TSUKI = FxRamp.stops(0F, 0xB9A877, 0.30F, 0xD9C99A, 0.55F, 0xF0E5C0, 0.8F, 0xFBF5DF, 1F, 0xFFFDF2);
    private static final FxRamp KUMO = FxRamp.stops(0F, 0x0A1A36, 0.4F, 0x18355E, 0.7F, 0x3E6E8C, 1F, 0xB9D3CE);
    /** 鯱の体。黒い背は深い海の色、白い腹と目の後ろの斑は泡の白 */
    private static final FxRamp SHACHI = FxRamp.stops(0F, 0x01040F, 0.20F, 0x040E28, 0.35F, 0x0B2A58, 0.43F, 0x4E9EBE, 0.52F, 0xCDEBE8, 0.62F, 0xF5FBF4, 1F, 0xFFFFFF);

    private static final List<Umi> SEAS = new ArrayList<>();

    /** 直前の合図の場所と、その時に昇った月。海が照り返しの道を引くために読む */
    private static Vec3 called = Vec3.ZERO, risen = Vec3.ZERO;

    private KaiouGunkoFx() {}

    static void register() {
        FxRegistry.register("suiton/kaiou_gunko/call", KaiouGunkoFx::call);
        FxRegistry.register("suiton/kaiou_gunko/bite", KaiouGunkoFx::bite);
        FxRegistry.register("suiton/kaiou_gunko/column", KaiouGunkoFx::column);
        FxRegistry.registerEntity("suiton/kaiou_gunko/umi", (JutsuZone e) -> new Umi(e));
        FxRegistry.registerEntity("suiton/kaiou_gunko/shachi", (JutsuSerpent e) -> new Shachi(e));
    }

    @Nullable
    private static Umi sea(Vec3 p) {
        SEAS.removeIf(Umi::gone);
        Umi best = null;
        double near = 40 * 40;
        for (Umi u : SEAS) {
            double d = u.at.distanceToSqr(p);
            if (d < near) {
                near = d;
                best = u;
            }
        }
        return best;
    }

    private static Vec3 moon(Vec3 home, Vec3 f) {
        return home.add(f.scale(74)).add(0, 40, 0);
    }

    // ------------------------------------------------------------ 合図と舞台

    private static void call(FxContext c) {
        float k = c.param(0, 1);
        boolean open = k > 0.7F;
        Vec3 home = c.pos, f = c.dir, right = new Vec3(-f.z, 0, f.x), moon = moon(home, f);
        if (open) {
            called = home;
            risen = moon;
            Stage.sky(home, 150, TSUKIYO, 7, KaiouGunko.RISE + KaiouGunko.LIFE + KaiouGunko.DRAW + 26, 40).glowAt(moon);
            Stage.shine(() -> moon, 130, 0xE6E0C4, 0.75F, 10, KaiouGunko.LIFE, 40);
            FxStyle disc = FxStyle.tile("noise").uvA(0.40F, 0.40F).calm(0.72F).ramp(TSUKI).glow(0.45F).bloom(0.35F).lit(0).soft(0).edgeSoft(0.02F), cloud = FxStyle.sprite("suyari").ramp(KUMO).heat(0.8F).glow(0).bloom(0).lit(0).soft(0);
            c.draw(KaiouGunko.LIFE + 60, (d, t, age) -> {
                float in = CoreCurve.smooth((age - 3) / 12F), out = CoreCurve.smooth((age - KaiouGunko.LIFE - 34) / 24F), r = 17F;
                Vec3 p = moon.add(0, -5 * (1 - in), 0);
                d.at(p).faceCamera().cloth(disc.alpha(in * (1 - out)), 26, 26, (u, v, o) -> {
                    float x = u * 2 - 1, y = v * 2 - 1;
                    o.set(x * Mth.sqrt(1 - y * y * 0.5F) * r, y * Mth.sqrt(1 - x * x * 0.5F) * r, 0);
                });
                // 月を横切る、すやり霞の細い雲
                for (int i = 0; i < 3; i++) d.at(p).faceCamera().move((i - 1) * 7 + age * 0.012F, -6.5F + i * 4.6F, 0.6F + i * 0.2F).quad(cloud.frame(i).alpha(0.92F * in * (1 - out)), 38 - i * 6, 5.5F - i);
            });
        }
        // 柏手: 輪になった水が手から弾け、足元の地に波紋が走る
        Vec3 hands = home.add(0, 1.35, 0).add(f.scale(0.5));
        c.after(2, () -> {
            c.draw(9, (d, t, age) -> d.warpRing(hands, 7, t, 0.22F, 1.3F * (1 - t)));
            Mizu.drops(c, 0.045F).at(hands).ring(0.15F, 0.05F).outward().speed(0.20F, 0.42F).life(10, 18).streak(0.8F).burst(26);
            for (int i = 0; i < 3; i++) Mizu.ripple(c, home.add(0, 0.05, 0), 3.0F + 3.2F * i, i * 2, 14);
            FxScreen.shake(0.35F, 6, home, 20);
        });
        if (!open || !(c.entity() instanceof LivingEntity e)) return;
        Supplier<Vec3> king = () -> {
            Umi u = sea(home);
            return u == null || u.king == null || u.king.isRemoved() ? home.add(f.scale(9)).add(0, 9, 0) : u.king.position();
        };
        CutList cuts = CutList.of(e, JutsuRank.S);
        // 一枚目: 低い正面。柏手が鳴り、足元が沸き、体が持ち上がり始める
        cuts.cut(12).from(cuts.me(-1.9, 0.6, 3.6)).to(cuts.me(-2.6, 0.2, 5.0)).look(cuts.me(0, 1.4, 0)).lookTo(cuts.me(0, 2.2, 0)).roll(3, -2).fov(0.04F, 0.20F);
        // 二枚目: 沖から見下ろす。大波が足元を抜けて、見渡すかぎりが海になる
        int s = cuts.side(home.add(0, 3, 0), 30, 9, -14);
        Vec3 r = right.scale(s);
        cuts.cut(13).from(CutList.at(home.add(r.scale(27)).add(f.scale(-18)).add(0, 7, 0))).to(CutList.at(home.add(r.scale(36)).add(f.scale(-26)).add(0, 15, 0))).look(CutList.at(home.add(0, 3, 0))).lookTo(CutList.at(home.add(0, 4, 0))).fov(0.22F, 0.12F).roll(-3, 0).free().wipe(Sakuga.Wipe.HIKARI, 6, 0xBFE8F0);
        // 三枚目: 決めの一枚。水柱に立つ背中の向こう、皇が月を横切る
        cuts.cut(29).from(cuts.me(-2.4, -0.4, -9.0)).to(cuts.me(-1.6, -0.9, -11.5)).look(cuts.me(0.8, 3.2, 6)).lookTo(cuts.me(-0.4, 3.6, 6)).fov(0.10F, 0.16F).roll(2, -2).ease(CutList::linear).free().wipe(Sakuga.Wipe.SUMI, 9, 0xE6E0C4);
        // 四枚目: 引き。太鼓の連打とともに、六頭が一列の弧になって術者の頭上を渡る
        cuts.cut(33).from(cuts.me(1.5, -1.2, -17)).to(cuts.me(0.1, -2.6, -20.5)).look(cuts.me(-1, 3.4, 4)).lookTo(cuts.me(0.5, 4.6, 4)).fov(0.14F, 0.20F).roll(-2, 2).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 8, 0x1D5F84);
        // 五枚目: 術者のすぐ後ろから真上を仰ぐ。腹を見せた群れが頭上を越える
        cuts.cut(24).from(cuts.me(1.3, 0.5, -3.0)).to(cuts.me(0.9, 0.3, -3.9)).look(cuts.me(0, 8.5, 5)).lookTo(cuts.me(0.3, 7.5, 6)).fov(0.18F, 0.26F).roll(6, -3).ease(CutList::linear).free().wipe(Sakuga.Wipe.KIRI, 6, 0xDDF6FF);
        int b = KaiouGunko.RISE + KaiouGunko.BREACH, w = KaiouGunko.RISE + KaiouGunko.ROW1;
        cuts.gaze(3, 4, () -> home.add(f.scale(4)), 0.35F, 0, -0.1F).gaze(KaiouGunko.RISE + 4, 8, () -> moon, 0.45F, -2, 0.3F).gaze(b + 4, 8, king, 0.80F, 3, 0).gaze(b + 20, 9, king, 0.65F, 0, 0).gaze(w + 4, 10, () -> home.add(f.scale(7)).add(0, 17.5, 0), 0.80F, -3, 0.2F).gaze(w + 50, 12, null, 0);
        cuts.out(10).play();
    }

    // ------------------------------------------------------------ 海の丘

    private static final class Umi extends BodyFx<JutsuZone> implements Suimen.Sea {
        private static final int RING = 60;
        private final Vec3 at;
        private final FxGround g;
        private final float k, seed;
        private final FxStyle deep = FxStyle.tile("nami", "noise").uvA(14, 2.6F).scrollA(0.004F, -0.010F).uvB(9, 2).scrollB(-0.004F, 0.003F).warp(0.20F).calm(0.40F).ramp(SuiryuuShoutenFx.RYUU).glow(0).bloom(0).refract().alpha(0.93F).lit(0.42F).edgeSoft(0).soft(0.10F);
        private final FxStyle foam = FxStyle.tile("nami").uvA(14, 2.6F).scrollA(0.004F, -0.010F).ramp(Mizu.AI).heat(1.4F).glow(0).bloom(0).lit(0.4F).edgeSoft(0).soft(0.03F);
        private final FxStyle rope = Mizu.lines(1.8F, 5, -0.07F, 0.004F).ramp(SuiryuuShoutenFx.RYUU).calm(0.45F).lit(0.35F).edge(0.05F, 0), rope2 = Mizu.lines(1.8F, 5, -0.07F, 0.004F).heat(1.3F), lid = Mizu.claws(9, 0.010F), lid2 = Mizu.claws(7, -0.013F).heat(0.88F), skirt = Mizu.claws(13, -0.009F), top = Mizu.lines(3, 2.4F, 0.02F, 0.01F).ramp(SuiryuuShoutenFx.RYUU).calm(0.40F).heat(0.80F).lit(0.4F).edgeSoft(0);
        private final Ohnami wave;
        private final Ohnami.Line line = this::edge;
        @Nullable JutsuSerpent king;
        /** 沖。丘のまわりを見渡すかぎりの海に変える */
        private static final int SPOKE = 112, ROWS = 40;
        private final boolean wide;
        private final Oki oki;
        private final FxStyle okiDeep = FxStyle.tile("nami", "noise").uvA(30, 6).scrollA(0.002F, -0.006F).uvB(19, 5).scrollB(-0.003F, 0.002F).warp(0.24F).calm(0.45F).ramp(SuiryuuShoutenFx.RYUU).glow(0).bloom(0).alpha(0.985F).lit(0.42F).edgeSoft(0).soft(0.10F);
        private final FxStyle okiFoam = FxStyle.tile("nami").uvA(30, 6).scrollA(0.002F, -0.006F).ramp(Mizu.AI).heat(1.4F).glow(0).bloom(0).lit(0.4F).edgeSoft(0).soft(0.03F);
        private final FxStyle hem = Mizu.claws(58, 0.003F).lit(0.4F), hem2 = Mizu.claws(41, -0.004F).heat(0.88F).lit(0.4F);
        /** 月の道。水面に砕けて、見る人の足元まで届く照り返し */
        private final FxStyle road = FxStyle.tile("nami").uvA(2.2F, 15).scrollA(0.012F, -0.020F).ramp(TSUKI).heat(1.05F).glow(0.55F).bloom(0.25F).lit(0).edgeSoft(0).soft(0.05F);
        private final Vec3 moon;
        private final Ohnami front = new Ohnami(96, Mth.TWO_PI * 38, 4.0F, true);
        private final Ohnami.Line frontLine = this::front;
        private float a, open, draw, reach, ebb, duck, duckO, fade, far;
        private Vec3 stand, standO;

        Umi(JutsuZone e) {
            super(e);
            at = e.position();
            k = e.fxParam();
            seed = (e.seed() & 255) * 0.2F;
            g = FxGround.around(c.level, at, 23);
            wide = k > 0.7F;
            moon = called.distanceToSqr(at) < 100 ? risen : null;
            oki = wide ? new Oki(c.level, at) : null;
            wave = new Ohnami(RING, Mth.TWO_PI * 15.5F, 3.9F, true);
            stand = standO = e.owner() == null ? at : e.owner().position();
            SEAS.add(this);
            Suimen.add(this);
            LoopSound.follow(e, "suiton.kaiou_gunko.loop", 2.2F, () -> !e.ending() && age < KaiouGunko.LIFE).fade(14, 24);
        }

        @Override public boolean gone() { return e.isRemoved(); }

        private void calc(float partial) {
            a = age + partial;
            open = KaiouGunko.open(a);
            draw = KaiouGunko.draw(a);
            reach = KaiouGunko.reach(open, draw);
            far = wide ? KaiouGunko.far(a, draw) : reach;
            ebb = CoreCurve.clamp((a - KaiouGunko.LIFE - KaiouGunko.DRAW - 6) / (KaiouGunko.COLUMN - 6F));
            fade = Math.max(e.fade(partial), CoreCurve.smooth((a - KaiouGunko.LIFE - KaiouGunko.DRAW - 8) / 18F));
        }

        /** うねりを含んだ海面（at から） */
        private float top(float an, float r) {
            float s = open * k * (1 - 0.5F * draw), out = Math.min(1, r / 4F);
            return KaiouGunko.level(r / KaiouGunko.RADIUS, open * k, draw) * (1 - ebb)
                + s * out * (0.24F * Mth.sin(r * 0.95F - a * 0.17F + 0.9F * Mth.sin(an * 2 + seed)) + 0.13F * Mth.sin(an * 5 + r * 0.5F + a * 0.09F) + 0.55F * ring(r));
        }

        /** 太鼓の一打ちごとに、中心から沖へ走る輪の波。峰で 1 */
        private float ring(float r) {
            float sum = 0;
            int last = Mth.floor((a - KaiouGunko.BEAT0) / KaiouGunko.BEAT);
            for (int i = last; i > last - 2 && i >= 0; i--) {
                int tb = KaiouGunko.BEAT0 + i * KaiouGunko.BEAT;
                if (!KaiouGunko.beat(tb)) continue;
                float dt = a - tb, at = 1.5F + 1.75F * dt, w = (r - at) / (1.15F + 0.025F * at);
                if (Math.abs(w) < 3) sum += (float) Math.exp(-w * w) * (1 - CoreCurve.smooth((at - 24) / 36F));
            }
            return sum;
        }

        /** 打った直後に 1、すぐ静まる */
        private float pulse() {
            float dt = a - KaiouGunko.BEAT0;
            return dt < 0 || a > KaiouGunko.LIFE - 6 ? 0 : (float) Math.exp(-(dt % KaiouGunko.BEAT) / 3.2F);
        }

        private float swell(float x, float z) {
            return 0.36F * Mth.sin(x * 0.31F + z * 0.13F - a * 0.10F + seed) + 0.27F * Mth.sin(z * 0.38F - x * 0.21F + a * 0.075F) + 0.15F * Mth.sin((x + z) * 0.72F - a * 0.16F);
        }

        /** 沖の海面（at から）。低い土地では地に沿って下り、高い土地は島になって残る */
        private float okiTop(float x, float z, float r, float beat) {
            float s = open * k * (1 - ebb), w = swell(x, z), y = KaiouGunko.off(r, open * k, draw) * (1 - ebb) + s * (w * CoreCurve.smooth((r - reach + 2) / 5F) + 1.15F * beat);
            return Math.min(y, oki.ground(x, z) + 1.2F + 0.5F * s * w + beat);
        }

        float surface(Vec3 p) {
            double x = p.x - at.x, z = p.z - at.z;
            float r = (float) Math.sqrt(x * x + z * z);
            return (float) at.y + (wide && r > reach ? okiTop((float) x, (float) z, r, ring(r)) : top((float) Mth.atan2(x, z), r));
        }

        boolean holds(Vec3 p) {
            return fade < 0.3F && p.subtract(at).horizontalDistance() < Math.max(reach, far - 2);
        }

        private float roam() {
            return wide ? Math.max(reach, Math.min(far - 4, KaiouGunko.ROAM)) : reach;
        }

        private float pillar() {
            return KaiouGunko.PILLAR * CoreCurve.back((a - 1) / 13F) * k * (1 - ebb);
        }

        @Override
        public double top(Player who) {
            if (!Suimen.mine(e.getOwner(), who) || e.ending() || a < 1) return Double.NaN;
            Vec3 d = who.position().subtract(at);
            double r = d.horizontalDistance();
            calc(0);
            if (r > roam() - 0.4) return Double.NaN;
            float y = (wide && r > KaiouGunko.RADIUS ? Math.min(KaiouGunko.off((float) r, open * k, draw), oki.ground((float) d.x, (float) d.z) + 1.2F) : KaiouGunko.level((float) (r / KaiouGunko.RADIUS), open * k, draw)) * (1 - ebb) + pillar() * (1 - duck);
            return ebb > 0.97F ? Double.NaN : at.y + y;
        }

        @Override
        protected void update() {
            calc(1);
            standO = stand;
            duckO = duck;
            if (e.getOwner() instanceof LivingEntity w && w.isAlive()) {
                stand = w.position();
                duck = Mth.lerp(0.18F, duck, w.isShiftKeyDown() ? 1 : 0);
            }
            if (age < 16) {
                // 沸き上がる: 縁の外へ潮が跳ねる
                Mizu.drops(c, 0.12F).at(at.add(0, 0.6, 0)).ring(reach, 0.8F).outward().speed(0.25F, 0.6F).lift(0.30F).life(18, 30).streak(0.5F).burst(16);
                if (age % 2 == 0) Mizu.haze(c, 2.0F).at(at.add(0, 0.8, 0)).ring(reach, 0.8F).outward().speed(0.12F, 0.3F).lift(0.08F).burst(4);
                if (age % 3 == 1) for (int i = 0; i < 3; i++) {
                    float an = c.rand(0, 6.28F);
                    c.debris(at.add(Mth.sin(an) * reach, 0.4, Mth.cos(an) * reach), new Vec3(Mth.sin(an), 0.9, Mth.cos(an)), 0.6F, 0.6F, 5, 0.32F);
                }
            } else if (ebb <= 0) {
                float an = c.rand(0, 6.28F);
                Vec3 p = at.add(Mth.sin(an) * (reach + 1), 1.6 + 1.4 * draw, Mth.cos(an) * (reach + 1));
                Mizu.drops(c, 0.08F).at(p).sphere(0.9F).dir(new Vec3(Mth.sin(an), 0.7, Mth.cos(an)), 45).speed(0.10F, 0.34F).life(14, 24).burst(4);
                if (age % 4 == 0) Mizu.haze(c, 1.4F).at(p).sphere(0.8F).dir(Mizu.UP, 50).speed(0.05F, 0.12F).burst(1);
            }
            if (age == 0) {
                FxScreen.shake(1.0F, 26, at, 50);
                c.draw(12, (d, t, y) -> d.warpRing(at.add(0, 1.2, 0), 26, t, 0.16F, 1.8F * (1 - t)));
            }
            if (KaiouGunko.beat(age)) {
                FxScreen.shake(0.28F, 7, at, 40);
                // 打たれた水面が輪になって跳ねる
                Vec3 p = new Vec3(stand.x, surface(stand) + 0.3, stand.z);
                Mizu.drops(c, 0.09F).at(p).ring(3.0F, 0.4F).outward().speed(0.22F, 0.42F).lift(0.30F).life(16, 26).streak(0.4F).burst(26);
                if (wide) for (int i = 0; i < 5; i++) {
                    float an = c.rand(0, 6.28F), r = reach + c.rand(3, 22);
                    Vec3 q = at.add(Mth.sin(an) * r, 0, Mth.cos(an) * r);
                    c.after(Math.round((r - 1.5F) / 1.75F), () -> {
                        if (!gone()) Mizu.drops(c, 0.10F).at(new Vec3(q.x, surface(q) + 0.2, q.z)).sphere(1.2F).dir(new Vec3(Mth.sin(an), 1.2, Mth.cos(an)), 40).speed(0.15F, 0.42F).life(16, 28).burst(7);
                    });
                }
            }
            if (wide && age > 4 && age < 34) {
                // 沖へ走る波頭の飛沫
                Mizu.drops(c, 0.15F).at(at.add(0, 2.2, 0)).ring(far, 1.2F).outward().speed(0.3F, 0.6F).lift(0.22F).life(16, 28).streak(0.5F).burst(16);
                if (age % 2 == 0) Mizu.haze(c, 2.8F).at(at.add(0, 1.4, 0)).ring(far, 1.2F).outward().speed(0.15F, 0.3F).lift(0.05F).burst(5);
            }
            if (age == 1) Mizu.wet(c, at, Mizu.UP, 14, KaiouGunko.LIFE + 260);
            // 柱の根の沸き立ち
            if (stand != null && ebb <= 0 && age > 6 && age % 2 == 0 && duck < 0.6F) Mizu.drops(c, 0.06F).at(new Vec3(stand.x, surface(stand) + 0.2, stand.z)).ring(1.8F, 0.3F).outward().speed(0.06F, 0.18F).lift(0.14F).life(10, 18).burst(4);
            if (age == KaiouGunko.LIFE) finale();
            if (draw > 0 && ebb <= 0) {
                Mizu.drops(c, 0.10F).at(at.add(0, 1.4, 0)).ring(reach + 5, 2.5F).inward().speed(0.5F, 1.0F).orbit(Mizu.UP, 12).gravity(0).life(8, 12).streak(1.0F).burst(16);
                if (age % 4 == 0) FxScreen.shake(0.4F, 8, at, 40);
            }
        }

        /** 海が引き始める。終わりのカットもここで組む */
        private void finale() {
            c.after(KaiouGunko.DRAW - 1, () -> {
                if (!c.mine() || e.ending()) return;
                Stage.hush(4);
                Sakuga.hold(3, 0.06F);
            });
            if (k <= 0.7F || !(e.getOwner() instanceof LivingEntity w) || !w.isAlive()) return;
            Vec3 f = Vec3.directionFromRotation(0, w.getYHeadRot()), r = new Vec3(-f.z, 0, f.x);
            CutList cuts = CutList.of(w, JutsuRank.S);
            int s = cuts.side(at.add(0, 8, 0), 18, 4, -30);
            r = r.scale(s);
            cuts.cut(20).from(CutList.at(at.add(r.scale(9)).add(f.scale(-11)).add(0, 13, 0))).to(CutList.at(at.add(r.scale(7)).add(f.scale(-9)).add(0, 11, 0))).look(CutList.at(at.add(0, 3, 0))).fov(0.10F, 0.28F).roll(-4, 5).free();
            // 天を突く柱の天辺まで入る引き
            cuts.cut(30).from(CutList.at(at.add(r.scale(15)).add(f.scale(-26)).add(0, 3.0, 0))).to(CutList.at(at.add(r.scale(22)).add(f.scale(-38)).add(0, 5.0, 0))).look(CutList.at(at.add(0, 11, 0))).lookTo(CutList.at(at.add(0, 15.5, 0))).fov(0.24F, 0.12F).roll(2, 0).free().wipe(Sakuga.Wipe.KIRI, 6, 0xDDF6FF);
            cuts.gaze(2, 8, () -> at.add(f.scale(5)).add(0, 1, 0), 0.6F, 0, -0.2F).gaze(KaiouGunko.DRAW + 4, 6, () -> at.add(f.scale(6)).add(0, 24, 0), 0.75F, 3, 0.8F).gaze(KaiouGunko.DRAW + 24, 14, null, 0);
            cuts.out(10).play();
        }

        /** 外縁の大波。湧いた時は背丈の三倍で外へ崩れ、あとは低い巻き波が輪を巡る。引く時は中心へ向き直って立つ */
        private void edge(float v, Ohnami.Edge o) {
            float an = v * Mth.TWO_PI, turn = Mth.lerp(CoreCurve.smooth((a - KaiouGunko.LIFE) / 5F), 1, -1), wob = 0.7F * Mth.sin(an * 3 + seed) + 0.45F * Mth.sin(an * 7 - seed + a * 0.02F), r = Math.max(1.5F, reach - 0.8F + wob * open);
            float sx = Mth.sin(an), sz = Mth.cos(an);
            // 所ごとに遅れて立ち、遅れて崩れる。揃うと桶の縁に見える
            float late = 2.2F + 1.4F * Mth.sin(an * 3 - seed) + 0.8F * Mth.sin(an * 7 + seed), burst = CoreCurve.out((a - 0.6F * late) / 7F) * (1 - CoreCurve.smooth((a - 9 - 1.6F * late) / 12F)), roll = 0.5F + 0.5F * Mth.sin(an * 4 + seed - a * 0.055F), roll2 = 0.5F + 0.5F * Mth.sin(an * 9 + a * 0.035F);
            o.fx = sx * turn;
            o.fz = sz * turn;
            o.x = sx * r;
            o.z = sz * r;
            float lay = Math.max(SuiryuuShoutenFx.ground(g, at, an, r), -3), sea = wide ? CoreCurve.smooth((a - 12) / 10F) * (1 - draw) : 0;
            o.y = sea <= 0 ? lay : Mth.lerp(sea, lay, Math.max(lay, okiTop(o.x, o.z, r, 0) - 0.5F));
            o.high = (6.2F * burst * (0.74F + 0.18F * Mth.sin(an * 5 + seed) + 0.14F * Mth.sin(an * 11 - seed)) + (1 - burst) * (0.75F + 2.7F * roll * roll * roll + 0.55F * roll2) * (1 - 0.35F * sea) * open + 3.0F * draw) * Math.max(0.35F, k) * (1 - fade);
            o.curl = Mth.clamp(Mth.lerp(burst, 0.25F + 0.85F * roll, (a - 5) / 8F), 0, 1.1F);
            o.lift = Math.max(0, turn) * 1.1F * open * k;
            o.tail = Mth.lerp(CoreCurve.smooth((a - KaiouGunko.LIFE) / 5F), 0.75F, 0.22F);
            o.fan = 0.22F * Mth.sin(an * 9 + seed);
        }

        /** 沖へ走る波頭。引く時は丘へ向かって駆け戻る */
        private void front(float v, Ohnami.Edge o) {
            float an = v * Mth.TWO_PI, turn = Mth.lerp(CoreCurve.smooth((a - KaiouGunko.LIFE) / 5F), 1, -1), r = far - 1.5F + 1.6F * Mth.sin(an * 5 + seed) + 0.8F * Mth.sin(an * 13 - seed), sx = Mth.sin(an), sz = Mth.cos(an);
            o.fx = sx * turn;
            o.fz = sz * turn;
            o.x = sx * r;
            o.z = sz * r;
            o.y = Mth.clamp(oki.ground(o.x, o.z), -6, 4);
            o.high = surf() * (0.70F + 0.24F * Mth.sin(an * 7 + seed) + 0.20F * Mth.sin(an * 17 - seed + a * 0.05F));
            o.curl = Mth.clamp(0.75F + 0.35F * Mth.sin(an * 6 - seed), 0, 1.1F);
            o.lift = 0.9F * open;
            o.tail = 0.8F;
            o.fan = 0.2F * Mth.sin(an * 11 + seed);
        }

        private float surf() {
            return Math.max(4.6F * CoreCurve.smooth((a - 4) / 6F) * (1 - CoreCurve.smooth((a - 22) / 18F)), 3.4F * CoreCurve.smooth((a - KaiouGunko.LIFE) / 5F) * (1 - ebb));
        }

        private void offing(FxDraw d, float er) {
            float in = reach - 1.6F, run = far - in;
            if (run < 1) return;
            float edge = CoreCurve.smooth((a - 26) / 20F) * (1 - CoreCurve.smooth(draw * 4));
            for (int q = 0; q < 2; q++) {
                boolean white = q == 1;
                d.at(at).cloth(white ? okiFoam : okiDeep, SPOKE, ROWS, (u, v, o) -> {
                    float an = u * Mth.TWO_PI, r = in + run * (0.55F * v + 0.45F * v * v), x = Mth.sin(an) * r, z = Mth.cos(an) * r, beat = ring(r), y = okiTop(x, z, r, beat), last = CoreCurve.smooth((v - 0.90F) / 0.10F);
                    o.set(x, Mth.lerp(last, y, Math.min(y, oki.ground(x, z) + 0.12F)) + (white ? 0.035F : 0), z);
                    float s = swell(x, z) / 0.7F;
                    // 泡は群れて流れ、あいだに凪いだ深い藍の広がりを残す
                    float calm = Mth.sin(x * 0.085F + 1.7F * Mth.sin(z * 0.05F + seed) + a * 0.008F) * Mth.sin(z * 0.075F - x * 0.03F - a * 0.006F);
                    if (white) o.erode = Mth.clamp(0.93F - 0.16F * s - 0.22F * calm - 0.72F * beat - 0.30F * last * Mth.sin(an * 23 + seed), 0.18F, 1) + er;
                    else {
                        o.heat = 0.42F + 0.24F * s + 0.16F * calm + 0.46F * beat + 0.08F * v + 0.2F * draw;
                        // 沖の果ては岬のように入り組んでちぎれる
                        o.erode = Math.max(er, edge * last * (0.55F + 0.45F * Mth.sin(an * 9 + seed) * Mth.sin(an * 14 - a * 0.02F)));
                    }
                });
            }
            for (int q = 0; q < 2; q++) {
                int z = q;
                d.at(at).cloth((q == 0 ? hem : hem2).erode(Math.max(er, 0.10F)), 192, 3, (u, v, o) -> {
                    float an = u * Mth.TWO_PI, r = far - 1.2F + (z == 0 ? 2.6F : 1.6F) * v + 0.9F * Mth.sin(an * 7 + a * 0.05F + z * 2) + 0.5F * Mth.sin(an * 19 - a * 0.07F), x = Mth.sin(an) * r, y = Mth.cos(an) * r;
                    o.set(x, oki.ground(x, y) + 0.08F + 0.5F * (v - v * v) + 0.05F * z, y);
                });
            }
            if (surf() > 0.1F) front.draw(d, at, frontLine, a, er);
        }

        private void road(FxDraw d, float er) {
            Vec3 eye = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), to = moon.subtract(eye).multiply(1, 0, 1);
            float show = CoreCurve.smooth((a - 14) / 16F) * (1 - CoreCurve.smooth(draw * 3)) * (1 - er), long_ = (float) to.length();
            if (show < 0.02F || long_ < 20) return;
            Vec3 f = to.scale(1 / long_), s = new Vec3(-f.z, 0, f.x);
            d.at(at).cloth(road, 10, 56, (u, v, o) -> {
                float t = 3 * (float) Math.pow(46, v), x = u * 2 - 1, wide = 1.0F + 0.13F * t;
                Vec3 p = eye.add(f.scale(t)).add(s.scale(x * wide * (1 + 0.25F * Mth.sin(t * 0.9F - a * 0.12F))));
                double px = p.x - at.x, pz = p.z - at.z, r = Math.sqrt(px * px + pz * pz);
                o.set((float) px, surface(p) - (float) at.y + 0.06F + 0.004F * t, (float) pz);
                float glitter = 0.50F + 0.5F * Mth.sin(t * 1.7F - a * 0.23F) * Mth.sin(t * 0.43F + a * 0.07F);
                o.erode = r > far - 4 ? 1 : 1 - show * Mth.clamp((1 - x * x) * (0.34F + 0.34F * glitter), 0, 0.68F);
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            calc(partial);
            if (a < 0.3F) return;
            king = null;
            for (JutsuSerpent s : c.level.getEntitiesOfClass(JutsuSerpent.class, new net.minecraft.world.phys.AABB(at, at).inflate(48), q -> q.fxKind().equals("suiton/kaiou_gunko/shachi") && q.fxColor() == 0)) king = s;
            float er = CoreCurve.smooth(fade);
            if (er < 0.99F) {
                // 海面。同心のうねりが中心から外へ流れ、峰の筋だけ白い
                for (int q = 0; q < 2; q++) {
                    boolean white = q == 1;
                    d.at(at).cloth(white ? foam : deep, 64, 18, (u, v, o) -> {
                        float an = u * Mth.TWO_PI, r = 0.2F + (reach - 0.2F) * v, y = top(an, r), hem = CoreCurve.smooth((v - 0.90F) / 0.10F);
                        float lay = SuiryuuShoutenFx.ground(g, at, an, r);
                        o.set(Mth.sin(an) * r, Mth.lerp(hem, y, Math.min(y, lay + 1.0F * open * k)) + (white ? 0.03F : 0), Mth.cos(an) * r);
                        float s = Mth.sin(r * 0.95F - a * 0.17F + 0.9F * Mth.sin(an * 2 + seed));
                        if (white) o.erode = Mth.clamp(0.80F - 0.20F * s - 0.14F * Mth.sin(an * 5 + r * 0.5F + a * 0.09F) - 0.25F * draw, 0.35F, 1) + er;
                        else {
                            o.heat = 0.60F + 0.24F * s + 0.12F * v + 0.2F * draw;
                            o.erode = er;
                        }
                    });
                }
                if (wide && a > 4) offing(d, er);
                if (wide && moon != null) road(d, er);
                wave.draw(d, at, line, a, er);
            }
            pillar(d, partial);
        }

        /** 術者を載せる水柱。根は裾広がり、天辺は爪の縁 */
        private void pillar(FxDraw d, float partial) {
            if (e.getOwner() == null || e.ending() || ebb > 0.95F) return;
            Vec3 w = e.getOwner() instanceof LivingEntity l && l.isAlive() ? l.getPosition(partial) : standO.lerp(stand, partial);
            double r = w.subtract(at).horizontalDistance();
            if (r > roam() - 0.3) return;
            float base = surface(w), low = Mth.lerp(partial, duckO, duck), tall = (float) (w.y - base);
            // 体が柱の天辺に載っている時だけ、足の裏まで伸ばす。跳んだら離れる
            tall = Mth.clamp(tall, 0.05F, pillar() * (1 - low) + 0.35F) - 0.06F;
            if (tall < 0.12F) return;
            boolean fp = FxAnchor.firstPerson(e.getOwner());
            Vec3 p = new Vec3(w.x, base - 0.5, w.z);
            float h = tall + 0.5F, er = CoreCurve.smooth(ebb * 1.3F), fat = 0.80F + 0.20F * Math.min(1, tall / 3F);
            for (int q = 0; q < 2; q++) {
                boolean white = q == 1;
                d.at(p).cloth((white ? rope2 : rope).erode(er), 14, 24, (u, v, o) -> {
                    float an = v * Mth.TWO_PI + u * 3.6F, wide = fat * (1.05F + 1.75F * (float) Math.pow(1 - u, 2.6) + 0.25F * u * u) * (1 + 0.07F * Mth.sin(u * 9 - a * 0.5F + an * 2)) + (white ? 0.03F : 0);
                    o.set(Mth.sin(an) * wide, h * u, Mth.cos(an) * wide);
                    o.heat = white ? 1.3F : 0.50F + 0.32F * u + 0.16F * Mth.sin(an * 3 + u * 5 - a * 0.2F);
                    if (white) o.erode = Mth.clamp(0.86F - 0.30F * u + 0.20F * Mth.sin(an * 2 + u * 7 - a * 0.3F), 0, 1) + er;
                });
            }
            // 天辺の水面と、外へ反る爪の縁
            d.at(p.add(0, h - 0.02, 0)).cloth(top.erode(er), 20, 3, (u, v, o) -> o.set(Mth.sin(u * Mth.TWO_PI) * 1.32F * fat * (0.06F + v), 0.05F * Mth.sin(u * 12 + a * 0.3F) * v, Mth.cos(u * Mth.TWO_PI) * 1.32F * fat * (0.06F + v)));
            for (int q = 0; q < 2; q++) {
                float big = (q == 0 ? 0.95F : 0.65F) * (fp ? 0.85F : 1) * (1 + 0.45F * pulse()), lift = (q == 0 ? 0.55F : 0.80F) * (fp ? 0.6F : 1), z = q * 2.1F;
                d.at(p.add(0, h - 0.12, 0)).rotY(a * (q == 0 ? 2.2F : -3)).lathe((q == 0 ? lid : lid2).erode(er), 36, 5, (u, v, o) -> o.set(1.22F * fat + big * (0.9F * v - 0.1F * v * v), lift * (1.5F * v - 1.35F * v * v) * (1 + 0.25F * Mth.sin(u * 3 * Mth.TWO_PI + z + a * 0.1F)), 1, 1));
            }
            d.at(p.add(0, 0.42, 0)).rotY(-a * 2).lathe(skirt.erode(Math.max(0.05F, er)), 40, 4, (u, v, o) -> o.set(2.3F * fat + 1.5F * v, 0.75F * (1.6F * v - 1.5F * v * v), 1, 1));
        }
    }

    /** 沖の地面。3ブロックおきに一度だけ測る */
    private static final class Oki {
        private static final int HALF = 30, STEP = 3, N = HALF * 2 + 1;
        private final float[] y = new float[N * N];

        Oki(net.minecraft.world.level.Level level, Vec3 at) {
            net.minecraft.core.BlockPos.MutableBlockPos p = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    int x = Mth.floor(at.x) + (i - HALF) * STEP, z = Mth.floor(at.z) + (j - HALF) * STEP;
                    if (!level.hasChunk(x >> 4, z >> 4)) continue;
                    // 画面側にある高さの地図は葉も数えるので、木の分だけ下りる
                    int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
                    for (int n = 0; n < 24; n++) {
                        var b = level.getBlockState(p.set(x, top - 1, z));
                        if (!b.isAir() && !b.is(net.minecraft.tags.BlockTags.LEAVES) && !b.is(net.minecraft.tags.BlockTags.LOGS)) break;
                        top--;
                    }
                    y[j * N + i] = (float) (top - at.y);
                }
        }

        float ground(float x, float z) {
            float fx = Mth.clamp(x / STEP + HALF, 0, N - 1.001F), fz = Mth.clamp(z / STEP + HALF, 0, N - 1.001F);
            int i = (int) fx, j = (int) fz;
            return Mth.lerp(fz - j, Mth.lerp(fx - i, y[j * N + i], y[j * N + i + 1]), Mth.lerp(fx - i, y[(j + 1) * N + i], y[(j + 1) * N + i + 1]));
        }
    }

    // ------------------------------------------------------------ 鯱

    private static final class Shachi extends BodyFx<JutsuSerpent> {
        private final FxModel body = new FxModel("jutsu/shachi").wind(0.2F).play("swim");
        private final FxStyle skin = body.skin(SHACHI).flow("nami", 0.09F).uvB(0.8F, 0.8F).scrollB(0.02F, 0).heat(1.24F).glow(0.42F).bloom(0.06F).lit(0.10F).soft(0), sheen = Mizu.claws(3, 0.03F), fin = Mizu.claws(5, 0.05F).heat(1);
        private final float size;
        private final boolean king;
        private int mode = -1;
        private Vec3 dir, dirO, prev;
        private float roll, rollO;
        private boolean under = true;

        Shachi(JutsuSerpent e) {
            super(e);
            size = e.fxScale();
            king = e.fxColor() == 0;
            dir = dirO = e.velocity().lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : e.velocity().normalize();
            prev = e.position();
        }

        private void pose() {
            int m = Math.round(e.fxParam());
            if (m == mode) return;
            mode = m;
            if (m == KaiouGunko.LEAP) body.play("leap", king ? 1.0F : 1.7F);
            else if (m == KaiouGunko.CROSS) body.play("leap", 1.0F);
            else if (m == KaiouGunko.BITE) body.play("bite", king ? 1.6F : 2.4F);
            else body.play("swim", m == KaiouGunko.CLIMB ? 1.9F : king ? 0.9F : 1.3F);
        }

        @Override
        protected void update() {
            pose();
            dirO = dir;
            rollO = roll;
            Vec3 now = e.position(), v = now.subtract(prev);
            float turn = 0;
            if (v.lengthSqr() > 1.0E-3) {
                Vec3 to = v.normalize();
                turn = (float) (dir.x * to.z - dir.z * to.x);
                dir = dir.lerp(to, mode == KaiouGunko.SWIM ? 0.35 : 0.6).normalize();
            }
            float bank = (mode == KaiouGunko.LEAP || mode == KaiouGunko.CROSS) && king ? 24 * Mth.sin(age * 0.10F) : Mth.clamp(turn * 150, -38, 38);
            roll = Mth.lerp(0.25F, roll, bank);
            Umi sea = sea(now);
            boolean wet = sea != null && sea.holds(now) && now.y < sea.surface(now) + 0.1;
            if (sea != null && sea.holds(now) && age > 2 && wet != under && Math.abs(v.y) > 0.12) splash(new Vec3(now.x, sea.surface(now), now.z), v, wet);
            under = wet;
            if (!wet && age > 2) {
                // 濡れた体から糸を引く雫
                Mizu.drops(c, 0.05F * size).at(now.subtract(dir.scale(size * 0.6))).line(now.subtract(dir.scale(size * 2.0)), 0.5F * size).inherit(v.scale(0.45)).speed(0.03F, 0.12F).life(14, 26).burst(king ? 9 : 4);
                if (king || age % 2 == 0) Mizu.haze(c, 0.45F * size).at(now.subtract(dir.scale(size * 1.8))).sphere(0.4F * size).inherit(v.scale(0.3)).speed(0.02F, 0.06F).burst(1);
            } else if (sea != null && sea.holds(now) && now.y > sea.surface(now) - size * 1.1) {
                // 背びれが水を切る
                Vec3 p = new Vec3(now.x, sea.surface(now) + 0.05, now.z);
                Mizu.drops(c, 0.035F * size).at(p).sphere(0.25F * size).dir(dir.scale(-0.4).add(0, 1, 0), 40).speed(0.08F, 0.22F).life(9, 16).burst(3);
                if (age % 4 == 0) Mizu.ripple(c, p, size * 0.9F, 0, 16);
            }
            prev = now;
        }

        private void splash(Vec3 p, Vec3 v, boolean in) {
            float s = size * (in ? 1.55F : 1.25F);
            Mizu.crown(c, p, Mizu.UP, s, king ? 11 : 8, false);
            Mizu.drops(c, 0.06F * size).at(p).sphere(size * 0.5F).dir(v.multiply(0.5, 0, 0.5).add(0, Math.abs(v.y) + 0.3, 0).normalize(), 40).speed(0.3F, 0.55F + 0.12F * size).life(18, 32).streak(0.4F).burst(king ? 60 : 24);
            if (king) {
                Mizu.beads(c, 0.22F).at(p).sphere(1.6F).dir(Mizu.UP, 38).speed(0.5F, 1.0F).burst(18);
                FxScreen.shake(in ? 1.0F : 0.7F, 16, p, 40);
                c.draw(10, (d, t, y) -> d.warpRing(p.add(0, 1, 0), 14, t, 0.18F, 1.2F * (1 - t)));
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            pose();
            float gone = CoreCurve.smooth(e.fade(partial)), born = CoreCurve.out((age + partial + 0.5F) / 8F);
            Vec3 p = e.getPosition(partial), f = dirO.lerp(dir, partial).normalize();
            if (gone > 0.98F) return;
            d.at(p).face(f).rotZ(Mth.lerp(partial, rollO, roll));
            body.draw(d, size * (0.6F + 0.4F * born), skin.erode(gone));
            float a = age + partial;
            Umi sea = sea(p);
            if (sea == null || !sea.holds(p)) return;
            // 水面を割って進む時の、二筋の引き波
            float deep = sea.surface(p) - (float) p.y;
            if (deep < -0.2F * size || deep > 1.05F * size || mode == KaiouGunko.CLIMB) return;
            float show = 1 - Mth.clamp((deep - 0.75F * size) / (0.3F * size), 0, 1);
            Vec3 h = new Vec3(f.x, 0, f.z).normalize(), side = new Vec3(-h.z, 0, h.x), tip = p.add(h.scale(0.5 * size));
            for (int q = -1; q <= 1; q += 2) {
                int sg = q;
                d.at(tip).cloth(fin.erode(0.15F + 0.85F * Math.max(gone, 1 - show)), 14, 3, (u, v, o) -> {
                    float back = u * size * 3.2F, out = sg * size * (0.12F + 0.85F * u + (0.30F + 0.25F * u) * v), wav = 0.08F * Mth.sin(u * 14 - a * 0.7F);
                    Vec3 w = tip.subtract(h.scale(back)).add(side.scale(out));
                    o.set((float) (w.x - tip.x), sea.surface(w) - (float) tip.y + 0.05F + size * (0.24F * (1 - u) + 0.05F) * Mth.sin(Mth.PI * Math.min(1, v * 1.3F)) + wav * v, (float) (w.z - tip.z));
                    o.erode = u * u * 0.8F;
                });
            }
        }
    }

    /** 噛み砕く。上下から閉じる爪の弧と、赤くない水の花 */
    private static void bite(FxContext c) {
        float s = c.scale, big = 0.9F + 0.55F * s;
        Vec3 at = c.pos, f = c.dir;
        FxStyle jaw = Mizu.claws(5, 0).heat(1.0F), gum = Mizu.lines(2, 0.8F, 0.05F, 0).ramp(SuiryuuShoutenFx.RYUU).lit(0.4F);
        c.draw(11, (d, t, age) -> {
            float shut = CoreCurve.back((age + 0.8F) / 2.6F), er = CoreCurve.smooth((age - 3) / 8F);
            for (int q = -1; q <= 1; q += 2) {
                int sg = q;
                for (int z = 0; z < 2; z++) {
                    boolean tooth = z == 1;
                    d.at(at).face(f).cloth((tooth ? jaw : gum).erode(er), 20, tooth ? 4 : 3, (u, v, o) -> {
                        float an = (u - 0.5F) * Mth.PI * 1.05F, r = big * (tooth ? 1 : 1 + 0.18F * v), gap = big * (1.15F * (1 - shut) + 0.36F);
                        o.set(Mth.sin(an) * r, sg * (tooth ? gap - 0.62F * big * v : gap + 0.10F * big * v), (Mth.cos(an) - 0.55F) * r * 1.1F);
                    });
                }
            }
        });
        Mizu.crown(c, at, f, big * 0.9F, 7, true);
        Mizu.drops(c, 0.05F * big).at(at).sphere(0.4F * big).dir(Mizu.UP, 80).speed(0.25F, 0.65F).life(12, 22).streak(0.7F).burst(Math.round(18 * big));
        c.draw(7, (d, t, age) -> d.warpRing(at, 4.6F * big, t, 0.22F, 1.3F * (1 - t)));
        FxScreen.shake(0.20F * big, 8, at, 24);
    }

    // ------------------------------------------------------------ 巨大な水柱

    private static void column(FxContext c) {
        float k = c.param(0, 1), high = 30 * k;
        Vec3 at = c.pos;
        FxGround g = FxGround.around(c.level, at, 20);
        if (c.mine() && k > 0.7F) {
            Stage.kage(GEKKOU, () -> at.add(0, 9, 0));
            c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 10, 8, 0x07142E, 0x9FD6E2));
        }
        int n = 13;
        float[] seed = new float[n * 3];
        for (int i = 0; i < seed.length; i++) seed[i] = c.random.nextFloat();
        FxStyle wall = Mizu.lines(3.2F, 9, -0.11F, 0.004F).ramp(SuiryuuShoutenFx.RYUU).lit(0.32F).edge(0, 0.06F), vein = Mizu.lines(3.2F, 9, -0.11F, 0.004F).heat(1.35F), water = Mizu.lines(1.6F, 0.8F, -0.08F, 0).ramp(SuiryuuShoutenFx.RYUU).lit(0.35F).edge(0.02F, 0.10F), claw = Mizu.claws(3, -0.03F), rim = Mizu.claws(17, 0.008F), rim2 = Mizu.claws(12, -0.010F).heat(0.86F);
        c.draw(44, (d, t, age) -> {
            boolean in = c.mine() && FxAnchor.firstPerson(c.entity());
            float up = CoreCurve.back((age + 0.8F) / 8F), er = CoreCurve.smooth((age - 20) / 17F), sink = CoreCurve.in((age - 24) / 20F), h = high * up * (1 - 0.45F * sink);
            // 筒。真っ直ぐな管に見えないよう、太さが下から上へ波打って昇る
            for (int q = 0; q < (in ? 1 : 2); q++) {
                boolean white = q == 1;
                d.at(at).cloth(white ? vein : wall, 22, 34, (u, v, o) -> {
                    float an = v * Mth.TWO_PI + u * 3.4F + age * 0.05F, w = 4.3F + 3.4F * (float) Math.pow(1 - u, 5) + 1.5F * u * u + 0.45F * Mth.sin(u * 15 - age * 0.9F) + 0.40F * Mth.sin(an * 3 + u * 8);
                    float lay = u < 0.05F ? SuiryuuShoutenFx.ground(g, at, an, w) : 0;
                    o.set(Mth.sin(an) * w, lay + h * u * (1 + 0.07F * u * Mth.sin(an * 4 + 1)), Mth.cos(an) * w);
                    o.heat = white ? 1.35F : (in ? 0.30F : 0.42F) + (in ? 0.34F : 0.62F) * u + 0.24F * Mth.sin(an * 5 + u * 11 - age * 0.3F);
                    // 上から千切れて消える
                    float gone = Mth.clamp(er * 1.9F - (1 - u) * 0.9F, 0, 1);
                    o.erode = white ? Mth.clamp(0.74F - 0.34F * u + 0.24F * Mth.sin(an * 2 + u * 9 - age * 0.4F), 0, 1) + gone : gone;
                });
            }
            // 天辺で開く泡の傘
            for (int q = 0; q < 2; q++) {
                float w = (q == 0 ? 5.6F : 3.6F) * Math.min(1, up) * (0.75F + 0.35F * CoreCurve.out(age / 20F)), z = q * 1.3F;
                d.at(at).rotY(age * (q == 0 ? 1.6F : -2.2F)).lathe((q == 0 ? rim : rim2).erode(Mth.clamp(er * 1.9F, 0, 1)), 56, 7, (u, v, o) -> {
                    // 揃った笠にしない。五つの房が、ばらばらの高さで開いて垂れる
                    float p = 1 + 0.42F * Mth.sin(u * 3 * Mth.TWO_PI + z) + 0.26F * Mth.sin(u * 5 * Mth.TWO_PI - z * 2) + 0.12F * Mth.sin(u * 11 * Mth.TWO_PI);
                    o.set(5.2F + w * (0.55F + 0.45F * p) * v, h * 0.985F + w * p * (1.55F * v - (1.45F + 1.1F * sink) * v * v), 1, 1);
                });
            }
            // 根を囲む潮の牙
            for (int i = 0; i < n; i++) {
                float late = age - 2.4F * seed[i], rise = CoreCurve.back((late + 1) / 6F), fall = CoreCurve.in((late - 8) / 18F), cut = CoreCurve.smooth((late - 14 - 4 * seed[i + n]) / 13F);
                if (rise <= 0 || cut >= 1) continue;
                float an = (i + 0.6F * seed[i + n]) * Mth.TWO_PI / n, r = 4.4F;
                Vec3 p = at.add(Mth.sin(an) * r, SuiryuuShoutenFx.ground(g, at, an, r) - 0.4, Mth.cos(an) * r);
                SuiryuuShoutenFx.tongue(d, water, claw, p, an, 0.2F, 3.6F + 3.6F * seed[i], (9 + 9 * seed[i + n * 2]) * k, 1.5F + 0.6F * seed[i + n], rise, fall, cut);
            }
        });
        SuiryuuShoutenFx.surge(c, at, g, 19, 26, 3.2F);
        c.after(6, () -> SuiryuuShoutenFx.surge(c, at, g, 13, 22, 2.0F));
        FxRamp silt = FxRamp.stops(0F, 0x0A1828, 0.35F, 0x2A5068, 0.65F, 0x86AEB8, 1F, 0xE8F2EC);
        c.emit("smoke_billow").ramp(silt).matte().soft(1).at(at.add(0, 1.4, 0)).ring(7, 1.6F).outward().speed(0.24F, 0.46F).lift(0.14F).drag(0.88F).life(26, 44).size(1.7F, 3.4F).sizeCurve(Curve.of(0, 0.35F, 0.3F, 1, 1, 1.35F)).alpha(0.68F, Curve.PUFF).erode(Curve.of(0, 0, 0.45F, 0.12F, 1, 1)).rotation(-50, 50).burst(12);
        Mizu.drops(c, 0.15F).at(at.add(0, 1, 0)).ring(4.5F, 0.8F).dir(Mizu.UP, 24).speed(0.9F, 2.0F).life(30, 50).streak(0.35F).burst(110);
        Mizu.beads(c, 0.24F).at(at.add(0, 1, 0)).ring(5, 1).dir(Mizu.UP, 30).speed(0.7F, 1.4F).burst(36);
        for (int i = 0; i < 6; i++) c.debris(at.add(Mth.sin(i) * 6, 0.4, Mth.cos(i) * 6), new Vec3(Mth.sin(i), 1.6, Mth.cos(i)), 0.8F, 1.0F, 9, 0.34F);
        Mizu.wet(c, at, Mizu.UP, 13, 300);
        // 昇った海が雨になって降りる
        Mizu.drops(c, 0.07F).at(at.add(0, high * 0.8, 0)).ring(6, 8).dir(new Vec3(0, -1, 0), 6).speed(0.4F, 0.7F).life(26, 38).streak(1.2F).after(14).rate(10, 40);
        c.draw(14, (d, t, age) -> d.warpRing(at.add(0, 2, 0), 34, t, 0.18F, 2.4F * (1 - t)));
        c.draw(5, 13, (d, t, age) -> d.warpRing(at.add(0, 8, 0), 22, t, 0.18F, 1.5F * (1 - t)));
        c.light(FxAnchor.at(at.add(0, 5, 0)), 22, 0x9CD6EC, 1.4F, 14);
        FxScreen.shake(1.5F, 28, at, 60);
        if (FxScreen.near(at, 26) > 0.3F) {
            FxScreen.radialBlur(0.24F, 9);
            FxScreen.speedLines(0.4F, 9, 0xEDF6F2);
        }
    }
}
