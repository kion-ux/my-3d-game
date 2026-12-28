package dev.kiso.ninkai.sato;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/** 話しかけられたら、手を止めて向き直る。座っている者は立たない（{@link Kurashi} が顔だけ向ける） */
final class Mukau extends Goal {
    private final Satobito me;

    Mukau(Satobito me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return !me.scared() && !me.shigusa().seated && me.guest() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        me.getNavigation().stop();
        me.shigusa(me.child() ? Shigusa.NASHI : Shigusa.MUKAU);
    }

    @Override
    public void stop() {
        me.shigusa(Shigusa.NASHI);
    }

    @Override
    public void tick() {
        Player p = me.guest();
        if (p == null) return;
        Kurashi.halt(me);
        me.getLookControl().setLookAt(p, 30F, 30F);
        me.face(p.position(), 9F);
    }
}
