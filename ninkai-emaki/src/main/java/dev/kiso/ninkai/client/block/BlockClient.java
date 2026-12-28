package dev.kiso.ninkai.client.block;

import dev.kiso.ninkai.block.BlockInit;
import dev.kiso.ninkai.block.StrikeBlock;
import dev.kiso.ninkai.block.WheelBlock;
import dev.kiso.ninkai.util.NkId;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

/** ブロックの描画設定。半透明や抜きの指定はモデル JSON の render_type に書く */
public final class BlockClient {
    private BlockClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        modBus.addListener(ModelEvent.RegisterGeometryLoaders.class, e -> e.register(NkId.of("mesh"), new MeshModel.Loader()));
        modBus.addListener(ModelEvent.RegisterAdditional.class, e -> BlockInit.all().values().forEach(b -> {
            if (b.get() instanceof StrikeBlock s && s.moving) {
                e.register(SwingRenderer.model(s));
            }
            if (b.get() instanceof WheelBlock w) {
                e.register(WheelRenderer.model(w));
            }
        }));
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(BlockInit.SWING.get(), SwingRenderer::new));
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerBlockEntityRenderer(BlockInit.WHEEL.get(), WheelRenderer::new));
    }
}
