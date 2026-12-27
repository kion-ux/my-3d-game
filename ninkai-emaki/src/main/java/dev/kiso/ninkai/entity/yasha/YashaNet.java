package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class YashaNet {
    /** 夜叉の一言（サーバー → クライアント）。key は言語キー */
    public record Say(int who, String key) implements CustomPacketPayload {
        public static final Type<Say> TYPE = new Type<>(NkId.of("yasha_say"));
        static final StreamCodec<ByteBuf, Say> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Say::who, ByteBufCodecs.stringUtf8(96), Say::key, Say::new);

        @Override
        public Type<Say> type() {
            return TYPE;
        }
    }

    /** 登場を飛ばす（クライアント → サーバー） */
    public record Skip() implements CustomPacketPayload {
        public static final Type<Skip> TYPE = new Type<>(NkId.of("yasha_skip"));
        static final StreamCodec<ByteBuf, Skip> CODEC = StreamCodec.unit(new Skip());

        @Override
        public Type<Skip> type() {
            return TYPE;
        }
    }

    /** クライアントが差し込む */
    public static Consumer<Say> heard = m -> {};

    private YashaNet() {}

    static void say(ServerPlayer to, Yasha who, String key) {
        PacketDistributor.sendToPlayer(to, new Say(who.getId(), key));
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Say.TYPE, Say.CODEC, (m, c) -> heard.accept(m));
        r.playToServer(Skip.TYPE, Skip.CODEC, (m, c) -> {
            if (!(c.player() instanceof ServerPlayer p)) return;
            Kurai k = Kurai.of(p);
            if (k != null) k.skip(p);
        });
    }
}
