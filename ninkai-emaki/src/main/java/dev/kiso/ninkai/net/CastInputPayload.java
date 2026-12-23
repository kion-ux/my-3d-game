package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import java.util.function.IntFunction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.ByIdMap;

/** C→S: 術以外の操作。arg の意味は {@link Action} ごとに違う */
public record CastInputPayload(Action action, int arg) implements CustomPacketPayload {
    public enum Action {
        /** 範囲外の値を受け取った時の行き先。何もしない */
        INVALID,
        /** 発動キーを離した */
        RELEASE,
        CANCEL,
        FOLLOW_UP,
        /** arg=1 オン / 0 オフ */
        NINJA_MODE,
        /** arg=番号 */
        MANUAL_BEGIN,
        /** arg=印(HandSign の番号) */
        MANUAL_SIGN,
        /** arg=1 発動 / 0 破棄 */
        MANUAL_END,
        /** arg=スロット */
        MODE_SLOT,
        /** arg=1 押した / 0 離した */
        MODE_PRIMARY,
        MODE_SECONDARY,
        MODE_SPECIAL,
        /** arg=能力値の番号 | 点数&lt;&lt;8 */
        ALLOCATE
    }

    private static final IntFunction<Action> BY_ID = ByIdMap.continuous(Action::ordinal, Action.values(), ByIdMap.OutOfBoundsStrategy.ZERO);
    public static final Type<CastInputPayload> TYPE = new Type<>(NkId.of("cast_input"));
    public static final StreamCodec<ByteBuf, CastInputPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.idMapper(BY_ID, Action::ordinal), CastInputPayload::action,
        ByteBufCodecs.VAR_INT, CastInputPayload::arg,
        CastInputPayload::new);

    @Override
    public Type<CastInputPayload> type() {
        return TYPE;
    }
}
