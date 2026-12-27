package dev.kiso.ninkai.jutsu.pack.hyoton;

import dev.kiso.ninkai.combat.Defense;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 氷遁・氷像身: 自分と寸分違わぬ氷の像を残し、霜の上を後ろへ滑って退く。獣や敵は像へ引き寄せられ、触れた瞬間に像が砕けて周りを凍らせる。
 * 退く途中で受けた一撃は像が身代わりになる。追撃（左クリック）で好きな時に砕ける。
 */
public final class Hyouzoushin extends Jutsu {
    public static final int STAY = 130, SLIDE = 11;
    private static final double BURST = 4.4;

    public Hyouzoushin(Properties p) {
        super(p);
    }

    private static final class Zou {
        Vec3 at;
        boolean broken;
    }

    @Override
    public FollowUp followUp() {
        return new FollowUp("jutsu.ninkai.hyoton.hyouzoushin.follow", 8, STAY - 10, Hyouzoushin::kudaku);
    }

    @Override
    public void execute(JutsuContext ctx) {
        Zou z = ctx.data(Zou.class, Zou::new);
        LivingEntity me = ctx.caster;
        Vec3 f = ctx.forward(), back = f.scale(-1);
        z.at = me.position();
        ctx.fxOn("call").pos(z.at).dir(f).params(STAY).range(80).send();
        ctx.sound("hyoton.hyouzoushin.nokosu", 1.3F, 1F);
        Vec3 g = ctx.groundOr(z.at.add(0, 0.3, 0), 1, 4);
        Terrain.by(ctx).spreadSpeed(0.9).lasting(150).debris(0, 0).surface(g.add(back.scale(3)), 3.4, (s, r) -> (r.nextInt(5) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState());
        // 退く一瞬は、像が代わりに受ける
        Defense.add(me, "hyouzoushin", SLIDE + 5, (who, source, amount) -> {
            if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || z.broken) return amount;
            ctx.later(0, () -> kudaku(ctx));
            return Defense.EVADE;
        });
        boolean ground = me.onGround();
        ctx.every(SLIDE, i -> {
            double v = 0.86 * Math.pow(1 - i / (double) SLIDE, 0.8) + 0.05;
            Vec3 d = me.getDeltaMovement();
            me.setDeltaMovement(back.x * v, i == 0 && !ground ? 0.12 : d.y, back.z * v);
            me.hurtMarked = true;
            me.resetFallDistance();
        });
        ctx.every(STAY, i -> {
            if (z.broken) return;
            if (i % 5 == 0) lure(ctx, z, i);
            if (i > 6 && touched(ctx, z)) kudaku(ctx);
            else if (i == STAY - 1) kudaku(ctx);
        });
    }

    /** 術者を追っていた獣は、動かない像の方へ向かう */
    private static void lure(JutsuContext ctx, Zou z, int i) {
        if (i > 80) return;
        for (LivingEntity t : ctx.enemies(z.at, 16)) {
            if (!(t instanceof Mob m) || m.getTarget() != null && m.getTarget() != ctx.caster) continue;
            m.getNavigation().moveTo(z.at.x, z.at.y, z.at.z, 1.15);
            m.getLookControl().setLookAt(z.at.x, z.at.y + 1.5, z.at.z);
        }
    }

    private static boolean touched(JutsuContext ctx, Zou z) {
        for (LivingEntity t : ctx.enemies(z.at.add(0, 0.9, 0), 3.4)) {
            double gap = t.position().subtract(z.at).horizontalDistance() - t.getBbWidth() * 0.5;
            if (gap < 0.85) return true;
            // 人は、間合いに入って武器を振った時
            if (t instanceof Player && t.swinging && t.getLookAngle().dot(z.at.add(0, 1, 0).subtract(t.getEyePosition()).normalize()) > 0.8) return true;
        }
        AABB box = new AABB(z.at.x - 0.6, z.at.y, z.at.z - 0.6, z.at.x + 0.6, z.at.y + 1.9, z.at.z + 0.6);
        return !ctx.level.getEntities(ctx.caster, box, e -> e instanceof Projectile p && p.getOwner() != ctx.caster || e instanceof JutsuProjectile j && j.getOwner() != ctx.caster).isEmpty();
    }

    private static void kudaku(JutsuContext ctx) {
        Zou z = ctx.data(Zou.class, Zou::new);
        if (z.broken || z.at == null) return;
        z.broken = true;
        ctx.closeFollowUp();
        Defense.remove(ctx.caster, "hyouzoushin");
        ctx.fxOn("kudake").pos(z.at).range(80).send();
        ctx.soundAt(z.at.add(0, 1, 0), "hyoton.hyouzoushin.kudake", 2F, 1F);
        for (LivingEntity t : ctx.enemies(z.at.add(0, 0.9, 0), BURST)) {
            double near = 1 - Math.min(1, t.position().distanceTo(z.at) / BURST);
            Hit.of(ctx).share((float) (0.55 + 0.4 * near)).from(z.at).knockback(0.15).effect(NkEffects.FROZEN, 50).heavy().apply(t);
        }
        Vec3 g = ctx.ground(z.at.add(0, 0.3, 0), 1, 4);
        if (g != null) Terrain.by(ctx).spreadSpeed(1.2).lasting(150).debris(0, 0).surface(g, BURST, (s, r) -> r.nextInt(6) == 0 ? null : (r.nextInt(3) == 0 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK).defaultBlockState());
    }
}
