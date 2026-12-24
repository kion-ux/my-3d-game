package dev.kiso.ninkai.mixin.input;

import javax.annotation.Nullable;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 創造タブの中身を次に開いた時に作り直させる */
@Mixin(CreativeModeTabs.class)
public interface CreativeTabsAccess {
    @Accessor("CACHED_PARAMETERS")
    static void ninkai$forget(@Nullable CreativeModeTab.ItemDisplayParameters p) {
        throw new AssertionError();
    }
}
