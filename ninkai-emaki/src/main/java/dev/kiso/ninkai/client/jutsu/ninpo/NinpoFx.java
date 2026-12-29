package dev.kiso.ninkai.client.jutsu.ninpo;

import dev.kiso.ninkai.client.jutsu.teiban.HengeFx;
import dev.kiso.ninkai.client.jutsu.teiban.MijingakureFx;
import dev.kiso.ninkai.client.jutsu.teiban.NezumizanFx;
import dev.kiso.ninkai.client.jutsu.teiban.OrizuruFx;
import dev.kiso.ninkai.client.jutsu.teiban.SenshiTemariFx;
import dev.kiso.ninkai.client.jutsu.teiban.ShukuchiFx;
import dev.kiso.ninkai.client.jutsu.teiban.TatamigaeshiFx;

/** 忍法の演出レシピ登録（クライアント専用） */
public final class NinpoFx {
    private NinpoFx() {}

    public static void init() {
        HengeFx.register();
        NezumizanFx.register();
        TatamigaeshiFx.register();
        SenshiTemariFx.register();
        OrizuruFx.register();
        ShukuchiFx.register();
        MijingakureFx.register();
        net.neoforged.fml.ModLoadingContext.get().getActiveContainer().getEventBus().addListener(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(dev.kiso.ninkai.jutsu.pack.teiban.Ashiba.TYPE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new));
    }
}
