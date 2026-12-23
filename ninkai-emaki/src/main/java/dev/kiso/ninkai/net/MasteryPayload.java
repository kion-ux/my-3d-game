package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MasteryPayload(ResourceLocation jutsu, int mastery) implements CustomPacketPayload {
    public static final Type<MasteryPayload> TYPE = new Type<>(NkId.of("mastery"));
    public static final StreamCodec<ByteBuf, MasteryPayload> STREAM_CODEC = StreamCodec.composite(
        ResourceLocation.STREAM_CODEC, MasteryPayload::jutsu,
        ByteBufCodecs.VAR_INT, MasteryPayload::mastery,
        MasteryPayload::new);

    @Override
    public Type<MasteryPayload> type() {
        return TYPE;
    }
}
