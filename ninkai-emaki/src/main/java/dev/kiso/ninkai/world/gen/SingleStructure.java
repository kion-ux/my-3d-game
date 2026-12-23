package dev.kiso.ninkai.world.gen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Settlement;
import net.minecraft.core.Holder;
import net.minecraft.resources.RegistryFileCodec;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** 名所・野営・砦。1棟＋参道＋周りの小屋。書式は集落と同じで、layout.type に関係なく単体として扱う */
public final class SingleStructure extends SiteStructure {
    public static final MapCodec<SingleStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        settingsCodec(i), RegistryFileCodec.create(Settlement.REGISTRY, Settlement.CODEC, false).fieldOf("settlement").forGetter(s -> s.def)
    ).apply(i, SingleStructure::new));

    private final Holder<Settlement> def;

    public SingleStructure(StructureSettings settings, Holder<Settlement> def) {
        super(settings);
        this.def = def;
    }

    @Override
    protected Holder<Settlement> definition() { return def; }

    @Override
    protected boolean plan(SitePlan plan) { return new SinglePlanner(plan).plan(); }

    @Override
    public StructureType<?> type() { return WorldInit.SINGLE.get(); }
}
