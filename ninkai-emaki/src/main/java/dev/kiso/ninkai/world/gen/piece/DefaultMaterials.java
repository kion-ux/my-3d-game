package dev.kiso.ninkai.world.gen.piece;

import dev.kiso.ninkai.world.data.States;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** 集落の materials に無い名前の既定 */
public final class DefaultMaterials {
    private static final Map<String, States> TABLE = new HashMap<>();

    static {
        put("street", Blocks.DIRT_PATH, 6, Blocks.PACKED_MUD, 1, Blocks.GRAVEL, 1);
        put("side", Blocks.DIRT_PATH, 5, Blocks.COARSE_DIRT, 1);
        put("lane", Blocks.DIRT_PATH, 5, Blocks.COARSE_DIRT, 2);
        put("shoulder", Blocks.DIRT_PATH, 2, Blocks.COARSE_DIRT, 3);
        put("yard", Blocks.COARSE_DIRT, 3, Blocks.DIRT_PATH, 2, Blocks.GRAVEL, 1);
        put("plaza", Blocks.STONE_BRICKS, 5, Blocks.CRACKED_STONE_BRICKS, 1, Blocks.ANDESITE, 2);
        put("paving", Blocks.STONE_BRICKS, 5, Blocks.ANDESITE, 2, Blocks.CRACKED_STONE_BRICKS, 1);
        put("wall", Blocks.COBBLESTONE, 4, Blocks.STONE, 1, Blocks.ANDESITE, 2, Blocks.MOSSY_COBBLESTONE, 1);
        put("stair", Blocks.STONE_BRICK_STAIRS, 1);
        put("rail", Blocks.SPRUCE_FENCE, 1);
        put("bridge_deck", Blocks.SPRUCE_PLANKS, 1);
        put("bridge_slab", Blocks.SPRUCE_SLAB, 1);
        put("bridge_beam", Blocks.STRIPPED_SPRUCE_LOG, 1);
        put("bridge_post", Blocks.SPRUCE_LOG, 1);
        put("bridge_rail", Blocks.SPRUCE_FENCE, 1);
        put("tunnel_wall", Blocks.COBBLED_DEEPSLATE, 3, Blocks.DEEPSLATE, 2);
        put("tunnel_floor", Blocks.DEEPSLATE_TILES, 3, Blocks.COBBLED_DEEPSLATE, 1);
        put("tunnel_light", Blocks.LANTERN, 1);
    }

    private DefaultMaterials() {}

    private static void put(String name, Object... kv) {
        List<States.Entry> l = new java.util.ArrayList<>();
        int total = 0;
        for (int i = 0; i < kv.length; i += 2) {
            l.add(new States.Entry(((Block) kv[i]).defaultBlockState(), (Integer) kv[i + 1]));
            total += (Integer) kv[i + 1];
        }
        TABLE.put(name, new States(l, total));
    }

    public static States get(String name) { return TABLE.getOrDefault(name, TABLE.get("yard")); }
}
