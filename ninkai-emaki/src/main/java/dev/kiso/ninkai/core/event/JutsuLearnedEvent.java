package dev.kiso.ninkai.core.event;

import dev.kiso.ninkai.jutsu.Jutsu;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** 新しい術を習得した（サーバー側）。 */
public final class JutsuLearnedEvent extends Event {
    public final ServerPlayer player;
    public final Jutsu jutsu;

    public JutsuLearnedEvent(ServerPlayer player, Jutsu jutsu) {
        this.player = player;
        this.jutsu = jutsu;
    }
}
