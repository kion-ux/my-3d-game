package dev.kiso.ninkai.mixin.input;

import com.mojang.blaze3d.platform.InputConstants;
import dev.kiso.ninkai.client.input.KeyRouter;
import dev.kiso.ninkai.client.input.NinjaKey;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 忍モード中だけ、忍のキーと重なるバニラ/他MODのキーを黙らせる。判断はすべて {@link KeyRouter}。 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Shadow private int clickCount;

    @Inject(method = "click", at = @At("HEAD"), cancellable = true)
    private static void ninkai$click(InputConstants.Key key, CallbackInfo ci) {
        if (KeyRouter.click(key)) ci.cancel();
    }

    @Inject(method = "set", at = @At("HEAD"), cancellable = true)
    private static void ninkai$set(InputConstants.Key key, boolean down, CallbackInfo ci) {
        if (KeyRouter.set(key, down)) ci.cancel();
    }

    @Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
    private void ninkai$isDown(CallbackInfoReturnable<Boolean> cir) {
        if (KeyRouter.masks((KeyMapping) (Object) this)) cir.setReturnValue(false);
    }

    @Inject(method = "consumeClick", at = @At("HEAD"), cancellable = true)
    private void ninkai$consumeClick(CallbackInfoReturnable<Boolean> cir) {
        if (this.clickCount > 0 && KeyRouter.masks((KeyMapping) (Object) this)) {
            this.clickCount = 0;
            cir.setReturnValue(false);
        }
    }

    /** 忍モードのキーは場面が違うので、設定画面でバニラのキーと「重複」にしない */
    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void ninkai$same(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
        if (other instanceof NinjaKey != (Object) this instanceof NinjaKey) cir.setReturnValue(false);
    }
}
