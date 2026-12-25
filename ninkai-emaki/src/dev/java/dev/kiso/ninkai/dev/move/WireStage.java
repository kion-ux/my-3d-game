package dev.kiso.ninkai.dev.move;

import dev.kiso.ninkai.client.input.move.MoveEngine;
import dev.kiso.ninkai.client.input.move.WireEngine;
import dev.kiso.ninkai.ninja.MoveState;
import java.util.Locale;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/** 鉤糸の検証用（開発時のみ）: 塔の並ぶ大路を建て、大路に沿って自動で糸を渡っていく。平らな世界（地面 y=-60）の +X へ伸びる。 */
public final class WireStage {
    private static final int G = -61, LEN = 330;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private WireStage() {}

    // ------------------------------------------------------------ 建てる

    public static void build(String[] a) {
        ServerLevel l = Minecraft.getInstance().getSingleplayerServer().overworld();
        l.getServer().execute(() -> {
            Random r = new Random(4649);
            for (int x = -24; x < LEN + 34; x++) {
                for (int z = -34; z <= 34; z++) {
                    BlockState s = Math.abs(z) <= 2 ? (r.nextInt(5) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState()
                        : Math.abs(z) <= 9 ? (r.nextInt(4) == 0 ? Blocks.GRAVEL : r.nextInt(3) == 0 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD).defaultBlockState()
                        : (r.nextInt(3) == 0 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).defaultBlockState();
                    l.setBlock(new BlockPos(x, G, z), s, FLAGS);
                }
            }
            for (int side = -1; side <= 1; side += 2) {
                int x = 6 + (side > 0 ? 7 : 0);
                while (x < LEN - 10) {
                    int half = 4 + r.nextInt(3), tiers = 3 + r.nextInt(4), gap = 4 + r.nextInt(5);
                    if (r.nextInt(5) == 0) tiers = 2;
                    tower(l, x + half, side * (12 + half), half, tiers, 5 + r.nextInt(3), r);
                    x += half * 2 + 1 + gap;
                }
            }
            torii(l, 118, 30);
            for (int x = -10; x < LEN; x += 14) for (int s = -1; s <= 1; s += 2) lamp(l, x, s * 8);
            LoggerFactory.getLogger("ninkai_dev").info("[NKDEV] 大路 完成");
        });
    }

    private static void set(ServerLevel l, int x, int y, int z, BlockState s) {
        l.setBlock(new BlockPos(x, y, z), s, FLAGS);
    }

    /** 層塔。下の層ほど広く、層ごとに瓦の軒が張り出す */
    private static void tower(ServerLevel l, int cx, int cz, int half, int tiers, int rise, Random r) {
        BlockState post = Blocks.DARK_OAK_LOG.defaultBlockState(), beam = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState wall = switch (r.nextInt(3)) {
            case 0 -> Blocks.WHITE_TERRACOTTA.defaultBlockState();
            case 1 -> Blocks.CALCITE.defaultBlockState();
            default -> Blocks.SPRUCE_PLANKS.defaultBlockState();
        };
        boolean red = r.nextInt(4) == 0;
        if (red) post = Blocks.MANGROVE_LOG.defaultBlockState();
        int y = G + 1, h = half;
        for (int x = -h - 1; x <= h + 1; x++) for (int z = -h - 1; z <= h + 1; z++) set(l, cx + x, y, cz + z, Blocks.STONE_BRICKS.defaultBlockState());
        y++;
        for (int t = 0; t < tiers; t++) {
            int top = t == 0 ? rise + 1 : rise - Math.min(2, t / 2);
            for (int k = 0; k < top; k++) {
                for (int x = -h; x <= h; x++) {
                    for (int z = -h; z <= h; z++) {
                        boolean ex = Math.abs(x) == h, ez = Math.abs(z) == h;
                        if (!ex && !ez) {
                            if (k == 0) set(l, cx + x, y, cz + z, beam);
                            continue;
                        }
                        int along = ex ? z : x;
                        BlockState s = ex && ez || Math.floorMod(along + h, 4) == 0 ? post : k == 0 || k == top - 1 ? beam : wall;
                        if (k >= 2 && k <= 3 && Math.floorMod(along + h, 4) == 2 && !(ex && ez)) s = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
                        if (t == 0 && k < 3 && Math.abs(along) <= 1 && !(ex && ez)) s = k == 2 ? Blocks.RED_WOOL.defaultBlockState() : beam;
                        set(l, cx + x, y + k, cz + z, s);
                    }
                }
            }
            y += top;
            eaves(l, cx, y, cz, h, t == tiers - 1);
            if (h > 3 && t % 2 == 1) h--;
            y++;
        }
        for (int k = 0; k < 4; k++) set(l, cx, y + h / 2 + 1 + k, cz, k == 3 ? Blocks.LIGHTNING_ROD.defaultBlockState() : Blocks.CHISELED_DEEPSLATE.defaultBlockState());
    }

    private static void eaves(ServerLevel l, int cx, int y, int cz, int h, boolean roof) {
        BlockState tile = Blocks.DEEPSLATE_TILES.defaultBlockState(), slab = Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState();
        for (int ring = h + 2; ring >= (roof ? 0 : h); ring--) {
            int up = roof ? (h + 2 - ring) / 2 : 0;
            boolean half = roof && (h + 2 - ring) % 2 == 0;
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
                    boolean corner = Math.abs(x) == ring && Math.abs(z) == ring;
                    BlockState s = tile;
                    if (ring == h + 2) {
                        Direction d = Math.abs(x) == ring ? (x > 0 ? Direction.WEST : Direction.EAST) : (z > 0 ? Direction.NORTH : Direction.SOUTH);
                        s = corner ? slab.setValue(SlabBlock.TYPE, SlabType.TOP) : Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d);
                    } else if (half) s = slab;
                    set(l, cx + x, y + up, cz + z, s);
                    if (corner && ring == h + 2) set(l, cx + x, y + 1, cz + z, slab);
                }
            }
        }
        if (!roof) return;
        set(l, cx, y + h / 2 + 1, cz, tile);
    }

    /** 大路をまたぐ朱の大鳥居 */
    private static void torii(ServerLevel l, int x, int high) {
        BlockState red = Blocks.RED_CONCRETE.defaultBlockState(), cap = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        for (int s = -1; s <= 1; s += 2) {
            for (int y = 0; y < high; y++) for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) set(l, x + dx, G + 1 + y, s * 10 + dz - 1, y < 2 ? cap : red);
        }
        for (int z = -16; z <= 16; z++) {
            int lift = Math.abs(z) > 13 ? 1 : 0;
            for (int dx = 0; dx < 3; dx++) {
                set(l, x + dx, G + 1 + high + lift, z, red);
                set(l, x + dx, G + 2 + high + lift, z, cap);
                if (Math.abs(z) <= 12) set(l, x + dx, G + high - 5, z, red);
            }
            if (z % 4 == 0 && Math.abs(z) <= 8) set(l, x + 1, G + high - 6, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    private static void lamp(ServerLevel l, int x, int z) {
        set(l, x, G + 1, z, Blocks.STONE_BRICK_WALL.defaultBlockState());
        set(l, x, G + 2, z, Blocks.OCHRE_FROGLIGHT.defaultBlockState());
        set(l, x, G + 3, z, Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState());
    }

    // ------------------------------------------------------------ 渡る

    private static boolean init, on, down;
    private static int swings, max, wait, held, log;
    private static double peak, yaw, pitch;
    private static double yawV;

    /** auto 回数 [log]: 前へ走り、落ち始めたら糸を放ち、抜けで離す。回数を渡り終えたら降りる */
    public static void auto(String[] a) {
        if (!init) {
            init = true;
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> tick());
        }
        max = a.length > 0 ? Integer.parseInt(a[0]) : 7;
        log = a.length > 1 ? 1 : 0;
        LocalPlayer p = Minecraft.getInstance().player;
        yaw = p.getYRot();
        pitch = p.getXRot();
        swings = wait = held = 0;
        peak = 0;
        on = true;
        MoveDebug.ninja(new String[] {"on"});
        MoveDebug.k(new String[] {"ctrl", "down"});
        MoveDebug.k(new String[] {"w", "down"});
    }

    public static void stop(String[] a) {
        on = false;
        wire(false);
        MoveDebug.k(new String[] {"w", "up"});
        MoveDebug.k(new String[] {"ctrl", "up"});
    }

    private static void wire(boolean d) {
        if (d == down) return;
        down = d;
        MoveDebug.k(new String[] {"c", d ? "down" : "up"});
    }

    private static void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!on || p == null) return;
        Vec3 v = MoveEngine.motion();
        peak = Math.max(peak, v.length());
        double height = p.getY() - (G + 1);
        // 視線は大路の先。横へ流れたら真ん中へ戻す。上り下りにゆっくり追う
        double want = -90 - Mth.clamp(p.getZ() * 1.5 + v.z * 16, -24, 24), look = Mth.clamp(-6 - v.y * 14, -20, 14);
        yawV += (Mth.wrapDegrees(want - yaw) * 0.10 - yawV) * 0.25;
        yaw += yawV;
        pitch += (look - pitch) * 0.10;
        p.setYRot((float) yaw);
        p.setXRot((float) pitch);
        if (wait > 0) wait--;
        if (!down) {
            boolean ready = p.onGround() ? wait == 0 && v.horizontalDistance() > 0.33 : v.y < (height > 13 ? -0.45 : 0.12) && height < 34 || v.y < 0 && height < 8;
            if (swings < max && wait == 0 && ready) {
                wire(true);
                held = 0;
                swings++;
            } else if (swings >= max && p.onGround()) stop(null);
        } else {
            held++;
            boolean swing = MoveEngine.state() == MoveState.SWING;
            if (swing && held > 7 && v.y > (height > 12 ? 0.30 : 0.55) || held > 45 || held > 8 && !WireEngine.any()) {
                wire(false);
                wait = 5;
            }
        }
        if (log > 0) LoggerFactory.getLogger("ninkai_dev").info("[NKDEV] {}", String.format(Locale.ROOT, "auto %d %s x=%.1f y=%.1f z=%.1f v=%.2f vy=%+.2f %s", swings, MoveEngine.state(), p.getX(), height, p.getZ(),
            v.length(), v.y, down ? "C" : ""));
    }
}
