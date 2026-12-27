package dev.kiso.ninkai.combat.net;

import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 飛び散るブロック片。dir が 0 なら origin から外向きに、そうでなければその向きを中心に飛ぶ。
 * @param speed 初速（ブロック/tick）
 */
public record DebrisPayload(Vec3 origin, Vec3 dir, float speed, List<Piece> pieces) implements CustomPacketPayload {
    public DebrisPayload {
        pieces = List.copyOf(pieces); // 通信の側で後から書き出すので、写しを持つ
    }

    public record Piece(BlockPos pos, BlockState state) {}

    public static final Type<DebrisPayload> TYPE = new Type<>(NkId.of("combat/debris"));
    public static final StreamCodec<FriendlyByteBuf, DebrisPayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeVec3(p.origin);
        b.writeVec3(p.dir);
        b.writeFloat(p.speed);
        b.writeVarInt(p.pieces.size());
        for (Piece x : p.pieces) {
            b.writeBlockPos(x.pos);
            b.writeVarInt(Block.getId(x.state));
        }
    }, b -> {
        Vec3 o = b.readVec3(), d = b.readVec3();
        float s = b.readFloat();
        int n = Math.min(256, b.readVarInt());
        List<Piece> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(new Piece(b.readBlockPos(), Block.stateById(b.readVarInt())));
        return new DebrisPayload(o, d, s, list);
    });

    @Override
    public Type<DebrisPayload> type() {
        return TYPE;
    }
}
