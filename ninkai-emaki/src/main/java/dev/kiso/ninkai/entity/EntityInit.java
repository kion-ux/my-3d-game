package dev.kiso.ninkai.entity;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/** モブ・NPC・ボス・術エンティティ */
public final class EntityInit {
    private EntityInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        dev.kiso.ninkai.entity.look.LookInit.init(modBus);
    }
}
