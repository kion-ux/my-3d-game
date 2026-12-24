package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.Mobility;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・電光石火: 身を稲妻に変え、敵から敵へ折れ線を描いて抜ける。抜け終えて振り返った時、斬った痕が一斉に開く。
 * 敵がいなければ照準の先へ一直線に駆け抜ける移動術になる。
 */
public final class Denkou extends Jutsu {
    private static final int READY = 3, LEG = 2, MOST = 4, BEAT = 6;

    public Denkou(Properties p) {
        super(p);
    }

    /** 駆け抜けの記録 */
    private static final class Run {
        final List<LivingEntity> cut = new ArrayList<>();
        int side = 1;
    }

    @Override
    public void execute(JutsuContext ctx) {
        LivingEntity me = ctx.caster;
        Run run = ctx.data(Run.class, Run::new);
        List<LivingEntity> marks = marks(ctx);
        ctx.fxOn("ready").send();
        ctx.sound("raiton.denkou.ready", 0.9F, 1F);
        Mobility.root(me, READY + 1);
        Mobility.iframes(me, READY + marks.size() * LEG + 6);
        int legs = Math.max(1, marks.size());
        for (int i = 0; i < legs; i++) {
            int n = i;
            ctx.later(READY + i * LEG, () -> {
                if (marks.isEmpty()) dash(ctx);
                else leg(ctx, run, marks.get(n), n + 1 < marks.size() ? marks.get(n + 1) : null, n);
            });
        }
        ctx.later(READY + legs * LEG, () -> land(ctx, run));
        ctx.later(READY + legs * LEG + BEAT, () -> open(ctx, run));
    }

    /** 照準の近くの敵から順に、近い者へ近い者へと最大4体 */
    private static List<LivingEntity> marks(JutsuContext ctx) {
        List<LivingEntity> out = new ArrayList<>();
        LivingEntity first = ctx.target(14, 25);
        if (first == null) {
            for (LivingEntity e : ctx.enemiesInCone(ctx.eye(), ctx.look(), 12, 60)) {
                if (ctx.caster.hasLineOfSight(e)) {
                    first = e;
                    break;
                }
            }
        }
        for (LivingEntity at = first; at != null && out.size() < MOST; ) {
            out.add(at);
            Vec3 c = Targets.center(at);
            at = Targets.nearest(ctx.level, c, 8, t -> !out.contains(t) && Allies.canHarm(ctx.caster, t) && Targets.lineOfSight(ctx.level, c, t));
        }
        return out;
    }

    /** t の脇をすり抜けて、その背後へ。左右交互に抜けるので道筋が折れ線になる */
    private static void leg(JutsuContext ctx, Run run, LivingEntity t, @Nullable LivingEntity next, int n) {
        if (!t.isAlive() || t.isRemoved()) return;
        LivingEntity me = ctx.caster;
        Vec3 from = me.position(), d = t.position().subtract(from).multiply(1, 0, 1);
        d = d.lengthSqr() < 0.01 ? ctx.forward() : d.normalize();
        Vec3 side = new Vec3(-d.z, 0, d.x).scale(run.side);
        run.side = -run.side;
        double w = t.getBbWidth() * 0.5 + 0.5;
        Vec3 to = null;
        for (double[] q : new double[][] {{w + 1.1, 0.9}, {w + 0.6, 0.6}, {w + 0.8, -0.8}, {0.2, w + 0.5}, {0.2, -w - 0.5}, {-w - 0.4, 0}}) {
            Vec3 g = ctx.ground(t.position().add(d.scale(q[0])).add(side.scale(q[1])), 1.3, 3);
            Vec3 p = g == null ? t.position().add(d.scale(q[0])).add(side.scale(q[1])) : g;
            // 抜けた先では、もう次の獲物を睨んでいる。最後の1体は振り返って見据える（一人称で的を見失わない）
            Vec3 gaze = (next == null ? t : next).position().subtract(p).multiply(1, 0, 1);
            if (step(ctx, p, gaze.lengthSqr() < 0.04 ? d : gaze)) {
                to = p;
                break;
            }
        }
        if (to == null) to = from;
        run.cut.add(t);
        streak(ctx, from, to, Targets.center(t), n);
        // すれ違いざま: 相手は何が起きたか分からぬまま固まる
        t.addEffect(new net.minecraft.world.effect.MobEffectInstance(NkEffects.PARALYSIS, 16, 0, false, false), me);
        t.setDeltaMovement(t.getDeltaMovement().scale(0.2));
        conduct(ctx, t.position(), 0.2F);
    }

    /** 相手がいない時は、照準の先へ真っすぐ */
    private static void dash(JutsuContext ctx) {
        Vec3 from = ctx.caster.position(), look = ctx.caster.onGround() ? ctx.forward() : ctx.look();
        for (double far = 10; far >= 2; far -= 1) {
            Vec3 p = from.add(look.scale(far)), g = ctx.ground(p, 1.3, 1.5);
            if (g != null && look.y > -0.4 && ctx.caster.onGround()) p = g;
            if (ctx.level.clip(new ClipContext(ctx.eye(), p.add(0, 1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster)).getType() != HitResult.Type.MISS) continue;
            if (step(ctx, p, look)) {
                streak(ctx, from, p, p.add(0, 1, 0), 0);
                return;
            }
        }
    }

    private static boolean step(JutsuContext ctx, Vec3 to, Vec3 dir) {
        float yaw = (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F;
        return Mobility.blink(ctx.caster, to, yaw, 0, 3);
    }

    private static void streak(JutsuContext ctx, Vec3 from, Vec3 to, Vec3 by, int n) {
        ctx.fxOn("leg").pos(from).target(to).dir(by.subtract(from).normalize()).params(n).range(96).send();
        ctx.soundAt(to, "raiton.denkou.leg", 1.1F, 0.94F + n * 0.09F);
    }

    /** 抜けきって、振り返りざまに地を滑って止まる */
    private static void land(JutsuContext ctx, Run run) {
        LivingEntity me = ctx.caster;
        Vec3 look = ctx.forward();
        if (!run.cut.isEmpty()) {
            Vec3 mid = Vec3.ZERO;
            for (LivingEntity t : run.cut) mid = mid.add(t.position());
            look = mid.scale(1.0 / run.cut.size()).subtract(me.position()).multiply(1, 0, 1);
            look = look.lengthSqr() < 0.04 ? ctx.forward() : look.normalize();
            step(ctx, me.position(), look);
            Mobility.launch(me, look.scale(-0.62), 30);
        }
        ctx.fxOn("land").pos(me.position()).dir(look).send();
        ctx.sound("raiton.denkou.land", 1F, 1F);
    }

    /** ひと呼吸おいて、斬った痕が一斉に開く */
    private static void open(JutsuContext ctx, Run run) {
        if (run.cut.isEmpty()) return;
        boolean any = false;
        for (LivingEntity t : run.cut) {
            if (!t.isAlive() || t.isRemoved()) continue;
            any = true;
            Vec3 at = Targets.center(t);
            Fx.on(t, "raiton/denkou/open").pos(at).target(t).dir(ctx.look()).scale(Mth.clamp(t.getBbHeight() / 1.9F, 0.7F, 2F)).range(96).send();
            Hit.of(ctx).share(0.9F).from(ctx.caster.position()).knockback(0.35).launch(0.28).hitstun(12).hitstop(3).slash().effect(NkEffects.PARALYSIS, 20).apply(t);
            conduct(ctx, t.position(), 0.35F);
        }
        if (any) {
            ctx.soundAt(Targets.center(run.cut.get(0)), "raiton.denkou.open", 1.6F, 1F);
            ctx.fxOn("snap").send();
        }
    }

    /** 足が水を踏めば、水を伝う */
    private static void conduct(JutsuContext ctx, Vec3 at, float share) {
        for (LivingEntity t : Flood.conduct(ctx, at, 1, 6)) Hit.of(ctx).share(share).effect(NkEffects.PARALYSIS, 14).every("denkou.wet", 8).apply(t);
    }
}
