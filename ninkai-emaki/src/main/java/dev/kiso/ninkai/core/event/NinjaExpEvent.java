package dev.kiso.ninkai.core.event;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** 忍の経験値を得る直前（サーバー側）。{@link #amount} を書き換えられる。設定の倍率は掛かったあと。 */
public final class NinjaExpEvent extends Event implements ICancellableEvent {
    public final ServerPlayer player;
    public int amount;

    public NinjaExpEvent(ServerPlayer player, int amount) {
        this.player = player;
        this.amount = amount;
    }
}
