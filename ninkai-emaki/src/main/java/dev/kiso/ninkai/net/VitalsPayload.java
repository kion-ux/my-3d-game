package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** チャクラとスタミナの現在値（使った時と、動いている間1秒に1回）。間はクライアントが予測する */
public record VitalsPayload(float chakra, float stamina, int chakraDelay, int staminaDelay) implements CustomPacketPayload {
    public static final Type<VitalsPayload> TYPE = new Type<>(NkId.of("vitals"));
    public static final StreamCodec<ByteBuf, VitalsPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.FLOAT, VitalsPayload::chakra,
        ByteBufCodecs.FLOAT, VitalsPayload::stamina,
        ByteBufCodecs.VAR_INT, VitalsPayload::chakraDelay,
        ByteBufCodecs.VAR_INT, VitalsPayload::staminaDelay,
        VitalsPayload::new);

    @Override
    public Type<VitalsPayload> type() {
        return TYPE;
    }
}
