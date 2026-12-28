package dev.kiso.ninkai.combat.net;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 近接の操作（クライアント → サーバー）。攻撃の内容はすべてサーバーが決めるので、送るのはボタンだけ */
public record CombatInputPayload(byte action) implements CustomPacketPayload {
    public static final byte ATTACK = 0, ATTACK_SNEAK = 1, GUARD_ON = 2, GUARD_OFF = 3,
        /** 凍結・拘束中のもがき */
        STRUGGLE = 4,
        /** 攻撃の長押しが始まった / 終わった */
        HOLD_ON = 5, HOLD_OFF = 6,
        /** 構えを替える。上の2ビットに Kamae の番号 */
        KAMAE = 7;
    /** 下位4ビット=操作。攻撃では、その上の2ビットに移動入力（MeleeDir の番号）を入れる */
    public static final int ACTION = 15, DIR_SHIFT = 4;
    public static final Type<CombatInputPayload> TYPE = new Type<>(NkId.of("combat/input"));
    public static final StreamCodec<ByteBuf, CombatInputPayload> STREAM_CODEC =
        StreamCodec.composite(ByteBufCodecs.BYTE, CombatInputPayload::action, CombatInputPayload::new);

    @Override
    public Type<CombatInputPayload> type() {
        return TYPE;
    }
}
