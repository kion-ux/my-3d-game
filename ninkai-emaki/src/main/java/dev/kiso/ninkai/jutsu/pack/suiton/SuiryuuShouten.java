package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.fx.CutGuard;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・水龍昇天: 背後の水脈から長さ58の水の龍を呼ぶ。龍は術者の頭上をかすめて天へ昇り、嵐の空で宝珠に雨を集めて身を返し、
 * 狙った相手へ真っ逆さまに落ちて呑み込む。長い胴が同じ穴へ流れ込む間は誰も逃げられず、最後に地の底から潮が返って天へ放り上げる。
 */
public final class SuiryuuShouten extends Jutsu {
    public static final float LENGTH = 58F, GIRTH = 2.5F;
    /** 蛇の fxParam に入れる段階 */
    public static final int FLY = 0, ROAR = 1, BITE = 2;
    /** 発動 → 地を割るまで。以下は地を割ってからの tick */
    public static final int BURST = 5, ROAR_AT = 27, LOCK = 24, DIVE = 34, STRIKE = 43, POUR = 18;
    private static final double REACH = 30, SKY = 27;

    public SuiryuuShouten(Properties p) {
        super(p);
    }

    private static final class Flight {
        Vec3 home = Vec3.ZERO, fwd = Vec3.ZERO, right = Vec3.ZERO, goal = Vec3.ZERO, spring = Vec3.ZERO;
        /** 空の広さ。1=開けた空 0.25=洞窟 */
        double k = 1;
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
        // 天井の低い所では、龍も小さく低く舞う
        f.k = Mth.clamp((Math.min(room(ctx, f.home), room(ctx, f.goal)) - 2) / SKY, 0.13, 1);
        f.spring = spring(ctx, f);
        float size = (float) Math.max(0.36, Math.sqrt(f.k)), length = LENGTH * size, girth = GIRTH * Math.max(0.46F, size);
        if (f.k > 0.7) CutGuard.offer(ctx, 74);
        ctx.fxOn("call").target(f.goal).dir(f.fwd).params((float) f.k, girth).range(140).send();
        ctx.fx("well", f.spring).dir(f.fwd).scale(girth / GIRTH).range(120).send();
        ctx.sound("suiton.suiryuu_shouten.call", 1.3F, 1F);
        ctx.later(BURST, () -> {
            ctx.fx("spring", f.spring).dir(f.fwd).scale(girth / GIRTH).range(140).send();
            ctx.soundAt(f.spring, "suiton.suiryuu_shouten.rise", 2.4F, 1F);
            Flood.soak(ctx, f.spring, 4.5F, 0.08F, 220);
            for (LivingEntity t : ctx.enemies(f.spring.add(0, 1, 0), 3.4)) Hit.of(ctx).share(0.14F).from(f.spring).knockback(0.9).launch(0.6).effect(NkEffects.WET, 100).apply(t);
            JutsuSerpent.make(ctx, "suiton/suiryuu_shouten/ryuu").length(length).radius(girth).speed(1.8F).every(14).life(STRIKE + POUR).fade(8)
                .onTick(s -> fly(ctx, f, s)).onHit((s, t) -> brush(ctx, f, s, t)).start(way(f, 0), new Vec3(0, 1, 0));
        });
        // 天を指した腕で、龍を引きずり下ろす
        ctx.later(BURST + DIVE + 1, () -> ctx.anim("cast_sweep_down"));
    }

    /** 龍の出る泉。術者の斜め後ろ。壁の中や崖の外なら、横か斜め前へずらす */
    private static Vec3 spring(JutsuContext ctx, Flight f) {
        double r = 4 + 4.5 * f.k;
        Vec3 eye = f.home.add(0, 1.4, 0);
        for (double deg : new double[] {152, 208, 100, 260, 50}) {
            Vec3 p = ring(f, deg, deg == 50 ? 5.5 : r, 1.2), g = ctx.ground(p, 1.5, 4.5);
            if (g == null) continue;
            if (ctx.level.clip(new ClipContext(eye, p, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster)).getType() == HitResult.Type.MISS) return g;
        }
        return ctx.groundOr(ring(f, 152, 4, 0.6), 2, 5);
    }

    private static double room(JutsuContext ctx, Vec3 p) {
        Vec3 a = p.add(0, 1.2, 0), b = a.add(0, SKY + 3, 0);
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

    /** 術者を原点にした空の点。前・右・高さは空の広さに合わせて縮む */
    private static Vec3 sky(Flight f, double ahead, double side, double y) {
        double w = Math.max(0.34, f.k);
        return f.home.add(f.fwd.scale(ahead * w)).add(f.right.scale(side * w)).add(0, Math.max(3.4, y * f.k), 0);
    }

    /** 龍の道。t=地を割ってからの tick。通る点を時刻つきで並べ、間は滑らかな曲線（速さも切れ目なくつながる） */
    private static Vec3 way(Flight f, double t) {
        double far = f.goal.subtract(f.home).horizontalDistance(), w = Math.max(0.34, f.k), tip = far / w;
        // 背後から立ち、頭上をかすめ、左へ大きく振って昇り、的の向こうの空で身を返す（術者の目に、吼える顔が見える）
        Vec3 hang = sky(f, tip + 4, 3.5, 27);
        double[] at = {0, 3, 8, 14, 20, 25, 30, DIVE, STRIKE, STRIKE + 3};
        Vec3 dive = f.goal.subtract(hang).normalize().add(0, -0.9, 0).normalize();
        Vec3[] p = {f.spring.subtract(0, 4, 0), f.spring.add(0, 4.5 * Math.max(0.4, w), 0), sky(f, -0.5, 1.2, 10.2), sky(f, 10, -5, 15.5), sky(f, Math.max(12, tip * 0.6 + 6), -14, 22),
            sky(f, tip + 13, -8, 27), sky(f, tip + 14, 3, 28.5), hang, f.goal, f.goal.add(dive.scale(10))};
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
        return at[i] == DIVE ? v.scale(0.30) : v;
    }

    private static void fly(JutsuContext ctx, Flight f, JutsuSerpent s) {
        if (s.ending()) return;
        int t = s.age();
        if (!ctx.caster.isAlive() || ctx.caster.level() != s.level()) {
            s.finish();
            return;
        }
        if (t < DIVE && f.prey != null && f.prey.isAlive() && f.prey.level() == ctx.level) {
            Vec3 to = under(ctx, f.prey), d = to.subtract(f.goal);
            if (to.distanceTo(f.home) < REACH + 8) f.goal = d.length() > 0.6 ? f.goal.add(d.normalize().scale(0.6)) : to;
        }
        if (t == LOCK) ctx.fx("omen", f.goal).params(STRIKE - LOCK).range(120).send();
        // 足元から湧いた水が足を取る。跳んで逃げるなら、影が濃くなる前に
        if (t >= LOCK && t < STRIKE && t % 4 == 0) for (LivingEntity e : ctx.enemies(f.goal.add(0, 0.5, 0), 3.6)) if (!Boss.is(e)) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 2, false, false));
        if (t == ROAR_AT) {
            s.setParam(ROAR);
            ctx.soundAt(s.position(), "suiton.suiryuu_shouten.roar", 3.4F, 1F);
        } else if (t == DIVE) {
            s.setParam(BITE);
            ctx.soundAt(f.goal, "suiton.suiryuu_shouten.dive", 2.4F, 1F);
        } else if (t == STRIKE && !f.struck) {
            f.struck = true;
            swallow(ctx, f);
        }
        if (t < STRIKE) s.drive(way(f, t + 1).subtract(s.position()));
        else {
            // 頭は地の底へ。長い胴が同じ穴へ流れ込んでいく
            Vec3 v = s.velocity();
            s.drive((v.length() < 0.1 ? new Vec3(0, -1, 0) : new Vec3(v.x * 0.5, Math.min(v.y, -0.8), v.z * 0.5).normalize()).scale(s.length() / (POUR + 1.0)));
        }
    }

    /** 舞う胴に触れた者は、術者から遠ざかる向きへ払われる */
    private static void brush(JutsuContext ctx, Flight f, JutsuSerpent s, LivingEntity t) {
        if (s.age() >= STRIKE - 6 && t.position().distanceTo(f.goal) < 7) return;
        s.hit().share(0.12F).from(f.home).knockback(1.0).launch(0.32).effect(NkEffects.WET, 100).every("suiryuu", 14).apply(t);
        ctx.soundAt(Targets.center(t), "suiton.suidan.splash", 1.1F, 0.8F);
    }

    private static void swallow(JutsuContext ctx, Flight f) {
        Vec3 at = f.goal;
        double wide = 3.6 + 1.8 * Math.min(1, f.k * 2);
        ctx.fx("swallow", at).dir(f.fwd).params(POUR, (float) f.k).range(140).send();
        ctx.soundAt(at, "suiton.suiryuu_shouten.swallow", 3.0F, 1F);
        Terrain.by(ctx).lining(Uzushio.DORO).noRim().debris(0, 0).spreadSpeed(1.4).lasting(340).crater(at, wide, 2.4);
        for (LivingEntity t : ctx.enemies(at.add(0, 0.8, 0), wide)) Hit.of(ctx).share(0.52F).from(at).knockback(0).push(new Vec3(0, -0.4, 0)).effect(NkEffects.WET, 200).effect(NkEffects.BOUND, POUR + 2).heavy().apply(t);
        // 胴が流れ込む間、呑まれた者は渦の底から出られない
        ctx.every(POUR, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 0.2, 0), wide + 0.4)) {
                if (!Boss.is(t)) {
                    Vec3 d = at.subtract(t.position());
                    t.setDeltaMovement(d.x * 0.22, Math.min(0.02, t.getDeltaMovement().y), d.z * 0.22);
                    t.hurtMarked = true;
                }
                if (i % 5 == 4) Hit.of(ctx).share(0.07F).from(at).knockback(0).silent().apply(t);
            }
        });
        ctx.later(POUR + 1, () -> {
            ctx.fx("geyser", at).dir(f.fwd).target(f.spring).params((float) f.k).range(140).send();
            ctx.soundAt(at, "suiton.suiryuu_shouten.geyser", 2.4F, 1F);
            for (LivingEntity t : ctx.enemies(at.add(0, 0.4, 0), wide + 0.8)) Hit.of(ctx).share(0.28F).from(at).knockback(0.3).launch(1.15).apply(t);
            Flood.soak(ctx, at, 9.5F, 0.2F, 320);
        });
    }
}
