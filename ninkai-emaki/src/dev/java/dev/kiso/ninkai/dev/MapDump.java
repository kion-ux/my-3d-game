package dev.kiso.ninkai.dev;

import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** 地図を PNG に書き出す（撮影場所や建物の敷地を選ぶ用）。{@code call …MapDump#dump 中心x 中心z 半径 出力先} → 出力先.png と、各マスの地面の高さを並べた 出力先.txt */
public final class MapDump {
    private MapDump() {}

    public static void dump(String[] a) {
        int cx = Integer.parseInt(a[0]), cz = Integer.parseInt(a[1]), r = Integer.parseInt(a[2]);
        String file = a[3];
        ServerLevel level = Minecraft.getInstance().getSingleplayerServer().overworld();
        CompletableFuture.runAsync(() -> {
            int n = r * 2;
            StringBuilder sb = new StringBuilder();
            try (NativeImage img = new NativeImage(n, n, false)) {
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (int j = 0; j < n; j++) {
                    int before = 0;
                    for (int i = 0; i < n; i++) {
                        int x = cx - r + i, z = cz - r + j;
                        level.getChunk(x >> 4, z >> 4);
                        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                        BlockState s = level.getBlockState(p.set(x, top, z));
                        int c = s.getMapColor(level, p).col, d = i == 0 ? 0 : ground - before;
                        before = ground;
                        float k = d > 0 ? 1.15F : d < 0 ? 0.8F : 1F;
                        int R = Math.min(255, (int) ((c >> 16 & 255) * k)), G = Math.min(255, (int) ((c >> 8 & 255) * k)), B = Math.min(255, (int) ((c & 255) * k));
                        img.setPixelRGBA(i, j, 0xFF000000 | B << 16 | G << 8 | R);
                        sb.append(ground).append(i == n - 1 ? '\n' : ' ');
                    }
                }
                img.writeToFile(Path.of(file + ".png"));
                java.nio.file.Files.writeString(Path.of(file + ".txt"), sb);
            } catch (java.io.IOException e) {
                NinkaiDev.LOG.error("[NKDEV] map dump", e);
            }
        }, level.getServer()).join();
        NinkaiDev.log("map {} written", file);
    }
}
