package dev.kiso.ninkai.client.core;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** コア機能のクライアント側（パケット受信・データ同期） */
public final class CoreClient {
    private CoreClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(ClientTickEvent.Post.class, e -> CastControl.tick());
        bus.addListener(EntityTickEvent.Post.class, e -> {
            // 本人は予測も含めて CastControl が進める
            if (e.getEntity() instanceof LivingEntity who && who.level().isClientSide && who != Minecraft.getInstance().player) ClientNet.tickOther(who);
        });
        // 忍者走りなどの入力加工のあとに、最後に掛ける
        bus.addListener(EventPriority.LOW, MovementInputUpdateEvent.class, CastControl::slowWhileCasting);
        bus.addListener(ClientPlayerNetworkEvent.Clone.class, e -> CastControl.reset());
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            CastControl.reset();
            CastFeedback.reset();
        });
    }
}
