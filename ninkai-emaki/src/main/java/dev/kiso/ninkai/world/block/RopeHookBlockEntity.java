package dev.kiso.ninkai.world.block;

import dev.kiso.ninkai.world.WorldInit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 綱の片端。つながる先は自分からの差分で持つ(構造物として写しても壊れない) */
public class RopeHookBlockEntity extends BlockEntity {
    private final List<BlockPos> links = new ArrayList<>();

    public RopeHookBlockEntity(BlockPos p, BlockState s) { super(WorldInit.ROPE_HOOK_BE.get(), p, s); }

    /** 相手の座標(世界座標)。同じ相手ならほどく */
    public void link(BlockPos to) {
        BlockPos d = to.subtract(worldPosition);
        if (!links.remove(d) && links.size() < 6) {
            links.add(d);
        }
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public List<BlockPos> links() { return links; }

    /** 綱の上の点。t は 0..1。長いほどたるむ */
    public static Vec3 point(Vec3 a, Vec3 b, double t) {
        double sag = Math.min(2.2, 0.35 + a.distanceTo(b) * 0.075);
        return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t - sag * 4 * t * (1 - t), a.z + (b.z - a.z) * t);
    }

    /** 下げる提灯の数 */
    public static int lamps(BlockPos a, BlockPos b) { return Math.max(1, (int) Math.round(Math.sqrt(a.distSqr(b)) / 1.7)); }

    public AABB bounds() {
        AABB box = new AABB(worldPosition);
        for (BlockPos d : links) {
            box = box.minmax(new AABB(worldPosition.offset(d)));
        }
        return box.inflate(1, 3, 1);
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putLongArray("links", links.stream().mapToLong(BlockPos::asLong).toArray());
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        links.clear();
        for (long l : t.getLongArray("links")) {
            links.add(BlockPos.of(l));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveCustomOnly(r); }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
