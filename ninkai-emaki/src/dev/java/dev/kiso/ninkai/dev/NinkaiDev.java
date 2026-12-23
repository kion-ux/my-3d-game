package dev.kiso.ninkai.dev;

import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/** 開発専用: 台本（-Dninkai.script）どおりに実クライアントを操縦し、撮影する。 */
@Mod(value = "ninkai_dev", dist = Dist.CLIENT)
public final class NinkaiDev {
    static final Logger LOG = LogUtils.getLogger();

    public NinkaiDev(IEventBus modBus) {
        dev.kiso.ninkai.dev.testjutsu.TestJutsu.init(modBus);
        String script = System.getProperty("ninkai.script");
        if (script == null) {
            return;
        }
        DevDirector director = new DevDirector(java.nio.file.Path.of(script), java.nio.file.Path.of(System.getProperty("ninkai.out", ".")));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> director.tick());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> director.frame());
        // 外から撮るカメラの間は一人称の手を描かない
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
            if (DevCamera.active()) e.setCanceled(true);
        });
    }

    static void log(String fmt, Object... args) {
        LOG.info("[NKDEV] " + fmt, args);
    }
}
