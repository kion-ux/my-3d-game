package dev.kiso.ninkai.world.chikei;

import static dev.kiso.ninkai.world.chikei.Nami.unit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** 岩峰の群れと岩門の置き場。大きな升目ごとに、骨だけを見て決める。 */
final class Rocks {
    private static final int GROUP = 1000, GATE = 300;
    private static final Rock[] NONE = {};
    private final Land land;
    private final ConcurrentHashMap<Long, Rock[]> groups = new ConcurrentHashMap<>(), gates = new ConcurrentHashMap<>();

    Rocks(Land land) {
        this.land = land;
    }

    /** 中心から r ブロック以内（四角）に掛かる岩 */
    Rock[] near(int x, int z, int r) {
        List<Rock> out = null;
        out = collect(out, groups, GROUP, 170, x, z, r, false);
        out = collect(out, gates, GATE, 60, x, z, r, true);
        return out == null ? NONE : out.toArray(NONE);
    }

    private List<Rock> collect(List<Rock> out, ConcurrentHashMap<Long, Rock[]> map, int cell, int spill, int x, int z, int r, boolean gate) {
        int s = spill + r;
        for (int j = Math.floorDiv(z - s, cell); j <= Math.floorDiv(z + s, cell); j++) {
            for (int i = Math.floorDiv(x - s, cell); i <= Math.floorDiv(x + s, cell); i++) {
                long key = (long) i << 32 | j & 0xFFFFFFFFL;
                Rock[] a = map.get(key);
                if (a == null) {
                    if (map.size() > 4096) map.clear();
                    map.put(key, a = gate ? gate(i, j) : group(i, j));
                }
                for (Rock k : a) {
                    if (Math.abs(k.x - x) > k.reach + r || Math.abs(k.z - z) > k.reach + r) continue;
                    if (out == null) out = new ArrayList<>(4);
                    out.add(k);
                }
            }
        }
        return out;
    }

    private Rock[] group(int ci, int cj) {
        int s = land.seed + 500, n = 0;
        if (unit(s, ci, cj) > 0.82) return NONE;
        // 平地と山のきわ、川のそばを好む
        double bx = 0, bz = 0, best = 0.35;
        for (int t = 0; t < 14; t++) {
            double x = (ci + unit(s + 1 + t * 2, ci, cj)) * GROUP, z = (cj + unit(s + 2 + t * 2, ci, cj)) * GROUP;
            Land.Knot k = land.knot((int) Math.floor(x) >> 2, (int) Math.floor(z) >> 2);
            if (k.c < -0.05 || k.base < 63.5 || k.high > 108) continue;
            double g = Math.abs(k.g), score = 1 - Math.abs(k.m - 0.45) * 1.1 + (g > 34 && g < 95 ? 0.45 : g < 26 ? -0.6 : 0);
            if (score > best) {
                best = score;
                bx = x;
                bz = z;
            }
        }
        if (best <= 0.35) return NONE;
        int want = 5 + (int) (unit(s + 40, ci, cj) * 7);
        List<Rock> out = new ArrayList<>();
        double turn = unit(s + 41, ci, cj) * 6.28;
        double[] px = new double[want], pz = new double[want], ph = new double[want];
        for (int t = 0; t < 90 && n < want; t++) {
            double a = turn + (unit(s + 100 + t, ci, cj) - 0.5) * 4.6, d = 21 + 12 * unit(s + 200 + t, ci, cj);
            int from = n == 0 ? 0 : (int) (unit(s + 300 + t, ci, cj) * n);
            double x = n == 0 ? bx : px[from] + Math.cos(a) * d, z = n == 0 ? bz : pz[from] + Math.sin(a) * d;
            double h = 34 + 41 * unit(s + 400 + t, ci, cj);
            Land.Knot k = land.knot((int) Math.floor(x) >> 2, (int) Math.floor(z) >> 2);
            if (Math.abs(k.g) < 24 || k.base < 62.5) continue;
            boolean ok = true;
            for (int i = 0; i < n && ok; i++) {
                double e = Math.hypot(px[i] - x, pz[i] - z);
                ok = e > 20 && (e > 36 || Math.abs(ph[i] - h) > 7);
            }
            if (!ok) continue;
            px[n] = x;
            pz[n] = z;
            ph[n++] = h;
            double r = 5.4 + 4.6 * unit(s + 500 + t, ci, cj) * (0.55 + h / 160), la = unit(s + 600 + t, ci, cj) * 6.28, l = 3.5 * unit(s + 700 + t, ci, cj);
            out.add(new Rock(x, z, k.high, h, r, Math.cos(la) * l, Math.sin(la) * l));
        }
        return n < 4 ? NONE : out.toArray(NONE);
    }

    private Rock[] gate(int ci, int cj) {
        int s = land.seed + 1500;
        for (int t = 0; t < 8; t++) {
            double x = (ci + unit(s + t * 2, ci, cj)) * GATE, z = (cj + unit(s + 1 + t * 2, ci, cj)) * GATE;
            Land.Knot k = null;
            // 川筋へ寄せていく
            for (int q = 0; q < 5; q++) {
                k = land.knot((int) Math.floor(x) >> 2, (int) Math.floor(z) >> 2);
                if (Math.abs(k.g) > 150) break;
                x -= k.nx * k.g * 0.9;
                z -= k.nz * k.g * 0.9;
            }
            if (k == null || Math.abs(k.g) > 3 || k.m < 0.9 || Math.floorDiv((int) Math.floor(x), GATE) != ci || Math.floorDiv((int) Math.floor(z), GATE) != cj) continue;
            double rim = Math.min(land.knot((int) Math.floor(x + k.nx * 24) >> 2, (int) Math.floor(z + k.nz * 24) >> 2).high,
                land.knot((int) Math.floor(x - k.nx * 24) >> 2, (int) Math.floor(z - k.nz * 24) >> 2).high) - Land.SEA;
            if (rim < 32) continue;
            double top = Land.SEA + Math.min(rim - 3, 27 + 14 * unit(s + 30, ci, cj));
            return new Rock[] {new Rock(x, z, top, 25, k.nx, k.nz, 4.2 + 2.2 * unit(s + 31, ci, cj), true)};
        }
        return NONE;
    }
}
