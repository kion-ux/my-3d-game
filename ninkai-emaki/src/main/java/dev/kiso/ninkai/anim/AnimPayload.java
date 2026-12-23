package dev.kiso.ninkai.anim;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AnimPayload(int entityId, ResourceLocation anim, float speed, boolean stop) implements CustomPacketPayload {
    public static final Type<AnimPayload> TYPE = new Type<>(NkId.of("anim"));
    public static final StreamCodec<ByteBuf, AnimPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, AnimPayload::entityId,
        ResourceLocation.STREAM_CODEC, AnimPayload::anim,
        ByteBufCodecs.FLOAT, AnimPayload::speed,
        ByteBufCodecs.BOOL, AnimPayload::stop,
        AnimPayload::new);

    @Override
    public Type<AnimPayload> type() {
        return TYPE;
    }
}
