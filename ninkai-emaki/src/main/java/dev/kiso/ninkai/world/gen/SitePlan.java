package dev.kiso.ninkai.world.gen;

import dev.kiso.ninkai.world.data.Basho;
import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.Rect;
import dev.kiso.ninkai.world.data.Settlement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/** 計画中の集落1つ分の状態。町並み(TownPlanner)と単体(SinglePlanner)が共用する。 */
public final class SitePlan {
    public final ResourceLocation id;
    public final Settlement def;
    public final RandomSource rand;
    public final HeightField hf;
    public final SiteGrid grid;
    public final BlockPos centre;
    public final List<Street> streets = new ArrayList<>();
    public final List<Placement> placed = new ArrayList<>();
    public final List<Bridge> bridges = new ArrayList<>();
    public final List<WallRun> walls = new ArrayList<>();
    public final List<Rope> ropes = new ArrayList<>();
    /** 任務やNPCが使う地点(gate, plaza, hall …) */
    public final Map<String, BlockPos> points = new LinkedHashMap<>();
    /** 腰かける・拝むなど、人が何かをする場所 */
    public final List<Basho> basho = new ArrayList<>();
    /** 門の通り芯(大通りの向きの座標)。塀はこの線で門につながり、これより手前には何も建てない。塀の無い集落では {@link #NO_GATE} */
    public int gateLine = NO_GATE;
    public static final int NO_GATE = Integer.MIN_VALUE;
    private final Registry<Building> buildings;
    private final Map<String, Integer> lastSwap = new HashMap<>();

    /** 橋: from から dir へ len マス、幅 width。両岸の段は y0,y1 */
    public record Bridge(int x, int z, net.minecraft.core.Direction dir, int len, int lo, int hi, int y0, int y1) {}

    /** 塀の1続き。levels は1マスごとの地面の段。out=外の方角 */
    public record WallRun(int x, int z, net.minecraft.core.Direction dir, net.minecraft.core.Direction out, int[] levels) {}

    public record Rope(BlockPos a, BlockPos b, String style) {}

    public SitePlan(ResourceLocation id, Settlement def, RegistryAccess access, RandomSource rand, HeightField hf, BlockPos centre) {
        this.id = id;
        this.def = def;
        this.rand = rand;
        this.hf = hf;
        this.centre = centre;
        this.grid = new SiteGrid(hf, centre.getX(), centre.getZ(), def.terrain().radius());
        this.buildings = access.registryOrThrow(Building.REGISTRY);
    }

    public Building building(ResourceLocation rl) {
        Building b = buildings.get(rl);
        if (b == null) {
            throw new IllegalStateException("建物が見つからない: " + rl + " (集落 " + id + ")");
        }
        return b;
    }

    public <T> T any(List<T> l) { return l.get(rand.nextInt(l.size())); }

    /** 色替えを引く。同じ組は続けて同じ色にならない(隣り合う屋根の色を変えるため) */
    public Map<String, String> swap(List<String> groups) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String g : groups) {
            List<Settlement.Swap> l = def.swaps().getOrDefault(g, List.of());
            if (l.isEmpty()) {
                continue;
            }
            int last = lastSwap.getOrDefault(g, -1), total = 0, pick = -1;
            for (int i = 0; i < l.size(); i++) {
                total += i == last && l.size() > 1 ? 0 : l.get(i).weight();
            }
            int t = total > 0 ? rand.nextInt(total) : 0;
            for (int i = 0; i < l.size() && pick < 0; i++) {
                t -= i == last && l.size() > 1 ? 0 : l.get(i).weight();
                if (t < 0) {
                    pick = i;
                }
            }
            pick = Math.max(pick, 0);
            lastSwap.put(g, pick);
            out.putAll(l.get(pick).map());
        }
        return out;
    }

    /** 建物を確定する。敷地を均し、周囲1マスの犬走りをとる */
    public void put(Placement p) {
        placed.add(p);
        p.b().points().forEach((kind, l) -> l.forEach(q -> basho.add(new Basho(kind, p.pos(q.at()), p.dir(q.face())))));
        Rect lot = p.lot();
        int ground = p.floor() - 1;
        short who = (short) (SiteGrid.LOT + placed.size());
        if (p.b().foundation() == Building.Foundation.PAD) {
            byte yard = grid.mat("yard");
            Rect g = lot.grow(1);
            for (int x = g.x0(); x <= g.x1(); x++) {
                for (int z = g.z0(); z <= g.z1(); z++) {
                    boolean in = lot.contains(x, z);
                    if (in || grid.occ(x, z) == SiteGrid.FREE) {
                        grid.fix(x, z, ground, yard, SiteGrid.NOVEG | SiteGrid.CLEAR | SiteGrid.BUILT, in ? who : SiteGrid.YARD);
                    }
                }
            }
        } else {
            int keep = p.b().foundation() == Building.Foundation.STILT ? SiteGrid.NOVEG | SiteGrid.CLEAR : SiteGrid.NOVEG;
            for (int x = lot.x0(); x <= lot.x1(); x++) {
                for (int z = lot.z0(); z <= lot.z1(); z++) {
                    if (grid.in(x, z)) {
                        int k = grid.at(x, z);
                        grid.occ[k] = who;
                        grid.flag[k] |= (byte) keep;
                        // 高床でも、斜面が床より高い所だけは削る
                        if (p.b().foundation() == Building.Foundation.STILT && grid.nat[k] >= p.floor()) {
                            grid.fix(x, z, p.floor() - 1, (byte) 0, keep | SiteGrid.BUILT, who);
                        }
                    }
                }
            }
        }
    }
}
