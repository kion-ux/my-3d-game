package dev.kiso.ninkai.world.gen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.world.WorldInit;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/**
 * バニラの random_spread に「複数の構造物の組から離す」を足した配置。
 * バニラの exclusion_zone は1組しか書けず、里・町・野営・村が重なってしまうため。
 *
 * <pre>{"type":"ninkai:apart","spacing":48,"separation":24,"salt":…,"frequency":1.0,
 *  "apart":[{"set":"minecraft:villages","chunks":10}]}</pre>
 */
public final class ApartPlacement extends RandomSpreadStructurePlacement {
    public record Apart(ResourceKey<StructureSet> set, int chunks) {
        static final Codec<Apart> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceKey.codec(Registries.STRUCTURE_SET).fieldOf("set").forGetter(Apart::set),
            Codec.intRange(1, 24).fieldOf("chunks").forGetter(Apart::chunks)).apply(i, Apart::new));
    }

    public static final MapCodec<ApartPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.intRange(1, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
        Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
        Codec.INT.fieldOf("salt").forGetter(p -> p.salt()),
        Codec.floatRange(0, 1).optionalFieldOf("frequency", 1F).forGetter(p -> p.frequency()),
        Apart.CODEC.listOf().optionalFieldOf("apart", List.of()).forGetter(p -> p.apart)
    ).apply(i, ApartPlacement::new));

    private final List<Apart> apart;

    public ApartPlacement(int spacing, int separation, int salt, float frequency, List<Apart> apart) {
        super(Vec3i.ZERO, FrequencyReductionMethod.DEFAULT, frequency, salt, Optional.empty(), spacing, separation, RandomSpreadType.LINEAR);
        this.apart = apart;
    }

    @Override
    public boolean applyInteractionsWithOtherStructures(ChunkGeneratorStructureState state, int x, int z) {
        for (Apart a : apart) {
            for (Holder<StructureSet> h : state.possibleStructureSets()) {
                if (h.is(a.set) && state.hasStructureChunkInRange(h, x, z, a.chunks)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public StructurePlacementType<?> type() { return WorldInit.APART.get(); }
}
