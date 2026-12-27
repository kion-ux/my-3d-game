package dev.kiso.ninkai.mixin.world;

import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$Context")
public interface SurfaceContextAccessor {
    @Accessor("randomState")
    RandomState ninkai$randomState();

    /** いま見ているブロックのバイオーム */
    @Accessor("biome")
    Supplier<Holder<Biome>> ninkai$biome();
}
