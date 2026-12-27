package dev.kiso.ninkai.world.chikei;

import com.mojang.serialization.MapCodec;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 忍びの国の地形: 密度関数・表土・飾りの登録 */
public final class ChikeiInit {
    public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, NkId.of("shinobi_no_kuni"));
    public static final ResourceKey<NoiseGeneratorSettings> SETTINGS = ResourceKey.create(Registries.NOISE_SETTINGS, NkId.of("shinobi_no_kuni"));

    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY = DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, Ninkai.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends SurfaceRules.RuleSource>> RULES = DeferredRegister.create(Registries.MATERIAL_RULE, Ninkai.MOD_ID);

    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Ninkai.MOD_ID);

    static {
        FEATURES.register("kazari", Kazari::new);
        DENSITY.register("chikei", () -> LandPart.CODEC);
        DENSITY.register("sculpt", () -> LandSculpt.CODEC);
        RULES.register("shinobi", () -> Omote.Source.CODEC);
    }

    private ChikeiInit() {}

    public static void init(IEventBus modBus) {
        DENSITY.register(modBus);
        RULES.register(modBus);
        FEATURES.register(modBus);
        NeoForge.EVENT_BUS.addListener(LevelEvent.CreateSpawnPosition.class, Meisho::start);
    }
}
