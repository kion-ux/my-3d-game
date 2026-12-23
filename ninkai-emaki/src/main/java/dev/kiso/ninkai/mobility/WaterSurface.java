package dev.kiso.ninkai.mobility;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/** 水面の高さ。流れ・水浸し・海藻や水没ブロックの水面にも立てる（溶岩は対象外）。 */
public final class WaterSurface {
    public static final double NONE = Double.NEGATIVE_INFINITY;
    /** 足裏を水面からわずかに浮かせる。これより低いとバニラが「水の中」と判定する */
    public static final double SKIN = 0.012;

    private WaterSurface() {}

    /** 体の足元の下、lo..hi の高さにある最も高い水面。無ければ {@link #NONE} */
    public static double find(Entity e, AABB box, double lo, double hi) {
        Level level = e.level();
        double best = NONE;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = Mth.floor(box.minX), x1 = Mth.floor(box.maxX), z0 = Mth.floor(box.minZ), z1 = Mth.floor(box.maxZ);
        for (int y = Mth.floor(hi); y >= Mth.floor(lo) - 1; y--) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    double s = at(level, pos.set(x, y, z));
                    if (s >= lo && s <= hi && s > best) best = s;
                }
            }
            if (best != NONE) return best;
        }
        return best;
    }

    /** そのブロックの水面の高さ。上も水、または水でなければ {@link #NONE} */
    private static double at(Level level, BlockPos.MutableBlockPos pos) {
        FluidState f = level.getFluidState(pos);
        if (!f.is(FluidTags.WATER)) return NONE;
        int y = pos.getY();
        boolean covered = level.getFluidState(pos.setY(y + 1)).is(FluidTags.WATER);
        pos.setY(y);
        return covered ? NONE : y + f.getHeight(level, pos);
    }

    /** 足が水面に乗っているか */
    public static boolean standing(Entity e, double tolerance) {
        return find(e, e.getBoundingBox(), e.getY() - tolerance, e.getY() + tolerance) != NONE;
    }
}
