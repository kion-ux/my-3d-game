package dev.kiso.ninkai.jutsu.pack.katon;

import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・火燕: 炎の燕5羽を時間差で吐く。いったん左右と上へ大きく散り、身を翻して獲物へ集まる。
 * 遠回りして届くので、盾や柱の裏にいる相手にも横から回り込む。獲物が多ければ1羽ずつ別の相手を狙う。
 */
public final class Hitsubame extends Jutsu {
    private static final int BIRDS = 5, TURN_AT = 7;
    /** 散る向き（右が正, 上が正）。左右交互に外から内へ、最後の1羽は真上へ抜ける */
    private static final float[][] OUT = {{62, 14}, {-62, 14}, {34, 30}, {-34, 30}, {4, 52}};

    public Hitsubame(Properties p) {
        super(p);
    }

    @Override
    public void execute(JutsuContext ctx) {
        ctx.fxOn("breath").pos(ctx.mouth()).dir(ctx.look()).send();
        ctx.sound("katon.hitsubame.breath", 1.1F, 1F);
        List<LivingEntity> prey = new ArrayList<>(ctx.enemiesInCone(ctx.eye(), ctx.look(), 24, 32));
        LivingEntity first = ctx.target(24, 14);
        prey.sort(Comparator.comparingDouble(t -> t == first ? -1 : t.distanceToSqr(ctx.caster)));
        for (int i = 0; i < BIRDS; i++) {
            int k = i;
            if (i == 0) release(ctx, 0, prey);
            else ctx.later(i * 2, () -> release(ctx, k, prey));
        }
    }

    private static void release(JutsuContext ctx, int i, List<LivingEntity> prey) {
        prey.removeIf(t -> !t.isAlive());
        LivingEntity t = prey.isEmpty() ? null : prey.get(i % prey.size());
        Vec3 from = Hands.MOUTH.of(ctx.caster), f = ctx.forward(), side = ctx.right();
        float yaw = OUT[i][0] * Mth.DEG_TO_RAD, pitch = (OUT[i][1] + Mth.clamp(-ctx.caster.getXRot(), -40, 40) * 0.8F) * Mth.DEG_TO_RAD;
        Vec3 dir = f.scale(Mth.cos(yaw)).add(side.scale(Mth.sin(yaw))).scale(Mth.cos(pitch)).add(0, Mth.sin(pitch), 0);
        // 獲物がいなければ、狙った場所へ翻る
        Vec3 spot = ctx.aim(24);
        JutsuProjectile.make(ctx, "katon/hitsubame/swallow").from(from).direction(dir).speed(0.84F).radius(0.42F).life(50).param(i).homing(15, 24).homingDelay(TURN_AT).relentless().target(t)
            .onTick(p -> {
                if (t == null && p.age() >= TURN_AT && p.position().distanceToSqr(spot) > 2) {
                    Vec3 v = p.velocity();
                    p.setVelocity(JutsuProjectile.turn(v.normalize(), spot.subtract(p.position()), 15).normalize().scale(v.length()));
                }
                if (p.age() == TURN_AT) ctx.soundAt(p.position(), "katon.hitsubame.turn", 0.8F, 0.92F + 0.06F * i);
            })
            .onHitEntity((p, e) -> p.hit().share(0.27F).knockback(0.22).fire(60).hitstop(1).apply(e))
            .onImpact(p -> {
                ctx.fx("burst", p.position()).dir(p.velocity()).range(64).send();
                ctx.soundAt(p.position(), "katon.hitsubame.burst", 1F, 0.94F + 0.05F * i);
            }).burstOnExpire().shoot();
        ctx.soundAt(from, "katon.hitsubame.launch", 0.8F, 0.94F + 0.05F * i);
    }
}
