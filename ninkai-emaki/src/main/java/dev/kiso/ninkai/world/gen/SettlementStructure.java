package dev.kiso.ninkai.world.gen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.kiso.ninkai.world.WorldInit;
import dev.kiso.ninkai.world.data.Settlement;
import net.minecraft.core.Holder;
import net.minecraft.resources.RegistryFileCodec;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** 里・町・村。{"type":"ninkai:settlement","settlement":"ninkai:homura", "biomes":…, "step":"surface_structures", "spawn_overrides":{}} */
public final class SettlementStructure extends SiteStructure {
    public static final MapCodec<SettlementStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        settingsCodec(i), RegistryFileCodec.create(Settlement.REGISTRY, Settlement.CODEC, false).fieldOf("settlement").forGetter(s -> s.def)
    ).apply(i, SettlementStructure::new));

    private final Holder<Settlement> def;

    public SettlementStructure(StructureSettings settings, Holder<Settlement> def) {
        super(settings);
        this.def = def;
    }

    @Override
    protected Holder<Settlement> definition() { return def; }

    @Override
    protected boolean plan(SitePlan plan) {
        if (def.value().layout().type().equals("single")) {
            return new SinglePlanner(plan).plan();
        }
        new TownPlanner(plan).plan();
        return true;
    }

    @Override
    public StructureType<?> type() { return WorldInit.SETTLEMENT.get(); }
}
