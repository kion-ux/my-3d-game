package dev.kiso.ninkai.net;

import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 成長記録の全体（ログイン・復活・習得・能力値の変更時）。 */
public record NinjaSyncPayload(NinjaData data, int chakraDelay, int staminaDelay) implements CustomPacketPayload {
    public static final Type<NinjaSyncPayload> TYPE = new Type<>(NkId.of("ninja_sync"));
    public static final StreamCodec<FriendlyByteBuf, NinjaSyncPayload> STREAM_CODEC = StreamCodec.composite(
        NinjaData.STREAM_CODEC, NinjaSyncPayload::data,
        ByteBufCodecs.VAR_INT, NinjaSyncPayload::chakraDelay,
        ByteBufCodecs.VAR_INT, NinjaSyncPayload::staminaDelay,
        NinjaSyncPayload::new);

    /** 今の姿の写しを送る。書き出しは通信の側で後から行われるので、生きている記録は渡さない */
    public static NinjaSyncPayload of(NinjaData live, int chakraDelay, int staminaDelay) {
        NinjaData copy = new NinjaData();
        copy.copyFrom(live);
        return new NinjaSyncPayload(copy, chakraDelay, staminaDelay);
    }

    @Override
    public Type<NinjaSyncPayload> type() {
        return TYPE;
    }
}
