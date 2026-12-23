package dev.kiso.ninkai.fx;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** エフェクト発火パケット。フィールドの意味は {@link Fx} を参照。 */
public record FxPayload(ResourceLocation id, Vec3 pos, Vec3 dir, Vec3 target, float scale, int color,
                        int entityId, int targetId, int seed, float[] params) implements CustomPacketPayload {
    public static final Type<FxPayload> TYPE = new Type<>(NkId.of("fx"));
    public static final StreamCodec<FriendlyByteBuf, FxPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeResourceLocation(p.id);
        b.writeVec3(p.pos);
        b.writeVec3(p.dir);
        b.writeVec3(p.target);
        b.writeFloat(p.scale);
        b.writeInt(p.color);
        b.writeVarInt(p.entityId + 1);
        b.writeVarInt(p.targetId + 1);
        b.writeInt(p.seed);
        b.writeVarInt(p.params.length);
        for (float f : p.params) b.writeFloat(f);
    }, b -> {
        ResourceLocation id = b.readResourceLocation();
        Vec3 pos = b.readVec3(), dir = b.readVec3(), target = b.readVec3();
        float scale = b.readFloat();
        int color = b.readInt(), entityId = b.readVarInt() - 1, targetId = b.readVarInt() - 1, seed = b.readInt();
        float[] params = new float[Math.min(64, b.readVarInt())];
        for (int i = 0; i < params.length; i++) params[i] = b.readFloat();
        return new FxPayload(id, pos, dir, target, scale, color, entityId, targetId, seed, params);
    });

    @Override
    public Type<FxPayload> type() {
        return TYPE;
    }
}
