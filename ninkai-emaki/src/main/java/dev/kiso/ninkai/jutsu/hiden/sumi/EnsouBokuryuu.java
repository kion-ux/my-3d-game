package dev.kiso.ninkai.jutsu.hiden.sumi;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.hiden.OofudeItem;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 円相・墨龍。息ひとつで大輪を引き、芯を穂で突くと、輪の中の墨から龍が昇る。
 * 龍はしばらく視線の先へ泳ぎ、敵に触れると巻き上げて、天から地へ叩きつける。
 */
public final class EnsouBokuryuu extends Jutsu {
    /** 見た目へ渡す段階（{@code fxParam}） */
    public static final int SWIM = 0, ROAR = 1, COIL = 2, DIVE = 3, POURING = 4;
    /** 輪を引き始める・閉じる・突く（player/fude_ensou と同じ） */
    public static final int DRAW = 5, CLOSED = 15, THRUST = 21;
    public static final float LENGTH = 24F, GIRTH = 0.92F, RING = 2.3F;
    private static final int RISE = 11, SWIMMING = 84, COILING = 26, INK = 60;
    private static final double AHEAD = 4.0, REACH = 30, POUR = 2.1;

    public EnsouBokuryuu(Properties p) {
        super(p);
    }

    private static final class Ryuu {
        Vec3 ring = Vec3.ZERO, fwd = Vec3.ZERO, dir = Vec3.ZERO, eye = Vec3.ZERO, goal = Vec3.ZERO, from = Vec3.ZERO;
        final List<LivingEntity> held = new ArrayList<>();
        int phase = SWIM, t, age;
        double turn, high;
        float force = 1;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Ryuu r = new Ryuu();
        r.force = 0.65F + 0.35F * OofudeItem.spend(ctx.caster, INK);
        r.fwd = ctx.forward();
        // 狭い所では、輪を手前に寄せる
        Vec3 eye = ctx.caster.position().add(0, 1.4, 0);
        HitResult h = ctx.level.clip(new ClipContext(eye, eye.add(r.fwd.scale(AHEAD + 0.6)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        double far = h.getType() == HitResult.Type.MISS ? AHEAD : Math.max(1.6, h.getLocation().distanceTo(eye) - 0.6);
        r.ring = ctx.groundOr(ctx.caster.position().add(r.fwd.scale(far)).add(0, 0.6, 0), 1, 2).add(0, RING + 0.15, 0);
        CutGuard.offer(ctx, THRUST + 20);
        ctx.fxOn("ring").pos(r.ring).dir(r.fwd).params(r.force).range(110).send();
        ctx.later(DRAW - 1, () -> ctx.sound("hiden.ensou.stroke", 1.4F, 1F));
        ctx.later(THRUST, () -> {
            ctx.fxOn("birth").pos(r.ring).dir(r.fwd).params(r.force).range(110).send();
            ctx.soundAt(r.ring, "hiden.ensou.rise", 2.2F, 1F);
            r.dir = r.fwd.scale(0.62).add(0, 0.78, 0).normalize();
            for (LivingEntity t : ctx.enemies(r.ring.add(r.fwd), 2.8)) Hit.of(ctx).share(0.10F * r.force).from(r.ring).dir(r.fwd).knockback(1.0).launch(0.35).plain().apply(t);
            JutsuSerpent.make(ctx, "hiden/ensou_bokuryuu/ryuu").length(LENGTH).radius(GIRTH).speed(0.9F).every(14).life(RISE + SWIMMING + COILING + 40).fade(14)
                .onTick(s -> fly(ctx, r, s)).onHit((s, t) -> {
                    if (!r.held.contains(t) && r.phase != DIVE) s.hit().share(0.08F * r.force).knockback(0.7).launch(0.2).plain().every("bokuryuu", 14).apply(t);
                }).start(r.ring.subtract(r.fwd.scale(0.4)), r.dir);
        });
    }

    private static void fly(JutsuContext ctx, Ryuu r, JutsuSerpent s) {
        if (s.ending()) return;
        if (!ctx.caster.isAlive() || ctx.caster.level() != s.level()) {
            s.finish();
            return;
        }
        r.age++;
        r.t++;
        Vec3 at = s.position();
        switch (r.phase) {
            case SWIM, ROAR -> swim(ctx, r, s, at);
            case COIL -> coil(ctx, r, s, at);
            case DIVE -> dive(ctx, r, s, at);
            default -> s.finish();
        }
    }

    private static void enter(Ryuu r, JutsuSerpent s, int phase) {
        r.phase = phase;
        r.t = 0;
        s.setParam(phase);
    }

    /** 昇り、うねりながら視線の先へ。狙いに敵がいればその胸へ */
    private static void swim(JutsuContext ctx, Ryuu r, JutsuSerpent s, Vec3 at) {
        if (r.age == 5) {
            s.setParam(ROAR);
            ctx.soundAt(at, "hiden.ensou.roar", 3.0F, 1F);
        }
        if (r.age <= RISE) {
            // 天へ反り返ってから、前へ倒れ込む
            double u = r.age / (double) RISE;
            r.dir = r.fwd.scale(0.55 + 0.75 * u * u).add(0, 1.0 - 1.25 * u * u, 0).normalize();
            Vec3 up = at.add(r.dir.scale(1.6));
            if (blocked(ctx, at, up)) r.dir = r.fwd;
            s.drive(r.dir.scale(0.78));
            return;
        }
        LivingEntity prey = ctx.target(REACH, 14F);
        Vec3 goal = prey != null ? Targets.center(prey) : ctx.aim(REACH);
        if (prey == null) {
            Vec3 g = ctx.ground(goal, 2, 3);
            if (g != null && goal.y - g.y < 1.6) goal = g.add(0, 1.9, 0);
        }
        r.goal = goal;
        Vec3 to = goal.subtract(at);
        double d = to.length(), a = r.age * 0.24;
        // 泳ぐ龍は真っ直ぐには進まない。近づくほど、うねりは締まる
        double sway = Mth.clamp((d - 4) / 12, 0, 1) * 0.58;
        Vec3 want = d < 0.4 ? r.dir : to.scale(1 / d), side = want.cross(new Vec3(0, 1, 0));
        want = want.add(side.scale(Math.sin(a) * sway)).add(0, Math.cos(a * 0.8) * sway * 0.7, 0).normalize();
        r.dir = bend(r.dir, want, prey != null && d < 9 ? 24 : 13);
        Vec3 g = ctx.ground(at.add(r.dir.scale(1.5)), 2, 2);
        if (g != null && at.y + r.dir.y - g.y < 1.1) r.dir = new Vec3(r.dir.x, Math.max(r.dir.y, 0.15), r.dir.z).normalize();
        s.drive(r.dir.scale(Mth.lerp(Math.min(1, (r.age - RISE) / 8.0), 0.8, 1.02)));
        for (LivingEntity t : ctx.enemies(at.add(r.dir.scale(0.8)), 1.9)) if (r.held.size() < 4) seize(ctx, r, s, t);
        if (!r.held.isEmpty()) {
            LivingEntity t = r.held.getFirst();
            for (LivingEntity o : ctx.enemies(Targets.center(t), 2.8)) if (r.held.size() < 4 && !r.held.contains(o)) seize(ctx, r, s, o);
            r.eye = t.position();
            r.high = room(ctx, r.eye);
            r.from = at.subtract(r.eye);
            r.turn = Math.atan2(r.from.z, r.from.x);
            enter(r, s, COIL);
            ctx.soundAt(r.eye, "hiden.ensou.coil", 1.8F, 1F);
            CutGuard.offer(ctx, COILING + 18);
            ctx.fxOn("coil").pos(r.eye).params(COILING, (float) r.high).range(96).send();
        } else if (r.age > RISE + SWIMMING) {
            r.eye = ctx.groundOr(goal, 2, 12);
            begin(ctx, r, s);
        }
    }

    private static void seize(JutsuContext ctx, Ryuu r, JutsuSerpent s, LivingEntity t) {
        r.held.add(t);
        Hit.of(ctx).via(s).share(0.12F * r.force).dir(r.dir).knockback(0).hitstun(12).plain().apply(t);
        Fx.at(ctx.level, "hiden/fude/hit", Targets.center(t)).dir(r.dir).params(1.6F).range(48).send();
        SumiShimi.burst(ctx.caster, t, 5);
    }

    /** 獲物のまわりを巻いて昇る。胴が締まり、獲物は輪の中を吊り上げられる */
    private static void coil(JutsuContext ctx, Ryuu r, JutsuSerpent s, Vec3 at) {
        double u = Math.min(1, r.t / (double) COILING), rad = Mth.lerp(Math.min(1, r.t / 5.0), Math.max(1.6, r.from.horizontalDistance()), 1.75 - 0.35 * u);
        r.turn += 0.50;
        double y = Mth.lerp(u * u * (3 - 2 * u), Math.max(0.4, r.from.y), r.high + 1.2);
        Vec3 next = r.eye.add(Math.cos(r.turn) * rad, y, Math.sin(r.turn) * rad);
        s.drive(next.subtract(at));
        int i = 0;
        for (LivingEntity t : r.held) {
            i++;
            if (!t.isAlive() || t.level() != ctx.level) continue;
            if (!Boss.is(t)) {
                double a = i * 2.1, lift = r.high * Mth.clamp((r.t - 3) / (COILING - 5.0), 0, 1);
                Vec3 p = r.eye.add(i == 1 ? 0 : Math.cos(a) * 0.6, lift * lift / r.high * 0.4 + lift * 0.6, i == 1 ? 0 : Math.sin(a) * 0.6), v = p.subtract(t.position());
                t.setDeltaMovement(v.length() > 1.4 ? v.normalize().scale(1.4) : v);
                t.hurtMarked = true;
                t.fallDistance = 0;
            }
            if (r.t % 7 == 3) Hit.of(ctx).share(0.035F * r.force).knockback(0).hitstun(9).silent().apply(t);
        }
        if (r.t >= COILING) begin(ctx, r, s);
    }

    private static void begin(JutsuContext ctx, Ryuu r, JutsuSerpent s) {
        r.eye = ctx.groundOr(r.eye.add(0, 0.5, 0), 1, 14);
        r.from = s.position();
        enter(r, s, DIVE);
        ctx.anim("fude_furi");
    }

    /** 天で身を返し、獲物を咥えたまま真下へ */
    private static void dive(JutsuContext ctx, Ryuu r, JutsuSerpent s, Vec3 at) {
        Vec3 top = r.eye.add(0, Math.max(r.from.y - r.eye.y + 1.4, 3), 0);
        if (r.t <= 3) s.drive(top.subtract(at).scale(1.0 / (4 - r.t)));
        else {
            Vec3 v = r.eye.subtract(at);
            s.drive(r.t >= 7 ? v : v.scale(1.0 / (8 - r.t)));
        }
        if (r.t <= 7) for (LivingEntity t : r.held) {
            if (Boss.is(t) || !t.isAlive() || t.level() != ctx.level) continue;
            Vec3 v = (r.t <= 3 ? at.add(0, -1.2, 0) : r.eye.lerp(at, 0.75)).subtract(t.position());
            t.setDeltaMovement(v.length() > 3 ? v.normalize().scale(3) : v);
            t.hurtMarked = true;
            t.fallDistance = 0;
        }
        if (r.t < 7) return;
        if (r.t > 7) {
            // 胴の残りが、同じ穴へ墨となって流れ込む
            if (r.t > 7 + LENGTH / POUR) s.finish();
            else s.drive(new Vec3(0, -POUR, 0));
            return;
        }
        ctx.fx("slam", r.eye).dir(r.fwd).params(r.force).range(120).send();
        ctx.soundAt(r.eye, "hiden.ensou.slam", 3.0F, 1F);
        Terrain.by(ctx).debris(0, 0).noRim().spreadSpeed(1.6).lasting(300).crater(r.eye, 3.2, 1.6);
        for (LivingEntity t : ctx.enemies(r.eye.add(0, 0.8, 0), 4.2)) {
            Hit.of(ctx).share((r.held.contains(t) ? 0.56F : 0.42F) * r.force).from(r.eye).knockback(0.8).launch(0.5).heavy().plain().apply(t);
            SumiShimi.soak(ctx.caster, t, 100);
        }
        r.held.clear();
        s.setParam(POURING);
        s.drive(new Vec3(0, -POUR, 0));
    }

    private static Vec3 bend(Vec3 a, Vec3 b, double deg) {
        double dot = Mth.clamp(a.dot(b), -1, 1), ang = Math.toDegrees(Math.acos(dot));
        if (ang <= deg) return b;
        Vec3 axis = b.subtract(a.scale(dot));
        if (axis.lengthSqr() < 1.0E-6) axis = new Vec3(-a.z, 0.1, a.x);
        double q = Math.toRadians(deg);
        return a.scale(Math.cos(q)).add(axis.normalize().scale(Math.sin(q))).normalize();
    }

    private static boolean blocked(JutsuContext ctx, Vec3 a, Vec3 b) {
        return ctx.level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster)).getType() != HitResult.Type.MISS;
    }

    /** 頭上の空き。洞窟では低く巻く */
    private static double room(JutsuContext ctx, Vec3 p) {
        Vec3 a = p.add(0, 1, 0);
        HitResult h = ctx.level.clip(new ClipContext(a, a.add(0, 9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster));
        return Mth.clamp((h.getType() == HitResult.Type.MISS ? 9 : h.getLocation().y - a.y) - 2.6, 0.8, 6);
    }
}
