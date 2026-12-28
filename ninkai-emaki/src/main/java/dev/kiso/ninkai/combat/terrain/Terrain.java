package dev.kiso.ninkai.combat.terrain;

import dev.kiso.ninkai.combat.WorldLeftovers;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.CombatConfig;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.net.DebrisPayload;
import dev.kiso.ninkai.combat.net.RisePayload;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.sato.Jumin;
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.world.Settlements;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 術による地形変化（サーバー側）。ブロックを直接書き換えず、必ずここを通す。
 *
 * <pre>{@code
 * Terrain.by(ctx).crater(pos, 5, 3);                                   // すり鉢の穴。破片が飛び、90秒で戻る
 * Terrain.by(ctx).cone(mouth, look, 14, 25);                           // 扇形に抉る
 * Terrain.by(ctx).cut(pos, normal, 9, 0.8);                            // 斬撃の跡（薄い円盤状の切れ目）
 * Terrain.by(ctx).trench(from, to, 3, 6);                              // 地割れ
 * Terrain.by(ctx).lasting(400).wall(pos, look, 7, 4, 1, Terrain::ground); // 土壁
 * Terrain.by(ctx).surface(pos, 8, Terrain.SNOW);                       // 地面を雪へ
 * Terrain.by(ctx).ignite(pos, 4, 0.4F);                                // 残り火
 * }</pre>
 *
 * 設定と gamerule {@code ninkaiTerrain} に従い、保護された場所・ブロックエンティティ・壊せない物には触れない。
 * 1tickの変更数には上限があり、中心から外へ広がるように処理される。
 */
public final class Terrain {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Ninkai.MOD_ID);
    /** 燃え広がらない残り火 */
    public static final DeferredBlock<JutsuFireBlock> FIRE = BLOCKS.registerBlock("jutsu_fire", JutsuFireBlock::new,
        net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(Blocks.FIRE).noLootTable().lightLevel(s -> 13));
    /** 風や波で簡単に飛ばされるブロック */
    public static final TagKey<Block> LIGHT = TagKey.create(Registries.BLOCK, NkId.of("light_blocks"));
    public static final GameRules.Key<GameRules.BooleanValue> RULE =
        GameRules.register("ninkaiTerrain", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));

    /** 地面の置き換え方。null を返すとその場所は変えない */
    @FunctionalInterface
    public interface Palette extends BiFunction<BlockState, RandomSource, BlockState> {}

    public static final Palette SNOW = (s, r) -> s.is(BlockTags.ICE) ? null : Blocks.SNOW_BLOCK.defaultBlockState();
    public static final Palette MUD = (s, r) -> r.nextInt(7) == 0 ? Blocks.PACKED_MUD.defaultBlockState() : Blocks.MUD.defaultBlockState();
    public static final Palette ASH = (s, r) -> r.nextInt(5) == 0 ? Blocks.BLACK_CONCRETE_POWDER.defaultBlockState() : Blocks.GRAY_CONCRETE_POWDER.defaultBlockState();
    public static final Palette SAND = (s, r) -> Blocks.SAND.defaultBlockState();
    /** 焼け焦げ。土は粗い土に、石は黒石に */
    public static final Palette SCORCHED = (s, r) -> s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) ? Blocks.COARSE_DIRT.defaultBlockState()
        : s.is(BlockTags.BASE_STONE_OVERWORLD) ? (r.nextInt(3) == 0 ? Blocks.BLACKSTONE : Blocks.BASALT).defaultBlockState() : null;
    /** 赤熱した跡 */
    public static final Palette MOLTEN = (s, r) -> r.nextInt(3) == 0 ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState();

    private static final Map<ServerLevel, Deque<Job>> JOBS = WorldLeftovers.track(new WeakHashMap<>());

    private record Op(BlockPos pos, @Nullable BlockState state, double order, boolean raised) {}

    private static final class Job {
        final Terrain spec;
        final List<Op> ops;
        int next;
        final List<DebrisPayload.Piece> debris = new ArrayList<>();
        final LongSet hung;
        Vec3 center;
        Vec3 debrisDir = Vec3.ZERO;
        int destroyed;
        @Nullable Palette lining;

        Job(Terrain spec, List<Op> ops, Vec3 center, LongSet hung) {
            this.spec = spec;
            this.ops = ops;
            this.center = center;
            this.hung = hung;
        }
    }

    private final ServerLevel level;
    @Nullable private final LivingEntity actor;
    private float strength = 30F;
    private int lasting = -1;
    private int delay;
    private int debris = 36;
    private float debrisSpeed = 0.55F;
    private double spread = 1.6;
    @Nullable private Palette lining;
    private boolean rim = true;
    private int riseTicks = 5;
    private double riseStagger = 0.8;
    @Nullable private Consumer<Integer> done;
    /** この変更のいちばん下の高さ */
    private int baseY;

    private Terrain(ServerLevel level, @Nullable LivingEntity actor) {
        this.level = level;
        this.actor = actor;
    }

    public static void register(net.neoforged.bus.api.IEventBus bus) {
        BLOCKS.register(bus);
    }

    // ------------------------------------------------------------ 設定

    public static Terrain by(JutsuContext ctx) {
        return new Terrain(ctx.level, ctx.caster);
    }

    public static Terrain by(ServerLevel level, @Nullable LivingEntity actor) {
        return new Terrain(level, actor);
    }

    /** 壊せる爆発耐性の上限。土0.5 石6 深層岩6 黒曜石1200。既定30 */
    public Terrain strength(float blastResistance) { this.strength = blastResistance; return this; }
    /** 元に戻るまでのtick（省略時は設定値） */
    public Terrain lasting(int ticks) { this.lasting = ticks; return this; }
    /** 始めるまでの遅れ */
    public Terrain delay(int ticks) { this.delay = ticks; return this; }
    /** 飛ばす破片の数（0で無し）と初速 */
    public Terrain debris(int count, float speed) { this.debris = count; this.debrisSpeed = speed; return this; }
    /** 1tickに中心から何ブロック外側へ進むか */
    public Terrain spreadSpeed(double blocksPerTick) { this.spread = blocksPerTick; return this; }
    /** 穴の内側の面を置き換える（焼け跡・熔けた跡など） */
    public Terrain lining(Palette p) { this.lining = p; return this; }
    /** 穴の縁に土を盛らない */
    public Terrain noRim() { this.rim = false; return this; }
    /** せり上がりにかけるtickと、中心から1ブロック離れるごとの遅れ */
    public Terrain rise(int ticks, double staggerPerBlock) { this.riseTicks = Math.max(1, ticks); this.riseStagger = staggerPerBlock; return this; }
    /** 終わった時に、変えたブロック数を受け取る */
    public Terrain then(Consumer<Integer> f) { this.done = f; return this; }

    /** この世界でいま有効な方式 */
    public static TerrainMode mode(ServerLevel level) {
        return level.getGameRules().getBoolean(RULE) ? CombatConfig.terrain() : TerrainMode.OFF;
    }

    /** この術者が地形を壊せるか */
    public boolean canDestroy() {
        if (mode(level) == TerrainMode.OFF || actor instanceof Jumin) return false; // 里の者は、自分の里を壊さない
        return actor == null || actor instanceof Player
            || CombatConfig.terrainByMobs() && net.neoforged.neoforge.event.EventHooks.canEntityGrief(level, actor);
    }

    private long restoreAt() {
        return level.getGameTime() + delay + (lasting > 0 ? lasting : CombatConfig.restoreTicks());
    }

    // ------------------------------------------------------------ 壊す

    /** すり鉢状の穴。depth は中心の深さ。地面の起伏に沿って掘る */
    public void crater(Vec3 center, double radius, double depth) {
        List<Op> ops = new ArrayList<>();
        int r = Mth.ceil(radius) + 1;
        int cx = Mth.floor(center.x), cy = Mth.floor(center.y), cz = Mth.floor(center.z);
        RandomSource rnd = RandomSource.create(BlockPos.asLong(cx, cy, cz));
        double wobble = rnd.nextDouble() * 6.28;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double x = cx + dx + 0.5 - center.x, z = cz + dz + 0.5 - center.z;
                double a = Math.atan2(z, x);
                // 真円に見えないよう、縁をゆるく波打たせる
                double edge = radius * (1 + 0.10 * Math.sin(a * 3 + wobble) + 0.07 * Math.sin(a * 7 - wobble * 2));
                double k = Math.sqrt(x * x + z * z) / edge;
                if (k > 1) continue;
                double bowl = depth * (1 - k * k) + (rnd.nextDouble() - 0.5) * 0.7;
                double sky = radius * 0.8 * Math.sqrt(1 - k * k) + 1;
                for (int y = Mth.floor(cy - bowl) + 1; y <= cy + sky; y++) {
                    ops.add(new Op(new BlockPos(cx + dx, y, cz + dz), null, Math.sqrt(x * x + z * z) + Math.max(0, cy - y) * 0.35, false));
                }
            }
        }
        if (rim && radius >= 2.5) rim(ops, center, radius, rnd);
        destroy(ops, center, Vec3.ZERO);
    }

    /** 縁に、掘り返された地面をまばらに盛る */
    private void rim(List<Op> ops, Vec3 center, double radius, RandomSource rnd) {
        int n = (int) (radius * 5);
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = radius * 1.05 + rnd.nextDouble() * 1.6;
            double x = center.x + Math.cos(a) * d, z = center.z + Math.sin(a) * d;
            double y = Targets.groundY(level, x, center.y, z, 4, 5);
            if (Double.isNaN(y)) continue;
            BlockPos top = BlockPos.containing(x, y - 0.05, z);
            BlockState s = ground(level, top);
            if (s.isCollisionShapeFullBlock(level, top)) ops.add(new Op(top.above(), s, d + 1, false));
        }
    }

    /** 球状に吹き飛ばす */
    public void blast(Vec3 center, double radius) {
        List<Op> ops = new ArrayList<>();
        int r = Mth.ceil(radius);
        BlockPos c = BlockPos.containing(center);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            double d = Vec3.atCenterOf(p).distanceTo(center);
            if (d <= radius - 0.3 + noise(p) * 0.9) ops.add(new Op(p.immutable(), null, d, false));
        }
        destroy(ops, center, Vec3.ZERO);
    }

    /** origin から dir へ、長さ length・半角 halfAngle（度）の円錐を抉る。根元 1.5 ブロックは残す */
    public void cone(Vec3 origin, Vec3 dir, double length, double halfAngle) {
        List<Op> ops = new ArrayList<>();
        Vec3 d = dir.normalize();
        double side = Math.sin(Math.toRadians(halfAngle)) * length + 1;
        AABB box = new AABB(origin, origin.add(d.scale(length))).inflate(side);
        double tan = Math.tan(Math.toRadians(halfAngle));
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            Vec3 v = Vec3.atCenterOf(p).subtract(origin);
            double along = v.dot(d);
            if (along < 1.5 || along > length) continue;
            double off = v.subtract(d.scale(along)).length();
            if (off <= along * tan + noise(p) * 0.8) ops.add(new Op(p.immutable(), null, along, false));
        }
        destroy(ops, origin.add(d.scale(length * 0.4)), d);
    }

    /** 斬撃の跡。center を中心に、normal に直角な半径 radius・厚さ thickness の円盤を消す */
    public void cut(Vec3 center, Vec3 normal, double radius, double thickness) {
        List<Op> ops = new ArrayList<>();
        Vec3 n = normal.normalize();
        int r = Mth.ceil(radius);
        BlockPos c = BlockPos.containing(center);
        // 軸に沿った薄い面でも必ず1ブロックは切れるように、最低の厚みを持たせる
        double half = Math.max(thickness * 0.5, 0.5 * (Math.abs(n.x) + Math.abs(n.y) + Math.abs(n.z)) * 0.99);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            Vec3 v = Vec3.atCenterOf(p).subtract(center);
            double off = v.dot(n);
            if (off > half || off <= -half || v.lengthSqr() > radius * radius) continue;
            ops.add(new Op(p.immutable(), null, v.length(), false));
        }
        destroy(ops, center, Vec3.ZERO);
    }

    /** 地割れ。from から to へ地表に沿って進む、幅 width・深さ depth の裂け目 */
    public void trench(Vec3 from, Vec3 to, double width, double depth) {
        List<Op> ops = new ArrayList<>();
        LongSet seen = new LongOpenHashSet();
        Vec3 flat = to.subtract(from).multiply(1, 0, 1);
        double len = flat.length();
        if (len < 0.5) return;
        Vec3 f = flat.scale(1 / len), s = new Vec3(-f.z, 0, f.x);
        double y = from.y;
        RandomSource rnd = level.random;
        double phase = rnd.nextDouble() * 6;
        for (double d = 0; d <= len; d += 0.5) {
            double t = d / len;
            double w = width * 0.5 * Math.min(1, Math.min(t, 1 - t) * 6 + 0.25);
            // ぎざぎざに蛇行させる
            double sway = Math.sin(d * 0.55 + phase) * 0.8 + Math.sin(d * 1.7 + phase) * 0.35;
            Vec3 mid = from.add(f.scale(d)).add(s.scale(sway));
            double g = Targets.groundY(level, mid.x, y + 0.2, mid.z, 4, 6);
            if (!Double.isNaN(g)) y = g;
            for (double u = -w; u <= w; u += 0.5) {
                double deep = depth * (1 - 0.6 * Math.abs(u) / Math.max(0.5, w)) + rnd.nextDouble();
                for (int k = -2; k < deep; k++) {
                    BlockPos p = BlockPos.containing(mid.x + s.x * u, y - 0.5 - k, mid.z + s.z * u);
                    if (seen.add(p.asLong())) ops.add(new Op(p, null, d + Math.max(0, k) * 0.2, false));
                }
            }
        }
        destroy(ops, from.add(flat.scale(0.5)), Vec3.ZERO);
    }

    /** 決まった道筋に沿う裂け目。path は地表の点の並び（1 ブロックほどの間隔）。両端は細る。{@link #spreadSpeed} で道筋に沿って開く速さを決める */
    public void rift(List<Vec3> path, double width, double depth) {
        List<Op> ops = new ArrayList<>();
        LongSet seen = new LongOpenHashSet();
        double run = 0;
        int n = path.size() - 1;
        for (int i = 0; i < n; i++) {
            Vec3 a = path.get(i), b = path.get(i + 1), way = b.subtract(a).multiply(1, 0, 1);
            double len = Math.max(0.01, way.length());
            Vec3 s = new Vec3(-way.z / len, 0, way.x / len);
            for (double k = 0; k < len; k += 0.4) {
                Vec3 mid = a.lerp(b, k / len);
                double t = (i + k / len) / n, w = width * 0.5 * Math.min(1, Math.min(t, 1 - t) * 5 + 0.3);
                for (double u = -w; u <= w; u += 0.4) {
                    double deep = depth * (1 - 0.65 * Math.pow(Math.abs(u) / Math.max(0.5, w), 2)) * Math.min(1, Math.min(t, 1 - t) * 6 + 0.35);
                    for (int y = -2; y < deep; y++) {
                        BlockPos p = BlockPos.containing(mid.x + s.x * u, mid.y - 0.5 - y, mid.z + s.z * u);
                        if (seen.add(p.asLong())) ops.add(new Op(p, null, run + k + Math.max(0, y) * 0.2, false));
                    }
                }
            }
            run += len;
        }
        destroy(ops, path.get(n / 2), Vec3.ZERO);
    }

    /** 草花や雪など、踏めない軽い物だけを消す */
    public void clearPlants(Vec3 center, double radius) {
        List<Op> ops = new ArrayList<>();
        int r = Mth.ceil(radius);
        BlockPos c = BlockPos.containing(center);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            double d = Vec3.atCenterOf(p).distanceTo(center);
            if (d <= radius && isLight(level.getBlockState(p))) ops.add(new Op(p.immutable(), null, d, false));
        }
        destroy(ops, center, Vec3.ZERO);
    }

    /** 波や突風が通った所の軽いブロックを push の向きへ飛ばす */
    public static void sweepLight(ServerLevel level, @Nullable LivingEntity actor, List<BlockPos> where, Vec3 push) {
        List<Op> ops = new ArrayList<>();
        for (BlockPos p : where) if (level.isLoaded(p) && isLight(level.getBlockState(p))) ops.add(new Op(p, null, 0, false));
        if (ops.isEmpty()) return;
        Terrain t = new Terrain(level, actor).debris(10, (float) push.length());
        t.destroy(ops, Vec3.atCenterOf(ops.get(ops.size() / 2).pos), push);
    }

    public static boolean isLight(BlockState s) {
        return !s.isAir() && !(s.getBlock() instanceof LiquidBlock) && (s.is(LIGHT) || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS)
            || s.canBeReplaced() && s.getFluidState().isEmpty());
    }

    private void destroy(List<Op> ops, Vec3 center, Vec3 dir) {
        if (!canDestroy() || ops.isEmpty()) return;
        submit(ops, center, dir);
    }

    // ------------------------------------------------------------ 置き換える・火

    /** 地表の1層を置き換える */
    public void surface(Vec3 center, double radius, Palette palette) {
        if (!canDestroy()) return;
        List<Op> ops = new ArrayList<>();
        RandomSource rnd = level.random;
        forGround(center, radius, (top, d) -> {
            if (d > radius - 1.5 && rnd.nextFloat() < (d - radius + 1.5) / 1.8) return; // 縁をまだらに
            BlockState now = level.getBlockState(top);
            if (!now.isCollisionShapeFullBlock(level, top) || now.is(BlockTags.LEAVES) || now.is(BlockTags.LOGS)) return;
            BlockState to = palette.apply(now, rnd);
            if (to != null && to != now) ops.add(new Op(top, to, d, false));
        });
        if (!ops.isEmpty()) submit(ops, center, Vec3.ZERO);
    }

    /** 塗る1マス。order の小さい順に、{@link #spreadSpeed} ブロックずつ進む。state が null ならそのブロックを消す */
    public record Dab(BlockPos pos, @Nullable BlockState state, double order) {}

    /** 場所ごとに決めたブロックで塗る（砂紋・絵・道など）。固い所だけを置き換え、あとで戻る */
    public void paint(Vec3 center, List<Dab> dabs) {
        if (!canDestroy() || dabs.isEmpty()) return;
        List<Op> ops = new ArrayList<>(dabs.size());
        for (Dab d : dabs) ops.add(new Op(d.pos, d.state, d.order, false));
        submit(ops, center, Vec3.ZERO);
    }

    /** 水面を凍らせて、上を歩けるようにする。時間が来れば水へ戻る */
    public void freeze(Vec3 center, double radius, BlockState ice) {
        if (!canDestroy()) return;
        List<Op> ops = new ArrayList<>();
        forGround(center, radius, (top, d) -> {
            BlockState now = level.getBlockState(top);
            if (now.getBlock() instanceof LiquidBlock && now.getFluidState().is(net.minecraft.tags.FluidTags.WATER) && now.getFluidState().isSource()) ops.add(new Op(top, ice, d, false));
        });
        if (!ops.isEmpty()) submit(ops, center, Vec3.ZERO);
    }

    /** 地面の上に薄い物（雪の層・絨毯など）を敷く */
    public void cover(Vec3 center, double radius, Palette palette) {
        if (!canDestroy()) return;
        List<Op> ops = new ArrayList<>();
        RandomSource rnd = level.random;
        forGround(center, radius, (top, d) -> {
            if (d > radius - 1.5 && rnd.nextFloat() < (d - radius + 1.5) / 1.8) return;
            BlockPos p = top.above();
            BlockState now = level.getBlockState(p);
            if (!now.canBeReplaced() || !now.getFluidState().isEmpty()) return;
            BlockState to = palette.apply(level.getBlockState(top), rnd);
            if (to != null && to.canSurvive(level, p)) ops.add(new Op(p, to, d, false));
        });
        if (!ops.isEmpty()) submit(ops, center, Vec3.ZERO);
    }

    /** 燃え広がらない残り火をまばらに置く。chance は1マスごとの確率。既定で6秒ほどで消える */
    public void ignite(Vec3 center, double radius, float chance) {
        if (!canDestroy()) return;
        List<Op> ops = new ArrayList<>();
        RandomSource rnd = level.random;
        forGround(center, radius, (top, d) -> {
            BlockPos p = top.above();
            if (rnd.nextFloat() > chance * (1 - 0.5 * d / radius)) return;
            BlockState now = level.getBlockState(p);
            if ((now.isAir() || now.canBeReplaced() && now.getFluidState().isEmpty()) && JutsuFireBlock.standable(level, top)) {
                ops.add(new Op(p, FIRE.get().defaultBlockState(), d, false));
            }
        });
        if (ops.isEmpty()) return;
        if (lasting <= 0) lasting = 120;
        submit(ops, center, Vec3.ZERO);
    }

    @FunctionalInterface
    private interface GroundVisitor {
        void visit(BlockPos top, double distance);
    }

    private void forGround(Vec3 center, double radius, GroundVisitor v) {
        int r = Mth.ceil(radius);
        int cx = Mth.floor(center.x), cz = Mth.floor(center.z);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius) continue;
                double y = Targets.groundY(level, cx + dx + 0.5, center.y + 0.2, cz + dz + 0.5, 4, 6);
                if (!Double.isNaN(y)) v.visit(BlockPos.containing(cx + dx, y - 0.01, cz + dz), d);
            }
        }
    }

    // ------------------------------------------------------------ 立ち上げる

    /** 高さごとのブロックを決める。base は立つ地面、i は下からの段（0始まり）、n は全体の段数 */
    @FunctionalInterface
    public interface Material {
        BlockState at(ServerLevel level, BlockPos base, int i, int n);
    }

    /** 足元の地面と同じ材質（草は土、砂は砂岩に） */
    public static BlockState ground(ServerLevel level, BlockPos base, int i, int n) {
        return ground(level, base);
    }

    static BlockState ground(ServerLevel level, BlockPos p) {
        BlockState s = TempBlocks.original(level, p);
        if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND)) return Blocks.DIRT.defaultBlockState();
        if (s.is(Blocks.SAND)) return Blocks.SANDSTONE.defaultBlockState();
        if (s.is(Blocks.RED_SAND)) return Blocks.RED_SANDSTONE.defaultBlockState();
        if (s.is(Blocks.GRAVEL) || s.getBlock() instanceof FallingBlock) return Blocks.COBBLESTONE.defaultBlockState();
        if (s.hasBlockEntity() || !s.isCollisionShapeFullBlock(level, p) || s.getDestroySpeed(level, p) < 0) return Blocks.STONE.defaultBlockState();
        return s;
    }

    public static Material of(BlockState... states) {
        return (l, b, i, n) -> states[Math.floorMod(b.getX() * 31 + b.getZ() * 17 + i * 7, states.length)];
    }

    /** 1本の柱の設計。height は段数、delay は自分の前に待つtick */
    public record Post(BlockPos base, int height, int delay) {}

    /**
     * 地面から柱の集まりをせり上げる。上に立っている者は持ち上がる。
     * @param posts base は「立つ地面のブロック」（その1つ上から生える）
     */
    public void raise(List<Post> posts, Material material) {
        List<RisePayload.Column> columns = new ArrayList<>();
        List<Post> real = new ArrayList<>();
        for (Post post : posts) {
            BlockState[] s = new BlockState[post.height];
            int n = 0;
            for (; n < s.length; n++) {
                BlockPos p = post.base.above(n + 1);
                if (!level.isLoaded(p) || level.isOutsideBuildHeight(p)) break;
                BlockState now = level.getBlockState(p);
                if (!(now.isAir() || now.canBeReplaced() || isLight(now)) || now.hasBlockEntity() || TerrainGuard.isProtected(level, p, actor)) break;
                s[n] = material.at(level, post.base, n, post.height);
            }
            if (n == 0) continue;
            columns.add(new RisePayload.Column(post.base.above(), post.delay, java.util.Arrays.copyOf(s, n)));
            real.add(new Post(post.base, n, post.delay));
        }
        if (columns.isEmpty()) return;
        long until = restoreAt();
        Later.run(level, delay, () -> {
            RisePayload.rise(level, columns, riseTicks);
            for (int i = 0; i < columns.size(); i++) {
                RisePayload.Column c = columns.get(i);
                Later.run(level, c.delay() + riseTicks, () -> settle(c, until));
            }
        });
    }

    /** せり上がり切った列に本物のブロックを置く */
    private void settle(RisePayload.Column c, long until) {
        AABB box = new AABB(c.base()).expandTowards(0, c.states().length - 1, 0);
        double top = box.maxY;
        List<LivingEntity> inside = level.getEntitiesOfClass(LivingEntity.class, box.deflate(0.02), e -> !e.isSpectator() && !e.noPhysics);
        // 重い物の下で草や道は土に変わってしまうので、下も預かっておき、一緒に元へ戻す
        BlockPos under = c.base().below();
        BlockState soil = level.getBlockState(under);
        if ((soil.getBlock() instanceof net.minecraft.world.level.block.SpreadingSnowyDirtBlock || soil.is(Blocks.DIRT_PATH)) && c.states()[0].canOcclude()) TempBlocks.put(level, under, Blocks.DIRT.defaultBlockState(), until, false);
        for (int i = 0; i < c.states().length; i++) {
            BlockPos p = c.base().above(i);
            BlockState now = level.getBlockState(p);
            if (now.isAir() || now.canBeReplaced() || isLight(now)) TempBlocks.put(level, p, c.states()[i], until, true);
        }
        for (LivingEntity e : inside) {
            if (!level.noCollision(e)) {
                TempBlocks.moveUp(e, top);
                e.setDeltaMovement(e.getDeltaMovement().x, 0.32, e.getDeltaMovement().z);
                e.hurtMarked = true;
            }
        }
    }

    /** facing に正対する壁。center は壁の中心の足元 */
    public void wall(Vec3 center, Vec3 facing, int width, int height, int thickness, Material material) {
        Vec3 f = new Vec3(facing.x, 0, facing.z).normalize(), s = new Vec3(-f.z, 0, f.x);
        List<Post> posts = new ArrayList<>();
        LongSet seen = new LongOpenHashSet();
        for (double u = -width / 2.0 + 0.25; u <= width / 2.0; u += 0.5) {
            for (double t = 0; t < thickness; t += 0.5) {
                double x = center.x + s.x * u + f.x * t, z = center.z + s.z * u + f.z * t;
                double y = Targets.groundY(level, x, center.y + 0.2, z, 3, 5);
                if (Double.isNaN(y)) continue;
                BlockPos base = BlockPos.containing(x, y - 0.01, z);
                if (!seen.add(BlockPos.asLong(base.getX(), 0, base.getZ()))) continue;
                // 端は少し低くして、機械的な長方形に見せない
                double edge = Math.abs(u) / (width / 2.0);
                int h = Math.max(1, height - (edge > 0.8 ? 1 : 0) - (noise(base) > 0.75 ? 1 : 0));
                posts.add(new Post(base, h, (int) (Math.abs(u) * riseStagger)));
            }
        }
        raise(posts, material);
    }

    /** 円柱・尖塔。taper=0 なら円柱、1 なら先の尖った岩槍 */
    public void pillar(Vec3 center, double radius, int height, double taper, Material material) {
        List<Post> posts = new ArrayList<>();
        int r = Mth.ceil(radius);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius + 0.2) continue;
                double x = Mth.floor(center.x) + dx + 0.5, z = Mth.floor(center.z) + dz + 0.5;
                double y = Targets.groundY(level, x, center.y + 0.2, z, 3, 5);
                if (Double.isNaN(y)) continue;
                int h = (int) Math.round(height * (1 - taper * d / (radius + 0.6)));
                if (h > 0) posts.add(new Post(BlockPos.containing(x, y - 0.01, z), h, (int) (d * riseStagger)));
            }
        }
        raise(posts, material);
    }

    /** 岩槍の群れ。中心ほど高い細い柱を範囲に散らす */
    public void spikes(Vec3 center, double radius, int count, int height, Material material) {
        List<Post> posts = new ArrayList<>();
        LongSet seen = new LongOpenHashSet();
        RandomSource rnd = level.random;
        for (int i = 0; i < count * 3 && posts.size() < count; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = i == 0 ? 0 : radius * Math.sqrt(rnd.nextDouble());
            double x = center.x + Math.cos(a) * d, z = center.z + Math.sin(a) * d;
            double y = Targets.groundY(level, x, center.y + 0.2, z, 3, 5);
            if (Double.isNaN(y)) continue;
            BlockPos base = BlockPos.containing(x, y - 0.01, z);
            if (!seen.add(BlockPos.asLong(base.getX(), 0, base.getZ()))) continue;
            int h = Math.max(1, (int) Math.round(height * (1 - 0.6 * d / Math.max(1, radius)) + rnd.nextDouble() * 1.5 - 0.5));
            posts.add(new Post(base, h, (int) (d * riseStagger) + rnd.nextInt(2)));
        }
        raise(posts, material);
    }

    // ------------------------------------------------------------ 実行

    private static double noise(BlockPos p) {
        long h = p.asLong() * 0x9E3779B97F4A7C15L;
        return ((h >>> 40) & 1023) / 1023.0;
    }

    private void submit(List<Op> ops, Vec3 center, Vec3 dir) {
        ops.sort(Comparator.comparingDouble(Op::order));
        baseY = Integer.MAX_VALUE;
        for (Op op : ops) baseY = Math.min(baseY, op.pos.getY());
        // 絵画や額縁の裏のブロックを抜くと、あとで絵だけが落ちてしまう
        LongSet hung = new LongOpenHashSet();
        AABB box = new AABB(center, center).inflate(ops.get(ops.size() - 1).order + 3);
        for (HangingEntity h : level.getEntitiesOfClass(HangingEntity.class, box)) {
            AABB b = h.getBoundingBox().inflate(0.4);
            BlockPos.betweenClosedStream(b).forEach(p -> hung.add(p.asLong()));
        }
        Job job = new Job(this, ops, center, hung);
        job.debrisDir = dir;
        job.lining = lining;
        Later.run(level, delay, () -> {
            JOBS.computeIfAbsent(level, k -> new ArrayDeque<>()).add(job);
            if (debris > 0 && ops.get(0).state == null) sampleDebris(job);
        });
    }

    /** 破片は掘る前の地表から選ぶ。掘り終わりを待つと、爆発と破片の間がずれて見える */
    private void sampleDebris(Job job) {
        int step = Math.max(1, job.ops.size() / (debris * 6));
        RandomSource rnd = level.random;
        for (int i = rnd.nextInt(step); i < job.ops.size() && job.debris.size() < debris; i += step) {
            Op op = job.ops.get(i);
            if (op.state != null || !level.isLoaded(op.pos)) continue;
            BlockState s = level.getBlockState(op.pos);
            if (!editable(op.pos, s) || !level.getBlockState(op.pos.above()).canBeReplaced() && rnd.nextInt(3) != 0) continue;
            job.debris.add(new DebrisPayload.Piece(op.pos, s));
        }
        if (job.debris.isEmpty()) return;
        PacketDistributor.sendToPlayersNear(level, null, job.center.x, job.center.y, job.center.z, 96,
            new DebrisPayload(job.center, job.debrisDir, debrisSpeed, job.debris));
        BlockState main = job.debris.get(job.debris.size() / 2).state();
        double r = job.ops.get(job.ops.size() - 1).order;
        Fx.at(level, "core/debris", job.center).dir(job.debrisDir).scale((float) r).params(job.debris.size(), Block.getId(main), debrisSpeed).send();
    }

    public static void tick(ServerLevel level, int budget) {
        Deque<Job> jobs = JOBS.get(level);
        if (jobs == null || jobs.isEmpty()) return;
        int left = budget;
        for (var it = jobs.iterator(); it.hasNext() && left > 0; ) {
            Job job = it.next();
            left -= job.spec.work(job, left);
            if (job.next >= job.ops.size()) {
                it.remove();
                if (job.spec.done != null) job.spec.done.accept(job.destroyed);
            }
        }
    }

    static void clear(ServerLevel level) {
        JOBS.remove(level);
    }

    public static boolean busy(ServerLevel level) {
        Deque<Job> j = JOBS.get(level);
        return j != null && !j.isEmpty();
    }

    /** 中心から外へ、spread ブロック分ずつ進める */
    private int work(Job job, int budget) {
        double limit = job.ops.get(job.next).order + spread;
        long until = restoreAt() - delay;
        int n = 0;
        while (job.next < job.ops.size() && n < budget) {
            Op op = job.ops.get(job.next);
            if (op.order > limit) break;
            job.next++;
            n += edit(job, op, until);
        }
        return Math.max(1, n);
    }

    private int edit(Job job, Op op, long until) {
        if (!level.isLoaded(op.pos)) return 0;
        BlockState now = level.getBlockState(op.pos);
        if (op.state != null) {
            // 重ねて置く: 縁の盛り土は空いている所だけ、地表の置き換えは固い所だけ
            if (now == op.state || now.hasBlockEntity() || TerrainGuard.isProtected(level, op.pos, actor)) return 0;
            if (!now.isAir() && !now.canBeReplaced() && !editable(op.pos, now)) return 0;
            set(op.pos, op.state, until);
            job.destroyed++;
            return 1;
        }
        if (now.isAir() || !editable(op.pos, now) || job.hung.contains(op.pos.asLong()) || TerrainGuard.isProtected(level, op.pos, actor)) return 0;
        return remove(job, op.pos, now, until, 0);
    }

    private boolean editable(BlockPos pos, BlockState s) {
        if (s.isAir() || s.hasBlockEntity() || s.is(TerrainGuard.UNBREAKABLE) || s.getBlock() instanceof LiquidBlock) return false;
        if (s.getDestroySpeed(level, pos) < 0) return false;
        return s.getBlock().getExplosionResistance() <= strength;
    }

    /** 1つ消し、それに支えられていた物（扉の片割れ・松明・草・真上の砂）も一緒に消す */
    private int remove(Job job, BlockPos pos, BlockState now, long until, int depth) {
        if (!set(pos, Blocks.AIR.defaultBlockState(), until)) return 0;
        job.destroyed++;
        int n = 1;
        BlockPos half = otherHalf(pos, now);
        if (half != null) {
            BlockState h = level.getBlockState(half);
            if (h.is(now.getBlock())) {
                set(half, Blocks.AIR.defaultBlockState(), until);
                n++;
            }
        }
        if (depth > 24) return n;
        for (Direction d : Direction.values()) {
            BlockPos p = pos.relative(d);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || s.hasBlockEntity() || s.getBlock() instanceof LiquidBlock || TerrainGuard.isProtected(level, p, actor)) continue;
            boolean falls = d == Direction.UP && s.getBlock() instanceof FallingBlock;
            if (falls || !s.canSurvive(level, p)) n += remove(job, p, s, until, depth + 1);
            else if (job.lining != null && depth == 0 && d != Direction.UP && editable(p, s) && s.isCollisionShapeFullBlock(level, p)
                && !TempBlocks.isTemporary(level, p)) {
                BlockState to = job.lining.apply(s, level.random);
                if (to != null && set(p, to, until)) n++;
            }
        }
        return n;
    }

    @Nullable
    private static BlockPos otherHalf(BlockPos pos, BlockState s) {
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
        }
        return s.getBlock() instanceof BedBlock ? pos.relative(BedBlock.getConnectedDirection(s)) : null;
    }

    private boolean set(BlockPos pos, BlockState state, long until) {
        // 里や町の中は、戻らない設定でも必ず元へ戻す
        if (mode(level) == TerrainMode.PERMANENT && !state.is(FIRE.get()) && !Settlements.get(level).guarded(pos)) {
            return level.setBlock(pos, state, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        }
        // 下の段から順に埋まるように戻す（砂が支えより先に戻ると落ちてしまう）
        return TempBlocks.put(level, pos, state, until + Math.max(0, pos.getY() - baseY) * 2L + level.random.nextInt(2), false);
    }
}
