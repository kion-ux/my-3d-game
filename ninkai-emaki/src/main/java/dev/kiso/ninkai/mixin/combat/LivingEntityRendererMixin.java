package dev.kiso.ninkai.mixin.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.combat.CombatState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    @Shadow
    protected abstract float getBob(LivingEntity entity, float partial);

    /** 固まっている間は1フレームごとの補間も止める（位置の補間は呼び出し元で済んでいる） */
    @ModifyVariable(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
        + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float ninkai$holdPartial(float partial, LivingEntity entity, float yaw, float same, PoseStack pose, MultiBufferSource buffers, int light) {
        return CombatState.stiff(entity) ? 1F : partial;
    }

    /** 呼吸や腕の揺れの時計を止める */
    @Redirect(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
        + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getBob(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float ninkai$holdBob(LivingEntityRenderer<?, ?> self, LivingEntity entity, float partial) {
        float bob = getBob(entity, partial);
        CombatState s = CombatState.get(entity);
        if (s == null) return bob;
        if (!CombatState.stiff(entity)) {
            s.frozenBob = Float.NaN;
            return bob;
        }
        if (Float.isNaN(s.frozenBob)) s.frozenBob = bob;
        return s.frozenBob;
    }
}
