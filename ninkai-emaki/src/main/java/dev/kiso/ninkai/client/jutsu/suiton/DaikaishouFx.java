package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPose;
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
import dev.kiso.ninkai.combat.entity.JutsuWave;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.suiton.Daikaishou;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 浮世絵の大波。横一列の巻き波が爪を立てて道を呑み、町ひとつを海に変える。
 * 流れ: 口から吐いた水が足元で膨れる(0-8) → 影絵と共に高さ7の壁が立ち上がり(8-13) → 巻きながら26マス押し寄せ(-49)、二の波が追う(31-) → 行き着いて砕け、潮が天へ跳ねる → 流木の浮く海が20秒残り、低い所から順に… 引いていく
 * 見せ場: 三人称は、行く手の低い所から見上げる、画面いっぱいの爪の壁。一人称は、足元が持ち上がり、自分の吐いた海が背を見せて走り去る一枚。
 */
final class DaikaishouFx {
    /** 摺り物の空。天に藍の一文字ぼかし、地平は生成りから黄土 */
    private static final SkyTone SURI = SkyTone.of(0x0E2348, 0x7C99A0, 0xF0DDB0).cloud(0.42F, 0x6E8890, 0xF6EBCB).glow(0xF6D9A0, 0.30F).land(0xD8D8C0, 0.42F, 0.10F).dim(0.16F).haze(0.12F);
    private static final Kage AI = Kage.of(0xE9DDBE, 0x0A1A38, 0x2F6FA0, 2).flip(1);

    private DaikaishouFx() {}

    static void register() {
        FxRegistry.register("suiton/daikaishou/call", DaikaishouFx::call);
        FxRegistry.register("suiton/daikaishou/rise", DaikaishouFx::rise);
        FxRegistry.register("suiton/daikaishou/break", DaikaishouFx::crash);
        FxRegistry.registerEntity("suiton/daikaishou/breath", (JutsuZone e) -> new Breath(e));
        FxRegistry.registerEntity("suiton/daikaishou/sea", (JutsuZone e) -> new Sea(e));
        FxRegistry.registerEntity("suiton/daikaishou/wave", (JutsuWave e) -> new Bore(e));
    }

    // ------------------------------------------------------------ 舞台

    private static void call(FxContext c) {
        float high = c.param(0, Daikaishou.HEIGHT), k = high / Daikaishou.HEIGHT;
        Vec3 home = c.pos, f = c.dir, mid = home.add(f.scale(12)).add(0, high * 0.6, 0);
        boolean open = k > 0.7F;
        if (open) {
            Stage.sky(home.add(f.scale(12)), 140, SURI, 8, 78, 60).glowAt(home.add(f.scale(90)).add(0, 14, 0));
            Stage.shine(() -> home.add(f.scale(40)).add(0, 16, 0), 90, 0xF6E2B4, 0.55F, 8, 60, 30);
        }
        // 息を吸う: まわりの雫が口元へ寄る
        FxAnchor mouth = c.bone("mouth");
        boolean first = FxAnchor.firstPerson(c.entity());
        if (!first) Mizu.drops(c, 0.045F).at(mouth).local().sphere(2.2F, 0.6F).inward().speed(0.26F, 0.42F).gravity(0).life(5, 7).streak(0.8F).burst(26);
        c.after(Daikaishou.RISE, () -> {
            if (c.mine()) Stage.kage(AI, () -> mid);
        });
        if (!open || !(c.entity() instanceof LivingEntity e)) return;
        CutList cuts = CutList.of(e, JutsuRank.A);
        // 一枚目: 横顔。吐いた水が地を打ち、背丈を越えて膨れる
        cuts.cut(11).from(cuts.me(3.6, 0.7, 4.6)).to(cuts.me(4.6, 0.9, 6.4)).look(cuts.me(0, 1.5, 1.2)).lookTo(cuts.me(0, 2.6, 2.6)).roll(-3, 2).fov(0.06F, 0.20F);
        // 二枚目: 行く手の低い所。爪の壁が押し寄せ、頭上へかぶさってくる
        int lr = cuts.side(home.add(f.scale(17)), 8, 1.2, -4, home.add(f.scale(6)).add(0, 4, 0));
        Vec3 r = new Vec3(-f.z, 0, f.x).scale(lr);
        cuts.cut(27).from(CutList.at(home.add(f.scale(19)).add(r.scale(5.5)).add(0, 1.0, 0))).to(CutList.at(home.add(f.scale(27)).add(r.scale(12.5)).add(0, 2.0, 0)))
            .look(CutList.at(home.add(f.scale(7)).add(0, high * 0.62, 0))).lookTo(CutList.at(home.add(f.scale(17)).add(0, high * 0.45, 0))).roll(4, -2).fov(0.22F, 0.14F).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 6, 0x2F6FA0);
        // 一人称: 吸って反り、波が立つと顎が上がり、走り去る背を見送る
        cuts.gaze(1, 4, () -> home.add(f.scale(5)), 0.35F, 0, -0.1F).gaze(Daikaishou.RISE, 5, () -> mid, 0.55F, -2, 0.5F).gaze(Daikaishou.RISE + 14, 16, null, 0);
        cuts.out(8).play();
    }

    /** 波が立つ。膨れた水が一気に背を伸ばす */
    private static void rise(FxContext c) {
        Vec3 at = c.pos, f = c.dir, side = new Vec3(-f.z, 0, f.x);
        float s = c.scale, w = Daikaishou.WIDTH * 0.5F;
        Mizu.drops(c, 0.12F).at(FxAnchor.at(at.add(side.scale(-w)))).line(at.add(side.scale(w)), 0.6F).dir(UP(f, 0.5), 26).speed(0.5F * s, 1.1F * s).life(20, 34).streak(0.5F).burst(60);
        Mizu.haze(c, 2.4F * s).at(FxAnchor.at(at.add(side.scale(-w)).add(0, 0.8, 0))).line(at.add(side.scale(w)).add(0, 0.8, 0), 0.8F).dir(f, 60).speed(0.10F, 0.30F).burst(8);
        for (int i = -1; i <= 1; i++) c.debris(at.add(side.scale(w * 0.7 * i)), f.add(0, 0.7, 0), 0.6F, 0.7F, 12, 0.30F);
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 2 * s, 0), 13 * s, t, 0.18F, 1.3F * (1 - t)));
        FxScreen.shake(0.9F * s, 34, at, 40);
    }

    private static Vec3 UP(Vec3 f, double k) {
        return f.scale(k).add(0, 1, 0).normalize();
    }

    /** 波が砕ける: 横一列に潮が跳ね、藍 → 白 → 霧。二度目の低い波が前へ滑って終わる */
    private static void crash(FxContext c) {
        Vec3 at = c.pos, f = c.dir, side = new Vec3(-f.z, 0, f.x);
        float s = c.scale, half = c.param(0, 8);
        boolean wall = c.param(1, 0) > 0.5F;
        FxGround g = FxGround.around(c.level, at, half + 8);
        int n = Math.max(5, Math.round(half * 1.15F));
        float[] seed = new float[n * 3];
        for (int i = 0; i < seed.length; i++) seed[i] = c.random.nextFloat();
        FxStyle water = Mizu.lines(1.3F, 0.7F, -0.07F, 0).ramp(SuiryuuShoutenFx.RYUU).lit(0.35F).edge(0.02F, 0.10F), claw = Mizu.claws(2, -0.03F);
        float yaw = (float) Mth.atan2(f.x, f.z);
        c.draw(34, (d, t, age) -> {
            for (int i = 0; i < n; i++) {
                float x = (i + 0.5F) / n * 2 - 1, late = age - 2.5F * Math.abs(x) - 2.0F * seed[i], up = CoreCurve.back((late + 1) / 6F), fall = CoreCurve.in((late - 7) / 18F), er = CoreCurve.smooth((late - 13 - 3 * seed[i + n]) / 12F);
                if (up <= 0 || er >= 1) continue;
                float big = (0.75F + 0.75F * seed[i + n * 2]) * (1 - 0.35F * x * x);
                Vec3 p = at.add(side.scale(x * half)).add(f.scale(1.5 - 3.0 * x * x));
                p = new Vec3(p.x, g.height(p.x, p.z) - 0.4, p.z);
                SuiryuuShoutenFx.tongue(d, water, claw, p, yaw - x * 0.75F + 0.35F * (seed[i] - 0.5F), 0.2F, (wall ? 1.4F : 4.4F) * s, (wall ? 13F : 9.5F) * big * s, 1.35F * s * (0.7F + 0.5F * seed[i + n]), up, fall, er);
            }
        });
        // 砕けた水が扇になって地を滑る
        FxStyle wash = Mizu.claws(Math.round(half * 1.5F), 0.006F).lit(0.4F), sheet = Mizu.lines(1.2F, Math.round(half * 0.6F), 0.05F, 0).ramp(SuiryuuShoutenFx.RYUU).heat(1.1F).lit(0.4F).edge(0.1F, 0.04F);
        if (!wall) c.draw(26, (d, t, age) -> {
            float run = 7.5F * s * CoreCurve.out((age + 1) / 20F), er = CoreCurve.smooth((age - 9) / 16F);
            for (int k = 1; k >= 0; k--) {
                boolean rim = k == 0;
                d.at(at).cloth((rim ? wash : sheet).erode(er), rim ? 48 : 10, rim ? 3 : 32, (u, v, o) -> {
                    float a = rim ? u : v, b = rim ? 1 + 0.16F * v : u, x = a * 2 - 1, r = (run * (0.75F + 0.25F * Mth.sin(a * 17 + 1)) + 1) * (float) Math.sqrt(Math.max(0, 1 - 0.75F * x * x)) * b, w = half * x * (1 + 0.12F * b);
                    double px = f.x * r + side.x * w, pz = f.z * r + side.z * w;
                    float h = rim ? 0.35F * (1 - t) * Mth.sin(Mth.PI * Math.min(1, v * 1.2F)) : 0.12F * u;
                    o.set((float) px, (float) (g.height(at.x + px, at.z + pz) - at.y) + 0.08F + h, (float) pz);
                });
            }
        });
        FxRamp silt = FxRamp.stops(0F, 0x1A3448, 0.35F, 0x55808F, 0.65F, 0xA9C6CB, 1F, 0xF2F6EE);
        c.emit("smoke_billow").ramp(silt).matte().soft(1).at(FxAnchor.at(at.add(side.scale(-half * 0.8)).add(0, 1.2, 0))).line(at.add(side.scale(half * 0.8)).add(0, 1.2, 0), 1.0F).dir(UP(f, 1.2), 40).speed(0.14F, 0.40F).lift(0.05F).drag(0.89F).life(24, 42).size(1.7F * s, 3.3F * s).sizeCurve(Curve.of(0, 0.35F, 0.3F, 1, 1, 1.35F)).alpha(0.62F, Curve.PUFF).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-50, 50).burst(Math.round(6 + half * 0.7F));
        Mizu.drops(c, 0.14F).at(FxAnchor.at(at.add(side.scale(-half)).add(0, 0.8, 0))).line(at.add(side.scale(half)).add(0, 0.8, 0), 0.8F).dir(UP(f, 0.7), 36).speed(0.6F, 1.4F).life(24, 42).streak(0.35F).burst(90);
        Mizu.beads(c, 0.20F).at(FxAnchor.at(at.add(side.scale(-half)).add(0, 0.8, 0))).line(at.add(side.scale(half)).add(0, 0.8, 0), 0.8F).dir(UP(f, 0.6), 32).speed(0.5F, 1.1F).burst(26);
        for (int i = -2; i <= 2; i++) c.debris(at.add(side.scale(half * 0.4 * i)).add(0, 0.3, 0), UP(f, 0.7), 0.7F, 0.9F, 9, 0.34F);
        for (int i = -1; i <= 1; i++) Mizu.wet(c, at.add(side.scale(half * 0.6 * i)).add(f.scale(2)), Mizu.UP, 5F * s, 260);
        // にわか雨になって戻ってくる
        Mizu.drops(c, 0.06F).at(at.add(0, 10, 0)).box(half, 1.5F, 5).dir(new Vec3(0, -1, 0), 5).speed(0.3F, 0.5F).life(24, 36).streak(1.3F).after(8).rate(7, 30);
        c.draw(12, (d, t, age) -> d.warpRing(at.add(0, 2, 0), 20 * s, t, 0.18F, 1.9F * (1 - t)));
        FxScreen.shake(1.2F * s, 22, at, 44);
        if (FxScreen.near(at, 22) > 0.3F) {
            FxScreen.radialBlur(0.20F, 8);
            FxScreen.speedLines(0.35F, 8, 0xEDF6F2);
        }
    }

    // ------------------------------------------------------------ 吐く水

    /** 口から地へ落ちる太い水の弧。落ちた所で沸き返り、波を育て続ける */
    private static final class Breath extends BodyFx<JutsuZone> {
        private final FxStyle rope = Mizu.lines(1.4F, 1.0F, -0.13F, 0).ramp(SuiryuuShoutenFx.RYUU).heat(1.12F).lit(0.3F).edge(0.02F, 0), foam = Mizu.claws(3, -0.09F).heat(1), churn = Mizu.claws(7, 0.03F), churn2 = Mizu.claws(5, -0.03F).heat(0.9F);
        private final FxAnchor mouth;
        private final FxPose pose = new FxPose();
        private final Vec3 f;
        private Vec3 fall;

        Breath(JutsuZone e) {
            super(e);
            mouth = e.host() == null ? FxAnchor.at(e.position()) : FxAnchor.bone(e.host(), "mouth");
            float yaw = e.host() instanceof LivingEntity l ? l.getYHeadRot() : 0;
            f = Vec3.directionFromRotation(0, yaw);
            LoopSound.follow(e, "suiton.daikaishou.loop", 1.7F, () -> !e.ending()).fade(3, 10);
        }

        @Override
        protected void update() {
            if (fall == null || e.ending()) return;
            Mizu.drops(c, 0.07F).at(fall).sphere(0.7F).dir(UP(f, 0.9), 50).speed(0.22F, 0.55F).burst(7);
            if (age % 2 == 0) Mizu.beads(c, 0.10F).at(fall).sphere(0.6F).dir(UP(f, 0.6), 46).speed(0.2F, 0.42F).burst(3);
            if (age % 3 == 0) Mizu.haze(c, 1.4F).at(fall.add(0, 0.4, 0)).sphere(0.8F).dir(UP(f, 1.5), 50).speed(0.05F, 0.16F).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (e.host() == null) return;
            float a = age + partial, out = e.fade(partial), run = CoreCurve.out((a + 0.4F) / 3.2F);
            boolean fp = FxAnchor.firstPerson(e.host());
            Vec3 foot = e.host().getPosition(partial);
            // 一人称では顎の下から出て、画面の下の縁を前へ走る
            Vec3 m = fp ? foot.add(0, 1.05, 0).add(f.scale(0.35)) : mouth.resolve(partial, pose) && !pose.view ? pose.pos().add(f.scale(0.18)) : foot.add(0, 1.5, 0).add(f.scale(0.4));
            Vec3 to = foot.add(f.scale(3.4)).add(0, Math.min(-0.1, e.getY() - foot.y), 0);
            fall = to;
            Vec3 side = new Vec3(-f.z, 0, f.x);
            float wide = (0.16F + 0.52F * CoreCurve.smooth(a / 12F)) * (1 - 0.7F * out) * (1 + 0.07F * Mth.sin(a * 1.9F));
            Vec3 way = to.subtract(m);
            for (int k = 0; k < 2; k++) {
                boolean skirt = k == 1;
                d.at(m).cloth((skirt ? foam : rope).erode(CoreCurve.smooth(out)), 14, skirt ? 12 : 10, (u, v, o) -> {
                    float t = Mth.lerp(out, u, 0.35F + 0.65F * u) * run, ph = v * Mth.TWO_PI + t * 2 - a * 0.25F, w = (0.11F + (wide - 0.11F) * (float) Math.pow(t, 0.75)) * (1 + 0.10F * Mth.sin(t * 11 - a * 1.4F)) * (skirt ? 1.35F : 1);
                    float x = Mth.cos(ph) * w, y = Mth.sin(ph) * w;
                    // 少し持ち上がってから落ちる弧
                    float arc = 1.15F * t * (1 - t);
                    o.set((float) (way.x * t + side.x * x), (float) (way.y * t) + arc + y * 0.8F, (float) (way.z * t + side.z * x));
                    o.heat = skirt ? 1 : 0.70F + 0.45F * Math.max(0, Mth.sin(ph)) + 0.25F * t;
                    o.erode = skirt ? (fp ? 1.15F - 0.9F * t : 0.55F - 0.35F * t) : 0;
                });
            }
            float up = CoreCurve.back((a - 2.5F) / 5F) * (1 - CoreCurve.in(out));
            if (up > 0) for (int k = 0; k < 2; k++) {
                float r = (1.0F + 0.45F * k) * (0.8F + wide), h = (1.35F - 0.35F * k) * up * (1 + 0.16F * Mth.sin(a * 0.9F + k * 2)), q = k * 1.7F;
                d.at(to).rotY(a * (k == 0 ? 8 : -6)).lathe((k == 0 ? churn : churn2).erode(0.04F + 0.96F * CoreCurve.smooth(out)), 30, 4, (u, v, o) -> o.set(r * (0.75F + 0.75F * v), h * (1.7F * v - 0.9F * v * v) * (1 + 0.25F * Mth.sin(u * 3 * Mth.TWO_PI + q)), 1, 1));
            }
        }
    }

    // ------------------------------------------------------------ 波

    private static final class Bore extends BodyFx<JutsuWave> {
        private static final int COLS = 28;
        private final Ohnami wave;
        private final float seed;
        private final Ohnami.Line line = this::edge;
        private float a, p, grow, sink;
        private Vec3 at;

        Bore(JutsuWave e) {
            super(e);
            seed = (e.seed() & 255) * 0.3F;
            wave = new Ohnami(COLS, Daikaishou.WIDTH + Daikaishou.SPREAD * Daikaishou.LENGTH, e.height(), false);
            LoopSound.follow(e, "suiton.daikaishou.roar", 2.6F, () -> !e.ending()).fade(3, 12);
        }

        /** 波頭の一点。両端は低く遅れ、三つの峰がゆっくり入れ替わる */
        private void edge(float v, Ohnami.Edge o) {
            float x = v * 2 - 1;
            double front = e.front(p), lag = 0.55 * Math.pow(Math.abs(x), 2.3) * e.height() + 0.20 * e.height() * Mth.sin(x * 4.2F + seed);
            double d = front - lag - 0.2 * e.height() * (1 - grow);
            JutsuWave.Row r = e.row(Mth.floor(Mth.clamp(d, 0, e.rowCount() - 1)));
            Vec3 f = r.forward(), g = e.ground(d, x);
            // 出だしは列の手前へはみ出すので、まっすぐ延ばす
            if (d < 0) g = g.add(f.scale(d));
            else if (d > e.rowCount() - 1) g = g.add(f.scale(d - e.rowCount() + 1));
            boolean blocked = Double.isNaN(g.y);
            double y = blocked ? last : g.y;
            last = y;
            float ends = 1 - 0.80F * (float) Math.pow(Math.abs(x), 3), peak = 0.86F + 0.15F * Mth.sin(x * 5.1F + seed - a * 0.05F) + 0.07F * Mth.sin(x * 11 + a * 0.11F);
            o.x = (float) (g.x - at.x);
            o.y = (float) (y - at.y);
            o.z = (float) (g.z - at.z);
            o.fx = (float) f.x;
            o.fz = (float) f.z;
            o.high = e.height() * ends * peak * grow * (1 - 0.72F * sink);
            o.curl = Mth.clamp((a - 5) / 11F, 0, 1) * Mth.clamp(0.80F + 0.30F * Mth.sin(x * 6.3F - a * 0.09F + seed), 0, 1.12F) + 0.25F * sink;
            o.lift = Daikaishou.DEPTH * 0.8F;
            o.tail = Mth.clamp((float) (d + 1.5) / (2.3F * e.height()), 0.30F, 0.85F);
            o.fan = 0.42F * x + 0.20F * Mth.sin(x * 9 + seed) + 0.10F * Mth.sin(x * 21 - seed);
        }

        private double last;

        private boolean ready(float partial) {
            if (e.rowCount() < 1) return false;
            p = partial;
            a = age + partial;
            grow = CoreCurve.back((a + 1) / 7F);
            sink = CoreCurve.in(e.fade(partial));
            at = e.ground(Mth.clamp(e.front(partial), 0, e.rowCount() - 1), 0);
            if (Double.isNaN(at.y)) at = new Vec3(at.x, e.getY(), at.z);
            last = at.y;
            return true;
        }

        @Override
        protected void update() {
            if (!ready(1)) return;
            Vec3 f = e.row((int) e.front(1)).forward();
            float h = e.height(), s = h / Daikaishou.HEIGHT;
            Ohnami.Edge q = new Ohnami.Edge();
            for (int i = 0; i < 4; i++) {
                float v = c.rand(0.05F, 0.95F);
                Vec3 lip = at.add(wave.lip(line, v));
                // 爪の先からこぼれる雫
                Mizu.drops(c, 0.10F).at(lip).sphere(0.5F * s).dir(f.add(0, 0.1, 0), 40).speed(0.10F, 0.35F).inherit(f.scale(e.speed() * 0.8)).life(16, 28).burst(3);
                edge(v, q);
                Vec3 base = at.add(q.x, q.y + 0.4, q.z);
                Mizu.drops(c, 0.09F).at(base.add(f.scale(0.5 * h))).sphere(0.6F).dir(UP(f, 0.7), 40).speed(0.2F, 0.5F).inherit(f.scale(e.speed() * 0.6)).burst(3);
                if (i == 0 && age % 2 == 0) Mizu.haze(c, 2.0F * s).at(base.add(f.scale(0.4 * h))).sphere(0.9F).dir(UP(f, 0.8), 40).speed(0.06F, 0.2F).inherit(f.scale(e.speed() * 0.7)).burst(1);
                // 風に千切れて背へ流れる潮煙
                if (i == 1 && age % 3 == 0) Mizu.haze(c, 1.5F * s).at(lip.add(0, 0.4 * s, 0).subtract(f.scale(0.4 * h))).sphere(0.7F).dir(f.scale(-0.4).add(0, 1, 0), 40).speed(0.05F, 0.12F).inherit(f.scale(e.speed() * 0.6)).burst(1);
            }
            if (age % 3 == 1) {
                edge(c.rand(0.15F, 0.85F), q);
                c.debris(at.add(q.x, q.y + 0.2, q.z).add(f.scale(0.45 * h)), UP(f, 1), 0.5F, 0.55F, 4, 0.32F);
            }
            if (age % 5 == 0) FxScreen.shake(0.30F * s, 7, at, 30);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (!ready(partial)) return;
            wave.draw(d, at, line, a, CoreCurve.smooth((e.fade(partial) - 0.15F) / 0.85F));
        }
    }

    // ------------------------------------------------------------ 海

    /** 道を沈めた海。平らな水面が低い所を満たし、高い所と家は水の上に残る。流木が漂い、水が引く時は高い所から顔を出す */
    private static final class Sea extends BodyFx<JutsuZone> implements Suimen.Sea {
        private static final int LONG = (int) (Daikaishou.LENGTH + Daikaishou.START) + 6, COLS = 22;
        private final Vec3 f, r, home;
        private final float[] level = new float[(LONG + 1) * (COLS + 1)], floor = new float[level.length];
        private final FxStyle deep = FxStyle.tile("nami", "noise").uvA(1.7F, 11F).scrollA(0.003F, -0.008F).uvB(1.6F, 3.8F).scrollB(0.002F, 0.004F).warp(0.20F).calm(0.52F).ramp(SuiryuuShoutenFx.RYUU).heat(0.95F).glow(0).bloom(0).refract().alpha(0.88F).lit(0.40F).edgeSoft(0).soft(0.10F);
        private final FxStyle foam = Mizu.lines(1.7F, 11F, 0.003F, -0.008F).heat(1.4F).lit(0.4F).edgeSoft(0).soft(0.03F), shore = Mizu.claws(20, 0.004F).lit(0.45F);
        private final FxStyle[] wood = new FxStyle[7];
        private final float[] log = new float[wood.length * 4];
        private float a, reach, depth;

        Sea(JutsuZone e) {
            super(e);
            home = e.position();
            f = Vec3.directionFromRotation(0, e.fxParam());
            r = new Vec3(-f.z, 0, f.x);
            FxGround g = FxGround.around(c.level, home.add(f.scale(LONG * 0.5 - 5)), LONG * 0.5F + 4);
            for (int i = 0; i < level.length; i++) {
                Vec3 p = grid(i % (LONG + 1), i / (LONG + 1));
                floor[i] = (float) (g.height(p.x, p.z) - home.y);
                level[i] = Mth.clamp(floor[i], -4, 1.1F);
            }
            // 水は平らになろうとする。地面の高さを広くならした面を、海の底の基準にする
            float[] tmp = new float[level.length];
            for (int n = 0; n < 8; n++) {
                for (int j = 0; j <= COLS; j++) for (int i = 0; i <= LONG; i++) {
                    float sum = 0;
                    for (int k = 0; k < 9; k++) sum += level[Mth.clamp(j + k / 3 - 1, 0, COLS) * (LONG + 1) + Mth.clamp(i + k % 3 - 1, 0, LONG)];
                    tmp[j * (LONG + 1) + i] = sum / 9;
                }
                System.arraycopy(tmp, 0, level, 0, level.length);
            }
            for (int i = 0; i < wood.length; i++) {
                BlockState b = i % 3 == 0 ? Blocks.OAK_LOG.defaultBlockState() : i % 3 == 1 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.STRIPPED_OAK_LOG.defaultBlockState();
                wood[i] = FxStyle.block(b, BlockPos.containing(home)).soft(0);
                log[i * 4] = c.rand(3, LONG - 9);
                log[i * 4 + 1] = c.rand(-0.75F, 0.75F);
                log[i * 4 + 2] = c.rand(0, 360);
                log[i * 4 + 3] = c.rand(0.45F, 1.15F);
            }
            Suimen.add(this);
            LoopSound.follow(e, "suiton.daikaishou.sea", 1.1F, () -> !e.ending()).fade(30, 40);
        }

        /** i=奥行き（1マスごと、術者の後ろ5から） j=横（幅に合わせて開く） */
        private Vec3 grid(int i, int j) {
            float dist = i - 5, w = Daikaishou.half(dist) * 1.1F * (j * 2F / COLS - 1);
            return home.add(f.scale(dist)).add(r.scale(w));
        }

        private float sample(float[] of, double dist, double x) {
            double i = Mth.clamp(dist + 5, 0, LONG - 0.001), j = Mth.clamp((x / 1.1 + 1) * 0.5 * COLS, 0, COLS - 0.001);
            int a0 = (int) i, b0 = (int) j, w = LONG + 1;
            float u = (float) (i - a0), v = (float) (j - b0);
            return Mth.lerp(v, Mth.lerp(u, of[b0 * w + a0], of[b0 * w + a0 + 1]), Mth.lerp(u, of[(b0 + 1) * w + a0], of[(b0 + 1) * w + a0 + 1]));
        }

        /** 水面の高さ（home から）。x=幅の割合 -1..1 */
        private float top(double dist, double x) {
            float edge = CoreCurve.smooth((float) ((1.02 - Math.abs(x)) * 4)), swell = 0.10F * Mth.sin((float) dist * 0.62F - a * 0.13F + 0.8F * Mth.sin((float) x * 3)) + 0.06F * Mth.sin((float) (dist * 0.31 + x * 7) + a * 0.10F);
            return sample(level, dist, x) + (depth + swell * Math.min(1, depth * 2)) * (0.25F + 0.75F * edge);
        }

        @Override public boolean gone() { return e.isRemoved(); }

        @Override
        public double top(Player who) {
            if (!Suimen.mine(e.getOwner(), who) || e.fade(1) > 0.6F) return Double.NaN;
            Vec3 d = who.position().subtract(home);
            double dist = d.dot(f), x = d.dot(r) / Daikaishou.half(dist);
            if (dist < -4 || dist > reach - 0.5 || Math.abs(x) > 0.96) return Double.NaN;
            float y = top(dist, x);
            return y < sample(floor, dist, x) + 0.05F ? Double.NaN : home.y + y;
        }

        private void calc(float partial) {
            a = age + partial;
            reach = e.radius(partial);
            depth = e.height(partial) * CoreCurve.back((a + 1) / 9F) * (1 - 1.12F * CoreCurve.smooth(e.fade(partial)));
        }

        @Override
        protected void update() {
            calc(1);
            if (e.ending()) return;
            // 歩く者の足元に立つ波紋と、押し分けられる水
            if (age % 3 == 0) for (LivingEntity t : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(home, home.add(f.scale(reach))).inflate(9, 4, 9))) {
                Vec3 d = t.position().subtract(home);
                double dist = d.dot(f), x = d.dot(r) / Daikaishou.half(dist);
                if (dist < -4 || dist > reach || Math.abs(x) > 1 || t.distanceToSqr(t.xo, t.getY(), t.zo) < 0.0012) continue;
                Vec3 p = new Vec3(t.getX(), home.y + top(dist, x) + 0.04, t.getZ());
                if (Math.abs(p.y - t.getY()) > 2) continue;
                Mizu.ripple(c, p, 0.8F, 0, 14);
                Mizu.drops(c, 0.045F).at(p).ring(0.35F, 0.2F).upward(35).speed(0.08F, 0.22F).life(8, 16).burst(5);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            calc(partial);
            if (depth <= 0.01F) return;
            float gone = CoreCurve.smooth(e.fade(partial));
            int rows = Math.min(LONG, Mth.ceil(reach + 6));
            float len = reach + 5;
            // 海面。波の筋は流れを横切る向き。uvA は全長で一定にして、模様を地面に留める
            float n = 11F * len / LONG;
            for (int k = 0; k < 2; k++) {
                boolean white = k == 1;
                d.at(home).cloth(white ? foam.uvA(1.7F, n) : deep.uvA(1.7F, n).uvB(1.6F, n * 0.35F), COLS, rows, (u, v, o) -> {
                    float dist = v * len - 5, x = u * 2 - 1, w = Daikaishou.half(dist), ax = Math.abs(x);
                    float ragged = 1 + 0.07F * Mth.sin(dist * 1.3F + x * 3) + 0.05F * Mth.sin(dist * 3.1F);
                    float y = top(dist, x), water = y - sample(floor, dist, x);
                    // 筋は岸へ向かって後ろへ撓む
                    float bow = dist - 1.6F * x * x + 0.35F * Mth.sin(x * 5 + dist * 0.7F);
                    o.set((float) (f.x * bow + r.x * w * x * ragged), y + (white ? 0.03F : 0), (float) (f.z * bow + r.z * w * x * ragged));
                    float front = CoreCurve.smooth((reach - dist) / 1.6F), rim = Math.min(CoreCurve.clamp((1 - ax) * 7), Math.min(CoreCurve.clamp(water * 5), front));
                    float swell = Mth.sin(dist * 0.62F - a * 0.13F + 0.8F * Mth.sin(x * 3));
                    if (white) o.erode = Mth.clamp(0.93F - 0.20F * swell - 0.22F * Mth.sin(dist * 0.35F + x * 5 + a * 0.04F) * Mth.sin(x * 4 - dist * 0.2F), 0.45F, 1) + (1 - rim) + gone * 0.5F;
                    else {
                        o.heat = 0.62F + 0.20F * swell + 0.30F * (1 - CoreCurve.clamp(water / 1.2F));
                        o.erode = Mth.clamp(1 - rim, 0, 1);
                    }
                });
            }
            // 岸に寄せる泡の爪。両岸と術者の後ろを一筆で囲む
            float back = 4.6F, all = reach * 2 + back * 2;
            d.at(home).cloth(shore.erode(0.10F + 0.9F * gone), 80, 2, (u, v, o) -> {
                float s = u * all - all / 2, sg = Math.signum(s), q = Math.max(0, Math.abs(s) - back), dist, x;
                if (q > 0) {
                    dist = q;
                    x = sg;
                } else {
                    float an = s / back * Mth.HALF_PI;
                    dist = -4.4F * Mth.cos(an);
                    x = Mth.sin(an);
                }
                float w = Daikaishou.half(q > 0 ? dist : 0) * 0.94F, ragged = 1 + 0.07F * Mth.sin(dist * 1.3F + x * 3) + 0.05F * Mth.sin(dist * 3.1F), out = (0.70F + 0.18F * Mth.sin(s * 1.7F + a * 0.08F)) * v - 0.18F;
                float ox = q > 0 ? 0 : -Mth.cos(s / back * Mth.HALF_PI) * out, side = x * (w * ragged + out);
                float gy = sample(floor, dist, Mth.clamp(x, -1.05F, 1.05F));
                o.set((float) (f.x * (dist + ox) + r.x * side), Math.max(gy, Mth.lerp(v, top(dist, x * 0.95F), gy)) + 0.05F + 0.16F * v * (1 - v), (float) (f.z * (dist + ox) + r.z * side));
                o.erode = Math.max(0, Math.abs(s) - (all / 2 - 1.5F)) * 0.6F;
            });
            // 流木
            float drift = 1 - (float) Math.exp(-a * 0.006F);
            for (int i = 0; i < wood.length; i++) {
                float dist = log[i * 4] + 5.5F * drift, x = log[i * 4 + 1], born = CoreCurve.smooth((reach - dist - 7) / 3F), big = log[i * 4 + 3];
                if (born <= 0 || e.fade(partial) > 0.92F) continue;
                float w = Daikaishou.half(dist), y = Math.max(top(dist, x), sample(floor, dist, x) + 0.12F), roll = 7 * Mth.sin(a * 0.11F + i * 2);
                d.at(home.add(f.scale(dist)).add(r.scale(x * w)).add(0, y + 0.02 + 0.05 * Mth.sin(a * 0.14F + i), 0)).rotY(log[i * 4 + 2] + a * (i % 2 == 0 ? 0.35F : -0.25F)).rotX(roll).rotZ(5 * Mth.sin(a * 0.09F + i));
                float th = i % 3 == 1 ? 0.06F : 0.14F;
                d.box(wood[i], 0.9F * big * born, th * born, (i % 3 == 1 ? 0.24F : 0.14F) * born);
            }
        }
    }
}
