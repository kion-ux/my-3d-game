package dev.kiso.ninkai.world;

import dev.kiso.ninkai.world.data.Basho;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * 世界に実在する集落・名所の1件。
 *
 * @param structure 構造物のID(/locate で使う名前)
 * @param type      集落定義のID(ninkai:homura など)
 * @param kind      hidden_village / town / village / camp / fort / poi / boss
 * @param nameKey   名前の言語キー
 * @param village   隠れ里の短い名(homura など。里でなければ空)
 * @param guard     術で壊れた地形を必ず元へ戻す範囲か
 * @param points    主な地点。gate, plaza, hall と、建物の役(shop, inn …)
 * @param basho     人が何かをする場所(腰かけ・社の前・戸口 …)
 */
public record SettlementRecord(ResourceLocation structure, ResourceLocation type, String kind, String nameKey, String village, BlockPos centre, int radius,
                               boolean guard, Map<String, BlockPos> points, List<Basho> basho) {
    public Component name() { return Component.translatable(nameKey); }

    /** 水平距離で範囲内か。高さは、地下の巣や上空を除くため上下に余裕を持って見る */
    public boolean contains(BlockPos p) { return contains(p.getX(), p.getY(), p.getZ()); }

    public boolean contains(int x, int y, int z) {
        long dx = x - centre.getX(), dz = z - centre.getZ();
        return dx * dx + dz * dz <= (long) radius * radius && y > centre.getY() - 48 && y < centre.getY() + 80;
    }

    public long key() { return centre.asLong(); }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("structure", structure.toString());
        t.putString("type", type.toString());
        t.putString("kind", kind);
        t.putString("name", nameKey);
        t.putString("village", village);
        t.putLong("centre", centre.asLong());
        t.putInt("radius", radius);
        t.putBoolean("guard", guard);
        CompoundTag q = new CompoundTag();
        points.forEach((k, v) -> q.putLong(k, v.asLong()));
        t.put("points", q);
        t.put("basho", Basho.save(basho));
        return t;
    }

    static SettlementRecord load(CompoundTag t) {
        Map<String, BlockPos> points = new LinkedHashMap<>();
        CompoundTag q = t.getCompound("points");
        q.getAllKeys().forEach(k -> points.put(k, BlockPos.of(q.getLong(k))));
        return new SettlementRecord(ResourceLocation.parse(t.getString("structure")), ResourceLocation.parse(t.getString("type")), t.getString("kind"), t.getString("name"),
            t.getString("village"), BlockPos.of(t.getLong("centre")), t.getInt("radius"), t.getBoolean("guard"), points, Basho.load(t, "basho"));
    }
}
