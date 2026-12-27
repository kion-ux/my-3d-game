package dev.kiso.ninkai.world.chikei;

import com.mojang.serialization.MapCodec;
import dev.kiso.ninkai.mixin.world.SurfaceContextAccessor;
import net.minecraft.core.Holder;
import net.minecraft.data.worldgen.SurfaceRuleData;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SurfaceRules;

/** 表土の決まり {@code ninkai:shinobi}: 崖と岩には地層を見せ、ほかはバニラの表土に任せる。 */
public final class Omote extends SurfaceRules {
    private Omote() {}

    public enum Source implements SurfaceRules.RuleSource {
        INSTANCE;

        public static final MapCodec<Source> CODEC = MapCodec.unit(INSTANCE);
        private static final KeyDispatchDataCodec<Source> KEY = KeyDispatchDataCodec.of(CODEC);
        private static SurfaceRules.RuleSource vanilla;

        private static synchronized SurfaceRules.RuleSource vanilla() {
            if (vanilla == null) vanilla = SurfaceRuleData.overworld();
            return vanilla;
        }

        @Override
        public KeyDispatchDataCodec<? extends SurfaceRules.RuleSource> codec() {
            return KEY;
        }

        @Override
        public SurfaceRules.SurfaceRule apply(SurfaceRules.Context c) {
            SurfaceRules.SurfaceRule rest = vanilla().apply(c);
            SurfaceContextAccessor a = (SurfaceContextAccessor) (Object) c;
            Land land = LandSculpt.of(a.ninkai$randomState());
            if (land == null) return rest;
            return (x, y, z) -> {
                Tile t = land.tile(x >> 4, z >> 4);
                if (t.plain) return rest.tryApply(x, y, z);
                Holder<Biome> b = a.ninkai$biome().get();
                BlockState s = b.is(BiomeTags.IS_BADLANDS) ? null : t.bare(x, y, z, b.is(Biomes.DESERT) || b.is(Biomes.BEACH));
                if (s == null && !b.is(BiomeTags.IS_BADLANDS) && !b.is(Biomes.DESERT) && !b.is(Biomes.BEACH)) s = t.edge(x, y, z, b.value());
                return s != null ? s : rest.tryApply(x, y, z);
            };
        }
    }
}
