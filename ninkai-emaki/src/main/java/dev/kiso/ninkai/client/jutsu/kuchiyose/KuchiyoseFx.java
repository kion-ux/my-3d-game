package dev.kiso.ninkai.client.jutsu.kuchiyose;

import dev.kiso.ninkai.client.jutsu.teiban.BugudzukushiFx;
import dev.kiso.ninkai.client.jutsu.teiban.ShouryouumaFx;
import dev.kiso.ninkai.jutsu.pack.kuchiyose.Gama;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 口寄せの演出レシピ登録（クライアント専用） */
public final class KuchiyoseFx {
    private KuchiyoseFx() {}

    public static void init() {
        ShouryouumaFx.register();
        BugudzukushiFx.register();
        OhgamaFx.register();
        ModLoadingContext.get().getActiveContainer().getEventBus().addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(Gama.TYPE.get(), GamaRenderer::new));
    }
}
