package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.client.input.KeyRouter;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 手動結印のキーを、他の誰よりも先に受け取る。OSの連打（リピート）と本当の打鍵の区別もここで付ける。 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void ninkai$rawKey(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        if (window == Minecraft.getInstance().getWindow().getWindow() && KeyRouter.rawKey(key, scancode, action)) ci.cancel();
    }

    @Inject(method = "keyPress", at = @At("RETURN"))
    private void ninkai$rawKeyDone(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        KeyRouter.rawKeyDone();
    }
}
