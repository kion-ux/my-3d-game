package dev.kiso.ninkai.jutsu.pack.futon;

import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuEntity;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・空弾: 圧した空気の塊。軽くて速く、よく押す。
 * 体勢を崩すのが持ち味で、相手の印や溜めを必ず止め、構えを崩し、飛んでくる矢や小さな弾を押し返す。
 */
public final class Kuudan extends Jutsu {
    public Kuudan(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        ctx.later(1, () -> {
            Vec3 hand = ctx.rightHand(), dir = ctx.aimFrom(hand, 26);
            ctx.fxOn("push").pos(hand).dir(dir).send();
            ctx.sound("futon.kuudan.fire", 0.9F, 0.95F + ctx.random.nextFloat() * 0.1F);
            JutsuProjectile.make(ctx, "futon/kuudan/ball").from(hand).direction(dir).speed(1.65F).radius(0.42F).life(16).onTick(Kuudan::sweep).onHitEntity((p, t) -> {
                CastManager.interrupt(t);
                p.hit().share(0.9F).dir(p.velocity().normalize()).knockback(1.15).launch(0.22).hitstun(5).guardBreak(1.8F).apply(t);
            }).onImpact(p -> {
                Vec3 at = p.position(), way = p.velocity().lengthSqr() > 1.0E-4 ? p.velocity().normalize() : dir;
                ctx.fx("hit", at).dir(way).scale(1).send();
                ctx.soundAt(at, "futon.kuudan.hit", 1F, 0.95F + ctx.random.nextFloat() * 0.1F);
                Vec3 g = ctx.ground(at, 0.5, 2.5);
                if (g != null) Terrain.by(ctx).debris(6, 0.25F).clearPlants(g, 1.6);
            }).burstOnExpire().shoot();
        });
    }

    /** 通り道の矢と、敵の小さな弾を押し返す */
    private static void sweep(JutsuProjectile p) {
        Vec3 v = p.velocity();
        for (Projectile q : p.level().getEntitiesOfClass(Projectile.class, new AABB(p.position(), p.position()).inflate(1.1).expandTowards(v))) {
            if (q.getOwner() == p.getOwner() || q instanceof AbstractArrow a && a.getDeltaMovement().lengthSqr() < 0.01) continue;
            q.setDeltaMovement(v.normalize().scale(Math.max(0.6, q.getDeltaMovement().length() * 0.8)).add(0, 0.1, 0));
            q.setOwner(p.getOwner());
            q.hurtMarked = true;
        }
        for (JutsuEntity j : java.util.List.copyOf(JutsuEntity.all(p.level()))) {
            if (j instanceof JutsuProjectile o && o != p && o.radius() <= 0.6F && p.getOwner() != null && o.getOwner() != p.getOwner() && Targets.sweep(o.getBoundingBox().inflate(0.4), p.position(), p.position().add(v), 0.6) >= 0
                && (o.getOwner() == null || p.ctx == null || p.ctx.isEnemy(o.getOwner()))) o.deflect(p.getOwner(), v.normalize().scale(o.velocity().length()));
        }
    }
}
