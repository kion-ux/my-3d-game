package dev.kiso.ninkai.client.fx;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 中心のまわりの地面の高さを一度だけ測って覚えておく。地面をなめる輪や塵が段差に沿うために使う。 */
public final class FxGround {
    private final int x0, z0, n;
    private final float[] y;
    private final double base;

    private FxGround(int x0, int z0, int n, float[] y, double base) {
        this.x0 = x0;
        this.z0 = z0;
        this.n = n;
        this.y = y;
        this.base = base;
    }

    public static FxGround around(Level level, Vec3 c, float radius) {
        int r = Mth.clamp(Mth.ceil(radius) + 1, 1, 24), n = r * 2 + 1;
        FxGround g = new FxGround(Mth.floor(c.x) - r, Mth.floor(c.z) - r, n, new float[n * n], c.y);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) g.y[j * n + i] = (float) (top(level, p, g.x0 + i, c.y, g.z0 + j) - c.y);
        }
        return g;
    }

    /** 上3・下5ブロックの範囲で、原点に近い床を探す。無ければ原点の高さ */
    private static double top(Level level, BlockPos.MutableBlockPos p, int x, double y, int z) {
        int start = Mth.floor(y + 0.1);
        for (int dy = 2; dy >= -5; dy--) {
            VoxelShape s = level.getBlockState(p.set(x, start + dy, z)).getCollisionShape(level, p);
            if (s.isEmpty()) {
                if (!level.getFluidState(p).isEmpty() && level.getFluidState(p.above()).isEmpty()) return start + dy + 0.9;
                continue;
            }
            double t = start + dy + s.max(net.minecraft.core.Direction.Axis.Y);
            if (level.getBlockState(p.move(0, 1, 0)).getCollisionShape(level, p).isEmpty()) return t;
        }
        return y;
    }

    /** なめらかに補間した高さ（ワールドY） */
    public double height(double x, double z) {
        double fx = Mth.clamp(x - x0 - 0.5, 0, n - 1.001), fz = Mth.clamp(z - z0 - 0.5, 0, n - 1.001);
        int i = (int) fx, j = (int) fz;
        double tx = fx - i, tz = fz - j;
        double a = Mth.lerp(tx, y[j * n + i], y[j * n + i + 1]), b = Mth.lerp(tx, y[(j + 1) * n + i], y[(j + 1) * n + i + 1]);
        return base + Mth.lerp(tz, a, b);
    }
}
