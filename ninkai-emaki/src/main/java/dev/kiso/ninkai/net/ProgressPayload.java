package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** レベル・経験値・修練点・所持金 */
public record ProgressPayload(int level, int exp, int points, int mon) implements CustomPacketPayload {
    public static final Type<ProgressPayload> TYPE = new Type<>(NkId.of("progress"));
    public static final StreamCodec<ByteBuf, ProgressPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ProgressPayload::level,
        ByteBufCodecs.VAR_INT, ProgressPayload::exp,
        ByteBufCodecs.VAR_INT, ProgressPayload::points,
        ByteBufCodecs.VAR_INT, ProgressPayload::mon,
        ProgressPayload::new);

    @Override
    public Type<ProgressPayload> type() {
        return TYPE;
    }
}
