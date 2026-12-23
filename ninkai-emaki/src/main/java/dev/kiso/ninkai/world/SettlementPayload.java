package dev.kiso.ninkai.world;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 今いる集落をクライアントへ知らせる。id が空なら「外に出た」 */
public record SettlementPayload(String id, String kind, String nameKey, String village, BlockPos centre, int radius) implements CustomPacketPayload {
    public static final Type<SettlementPayload> TYPE = new Type<>(NkId.of("settlement"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SettlementPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, SettlementPayload::id, ByteBufCodecs.STRING_UTF8, SettlementPayload::kind, ByteBufCodecs.STRING_UTF8, SettlementPayload::nameKey,
        ByteBufCodecs.STRING_UTF8, SettlementPayload::village, BlockPos.STREAM_CODEC, SettlementPayload::centre, ByteBufCodecs.VAR_INT, SettlementPayload::radius, SettlementPayload::new);
    public static final SettlementPayload NONE = new SettlementPayload("", "", "", "", BlockPos.ZERO, 0);

    static SettlementPayload of(SettlementRecord r) {
        return new SettlementPayload(r.type().toString(), r.kind(), r.nameKey(), r.village(), r.centre(), r.radius());
    }

    public boolean present() { return !id.isEmpty(); }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
