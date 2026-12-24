package dev.kiso.ninkai.dev;

import com.mojang.logging.LogUtils;
import javax.annotation.Nullable;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/** 開発専用: 台本（-Dninkai.script）どおりに実クライアントを操縦し、撮影する。 */
@Mod(value = "ninkai_dev", dist = Dist.CLIENT)
public final class NinkaiDev {
    static final Logger LOG = LogUtils.getLogger();
    @Nullable private static DevDirector director;
    private static boolean drawn;

    public NinkaiDev(IEventBus modBus) {
        dev.kiso.ninkai.dev.testjutsu.TestJutsu.init(modBus);
        String script = System.getProperty("ninkai.script");
        if (script == null) {
            return;
        }
        dev.kiso.ninkai.client.fx.FxDebug.auto(new String[] {"off"});
        director = new DevDirector(java.nio.file.Path.of(script), java.nio.file.Path.of(System.getProperty("ninkai.out", ".")));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> director.tick());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> {
            drawn = true;
            director.frame();
        });
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> FilmRecorder.serverTicks++);
        // 外から撮るカメラの間は一人称の手を描かない
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
            if (DevCamera.active()) e.setCanceled(true);
        });
    }

    /** ゲームの1周の終わりに呼ばれる。描かなかった周だけ、撮影の時計を手で進める */
    public static void endOfLoop() {
        if (!drawn && director != null) director.unseen();
        drawn = false;
    }

    static void log(String fmt, Object... args) {
        LOG.info("[NKDEV] " + fmt, args);
    }
}
