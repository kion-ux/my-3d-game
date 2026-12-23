package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.Rect;
import dev.kiso.ninkai.world.data.Settlement;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** 単体の名所・野営・砦: 主な建物を1つ、参道、周りの小屋。 */
public final class SinglePlanner {
    private final SitePlan p;
    private final SiteGrid g;
    private final Settlement def;

    public SinglePlanner(SitePlan p) {
        this.p = p;
        this.g = p.grid;
        this.def = p.def;
    }

    public boolean plan() {
        Settlement.Lot l = def.lots().getFirst();
        ResourceLocation rl = p.any(l.buildings());
        Building b = p.building(rl);
        int cx = p.centre.getX(), cz = p.centre.getZ();
        Direction front = Direction.SOUTH;
        double best = -1e9;
        // 参道の先が低く、なだらかな向きを正面にする
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int reach = b.lot().depth() / 2 + def.layout().approach().map(a -> a.length().max()).orElse(10);
            double h0 = p.hf.height(cx, cz), prev = h0, bump = 0, score = p.rand.nextDouble();
            for (int s = b.lot().depth() / 2; s <= reach; s += 4) {
                int x = cx + d.getStepX() * s, z = cz + d.getStepZ() * s;
                double h = p.hf.height(x, z);
                bump += Math.abs(h - prev);
                score -= p.hf.water(x, z) != HeightField.DRY ? 3 : 0;
                prev = h;
            }
            score += Math.clamp(h0 - prev, -4, 8) * 0.6 - bump * 0.4;
            if (score > best) {
                best = score;
                front = d;
            }
        }
        Placement q = Placement.centered(rl, b, front, l.mirror() && p.rand.nextBoolean(), cx, cz, 0, p.swap(l.swap()), "main");
        int[] v = g.survey(q.lot());
        if (b.foundation() == Building.Foundation.PAD && (v[1] - v[2] > def.terrain().maxCut() || v[2] - v[0] > def.terrain().maxFill() || v[3] > def.terrain().maxWater() * 100)) {
            return false;
        }
        q = q.withGround(v[2]);
        p.put(q);
        p.points.put("main", new BlockPos(cx, v[2] + 1, cz));
        Placement hall = q;
        def.layout().approach().ifPresent(a -> approach(a, hall));
        for (Settlement.Satellite s : def.layout().satellites()) {
            satellites(s, hall);
        }
        new SiteDressing(p).finish();
        return true;
    }

    private void approach(Settlement.Approach a, Placement hall) {
        Direction d = hall.dir(Direction.SOUTH);
        Rect lot = hall.b().lot();
        int x = hall.wx(hall.b().door(), lot.z1()) + d.getStepX(), z = hall.wz(hall.b().door(), lot.z1()) + d.getStepZ();
        int len = a.length().pick(p.rand);
        while (len > 4 && !g.in(x + d.getStepX() * (len + 3), z + d.getStepZ() * (len + 3))) {
            len--;
        }
        Street st = new Street("approach", d, x, z, len, a.width());
        double[] raw = new double[len];
        for (int i = 0; i < len; i++) {
            int px = st.wx(i, 0), pz = st.wz(i, 0), w = p.hf.water(px, pz);
            raw[i] = w == HeightField.DRY ? p.hf.height(px, pz) : w + 1;
        }
        int ground = hall.floor() - 1;
        int[] lv = Street.profile(raw, ground, 5);
        System.arraycopy(lv, 0, st.level, 0, len);
        byte m = g.mat(a.mat());
        for (int s = 0; s < len; s++) {
            int up = s + 1 < len ? st.level[s + 1] - st.level[s] : 0, down = (s > 0 ? st.level[s - 1] : ground) - st.level[s];
            for (int t = st.lo[s] - 1; t <= st.hi[s] + 1; t++) {
                int px = st.wx(s, t), pz = st.wz(s, t);
                if (g.occ(px, pz) > SiteGrid.SHOULDER) {
                    continue;
                }
                boolean side = t < st.lo[s] || t > st.hi[s];
                g.fix(px, pz, st.level[s], side ? g.mat("shoulder") : m, SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, side ? SiteGrid.SHOULDER : SiteGrid.STREET);
                g.dec[g.at(px, pz)] = side ? 0 : up == 1 ? SiteGrid.dir(d) : down == 1 ? SiteGrid.dir(d.getOpposite()) : 0;
            }
        }
        p.streets.add(st);
        p.points.put("gate", new BlockPos(st.wx(len - 1, 0), st.level[len - 1] + 1, st.wz(len - 1, 0)));
        // 鳥居などをまたがせる。石段の途中は避ける
        if (!a.over().isEmpty()) {
            int n = 0;
            for (int s = len - 2; s > 3; s -= a.overEvery()) {
                int k = s;
                while (k > 1 && (g.dec[g.at(st.wx(k, 0), st.wz(k, 0))] != 0 || st.level[k] != st.level[k - 1])) {
                    k--;
                }
                ResourceLocation rl = a.over().get(Math.min(n++, a.over().size() - 1));
                p.placed.add(Placement.centered(rl, p.building(rl), d, false, st.wx(k, 0), st.wz(k, 0), st.level[k], Map.of(), "approach"));
            }
        }
        if (!a.along().isEmpty()) {
            int n = 0;
            for (int s = 3; s < len - 1; s += a.every()) {
                ResourceLocation rl = a.along().get(n++ % a.along().size());
                Building b = p.building(rl);
                for (int side : new int[] {1, -1}) {
                    int t = side * (Math.max(st.hi[s], -st.lo[s]) + 1 + b.lot().depth() / 2), px = st.wx(s, t), pz = st.wz(s, t);
                    if (g.occ(px, pz) <= SiteGrid.SHOULDER) {
                        Placement q = Placement.centered(rl, b, side > 0 ? st.right.getOpposite() : st.right, false, px, pz, st.level[s], Map.of(), "approach");
                        p.placed.add(q);
                        Rect r = q.lot();
                        for (int i = r.x0(); i <= r.x1(); i++) {
                            for (int j = r.z0(); j <= r.z1(); j++) {
                                g.fix(i, j, st.level[s], g.mat("shoulder"), SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, SiteGrid.PROP);
                            }
                        }
                    }
                }
            }
        }
    }

    private void satellites(Settlement.Satellite s, Placement hall) {
        int want = s.count().pick(p.rand), got = 0;
        List<ResourceLocation> l = s.buildings();
        for (int tries = 0; tries < want * 24 && got < want; tries++) {
            double a = p.rand.nextDouble() * Math.PI * 2, r = s.distance().min() + p.rand.nextDouble() * (s.distance().max() - s.distance().min());
            int x = p.centre.getX() + (int) Math.round(Math.cos(a) * r), z = p.centre.getZ() + (int) Math.round(Math.sin(a) * r);
            Direction to = Direction.getNearest(p.centre.getX() - x, 0, p.centre.getZ() - z);
            ResourceLocation rl = l.get((got + tries / 8) % l.size());
            Building b = p.building(rl);
            Placement q = Placement.centered(rl, b, s.face().equals("out") ? to.getOpposite() : to, p.rand.nextBoolean(), x, z, 0, Map.of(), "satellite");
            Rect lot = q.lot();
            if (!g.free(lot.grow(1 + b.sideOverhang()), SiteGrid.FREE)) {
                continue;
            }
            int[] v = g.survey(lot);
            if (v[1] - v[2] > def.terrain().maxCut() || v[2] - v[0] > def.terrain().maxFill() || v[3] > 10) {
                continue;
            }
            p.put(new Placement(q.id(), b, q.rot(), q.mirror(), q.ox(), q.oy(), q.oz(), p.swap(s.swap()), "satellite").withGround(v[2]));
            got++;
        }
    }
}
