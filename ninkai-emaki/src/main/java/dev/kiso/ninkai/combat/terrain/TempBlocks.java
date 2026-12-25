package dev.kiso.ninkai.combat.terrain;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.combat.net.RisePayload;
import dev.kiso.ninkai.fx.Fx;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;

/**
 * 「あとで元に戻る」ブロック変更の台帳。
 *
 * <p>台帳はチャンクの付属データとして、そのチャンクのブロックと同じファイルに同時に保存される。世界全体の保存データに
 * 書く方法だと、チャンクだけ保存された直後に落ちた時に穴が残るが、この形なら食い違いが起こらない。
 * 読み込み直されたチャンクの変更は、時間を待たずに戻す（離れた場所や再起動のあとに穴を見せない）。
 *
 * <p>同じ場所を何度変えても、覚えているのは最初の状態だけ。プレイヤーが後から置いた物は壊さない。
 */
public final class TempBlocks {
    /** クライアントに知らせるだけで、隣の形・落下・流体を動かさず、何も落とさない */
    static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    static final class Entry {
        final BlockState original;
        BlockState placed;
        long restoreAt;
        boolean raised;
        byte retries;

        Entry(BlockState original, BlockState placed, long restoreAt, boolean raised) {
            this.original = original;
            this.placed = placed;
            this.restoreAt = restoreAt;
            this.raised = raised;
        }
    }

    /** 1チャンク分の台帳 */
    static final class Ledger {
        final Long2ObjectOpenHashMap<Entry> entries = new Long2ObjectOpenHashMap<>();
        long nextDue = Long.MAX_VALUE;
    }

    static final IAttachmentSerializer<CompoundTag, Ledger> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public Ledger read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            Ledger l = new Ledger();
            var blocks = provider.lookupOrThrow(Registries.BLOCK);
            ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
            BlockState[] states = new BlockState[palette.size()];
            for (int i = 0; i < states.length; i++) states[i] = NbtUtils.readBlockState(blocks, palette.getCompound(i));
            long[] pos = tag.getLongArray("pos");
            int[] from = tag.getIntArray("original"), to = tag.getIntArray("placed");
            byte[] raised = tag.getByteArray("raised");
            for (int i = 0; i < pos.length && i < from.length && i < to.length; i++) {
                l.entries.put(pos[i], new Entry(states[from[i]], states[to[i]], 0, i < raised.length && raised[i] != 0));
            }
            l.nextDue = 0;
            return l;
        }

        @Nullable
        @Override
        public CompoundTag write(Ledger l, HolderLookup.Provider provider) {
            if (l.entries.isEmpty()) return null;
            Map<BlockState, Integer> index = new HashMap<>();
            ListTag palette = new ListTag();
            int n = l.entries.size(), i = 0;
            long[] pos = new long[n];
            int[] from = new int[n], to = new int[n];
            byte[] raised = new byte[n];
            for (Long2ObjectMap.Entry<Entry> e : l.entries.long2ObjectEntrySet()) {
                pos[i] = e.getLongKey();
                from[i] = id(index, palette, e.getValue().original);
                to[i] = id(index, palette, e.getValue().placed);
                raised[i++] = (byte) (e.getValue().raised ? 1 : 0);
            }
            CompoundTag tag = new CompoundTag();
            tag.put("palette", palette);
            tag.putLongArray("pos", pos);
            tag.putIntArray("original", from);
            tag.putIntArray("placed", to);
            tag.putByteArray("raised", raised);
            return tag;
        }

        private int id(Map<BlockState, Integer> index, ListTag palette, BlockState s) {
            return index.computeIfAbsent(s, k -> {
                palette.add(NbtUtils.writeBlockState(k));
                return palette.size() - 1;
            });
        }
    };

    /** {@code CombatInit} が登録する */
    static Supplier<AttachmentType<Ledger>> type;
    private static final Map<ServerLevel, Set<LevelChunk>> ACTIVE = WorldLeftovers.track(new WeakHashMap<>());

    private TempBlocks() {}

    public static void register(net.neoforged.neoforge.registries.DeferredRegister<AttachmentType<?>> reg) {
        type = reg.register("temp_blocks", () -> AttachmentType.builder(Ledger::new).serialize(SERIALIZER).build());
    }

    // ------------------------------------------------------------ 変更

    /** 一時的に変える。保護の確認は {@link Terrain} 側で済ませておくこと */
    static boolean put(ServerLevel level, BlockPos pos, BlockState state, long restoreAt, boolean raised) {
        LevelChunk chunk = level.getChunkAt(pos);
        BlockState now = chunk.getBlockState(pos);
        if (now == state) return false;
        Ledger l = chunk.getData(type);
        long key = pos.asLong();
        Entry e = l.entries.get(key);
        if (e != null && !untouched(level, pos, e, now)) e = null; // プレイヤーが置いた物 = 新しい「元の状態」
        if (e != null && e.original == state) {
            l.entries.remove(key); // 元の状態に戻す変更だった
        } else if (e == null) {
            l.entries.put(key, new Entry(now, state, restoreAt, raised));
        } else {
            e.placed = state;
            e.restoreAt = Math.max(e.restoreAt, restoreAt);
            e.raised = raised;
        }
        // 覆われた草は、戻る頃には枯れて土になっている。下の草も覚えておいて一緒に戻す
        BlockPos under = pos.below();
        BlockState turf = chunk.getBlockState(under);
        if (state.canOcclude() || !state.getFluidState().isEmpty()) {
            Entry below = l.entries.get(under.asLong());
            if (below != null) {
                if (soil(below.original)) below.restoreAt = Math.max(below.restoreAt, restoreAt);
            } else if (soil(turf) && !turf.is(Blocks.DIRT)) {
                l.entries.put(under.asLong(), new Entry(turf, turf, restoreAt, false));
            }
        }
        l.nextDue = Math.min(l.nextDue, restoreAt);
        level.setBlock(pos, state, QUIET);
        chunk.setUnsaved(true);
        ACTIVE.computeIfAbsent(level, k -> new HashSet<>()).add(chunk);
        return true;
    }

    /** 台帳の変更がまだそのまま残っているか（空気・水・火・草など、上に自然に来た物は無視する） */
    private static boolean untouched(ServerLevel level, BlockPos pos, Entry e, BlockState now) {
        return now == e.placed || now.isAir() || now.canBeReplaced() || !now.getFluidState().isEmpty() && now.liquid()
            || now.is(e.placed.getBlock()) && !now.hasBlockEntity() || soil(now) && soil(e.placed);
    }

    /** 置いた土に草が広がる、覆われた草が枯れる。時間とともにひとりでに入れ替わる物は同じとみなす */
    private static boolean soil(BlockState s) {
        return s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MYCELIUM) || s.is(Blocks.PODZOL);
    }

    @Nullable
    private static Entry entry(ServerLevel level, BlockPos pos) {
        if (!(level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) instanceof LevelChunk c)) return null;
        Ledger l = c.getExistingDataOrNull(type);
        return l == null ? null : l.entries.get(pos.asLong());
    }

    /** いま一時的に変わっている場所か */
    public static boolean isTemporary(ServerLevel level, BlockPos pos) {
        return entry(level, pos) != null;
    }

    /** 術が置いたブロックそのものか（壊しても何も落とさない） */
    static boolean isPlaced(ServerLevel level, BlockPos pos, BlockState now) {
        Entry e = entry(level, pos);
        return e != null && !now.isAir() && (now == e.placed || now.is(e.placed.getBlock()) || soil(now) && soil(e.placed)) && !e.original.is(now.getBlock());
    }

    /** 本来のブロック。変わっていなければ今のブロック */
    public static BlockState original(ServerLevel level, BlockPos pos) {
        Entry e = entry(level, pos);
        return e == null ? level.getBlockState(pos) : e.original;
    }

    public static int count(ServerLevel level) {
        int n = 0;
        for (LevelChunk c : ACTIVE.getOrDefault(level, Set.of())) {
            Ledger l = c.getExistingDataOrNull(type);
            if (l != null) n += l.entries.size();
        }
        return n;
    }

    /** 期限を待たずに戻す（術の解除・開発用）。box が null なら全部 */
    public static void restoreNow(ServerLevel level, @Nullable AABB box) {
        for (LevelChunk c : ACTIVE.getOrDefault(level, Set.of())) {
            Ledger l = c.getExistingDataOrNull(type);
            if (l == null) continue;
            for (Long2ObjectMap.Entry<Entry> e : l.entries.long2ObjectEntrySet()) {
                if (box == null || box.contains(Vec3.atCenterOf(BlockPos.of(e.getLongKey())))) e.getValue().restoreAt = 0;
            }
            l.nextDue = 0;
        }
    }

    // ------------------------------------------------------------ 復元

    private record Due(LevelChunk chunk, BlockPos pos, Entry entry) {}

    public static void tick(ServerLevel level, int budget) {
        Set<LevelChunk> active = ACTIVE.get(level);
        if (active == null || active.isEmpty()) return;
        long now = level.getGameTime();
        List<Due> due = null;
        for (var it = active.iterator(); it.hasNext(); ) {
            LevelChunk c = it.next();
            Ledger l = c.getExistingDataOrNull(type);
            if (l == null || l.entries.isEmpty()) {
                it.remove();
                continue;
            }
            if (l.nextDue > now) continue;
            long next = Long.MAX_VALUE;
            for (Long2ObjectMap.Entry<Entry> e : l.entries.long2ObjectEntrySet()) {
                if (e.getValue().restoreAt <= now) {
                    if (due == null) due = new ArrayList<>();
                    due.add(new Due(c, BlockPos.of(e.getLongKey()), e.getValue()));
                } else {
                    next = Math.min(next, e.getValue().restoreAt);
                }
            }
            l.nextDue = next;
        }
        if (due == null) return;
        // 下から順に。砂や扉の下半分、支えになるブロックが先に戻る
        due.sort(Comparator.<Due>comparingInt(d -> d.pos.getY()).thenComparingInt(d -> d.entry.original.isSolidRender(level, d.pos) ? 0 : 1));
        List<RisePayload.Cell> sinking = null;
        Vec3 sum = Vec3.ZERO;
        int n = 0;
        for (int i = 0; i < due.size(); i++) {
            Due d = due.get(i);
            Ledger l = d.chunk.getData(type);
            if (i >= budget) {
                l.nextDue = now;
                continue;
            }
            BlockState cur = d.chunk.getBlockState(d.pos);
            if (untouched(level, d.pos, d.entry, cur)) {
                if (!makeRoom(level, d.pos, d.entry)) {
                    d.entry.restoreAt = now + 20;
                    l.nextDue = Math.min(l.nextDue, d.entry.restoreAt);
                    continue;
                }
                if (d.entry.raised && cur == d.entry.placed) {
                    if (sinking == null) sinking = new ArrayList<>();
                    if (sinking.size() < 1500) sinking.add(new RisePayload.Cell(d.pos, cur));
                }
                level.setBlock(d.pos, d.entry.original, QUIET);
                wakeFluids(level, d.pos);
                sum = sum.add(Vec3.atCenterOf(d.pos));
                n++;
            }
            l.entries.remove(d.pos.asLong());
            d.chunk.setUnsaved(true);
        }
        if (sinking != null) RisePayload.sink(level, sinking);
        if (n > 0) {
            Vec3 c = sum.scale(1.0 / n);
            Fx.at(level, "core/restore", c).scale((float) Math.cbrt(n)).params(n).range(48).send();
        }
    }

    /** 戻すブロックの中に人がいたら上へ持ち上げる。天井で上がれなければ少し待つ */
    private static boolean makeRoom(ServerLevel level, BlockPos pos, Entry e) {
        VoxelShape shape = e.original.getCollisionShape(level, pos);
        if (shape.isEmpty()) return true;
        AABB box = shape.bounds().move(pos);
        for (LivingEntity who : level.getEntitiesOfClass(LivingEntity.class, box.deflate(0.01))) {
            if (who.noPhysics || who.isSpectator()) continue;
            double y = box.maxY;
            boolean moved = false;
            for (int i = 0; i < 4 && !moved; i++) {
                AABB to = who.getBoundingBox().move(0, y + i - who.getY(), 0);
                if (level.noCollision(who, to)) {
                    moveUp(who, y + i);
                    moved = true;
                }
            }
            if (!moved && e.retries++ < 30) return false;
        }
        return true;
    }

    static void moveUp(LivingEntity who, double y) {
        if (who instanceof ServerPlayer p) {
            // 向きは相対0で送り、視点がカクつかないようにする
            p.connection.teleport(p.getX(), y, p.getZ(), p.getYRot(), p.getXRot(), Set.of(
                net.minecraft.world.entity.RelativeMovement.X_ROT, net.minecraft.world.entity.RelativeMovement.Y_ROT));
        } else {
            who.teleportTo(who.getX(), y, who.getZ());
        }
        who.fallDistance = 0;
    }

    /** 穴へ流れ込んだ水や熔岩を、塞いだあとに引かせる */
    private static void wakeFluids(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            m.setWithOffset(pos, d);
            if (!level.isLoaded(m)) continue;
            FluidState f = level.getFluidState(m);
            if (!f.isEmpty() && !f.isSource()) level.scheduleTick(m.immutable(), f.getType(), f.getType().getTickDelay(level));
        }
    }

    // ------------------------------------------------------------ チャンクの出入り

    static void chunkLoaded(ServerLevel level, ChunkAccess chunk) {
        if (chunk instanceof LevelChunk c) {
            Ledger l = c.getExistingDataOrNull(type);
            if (l != null && !l.entries.isEmpty()) {
                // 周りのチャンクも揃ってから戻したいので、少しだけ間を置く
                l.nextDue = level.getGameTime() + 10;
                ACTIVE.computeIfAbsent(level, k -> new HashSet<>()).add(c);
            }
        }
    }

    static void chunkUnloaded(ServerLevel level, ChunkAccess chunk) {
        Set<LevelChunk> s = ACTIVE.get(level);
        if (s != null && chunk instanceof LevelChunk c) s.remove(c);
    }

    static void levelUnloaded(ServerLevel level) {
        ACTIVE.remove(level);
    }
}
