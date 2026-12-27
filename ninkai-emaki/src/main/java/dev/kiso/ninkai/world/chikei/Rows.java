package dev.kiso.ninkai.world.chikei;

import static dev.kiso.ninkai.world.chikei.Nami.unit;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** 大杉の並木の置き場: 川と山すそに沿って、14〜26ブロックおきに並べる。糸で渡って行ける道になる。 */
final class Rows {
    /** 1本の置き場 */
    record Tree(int x, int z, int high, boolean sacred) {}

    private static final int CELL = 340;
    private static final Tree[] NONE = {};
    private final Land land;
    private final ConcurrentHashMap<Long, Tree[]> cells = new ConcurrentHashMap<>();

    Rows(Land land) {
        this.land = land;
    }

    /** このチャンクに根を下ろす大杉 */
    List<Tree> in(int cx, int cz) {
        List<Tree> out = List.of();
        int x = cx << 4, z = cz << 4;
        for (int j = Math.floorDiv(z - 300, CELL); j <= Math.floorDiv(z + 316, CELL); j++) {
            for (int i = Math.floorDiv(x - 300, CELL); i <= Math.floorDiv(x + 316, CELL); i++) {
                for (Tree t : cell(i, j)) {
                    if (t.x >> 4 != cx || t.z >> 4 != cz) continue;
                    if (out.isEmpty()) out = new ArrayList<>(2);
                    out.add(t);
                }
            }
        }
        return out;
    }

    /** r ブロックより近くに大杉が立つか */
    boolean near(int x, int z, int r) {
        for (int j = Math.floorDiv(z - 316, CELL); j <= Math.floorDiv(z + 316, CELL); j++) {
            for (int i = Math.floorDiv(x - 316, CELL); i <= Math.floorDiv(x + 316, CELL); i++) {
                for (Tree t : cell(i, j)) if ((t.x - x) * (t.x - x) + (t.z - z) * (t.z - z) < r * r) return true;
            }
        }
        return false;
    }

    private Tree[] cell(int i, int j) {
        long key = (long) i << 32 | j & 0xFFFFFFFFL;
        Tree[] a = cells.get(key);
        if (a == null) {
            if (cells.size() > 4096) cells.clear();
            cells.put(key, a = make(i, j));
        }
        return a;
    }

    private Land.Knot at(double x, double z) {
        return land.knot((int) Math.floor(x) >> 2, (int) Math.floor(z) >> 2);
    }

    private Tree[] make(int ci, int cj) {
        int s = land.seed + 2500;
        // 山のきわの川ぞいを一番に、次に山すその斜面を選ぶ
        double bx = 0, bz = 0, best = 0.5;
        boolean river = false;
        for (int t = 0; t < 12; t++) {
            double x = (ci + unit(s + t * 2, ci, cj)) * CELL, z = (cj + unit(s + 1 + t * 2, ci, cj)) * CELL;
            Land.Knot k = at(x, z);
            if (k.c < -0.08 || k.base < 63) continue;
            double g = Math.abs(k.g);
            double a = g < 90 ? 0.75 - g / 400 + (k.m > 0 && k.m < 0.9 ? 0.7 : 0) : k.m > 0.02 && k.m < 0.8 ? 0.65 : 0;
            if (a > best) {
                best = a;
                bx = x;
                bz = z;
                river = g < 90;
            }
        }
        if (best <= 0.5 || best < 0.9 && unit(s + 60, ci, cj) > 0.45) return NONE;
        if (at(bx, bz).m <= 0 && best < 0.9) return grove(s, ci, cj, bx, bz); // 山から離れた平地
        int want = 7 + (int) (unit(s + 61, ci, cj) * 5);
        double x = bx, z = bz, dir = unit(s + 62, ci, cj) < 0.5 ? 1 : -1, off = 0;
        if (river) {
            Land.Knot k = at(x, z);
            off = (k.g >= 0 ? 1 : -1) * (29 + 8 * unit(s + 63, ci, cj));
            double pull = clampAbs(k.g - off, 60);
            x -= k.nx * pull;
            z -= k.nz * pull;
        }
        List<Tree> out = new ArrayList<>();
        double px = 0, pz = 0;
        for (int t = 0; t < want; t++) {
            Land.Knot k = at(x, z);
            if (river) { // 川筋からの隔たりを保つ
                double pull = clampAbs(k.g - off, 12);
                x -= k.nx * pull;
                z -= k.nz * pull;
                k = at(x, z);
            }
            double jx = x + (unit(s + 100 + t, ci, cj) - 0.5) * 7, jz = z + (unit(s + 130 + t, ci, cj) - 0.5) * 7;
            Land.Knot q = at(jx, jz);
            if (q.base > 63 && q.high < 135 && Math.abs(q.g) > 17 && (q.m < 0.5 || Math.abs(q.g) > 26 || q.lift > 2)) {
                out.add(new Tree((int) Math.floor(jx), (int) Math.floor(jz), 24 + (int) (15 * unit(s + 160 + t, ci, cj)), unit(s + 190 + t, ci, cj) < 0.03));
            }
            // 次の1本へ: 川なら流れに沿い、斜面なら等高線に沿う
            double tx, tz;
            if (river) {
                tx = -k.nz * dir;
                tz = k.nx * dir;
            } else {
                double gx = at(x + 12, z).high - at(x - 12, z).high, gz = at(x, z + 12).high - at(x, z - 12).high, gl = Math.hypot(gx, gz);
                tx = gl < 0.5 ? px : -gz / gl * dir;
                tz = gl < 0.5 ? pz : gx / gl * dir;
            }
            if (t > 0 && tx * px + tz * pz < 0) { // 折り返さない
                tx = px;
                tz = pz;
            }
            if (tx == 0 && tz == 0) break;
            px = tx;
            pz = tz;
            double step = 16 + 8 * unit(s + 220 + t, ci, cj);
            x += tx * step;
            z += tz * step;
        }
        return out.size() < 3 ? NONE : out.toArray(NONE);
    }

    /** 平地では、しめ縄の御神木を囲む小さな杜にする（1本だけの大杉は場違いに見えるため） */
    private Tree[] grove(int s, int ci, int cj, double x, double z) {
        List<Tree> out = new ArrayList<>();
        int n = 7 + (int) (unit(s + 61, ci, cj) * 5);
        double turn = unit(s + 62, ci, cj) * Math.PI * 2;
        for (int t = 0; t <= n; t++) {
            // 御神木のまわりは少し空け、外へ行くほど低い木がまばらに立つ
            double a = turn + t * 2.399963, r = t == 0 ? 0 : 9.5 + 3.2 * Math.sqrt(t) + 4 * unit(s + 100 + t, ci, cj);
            double tx = x + Math.cos(a) * r, tz = z + Math.sin(a) * r;
            Land.Knot k = at(tx, tz);
            if (k.base <= 63.5 || Math.abs(k.g) < 15 || k.m > 0) {
                if (t == 0) return NONE;
                continue;
            }
            int high = t == 0 ? 33 + (int) (6 * unit(s + 160, ci, cj)) : 27 - (int) (r * 0.35) + (int) (7 * unit(s + 160 + t, ci, cj));
            out.add(new Tree((int) Math.floor(tx), (int) Math.floor(tz), high, t == 0));
        }
        return out.size() < 5 ? NONE : out.toArray(NONE);
    }

    private static double clampAbs(double v, double m) {
        return Nami.clamp(v, -m, m);
    }
}
