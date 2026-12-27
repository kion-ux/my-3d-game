package dev.kiso.ninkai.net;

import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** {@link NinjaStatus} の全体。 */
public record StatusPayload(int entityId, boolean ninjaMode, MoveState move, List<ResourceLocation> toggles, @Nullable ResourceLocation mode,
                            int modeSlot, int modeAmmo, @Nullable ResourceLocation back, int backInk, List<ResourceLocation> carry, int cloak) implements CustomPacketPayload {
    public StatusPayload {
        carry = List.copyOf(carry); // 通信の側で後から書き出すので、写しを持つ
    }

    public static final Type<StatusPayload> TYPE = new Type<>(NkId.of("status"));
    public static final StreamCodec<FriendlyByteBuf, StatusPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.entityId);
        b.writeBoolean(p.ninjaMode);
        b.writeEnum(p.move);
        b.writeCollection(p.toggles, FriendlyByteBuf::writeResourceLocation);
        b.writeNullable(p.mode, (o, v) -> o.writeResourceLocation(v));
        b.writeVarInt(p.modeSlot);
        b.writeVarInt(p.modeAmmo);
        b.writeNullable(p.back, (o, v) -> o.writeResourceLocation(v));
        b.writeVarInt(p.backInk);
        b.writeCollection(p.carry, FriendlyByteBuf::writeResourceLocation);
        b.writeVarInt(p.cloak);
    }, b -> new StatusPayload(b.readVarInt(), b.readBoolean(), b.readEnum(MoveState.class), b.readList(FriendlyByteBuf::readResourceLocation),
        b.readNullable(o -> o.readResourceLocation()), b.readVarInt(), b.readVarInt(),
        b.readNullable(o -> o.readResourceLocation()), b.readVarInt(), b.readList(FriendlyByteBuf::readResourceLocation), b.readVarInt()));

    public static StatusPayload of(Entity e) {
        NinjaStatus s = NinjaStatus.of(e);
        return new StatusPayload(e.getId(), s.ninjaMode, s.move, List.copyOf(s.toggles), s.mode, s.modeSlot, s.modeAmmo, s.back, s.backInk, s.carry, s.cloak);
    }

    @Override
    public Type<StatusPayload> type() {
        return TYPE;
    }
}
