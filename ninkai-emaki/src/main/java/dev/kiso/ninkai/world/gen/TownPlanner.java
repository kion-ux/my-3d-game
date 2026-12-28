package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.data.Basho;
import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.Rect;
import dev.kiso.ninkai.world.data.Settlement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/**
 * 町並みの計画。大通りの向きと曲がりを地形から決め、広場・横丁・裏通りを枝分かれさせ、通りに面して区画を割り付ける。
 *
 * <p>考え方: 「通りの段」がすべての基準。建物の敷地は玄関先の通りの段に合わせ、自然の地形との差は石垣(盛る)か切り通し(掘る)で受ける。
 * だから建物が浮いたり埋まったりしない。差が上限を超える区画には建てない。
 */
public final class TownPlanner {
    private static final List<String> ANYWHERE = List.of("main", "side", "lane", "end");

    private final SitePlan p;
    private final SiteGrid g;
    private final Settlement def;
    private final int R;
    private Street main;
    private int s0;
    private final Map<ResourceLocation, List<int[]>> used = new HashMap<>();
    private final Map<Settlement.Lot, Integer> counts = new HashMap<>();

    /** 通りに面した建てられる場所 */
    private record Front(Street st, int side, String zone) {}

    public TownPlanner(SitePlan p) {
        this.p = p;
        this.g = p.grid;
        this.def = p.def;
        this.R = def.terrain().radius();
    }

    public void plan() {
        mainStreet();
        gateAndTerminus();
        List<Street> sides = sideStreets();
        List<Front> fronts = new ArrayList<>();
        for (int side : new int[] {1, -1}) {
            fronts.add(new Front(main, side, "main"));
        }
        for (Street st : p.streets) {
            if (st != main) {
                for (int side : new int[] {1, -1}) {
                    fronts.add(new Front(st, side, st.kind));
                }
            }
        }
        required(fronts);
        endLots(sides);
        for (Front f : fronts) {
            fill(f);
        }
        shoulders();
        new SiteDressing(p).finish();
    }

    // ------------------------------------------------------------------ 大通り

    private void mainStreet() {
        Settlement.Street cfg = def.layout().main();
        int before = Math.min(cfg.before().pick(p.rand), R - 6), after = Math.min(cfg.after().pick(p.rand), R - 14);
        int cx = p.centre.getX(), cz = p.centre.getZ();
        Direction best = Direction.NORTH;
        double bestScore = -1e9;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            double score = p.rand.nextDouble() * 1.5, prev = p.hf.height(cx - d.getStepX() * before, cz - d.getStepZ() * before), first = prev, bump = 0;
            for (int s = -before; s <= after; s += 4) {
                int x = cx + d.getStepX() * s, z = cz + d.getStepZ() * s;
                double h = p.hf.height(x, z);
                bump += Math.abs(h - prev);
                if (p.hf.water(x, z) != HeightField.DRY) {
                    score -= 1.2;
                }
                prev = h;
            }
            double gain = prev - first;
            // 奥へ向かってゆるく登る向きを好む(突き当たりの館が見上げる位置に来る)
            score += Math.min(gain, 12) * 0.5 - (bump - Math.abs(gain)) * 0.45 - Math.max(0, Math.abs(gain) - 16) * 0.8;
            if (score > bestScore) {
                bestScore = score;
                best = d;
            }
        }
        before = dryEnd(cx, cz, best, before);
        int len = before + after + 1;
        main = new Street("main", best, cx - best.getStepX() * before, cz - best.getStepZ() * before, len, cfg.width());
        s0 = before;
        wander(main, before, 12);
        def.layout().plaza().ifPresent(pl -> {
            for (int s = s0 - pl.length() / 2; s <= s0 + (pl.length() - 1) / 2; s++) {
                main.hi[s] = pl.width() / 2;
                main.lo[s] = -((pl.width() - 1) / 2);
            }
        });
        // 段: 広場を基準に両側へ
        double[] raw = along(main);
        int half = def.layout().plaza().map(pl -> pl.length() / 2 + 1).orElse(3);
        double sum = 0;
        for (int s = s0 - half; s <= s0 + half; s++) {
            sum += raw[s];
        }
        int base = (int) Math.round(sum / (half * 2 + 1));
        java.util.Arrays.fill(main.level, s0 - half, s0 + half + 1, base);
        walkLevels(main, raw, s0 + half + 1, 1, base, cfg.minRun());
        walkLevels(main, raw, s0 - half - 1, -1, base, cfg.minRun());
        pave(main, cfg);
        p.streets.add(main);
        def.layout().plaza().ifPresent(pl -> {
            byte m = g.mat(pl.mat());
            for (int s = s0 - pl.length() / 2; s <= s0 + (pl.length() - 1) / 2; s++) {
                for (int t = main.c[s] + main.lo[s]; t <= main.c[s] + main.hi[s]; t++) {
                    int x = main.wx(s, t), z = main.wz(s, t);
                    if (g.in(x, z)) {
                        g.mat[g.at(x, z)] = m;
                    }
                }
            }
            if (!pl.center().isEmpty()) {
                ResourceLocation rl = p.any(pl.center());
                Building b = p.building(rl);
                p.put(Placement.centered(rl, b, main.dir.getOpposite(), false, main.wx(s0, main.c[s0]), main.wz(s0, main.c[s0]), base, Map.of(), "plaza"));
            }
            p.points.put("plaza", new BlockPos(main.wx(s0, main.c[s0]), base + 1, main.wz(s0, main.c[s0])));
        });
    }

    /** 通りの外の端が川や池の中で終わらないよう、いちばん近い乾いた所まで伸び縮みさせる。見つからなければそのまま */
    private int dryEnd(int cx, int cz, Direction d, int before) {
        Direction right = d.getClockWise();
        int least = Math.min(72, before * 4 / 5);
        for (int i = 0; i < 60; i++) {
            int b = before + (i % 2 == 0 ? i / 2 : -(i + 1) / 2);
            if (b > R - 5 || b < least) {
                continue;
            }
            boolean dry = true;
            for (int s = b - 4; s <= b + 6 && dry; s += 2) {
                for (int t = -4; t <= 4 && dry; t += 4) {
                    dry = p.hf.water(cx - d.getStepX() * s + right.getStepX() * t, cz - d.getStepZ() * s + right.getStepZ() * t) == HeightField.DRY;
                }
            }
            if (dry) {
                return b;
            }
        }
        return before;
    }

    /** 中心線の横ずれを動的計画法で決める。尾根や谷を避け、等高線になじむ向きへゆるく曲がる */
    private void wander(Street st, int origin, int span) {
        int step = 8, n = st.len() / step + 1, m = span / 2 * 2 + 1;
        double[][] cost = new double[n][m];
        int[][] from = new int[n][m];
        for (int i = 0; i < n; i++) {
            int s = Math.min(i * step, st.len() - 1);
            for (int j = 0; j < m; j++) {
                int t = (j - m / 2) * 2;
                double h = p.hf.height(st.wx(s, t), st.wz(s, t)), side = Math.abs(p.hf.height(st.wx(s, t + 6), st.wz(s, t + 6)) - p.hf.height(st.wx(s, t - 6), st.wz(s, t - 6)));
                double here = side * 0.25 + Math.abs(t) * 0.05 + (p.hf.water(st.wx(s, t), st.wz(s, t)) != HeightField.DRY ? 5 : 0);
                if (i == 0) {
                    cost[i][j] = here;
                    continue;
                }
                int ps = (i - 1) * step;
                double best = 1e18;
                for (int k = Math.max(0, j - 1); k <= Math.min(m - 1, j + 1); k++) {
                    int pt = (k - m / 2) * 2;
                    double dh = Math.abs(h - p.hf.height(st.wx(ps, pt), st.wz(ps, pt)));
                    // 真っ直ぐすぎる通りは見通しが単調になるので、少しだけ曲がりを好む
                    double bend = k == j ? 0.35 : 0;
                    double v = cost[i - 1][k] + dh * 0.8 + bend + here;
                    if (v < best) {
                        best = v;
                        from[i][j] = k;
                    }
                }
                cost[i][j] = best;
            }
        }
        int j = 0;
        for (int k = 0; k < m; k++) {
            if (cost[n - 1][k] < cost[n - 1][j]) {
                j = k;
            }
        }
        int[] knot = new int[n];
        for (int i = n - 1; i >= 0; i--) {
            knot[i] = (j - m / 2) * 2;
            j = from[i][j];
        }
        for (int s = 0; s < st.len(); s++) {
            int i = Math.min(s / step, n - 2);
            double f = Math.min(1, (s - i * step) / (double) step);
            f = f * f * (3 - 2 * f);
            st.c[s] = (int) Math.round(knot[i] * (1 - f) + knot[i + 1] * f);
        }
        int base = st.c[origin];
        int half = def.layout().plaza().map(pl -> pl.length() / 2 + 2).orElse(0);
        for (int s = Math.max(0, origin - half); s <= Math.min(st.len() - 1, origin + half); s++) {
            st.c[s] = base;       // 広場は四角いまま
        }
        for (int s = origin + half + 1; s < st.len(); s++) {
            st.c[s] = Math.clamp(st.c[s], st.c[s - 1] - 1, st.c[s - 1] + 1);
        }
        for (int s = origin - half - 1; s >= 0; s--) {
            st.c[s] = Math.clamp(st.c[s], st.c[s + 1] - 1, st.c[s + 1] + 1);
        }
    }

    /** 通りに沿った自然の高さ(幅の平均)。水の上は水面+1 を岸とみなす */
    private double[] along(Street st) {
        double[] raw = new double[st.len()];
        for (int s = 0; s < raw.length; s++) {
            double sum = 0;
            for (int t = -2; t <= 2; t++) {
                int x = st.wx(s, st.c[s] + t), z = st.wz(s, st.c[s] + t), w = p.hf.water(x, z);
                sum += w == HeightField.DRY ? p.hf.height(x, z) : w + 1;
            }
            raw[s] = sum / 5;
        }
        return raw;
    }

    private static void walkLevels(Street st, double[] raw, int from, int step, int base, int minRun) {
        int n = step > 0 ? st.len() - from : from + 1;
        if (n <= 0) {
            return;
        }
        double[] r = new double[n];
        for (int i = 0; i < n; i++) {
            r[i] = raw[from + i * step];
        }
        int[] l = Street.profile(r, base, minRun);
        for (int i = 0; i < n; i++) {
            st.level[from + i * step] = l[i];
        }
    }

    // ------------------------------------------------------------------ 舗装

    private void pave(Street st, Settlement.Street cfg) {
        // 深い水は橋で渡る
        for (int s = 0; s < st.len(); s++) {
            int x = st.wx(s, st.c[s]), z = st.wz(s, st.c[s]);
            st.bridge[s] = g.wet(x, z) && g.nat(x, z) < st.level[s] - 2;
        }
        int run = 0;
        for (int s = 0; s <= st.len(); s++) {
            if (s < st.len() && st.bridge[s]) {
                run++;
                continue;
            }
            if (run > 0) {
                if (run < 3) {
                    java.util.Arrays.fill(st.bridge, s - run, s, false);
                } else {
                    int a = s - run, c = st.c[a];
                    int ya = st.level[Math.max(0, a - 1)], yb = st.level[Math.min(st.len() - 1, s)];
                    for (int k = a; k < s; k++) {
                        st.c[k] = c;
                    }
                    p.bridges.add(new SitePlan.Bridge(st.wx(a, c), st.wz(a, c), st.dir, run, st.lo[a], st.hi[a], ya, yb));
                }
                run = 0;
            }
        }
        byte lane = g.mat(st.kind.equals("main") ? "street" : st.kind.equals("lane") ? "lane" : "side");
        for (int s = 0; s < st.len(); s++) {
            int up = s + 1 < st.len() && !st.bridge[s] && !st.bridge[s + 1] ? st.level[s + 1] - st.level[s] : 0;
            int down = s > 0 && !st.bridge[s] && !st.bridge[s - 1] ? st.level[s - 1] - st.level[s] : 0;
            for (int t = st.c[s] + st.lo[s]; t <= st.c[s] + st.hi[s]; t++) {
                int x = st.wx(s, t), z = st.wz(s, t);
                if (!g.in(x, z)) {
                    continue;
                }
                int k = g.at(x, z);
                if (st.bridge[s]) {
                    g.occ[k] = SiteGrid.STREET;
                    g.flag[k] = SiteGrid.KEEP | SiteGrid.NOVEG;
                    g.fixed[k] = true;
                    g.top[k] = (short) st.level[s];
                    continue;
                }
                if (g.occ[k] == SiteGrid.STREET && st != main) {
                    continue;
                }
                byte m = lane;
                float w = Math.abs(t - st.c[s]) * 2 + 0.9F;
                for (Settlement.Band b : cfg.bands()) {
                    if (w <= b.w()) {
                        m = g.mat(b.mat());
                        break;
                    }
                }
                g.fix(x, z, st.level[s], m, SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, SiteGrid.STREET);
                g.dec[k] = up == 1 ? SiteGrid.dir(st.dir) : down == 1 ? SiteGrid.dir(st.dir.getOpposite()) : 0;
            }
        }
    }

    /** 通りの外側1マスの路肩。建物が来なかった所は、段差に柵が立つ */
    private void shoulders() {
        for (Street st : p.streets) {
            for (int s = 0; s < st.len(); s++) {
                if (st.bridge[s]) {
                    continue;
                }
                for (int side : new int[] {1, -1}) {
                    int t = st.edge(s, side), x = st.wx(s, t), z = st.wz(s, t);
                    if (g.occ(x, z) == SiteGrid.FREE) {
                        g.fix(x, z, st.level[s], g.mat("shoulder"), SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, SiteGrid.SHOULDER);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 門と突き当たり

    private void gateAndTerminus() {
        for (Settlement.Lot l : def.lots()) {
            if (l.zone().contains("gate")) {
                ResourceLocation rl = p.any(l.buildings());
                Building b = p.building(rl);
                int s = Math.min(b.lot().depth() / 2 + 2, main.len() - 9);
                if (def.perimeter().isPresent()) {
                    s = onWall(Math.min(s + 14, main.len() - 24));      // 門の外にも道を残し、里へ近づく道のりを作る
                } else {
                    s = Math.min(s + 8, main.len() - 9);                // 塀の無い村でも、村口の手前に道を少し残す
                    p.gateLine = main.dir.getAxis() == Direction.Axis.X ? main.wx(s, 0) : main.wz(s, 0);
                }
                int y = main.level[s];
                int x = main.wx(s, main.c[s]), z = main.wz(s, main.c[s]);
                int porch = Math.max(0, s - b.lot().depth() / 2 - 4);
                for (int k = porch; k < Math.min(main.len(), s + b.lot().depth() / 2 + 3); k++) {
                    if (main.level[k] != y && !main.bridge[k]) {
                        relevel(main, k, y);
                    }
                }
                approach(porch, y);
                climb(Math.min(main.len(), s + b.lot().depth() / 2 + 3));
                rebridge();
                Placement q = Placement.centered(rl, b, main.dir.getOpposite(), false, x, z, y, p.swap(l.swap()), "gate");
                gate(q);
                p.points.put("gate", new BlockPos(main.wx(0, main.c[0]), main.level[0] + 1, main.wz(0, main.c[0])));
                counts.merge(l, 1, Integer::sum);
                break;
            }
        }
        for (Settlement.Lot l : def.lots()) {
            if (l.zone().contains("terminus")) {
                List<ResourceLocation> opts = new ArrayList<>(l.buildings());
                java.util.Collections.shuffle(opts, new java.util.Random(p.rand.nextLong()));
                // 里に館は欠かせない。険しい土地では、石垣を高くしてでも建てる
                boolean built = false;
                for (int more = 6; more <= 18 && !built; more += 6) {
                    for (ResourceLocation o : opts) {
                        if (built = terminus(l, o, more)) {
                            break;
                        }
                    }
                }
                if (built) {
                    break;
                }
            }
        }
    }

    /** 門が塀の線(粗い格子の縁)にちょうど乗るよう、門の位置を奥へずらす。塀と門がひと続きになる */
    private int onWall(int s) {
        int back = p.building(def.perimeter().get().slice()).lot().depth() - 1;
        boolean ax = main.dir.getAxis() == Direction.Axis.X, up = main.dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        int at = 0;
        for (int k = 0; k < SiteDressing.CELL; k++, s++) {
            at = ax ? main.wx(s, 0) : main.wz(s, 0);
            int edge = up ? at - back : at + back + 1;
            if (Math.floorMod(edge - (ax ? g.x0 : g.z0), SiteDressing.CELL) == 0) {
                break;
            }
        }
        p.gateLine = at;
        return s;
    }

    /** 門より手前(塀の外)にはみ出すか */
    private boolean beforeGate(Rect r) {
        if (p.gateLine == SitePlan.NO_GATE) {
            return false;
        }
        boolean ax = main.dir.getAxis() == Direction.Axis.X;
        return main.dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? (ax ? r.x0() : r.z0()) < p.gateLine + 3 : (ax ? r.x1() : r.z1()) > p.gateLine - 3;
    }

    private void gate(Placement q) {
        // 門は通りをまたぐので、下の舗装を残したまま両脇だけ敷地にする
        p.placed.add(q);
        Rect lot = q.lot();
        for (int x = lot.x0(); x <= lot.x1(); x++) {
            for (int z = lot.z0(); z <= lot.z1(); z++) {
                if (g.occ(x, z) < SiteGrid.STREET) {
                    g.fix(x, z, q.floor() - 1, g.mat("yard"), SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, SiteGrid.LOT);
                }
            }
        }
    }

    /** 門前の平らな所から外へ、自然の地面に降りる（登る）まで石段を付ける。道の端が崖で切れず、外から歩いて入れる */
    private void approach(int porch, int y) {
        if (porch < 2) {
            return;
        }
        double[] raw = along(main);
        double[] out = new double[porch];
        for (int i = 0; i < porch; i++) {
            out[i] = raw[porch - 1 - i];
        }
        int[] l = Street.profile(out, y, 3);
        int end = (int) Math.round(raw[0]);
        for (int k = porch - 1; k >= 0; k--) {
            int v = Math.clamp(l[porch - 1 - k], end - k, end + k);
            v = Math.clamp(v, main.level[k + 1] - 1, main.level[k + 1] + 1);
            if (!main.bridge[k]) {
                relevel(main, k, v);
            }
        }
        for (int k = 0; k <= porch; k++) {
            int up = main.level[k + 1] - main.level[k], down = k > 0 ? main.level[k - 1] - main.level[k] : 0;
            if (!main.bridge[k]) {
                step(main, k, up == 1 ? SiteGrid.dir(main.dir) : down == 1 ? SiteGrid.dir(main.dir.getOpposite()) : 0);
            }
        }
    }

    /** 門の内側: 通りの段へ、一歩ずつ登れる石段でつなぐ */
    private void climb(int from) {
        int k = from;
        while (k < main.len() && k < s0 && Math.abs(main.level[k] - main.level[k - 1]) > 1) {
            relevel(main, k, Math.clamp(main.level[k], main.level[k - 1] - 1, main.level[k - 1] + 1));
            k++;
        }
        for (int i = from - 1; i < k && i + 1 < main.len(); i++) {
            int up = main.level[i + 1] - main.level[i], down = main.level[i - 1] - main.level[i];
            if (!main.bridge[i]) {
                step(main, i, up == 1 ? SiteGrid.dir(main.dir) : down == 1 ? SiteGrid.dir(main.dir.getOpposite()) : 0);
            }
        }
    }

    /** 段を直した後の岸の高さに、大通りの橋を合わせ直す */
    private void rebridge() {
        for (int a = 0; a < main.len(); a++) {
            if (!main.bridge[a]) {
                continue;
            }
            int e = a;
            while (e < main.len() && main.bridge[e]) {
                e++;
            }
            int from = a > 0 ? main.level[a - 1] : main.level[0], to = e < main.len() ? main.level[e] : main.level[main.len() - 1];
            int bx = main.wx(a, main.c[a]), bz = main.wz(a, main.c[a]);
            p.bridges.replaceAll(o -> o.x() == bx && o.z() == bz && o.dir() == main.dir ? new SitePlan.Bridge(o.x(), o.z(), o.dir(), o.len(), o.lo(), o.hi(), from, to) : o);
            for (int k = a; k < e; k++) {
                relevel(main, k, from + Math.round((to - from) * (k - a + 1F) / (e - a + 1)));
            }
            a = e;
        }
    }

    private void step(Street st, int s, byte dec) {
        for (int t = st.c[s] + st.lo[s]; t <= st.c[s] + st.hi[s]; t++) {
            int x = st.wx(s, t), z = st.wz(s, t);
            if (g.in(x, z)) {
                g.dec[g.at(x, z)] = dec;
            }
        }
    }

    private void relevel(Street st, int s, int y) {
        st.level[s] = y;
        for (int t = st.c[s] + st.lo[s]; t <= st.c[s] + st.hi[s]; t++) {
            int x = st.wx(s, t), z = st.wz(s, t);
            if (g.in(x, z)) {
                int k = g.at(x, z);
                g.top[k] = (short) y;
                g.dec[k] = 0;
            }
        }
    }

    private boolean terminus(Settlement.Lot l, ResourceLocation rl, int more) {
        Building b = p.building(rl);
        boolean turn = main.dir.getAxis() == Direction.Axis.X;
        for (int back = 0; back < 30 && main.len() - 1 - back > s0 + 12; back += 2) {
            int s = main.len() - 1 - back + b.lot().depth() / 2 + 1, e = main.len() - 1 - back;
            int x = main.x + main.dir.getStepX() * s + main.right.getStepX() * main.c[e], z = main.z + main.dir.getStepZ() * s + main.right.getStepZ() * main.c[e];
            Placement q = Placement.centered(rl, b, main.dir.getOpposite(), false, x, z, main.level[e], p.swap(l.swap()), "terminus");
            Rect lot = q.lot();
            if (!lot.grow(1).inside(g.area())) {
                continue;
            }
            int[] v = g.survey(lot);
            int y = Math.clamp(v[2], main.level[e], main.level[e] + 3);
            if (b.foundation() == Building.Foundation.PAD && (v[1] - y > def.terrain().maxCut() + more || y - v[0] > def.terrain().maxFill() + more || v[3] > 19 + more)) {
                continue;
            }
            // 通りの余りを消し、館の前へ段で登る
            for (int k = e + 1; k < main.len(); k++) {
                for (int t = main.c[k] + main.lo[k]; t <= main.c[k] + main.hi[k]; t++) {
                    clear(main.wx(k, t), main.wz(k, t));
                }
            }
            p.bridges.removeIf(br -> lot.grow(2).contains(br.x(), br.z()));
            for (int k = 0; k < y - main.level[e]; k++) {
                int lv = y - k - 1;
                relevel(main, e - k, lv);
                for (int t = main.c[e - k] + main.lo[e - k]; t <= main.c[e - k] + main.hi[e - k]; t++) {
                    int px = main.wx(e - k, t), pz = main.wz(e - k, t);
                    if (g.in(px, pz)) {
                        g.dec[g.at(px, pz)] = SiteGrid.dir(main.dir);
                    }
                }
            }
            p.put(q.withGround(y));
            mark(rl, lot);
            counts.merge(l, 1, Integer::sum);
            p.points.put("hall", new BlockPos(main.wx(e, main.c[e]), main.level[e] + 1, main.wz(e, main.c[e])));
            main = trim(main, e + 1);
            return true;
        }
        return false;
    }

    private void clear(int x, int z) {
        if (g.in(x, z)) {
            int k = g.at(x, z);
            g.occ[k] = 0;
            g.fixed[k] = false;
            g.weight[k] = 0;
            g.mat[k] = 0;
            g.flag[k] = 0;
            g.dec[k] = 0;
            g.top[k] = g.nat[k];
        }
    }

    private Street trim(Street st, int len) {
        Street n = new Street(st.kind, st.dir, st.x, st.z, len, 1);
        System.arraycopy(st.c, 0, n.c, 0, len);
        System.arraycopy(st.hi, 0, n.hi, 0, len);
        System.arraycopy(st.lo, 0, n.lo, 0, len);
        System.arraycopy(st.level, 0, n.level, 0, len);
        System.arraycopy(st.bridge, 0, n.bridge, 0, len);
        p.streets.replaceAll(o -> o == st ? n : o);
        return n;
    }

    // ------------------------------------------------------------------ 横丁と裏通り

    private List<Street> sideStreets() {
        Settlement.Street cfg = def.layout().side();
        List<Street> out = new ArrayList<>();
        if (cfg.after().max() <= 0) {
            return out;
        }
        int half = def.layout().plaza().map(pl -> pl.length() / 2).orElse(0);
        List<Integer> marks = new ArrayList<>();
        // 広場の端から門側・奥側それぞれへ、街区の幅ごとに
        for (int dirn : new int[] {-1, 1}) {
            int s = s0 + dirn * (half > 0 ? half + 12 + p.rand.nextInt(4) : 0);
            while (s > 14 && s < main.len() - 12) {
                marks.add(s);
                s += dirn * def.layout().block().pick(p.rand);
            }
        }
        marks.sort(Comparator.naturalOrder());
        for (int side : new int[] {1, -1}) {
            Street prev = null;
            for (int m : marks) {
                int s = m + p.rand.nextInt(5) - 2;
                if (s < 2 || s >= main.len() - 2 || main.bridge[s]) {
                    continue;
                }
                Street st = branch(main, s, side, cfg.after().pick(p.rand), cfg, "side");
                if (st == null) {
                    continue;
                }
                out.add(st);
                if (def.layout().lanes() && prev != null) {
                    lane(prev, st, side, cfg);
                }
                prev = st;
            }
        }
        return out;
    }

    private Street branch(Street from, int s, int side, int want, Settlement.Street cfg, String kind) {
        Direction d = side > 0 ? from.right : from.right.getOpposite();
        int t = from.edge(s, side), x = from.wx(s, t), z = from.wz(s, t), len = 0;
        // 地形が許す所まで伸ばす
        double[] raw = new double[want];
        for (int i = 0; i < want; i++) {
            int px = x + d.getStepX() * i, pz = z + d.getStepZ() * i;
            if (!g.in(px + d.getStepX() * 3, pz + d.getStepZ() * 3) || Math.hypot(px - p.centre.getX(), pz - p.centre.getZ()) > R - 8 || g.occ(px, pz) != SiteGrid.FREE) {
                break;
            }
            int w = p.hf.water(px, pz);
            raw[i] = w == HeightField.DRY ? p.hf.height(px, pz) : w + 1;
            len = i + 1;
        }
        if (len < 12) {
            return null;
        }
        raw = java.util.Arrays.copyOf(raw, len);
        int[] lv = Street.profile(raw, from.level[s], Math.max(2, cfg.minRun()));
        lv[0] = from.level[s];
        int ok = 0, wet = 0;
        for (int i = 0; i < len; i++) {
            if (Math.abs(raw[i] - lv[i]) > 4) {
                break;
            }
            wet = p.hf.water(x + d.getStepX() * i, z + d.getStepZ() * i) != HeightField.DRY ? wet + 1 : 0;
            if (wet > 14) {
                ok = i - wet;
                break;
            }
            ok = i + 1 - wet;
        }
        if (ok < 12) {
            return null;
        }
        Street st = new Street(kind, d, x, z, ok, cfg.width());
        System.arraycopy(lv, 0, st.level, 0, ok);
        // ゆるい蛇行
        double ph = p.rand.nextDouble() * 6, amp = 1.2 + p.rand.nextDouble();
        for (int i = 6; i < ok; i++) {
            int c = (int) Math.round(Math.sin(ph + i * 0.16) * amp - Math.sin(ph + 6 * 0.16) * amp);
            st.c[i] = Math.clamp(c, st.c[i - 1] - 1, st.c[i - 1] + 1);
        }
        pave(st, cfg);
        p.streets.add(st);
        return st;
    }

    /** 隣り合う横丁の先をつなぐ裏通り。町が袋小路だらけにならず、ぐるりと回れる */
    private void lane(Street a, Street b, int side, Settlement.Street cfg) {
        int reach = Math.min(a.len(), b.len());
        for (int off = Math.min(reach - 3, 30); off >= 20; off -= 2) {
            // a の横(大通りの奥側)から、大通りと同じ向きに b の横まで
            Direction d = main.dir;
            int t = side > 0 ? -1 : 1, ax = a.wx(off, a.edge(off, t)), az = a.wz(off, a.edge(off, t));
            int len = 0;
            while (len < 60 && g.occ(ax + d.getStepX() * len, az + d.getStepZ() * len) == SiteGrid.FREE) {
                len++;
            }
            int ex = ax + d.getStepX() * len, ez = az + d.getStepZ() * len;
            if (len < 10 || len >= 60 || g.occ(ex, ez) != SiteGrid.STREET) {
                continue;
            }
            int from = a.level[off], to = g.top[g.at(ex, ez)];
            if (Math.abs(from - to) > len - 2) {
                continue;
            }
            double[] raw = new double[len];
            boolean bad = false;
            for (int i = 0; i < len; i++) {
                int px = ax + d.getStepX() * i, pz = az + d.getStepZ() * i;
                raw[i] = p.hf.height(px, pz);
                bad |= p.hf.water(px, pz) != HeightField.DRY;
            }
            int[] lv = Street.profile(raw, from, 4);
            lv[0] = from;
            for (int i = 0; i < len && !bad; i++) {
                int left = len - 1 - i;
                lv[i] = Math.clamp(lv[i], to - left, to + left);
                if (i > 0) {
                    lv[i] = Math.clamp(lv[i], lv[i - 1] - 1, lv[i - 1] + 1);
                }
                bad = Math.abs(lv[i] - raw[i]) > 5;
            }
            if (bad) {
                continue;
            }
            Street st = new Street("lane", d, ax, az, len, Math.max(2, cfg.width() - 1));
            System.arraycopy(lv, 0, st.level, 0, len);
            pave(st, cfg);
            p.streets.add(st);
            return;
        }
    }

    // ------------------------------------------------------------------ 区画

    private void mark(ResourceLocation rl, Rect r) {
        used.computeIfAbsent(rl, k -> new ArrayList<>()).add(new int[] {r.cx(), r.cz()});
    }

    /** 同じ建物がすぐ近くに並んでいないか */
    private boolean tooClose(ResourceLocation rl, Rect r, int dist) {
        for (int[] q : used.getOrDefault(rl, List.of())) {
            if (Math.abs(q[0] - r.cx()) + Math.abs(q[1] - r.cz()) < dist) {
                return true;
            }
        }
        return false;
    }

    private void required(List<Front> fronts) {
        List<Settlement.Lot> need = new ArrayList<>();
        for (Settlement.Lot l : def.lots()) {
            if (l.required() > 0 && !l.zone().contains("gate") && !l.zone().contains("terminus") && !l.zone().contains("outskirts")) {
                need.add(l);
            }
        }
        // 間口の広い建物から先に良い場所を取る。広場に面したい物と、里に一つしか無い物は優先する
        need.sort(Comparator.comparingInt(l -> {
            Building b = p.building(l.buildings().getFirst());
            return -(b.lot().width() + b.sideOverhang() * 2 + (l.zone().getFirst().equals("plaza") ? 8 : 0) + (l.max() == 1 ? 6 : 0));
        }));
        for (Settlement.Lot l : need) {
            for (int i = 0; i < l.required(); i++) {
                ResourceLocation rl = l.buildings().get((counts.getOrDefault(l, 0) + (int) (p.rand.nextFloat() * l.buildings().size())) % l.buildings().size());
                Building b = p.building(rl);
                boolean done = false;
                // 条件をゆるめながら探す。最後は、決められた通り以外の空きも使う（店が無い里より、横丁にある里の方がいい）
                for (int relax = 0; relax < 5 && !done; relax++) {
                    for (String zone : relax < 3 ? l.zone() : ANYWHERE) {
                        if (done = requiredIn(l, rl, b, zone, fronts, relax)) {
                            break;
                        }
                    }
                }
                if (!done) {
                    dev.kiso.ninkai.Ninkai.LOG.debug("集落 {}: 必須の建物 {} を置けなかった", p.id, rl);
                }
            }
        }
    }

    private boolean requiredIn(Settlement.Lot l, ResourceLocation rl, Building b, String zone, List<Front> fronts, int relax) {
        if (zone.equals("end")) {
            for (Street st : p.streets) {
                if (st.kind.equals("side") && atEnd(st, l, rl, b, relax * 2)) {
                    return true;
                }
            }
            return false;
        }
        List<int[]> cand = new ArrayList<>();
        for (int f = 0; f < fronts.size(); f++) {
            Front fr = fronts.get(f);
            boolean plaza = zone.equals("plaza");
            if (!(plaza ? fr.st == main : fr.zone.equals(zone))) {
                continue;
            }
            // 空きの両端にだけ寄せて置く。真ん中に置くと、両脇に何も建たない半端な隙間が残る
            int n = fr.st.len() - b.lot().width() + 1;
            boolean before = false;
            for (int s = 0; s < n; s++) {
                boolean here = fit(fr, s, rl, b, l, relax * 2) != null;
                boolean last = here && (s + 1 >= n || fit(fr, s + 1, rl, b, l, relax * 2) == null);
                if (here && (!before || last)) {
                    int mid = s + b.lot().width() / 2, d = fr.st == main ? Math.abs(mid - s0) : 40 + s;
                    if (!plaza || d <= def.layout().plaza().map(pl -> pl.length() / 2 + 4).orElse(20)) {
                        cand.add(new int[] {f, s, d + p.rand.nextInt(zone.equals("main") ? 40 : 30)});
                    }
                }
                before = here;
            }
        }
        cand.sort(Comparator.comparingInt(c -> c[2]));
        for (int[] c : cand) {
            Placement q = fit(fronts.get(c[0]), c[1], rl, b, l, relax * 2);
            if (q != null) {
                commit(fronts.get(c[0]), c[1], q, l);
                return true;
            }
        }
        return false;
    }

    /** 通りの s 番目から敷地を取れるか調べ、置き方を返す */
    private Placement fit(Front f, int s, ResourceLocation rl, Building b, Settlement.Lot l, int slack) {
        Street st = f.st;
        int w = b.lot().width(), d = b.lot().depth(), over = b.sideOverhang();
        if (s < 0 || s + w > st.len()) {
            return null;
        }
        int e = f.side > 0 ? Integer.MIN_VALUE : Integer.MAX_VALUE, h0 = st.hi[s] - st.lo[s];
        for (int i = s; i < s + w; i++) {
            if (st.bridge[i] || st.hi[i] - st.lo[i] != h0) {
                return null;       // 広場の縁をまたぐ区画は作らない
            }
            e = f.side > 0 ? Math.max(e, st.edge(i, 1)) : Math.min(e, st.edge(i, -1));
        }
        int mid = s + w / 2;
        int t0 = e, t1 = e + f.side * (d - 1);
        Rect r = Rect.of(st.wx(s, t0), st.wz(s, t0), st.wx(s + w - 1, t1), st.wz(s + w - 1, t1));
        // 軒の分だけ隣から離す
        Rect need = Rect.of(st.wx(s - over, t0), st.wz(s - over, t0), st.wx(s + w - 1 + over, t1 + f.side), st.wz(s + w - 1 + over, t1 + f.side));
        if (beforeGate(r) || !g.free(need, SiteGrid.YARD) || Math.hypot(r.cx() - p.centre.getX(), r.cz() - p.centre.getZ()) > R - 4) {
            return null;
        }
        Direction front = f.side > 0 ? st.right.getOpposite() : st.right;
        boolean mirror = l.mirror() && p.rand.nextBoolean();
        Placement q = Placement.at(rl, b, front, mirror, r.x0(), r.z0(), 0, Map.of(), f.zone);
        // 玄関先の通りの段に床を合わせる
        int dx = q.wx(b.door(), b.lot().z1()), dz = q.wz(b.door(), b.lot().z1());
        int ds = Math.clamp((dx - st.x) * st.dir.getStepX() + (dz - st.z) * st.dir.getStepZ(), s, s + w - 1);
        int y = st.level[ds], hi = y;
        for (int i = s; i < s + w; i++) {
            hi = Math.max(hi, st.level[i]);
        }
        if (hi - y > (slack < 8 ? 1 : 2)) {
            return null;
        }
        int[] v = g.survey(r);
        if (b.foundation() == Building.Foundation.PAD) {
            if (v[1] - y > def.terrain().maxCut() + slack || y - v[0] > def.terrain().maxFill() + slack || v[3] > 15 + slack * 5) {
                return null;
            }
        } else if (b.foundation() == Building.Foundation.STILT && (v[1] - y > 2 || y - v[0] < 2)) {
            return null;           // 高床は斜面や水辺でこそ映える
        }
        return q.withGround(y);
    }

    private void commit(Front f, int s, Placement q, Settlement.Lot l) {
        Street st = f.st;
        q = new Placement(q.id(), q.b(), q.rot(), q.mirror(), q.ox(), q.oy(), q.oz(), p.swap(l.swap()), q.zone());
        p.put(q);
        mark(q.id(), q.lot());
        counts.merge(l, 1, Integer::sum);
        int w = q.b().lot().width(), y = q.floor() - 1;
        // 通りと敷地の間のすき間を舗装し、玄関の前に段差があれば石段を置く
        for (int i = s; i < s + w; i++) {
            Rect lot = q.lot();
            for (int k = 0; k < 6; k++) {
                int t = st.edge(i, f.side) + f.side * k, x = st.wx(i, t), z = st.wz(i, t);
                if (lot.contains(x, z)) {
                    break;
                }
                if (g.occ(x, z) == SiteGrid.FREE || g.occ(x, z) == SiteGrid.YARD) {
                    g.fix(x, z, st.level[i], g.mat("yard"), SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, SiteGrid.YARD);
                }
            }
        }
        if (!q.b().roles().isEmpty()) {
            Direction fr = q.dir(Direction.SOUTH);
            int dx = q.wx(q.b().door(), q.b().lot().z1()) + fr.getStepX(), dz = q.wz(q.b().door(), q.b().lot().z1()) + fr.getStepZ();
            for (String role : q.b().roles()) {
                p.points.putIfAbsent(role, new BlockPos(dx, y + 1, dz));
            }
            p.basho.add(new Basho("kado", new BlockPos(dx, y + 1, dz), fr.getOpposite()));
        }
    }

    private void endLots(List<Street> sides) {
        List<Settlement.Lot> ends = def.lots().stream().filter(l -> l.zone().contains("end")).toList();
        if (ends.isEmpty()) {
            return;
        }
        for (Street st : sides) {
            for (int tries = 0; tries < 6; tries++) {
                Settlement.Lot l = p.any(ends);
                if (counts.getOrDefault(l, 0) >= l.max()) {
                    continue;
                }
                ResourceLocation rl = p.any(l.buildings());
                if (atEnd(st, l, rl, p.building(rl), 0)) {
                    break;
                }
            }
        }
    }

    /** 横丁の突き当たりに建てる。置けなければ false */
    private boolean atEnd(Street st, Settlement.Lot l, ResourceLocation rl, Building b, int slack) {
        int e = st.len() - 1, s = e + 1 + b.lot().depth() / 2;
        Placement q = Placement.centered(rl, b, st.dir.getOpposite(), l.mirror() && p.rand.nextBoolean(), st.x + st.dir.getStepX() * s + st.right.getStepX() * st.c[e],
            st.z + st.dir.getStepZ() * s + st.right.getStepZ() * st.c[e], st.level[e], p.swap(l.swap()), "end");
        Rect lot = q.lot();
        if (beforeGate(lot) || !lot.grow(1).inside(g.area()) || !g.free(lot.grow(1), SiteGrid.STREET) || !g.free(lot, SiteGrid.YARD) || tooClose(rl, lot, 30)) {
            return false;
        }
        int[] v = g.survey(lot);
        if (b.foundation() == Building.Foundation.STILT ? v[1] > st.level[e] + 1 || st.level[e] - v[0] < 2
            : v[1] - st.level[e] > def.terrain().maxCut() + slack || st.level[e] - v[0] > def.terrain().maxFill() + slack || v[3] > 15 + slack * 5) {
            return false;
        }
        p.put(q);
        mark(rl, lot);
        counts.merge(l, 1, Integer::sum);
        return true;
    }

    private void fill(Front f) {
        int s = f.st == main ? 1 : 2;
        List<Settlement.Lot> pool = def.lots().stream().filter(l -> l.weight() > 0 && l.zone().contains(f.zone)).toList();
        if (pool.isEmpty()) {
            return;
        }
        while (s < f.st.len() - 5) {
            Placement q = null;
            Settlement.Lot chosen = null;
            for (int tries = 0; tries < 10 && q == null; tries++) {
                Settlement.Lot l = weighted(pool);
                if (l == null) {
                    return;
                }
                ResourceLocation rl = p.any(l.buildings());
                Building b = p.building(rl);
                int over = b.sideOverhang();
                q = fit(f, s + over, rl, b, l, 0);
                if (q != null && tooClose(rl, q.lot(), tries < 7 ? 34 : 16)) {
                    q = null;
                }
                chosen = l;
            }
            if (q == null) {
                s++;
                continue;
            }
            int over = q.b().sideOverhang();
            commit(f, s + over, q, chosen);
            // 時々、家の間に路地を空ける
            s += q.b().lot().width() + over * 2 + (p.rand.nextInt(4) == 0 ? 2 : 0);
        }
    }

    private Settlement.Lot weighted(List<Settlement.Lot> pool) {
        int total = 0;
        for (Settlement.Lot l : pool) {
            total += counts.getOrDefault(l, 0) < l.max() ? l.weight() : 0;
        }
        if (total == 0) {
            return null;
        }
        int t = p.rand.nextInt(total);
        for (Settlement.Lot l : pool) {
            t -= counts.getOrDefault(l, 0) < l.max() ? l.weight() : 0;
            if (t < 0) {
                return l;
            }
        }
        return null;
    }
}
