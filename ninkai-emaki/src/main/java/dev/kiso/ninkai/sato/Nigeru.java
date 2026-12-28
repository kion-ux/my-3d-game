package dev.kiso.ninkai.sato;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** 逃げる。家のほうが敵から遠ければ家へ、そうでなければ反対へ走る。家に着いたら隅で小さくなる */
final class Nigeru extends Goal {
    private final Satobito me;
    private int wait;

    Nigeru(Satobito me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return me.scared() && !me.yaku().master();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        wait = 6; // 一瞬すくんでから
        me.getNavigation().stop();
        me.shigusa(Shigusa.NASHI);
    }

    @Override
    public void stop() {
        me.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (--wait > 0) return;
        wait = 14;
        LivingEntity by = me.menace();
        if (by == null || !by.isAlive()) return;
        BlockPos home = me.home();
        double d = me.distanceToSqr(by);
        if (d > 22 * 22 && me.getNavigation().isDone()) {
            me.getLookControl().setLookAt(by, 30F, 30F);
            return;
        }
        if (home != null) {
            Vec3 h = Vec3.atBottomCenterOf(home);
            if (h.distanceToSqr(me.position()) < 4) {
                if (d > 6 * 6) {
                    me.getNavigation().stop();
                    return;
                }
            } else if (h.distanceToSqr(by.position()) > 8 * 8 && h.subtract(me.position()).normalize().dot(by.position().subtract(me.position()).normalize()) < 0.5 && me.getNavigation().moveTo(h.x, h.y, h.z, 1.3)) return;
        }
        Vec3 away = DefaultRandomPos.getPosAway(me, 14, 5, by.position());
        if (away != null) me.getNavigation().moveTo(away.x, away.y, away.z, 1.3);
    }
}
