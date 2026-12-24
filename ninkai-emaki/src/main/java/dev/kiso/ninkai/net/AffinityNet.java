package dev.kiso.ninkai.net;

import dev.kiso.ninkai.item.book.AffinityChoice;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 感応紙の画面のやりとり。候補を送り、選んだ系統を受け取る。正しい候補かどうかは {@link AffinityChoice#choose} が紙を見て確かめる。 */
public final class AffinityNet {
    /** サーバー → 本人: 二枚の紙に浮かんだ系統 */
    public record Ask(School first, School second) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(NkId.of("affinity_ask"));
        public static final StreamCodec<ByteBuf, Ask> STREAM_CODEC = StreamCodec.composite(School.STREAM_CODEC, Ask::first, School.STREAM_CODEC, Ask::second, Ask::new);

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    /** 本人 → サーバー: 選んだ系統 */
    public record Choose(School school) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(NkId.of("affinity_choose"));
        public static final StreamCodec<ByteBuf, Choose> STREAM_CODEC = StreamCodec.composite(School.STREAM_CODEC, Choose::school, Choose::new);

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    private AffinityNet() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, AffinityNet::register);
        AffinityChoice.asker(AffinityNet::ask);
    }

    private static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        // クライアント専用クラスはラムダの中でだけ参照する（専用サーバーで読み込ませない）
        r.playToClient(Ask.TYPE, Ask.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.gui.GuiClient.affinity(p.first(), p.second()));
        r.playToServer(Choose.TYPE, Choose.STREAM_CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer sp) AffinityChoice.choose(sp, p.school());
        });
    }

    private static void ask(ServerPlayer p, List<School> candidates) {
        if (candidates.size() >= 2) CoreNet.toPlayer(p, new Ask(candidates.get(0), candidates.get(1)));
    }
}
