package dev.kiso.ninkai.mixin.world;

import dev.kiso.ninkai.world.gen.SiteMask;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 里の中に自然の木・草・池が生えないよう、装飾の間だけ「この里の地面」を覚えておく */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"))
    private void ninkai$enter(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        SiteMask.enter(level, chunk, structures);
    }

    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void ninkai$leave(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        SiteMask.leave();
    }
}
