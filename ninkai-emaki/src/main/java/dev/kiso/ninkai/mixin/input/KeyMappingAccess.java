package dev.kiso.ninkai.mixin.input;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** クリック回数と押下状態を、伏せ処理（{@link KeyMappingMixin}）を通さずに読む。 */
@Mixin(KeyMapping.class)
public interface KeyMappingAccess {
    @Accessor("clickCount")
    int ninkai$clicks();

    @Accessor("clickCount")
    void ninkai$clicks(int count);

    @Accessor("isDown")
    boolean ninkai$raw();
}
