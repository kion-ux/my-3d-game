package dev.kiso.ninkai.core;

import dev.kiso.ninkai.net.CoreNet;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** コア: 詠唱・データ・通信・コマンド・設定 */
public final class CoreInit {
    private CoreInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CoreConfig.SPEC, "ninkai/core-common.toml");
        NkAttributes.ATTRIBUTES.register(modBus);
        modBus.addListener(EntityAttributeModificationEvent.class, NkAttributes::addToAll);
        modBus.addListener(RegisterPayloadHandlersEvent.class, CoreNet::register);
        modBus.addListener(ModConfigEvent.Loading.class, e -> configChanged(e.getConfig()));
        modBus.addListener(ModConfigEvent.Reloading.class, e -> configChanged(e.getConfig()));
        CoreEvents.register();
    }

    private static void configChanged(ModConfig config) {
        if (config.getSpec() != CoreConfig.SPEC) return;
        CoreRules.reload();
        CoreEvents.resendRules();
    }
}
