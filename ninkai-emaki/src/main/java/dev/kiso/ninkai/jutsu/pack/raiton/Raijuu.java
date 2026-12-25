package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷獣召来: 掌の下の割れ目から六本脚の雷獣が躍り出て、角を曲がり段差を越えて獲物を追う。
 * すれ違う敵を痺れさせ、間合いに入ると跳びかかって噛みつき、天へ吠えて放電し、稲妻になって空へ帰る。
 * 放ってしまえば術者は自由に動ける。走っている間に左クリックで、その場で吠えさせることもできる。水の上では速い。
 */
public final class Raijuu extends Jutsu {
    /** 見た目へ渡す様子 */
    public static final int EMERGE = 0, RUN = 1, LEAP = 2, HOWL = 3, PROWL = 4;
    /** 噛みついて（または命じられて）から放電するまで */
    public static final int GATHER = 8;
    /** 跳びかかり: 沈み込み、宙にいる長さ */
    public static final int CROUCH = 3, FLIGHT = 7;
    private static final int LIFE = 100;
    private static final float REACH = 4.4F;
    private static final double SPEED = 0.78;

    public Raijuu(Properties p) {
        super(p);
    }

    private static final class Hunt {
        @Nullable JutsuZone beast;
        @Nullable LivingEntity prey;
        final Set<Integer> grazed = new HashSet<>();
        Vec3 goal = Vec3.ZERO, dir = Vec3.ZERO, from = Vec3.ZERO;
        double speed = 0.35;
        int phase, t, age, side = 1, detour;
        boolean wet;
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.raiton.raijuu.follow", 12, LIFE - 14, ctx -> {
            Hunt h = ctx.data(Hunt.class);
            if (h != null && h.beast != null && !h.beast.ending() && h.phase != HOWL) enter(ctx, h, HOWL);
        });
    }

    @Override
    public void execute(JutsuContext ctx) {
        Hunt h = ctx.data(Hunt.class, Hunt::new);
        h.prey = ctx.target(28, 16);
        h.dir = ctx.forward();
        h.goal = h.prey != null ? h.prey.position() : ctx.aimGround(28);
        ctx.sound("raiton.raijuu.palm", 1.1F, 1F);
        // 掌が地に着く時に割れ目が走り、獣が躍り出る
        ctx.later(1, () -> {
            Vec3 me = ctx.groundOr(ctx.caster.position(), 1, 3), hole = footing(ctx, me, h.dir, 3.6);
            if (hole == null) hole = me;
            ctx.fxOn("call").pos(me).target(hole).dir(h.dir).range(80).send();
            ctx.soundAt(hole, "raiton.raijuu.call", 1.7F, 1F);
            h.beast = JutsuZone.make(ctx, "raiton/raijuu/beast").cylinder(1, 2).life(LIFE + 60).fade(18).onTick(z -> hunt(ctx, h, z)).place(hole);
            h.beast.setVelocity(h.dir.scale(0.3));
            for (LivingEntity t : ctx.enemies(hole, 1.8)) Hit.of(ctx).share(0.2F).from(me).knockback(0.5).launch(0.35).effect(NkEffects.PARALYSIS, 16).apply(t);
        });
    }

    private static void enter(JutsuContext ctx, Hunt h, int phase) {
        h.phase = phase;
        h.t = 0;
        JutsuZone z = h.beast;
        if (z == null) return;
        z.setParam(phase);
        switch (phase) {
            case LEAP -> ctx.soundAt(z.position(), "raiton.raijuu.leap", 1.3F, 1F);
            case HOWL -> {
                ctx.closeFollowUp();
                ctx.soundAt(z.position(), "raiton.raijuu.howl", 1.7F, 1F);
            }
            default -> { }
        }
    }

    /** 毎tick。領域はこの直前に、前の tick に決めた速さで動いている */
    private static void hunt(JutsuContext ctx, Hunt h, JutsuZone z) {
        if (z.ending()) return;
        if (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level()) {
            z.setVelocity(Vec3.ZERO);
            z.finish();
            return;
        }
        h.t++;
        h.age++;
        Vec3 at = z.position();
        if (h.prey != null && (!h.prey.isAlive() || h.prey.level() != z.level() || h.prey.distanceToSqr(at) > 48 * 48)) h.prey = null;
        if (h.phase != HOWL && h.phase != EMERGE) {
            graze(ctx, h, at);
            if (h.age > LIFE - GATHER) enter(ctx, h, HOWL);
        }
        switch (h.phase) {
            case EMERGE -> {
                double room = h.prey == null ? 9 : h.prey.position().subtract(at).horizontalDistance();
                if (h.prey != null && h.t > 2) turn(h, h.prey.position().subtract(at), 14);
                run(ctx, h, z, at, room < 4 ? 0.06 : 0.34);
                if (h.t >= 7) enter(ctx, h, RUN);
            }
            case RUN -> chase(ctx, h, z, at);
            case PROWL -> prowl(ctx, h, z, at);
            case LEAP -> leap(ctx, h, z, at);
            default -> howl(ctx, h, z, at);
        }
    }

    private static void seek(JutsuContext ctx, Hunt h, Vec3 at) {
        if (h.prey != null || h.age % 3 != 0) return;
        for (LivingEntity t : ctx.enemies(at.add(0, 0.8, 0), 14)) {
            if (!Targets.lineOfSight(ctx.level, at.add(0, 1.2, 0), t)) continue;
            h.prey = t;
            if (h.phase == PROWL) enter(ctx, h, RUN);
            return;
        }
    }

    private static void chase(JutsuContext ctx, Hunt h, JutsuZone z, Vec3 at) {
        seek(ctx, h, at);
        if (h.prey != null) h.goal = h.prey.position();
        Vec3 to = h.goal.subtract(at);
        double flat = to.horizontalDistance();
        if (h.prey != null) {
            double gap = flat - h.prey.getBbWidth() * 0.5;
            if (gap < 5.2 && Math.abs(to.y) < 4.5 && Targets.lineOfSight(ctx.level, at.add(0, 1.2, 0), h.prey)) {
                enter(ctx, h, LEAP);
                h.from = at;
                h.dir = flat < 0.1 ? h.dir : to.multiply(1, 0, 1).normalize();
                run(ctx, h, z, at, 0.22);
                return;
            }
        } else if (flat < 1.6) {
            enter(ctx, h, PROWL);
            return;
        }
        if (h.age % 5 == 0) h.wet = Flood.wet(ctx.level, at.add(0, 0.1, 0)) || !ctx.level.getFluidState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.3, at.z)).isEmpty();
        h.speed += (SPEED * (h.wet ? 1.35 : 1) - h.speed) * 0.22;
        turn(h, to, flat < 7 ? 26 : 15);
        run(ctx, h, z, at, h.speed);
    }

    /** 獲物を見失った。鼻を利かせて輪を描き、それでも居なければ吠えて帰る */
    private static void prowl(JutsuContext ctx, Hunt h, JutsuZone z, Vec3 at) {
        seek(ctx, h, at);
        if (h.phase != PROWL) return;
        h.speed += (0.24 - h.speed) * 0.3;
        turn(h, h.dir.yRot(-0.12F * h.side), 8);
        run(ctx, h, z, at, h.speed);
        if (h.t > 36) enter(ctx, h, HOWL);
    }

    private static void turn(Hunt h, Vec3 to, float max) {
        if (h.detour > 0) {
            h.detour--;
            return;
        }
        if (to.horizontalDistanceSqr() < 0.04) return;
        double now = Mth.atan2(h.dir.z, h.dir.x), want = Mth.atan2(to.z, to.x);
        float d = Mth.clamp(Mth.wrapDegrees((float) ((want - now) * Mth.RAD_TO_DEG)), -max, max) * Mth.DEG_TO_RAD;
        h.dir = new Vec3(Math.cos(now + d), 0, Math.sin(now + d));
    }

    /** 向いた方へ走る。登れない壁なら、進める向きを左右に探して回り込む */
    private static void run(JutsuContext ctx, Hunt h, JutsuZone z, Vec3 at, double speed) {
        for (int i = 0; i < 9; i++) {
            float off = (i + 1) / 2 * 32 * (i % 2 == 1 ? h.side : -h.side);
            Vec3 d = i == 0 ? h.dir : h.dir.yRot(off * Mth.DEG_TO_RAD), next = footing(ctx, at, d, speed), ahead = footing(ctx, at, d, speed + 1.1);
            if (next == null || ahead == null && i < 8) continue;
            if (i > 0) {
                if (i % 2 == 0) h.side = -h.side;
                h.dir = d;
                h.detour = 5;
            }
            // 高い所へは少し手前から跳ね上がる
            double y = ahead != null && ahead.y > next.y + 0.3 ? Mth.lerp(0.55, next.y, ahead.y) : next.y;
            z.setVelocity(new Vec3(next.x - at.x, Mth.clamp(y - at.y, -0.75, 0.8), next.z - at.z));
            return;
        }
        z.setVelocity(Vec3.ZERO);
        if (h.phase == RUN || h.phase == PROWL) enter(ctx, h, HOWL);
    }

    /** そこに立てるか。三段までの段差は跳び上がり、水の上は走れる */
    @Nullable
    private static Vec3 footing(JutsuContext ctx, Vec3 at, Vec3 dir, double step) {
        Vec3 to = at.add(dir.scale(step));
        for (double up = 1.2; up < 4; up += 1) {
            Vec3 g = ctx.surface(to, up, 8);
            if (g != null && g.y < to.y + up - 0.05) return g;
        }
        return null;
    }

    /** 駆け抜けざまに触れた敵は痺れる（1体に1回） */
    private static void graze(JutsuContext ctx, Hunt h, Vec3 at) {
        for (LivingEntity t : ctx.enemies(at.add(0, 0.9, 0), 1.35)) {
            if (t == h.prey && h.phase == LEAP || !h.grazed.add(t.getId())) continue;
            ctx.fxOn(t, "graze").pos(at.add(0, 1.1, 0)).target(t).send();
            ctx.soundAt(Targets.center(t), "raiton.raijuu.graze", 1F, 0.95F + ctx.random.nextFloat() * 0.12F);
            Hit.of(ctx).share(0.2F).from(at).dir(h.dir.yRot(0.9F * h.side)).knockback(0.45).launch(0.2).effect(NkEffects.PARALYSIS, 24).apply(t);
        }
    }

    private static void leap(JutsuContext ctx, Hunt h, JutsuZone z, Vec3 at) {
        if (h.prey == null) {
            enter(ctx, h, RUN);
            chase(ctx, h, z, at);
            return;
        }
        int n = h.t - CROUCH;
        Vec3 jaws = h.prey.position().subtract(h.dir.scale(2.15 + h.prey.getBbWidth() * 0.35));
        if (n < 0) {
            h.from = at;
            Vec3 to = h.prey.position().subtract(at);
            turn(h, to, 40);
            // 近すぎる獲物には、身を引いて溜めてから跳ぶ
            Vec3 back = to.horizontalDistance() < 4.6 ? footing(ctx, at, h.dir.scale(-1), 0.42) : null;
            if (back != null) z.setVelocity(new Vec3(back.x - at.x, Mth.clamp(back.y - at.y, -0.75, 0.8), back.z - at.z));
            else run(ctx, h, z, at, 0.10);
            return;
        }
        if (n < FLIGHT) {
            // 相手が逃げても、宙で追いつく
            float u = (n + 1) / (float) FLIGHT;
            Vec3 to = jaws.distanceTo(h.from) > 9 ? h.from.add(jaws.subtract(h.from).normalize().scale(9)) : jaws;
            Vec3 p = h.from.lerp(to, u).add(0, 5.0 * u * (1 - u), 0);
            z.setVelocity(p.subtract(at));
            return;
        }
        LivingEntity t = h.prey;
        if (t.position().distanceTo(at) < 4.2) {
            ctx.fxOn(t, "bite").pos(Targets.center(t)).dir(h.dir).scale(Mth.clamp(t.getBbHeight() / 1.9F, 0.8F, 2F)).send();
            ctx.soundAt(Targets.center(t), "raiton.raijuu.bite", 1.5F, 1F);
            Hit.of(ctx).share(0.35F).dir(h.dir).knockback(0.1).hitstun(GATHER + 4).hitstop(3).heavy().effect(NkEffects.PARALYSIS, 30).apply(t);
        }
        enter(ctx, h, HOWL);
        howl(ctx, h, z, at);
    }

    /** 身を縮めて溜め、天へ吠えて放電する */
    private static void howl(JutsuContext ctx, Hunt h, JutsuZone z, Vec3 at) {
        Vec3 g = ctx.surface(at, 1.2, 8);
        z.setVelocity(g == null ? Vec3.ZERO : new Vec3(0, Mth.clamp(g.y - at.y, -0.7, 0.4), 0));
        if (h.t < GATHER) return;
        Vec3 c = g == null ? at : g;
        z.setVelocity(Vec3.ZERO);
        z.finish();
        ctx.fx("burst", c).dir(h.dir).scale(1).range(128).send();
        ctx.soundAt(c, "raiton.raijuu.burst", 2.4F, 1F);
        List<LivingEntity> near = ctx.enemies(c.add(0, 0.9, 0), REACH);
        for (LivingEntity t : near) {
            boolean main = t == h.prey;
            Hit.of(ctx).share(main ? 0.8F : 0.6F).from(c).knockback(main ? 0.7 : 1.0).launch(main ? 0.65 : 0.45).heavy().effect(NkEffects.PARALYSIS, 40).apply(t);
        }
        for (LivingEntity t : Flood.conduct(ctx, c, 2, 10)) if (!near.contains(t)) Hit.of(ctx).share(0.35F).effect(NkEffects.PARALYSIS, 30).apply(t);
        Terrain.by(ctx).lining(Terrain.SCORCHED).debris(12, 0.5F).crater(c, 1.8, 0.9);
    }
}
