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
        STRUGGLE = 4;
    public static final Type<CombatInputPayload> TYPE = new Type<>(NkId.of("combat/input"));
    public static final StreamCodec<ByteBuf, CombatInputPayload> STREAM_CODEC =
        StreamCodec.composite(ByteBufCodecs.BYTE, CombatInputPayload::action, CombatInputPayload::new);

    @Override
    public Type<CombatInputPayload> type() {
        return TYPE;
    }
}
