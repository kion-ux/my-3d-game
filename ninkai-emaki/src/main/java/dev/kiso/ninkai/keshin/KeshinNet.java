package dev.kiso.ninkai.keshin;

import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 化身の願い（クライアント → サーバー） */
public final class KeshinNet {
    private KeshinNet() {}

    /** @param open 顕現の長さ（tick）。0 なら左クリックの一手 @param school 選んでいる術の系統。無ければ -1 */
    public record Ask(int open, int school) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(NkId.of("keshin_ask"));
        static final StreamCodec<ByteBuf, Ask> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ask::open, ByteBufCodecs.INT, Ask::school, Ask::new);

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        e.registrar("1").playToServer(Ask.TYPE, Ask.CODEC, (m, c) -> {
            if (!(c.player() instanceof ServerPlayer p) || !p.isAlive() || p.isSpectator() || !dev.kiso.ninkai.ninja.NinjaStatus.of(p).ninjaMode) return;
            if (m.open == 0) KeshinLogic.strike(p);
            else KeshinLogic.ask(p, m.school < 0 || m.school >= School.values().length ? null : School.values()[m.school], m.open);
        });
    }
}
