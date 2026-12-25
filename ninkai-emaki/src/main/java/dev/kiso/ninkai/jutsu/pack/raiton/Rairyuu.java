package dev.kiso.ninkai.jutsu.pack.raiton;

import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuSerpent;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・放電流: 掌（刀があれば刀身）から地へ流し続ける電流。術者を中心に半径8へ枝分かれして這い、水に触れればその全域へ一気に伝わる。
 * 束ねた電流は龍になって起き上がり、尾を術者の手に繋いだまま、視線の先へ噛みつきに行く。
 * 手を離すと龍は獲物にとぐろを巻き、締め上げてから体ごと解けて、四方の地と水へ流れ去る。
 */
public final class Rairyuu extends Jutsu {
    public static final float RADIUS = 8F, LENGTH = 19F, GIRTH = 0.72F;
    /** 龍が起き上がる時刻。続くとぐろ・無音・放電は、手を離してからの tick */
    public static final int RISE = 7, CLIMB = 8, COIL = 19, HUSH = 4, BURST = COIL + HUSH;
    /** 龍の fxParam。1..99=噛んだ回数 / 100=とぐろ / 101=咆哮 */
    public static final int COILING = 100, ROARING = 101;
    private static final double REACH = 22, LEASH = 27;

    public Rairyuu(Properties p) {
        super(p);
    }

    private static final class Flow {
        @Nullable JutsuZone field;
        @Nullable JutsuSerpent ryuu;
        int ticks, bites, swing, side = 1;
        Vec3 spring = Vec3.ZERO, away = Vec3.ZERO;
        /** とぐろ。knot=締める中心の地面 */
        int coil = -1;
        Vec3 knot = Vec3.ZERO;
        double angle, wide, spin = 1, from;
    }

    @Override
    public void channelStart(JutsuContext ctx) {
        Flow f = ctx.data(Flow.class, Flow::new);
        f.field = JutsuZone.make(ctx, "raiton/rairyuu/field").attach(ctx.caster).cylinder(RADIUS, 2.6F).grow(0.15F, RISE).life(maxChannelTicks() + 20).fade(14).every(10).needsSight()
            .filter(t -> ctx.isEnemy(t) && (t.onGround() || t.isInWater()))   // 地を這う電流は、跳んでいる者には届かない
            .onHit((z, t) -> z.hit().share(0.035F).knockback(0).effect(NkEffects.PARALYSIS, 24).silent().apply(t)).place();
        ctx.sound("raiton.rairyuu.call", 1.5F, 1F);
    }

    @Override
    public void channelTick(JutsuContext ctx) {
        Flow f = ctx.data(Flow.class);
        if (f == null) return;
        int t = f.ticks++;
        if (t == RISE) rise(ctx, f);
        if (t >= 4 && t % 10 == 4) conduct(ctx, ctx.caster.position(), RADIUS, 0.05F);
    }

    /** 水に触れた電流を、つながった水の全域へ。水に居る敵すべてに当たる */
    private static void conduct(JutsuContext ctx, Vec3 at, double reach, float share) {
        Set<Integer> done = new HashSet<>();
        for (LivingEntity t : Flood.conduct(ctx, at, reach, 18)) {
            if (done.add(t.getId())) Hit.of(ctx).share(share).from(at).knockback(0).launch(0.06).effect(NkEffects.PARALYSIS, 40).silent().apply(t);
        }
        if (done.isEmpty()) return;
        ctx.soundAt(at, "raiton.rairyuu.water", 1.4F, 0.95F + ctx.random.nextFloat() * 0.1F);
    }

    private static void rise(JutsuContext ctx, Flow f) {
        Vec3 fwd = ctx.forward(), me = ctx.caster.position(), at = null;
        // 視界の真ん中を塞がないよう、右前から起こす
        for (double d : new double[] {3.6, 1.8, 0.4}) {
            Vec3 p = me.add(fwd.scale(d)).add(ctx.right().scale(d * 0.75)).add(0, 1.0, 0);
            if (d > 0.5 && ctx.level.clip(new ClipContext(ctx.eye(), p, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ctx.caster)).getType() != HitResult.Type.MISS) continue;
            at = ctx.ground(p, 0.6, 3);
            if (at != null) break;
        }
        f.spring = at == null ? me : at;
        ctx.fx("rise", f.spring).dir(fwd).range(120).send();
        ctx.soundAt(f.spring, "raiton.rairyuu.rise", 2.4F, 1F);
        for (LivingEntity t : ctx.enemies(f.spring.add(0, 1, 0), 2.4)) Hit.of(ctx).share(0.10F).from(me).knockback(0.7).launch(0.42).effect(NkEffects.PARALYSIS, 40).apply(t);
        f.ryuu = JutsuSerpent.make(ctx, "raiton/rairyuu/ryuu").length(LENGTH).radius(GIRTH).speed(1.0F).every(10).life(100 + BURST).fade(8)
            .onTick(s -> fly(ctx, f, s)).onHit((s, t) -> touch(ctx, f, s, t)).start(f.spring.subtract(0, 1.2, 0), new Vec3(fwd.x * 0.35, 1, fwd.z * 0.35));
    }

    // ------------------------------------------------------------ 視線で操る

    private static void fly(JutsuContext ctx, Flow f, JutsuSerpent s) {
        if (s.ending()) return;
        if (!ctx.caster.isAlive() || ctx.caster.level() != s.level()) {
            s.finish();
            return;
        }
        if (f.coil >= 0) {
            coil(ctx, f, s);
            return;
        }
        Vec3 v = s.velocity(), at = s.position();
        if (s.age() < CLIMB) {
            // 起き上がる: 術者の右前の空へ。視界の真ん中は空けておく
            Vec3 up = f.spring.add(ctx.forward().scale(2.0)).add(ctx.right().scale(1.4)).add(0, 5.5, 0);
            s.drive(clear(s, JutsuProjectile.turn(v.normalize().scale(0.95), up.subtract(at), 16)));
            return;
        }
        LivingEntity prey = ctx.target(REACH, 11F);
        Vec3 spot = prey != null ? Targets.center(prey) : ctx.aim(REACH), to = spot.subtract(at);
        double far = to.length();
        if (f.swing > 0) {
            // 噛み抜いた勢いで行き過ぎ、横へ大きく舞い上がってから返す
            f.swing--;
            to = spot.add(f.away.scale(7.5)).add(0, 4.2, 0).subtract(at);
        } else if (far < 1.9) {
            Vec3 flat = new Vec3(v.x, 0, v.z);
            flat = flat.lengthSqr() < 1.0E-3 ? ctx.forward() : flat.normalize();
            f.side = -f.side;
            double a = f.side * 0.95;
            f.away = new Vec3(flat.x * Math.cos(a) - flat.z * Math.sin(a), 0, flat.x * Math.sin(a) + flat.z * Math.cos(a));
            f.swing = 9;
        }
        if (at.distanceTo(ctx.caster.position()) > LEASH) {
            f.swing = 0;
            to = spot.subtract(at);
        }
        boolean lunge = f.swing == 0 && far < 9;
        double speed = v.length() + ((lunge ? 1.55 : 1.18) - v.length()) * 0.35;
        s.drive(clear(s, JutsuProjectile.turn(v.normalize().scale(speed), to, lunge ? 24 : 17)));
    }

    /** 地面と壁をすり抜けない。面に沿って滑る */
    private static Vec3 clear(JutsuSerpent s, Vec3 v) {
        Vec3 at = s.position(), next = at.add(v);
        double y = Targets.groundY(s.level(), next.x, Math.max(at.y, next.y) + 0.2, next.z, 2, 4);
        if (s.age() > 2 && !Double.isNaN(y) && next.y < y + 0.95) v = new Vec3(v.x, Mth.clamp(y + 0.95 - at.y, -0.6, 0.9), v.z);
        if (s.age() <= 2 || v.lengthSqr() < 1.0E-4) return v;
        BlockHitResult hit = s.level().clip(new ClipContext(at, at.add(v.normalize().scale(v.length() + 0.8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, s));
        if (hit.getType() == HitResult.Type.MISS || hit.isInside()) return v;
        Direction d = hit.getDirection();
        Vec3 n = new Vec3(d.getStepX(), d.getStepY(), d.getStepZ()), slide = v.subtract(n.scale(v.dot(n)));
        return slide.lengthSqr() < 0.04 ? new Vec3(-n.z, 0.6, n.x).scale(v.length()) : slide.normalize().scale(v.length()).add(n.scale(0.12));
    }

    private static void touch(JutsuContext ctx, Flow f, JutsuSerpent s, LivingEntity t) {
        if (f.coil >= 0) return;
        boolean head = s.position().distanceTo(Targets.center(t)) < 2.6;
        s.hit().share(head ? 0.15F : 0.09F).from(s.position()).knockback(head ? 0.35 : 0.15).launch(head ? 0.26 : 0.10).effect(NkEffects.PARALYSIS, 40).hitstun(6).apply(t);
        if (head) s.setParam(++f.bites % 90 + 1);
        ctx.fxOn(t, "touch").dir(s.velocity()).scale(head ? 1F : 0.6F).range(80).send();
        ctx.soundAt(Targets.center(t), "raiton.rairyuu.bite", head ? 1.6F : 0.9F, head ? 1F : 1.2F);
        // 濡れた所で噛まれれば、その水全体が電気を帯びる
        if (Flood.wet(ctx.level, t.position().add(0, 0.1, 0))) {
            ctx.fx("water", t.position()).range(80).send();
            conduct(ctx, t.position(), 2, 0.06F);
        }
    }

    // ------------------------------------------------------------ とぐろ → 放電

    @Override
    public void channelEnd(JutsuContext ctx) {
        Flow f = ctx.data(Flow.class);
        if (f == null) return;
        if (f.field != null && !f.field.isRemoved()) f.field.finish();
        JutsuSerpent s = f.ryuu;
        if (s == null || s.isRemoved()) return;
        if (ctx.aborted() || !ctx.caster.isAlive() || s.age() < CLIMB - 2) {
            s.finish();
            return;
        }
        LivingEntity prey = ctx.target(REACH, 14F);
        Vec3 want = prey != null ? prey.position() : ctx.aimGround(REACH);
        f.knot = ctx.groundOr(want.add(0, 0.5, 0), 1, 10);
        Vec3 off = s.position().subtract(f.knot), v = s.velocity();
        f.angle = Math.atan2(off.z, off.x);
        f.wide = Math.max(2.4, off.horizontalDistance());
        f.from = Math.max(0.9, off.y);
        f.spin = off.x * v.z - off.z * v.x >= 0 ? 1 : -1;
        f.coil = 0;
        s.setParam(COILING);
        CutGuard.offer(ctx, BURST + 26);
        ctx.fxOn("coil").target(f.knot).range(140).send();
        ctx.soundAt(f.knot, "raiton.rairyuu.coil", 2.2F, 1F);
        ctx.anim("cast_raise");
        ctx.later(COIL - 3, () -> ctx.anim("cast_grip"));
    }

    /** とぐろの道。獲物のまわりを巻きながら締まり、頭は上へ昇っていく */
    private static Vec3 ring(Flow f, double t) {
        double in = Mth.clamp(t / 9, 0, 1), k = in * in * (3 - 2 * in), r = f.wide + (3.1 - f.wide) * k - 0.75 * Mth.clamp((t - 9) / (BURST - 9.0), 0, 1);
        // 遠い間はゆっくり、近づくほど速く回る（進む速さをそろえる）
        double turn = 0, dt = 0.5;
        for (double q = 0; q < t; q += dt) {
            double i = Mth.clamp(q / 9, 0, 1), rr = f.wide + (3.1 - f.wide) * i * i * (3 - 2 * i);
            turn += Math.min(0.62, 1.7 / rr) * Math.min(dt, t - q);
        }
        double a = f.angle + f.spin * turn, low = f.from + (0.9 - f.from) * Mth.clamp(t / 7, 0, 1), y = low + 4.0 * Math.pow(Mth.clamp((t - 7) / (BURST - 7.0), 0, 1), 1.2);
        return f.knot.add(Math.cos(a) * r, y, Math.sin(a) * r);
    }

    private static void coil(JutsuContext ctx, Flow f, JutsuSerpent s) {
        int t = f.coil++;
        if (t >= BURST) {
            s.finish();
            burst(ctx, f);
            return;
        }
        Vec3 step = ring(f, t + 1).subtract(s.position());
        s.drive(step.length() > 4 ? step.normalize().scale(4) : step);
        if (t == COIL - 6) {
            s.setParam(ROARING);
            ctx.soundAt(s.position(), "raiton.rairyuu.roar", 2.8F, 1F);
        }
        if (t < 7) return;
        // 巻かれた者は中へ引き寄せられ、出られない
        for (LivingEntity e : ctx.enemies(f.knot.add(0, 1, 0), 3.8)) {
            if (!Boss.is(e)) {
                Vec3 d = f.knot.subtract(e.position());
                e.setDeltaMovement(d.x * 0.18, Math.min(0.05, e.getDeltaMovement().y), d.z * 0.18);
                e.hurtMarked = true;
            }
            if (t % 5 == 2) Hit.of(ctx).share(0.04F).from(f.knot).knockback(0).effect(NkEffects.BOUND, 12).silent().apply(e);
        }
    }

    private static void burst(JutsuContext ctx, Flow f) {
        Vec3 at = f.knot;
        boolean wet = Flood.wet(ctx.level, at.add(0, 0.05, 0)) || !ctx.level.getFluidState(BlockPos.containing(at.x, at.y - 0.4, at.z)).isEmpty();
        ctx.fx("burst", at).dir(ctx.forward()).params(wet ? 1 : 0).range(160).send();
        ctx.soundAt(at, "raiton.rairyuu.burst", 3.2F, 1F);
        Set<Integer> done = new HashSet<>();
        for (LivingEntity t : ctx.enemies(at.add(0, 1, 0), 5.2)) {
            if (!Targets.lineOfSight(ctx.level, at.add(0, 1, 0), t)) continue;
            done.add(t.getId());
            Hit.of(ctx).share(0.52F).from(at).knockback(1.2).launch(0.78).effect(NkEffects.PARALYSIS, 80).heavy().apply(t);
        }
        // 解けた龍が地を走り、遅れて外の者の足をすくう
        ctx.every(4, 2, i -> {
            for (LivingEntity t : ctx.enemies(at.add(0, 0.4, 0), 6.5 + 2 * i)) {
                if (!(t.onGround() || t.isInWater()) || !Targets.lineOfSight(ctx.level, at.add(0, 1, 0), t) || !done.add(t.getId())) continue;
                Hit.of(ctx).share(0.16F).from(at).knockback(0.5).launch(0.34).effect(NkEffects.PARALYSIS, 60).apply(t);
            }
        });
        for (LivingEntity t : Flood.conduct(ctx, at, 4, 20)) {
            if (done.add(t.getId())) Hit.of(ctx).share(0.22F).from(at).knockback(0.3).launch(0.3).effect(NkEffects.PARALYSIS, 80).apply(t);
        }
        // 真ん中は焼き跡のために残し、電流の走った先が五つ弾ける
        if (!wet) {
            double a0 = ctx.random.nextDouble() * Math.PI * 2;
            for (int i = 0; i < 5; i++) {
                double a = a0 + i * Math.PI * 0.4, r = 7 + ctx.random.nextDouble() * 1.6;
                Vec3 p = ctx.ground(at.add(Math.cos(a) * r, 0.5, Math.sin(a) * r), 2, 5);
                if (p != null && p.distanceTo(ctx.caster.position()) > 3) Terrain.by(ctx).lining(Terrain.SCORCHED).delay(1 + i % 3).debris(7, 0.6F).crater(p, 1.5, 1.0);
            }
        }
        // 残心: 握った拳を開き、残った雷を払い捨てる
        ctx.later(7, () -> {
            if (!CastManager.isBusy(ctx.caster) && ctx.caster.onGround() && !ctx.caster.swinging) ctx.anim("rairyuu_zanshin");
        });
    }
}
