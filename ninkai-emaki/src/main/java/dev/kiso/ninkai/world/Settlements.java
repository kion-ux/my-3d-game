package dev.kiso.ninkai.world;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 次元ごとの集落の台帳。「今どの里にいるか」はチャンク索引で引くので毎tick呼んでよい。
 *
 * <pre>{@code
 * Settlements.at(level, player.blockPosition()).ifPresent(s -> title(s.name()));
 * Settlements.get(level).nearest(pos, s -> s.kind().equals("hidden_village"));
 * }</pre>
 */
public final class Settlements extends SavedData {
    private static final String ID = "ninkai_settlements";
    private final Map<Long, SettlementRecord> all = new LinkedHashMap<>();
    private final Long2ObjectOpenHashMap<List<SettlementRecord>> index = new Long2ObjectOpenHashMap<>();

    public static Settlements get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Settlements::new, Settlements::load), ID);
    }

    /** その場所の集落。重なる場合は中心に近い方 */
    public static Optional<SettlementRecord> at(ServerLevel level, BlockPos p) { return get(level).at(p); }

    public Optional<SettlementRecord> at(BlockPos p) {
        SettlementRecord best = null;
        for (SettlementRecord r : index.getOrDefault(ChunkPos.asLong(p), List.of())) {
            if (r.contains(p) && (best == null || r.centre().distSqr(p) < best.centre().distSqr(p))) {
                best = r;
            }
        }
        return Optional.ofNullable(best);
    }

    /** 地形保護の範囲か */
    public boolean guarded(BlockPos p) { return at(p).map(SettlementRecord::guard).orElse(false); }

    public Optional<SettlementRecord> nearest(BlockPos p, Predicate<SettlementRecord> test) {
        return all.values().stream().filter(test).min(java.util.Comparator.comparingDouble(r -> r.centre().distSqr(p)));
    }

    public Collection<SettlementRecord> all() { return Collections.unmodifiableCollection(all.values()); }

    /** 生成時に呼ばれる。同じ場所は1回だけ */
    public void add(SettlementRecord r) {
        if (all.putIfAbsent(r.key(), r) == null) {
            index(r);
            setDirty();
        }
    }

    private void index(SettlementRecord r) {
        int x = r.centre().getX(), z = r.centre().getZ(), d = r.radius();
        for (int cx = x - d >> 4; cx <= x + d >> 4; cx++) {
            for (int cz = z - d >> 4; cz <= z + d >> 4; cz++) {
                index.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> new ArrayList<>(1)).add(r);
            }
        }
    }

    private static Settlements load(CompoundTag t, HolderLookup.Provider reg) {
        Settlements s = new Settlements();
        ListTag l = t.getList("list", 10);
        for (int i = 0; i < l.size(); i++) {
            SettlementRecord r = SettlementRecord.load(l.getCompound(i));
            s.all.put(r.key(), r);
            s.index(r);
        }
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        ListTag l = new ListTag();
        all.values().forEach(r -> l.add(r.save()));
        t.put("list", l);
        return t;
    }
}
