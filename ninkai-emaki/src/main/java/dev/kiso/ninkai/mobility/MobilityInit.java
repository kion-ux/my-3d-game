package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.Ninkai;
import java.util.function.Supplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 忍者走り・壁走り・水面歩行・瞬身。設計と使い方は docs/api/move.md。 */
public final class MobilityInit {
    private static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);

    /** サーバー側だけの作業用データ。保存も同期もしない（死亡・再ログインで初期化されてよい） */
    static final Supplier<AttachmentType<MobilityRuntime>> RUNTIME =
        TYPES.register("mobility_runtime", () -> AttachmentType.builder(MobilityRuntime::new).build());

    private MobilityInit() {}

    /** 鉤糸の作業データ（{@code mobility.wire} だけが使う） */
    public static dev.kiso.ninkai.mobility.wire.WireHold wire(net.minecraft.world.entity.player.Player p) {
        return p.getData(RUNTIME).wire;
    }

    public static void init(IEventBus modBus, ModContainer container) {
        TYPES.register(modBus);
        // SERVER型にするのは、接続先の調整値がクライアントの先読み計算へ自動で配られるため
        container.registerConfig(ModConfig.Type.SERVER, MobilityConfig.SPEC, "ninkai/move-server.toml");
        modBus.addListener(MobilityNet::register);
        MobilityServer.register();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Mobility::onSize);
        dev.kiso.ninkai.mobility.wire.WireServer.register();
    }
}
