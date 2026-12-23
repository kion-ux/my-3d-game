package dev.kiso.ninkai.client.anim;

import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** プレイヤー/人型の骨格アニメと一人称の手 */
public final class AnimClient {
    private AnimClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(ClipLibrary.INSTANCE));
    }
}
