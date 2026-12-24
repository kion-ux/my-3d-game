package dev.kiso.ninkai.client.item.tool;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 忍具のクライアント側の登録 */
public final class ToolClient {
    private ToolClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, ToolRenderers::register);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, GrappleSwing::tick);
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, GrappleSwing::press);
        ToolFx.register();
    }
}
