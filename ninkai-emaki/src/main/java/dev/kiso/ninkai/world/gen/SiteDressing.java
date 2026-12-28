package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.Rect;
import dev.kiso.ninkai.world.data.Settlement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** 町割りの後の仕上げ: 塀・外周の田畑・地形のなじませ・小物と木・柵・提灯の綱。 */
final class SiteDressing {
    static final int CELL = 8;
    private final SitePlan p;
    private final SiteGrid g;
    private final Settlement def;
    private final Random rnd;
    /** 戸口の前。物を置かない */
    private final boolean[] doorway;
    /** 塀の内側か(8ブロックの粗い格子) */
    private boolean[] inside;
    private int cn;
    /** 塀の敷いてあるマス(角で2本が重なってよい) */
    private final boolean[] walled;

    SiteDressing(SitePlan p) {
        this.p = p;
        this.g = p.grid;
        this.def = p.def;
        this.rnd = new Random(p.rand.nextLong());
        this.doorway = new boolean[g.occ.length];
        this.walled = new boolean[g.occ.length];
    }

    void finish() {
        enclose();
        def.perimeter().ifPresent(this::perimeter);
        outskirts();
        g.relax(def.terrain().blend());
        doorways();
        for (Settlement.Scatter s : def.scatter()) {
            scatter(s);
        }
        rails();
        def.ropes().ifPresent(this::ropes);
        for (int k = 0; k < g.occ.length; k++) {
            if (g.occ[k] == SiteGrid.FREE && (g.flag[k] & SiteGrid.NOVEG) != 0) {
                g.flag[k] |= SiteGrid.COVER;
            }
        }
    }

    // ------------------------------------------------------------------ 塀

    private boolean cell(int i, int j) { return i >= 0 && j >= 0 && i < cn && j < cn && inside[i * cn + j]; }

    /** 使っている場所を8ブロック単位で囲み、へこみと穴を埋める */
    private void enclose() {
        cn = g.n / CELL + 1;
        inside = new boolean[cn * cn];
        int m = def.perimeter().map(Settlement.Perimeter::margin).orElse(4);
        for (int i = 0; i < g.n; i++) {
            for (int j = 0; j < g.n; j++) {
                if (g.occ[i * g.n + j] != SiteGrid.FREE) {
                    for (int a = -1; a <= 1; a++) {
                        for (int b = -1; b <= 1; b++) {
                            int x = (i + a * m) / CELL, z = (j + b * m) / CELL;
                            if (i + a * m >= 0 && j + b * m >= 0 && x < cn && z < cn) {
                                inside[x * cn + z] = true;
                            }
                        }
                    }
                }
            }
        }
        if (def.perimeter().isPresent() && !p.streets.isEmpty()) {
            straighten(p.streets.getFirst().dir);
            return;
        }
        // 1マスのへこみを埋める
        for (int pass = 0; pass < 3; pass++) {
            boolean[] next = inside.clone();
            for (int i = 0; i < cn; i++) {
                for (int j = 0; j < cn; j++) {
                    int c = (cell(i - 1, j) ? 1 : 0) + (cell(i + 1, j) ? 1 : 0) + (cell(i, j - 1) ? 1 : 0) + (cell(i, j + 1) ? 1 : 0);
                    next[i * cn + j] |= c >= 3 || cell(i - 1, j) && cell(i + 1, j) || cell(i, j - 1) && cell(i, j + 1);
                    next[i * cn + j] &= c >= 2;
                }
            }
            inside = next;
        }
    }

    /**
     * 塀の線を、長いまっすぐな辺だけで描き直す。大通りに直角な帯を4列(32ブロック)ずつ束ねて左右の端をそろえ、差の小さい隣とはさらに一直線にする。
     * 門の線より手前は外。
     */
    private void straighten(Direction dir) {
        boolean ax = dir.getAxis() == Direction.Axis.X, up = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        int[] lo = new int[cn], hi = new int[cn];
        int first = -1, last = -1, gate = 0;
        if (p.gateLine != SitePlan.NO_GATE) {
            int back = p.building(def.perimeter().get().slice()).lot().depth() - 1, line = (up ? p.gateLine - back : p.gateLine + back) - (ax ? g.x0 : g.z0);
            gate = up ? line / CELL : cn - 1 - line / CELL;
        }
        for (int r = gate; r < cn; r++) {                       // r は門から奥へ数えた列
            lo[r] = cn;
            hi[r] = -1;
            for (int q = 0; q < cn; q++) {
                int row = up ? r : cn - 1 - r;
                if (inside[ax ? row * cn + q : q * cn + row]) {
                    lo[r] = Math.min(lo[r], q);
                    hi[r] = q;
                }
            }
            if (hi[r] >= 0) {
                first = first < 0 ? r : first;
                last = r;
            }
        }
        java.util.Arrays.fill(inside, false);
        if (first < 0) {
            return;
        }
        int n = Math.max(1, Math.round((last - first + 1) / 4F));
        int[] a = new int[n], b = new int[n];
        for (int k = 0; k < n; k++) {
            a[k] = cn;
            b[k] = -1;
        }
        for (int r = first; r <= last; r++) {
            int k = (r - first) * n / (last - first + 1);
            a[k] = Math.min(a[k], lo[r]);
            b[k] = Math.max(b[k], hi[r]);
        }
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 1; k < n; k++) {
                if (Math.abs(a[k] - a[k - 1]) <= 2) {
                    a[k] = a[k - 1] = Math.min(a[k], a[k - 1]);
                }
                if (Math.abs(b[k] - b[k - 1]) <= 2) {
                    b[k] = b[k - 1] = Math.max(b[k], b[k - 1]);
                }
            }
        }
        for (int r = first; r <= last; r++) {
            int k = (r - first) * n / (last - first + 1), row = up ? r : cn - 1 - r;
            for (int q = a[k]; q <= b[k]; q++) {
                inside[ax ? row * cn + q : q * cn + row] = true;
            }
        }
    }

    boolean isInside(int x, int z) { return g.in(x, z) && cell((x - g.x0) / CELL, (z - g.z0) / CELL); }

    private void perimeter(Settlement.Perimeter cfg) {
        Building slice = p.building(cfg.slice());
        int depth = slice.lot().depth();
        for (Direction out : Direction.Plane.HORIZONTAL) {
            Direction along = out.getClockWise();
            for (int row = 0; row < cn; row++) {
                int start = -1;
                for (int q = 0; q <= cn; q++) {
                    int i = along.getAxis() == Direction.Axis.X ? q : row, j = along.getAxis() == Direction.Axis.X ? row : q;
                    boolean edge = q < cn && cell(i, j) && !cell(i + out.getStepX(), j + out.getStepZ());
                    if (edge && start < 0) {
                        start = q;
                    }
                    if (!edge && start >= 0) {
                        // 端の角が出隅(塀が外へ回る)か入隅(内へ折れる)か
                        int bi = along.getAxis() == Direction.Axis.X ? start - 1 : row, bj = along.getAxis() == Direction.Axis.X ? row : start - 1;
                        wallRun(cfg, out, along, row, start, q, depth, cell(bi, bj), q < cn && cell(i, j));
                        start = -1;
                    }
                }
            }
        }
    }

    /** 塀の1辺。inA/inB=端が入隅か。入隅では相手の塀の厚みだけ伸ばして重ね、出隅には隅の物見を建てる */
    private void wallRun(Settlement.Perimeter cfg, Direction out, Direction along, int row, int from, int to, int depth, boolean inA, boolean inB) {
        if (rnd.nextFloat() > cfg.coverage()) {
            return;
        }
        boolean ax = along.getAxis() == Direction.Axis.X;
        int len = (to - from) * CELL + (inA ? depth : 0) + (inB ? depth : 0);
        // 粗い格子の外側の縁に沿う線
        int fixed = (ax ? g.z0 : g.x0) + row * CELL + (out.getAxisDirection() == Direction.AxisDirection.POSITIVE ? CELL - 1 : 0);
        int a0 = (ax ? g.x0 : g.z0) + from * CELL - (inA ? depth : 0);
        int start = -1;
        for (int i = 0; i <= len; i++) {
            int x = ax ? a0 + i : fixed, z = ax ? fixed : a0 + i;
            boolean ok = i < len && g.in(x, z) && !g.wet(x, z), bend = inA && i < depth || inB && i >= len - depth;
            for (int d = 0; d < depth && ok; d++) {
                int wx = x - out.getStepX() * d, wz = z - out.getStepZ() * d;
                ok = g.occ(wx, wz) <= SiteGrid.SHOULDER || bend && g.in(wx, wz) && walled[g.at(wx, wz)];
            }
            if (ok && start < 0) {
                start = i;
            }
            if (!ok && start >= 0) {
                if (i - start >= 3) {
                    segment(cfg, out, ax, fixed, a0 + start, i - start, depth);
                }
                start = -1;
            }
        }
        if (!inA) {
            corner(cfg, out, ax ? a0 : fixed, ax ? fixed : a0, ax, 1, depth);
        }
        if (!inB) {
            corner(cfg, out, ax ? a0 + len - 1 : fixed, ax ? fixed : a0 + len - 1, ax, -1, depth);
        }
    }

    private void segment(Settlement.Perimeter cfg, Direction out, boolean ax, int fixed, int a, int len, int depth) {
        double[] raw = new double[len];
        for (int i = 0; i < len; i++) {
            raw[i] = g.top[g.at(ax ? a + i : fixed, ax ? fixed : a + i)];
        }
        int[] lv = Street.profile(raw, (int) Math.round(raw[0]), Math.max(3, cfg.every()));
        for (int i = 0; i < len; i++) {
            for (int d = 0; d < depth; d++) {
                int x = (ax ? a + i : fixed) - out.getStepX() * d, z = (ax ? fixed : a + i) - out.getStepZ() * d;
                g.fix(x, z, lv[i], g.mat("yard"), SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, SiteGrid.LOT);
                walled[g.at(x, z)] = true;
            }
        }
        p.walls.add(new SitePlan.WallRun(ax ? a : fixed, ax ? fixed : a, ax ? Direction.EAST : Direction.SOUTH, out, lv));
    }

    /** 出隅の物見。(x,z)=塀の外の線の端。塀の芯どうしが交わる所を中心に据える */
    private void corner(Settlement.Perimeter cfg, Direction out, int x, int z, boolean ax, int inward, int depth) {
        if (cfg.corner().isEmpty()) {
            return;
        }
        int cx = x - out.getStepX() * (depth - 1) + (ax ? inward * (depth - 1) : 0), cz = z - out.getStepZ() * (depth - 1) + (ax ? 0 : inward * (depth - 1));
        if (!g.in(cx, cz) || g.wet(cx, cz) || p.placed.stream().anyMatch(q -> q.zone().equals("wall") && q.lot().grow(14).contains(cx, cz))) {
            return;
        }
        Building b = p.building(cfg.corner().get());
        Placement q = Placement.centered(cfg.corner().get(), b, out, false, cx, cz, g.top[g.at(cx, cz)], Map.of(), "wall");
        Rect r = q.lot();
        for (int i = r.x0(); i <= r.x1(); i++) {
            for (int j = r.z0(); j <= r.z1(); j++) {
                if (!g.in(i, j) || g.occ(i, j) > SiteGrid.SHOULDER && !walled[g.at(i, j)]) {
                    return;
                }
            }
        }
        p.placed.add(q);
        for (int i = r.x0(); i <= r.x1(); i++) {
            for (int j = r.z0(); j <= r.z1(); j++) {
                g.fix(i, j, q.floor() - 1, g.mat("yard"), SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, SiteGrid.LOT);
                walled[g.at(i, j)] = true;
            }
        }
    }

    // ------------------------------------------------------------------ 外周の田畑・離れ

    private void outskirts() {
        for (Settlement.Lot l : def.lots()) {
            if (!l.zone().contains("outskirts")) {
                continue;
            }
            int want = Math.max(l.required(), l.weight() > 0 ? l.max() : 0), got = 0;
            for (int tries = 0; tries < 60 + want * 30 && got < want; tries++) {
                ResourceLocation rl = p.any(l.buildings());
                Building b = p.building(rl);
                int r = def.terrain().radius(), x = p.centre.getX() + rnd.nextInt(r * 2) - r, z = p.centre.getZ() + rnd.nextInt(r * 2) - r;
                if (Math.hypot(x - p.centre.getX(), z - p.centre.getZ()) > r - 4) {
                    continue;
                }
                int dx = p.centre.getX() - x, dz = p.centre.getZ() - z;
                Direction front = Direction.getNearest(dx, 0, dz);
                Placement q = Placement.centered(rl, b, front, l.mirror() && rnd.nextBoolean(), x, z, 0, Map.of(), "outskirts");
                Rect lot = q.lot();
                if (!lot.grow(1).inside(g.area()) || !g.free(lot.grow(4), SiteGrid.FREE) || def.perimeter().isPresent() && isInside(x, z)) {
                    continue;
                }
                if (approach(lot)) {
                    continue;
                }
                int[] v = g.survey(lot);
                int cut = tries < 40 ? 1 : 2;
                if (b.foundation() == Building.Foundation.PAD && (v[1] - v[2] > cut + 1 || v[2] - v[0] > cut + 1 || v[3] > 0)) {
                    continue;
                }
                q = new Placement(q.id(), b, q.rot(), q.mirror(), q.ox(), q.oy(), q.oz(), p.swap(l.swap()), "outskirts").withGround(v[2]);
                p.put(q);
                got++;
            }
        }
    }

    /** 門の外の道すじ(両脇7マス)か。畑や木で門の眺めをふさがない */
    private boolean approach(Rect r) {
        if (p.gateLine == SitePlan.NO_GATE) {
            return false;
        }
        Street m = p.streets.getFirst();
        boolean ax = m.dir.getAxis() == Direction.Axis.X, up = m.dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        int mid = ax ? m.wz(0, m.c[0]) : m.wx(0, m.c[0]), lo = ax ? r.z0() : r.x0(), hi = ax ? r.z1() : r.x1();
        boolean outside = up ? (ax ? r.x0() : r.z0()) < p.gateLine : (ax ? r.x1() : r.z1()) > p.gateLine;
        return outside && lo <= mid + 9 && hi >= mid - 9;
    }

    /** 門の下と、門の外の道か。門の下には何も、外の道には並べる灯りのほか何も置かない（大門の前が樽で狭くならないように） */
    private boolean gateway(Rect r, boolean lights) {
        if (p.gateLine == SitePlan.NO_GATE) {
            return false;
        }
        for (Placement q : p.placed) {
            if (q.zone().equals("gate") && q.lot().grow(lights ? 1 : 4).intersects(r)) {
                return true;
            }
        }
        return !lights && approach(r);
    }

    // ------------------------------------------------------------------ 小物と木

    private void doorways() {
        for (Placement q : p.placed) {
            Rect lot = q.b().lot();
            for (int a = -1; a <= 1; a++) {
                for (int d = 1; d <= 3; d++) {
                    int x = q.wx(q.b().door() + a, lot.z1() + d), z = q.wz(q.b().door() + a, lot.z1() + d);
                    if (g.in(x, z)) {
                        doorway[g.at(x, z)] = true;
                    }
                }
            }
        }
    }

    /** 通りに沿って等しい間隔で、左右交互に。戸口や段差に当たる時は前後へ少しずらす */
    private void row(Settlement.Scatter s) {
        int left = s.count().pick(p.rand);
        for (Street st : p.streets) {
            int side = rnd.nextBoolean() ? 1 : -1;
            for (int at = Math.min(3, st.len() / 2); at < st.len() - 1 && left > 0; at += s.every(), side = -side) {
                boolean done = false;
                for (int k = 0; k < 14 && !done; k++) {
                    int q = k % 7, step = at + (q % 2 == 0 ? -q / 2 : q / 2 + 1), sd = k < 7 ? side : -side;
                    if (step < 1 || step >= st.len() - 1 || st.bridge[step] || st.hi[step] - st.lo[step] < 3) {
                        continue;
                    }
                    int t = st.edge(step, sd) - sd;
                    done = road(s, p.any(s.buildings()), st.wx(step, t), st.wz(step, t), sd > 0 ? st.right.getOpposite() : st.right, st.level[step]);
                }
                left -= done ? 1 : 0;
            }
        }
    }

    /** 通りの端に背を付けて置く。置けなければ false */
    private boolean road(Settlement.Scatter s, ResourceLocation rl, int x, int z, Direction front, int y) {
        Building b = p.building(rl);
        Placement q = Placement.centered(rl, b, front, rnd.nextBoolean(), x, z, y, p.swap(s.swap()), s.where());
        Rect r = q.lot();
        int bx = front.getStepX() > 0 ? x - r.x0() : front.getStepX() < 0 ? x - r.x1() : 0;
        int bz = front.getStepZ() > 0 ? z - r.z0() : front.getStepZ() < 0 ? z - r.z1() : 0;
        q = new Placement(rl, b, q.rot(), q.mirror(), q.ox() + bx, q.oy(), q.oz() + bz, q.swap(), q.zone());
        if (!flatRoad(q.lot()) || gateway(q.lot(), s.every() > 0)) {
            return false;
        }
        place(q, true);
        return true;
    }

    private void scatter(Settlement.Scatter s) {
        if (s.every() > 0 && s.where().equals("street")) {
            row(s);
            return;
        }
        int want = s.count().pick(p.rand), got = 0;
        List<int[]> spots = switch (s.where()) {
            case "street" -> streetSpots();
            case "plaza" -> plazaSpots();
            case "water" -> openSpots((x, z) -> !g.wet(x, z) && (g.wet(x + 3, z) || g.wet(x - 3, z) || g.wet(x, z + 3) || g.wet(x, z - 3)));
            case "belt" -> openSpots((x, z) -> !isInside(x, z));
            default -> openSpots(this::isInside);
        };
        Collections.shuffle(spots, rnd);
        List<int[]> mine = new ArrayList<>();
        for (int[] c : spots) {
            if (got >= want) {
                break;
            }
            boolean near = false;
            for (int[] o : mine) {
                near |= Math.abs(o[0] - c[0]) + Math.abs(o[1] - c[1]) < s.space() * 2 + 3;
            }
            if (near) {
                continue;
            }
            ResourceLocation rl = p.any(s.buildings());
            Building b = p.building(rl);
            Direction front = c[2] >= 0 ? Direction.from2DDataValue(c[2]) : Direction.from2DDataValue(rnd.nextInt(4));
            if (c[3] == 1) {
                if (!road(s, rl, c[0], c[1], front, c[4])) {
                    continue;
                }
            } else {
                Placement q = Placement.centered(rl, b, front, rnd.nextBoolean(), c[0], c[1], 0, p.swap(s.swap()), s.where());
                Rect r = q.lot();
                if (!r.grow(1).inside(g.area()) || !g.free(r.grow(s.space()), SiteGrid.FREE) || !roomAbove(q) || approach(r)) {
                    continue;
                }
                place(q.withGround(ground(c[0], c[1])), false);
            }
            mine.add(c);
            got++;
        }
    }

    /** なじませた後の高さ */
    private int ground(int x, int z) {
        int k = g.at(x, z);
        return Math.round(g.nat[k] + (g.top[k] - g.nat[k]) * g.weight[k] / 15F);
    }

    private void place(Placement q, boolean road) {
        p.placed.add(q);
        Rect r = q.lot();
        for (int x = r.x0(); x <= r.x1(); x++) {
            for (int z = r.z0(); z <= r.z1(); z++) {
                int k = g.at(x, z);
                if (road) {
                    g.occ[k] = SiteGrid.PROP;
                } else {
                    // 小物の下だけ高さを確定し、浮き・埋まりを防ぐ
                    byte m = g.mat[k];
                    g.fix(x, z, q.floor() - 1, m, SiteGrid.NOVEG, SiteGrid.PROP);
                }
            }
        }
    }

    private boolean flatRoad(Rect r) {
        if (!r.inside(g.area())) {
            return false;
        }
        int y = g.top[g.at(r.x0(), r.z0())];
        for (int x = r.x0(); x <= r.x1(); x++) {
            for (int z = r.z0(); z <= r.z1(); z++) {
                int k = g.at(x, z);
                if (g.occ[k] != SiteGrid.STREET && g.occ[k] != SiteGrid.YARD || g.top[k] != y || g.dec[k] != 0 || doorway[k] || (g.flag[k] & SiteGrid.KEEP) != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    /** 枝や屋根が建物にめり込まないか(縁1マスの重なりは許す) */
    private boolean roomAbove(Placement q) {
        Rect b = q.bounds().grow(-1);
        for (int x = b.x0(); x <= b.x1(); x++) {
            for (int z = b.z0(); z <= b.z1(); z++) {
                if (g.occ(x, z) >= SiteGrid.LOT) {
                    return false;
                }
            }
        }
        return true;
    }

    private interface Test {
        boolean ok(int x, int z);
    }

    private List<int[]> openSpots(Test t) {
        List<int[]> out = new ArrayList<>();
        for (int i = 3; i < g.n - 3; i++) {
            for (int j = 3; j < g.n - 3; j++) {
                int k = i * g.n + j, x = g.x0 + i, z = g.z0 + j;
                if (g.occ[k] == SiteGrid.FREE && !g.wet(x, z) && t.ok(x, z) && Math.hypot(x - p.centre.getX(), z - p.centre.getZ()) < def.terrain().radius()) {
                    out.add(new int[] {x, z, -1, 0, 0});
                }
            }
        }
        return out;
    }

    private List<int[]> streetSpots() {
        List<int[]> out = new ArrayList<>();
        for (Street st : p.streets) {
            for (int s = 1; s < st.len() - 1; s++) {
                if (st.bridge[s] || st.hi[s] - st.lo[s] < 4) {
                    continue;
                }
                for (int side : new int[] {1, -1}) {
                    int t = st.edge(s, side) - side;
                    Direction front = side > 0 ? st.right.getOpposite() : st.right;
                    out.add(new int[] {st.wx(s, t), st.wz(s, t), front.get2DDataValue(), 1, st.level[s]});
                }
            }
        }
        return out;
    }

    private List<int[]> plazaSpots() {
        List<int[]> out = new ArrayList<>();
        BlockPos c = p.points.get("plaza");
        if (c == null || def.layout().plaza().isEmpty()) {
            return out;
        }
        int r = Math.max(def.layout().plaza().get().width(), def.layout().plaza().get().length()) / 2;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int x = c.getX() + dx, z = c.getZ() + dz;
                if (g.occ(x, z) == SiteGrid.STREET && Math.max(Math.abs(dx), Math.abs(dz)) > r / 2) {
                    out.add(new int[] {x, z, Direction.getNearest(-dx, 0, -dz).get2DDataValue(), 1, c.getY() - 1});
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 柵と綱

    /** 3段以上落ちる縁に柵を立てる */
    private void rails() {
        for (int x = g.x0 + 1; x < g.x0 + g.n - 1; x++) {
            for (int z = g.z0 + 1; z < g.z0 + g.n - 1; z++) {
                int k = g.at(x, z);
                if (g.occ[k] != SiteGrid.SHOULDER || g.dec[k] != 0) {
                    continue;
                }
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int a = x + d.getStepX(), b = z + d.getStepZ();
                    if (g.occ(a, b) != SiteGrid.STREET && ground(a, b) <= g.top[k] - 3) {
                        g.dec[k] = SiteGrid.DEC_RAIL;
                    }
                }
            }
        }
    }

    private void ropes(Settlement.Ropes cfg) {
        List<BlockPos> anchors = new ArrayList<>();
        for (Placement q : p.placed) {
            for (BlockPos a : q.b().ropes()) {
                anchors.add(q.pos(a));
            }
        }
        int style = 0;
        for (Street st : p.streets) {
            if (!cfg.streets().contains(st.kind)) {
                continue;
            }
            for (int s = 5; s < st.len() - 3; s += cfg.every()) {
                BlockPos a = anchor(st, s, 1, anchors), b = anchor(st, s, -1, anchors);
                if (a == null || b == null || a.distManhattan(b) > cfg.maxLength() * 1.4 || Math.sqrt(a.distSqr(b)) > cfg.maxLength()) {
                    continue;
                }
                p.ropes.add(new SitePlan.Rope(a, b, cfg.styles().get(style++ % cfg.styles().size())));
                anchors.remove(a);
                anchors.remove(b);
            }
        }
    }

    private BlockPos anchor(Street st, int s, int side, List<BlockPos> all) {
        BlockPos best = null;
        double bd = 1e9;
        for (BlockPos q : all) {
            int dx = q.getX() - st.x, dz = q.getZ() - st.z;
            int qs = dx * st.dir.getStepX() + dz * st.dir.getStepZ(), qt = dx * st.right.getStepX() + dz * st.right.getStepZ();
            if (Math.abs(qs - s) > 6 || (qt - st.c[s]) * side <= 0 || Math.abs(qt - st.edge(s, side)) > 4) {
                continue;
            }
            double d = Math.abs(qs - s) + Math.abs(qt - st.edge(s, side)) * 0.5;
            if (d < bd) {
                bd = d;
                best = q;
            }
        }
        return best;
    }
}
