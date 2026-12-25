package dev.kiso.ninkai.dev.move;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.ninja.MoveState;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/**
 * 身のこなしの検証用（開発時のみ）: 全部の動きを一筆書きで通る修行場を建て、自動で駆け抜ける。平らな世界（地面 y=-60）の +X へ伸びる。
 * {@code #build} で建て、{@code #auto [log]} で走る。{@code #stop} で止める。
 */
public final class ParkourStage {
    private static final int G = -61;

    private ParkourStage() {}

    // ------------------------------------------------------------ 建てる

    public static void build(String[] a) {
        ServerLevel l = Minecraft.getInstance().getSingleplayerServer().overworld();
        l.getServer().execute(() -> {
            Random r = new Random(815);
            for (int x = -30; x < 420; x++) {
                for (int z = -26; z <= 26; z++) {
                    int w = Math.abs(z);
                    BlockState s = w <= 2 ? pick(r, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.CRACKED_STONE_BRICKS)
                        : w <= 6 ? pick(r, Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.GRAVEL) : pick(r, Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.MOSS_BLOCK);
                    set(l, x, G, z, s);
                }
            }
            // 並び立つ塔（糸の掛かり所と背景）
            for (int side = -1; side <= 1; side += 2) {
                int x = -12 + (side > 0 ? 6 : 0);
                while (x < 400) {
                    int half = 3 + r.nextInt(2), gap = 5 + r.nextInt(5);
                    WireStage.tower(l, x + half, side * (13 + half), half, 2 + r.nextInt(4), 5, r);
                    x += half * 2 + 1 + gap;
                }
            }
            for (int x = -12; x < 400; x += 12) for (int s = -1; s <= 1; s += 2) if (x < 66 || x > 92) WireStage.lamp(l, x, s * 7);
            gate(l, 34);
            gate(l, 36);
            hurdle(l, 48);
            hurdle(l, 56);
            crates(l, 64, 3);
            wall(l, 73);
            shaft(l, 82, 101, 15);
            WireStage.torii(l, 124, 26);
            WireStage.torii(l, 152, 26);
            terrace(l, 209, 217, 5);
            pond(l, 234, 254);
            runWall(l, 261, 282);
            rise(l, 306, 6, 7);
            WireStage.torii(l, 340, 26);
            LoggerFactory.getLogger("ninkai_dev").info("[NKDEV] 修行場 完成");
        });
    }

    private static BlockState pick(Random r, Block... b) {
        return b[r.nextInt(b.length)].defaultBlockState();
    }

    private static void set(ServerLevel l, int x, int y, int z, BlockState s) {
        WireStage.set(l, x, y, z, s);
    }

    /** 足元が1ブロックだけ空いた低い門。滑り込みでだけ通れる */
    private static void gate(ServerLevel l, int x) {
        BlockState beam = Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z), wall = Blocks.WHITE_TERRACOTTA.defaultBlockState(), post = Blocks.RED_CONCRETE.defaultBlockState();
        for (int z = -6; z <= 6; z++) {
            boolean p = Math.abs(z) == 6 || Math.abs(z) == 3;
            if (p) set(l, x, G + 1, z, post);
            set(l, x, G + 2, z, p ? post : beam);
            set(l, x, G + 3, z, p ? post : wall);
            set(l, x, G + 4, z, beam);
            set(l, x, G + 5, z, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
        }
    }

    /** 高さ1の細い横木 */
    private static void hurdle(ServerLevel l, int x) {
        for (int z = -5; z <= 5; z++) set(l, x, G + 1, z, Math.abs(z) == 5 ? Blocks.RED_CONCRETE.defaultBlockState() : Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
    }

    /** 奥行きのある荷 */
    private static void crates(ServerLevel l, int x, int deep) {
        for (int i = 0; i < deep; i++) for (int z = -5; z <= 5; z++) set(l, x + i, G + 1, z, (z + i) % 3 == 0 ? Blocks.BARREL.defaultBlockState() : Blocks.HAY_BLOCK.defaultBlockState());
    }

    /** 高さ1.5の石塀 */
    private static void wall(ServerLevel l, int x) {
        for (int z = -6; z <= 6; z++) set(l, x, G + 1, z, Block.updateFromNeighbourShapes(Blocks.STONE_BRICK_WALL.defaultBlockState(), l, new BlockPos(x, G + 1, z)));
        for (int z = -6; z <= 6; z++) set(l, x, G + 1, z, Block.updateFromNeighbourShapes(Blocks.STONE_BRICK_WALL.defaultBlockState(), l, new BlockPos(x, G + 1, z)));
    }

    /** 三角跳びの切り通し。間は4ブロック */
    private static void shaft(ServerLevel l, int x0, int x1, int high) {
        for (int x = x0; x <= x1; x++) {
            for (int s = -1; s <= 1; s += 2) {
                if (s > 0 && x > x0 + 14) continue; // 右の壁は先に終わる
                for (int y = 0; y < high; y++) {
                    boolean post = (x - x0) % 5 == 0;
                    set(l, x, G + 1 + y, s * 3, post ? Blocks.DARK_OAK_LOG.defaultBlockState() : y % 5 == 4 ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Blocks.WHITE_TERRACOTTA.defaultBlockState());
                    set(l, x, G + 1 + y, s * 4, Blocks.STONE_BRICKS.defaultBlockState());
                }
                for (int z = 3; z <= 5; z++) set(l, x, G + 1 + high, s * z, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
            }
        }
    }

    /** 高台と、半段ずつ下る長い坂 */
    private static void terrace(ServerLevel l, int x0, int x1, int high) {
        for (int x = x0; x <= x1 + high * 2; x++) {
            int half = x <= x1 ? high * 2 : high * 2 - (x - x1);
            for (int z = -5; z <= 5; z++) {
                for (int y = 0; y < half / 2; y++) set(l, x, G + 1 + y, z, Math.abs(z) == 5 || x == x0 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState());
                if (half % 2 == 1) set(l, x, G + 1 + half / 2, z, (Math.abs(z) >= 4 ? Blocks.STONE_BRICK_SLAB : Blocks.MUD_BRICK_SLAB).defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            }
        }
    }

    /** 半段ずつ上る坂と、切り落としの高台 */
    private static void rise(ServerLevel l, int x0, int high, int flat) {
        for (int i = 1; i <= high * 2 + flat; i++) {
            int half = Math.min(i, high * 2), x = x0 + i;
            for (int z = -5; z <= 5; z++) {
                for (int y = 0; y < half / 2; y++) set(l, x, G + 1 + y, z, Math.abs(z) == 5 || i == high * 2 + flat ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState());
                if (half % 2 == 1) set(l, x, G + 1 + half / 2, z, (Math.abs(z) >= 4 ? Blocks.STONE_BRICK_SLAB : Blocks.MUD_BRICK_SLAB).defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            }
        }
    }

    private static void pond(ServerLevel l, int x0, int x1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = -9; z <= 9; z++) {
                boolean edge = x == x0 || x == x1 || Math.abs(z) == 9;
                set(l, x, G - 1, z, Blocks.GRAVEL.defaultBlockState());
                set(l, x, G, z, edge ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : Blocks.WATER.defaultBlockState());
            }
        }
    }

    private static void runWall(ServerLevel l, int x0, int x1) {
        for (int x = x0; x <= x1; x++) {
            for (int y = 0; y < 9; y++) set(l, x, G + 1 + y, 3, (x - x0) % 6 == 0 ? Blocks.DARK_OAK_LOG.defaultBlockState() : y % 4 == 3 ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : Blocks.CALCITE.defaultBlockState());
            for (int z = 2; z <= 4; z++) set(l, x, G + 10, z, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
            if ((x - x0) % 6 == 3) set(l, x, G + 9, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    // ------------------------------------------------------------ 走る

    /** @param when いつ @param then 何をするか */
    private record Step(String name, Predicate<LocalPlayer> when, Runnable then) {}

    private static final List<Step> PLAN = new ArrayList<>();
    private static boolean init, on, log;
    private static int at, since;
    private static double yaw, pitch, yawV, wantZ, lookBase, turn = Double.NaN;
    private static String route = "";

    private static double h(LocalPlayer p) {
        return p.getY() - (G + 1);
    }

    private static void step(String name, Predicate<LocalPlayer> when, String... keys) {
        PLAN.add(new Step(name, when, () -> {
            for (int i = 0; i + 1 < keys.length; i += 2) {
                if (keys[i].equals("z")) wantZ = Double.parseDouble(keys[i + 1]);
                else if (keys[i].equals("look")) lookBase = Double.parseDouble(keys[i + 1]);
                else if (keys[i].equals("turn")) turn = keys[i + 1].equals("off") ? Double.NaN : Double.parseDouble(keys[i + 1]);
                else MoveDebug.k(new String[] {keys[i], keys[i + 1]});
            }
        }));
    }

    private static Predicate<LocalPlayer> x(double x) {
        return p -> p.getX() >= x;
    }

    private static Predicate<LocalPlayer> after(int t) {
        return p -> since >= t;
    }

    private static void plan() {
        PLAN.clear();
        step("溜め", after(2), "shift", "down");
        step("前へ", after(25), "ctrl", "down", "w", "down");
        step("大跳び", after(1), "space", "down");
        step("指を離す", after(3), "space", "up", "shift", "up");
        step("急降下", p -> p.getDeltaMovement().y < 0.10 && since > 5, "shift", "down");
        step("門を抜けて走る", x(38.2), "shift", "up");
        step("寄る", x(78.5), "turn", "34");
        step("切り通しへ", x(82.6), "space", "down");
        step("壁の間", p -> p.getDeltaMovement().z < -0.2 || since > 18, "turn", "0");
        step("壁を蹴る", p -> p.getX() > 101 || h(p) > 14.5, "space", "up");
        step("糸1", p -> p.getX() > 102 && p.getDeltaMovement().y < 0.1, "c", "down", "turn", "off");
        step("糸1離す", p -> since > 8 && MoveEngine.state() == MoveState.SWING && p.getDeltaMovement().y > 0.45 || since > 45, "c", "up");
        step("糸2", p -> since > 5 && p.getDeltaMovement().y < 0.05, "c", "down");
        step("糸2離す", p -> since > 8 && MoveEngine.state() == MoveState.SWING && p.getDeltaMovement().y > 0.45 || since > 45, "c", "up");
        step("急降下2", p -> since > 8 && p.getDeltaMovement().y < 0 && p.getX() > 194, "shift", "down");
        step("水際", x(251), "shift", "up");
        step("壁へ", x(257.5), "turn", "26");
        step("踏み切り", x(261.2), "space", "down");
        step("壁走り", after(3), "space", "up");
        step("壁に沿う", p -> MoveEngine.state() == MoveState.WALL_RUN_LEFT || MoveEngine.state() == MoveState.WALL_RUN_RIGHT || since > 20, "turn", "0");
        step("壁を離れる", x(278), "space", "down");
        step("宙", after(3), "space", "up", "turn", "off");
        step("空中跳躍", after(4), "space", "down");
        step("宙2", after(3), "space", "up");
        step("瞬身", after(5), "q", "tap");
        step("坂を上る", x(326), "look", "4");
        step("受け身", p -> p.getX() > 330 && p.onGround());
        step("最後の滑り", after(22), "shift", "down");
        step("止まる", after(9), "w", "up", "ctrl", "up");
        step("終わり", after(34));
    }

    public static void auto(String[] a) {
        if (!init) {
            init = true;
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick());
        }
        log = a.length > 0;
        plan();
        at = since = 0;
        if (a.length > 1) { // 途中の一手から
            while (at < PLAN.size() && !PLAN.get(at).name.equals(a[1])) at++;
            for (String k : new String[] {"w", "ctrl"}) MoveDebug.k(new String[] {k, "down"});
        }
        wantZ = lookBase = yawV = 0;
        yaw = -90;
        turn = Double.NaN;
        pitch = 4;
        on = true;
        MoveDebug.ninja(new String[] {"on"});
    }

    public static void stop(String[] a) {
        on = false;
        for (String k : new String[] {"w", "ctrl", "shift", "space", "c"}) MoveDebug.k(new String[] {k, "up"});
    }

    /** 撮影用: バニラの体力などの表示だけを隠す（手と速さの線は残る） */
    public static void clean(String[] a) {
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre.class, e -> {
            if (e.getName().getNamespace().equals("minecraft")) e.setCanceled(true);
        });
    }

    private static void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!on || p == null) return;
        Vec3 v = MoveEngine.motion();
        since++;
        if (at < PLAN.size() && PLAN.get(at).when.test(p)) {
            Step s = PLAN.get(at++);
            since = 0;
            route = s.name;
            s.then.run();
            if (at == PLAN.size()) {
                stop(null);
                return;
            }
        }
        boolean wire = MoveEngine.state() == MoveState.SWING || MoveEngine.state() == MoveState.WIRE_AIR;
        double want = -90 + Mth.clamp((wantZ - p.getZ()) * (wire ? 2 : 6) - v.z * 16, -18, 18), look = lookBase + Mth.clamp(4 - v.y * 11, -18, 22);
        if (!Double.isNaN(turn)) want = -90 + turn;
        yawV += (Mth.wrapDegrees(want - yaw) * 0.12 - yawV) * 0.3;
        yaw += yawV;
        pitch += (look - pitch) * 0.10;
        p.setYRot((float) yaw);
        p.setXRot((float) pitch);
        net.minecraft.server.level.ServerPlayer q = Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayer(p.getUUID());
        if (log) LoggerFactory.getLogger("ninkai_dev").info("[NKDEV] {}", String.format(Locale.ROOT, "道 %s %s x=%.1f y=%.2f z=%.2f 横=%.2f 縦=%+.2f 背=%.1f/%.1f ずれ=%.1f 向=%.0f", route, MoveEngine.state(), p.getX(), h(p), p.getZ(), v.horizontalDistance(), v.y, p.getBbHeight(), q == null ? 0 : q.getBbHeight(), q == null ? 0 : q.position().distanceTo(p.position()), yaw));
    }
}
