package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 秘具の通信。クライアントから届くのは「選んでいる系統」と「飛ばす」だけで、どちらも持ち主自身にしか効かない */
public final class SouzouNet {
    private static final Map<UUID, School> PICKED = new HashMap<>();

    /** 絵巻(HUD)で選んでいる系統 */
    public record Pick(School school) implements CustomPacketPayload {
        public static final Type<Pick> TYPE = new Type<>(NkId.of("souzou_pick"));
        static final StreamCodec<ByteBuf, Pick> CODEC = School.STREAM_CODEC.map(Pick::new, Pick::school);

        @Override
        public Type<Pick> type() {
            return TYPE;
        }
    }

    /** 大絵巻の儀を飛ばす */
    public record Skip() implements CustomPacketPayload {
        public static final Type<Skip> TYPE = new Type<>(NkId.of("souzou_skip"));
        static final StreamCodec<ByteBuf, Skip> CODEC = StreamCodec.unit(new Skip());

        @Override
        public Type<Skip> type() {
            return TYPE;
        }
    }

    /** 空を回す。from から to へ、ticks かけて（サーバーと同じ緩急で毎フレーム） */
    public record SkyTurn(long from, long to, int ticks) implements CustomPacketPayload {
        public static final Type<SkyTurn> TYPE = new Type<>(NkId.of("souzou_sky"));
        static final StreamCodec<ByteBuf, SkyTurn> CODEC = StreamCodec.composite(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, SkyTurn::from, net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, SkyTurn::to, net.minecraft.network.codec.ByteBufCodecs.VAR_INT, SkyTurn::ticks, SkyTurn::new);

        @Override
        public Type<SkyTurn> type() {
            return TYPE;
        }
    }

    /** クライアントが差し替える */
    public static java.util.function.Consumer<SkyTurn> skyTurn = m -> {};

    private SouzouNet() {}

    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToServer(Pick.TYPE, Pick.CODEC, (m, c) -> PICKED.put(c.player().getUUID(), m.school()));
        r.playToClient(SkyTurn.TYPE, SkyTurn.CODEC, (m, c) -> skyTurn.accept(m));
        r.playToServer(Skip.TYPE, Skip.CODEC, (m, c) -> {
            if (c.player() instanceof ServerPlayer p) GreatRite.skip(p);
        });
    }

    static School picked(ServerPlayer p) {
        return PICKED.getOrDefault(p.getUUID(), School.KATON);
    }

    static void forget(UUID id) {
        PICKED.remove(id);
    }

    static void clear() {
        PICKED.clear();
    }
}
