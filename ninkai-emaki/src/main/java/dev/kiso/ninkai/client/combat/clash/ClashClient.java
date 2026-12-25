package dev.kiso.ninkai.client.combat.clash;

import dev.kiso.ninkai.client.model.NkItemRenderer;
import dev.kiso.ninkai.combat.clash.Mokujin;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 弾き合いのクライアント側の登録。乱れの目盛りは {@code client.hud.MidarePart} */
public final class ClashClient {
    private ClashClient() {}

    public static void init(IEventBus modBus, IEventBus bus) {
        ClashFx.register();
        NkItemRenderer.register(Mokujin.ITEM, "item/uchikomi_mokujin");
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(Mokujin.TYPE.get(), MokujinRenderer::new));
        KimeteClient.init(bus);
        KiriFx.init(bus);
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            ClashFx.clear();
            KimeteClient.clear();
            KiriFx.clear();
        });
    }
}
