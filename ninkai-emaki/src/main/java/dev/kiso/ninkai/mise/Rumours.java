package dev.kiso.ninkai.mise;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.Structure;

/** S級の巻物は棚に並ばない。どこに眠っていそうか、噂だけを売る。言う場所は、本当にその品が出る所に限る（宝箱の表と大物の落とし物） */
final class Rumours {
    /** 名 → 探す構造物。その場に無い世界なら、場所を言わない噂になる */
    private static final String[][] PLACES = {{"kotodo", "minecraft:ancient_city"}, {"kaitei", "minecraft:monument"}, {"shoko", "minecraft:stronghold"}};
    private static final String[] VAGUE = {"hate", "mitsukubi"};
    private static final String[] DIR = {"minami", "nansei", "nishi", "hokusei", "kita", "hokutou", "higashi", "nantou"};

    private Rumours() {}

    static Component tell(ServerLevel level, BlockPos from, long seed) {
        RandomSource r = RandomSource.create(seed);
        List<String[]> of = new ArrayList<>(List.of(PLACES));
        if (r.nextInt(5) == 0) return Component.translatable("mise.rumour." + VAGUE[r.nextInt(VAGUE.length)]);
        while (!of.isEmpty()) {
            String[] p = of.remove(r.nextInt(of.size()));
            Holder<Structure> h = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.parse(p[1]))).orElse(null);
            if (h == null) continue;
            Pair<BlockPos, Holder<Structure>> at = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(h), from, 24, false);
            if (at == null) continue;
            double x = at.getFirst().getX() - from.getX(), z = at.getFirst().getZ() - from.getZ();
            int way = Math.floorMod((int) Math.round(Math.atan2(-x, z) / (Math.PI / 4)), 8), far = Math.max(50, (int) Math.round(Math.sqrt(x * x + z * z) / 50) * 50);
            return Component.translatable("mise.rumour." + p[0], Component.translatable("mise.dir." + DIR[way]), far);
        }
        return Component.translatable("mise.rumour." + VAGUE[r.nextInt(VAGUE.length)]);
    }
}
