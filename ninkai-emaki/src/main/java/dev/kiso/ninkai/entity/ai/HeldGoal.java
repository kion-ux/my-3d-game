package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.entity.Shinobi;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;

/** 決め手・競り合い・崩れの間は、ほかのどの行動にも体を渡さない */
public final class HeldGoal extends Goal {
    private final Shinobi me;

    public HeldGoal(Shinobi me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return me.held();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        me.getNavigation().stop();
        Steps.still(me);
    }
}
