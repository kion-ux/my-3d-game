package dev.kiso.ninkai.client.anim.body;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 足の下の地面の高さを調べる */
final class Ground {
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();
    static final float NONE = Float.NaN;

    private Ground() {}

    /** (x,z) の真下で、base+up から base-down までの一番高い床。base からの差(ブロック)。無ければ {@link #NONE} */
    static float height(Level level, double x, double z, double base, double up, double down) {
        int top = Mth.floor(base + up), low = Mth.floor(base - down - 0.5);
        double fx = x - Math.floor(x), fz = z - Math.floor(z);
        for (int y = top; y >= low; y--) {
            BlockState s = level.getBlockState(AT.set(Mth.floor(x), y, Mth.floor(z)));
            if (s.isAir()) continue;
            VoxelShape shape = s.getCollisionShape(level, AT);
            if (shape.isEmpty()) continue;
            double h = Double.NEGATIVE_INFINITY;
            if (s.isCollisionShapeFullBlock(level, AT)) h = 1;
            else for (AABB b : shape.toAabbs()) if (fx >= b.minX && fx <= b.maxX && fz >= b.minZ && fz <= b.maxZ && y + b.maxY <= base + up + 1.0e-4) h = Math.max(h, b.maxY);
            double d = y + h - base;
            if (d <= up + 1.0e-4 && d >= -down - 1.0e-4) return (float) d;
            if (d < -down) return NONE;
        }
        return NONE;
    }
}
