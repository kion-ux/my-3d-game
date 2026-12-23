package dev.kiso.ninkai.combat.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 実体を数tickだけ止める（アニメと入力） */
public record HitStopPayload(int entityId, byte ticks) implements CustomPacketPayload {
    public static final Type<HitStopPayload> TYPE = new Type<>(NkId.of("combat/hitstop"));
    public static final StreamCodec<ByteBuf, HitStopPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, HitStopPayload::entityId, ByteBufCodecs.BYTE, HitStopPayload::ticks, HitStopPayload::new);

    @Override
    public Type<HitStopPayload> type() {
        return TYPE;
    }
}
