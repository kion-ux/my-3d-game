package dev.kiso.ninkai.world;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** 集落への出入りを見張り、イベントとパケットを出す */
final class WorldEvents {
    private static final Map<UUID, SettlementRecord> INSIDE = new ConcurrentHashMap<>();

    private WorldEvents() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && p.tickCount % 10 == 0) {
                check(p);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> INSIDE.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> INSIDE.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class, e -> WorldCommands.register(e.getDispatcher(), e.getBuildContext()));
    }

    private static void check(ServerPlayer p) {
        SettlementRecord was = INSIDE.get(p.getUUID());
        Optional<SettlementRecord> now = Settlements.at(p.serverLevel(), p.blockPosition());
        if (was != null && now.isPresent() && now.get().key() == was.key() || was == null && now.isEmpty()) {
            return;
        }
        if (was != null) {
            NeoForge.EVENT_BUS.post(new SettlementEvent.Leave(p, was));
            INSIDE.remove(p.getUUID());
        }
        now.ifPresent(r -> {
            INSIDE.put(p.getUUID(), r);
            NeoForge.EVENT_BUS.post(new SettlementEvent.Enter(p, r));
        });
        PacketDistributor.sendToPlayer(p, now.map(SettlementPayload::of).orElse(SettlementPayload.NONE));
    }
}
