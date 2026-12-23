package dev.kiso.ninkai.client;

import dev.kiso.ninkai.Ninkai;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/** クライアント側の入口。各分野の初期化クラスを呼ぶだけに保つ。 */
@Mod(value = Ninkai.MOD_ID, dist = Dist.CLIENT)
public final class NinkaiClient {
    public NinkaiClient(IEventBus modBus, ModContainer container) {
        for (ClientBootstrap b : ClientBootstrap.values()) {
            b.init.accept(modBus, container);
        }
    }
}
