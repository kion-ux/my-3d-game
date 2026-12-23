package dev.kiso.ninkai.client.world;

import dev.kiso.ninkai.world.SettlementPayload;
import dev.kiso.ninkai.world.WorldInit;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 空・霧・環境演出 */
public final class WorldClient {
    private WorldClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(WorldInit.ROPE_HOOK_BE.get(), RopeRenderer::new));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> CurrentSettlement.set(SettlementPayload.NONE));
    }
}
