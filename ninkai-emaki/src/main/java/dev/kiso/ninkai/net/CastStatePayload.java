package dev.kiso.ninkai.net;

import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 詠唱の段階が変わった時の1枚。受け取った側はここから自分でtickを数える。broken=攻撃などで崩れた */
public record CastStatePayload(int entityId, int serial, CastState.Phase phase, @Nullable ResourceLocation jutsu, List<HandSign> signs,
                               float ticksPerSign, boolean manual, int ticks, boolean broken) implements CustomPacketPayload {
    public static final Type<CastStatePayload> TYPE = new Type<>(NkId.of("cast_state"));
    public static final StreamCodec<FriendlyByteBuf, CastStatePayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.entityId);
        b.writeVarInt(p.serial);
        b.writeEnum(p.phase);
        b.writeNullable(p.jutsu, (o, v) -> o.writeResourceLocation(v));
        HandSign.LIST_STREAM_CODEC.encode(b, p.signs);
        b.writeFloat(p.ticksPerSign);
        b.writeBoolean(p.manual);
        b.writeVarInt(p.ticks);
        b.writeBoolean(p.broken);
    }, b -> new CastStatePayload(b.readVarInt(), b.readVarInt(), b.readEnum(CastState.Phase.class), b.readNullable(o -> o.readResourceLocation()),
        HandSign.LIST_STREAM_CODEC.decode(b), b.readFloat(), b.readBoolean(), b.readVarInt(), b.readBoolean()));

    public static CastStatePayload of(Entity e, boolean broken) {
        CastState s = CastState.of(e);
        return new CastStatePayload(e.getId(), s.serial, s.phase, s.jutsu == null ? null : s.jutsu.id(), s.signs, s.ticksPerSign, s.manual, s.ticks, broken);
    }

    @Override
    public Type<CastStatePayload> type() {
        return TYPE;
    }
}
