package dev.kiso.ninkai.mixin.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.FxClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 一人称の手より後・GUIより前に、手元のエフェクトと画面演出を差し込む。NeoForge のイベントにはこの位置が無い。 */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow @Final Minecraft minecraft;
    @Shadow private boolean renderHand;

    @Shadow
    protected abstract void bobHurt(PoseStack pose, float partial);

    @Shadow
    protected abstract void bobView(PoseStack pose, float partial);

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void ninkai$afterHand(DeltaTracker delta, CallbackInfo ci) {
        if (!renderHand) return; // パノラマ撮影中
        float partial = delta.getGameTimeDeltaPartialTick(false);
        // 手と同じ揺れを掛ける。投影は直前の手の描画が設定した物がそのまま残っている
        PoseStack bob = new PoseStack();
        bobHurt(bob, partial);
        if (minecraft.options.bobView().get()) bobView(bob, partial);
        boolean sleeping = minecraft.getCameraEntity() instanceof LivingEntity l && l.isSleeping();
        boolean visible = minecraft.options.getCameraType().isFirstPerson() && !sleeping && !minecraft.options.hideGui
            && minecraft.gameMode != null && minecraft.gameMode.getPlayerMode() != GameType.SPECTATOR;
        FxClient.afterHand(new Matrix4f(RenderSystem.getProjectionMatrix()).mul(bob.last().pose()), visible, partial);
    }
}
