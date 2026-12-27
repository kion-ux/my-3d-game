package dev.kiso.ninkai.combat.net;

import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 地面からせり上がる／沈むブロックの見た目。本物のブロックはせり上がり切った時に置かれる。
 * 列は (底の位置, 遅れ, 下から順のブロック) で表す。
 */
public record RisePayload(boolean sink, int riseTicks, List<Column> columns) implements CustomPacketPayload {
    public RisePayload {
        columns = List.copyOf(columns); // 通信の側で後から書き出すので、写しを持つ
    }

    public record Column(BlockPos base, int delay, BlockState[] states) {}

    public record Cell(BlockPos pos, BlockState state) {}

    public static final Type<RisePayload> TYPE = new Type<>(NkId.of("combat/rise"));
    public static final StreamCodec<FriendlyByteBuf, RisePayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeBoolean(p.sink);
        b.writeVarInt(p.riseTicks);
        b.writeVarInt(p.columns.size());
        for (Column c : p.columns) {
            b.writeBlockPos(c.base);
            b.writeVarInt(c.delay);
            b.writeVarInt(c.states.length);
            for (BlockState s : c.states) b.writeVarInt(Block.getId(s));
        }
    }, b -> {
        boolean sink = b.readBoolean();
        int rise = b.readVarInt(), n = Math.min(4096, b.readVarInt());
        List<Column> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            BlockPos base = b.readBlockPos();
            int delay = b.readVarInt();
            BlockState[] s = new BlockState[Math.min(128, b.readVarInt())];
            for (int k = 0; k < s.length; k++) s[k] = Block.stateById(b.readVarInt());
            list.add(new Column(base, delay, s));
        }
        return new RisePayload(sink, rise, list);
    });

    public static void rise(ServerLevel level, List<Column> columns, int riseTicks) {
        if (!columns.isEmpty()) send(level, columns.get(0).base, new RisePayload(false, riseTicks, columns));
    }

    /** 消えたブロックを縦の列にまとめ、地面へ沈ませる */
    public static void sink(ServerLevel level, List<Cell> cells) {
        cells.sort(java.util.Comparator.<Cell>comparingInt(c -> c.pos.getX()).thenComparingInt(c -> c.pos.getZ()).thenComparingInt(c -> c.pos.getY()));
        List<Column> out = new ArrayList<>();
        int i = 0;
        while (i < cells.size()) {
            int j = i + 1;
            while (j < cells.size() && cells.get(j).pos.equals(cells.get(j - 1).pos.above())) j++;
            BlockState[] s = new BlockState[j - i];
            for (int k = i; k < j; k++) s[k - i] = cells.get(k).state;
            out.add(new Column(cells.get(i).pos, level.random.nextInt(4), s));
            i = j;
        }
        if (!out.isEmpty()) send(level, out.get(0).base, new RisePayload(true, 12, out));
    }

    private static void send(ServerLevel level, BlockPos at, RisePayload p) {
        PacketDistributor.sendToPlayersNear(level, null, at.getX(), at.getY(), at.getZ(), 96, p);
    }

    @Override
    public Type<RisePayload> type() {
        return TYPE;
    }
}
