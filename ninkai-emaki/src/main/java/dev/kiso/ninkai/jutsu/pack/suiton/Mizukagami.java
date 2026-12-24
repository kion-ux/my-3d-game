package dev.kiso.ninkai.jutsu.pack.suiton;

import dev.kiso.ninkai.combat.Flood;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水遁・水鏡: 前に直径4の円い水鏡を立てる。敵の矢も術の弾も、撃った者へ映し返す。大きすぎる弾を返すと鏡は砕ける。
 * 間合いに踏み込んだ敵は、鏡に映った己の姿に一撃を食らう（1体につき一度）。
 */
public final class Mizukagami extends Jutsu {
    public static final float RADIUS = 2;
    private static final int RISE = 6, STRIKE = 5, CLONES = 4;

    public Mizukagami(Properties p) {
        super(p);
    }

    private static final class Mirror {
        Vec3 at, face;
        final Set<Integer> struck = new HashSet<>();
        int next = RISE + 6;
    }

    @Override
    public void execute(JutsuContext ctx) {
        Vec3 face = ctx.forward(), foot = ctx.caster.position().add(face.scale(2.4));
        // 壁際では手前に立てる
        for (double q = 2.4; q > 1.2; q -= 0.4) {
            foot = ctx.caster.position().add(face.scale(q));
            if (ctx.level.noCollision(new AABB(foot.add(0, 1.2, 0), foot.add(0, 2.0, 0)).inflate(0.15))) break;
        }
        Vec3 g = ctx.ground(foot, 1.6, 3);
        if (g != null) foot = g;
        Mirror m = ctx.data(Mirror.class, Mirror::new);
        m.face = face;
        m.at = foot.add(0, RADIUS + 0.12, 0);
        float yaw = (float) Math.toDegrees(Math.atan2(face.x, face.z));
        JutsuZone.make(ctx, "suiton/mizukagami/mirror").sphere(RADIUS + 0.2F).param(yaw).life(120).fade(18).onTick(z -> tick(ctx, m, z)).onEnd(z -> {
            ctx.soundAt(m.at, "suiton.mizukagami.fall", 1.1F, 1F);
            Vec3 w = ctx.ground(m.at, 0, 4);
            if (w != null) Flood.soak(ctx, w, 2.2F, 0.05F, 90);
        }).place(m.at);
        ctx.soundAt(m.at, "suiton.mizukagami.rise", 1.2F, 1F);
    }

    private static void tick(JutsuContext ctx, Mirror m, JutsuZone z) {
        if (z.ending() || z.age() < 2) return;
        boolean broken = false;
        for (Projectile p : ctx.level.getEntitiesOfClass(Projectile.class, AABB.ofSize(m.at, 9, 9, 9))) {
            Vec3 v = p.getDeltaMovement(), hit = v.lengthSqr() < 0.01 || foreign(ctx, p.getOwner()) ? null : cross(m, p.position(), v, p.getBbWidth() * 0.5);
            if (hit == null) continue;
            Vec3 back = back(m, v, hit, p.getOwner());
            double speed = Math.max(0.9, v.length() * 1.1);
            p.setOwner(ctx.caster);
            // 矢は落ちる分だけ少し上へ返す
            p.setDeltaMovement(back.scale(speed).add(0, p.isNoGravity() ? 0 : 0.06, 0));
            p.setPos(hit.add(m.face.scale(0.2 * Math.signum(back.dot(m.face)))));
            p.hasImpulse = p.hurtMarked = true;
            shine(ctx, m, hit, 1);
        }
        for (JutsuEntity j : List.copyOf(JutsuEntity.all(ctx.level))) {
            if (!(j instanceof JutsuProjectile p) || p.ending() || p.isRemoved() || foreign(ctx, p.getOwner())) continue;
            Vec3 v = p.velocity(), hit = cross(m, p.position(), v, p.radius() * 0.8);
            if (hit == null) continue;
            Vec3 back = back(m, v, hit, p.getOwner());
            p.deflect(ctx.caster, back.scale(Math.max(0.8, v.length() * 1.15)));
            p.setPos(hit.add(m.face.scale((0.2 + p.radius()) * Math.signum(back.dot(m.face)))));
            shine(ctx, m, hit, Math.min(2, 1 + p.radius()));
            broken |= p.radius() > 1.3F;
        }
        if (broken) {
            z.finish();
            return;
        }
        if (z.age() < m.next || m.struck.size() >= CLONES) return;
        for (LivingEntity t : ctx.enemies(m.at, 3.4)) {
            if (!m.struck.add(t.getId())) continue;
            m.next = z.age() + 12;
            strike(ctx, m, t);
            break;
        }
    }

    /** 味方の弾か（素通しする）。持ち主のいない弾は敵の弾とみなす */
    private static boolean foreign(JutsuContext ctx, @Nullable Entity owner) {
        return owner != null && (owner == ctx.caster || !ctx.isEnemy(owner));
    }

    /** 次の1tickで鏡の面を横切る点。横切らなければ null */
    @Nullable
    private static Vec3 cross(Mirror m, Vec3 p, Vec3 v, double r) {
        double s = p.subtract(m.at).dot(m.face), w = v.dot(m.face), pad = 0.25 + r;
        if (s * w >= 0 && Math.abs(s) > 0.05 || Math.abs(w) < 1.0E-4) return null;
        double t = -s / w;
        if (Math.abs(s) - Math.abs(w) > pad || t < 0) return null;
        Vec3 hit = p.add(v.scale(Math.min(t, 1.5)));
        Vec3 off = hit.subtract(m.at);
        return off.subtract(m.face.scale(off.dot(m.face))).length() <= RADIUS + 0.3 + r * 0.6 ? hit : null;
    }

    /** 映し返す向き。撃った者が同じ側にいればそちらへ、いなければ鏡の理どおりに */
    private static Vec3 back(Mirror m, Vec3 v, Vec3 from, @Nullable Entity owner) {
        Vec3 mirrored = v.subtract(m.face.scale(2 * v.dot(m.face))).normalize();
        if (!(owner instanceof LivingEntity who) || !who.isAlive() || who.level().isClientSide) return mirrored;
        Vec3 to = Targets.center(who).subtract(from);
        return to.lengthSqr() < 48 * 48 && to.normalize().dot(mirrored) > 0.1 ? to.normalize() : mirrored;
    }

    private static void shine(JutsuContext ctx, Mirror m, Vec3 at, float power) {
        ctx.fx("shine", at).dir(m.face).scale(power).send();
        ctx.soundAt(at, "suiton.mizukagami.shine", 1.1F, 1.08F - 0.12F * power);
    }

    /** 鏡に映った姿が歩み出て、本物を打つ */
    private static void strike(JutsuContext ctx, Mirror m, LivingEntity t) {
        Vec3 off = t.position().subtract(m.at), flat = m.face.scale(off.dot(m.face));
        double side = Math.signum(off.dot(m.face));
        if (side == 0) side = 1;
        Vec3 slide = off.subtract(flat).multiply(1, 0, 1);
        if (slide.length() > 1.2) slide = slide.normalize().scale(1.2);
        Vec3 from = new Vec3(m.at.x, t.getY(), m.at.z).add(slide), way = t.position().subtract(from).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.04 ? m.face.scale(side) : way.normalize();
        Vec3 dir = way;
        ctx.fx("clone", from).dir(dir).entity(t).target(t.position()).params(STRIKE).send();
        ctx.soundAt(from.add(0, 1, 0), "suiton.mizukagami.clone", 1.2F, 1F);
        ctx.later(STRIKE, () -> {
            if (!t.isAlive() || t.position().distanceTo(from) > 5.2) return;
            Hit.of(ctx).share(0.9F).dir(dir).knockback(0.95).launch(0.32).hitstop(3).effect(dev.kiso.ninkai.combat.effect.NkEffects.WET, 80).apply(t);
            ctx.soundAt(Targets.center(t), "suiton.suidan.splash", 1.2F, 0.8F);
        });
    }
}
