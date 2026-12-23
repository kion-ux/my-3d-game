package dev.kiso.ninkai.dev.mixin;

import dev.kiso.ninkai.dev.NinkaiDev;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 画面を描かない周でも撮影の時計を進めるための合図 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "runTick", at = @At("TAIL"))
    private void ninkaiDev$endOfLoop(boolean renderLevel, CallbackInfo ci) {
        NinkaiDev.endOfLoop();
    }
}
