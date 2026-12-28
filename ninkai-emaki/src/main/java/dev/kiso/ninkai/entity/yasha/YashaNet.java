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

    /** A級・S級の技の名乗り（サーバー → クライアント） */
    public record Ougi(int who, String key, int rank, int ticks) implements CustomPacketPayload {
        public static final Type<Ougi> TYPE = new Type<>(NkId.of("yasha_ougi"));
        static final StreamCodec<ByteBuf, Ougi> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ougi::who, ByteBufCodecs.stringUtf8(64), Ougi::key, ByteBufCodecs.VAR_INT, Ougi::rank, ByteBufCodecs.VAR_INT, Ougi::ticks, Ougi::new);

        @Override
        public Type<Ougi> type() {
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

    /** 勝った知らせ（サーバー → 本人） */
    public record Won(int star, boolean first) implements CustomPacketPayload {
        public static final Type<Won> TYPE = new Type<>(NkId.of("yasha_won"));
        static final StreamCodec<ByteBuf, Won> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Won::star, ByteBufCodecs.BOOL, Won::first, Won::new);

        @Override
        public Type<Won> type() {
            return TYPE;
        }
    }

    /** 灯した星（サーバー → 本人） */
    public record Stars(int lit) implements CustomPacketPayload {
        public static final Type<Stars> TYPE = new Type<>(NkId.of("yasha_stars"));
        static final StreamCodec<ByteBuf, Stars> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Stars::lit, Stars::new);

        @Override
        public Type<Stars> type() {
            return TYPE;
        }
    }

    /** クライアントが差し込む */
    public static Consumer<Stars> lit = m -> {};
    public static Consumer<Won> victory = m -> {};
    public static Consumer<Say> heard = m -> {};
    public static Consumer<Ougi> named = m -> {};

    private YashaNet() {}

    static void say(ServerPlayer to, Yasha who, String key) {
        PacketDistributor.sendToPlayer(to, new Say(who.getId(), key));
    }

    static void ougi(ServerPlayer to, Yasha who, String key, dev.kiso.ninkai.jutsu.JutsuRank rank, int ticks) {
        PacketDistributor.sendToPlayer(to, new Ougi(who.getId(), key, rank.ordinal(), ticks));
    }

    static void won(ServerPlayer to, Hoshi h, boolean first) {
        PacketDistributor.sendToPlayer(to, new Won(h.ordinal(), first));
    }

    static void stars(ServerPlayer to) {
        PacketDistributor.sendToPlayer(to, new Stars(YashaRecord.of(to).lit()));
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Say.TYPE, Say.CODEC, (m, c) -> heard.accept(m));
        r.playToClient(Ougi.TYPE, Ougi.CODEC, (m, c) -> named.accept(m));
        r.playToClient(Won.TYPE, Won.CODEC, (m, c) -> victory.accept(m));
        r.playToClient(Stars.TYPE, Stars.CODEC, (m, c) -> lit.accept(m));
        r.playToServer(Skip.TYPE, Skip.CODEC, (m, c) -> {
            if (!(c.player() instanceof ServerPlayer p)) return;
            Kurai k = Kurai.of(p);
            if (k != null) k.skip(p);
        });
    }
}
