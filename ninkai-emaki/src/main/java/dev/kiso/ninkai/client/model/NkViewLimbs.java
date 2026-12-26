package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** 一人称に映る腕と脚へ、着ている物（{@link NkWearables#inView}）を重ねる。腕はバニラの描き方のすぐ後に、同じ部品の姿勢で描く */
public final class NkViewLimbs {
    private static final Matrix4f ROOT = new Matrix4f();

    private NkViewLimbs() {}

    /** @param part いま描き終えた腕の部品 @param long_ 忍モードの腕は、画面の端に切れ目を見せないよう肩の側へ引き伸ばして描かれる。袖も同じだけ伸ばす */
    public static void arm(AbstractClientPlayer p, boolean right, ModelPart part, PoseStack pose, MultiBufferSource buffers, int light, boolean long_) {
        if (p.isInvisible()) return;
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        pose.pushPose();
        part.translateAndRotate(pose);
        // 部品の局所(ブロック, +Y下) ← モデル座標(px, +Y上)。腕の付け根は X=±5, Y=22（細腕は 21.5）
        ROOT.scaling(-1F / 16F, -1F / 16F, 1F / 16F).translate(right ? -5F : 5F, slim ? -21.5F : -22F, 0F);
        String arm = right ? "arm_r" : "arm_l", fore = right ? "forearm_r" : "forearm_l", hand = right ? "hand_r" : "hand_l";
        float x = right ? 5F : -5F, c = (slim ? 5.5F : 6F) * (right ? 1F : -1F), y = slim ? 21.5F : 22F;
        NkWearables.view(p, right ? 0 : 1, (name, out) -> {
            if (name.equals(arm)) {
                out.translation(x, y, 0F);
                if (long_) out.translate(0F, 18F - y, 0F).scale(1F, 2.45F, 1F).translate(0F, y - 18F, 0F);
            } else if (name.equals(fore)) out.translation(c, 18F, 0F);
            else if (name.equals(hand)) out.translation(c, 15F, 0F);
            else return false;
            return true;
        }, slim, pose.last().pose(), ROOT, buffers, light);
        pose.popPose();
    }

    /** pose は股関節が原点(px, +Y上)で、脚は -Y へ伸びる。@param knee 膝の曲げ @param foot 足首の反り（度） */
    public static void leg(AbstractClientPlayer p, int h, PoseStack pose, MultiBufferSource buffers, int light, float knee, float foot) {
        ROOT.translation(h == 0 ? -1.9F : 1.9F, -12F, 0F);
        String leg = h == 0 ? "leg_r" : "leg_l", shin = h == 0 ? "shin_r" : "shin_l", sole = h == 0 ? "foot_r" : "foot_l";
        float x = h == 0 ? 1.9F : -1.9F;
        NkWearables.view(p, 2 + h, (name, out) -> {
            if (name.equals(leg)) out.translation(x, 12F, 0F);
            else if (name.equals(shin)) out.translation(x, 6F, 0F).rotateX(-knee * Mth.DEG_TO_RAD);
            else if (name.equals(sole)) out.translation(x, 6F, 0F).rotateX(-knee * Mth.DEG_TO_RAD).translate(0F, -4F, 0F).rotateX(foot * Mth.DEG_TO_RAD);
            else return false;
            return true;
        }, false, pose.last().pose(), ROOT, buffers, light);
    }
}
