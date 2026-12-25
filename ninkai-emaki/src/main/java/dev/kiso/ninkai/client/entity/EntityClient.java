package dev.kiso.ninkai.client.entity;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/** エンティティレンダラ登録 */
public final class EntityClient {
    private EntityClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        dev.kiso.ninkai.client.entity.look.LookClient.init(modBus);
    }
}
