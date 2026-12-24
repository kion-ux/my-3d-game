package dev.kiso.ninkai.fx;

import dev.kiso.ninkai.anim.AnimPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** FX/アニメ発火パケットの登録 */
public final class FxInit {
    private FxInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        CutGuard.init(modBus);
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> {
            PayloadRegistrar r = e.registrar("1");
            // ハンドラ本体はクライアント専用クラス。ラムダの中でだけ参照するので専用サーバーでは読み込まれない
            r.playToClient(FxPayload.TYPE, FxPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.fx.FxRegistry.handle(p)));
            r.playToClient(AnimPayload.TYPE, AnimPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.anim.AnimDispatch.handle(p)));
        });
    }
}
