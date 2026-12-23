package dev.kiso.ninkai.dev.blocks;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.kiso.ninkai.block.BlockInit;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 下見描画(tools/art/scene.py の dump)と同じ街並みを実機に建てる。台本から:
 * {@code call dev.kiso.ninkai.dev.blocks.BlockStage#build /path/scene.json 0 -60 0}
 */
public final class BlockStage {
    private BlockStage() {}

    public static void build(String[] a) throws IOException {
        JsonObject o = JsonParser.parseString(Files.readString(Path.of(a[0]))).getAsJsonObject();
        BlockPos at = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.executeBlocking(() -> {
            ServerLevel level = server.overworld();
            List<BlockState> pal = o.getAsJsonArray("palette").asList().stream().map(e -> {
                try {
                    return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), e.getAsString(), false).blockState();
                } catch (CommandSyntaxException ex) {
                    throw new IllegalStateException(e.getAsString(), ex);
                }
            }).toList();
            for (var e : o.getAsJsonArray("blocks")) {
                JsonArray b = e.getAsJsonArray();
                // 状態は下見で決めた通りに置く（隣の更新はしない）
                level.setBlock(at.offset(b.get(0).getAsInt(), b.get(1).getAsInt(), b.get(2).getAsInt()), pal.get(b.get(3).getAsInt()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        });
    }

    /** 建材を持ち物いっぱいに入れる（page=0,1,2…。36個ずつ） */
    public static void bag(String[] a) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.executeBlocking(() -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            List<Block> all = BlockInit.all().values().stream().map(b -> (Block) b.get()).toList();
            player.getInventory().clearContent();
            for (int i = 0; i < 36; i++) {
                int k = Integer.parseInt(a[0]) * 36 + i;
                if (k < all.size()) {
                    player.getInventory().setItem(i, new ItemStack(all.get(k)));
                }
            }
        });
    }
}
