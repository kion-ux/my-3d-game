package dev.kiso.ninkai.mixin.world;

import dev.kiso.ninkai.world.gen.SiteMask;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ConfiguredFeature.class)
public abstract class ConfiguredFeatureMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void ninkai$keepOut(WorldGenLevel level, ChunkGenerator gen, RandomSource random, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (SiteMask.blocks(pos)) {
            cir.setReturnValue(false);
        }
    }
}
