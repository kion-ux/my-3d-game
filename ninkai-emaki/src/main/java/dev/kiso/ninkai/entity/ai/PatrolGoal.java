package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.entity.Shinobi;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** 野を行く見回り。頭が道を選び、ほかは少しずれた列で付いて行く */
public final class PatrolGoal extends Goal {
    private final Shinobi me;
    private int wait = 20;
    private double heading = Double.NaN;

    public PatrolGoal(Shinobi me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return me.home() == null && me.mood() == Shinobi.Mood.CALM && me.getTarget() == null;
    }

    @Nullable
    private Shinobi head() {
        return me.leader() != null && ((ServerLevel) me.level()).getEntity(me.leader()) instanceof Shinobi s && s.isAlive() ? s : null;
    }

    @Override
    public void tick() {
        Shinobi head = head();
        if (head != null) {
            // 頭の後ろ、左右に千鳥の列
            int n = Math.floorMod(me.getId(), 4);
            Vec3 back = Vec3.directionFromRotation(0, head.yBodyRot).scale(-2.2 - n * 0.9), side = Steps.side(Steps.flat(back)).scale(n % 2 == 0 ? 1.1 : -1.1);
            Vec3 at = head.position().add(back).add(side);
            double d = me.position().distanceToSqr(at);
            if (d > 2.5 && (me.tickCount % 6 == 0)) me.getNavigation().moveTo(at.x, at.y, at.z, d > 60 ? 1.1 : d > 12 ? 0.85 : 0.66);
            else if (d < 1) me.getNavigation().stop();
            return;
        }
        if (!me.getNavigation().isDone() || --wait > 0) {
            if (!me.getNavigation().isDone() && me.getRandom().nextInt(900) == 0) {
                me.getNavigation().stop(); // ふと足を止めて、あたりを見る
                wait = 50;
            }
            return;
        }
        wait = 10 + me.getRandom().nextInt(me.getRandom().nextInt(4) == 0 ? 120 : 30);
        if (Double.isNaN(heading)) heading = me.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < 6; i++) {
            double a = heading + (me.getRandom().nextDouble() - 0.5) * (0.7 + i * 0.6);
            Vec3 v = Steps.ground(me, me.position().add(Math.cos(a) * 13, 0, Math.sin(a) * 13), 8, 10);
            if (v != null && me.getNavigation().moveTo(v.x, v.y, v.z, 0.64)) {
                heading = a;
                return;
            }
        }
        heading += 1.8;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
