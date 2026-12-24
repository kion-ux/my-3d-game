package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.combat.melee.WeaponSet;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * 間合いに入ったら {@link ExchangeBrain} で打ち合う行動。元の近接攻撃より高い優先度で足す。
 * 間合いの外では何もしないので、追いかけるのは元の行動に任せられる。
 */
public class ExchangeGoal extends Goal {
    protected final Mob mob;
    protected final Rank rank;
    private final BooleanSupplier allowed;
    private int side = 1, turn;

    /** @param allowed 今この相手と打ち合ってよいか（設定・忍モードなど） */
    public ExchangeGoal(Mob mob, Rank rank, BooleanSupplier allowed) {
        this.mob = mob;
        this.rank = rank;
        this.allowed = allowed;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean fits(double range) {
        LivingEntity t = mob.getTarget();
        return t != null && t.isAlive() && !mob.isBaby() && WeaponSet.of(mob.getMainHandItem()) != WeaponSet.FISTS && allowed.getAsBoolean() && mob.distanceToSqr(t) < range * range && mob.hasLineOfSight(t);
    }

    @Override
    public boolean canUse() {
        return fits(3.6);
    }

    @Override
    public boolean canContinueToUse() {
        return Midare.broken(mob) || fits(6);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.getNavigation().stop();
        mob.setAggressive(true);
    }

    @Override
    public void stop() {
        ExchangeBrain b = ExchangeBrain.get(mob);
        if (b != null) b.leave();
        mob.getMoveControl().strafe(0F, 0F);
    }

    @Override
    public void tick() {
        LivingEntity t = mob.getTarget();
        if (t == null) return;
        ExchangeBrain b = ExchangeBrain.of(mob, rank);
        b.tick(t);
        mob.getLookControl().setLookAt(t, 30F, 30F);
        if (b.phase() != ExchangeBrain.Phase.WATCH || Midare.broken(mob)) {
            mob.getMoveControl().strafe(0F, 0F);
            return;
        }
        // 息を計る間は、二歩半の間合いを保ってゆっくり回り込む
        if (--turn <= 0) {
            turn = 30 + mob.getRandom().nextInt(30);
            side = -side;
        }
        double d = Math.sqrt(mob.distanceToSqr(t));
        mob.getMoveControl().strafe((float) Mth.clamp((d - 2.4) * 0.8, -0.5, 0.7), 0.22F * side);
    }

}
