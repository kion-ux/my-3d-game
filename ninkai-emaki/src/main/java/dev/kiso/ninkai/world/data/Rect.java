package dev.kiso.ninkai.world.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.List;

/** 水平の矩形(両端を含む)。JSON では [x0, z0, x1, z1] */
public record Rect(int x0, int z0, int x1, int z1) {
    public static final Codec<Rect> CODEC = Codec.INT.listOf().comapFlatMap(
        l -> l.size() == 4 ? DataResult.success(new Rect(l.get(0), l.get(1), l.get(2), l.get(3))) : DataResult.error(() -> "[x0,z0,x1,z1] が必要: " + l),
        r -> List.of(r.x0, r.z0, r.x1, r.z1));

    public static Rect of(int ax, int az, int bx, int bz) {
        return new Rect(Math.min(ax, bx), Math.min(az, bz), Math.max(ax, bx), Math.max(az, bz));
    }

    public int width() { return x1 - x0 + 1; }

    public int depth() { return z1 - z0 + 1; }

    public int cx() { return Math.floorDiv(x0 + x1 + 1, 2); }

    public int cz() { return Math.floorDiv(z0 + z1 + 1, 2); }

    public Rect grow(int n) { return new Rect(x0 - n, z0 - n, x1 + n, z1 + n); }

    public Rect move(int dx, int dz) { return new Rect(x0 + dx, z0 + dz, x1 + dx, z1 + dz); }

    public boolean contains(int x, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1; }

    public boolean intersects(Rect o) { return x0 <= o.x1 && x1 >= o.x0 && z0 <= o.z1 && z1 >= o.z0; }

    public boolean inside(Rect o) { return x0 >= o.x0 && x1 <= o.x1 && z0 >= o.z0 && z1 <= o.z1; }
}
