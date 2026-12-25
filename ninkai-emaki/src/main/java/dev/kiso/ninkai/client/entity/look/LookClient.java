package dev.kiso.ninkai.client.entity.look;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.entity.look.LookSample;
import javax.annotation.Nullable;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 人の姿の読み込みと後片付け */
public final class LookClient {
    private LookClient() {}

    public static void init(IEventBus modBus) {
        PeopleModels.init();
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(new SimplePreparableReloadListener<LookArt>() {
            @Nullable
            @Override
            protected LookArt prepare(ResourceManager manager, ProfilerFiller profiler) {
                try {
                    return new LookArt(manager);
                } catch (RuntimeException ex) {
                    LogUtils.getLogger().error("ninkai: 人の部品を読めません", ex); // 人が映らないだけなので起動は止めない
                    return null;
                }
            }

            @Override
            protected void apply(@Nullable LookArt art, ResourceManager manager, ProfilerFiller profiler) {
                PeopleModels.reload(art);
            }
        }));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> PeopleModels.tick());
        if (Boolean.getBoolean("ninkai.look.samples")) {
            LookDebug.init();
            modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(LookSample.TYPE.get(), LookDebug.SampleRenderer::new));
        }
    }
}
