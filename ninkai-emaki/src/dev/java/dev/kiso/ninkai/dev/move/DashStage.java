package dev.kiso.ninkai.dev.move;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 瞬身の検証用（開発時のみ）。
 * {@code #play 0:w+ 10:q! 12:w- …} 本物のキーを tick どおりに押す（+ 押す、- 離す、! 1tick だけ、!5 で5tick）。
 * {@code #field x z} 開けた野原（半径40）。{@code #steps x z} +X へ向かう階段（上り8・平ら4・下り8）と、1段の段差を並べる。
 */
public final class DashStage {
    private record Press(int at, String key, String how) {}
    private static final List<Press> QUEUE = new ArrayList<>();
    private static int tick;
    private static boolean init;

    private DashStage() {}

    public static void play(String[] a) {
        if (!init) {
            init = true;
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, ClientTickEvent.Pre.class, e -> {
                if (QUEUE.isEmpty() || Minecraft.getInstance().isPaused()) return;
                for (Press p : List.copyOf(QUEUE)) {
                    if (p.at > tick) continue;
                    if (p.key.matches("m[0-2]")) continue; // マウスは tick の終わりに。同じ tick の中で押すと、忍の操作より先にバニラが受け取ってしまう
                    press(p);
                    QUEUE.remove(p);
                }
                tick++;
            });
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
                for (Press p : List.copyOf(QUEUE)) {
                    if (p.at >= tick || !p.key.matches("m[0-2]")) continue;
                    press(p);
                    QUEUE.remove(p);
                }
            });
        }
        tick = 0;
        QUEUE.clear();
        for (String s : a) {
            int c = s.indexOf(':'), at = Integer.parseInt(s.substring(0, c));
            String r = s.substring(c + 1);
            int bang = r.indexOf('!');
            if (r.endsWith("+")) QUEUE.add(new Press(at, r.substring(0, r.length() - 1), "down"));
            else if (r.endsWith("-")) QUEUE.add(new Press(at, r.substring(0, r.length() - 1), "up"));
            else {
                String key = r.substring(0, bang);
                QUEUE.add(new Press(at, key, "down"));
                QUEUE.add(new Press(at + (bang + 1 < r.length() ? Integer.parseInt(r.substring(bang + 1)) : 1), key, "up"));
            }
        }
    }

    /** 刀の構えを決めておく。{@code #kamae 0..3} */
    public static void kamae(String[] a) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> server.getPlayerList().getPlayers().forEach(p -> dev.kiso.ninkai.combat.melee.Kamae.set(p, dev.kiso.ninkai.combat.melee.Kamae.of(Integer.parseInt(a[0])))));
    }

    /** いちばん近い相手に打たせる。{@code #blow 10 30 50} 今から数えた tick に、傷 5 の一打 */
    public static void blow(String[] a) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        for (String at : a) {
            server.execute(() -> dev.kiso.ninkai.jutsu.JutsuTasks.schedule(server.overworld(), null, Integer.parseInt(at), 1, 1, i -> server.getPlayerList().getPlayers().forEach(p -> {
                var foe = p.level().getNearestEntity(net.minecraft.world.entity.Mob.class, net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat(), p, p.getX(), p.getY(), p.getZ(), p.getBoundingBox().inflate(6));
                if (foe == null) return;
                foe.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                p.hurt(p.damageSources().mobAttack(foe), 5F);
            })));
        }
    }

    /** 鍵。{@code m0} {@code m1} はマウスの左右 */
    private static void press(Press p) {
        if (p.key.length() == 2 && p.key.charAt(0) == 'm') {
            try {
                MoveDebug.m(new String[] {p.key.substring(1), p.how});
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        } else MoveDebug.k(new String[] {p.key, p.how});
    }

    public static void field(String[] a) {
        int x0 = Integer.parseInt(a[0]), z0 = Integer.parseInt(a[1]);
        ServerLevel l = Minecraft.getInstance().getSingleplayerServer().overworld();
        l.getServer().execute(() -> {
            java.util.Random r = new java.util.Random(77);
            for (int x = -44; x <= 60; x++) for (int z = -40; z <= 40; z++) {
                double n = Math.sin(x * 0.21 + Math.sin(z * 0.17) * 2) + Math.sin(z * 0.26 - x * 0.09) + r.nextDouble() * 0.9 - 0.4;
                BlockState g = Math.abs(z) > 24 || n > 0.7 ? Blocks.GRASS_BLOCK.defaultBlockState() : n > 0.1 ? Blocks.COARSE_DIRT.defaultBlockState() : n > -0.7 ? Blocks.PACKED_MUD.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState();
                WireStage.set(l, x0 + x, -61, z0 + z, g == Blocks.DIRT_PATH.defaultBlockState() ? Blocks.ROOTED_DIRT.defaultBlockState() : g);
                if (Math.abs(z) > 12 && g.is(Blocks.GRASS_BLOCK) && r.nextInt(3) == 0) WireStage.set(l, x0 + x, -60, z0 + z, Blocks.SHORT_GRASS.defaultBlockState());
            }
            for (int x = -36; x <= 56; x += 23) WireStage.torii(l, x0 + x, 12);
        });
    }

    public static void steps(String[] a) {
        int x0 = Integer.parseInt(a[0]), z0 = Integer.parseInt(a[1]);
        ServerLevel l = Minecraft.getInstance().getSingleplayerServer().overworld();
        l.getServer().execute(() -> {
            BlockState up = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST), down = up.setValue(StairBlock.FACING, Direction.WEST), full = Blocks.STONE_BRICKS.defaultBlockState();
            for (int z = z0 - 3; z <= z0 + 3; z++) {
                for (int i = 0; i < 20; i++) {
                    int h = i < 8 ? i : i < 12 ? 7 : 19 - i;
                    for (int y = 0; y < h + (i >= 8 && i < 12 ? 1 : 0); y++) WireStage.set(l, x0 + i, -60 + y, z, full);
                    if (i < 8 || i >= 12) WireStage.set(l, x0 + i, -60 + h, z, i < 8 ? up : down);
                }
                WireStage.set(l, x0 + 27, -60, z, full);
                WireStage.set(l, x0 + 32, -60, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                for (int i = 36; i < 42; i++) WireStage.set(l, x0 + i, -60, z, full);
            }
        });
    }
}
