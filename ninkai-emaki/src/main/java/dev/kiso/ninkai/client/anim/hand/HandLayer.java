package dev.kiso.ninkai.client.anim.hand;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 三人称の手。バニラの腕の先を切り、指まで動く手に置き換える */
public final class HandLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final Quaternionf arm = new Quaternionf();
    private final Vector3f from = new Vector3f(), to = new Vector3f();

    public HandLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float swing, float amount, float partial, float age, float yaw, float pitch) {
        Pose body = PlayerPoser.current();
        HumanAnimator a = HumanAnimator.peek(p);
        if (body == null || a == null || !a.gloves() || p.isInvisible()) return;
        SkinTone tone = SkinTone.of(p.getSkin().texture());
        pose.pushPose();
        pose.mulPose(PlayerPoser.MODEL_SPACE);
        for (int h = 0; h < 2; h++) {
            int hand = h == 0 ? Rig.HAND_R : Rig.HAND_L, fore = h == 0 ? Rig.FOREARM_R : Rig.FOREARM_L;
            pose.pushPose();
            pose.translate(body.wpos[hand].x, body.wpos[hand].y, body.wpos[hand].z);
            pose.mulPose(body.wrot[hand]);
            // 前腕の向き。捻りは手首に合わせ、袖口がねじ切れないようにする
            body.wrot[fore].transform(to.set(0F, 1F, 0F));
            body.wrot[hand].transformInverse(to);
            arm.rotationTo(from.set(0F, 1F, 0F), to);
            HandMesh.THIRD_PERSON.draw(pose, buffers, body.fingers[h], arm, h == 1, tone, light);
            pose.popPose();
        }
        pose.popPose();
    }
}
