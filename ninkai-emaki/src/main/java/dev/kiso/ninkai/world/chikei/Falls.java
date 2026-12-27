package dev.kiso.ninkai.world.chikei;

import static dev.kiso.ninkai.world.chikei.Nami.unit;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** 滝の置き場: 谷の片側の縁 */
final class Falls {
    /** dx,dz は谷から離れる向き */
    record Fall(double x, double z, double dx, double dz, int wide) {}

    private static final int CELL = 150;
    private static final Fall NONE = new Fall(0, 0, 0, 0, 0);
    private final Land land;
    private final ConcurrentHashMap<Long, Fall> cells = new ConcurrentHashMap<>();

    Falls(Land land) {
        this.land = land;
    }

    List<Fall> in(int cx, int cz) {
        int i = Math.floorDiv(cx << 4, CELL), j = Math.floorDiv(cz << 4, CELL), a = Math.floorDiv((cx << 4) + 15, CELL), b = Math.floorDiv((cz << 4) + 15, CELL);
        List<Fall> out = List.of();
        for (int v = j; v <= b; v++) {
            for (int u = i; u <= a; u++) {
                long key = (long) u << 32 | v & 0xFFFFFFFFL;
                Fall f = cells.get(key);
                if (f == null) {
                    if (cells.size() > 4096) cells.clear();
                    cells.put(key, f = make(u, v));
                }
                if (f != NONE && (int) Math.floor(f.x) >> 4 == cx && (int) Math.floor(f.z) >> 4 == cz) out = List.of(f);
            }
        }
        return out;
    }

    private Fall make(int ci, int cj) {
        int s = land.seed + 3500;
        if (unit(s, ci, cj) > 0.6) return NONE;
        for (int t = 0; t < 6; t++) {
            double x = (ci + unit(s + 1 + t * 2, ci, cj)) * CELL, z = (cj + unit(s + 2 + t * 2, ci, cj)) * CELL;
            Land.Knot k = null;
            double side = unit(s + 30, ci, cj) < 0.5 ? 1 : -1;
            for (int q = 0; q < 5; q++) {
                k = land.knot((int) Math.floor(x) >> 2, (int) Math.floor(z) >> 2);
                if (Math.abs(k.g) > 120) break;
                double pull = k.g - side * 27;
                x -= k.nx * pull * 0.9;
                z -= k.nz * pull * 0.9;
            }
            if (k.m < 0.95 || k.lift > 1 || Math.abs(k.g - side * 27) > 4 || k.high < 92) continue;
            if (Math.floorDiv((int) Math.floor(x), CELL) != ci || Math.floorDiv((int) Math.floor(z), CELL) != cj) continue;
            return new Fall(x, z, k.nx * side, k.nz * side, 2 + (int) (unit(s + 31, ci, cj) * 2));
        }
        return NONE;
    }
}
