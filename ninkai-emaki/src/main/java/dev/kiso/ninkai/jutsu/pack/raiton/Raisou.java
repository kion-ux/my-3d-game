package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷爪: 五本の雷の爪を握り込み、地を裂いて一直線に突き抜ける。
 * 最初に捉えた相手で一瞬止まり、突き抜けた後に残る爪痕から紫電を噴き出す（後ろに並んだ敵もまとめて貫く）。通った溝にはしばらく雷が残る。
 */
public final class Raisou extends Jutsu {
    /** 食い込んで止まる長さと、当たってから爪痕が爆ぜるまで */
    private static final int FREEZE = 2, BURST = 8;
    private static final ResourceLocation STEP = ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "raisou_step");

    public Raisou(Properties p) {
        super(p);
    }

    /** 突進1回ぶんの記録 */
    private static final class Run {
        final Set<Integer> hit = new HashSet<>();
        final List<Vec3> path = new ArrayList<>();
        Vec3 dir, last, swept;
        /** 正面に捉えた最初の相手。目の前でぴたりと止まれるよう、突進の長さを先に決める */
        LivingEntity aim;
        double left, speed;
        int go, pause, idle, wait;
        boolean ground, caught, done;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Run run = ctx.data(Run.class, Run::new);
        run.left = ctx.byCharge(6F, 16F);
        run.dir = heading(ctx, run.left);
        run.speed = run.left / 5;
        run.ground = me.onGround() && Math.abs(run.dir.y) < 0.01;
        run.last = run.swept = me.position();
        run.path.add(run.last);
        // 1段の段差は駆け上がる
        AttributeInstance step = me.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) {
            step.addOrUpdateTransientModifier(new AttributeModifier(STEP, 0.65, AttributeModifier.Operation.ADD_VALUE));
            ctx.detached(24, 1, 1, i -> step.removeModifier(STEP));
        }
        Mobility.iframes(me, 11);
        ctx.fxOn("dash").pos(me.position()).dir(run.dir).params(ctx.charge).range(96).send();
        ctx.sound("raiton.raisou.dash", 1.3F, 1.1F - 0.16F * ctx.charge);
        ctx.later(1, () -> {
            go(ctx, run);
            ctx.every(28, i -> step(ctx, run));
        });
    }

    /** 地上では水平に、段違いの相手や空中からは相手へ真っすぐ */
    private static Vec3 heading(JutsuContext ctx, double far) {
        LivingEntity t = ctx.target(far + 2, 14);
        Vec3 flat = ctx.forward();
        if (t != null) {
            Vec3 v = t.position().subtract(ctx.caster.position());
            if (Math.abs(v.y) > 1.4 || !ctx.caster.onGround()) return v.normalize();
            v = v.multiply(1, 0, 1);
            return v.lengthSqr() < 0.3 ? flat : v.normalize();
        }
        Vec3 look = ctx.look();
        return ctx.caster.onGround() && look.y < 0.45 ? flat : new Vec3(look.x, Mth.clamp(look.y, -0.8, 0.5), look.z).normalize();
    }

    private static void go(JutsuContext ctx, Run run) {
        if (!run.caught && run.aim == null) {
            Vec3 c = Targets.center(ctx.caster);
            for (LivingEntity t : Targets.capsule(ctx.caster, ctx.level, c, c.add(run.dir.scale(run.left)), 1.1)) {
                if (!Targets.lineOfSight(ctx.level, c, t)) continue;
                double gap = Math.max(0.05, Targets.center(t).subtract(c).dot(run.dir) - t.getBbWidth() * 0.5 - 1.5);
                run.aim = t;
                run.go = Math.max(1, (int) Math.ceil(gap / run.speed));
                run.wait = run.go + 1;
                Mobility.rush(ctx.caster, push(run, gap / run.go), run.go, 0);
                return;
            }
        }
        run.go = Mth.clamp((int) Math.ceil(run.left / run.speed), 1, 6);
        Mobility.rush(ctx.caster, push(run, run.left / run.go), run.go, 0.10F);
    }

    /** 地を駆ける時はわずかに下へ押しつける。足が地に着いていないと、続く段差を上れない */
    private static Vec3 push(Run run, double speed) {
        Vec3 v = run.dir.scale(speed);
        return run.ground ? v.add(0, -0.22, 0) : v;
    }

    /** 毎tick: 通った所を掃いて当てる。止まりきったら終わり */
    private static void step(JutsuContext ctx, Run run) {
        if (run.done) return;
        if (run.pause > 0) {
            if (!(ctx.caster instanceof ServerPlayer)) ctx.caster.setDeltaMovement(Vec3.ZERO);
            if (--run.pause == 0) {
                go(ctx, run);
                run.idle = 0;
            }
            return;
        }
        LivingEntity me = ctx.caster;
        Vec3 now = me.position(), up = new Vec3(0, me.getBbHeight() * 0.5, 0);
        double moved = now.distanceTo(run.last);
        run.left = Math.max(0, run.left - moved);
        List<LivingEntity> found = new ArrayList<>();
        if (run.aim != null) {
            if (--run.wait <= 0) {
                LivingEntity t = run.aim;
                run.aim = null;
                // 逃げられていたら、そのまま残りを駆け抜ける
                if (t.isAlive() && t.level() == ctx.level && t.distanceTo(me) < 4.5) found.add(t);
                else {
                    run.caught = true;
                    go(ctx, run);
                    run.caught = false;
                }
            }
        } else {
            found.addAll(Targets.capsule(me, ctx.level, run.swept.add(up), now.add(up).add(run.dir.scale(1.5)), 1.25));
            run.swept = now;
        }
        for (LivingEntity t : found) {
            if (!run.hit.add(t.getId())) continue;
            boolean first = !run.caught;
            rake(ctx, run, t, first);
            if (first) {
                run.caught = true;
                // 爪が食い込んだまま一瞬止まり、背後まで突き抜ける
                run.left = Math.max(run.left, t.position().distanceTo(now) + t.getBbWidth() * 0.5 + 3.2);
                run.speed = Math.max(run.speed, 2.2);
                run.pause = FREEZE;
                Mobility.rush(me, Vec3.ZERO, FREEZE + 1, 0);
                break;
            }
        }
        if (moved > 0.3) {
            run.path.add(now);
            run.idle = 0;
        } else run.idle++;
        run.last = now;
        // NPC は地面の摩擦で止まってしまうので、毎tick 押し続ける
        if (!(me instanceof ServerPlayer) && run.pause == 0 && run.left > 0.4) {
            double gap = run.aim == null ? run.left : Math.max(0, run.aim.distanceTo(me) - run.aim.getBbWidth() * 0.5 - 1.5);
            me.setDeltaMovement(run.dir.scale(Math.min(run.speed, Math.min(gap, run.left))));
            me.hasImpulse = true;
        }
        if (run.pause == 0 && run.aim == null && (run.left < 0.4 || run.idle > (run.path.size() > 1 ? 5 : 14))) finish(ctx, run);
    }

    private static void rake(JutsuContext ctx, Run run, LivingEntity t, boolean first) {
        float k = ctx.charge;
        Vec3 at = Targets.center(t), dir = run.dir;
        ctx.fxOn("rake").pos(at).target(t).dir(dir).scale(Mth.clamp(t.getBbHeight() / 1.9F, 0.75F, 2.2F) * ctx.byCharge(0.8F, 1.1F)).params(k, first ? 1 : 0).range(96).send();
        ctx.soundAt(at, "raiton.raisou.rake", first ? 1.8F : 1.2F, first ? 1F : 1.14F);
        Hit.of(ctx).share(ctx.byCharge(0.42F, 0.78F) * (first ? 1 : 0.8F)).dir(dir).knockback(0.15).hitstun(14).hitstop(first ? FREEZE + 1 : 1).heavy().slash().effect(NkEffects.PARALYSIS, 26).apply(t);
        if (!first) return;
        // 突き抜けた後も宙に残った爪痕から、ひと呼吸おいて背後へ紫電が噴く
        ctx.later(BURST, () -> {
            ctx.soundAt(at, "raiton.raisou.pierce", 1.9F, 1F);
            double far = ctx.byCharge(4.5F, 8.5F);
            Set<LivingEntity> burst = new HashSet<>(ctx.enemiesInCone(at.subtract(dir.scale(0.6)), dir, far, 32));
            burst.add(t);
            for (LivingEntity e : burst) {
                if (!e.isAlive()) continue;
                Hit.of(ctx).share(ctx.byCharge(0.20F, 0.36F)).dir(dir).knockback(e == t ? 0.5 : 0.8).launch(e == t ? 0.42 : 0.3).hitstun(8).effect(NkEffects.PARALYSIS, 24).apply(e);
            }
            for (LivingEntity e : Flood.conduct(ctx, t.position(), 2, 8)) if (!burst.contains(e)) Hit.of(ctx).share(0.25F).effect(NkEffects.PARALYSIS, 20).apply(e);
            Vec3 g = ctx.ground(t.position().add(dir.scale(0.8)), 1, 2);
            if (k > 0.7F && g != null) Terrain.by(ctx).lining(Terrain.SCORCHED).debris(10, 0.5F).crater(g, 1.5, 0.8);
        });
    }

    /** 低く滑って止まる。溝には 2秒ほど雷が残り、踏んだ者を痺れさせる */
    private static void finish(JutsuContext ctx, Run run) {
        run.done = true;
        ctx.sound("raiton.raisou.halt", 1F, 1F);
        if (run.path.size() < 2) return;
        ctx.detached(8, 8, 5, i -> {
            for (int n = 1; n < run.path.size(); n++) {
                for (LivingEntity t : Targets.capsule(ctx.caster, ctx.level, run.path.get(n - 1), run.path.get(n), 0.8)) {
                    if (t.getY() - run.path.get(n).y > 0.8) continue;
                    Hit.of(ctx).share(0.06F).effect(NkEffects.PARALYSIS, 12).silent().noCombo().every("raisou.groove", 8).apply(t);
                }
            }
        });
    }
}
