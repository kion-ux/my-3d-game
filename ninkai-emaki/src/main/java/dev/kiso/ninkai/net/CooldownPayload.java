package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** クールダウンの開始。時刻でなく長さを送り、時計のずれに左右されないようにする。0 なら解除 */
public record CooldownPayload(ResourceLocation jutsu, int ticks) implements CustomPacketPayload {
    public static final Type<CooldownPayload> TYPE = new Type<>(NkId.of("cooldown"));
    public static final StreamCodec<ByteBuf, CooldownPayload> STREAM_CODEC = StreamCodec.composite(
        ResourceLocation.STREAM_CODEC, CooldownPayload::jutsu,
        ByteBufCodecs.VAR_INT, CooldownPayload::ticks,
        CooldownPayload::new);

    @Override
    public Type<CooldownPayload> type() {
        return TYPE;
    }
}
