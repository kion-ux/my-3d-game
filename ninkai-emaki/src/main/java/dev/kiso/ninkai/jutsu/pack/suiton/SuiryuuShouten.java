package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・水龍昇天: 足元の水脈から長さ18の水の龍を呼ぶ。術者の周りを一周する間は胴が壁になって近い敵を払い、
 * 天で吼えてから狙った相手へ真っ逆さまに落ち、呑み込んだまま地の底へ潜る。最後に潮が噴いて打ち上げる。
 */
public final class SuiryuuShouten extends Jutsu {
    public static final float LENGTH = 18F, GIRTH = 0.95F;
    /** 蛇の fxParam に入れる段階 */
    public static final int FLY = 0, ROAR = 1, BITE = 2;
    private static final int ROAR_AT = 31, LOCK = 38, DIVE = 41, STRIKE = 49, POUR = 13;
    private static final double REACH = 30;

    public SuiryuuShouten(Properties p) {
        super(p);
    }

    private static final class Flight {
        Vec3 home = Vec3.ZERO, fwd = Vec3.ZERO, right = Vec3.ZERO, goal = Vec3.ZERO, spring = Vec3.ZERO;
        double top;
        @Nullable LivingEntity prey;
        boolean struck;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Flight f = new Flight();
        f.home = ctx.caster.position();
        f.fwd = ctx.forward();
        f.right = ctx.right();
        f.prey = ctx.target(REACH, 16F);
        f.goal = f.prey == null ? ctx.aimGround(REACH) : under(ctx, f.prey);
        Vec3 way = f.goal.subtract(f.home);
        if (way.horizontalDistance() > 2) {
            f.fwd = new Vec3(way.x, 0, way.z).normalize();
            f.right = new Vec3(-f.fwd.z, 0, f.fwd.x);
        }
        // 天井の低い所では、龍も低く舞う
        f.top = Math.min(11.5, Math.min(room(ctx, f.home), room(ctx, f.goal)) - 1.6);
        f.top = Math.max(3.2, f.top);
        f.spring = ctx.groundOr(ring(f, 46, 5.1, 0.6), 2, 5);
        ctx.fx("call", f.spring).dir(f.fwd).send();
        ctx.sound("suiton.suiryuu_shouten.call", 1.1F, 1F);
        ctx.later(3, () -> {
            ctx.fx("spring", f.spring).dir(f.fwd).send();
            ctx.soundAt(f.spring, "suiton.suiryuu_shouten.rise", 1.8F, 1F);
            Flood.soak(ctx, f.spring, 3.4F, 0.06F, 200);
            Vec3 from = f.spring.subtract(0, 3, 0);
            JutsuSerpent.make(ctx, "suiton/suiryuu_shouten/ryuu").length(LENGTH).radius(1.25F).speed(1.5F).every(14).life(STRIKE + POUR).fade(12)
                .onTick(s -> fly(ctx, f, s)).onHit((s, t) -> brush(ctx, f, s, t)).start(from, new Vec3(0, 1, 0));
        });
    }

    private static double room(JutsuContext ctx, Vec3 p) {
        Vec3 a = p.add(0, 1.2, 0), b = a.add(0, 18, 0);
        HitResult h = ctx.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        return h.getType() == HitResult.Type.MISS ? 99 : h.getLocation().y - p.y;
    }

    private static Vec3 under(JutsuContext ctx, LivingEntity t) {
        return ctx.groundOr(t.position().add(0, 0.5, 0), 1, 8);
    }

    /** 術者のまわりの点。deg 0=正面、右回りに増える */
    private static Vec3 ring(Flight f, double deg, double r, double y) {
        double a = Math.toRadians(deg);
        return f.home.add(f.fwd.scale(Math.cos(a) * r)).add(f.right.scale(Math.sin(a) * r)).add(0, y, 0);
    }

    /** 龍の道。t=地を割ってからの tick。通る点を時刻つきで並べ、間は滑らかな曲線（速さも切れ目なくつながる） */
    private static Vec3 way(Flight f, double t) {
        double h = f.top, low = Math.min(1, h / 9), far = f.goal.subtract(f.home).horizontalDistance(), ahead = Mth.clamp(far + 3, 8, 14);
        // 的の向こうの空まで抜けて、こちらへ身を返す（術者の視界に、吼える顔が見える）
        Vec3 crown = f.home.add(f.fwd.scale(ahead)).add(f.right.scale(2.8)).add(0, h, 0), hang = f.home.add(f.fwd.scale(ahead - 0.8)).add(f.right.scale(-2.4)).add(0, h + 0.3, 0);
        double[] at = {0, 3, 8, 13, 18, 23, 28, 34, DIVE, STRIKE, STRIKE + 3};
        Vec3 dive = f.goal.subtract(hang).normalize().add(0, -0.9, 0).normalize();
        Vec3[] p = {f.spring.subtract(0, 3, 0), new Vec3(f.spring.x, f.home.y + 3.4 * low, f.spring.z), ring(f, 98, 4.7, 4.4 * low), ring(f, 165, 4.6, 3.4 * low), ring(f, 235, 4.8, 3.8 * low), ring(f, 304, 5.4, 5.6 * low),
            ring(f, 356, 7.2, Math.min(h, 7.8)), crown, hang, f.goal, f.goal.add(dive.scale(6.5))};
        int i = 0;
        while (i < at.length - 2 && t >= at[i + 1]) i++;
        double d = at[i + 1] - at[i], k = Mth.clamp((t - at[i]) / d, 0, 1), k2 = k * k, k3 = k2 * k;
        Vec3 v0 = slope(at, p, i), v1 = slope(at, p, i + 1);
        return p[i].scale(2 * k3 - 3 * k2 + 1).add(v0.scale((k3 - 2 * k2 + k) * d)).add(p[i + 1].scale(-2 * k3 + 3 * k2)).add(v1.scale((k3 - k2) * d));
    }

    private static Vec3 slope(double[] at, Vec3[] p, int i) {
        int a = Math.max(0, i - 1), b = Math.min(p.length - 1, i + 1);
        Vec3 v = p[b].subtract(p[a]).scale(1 / (at[b] - at[a]));
        // 天で息を溜める間は、ほとんど漂うだけ
        return at[i] == DIVE ? v.scale(0.35) : v;
    }

    private static void fly(JutsuContext ctx, Flight f, JutsuSerpent s) {
        if (s.ending()) return;
        int t = s.age();
        if (!ctx.caster.isAlive() || ctx.caster.level() != s.level()) {
            s.finish();
            return;
        }
        if (t < LOCK && f.prey != null && f.prey.isAlive() && f.prey.level() == ctx.level) {
            Vec3 to = under(ctx, f.prey), d = to.subtract(f.goal);
            if (to.distanceTo(f.home) < REACH + 8) f.goal = d.length() > 0.6 ? f.goal.add(d.normalize().scale(0.6)) : to;
        }
        if (t == ROAR_AT) {
            s.setParam(ROAR);
            ctx.soundAt(s.position(), "suiton.suiryuu_shouten.roar", 2.4F, 1F);
        } else if (t == LOCK) {
            ctx.fx("omen", f.goal).params(STRIKE - LOCK).send();
        } else if (t == DIVE) {
            s.setParam(BITE);
            ctx.soundAt(f.goal, "suiton.suiryuu_shouten.dive", 2.0F, 1F);
        } else if (t == STRIKE && !f.struck) {
            f.struck = true;
            swallow(ctx, f);
        }
        if (t < STRIKE) s.drive(way(f, t + 1).subtract(s.position()));
        else {
            // 頭は地の底へ。長い胴が同じ穴へ流れ込んでいく
            Vec3 v = s.velocity();
            s.drive(v.length() < 0.1 ? new Vec3(0, -1.7, 0) : new Vec3(v.x * 0.6, Math.min(v.y, -0.6), v.z * 0.6).normalize().scale(1.75));
        }
    }

    /** 舞う胴に触れた者は、術者から遠ざかる向きへ払われる */
    private static void brush(JutsuContext ctx, Flight f, JutsuSerpent s, LivingEntity t) {
        if (s.age() >= STRIKE - 4 && t.position().distanceTo(f.goal) < 5) return;
        s.hit().share(0.12F).from(f.home).knockback(1.0).launch(0.32).effect(NkEffects.WET, 100).every("suiryuu", 14).apply(t);
        ctx.soundAt(Targets.center(t), "suiton.suidan.splash", 1.1F, 0.8F);
    }

    private static void swallow(JutsuContext ctx, Flight f) {
        Vec3 at = f.goal;
        ctx.fx("swallow", at).dir(f.fwd).params(POUR).range(120).send();
        ctx.soundAt(at, "suiton.suiryuu_shouten.swallow", 2.2F, 1F);
        Terrain.by(ctx).lining(Uzushio.DORO).noRim().debris(0, 0).lasting(330).crater(at, 3.2, 1.6);
        for (LivingEntity t : ctx.enemies(at.add(0, 0.8, 0), 3.8)) Hit.of(ctx).share(0.55F).from(at).knockback(0).push(new Vec3(0, -0.4, 0)).effect(NkEffects.WET, 200).effect(NkEffects.BOUND, POUR + 2).heavy().apply(t);
        // 胴が流れ込む間、呑まれた者は渦の底から出られない
        ctx.every(POUR, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 0.4, 0), 4.2)) {
                if (!Boss.is(t)) {
                    Vec3 d = at.subtract(t.position());
                    t.setDeltaMovement(d.x * 0.22, Math.min(0.02, t.getDeltaMovement().y), d.z * 0.22);
                    t.hurtMarked = true;
                }
                if (i % 4 == 3) Hit.of(ctx).share(0.07F).from(at).knockback(0).silent().apply(t);
            }
        });
        ctx.later(POUR + 1, () -> {
            ctx.fx("geyser", at).range(110).send();
            ctx.soundAt(at, "suiton.suiryuu_shouten.geyser", 1.8F, 1F);
            for (LivingEntity t : ctx.enemies(at.add(0, 0.6, 0), 4.6)) Hit.of(ctx).share(0.26F).from(at).knockback(0.35).launch(0.85).apply(t);
            Flood.soak(ctx, at, 8.5F, 0.16F, 300);
        });
    }
}
