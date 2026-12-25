package dev.kiso.ninkai.mixin.anim;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** マントの部品（外套を羽織っている間だけ隠すため） */
@Mixin(PlayerModel.class)
public interface PlayerModelAccess {
    @Accessor("cloak")
    ModelPart ninkai$cloak();
}
