package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** C→S: 術を始める。serial はクライアントが予測で振った番号で、サーバーの返事と突き合わせる */
public record CastStartPayload(ResourceLocation jutsu, int serial) implements CustomPacketPayload {
    public static final Type<CastStartPayload> TYPE = new Type<>(NkId.of("cast_start"));
    public static final StreamCodec<ByteBuf, CastStartPayload> STREAM_CODEC = StreamCodec.composite(
        ResourceLocation.STREAM_CODEC, CastStartPayload::jutsu,
        ByteBufCodecs.VAR_INT, CastStartPayload::serial,
        CastStartPayload::new);

    @Override
    public Type<CastStartPayload> type() {
        return TYPE;
    }
}
