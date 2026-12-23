package dev.kiso.ninkai.core.event;

import dev.kiso.ninkai.ninja.NinjaTitle;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** 忍レベルが上がった（サーバー側）。一度に複数上がっても1回だけ飛ぶ。 */
public final class NinjaLevelUpEvent extends Event {
    public final ServerPlayer player;
    public final int oldLevel;
    public final int newLevel;

    public NinjaLevelUpEvent(ServerPlayer player, int oldLevel, int newLevel) {
        this.player = player;
        this.oldLevel = oldLevel;
        this.newLevel = newLevel;
    }

    /** 称号が変わったか */
    public boolean titleChanged() {
        return NinjaTitle.of(oldLevel) != NinjaTitle.of(newLevel);
    }
}
