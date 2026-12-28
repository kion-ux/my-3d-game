package dev.kiso.ninkai.client.world;

import dev.kiso.ninkai.world.SettlementPayload;
import dev.kiso.ninkai.world.WorldInit;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 空・霧・環境演出 */
public final class WorldClient {
    private WorldClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, WorldConfig.SPEC, "ninkai/world-client.toml");
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, WorldChoice::open);
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Pre.class, WorldChoice::draw);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> Asagiri.tick());
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(WorldInit.ROPE_HOOK_BE.get(), RopeRenderer::new));
        // 里や村へ入ると、その名が題字で出る。続けて出入りしても、同じ里は間を置く
        CurrentSettlement.listen(Daiji::enter);
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> CurrentSettlement.set(SettlementPayload.NONE));
    }
}
