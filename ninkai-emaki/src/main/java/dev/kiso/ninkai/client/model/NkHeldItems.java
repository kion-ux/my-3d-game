package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * 手に持った物を item_r / item_l の骨に合わせて描く。プレイヤーの骨格を描く側もこれを使えば、バニラの剣も自作の3D忍具も同じ「握り」に収まる。
 */
public final class NkHeldItems {
    /** 握りの骨の座標(ブロック) → バニラの三人称の手持ち座標 */
    private static final Matrix4f GRIP_TO_VANILLA = new Matrix4f()
        .translate(0F, -1.2F / 16F, -2F / 16F)
        .scale(-1F, -1F, 1F)
        .rotateX((float) Math.toRadians(-90))
        .rotateY((float) Math.toRadians(180));
    private static final Matrix4f VANILLA_TO_GRIP = GRIP_TO_VANILLA.invert(new Matrix4f());

    private NkHeldItems() {}

    static void vanillaToGrip(Matrix4f m) {
        m.mul(VANILLA_TO_GRIP);
    }

    /**
     * @param grip pose の空間での item_r / item_l の行列。<b>1単位 = 1px</b>（骨の行列をそのまま掛けた状態）
     */
    public static void render(@Nullable LivingEntity holder, ItemStack stack, HumanoidArm arm, PoseStack pose, Matrix4f grip, MultiBufferSource buffers, int light) {
        if (stack.isEmpty()) return;
        boolean left = arm == HumanoidArm.LEFT;
        pose.pushPose();
        pose.mulPose(grip);
        pose.scale(16F, 16F, 16F);
        pose.mulPose(GRIP_TO_VANILLA);
        Minecraft.getInstance().getItemRenderer().renderStatic(holder, stack, left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, pose,
            buffers, holder == null ? null : holder.level(), light, OverlayTexture.NO_OVERLAY, holder == null ? 0 : holder.getId());
        pose.popPose();
    }

    static ItemStack inHand(LivingEntity e, HumanoidArm arm) {
        return e.getMainArm() == arm ? e.getMainHandItem() : e.getOffhandItem();
    }
}
