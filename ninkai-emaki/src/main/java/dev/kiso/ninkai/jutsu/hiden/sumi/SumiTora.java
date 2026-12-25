package dev.kiso.ninkai.jutsu.hiden.sumi;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.item.hiden.OofudeItem;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * 墨染流・墨虎三連: 大筆で宙に大きな弧を一息に引く。その下で三頭の虎が一筆ずつ描き上がり、弧を破って躍り出る。
 * 虎はそれぞれ別の獲物を選んで駆け、跳びかかって噛みつき、墨の飛沫に還って目を塞ぐ。獲物が居なければ狙った所へ走って砕ける。
 */
public final class SumiTora extends Jutsu {
    /** 見た目へ渡す様子（{@code fxParam} の整数部。小数部 .5 は墨の足りない痩せた虎） */
    public static final int PAINT = 0, EMERGE = 1, RUN = 2, LEAP = 3, CLING = 4, BURST = 5;
    /** 発動 → 筆が弧を引き始める / 引き終える / 虎が見え始める（player/fude_tora と同じ） */
    public static final int STROKE = 7, DRAWN = 10, SHOW = 9;
    /** 描き上がって飛び出すまで、三頭のずれ、宙にいる長さ */
    public static final int PAINTING = 9, STAGGER = 2, FLY = 9;
    /** 跳びかかり: 沈み、飛ぶ */
    public static final int CROUCH = 2, FLIGHT = 6;
    /** 噛んでから砕けるまで */
    public static final int GRIP = 13;
    private static final int LIFE = 96, INK = 45;
    private static final double SPEED = 0.74;

    public SumiTora(Properties p) {
        super(p);
    }

    private static final class Pack {
        final List<Tiger> all = new ArrayList<>();
        float ink = 1;
    }

    private static final class Tiger {
        final int n;
        JutsuZone zone;
        @Nullable LivingEntity prey;
        Vec3 dir, goal, from = Vec3.ZERO, land = Vec3.ZERO;
        double speed = 0.5;
        int phase, t, age, detour, side;

        Tiger(int n, Vec3 dir) {
            this.n = n;
            this.dir = dir;
            side = n == 1 ? 1 : -1;
        }
    }

    @Override
    public void execute(JutsuContext ctx) {
        Pack pack = ctx.data(Pack.class, Pack::new);
        pack.ink = OofudeItem.spend(ctx.caster, INK);
        Vec3 f = ctx.forward();
        ctx.fxOn("arch").pos(ctx.groundOr(ctx.caster.position(), 1, 3)).dir(f).params(pack.ink).range(96).send();
        ctx.later(STROKE - 1, () -> ctx.sound("hiden.sumi_tora.stroke", 1.4F, 1F));
        ctx.later(SHOW, () -> {
            Vec3 me = ctx.groundOr(ctx.caster.position(), 1, 3), r = f.cross(new Vec3(0, 1, 0));
            for (int n = 0; n < 3; n++) {
                int k = n == 0 ? 0 : n == 1 ? 1 : -1;
                // 左右の虎は、互いに前を横切って跳び出す
                Tiger t = new Tiger(n, f.yRot(k * 58 * Mth.DEG_TO_RAD));
                Vec3 at = me.add(f.scale(n == 0 ? 3.9 : 3.0)).add(r.scale(k * 2.3));
                at = ctx.groundOr(at, 2, 4).add(0, n == 0 ? 0.95 : 0.35, 0);
                t.goal = ctx.aimGround(22).add(r.scale(k * 2.6));
                t.zone = JutsuZone.make(ctx, "hiden/sumi_tora/tiger").cylinder(1, 2).param(pack.ink < 0.5F ? 0.5F : 0).life(LIFE + 40).fade(6).onTick(z -> tick(ctx, pack, t, z)).place(at);
                t.zone.setVelocity(t.dir.scale(0.01));
                pack.all.add(t);
            }
        });
        for (int i = 0; i < 4; i++) {
            float p = 0.94F + i * 0.04F;
            ctx.later(SHOW + 2 + i * 2, () -> ctx.sound("hiden.sumi_tora.stripe", 1F, p));
        }
    }

    private static void enter(JutsuContext ctx, Pack pack, Tiger t, int phase) {
        t.phase = phase;
        t.t = 0;
        t.zone.setParam(phase + (pack.ink < 0.5F ? 0.5F : 0));
        Vec3 at = t.zone.position();
        switch (phase) {
            case EMERGE -> ctx.soundAt(at, "hiden.sumi_tora.roar", t.n == 0 ? 1.5F : 0.9F, 0.94F + 0.07F * t.n);
            case LEAP -> ctx.soundAt(at, "hiden.sumi_tora.leap", 1.1F, 0.95F + 0.05F * t.n);
            default -> { }
        }
    }

    private static void tick(JutsuContext ctx, Pack pack, Tiger t, JutsuZone z) {
        if (z.ending()) return;
        if (!ctx.caster.isAlive() || ctx.caster.isRemoved() || ctx.caster.level() != z.level()) {
            z.setVelocity(Vec3.ZERO);
            z.finish();
            return;
        }
        t.t++;
        t.age++;
        Vec3 at = z.position();
        if (t.prey != null && (!t.prey.isAlive() || t.prey.level() != z.level() || t.prey.distanceToSqr(at) > 40 * 40)) {
            t.prey = null;
            if (t.phase == CLING) {
                burst(ctx, pack, t, z, at);
                return;
            }
        }
        switch (t.phase) {
            case PAINT -> {
                z.setVelocity(t.dir.scale(0.01));
                if (t.t < PAINTING + t.n * STAGGER) return;
                choose(ctx, pack, t);
                Vec3 to = footing(ctx, at, t.dir, t.n == 0 ? 6.0 : 5.0);
                if (to == null) to = footing(ctx, at, t.dir, 3.0);
                t.from = at;
                t.land = to != null ? to : ctx.groundOr(at, 1, 4);
                enter(ctx, pack, t, EMERGE);
                fly(z, at, t.from, t.land, 0, FLY, 0.9);
            }
            case EMERGE -> {
                if (t.t < FLY) fly(z, at, t.from, t.land, t.t, FLY, 0.9);
                else {
                    enter(ctx, pack, t, RUN);
                    chase(ctx, pack, t, z, at);
                }
            }
            case RUN -> chase(ctx, pack, t, z, at);
            case LEAP -> leap(ctx, pack, t, z, at);
            default -> cling(ctx, pack, t, z, at);
        }
    }

    /** 弧を描いて飛ぶ。次の tick の場所へ */
    private static void fly(JutsuZone z, Vec3 at, Vec3 from, Vec3 to, int n, int all, double high) {
        double u = Math.min(1, (n + 1) / (double) all);
        z.setVelocity(from.lerp(to, u).add(0, 4 * high * u * (1 - u), 0).subtract(at));
    }

    /** なるべく、仲間がまだ狙っていない獲物を */
    private static void choose(JutsuContext ctx, Pack pack, Tiger t) {
        LivingEntity aimed = ctx.target(28, 14), best = null;
        double score = Double.MAX_VALUE;
        Vec3 me = ctx.caster.position(), at = t.zone.position();
        List<LivingEntity> all = new ArrayList<>(ctx.enemies(me.add(ctx.forward().scale(11)), 14));
        if (aimed != null && !all.contains(aimed)) all.add(aimed);
        for (LivingEntity e : all) {
            if (!Targets.lineOfSight(ctx.level, at.add(0, 1.4, 0), e) && e != aimed) continue;
            int taken = 0;
            for (Tiger o : pack.all) if (o != t && o.prey == e) taken++;
            Vec3 to = e.position().subtract(at);
            double s = to.length() + taken * 18 - (e == aimed && t.n == 0 ? 14 : 0) - to.multiply(1, 0, 1).normalize().dot(t.dir) * 4;
            if (s < score) {
                score = s;
                best = e;
            }
        }
        t.prey = best;
    }

    private static void chase(JutsuContext ctx, Pack pack, Tiger t, JutsuZone z, Vec3 at) {
        if (t.prey == null && t.age % 4 == 0) choose(ctx, pack, t);
        if (t.prey != null) t.goal = t.prey.position();
        Vec3 to = t.goal.subtract(at);
        double flat = to.horizontalDistance(), gap = flat - (t.prey == null ? 0 : t.prey.getBbWidth() * 0.5);
        if (gap < 5.0 && Math.abs(to.y) < 4 || t.age > LIFE) {
            t.from = at;
            if (flat > 0.1) t.dir = to.multiply(1, 0, 1).normalize();
            enter(ctx, pack, t, LEAP);
            run(ctx, pack, t, z, at, 0.25);
            return;
        }
        t.speed += (SPEED - t.speed) * 0.25;
        turn(t, to, flat < 7 ? 26 : 16);
        run(ctx, pack, t, z, at, t.speed);
    }

    private static void turn(Tiger t, Vec3 to, float max) {
        if (t.detour > 0) {
            t.detour--;
            return;
        }
        if (to.horizontalDistanceSqr() < 0.04) return;
        double now = Mth.atan2(t.dir.z, t.dir.x), want = Mth.atan2(to.z, to.x);
        float d = Mth.clamp(Mth.wrapDegrees((float) ((want - now) * Mth.RAD_TO_DEG)), -max, max) * Mth.DEG_TO_RAD;
        t.dir = new Vec3(Math.cos(now + d), 0, Math.sin(now + d));
    }

    /** 向いた方へ走る。行き止まりなら左右へ振って回り込み、どこへも行けなければその場で砕ける */
    private static void run(JutsuContext ctx, Pack pack, Tiger t, JutsuZone z, Vec3 at, double speed) {
        for (int i = 0; i < 8; i++) {
            Vec3 d = i == 0 ? t.dir : t.dir.yRot((i + 1) / 2 * 35 * (i % 2 == 1 ? t.side : -t.side) * Mth.DEG_TO_RAD), next = footing(ctx, at, d, speed), ahead = footing(ctx, at, d, speed + 1.0);
            if (next == null || ahead == null) continue;
            if (i > 0) {
                t.dir = d;
                t.detour = 4;
            }
            double y = ahead.y > next.y + 0.3 ? Mth.lerp(0.5, next.y, ahead.y) : next.y;
            z.setVelocity(new Vec3(next.x - at.x, Mth.clamp(y - at.y, -0.75, 0.8), next.z - at.z));
            return;
        }
        if (t.phase == RUN) burst(ctx, pack, t, z, at);
        else z.setVelocity(Vec3.ZERO);
    }

    @Nullable
    private static Vec3 footing(JutsuContext ctx, Vec3 at, Vec3 dir, double step) {
        Vec3 to = at.add(dir.scale(step));
        for (double up = 1.2; up < 4; up += 1) {
            Vec3 g = ctx.surface(to, up, 8);
            if (g != null && g.y < to.y + up - 0.05) return g;
        }
        return null;
    }

    private static void leap(JutsuContext ctx, Pack pack, Tiger t, JutsuZone z, Vec3 at) {
        int n = t.t - CROUCH;
        if (n < 0) {
            t.from = at;
            if (t.prey != null) turn(t, t.prey.position().subtract(at), 40);
            run(ctx, pack, t, z, at, 0.12);
            return;
        }
        Vec3 to = t.prey == null ? t.goal : grip(t);
        if (to.distanceTo(t.from) > 9) to = t.from.add(to.subtract(t.from).normalize().scale(9));
        if (n < FLIGHT) {
            fly(z, at, t.from, to, n, FLIGHT, 1.1);
            return;
        }
        if (t.prey == null || t.prey.position().distanceTo(at) > 4) {
            burst(ctx, pack, t, z, at);
            return;
        }
        enter(ctx, pack, t, CLING);
        bite(ctx, pack, t);
        cling(ctx, pack, t, z, at);
    }

    /** 立ち上がって抱え込む足の位置 */
    private static Vec3 grip(Tiger t) {
        return t.prey.position().subtract(t.dir.scale(1.25 + t.prey.getBbWidth() * 0.5));
    }

    private static void bite(JutsuContext ctx, Pack pack, Tiger t) {
        Vec3 c = Targets.center(t.prey);
        ctx.fxOn(t.prey, "bite").pos(c).dir(t.dir).send();
        ctx.soundAt(c, "hiden.sumi_tora.bite", 1.1F, 0.95F + 0.05F * t.n);
        Hit.of(ctx).share(0.12F * force(pack)).dir(t.dir).knockback(0.05).hitstun(10).hitstop(2).effect(MobEffects.MOVEMENT_SLOWDOWN, 20, 2).apply(t.prey);
    }

    private static float force(Pack pack) {
        return 0.6F + 0.4F * pack.ink;
    }

    private static void cling(JutsuContext ctx, Pack pack, Tiger t, JutsuZone z, Vec3 at) {
        if (t.prey == null || t.t >= GRIP + t.n) {
            burst(ctx, pack, t, z, at);
            return;
        }
        Vec3 to = grip(t), d = to.subtract(at);
        z.setVelocity(d.length() > 1.5 ? d.normalize().scale(1.5) : d.lengthSqr() < 1.0E-6 ? t.dir.scale(0.01) : d);
        if (t.t == 7) bite(ctx, pack, t);
    }

    /** 墨の飛沫に還る */
    private static void burst(JutsuContext ctx, Pack pack, Tiger t, JutsuZone z, Vec3 at) {
        t.phase = BURST;
        z.setParam(BURST);
        z.setVelocity(Vec3.ZERO);
        z.finish();
        Vec3 c = t.prey != null ? Targets.center(t.prey) : at.add(t.dir.scale(0.6)).add(0, 0.7, 0);
        // 最後の一頭が締め
        boolean last = true;
        for (Tiger o : pack.all) last &= o.phase == BURST;
        ctx.fx("burst", c).dir(t.dir).params(pack.ink, last ? 1 : 0).range(96).send();
        ctx.soundAt(c, "hiden.sumi_tora.burst", 1.5F, 0.94F + 0.06F * t.n);
        for (LivingEntity e : ctx.enemies(c, 2.6)) {
            boolean main = e == t.prey;
            ctx.fxOn(e, "blind").send();
            Hit.of(ctx).share((main ? 0.24F : 0.16F) * force(pack)).from(at).knockback(main ? 0.55 : 0.8).launch(0.36).heavy().effect(MobEffects.BLINDNESS, 80).apply(e);
            if (e instanceof Mob m && m.getMaxHealth() < 100) m.setTarget(null);
        }
    }
}
