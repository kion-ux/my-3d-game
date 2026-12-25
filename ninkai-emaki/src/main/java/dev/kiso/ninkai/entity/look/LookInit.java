package dev.kiso.ninkai.entity.look;

import dev.kiso.ninkai.Ninkai;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 人の見た目のデータの登録 */
public final class LookInit {
    private LookInit() {}

    public static void init(IEventBus modBus) {
        var serializers = DeferredRegister.create(NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, Ninkai.MOD_ID);
        serializers.register("npc_look", () -> NpcLook.SERIALIZER);
        serializers.register(modBus);
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, e -> e.addListener(NpcLooks.INSTANCE));
        if (Boolean.getBoolean("ninkai.look.samples")) LookSample.init(modBus);
    }
}
