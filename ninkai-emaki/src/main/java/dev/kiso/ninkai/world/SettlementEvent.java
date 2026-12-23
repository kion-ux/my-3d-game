package dev.kiso.ninkai.world;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** プレイヤーが集落に入った/出た(サーバー側、NeoForge.EVENT_BUS)。初訪問の経験値・BGM・評判表示などに使う */
public abstract class SettlementEvent extends Event {
    private final ServerPlayer player;
    private final SettlementRecord settlement;

    protected SettlementEvent(ServerPlayer player, SettlementRecord settlement) {
        this.player = player;
        this.settlement = settlement;
    }

    public ServerPlayer player() { return player; }

    public SettlementRecord settlement() { return settlement; }

    public static final class Enter extends SettlementEvent {
        public Enter(ServerPlayer p, SettlementRecord s) { super(p, s); }
    }

    public static final class Leave extends SettlementEvent {
        public Leave(ServerPlayer p, SettlementRecord s) { super(p, s); }
    }
}
