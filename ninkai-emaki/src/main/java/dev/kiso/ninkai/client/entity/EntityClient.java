package dev.kiso.ninkai.client.entity;

import dev.kiso.ninkai.client.fx.people.PeopleFx;
import dev.kiso.ninkai.entity.EntityInit;
import dev.kiso.ninkai.sato.SatoInit;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** エンティティレンダラ登録 */
public final class EntityClient {
    private EntityClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> EntityInit.SHINOBI.values().forEach(t -> e.registerEntityRenderer(t.get(), ShinobiRenderer::new)));
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            e.registerEntityRenderer(SatoInit.MONBAN.get(), ShinobiRenderer::new);
            e.registerEntityRenderer(SatoInit.NINJA.get(), ShinobiRenderer::new);
            e.registerEntityRenderer(SatoInit.SATOBITO.get(), SatobitoRenderer::new);
        });
        PeopleFx.register();
        Nameplates.register();
        dev.kiso.ninkai.client.entity.look.LookClient.init(modBus);
    }
}
