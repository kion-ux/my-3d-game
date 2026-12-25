package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** 決め手の始まり。道筋は両サイドが同じ元（場所・向き・一組）から作るので、これ一つで足りる。pair が空なら中止 */
public record KimetePayload(int who, int foe, String pair, Vec3 origin, float yaw, Vec3 start) implements CustomPacketPayload {
    public static final Type<KimetePayload> TYPE = new Type<>(NkId.of("combat/kimete"));
    public static final StreamCodec<RegistryFriendlyByteBuf, KimetePayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.who);
        b.writeVarInt(p.foe);
        b.writeUtf(p.pair, 24);
        b.writeVec3(p.origin);
        b.writeFloat(p.yaw);
        b.writeVec3(p.start);
    }, b -> new KimetePayload(b.readVarInt(), b.readVarInt(), b.readUtf(24), b.readVec3(), b.readFloat(), b.readVec3()));

    @Override
    public Type<KimetePayload> type() {
        return TYPE;
    }
}
