package dev.kiso.ninkai.mixin.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 描いていない時でも、描画と同じ体の向き・傾きを計算するために呼ぶ */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererInvoker {
    @Invoker("setupRotations")
    void ninkai$setupRotations(LivingEntity entity, PoseStack pose, float bob, float yBodyRot, float partialTick, float scale);
}
