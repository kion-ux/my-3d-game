package dev.kiso.ninkai.client.input;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.client.input.move.MoveFx;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/** キー割り当て・忍モードの操作・手動結印・移動の先読み */
public final class InputClient {
    private InputClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, MoveClientConfig.SPEC, "ninkai/move-client.toml");
        modBus.addListener(NinjaKeys::register);
        MoveFx.register();
        dev.kiso.ninkai.client.fx.wind.WindClient.init(modBus);
        modBus.addListener(FMLLoadCompleteEvent.class, e -> e.enqueueWork(MoveFx::registerFallbacks));
        modBus.addListener(FMLLoadCompleteEvent.class, e -> e.enqueueWork(() -> NinjaKeys.settle(Minecraft.getInstance().options)));
        // 他MODより先に読む。右クリックなどを横取りする判断は、だれかが消費する前にする必要がある
        dev.kiso.ninkai.client.core.CastFeedback.onNotice(n -> {
            if (n.jutsu() != null && n.kind() == dev.kiso.ninkai.net.NoticePayload.Kind.LEARNED) JutsuSelection.learned(n.jutsu());
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ClientTickEvent.Pre.class, e -> InputController.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(InputEvent.MouseScrollingEvent.class, InputController::onScroll);
        // 他MODが入力を書き換えた後の値を使う
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MovementInputUpdateEvent.class, e -> {
            if (e.getEntity() == Minecraft.getInstance().player) MoveEngine.onInput(Minecraft.getInstance().player, e.getInput());
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> MoveEngine.afterTick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            InputController.disconnected();
            MoveEngine.reset();
        });
    }
}
