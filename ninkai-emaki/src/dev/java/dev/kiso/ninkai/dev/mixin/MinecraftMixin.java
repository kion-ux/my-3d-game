package dev.kiso.ninkai.dev.mixin;

import dev.kiso.ninkai.dev.NinkaiDev;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 画面を描かない周でも撮影の時計を進めるための合図 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "runTick", at = @At("TAIL"))
    private void ninkaiDev$endOfLoop(boolean renderLevel, CallbackInfo ci) {
        NinkaiDev.endOfLoop();
    }

    @Shadow @Nullable public ClientLevel level;
    @Shadow @Nullable public abstract Overlay getOverlay();

    /** 読み込み中の画面はソフトウェア描画だと重いので、ほとんど描かない（起動が速くなる） */
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void ninkaiDev$quietLoading(CallbackInfoReturnable<Integer> cir) {
        if (this.level == null || this.getOverlay() != null) cir.setReturnValue(5);
    }
}
