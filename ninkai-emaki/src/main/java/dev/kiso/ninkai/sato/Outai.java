package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.ai.Steps;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/** 門番と里の忍の応対。声を掛けた・掛けられた人のほうを向いて立つ */
final class Outai extends Goal {
    private final SatoShinobi me;

    Outai(SatoShinobi me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return me.mood() == Shinobi.Mood.CALM && !me.acting() && me.guest() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        me.getNavigation().stop();
        me.setPosture(Shinobi.Posture.STAND);
    }

    @Override
    public void tick() {
        Player p = me.guest();
        if (p == null) return;
        Kurashi.halt(me);
        me.getLookControl().setLookAt(p, 20F, 30F);
        Steps.turn(me, p.position(), 7F);
    }
}
