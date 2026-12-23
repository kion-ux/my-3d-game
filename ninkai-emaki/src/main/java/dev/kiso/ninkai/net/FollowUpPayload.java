package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 追撃の受付を開いた（window=0 なら閉じた） */
public record FollowUpPayload(ResourceLocation jutsu, String langKey, int delay, int window) implements CustomPacketPayload {
    public static final Type<FollowUpPayload> TYPE = new Type<>(NkId.of("follow_up"));
    public static final StreamCodec<ByteBuf, FollowUpPayload> STREAM_CODEC = StreamCodec.composite(
        ResourceLocation.STREAM_CODEC, FollowUpPayload::jutsu,
        ByteBufCodecs.STRING_UTF8, FollowUpPayload::langKey,
        ByteBufCodecs.VAR_INT, FollowUpPayload::delay,
        ByteBufCodecs.VAR_INT, FollowUpPayload::window,
        FollowUpPayload::new);

    @Override
    public Type<FollowUpPayload> type() {
        return TYPE;
    }
}
