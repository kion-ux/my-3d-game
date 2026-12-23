package dev.kiso.ninkai.client.anim.fp;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.clip.HandShape;
import dev.kiso.ninkai.client.anim.hand.HandMesh;
import dev.kiso.ninkai.client.anim.hand.SkinTone;
import dev.kiso.ninkai.client.anim.human.FpFrame;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.fx.FxPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称の両手。忍モードの間だけバニラの腕に代わって描く。持ち物は、手を使っていない間はバニラに任せる */
public final class FirstPerson {
    /** 待機の手首と肘(視点座標px) */
    private static final Vector3f[] REST = {new Vector3f(6.4F, -6.6F, -11.5F), new Vector3f(-6.8F, -6.2F, -12.5F)};
    private static final Vector3f[] ELBOW = {new Vector3f(9.5F, -13F, -3.5F), new Vector3f(-9.5F, -13F, -4F)};
    private static final float ROLL = 40F, BUSY = 0.3F;
    private static final Quaternionf[] REST_ROT = {look(0), look(1)};

    private static final FpFrame FRAME = new FpFrame();
    private static final Quaternionf ARM = new Quaternionf();
    private static final Vector3f A = new Vector3f(), B = new Vector3f(), C = new Vector3f();
    private static boolean live;

    private FirstPerson() {}

    /** 前腕が肘→手首に沿い、親指が上から ROLL 度内へ倒れた向き */
    private static Quaternionf look(int h) {
        Vector3f y = new Vector3f(ELBOW[h]).sub(REST[h]).normalize();
        Vector3f z = new Vector3f(0, -1, 0).fma(y.y, y).normalize();
        Vector3f x = new Vector3f(y).cross(z);
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, z)).rotateY((h == 0 ? 1 : -1) * ROLL * Mth.DEG_TO_RAD);
    }

    public static void hand(RenderHandEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        HumanAnimator a = p == null ? null : HumanAnimator.peek(p);
        if (a == null || !a.gloves() || p.isScoping() || !HandMesh.FIRST_PERSON.ready()) {
            live = false;
            return;
        }
        if (e.getHand() == InteractionHand.MAIN_HAND || !live) frame(p, a, e.getPartialTick());
        live = true;
        int h = (e.getHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT) ? 0 : 1;
        if (!e.getItemStack().isEmpty() && FRAME.busy[h] < BUSY) return;
        e.setCanceled(true);
        if (FRAME.hidden > 0.98F || p.isInvisible()) return;
        draw(e, h, SkinTone.of(p.getSkin().texture()));
    }

    /** 画面に見えている手の位置。視点座標（ブロック単位） */
    public static boolean anchor(String bone, FxPose out) {
        if (!live) return false;
        Vector3f v = new Vector3f(), d = new Vector3f(0F, 0F, -1F);
        switch (bone) {
            case "hand_r", "item_r", "forearm_r", "hand_l", "item_l", "forearm_l" -> {
                int h = bone.endsWith("_r") ? 0 : 1;
                FRAME.rot[h].transform(v.set(0F, -2F, 0F)).add(FRAME.pos[h]);
                FRAME.rot[h].transform(d.set(0F, -1F, 0F));
            }
            case "mouth", "eyes", "head" -> v.set(0F, -2.5F, -6F);
            default -> {
                for (int h = 0; h < 2; h++) v.add(FRAME.rot[h].transform(new Vector3f(0F, -2.4F, 0F)).add(FRAME.pos[h]));
                v.mul(0.5F);
            }
        }
        out.set(true, v.x / 16F, v.y / 16F, v.z / 16F).look(d.x, d.y, d.z);
        return true;
    }

    private static void frame(LocalPlayer p, HumanAnimator a, float partial) {
        float age = p.tickCount + partial, drop = (1F - a.stance(partial)) * 9F;
        for (int h = 0; h < 2; h++) {
            float s = Mth.sin(age * 0.07F + h * 1.1F);
            FRAME.pos[h].set(REST[h]).add(0F, s * 0.14F - drop, 0F);
            FRAME.rot[h].set(REST_ROT[h]);
            HandShape.RELAXED.copy(FRAME.fingers[h]);
        }
        Pose body = PlayerPoser.pose(p, partial);
        a.firstPerson(p, FRAME, body, partial);
        for (int h = 0; h < 2; h++) FRAME.pos[h].y -= FRAME.hidden * 9F;
    }

    private static void draw(RenderHandEvent e, int h, SkinTone tone) {
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.scale(1F / 16F, 1F / 16F, 1F / 16F);
        Vector3f w = FRAME.pos[h];
        Quaternionf q = FRAME.rot[h];
        pose.translate(w.x, w.y, w.z);
        pose.mulPose(q);
        // 前腕: 手首の自然な向きと、画面の外にある肘の定位置の間をとる
        A.set(h == 0 ? 6.4F : -6.4F, -11.5F, -1F).sub(w).normalize();
        q.transform(B.set(0F, 1F, 0F));
        q.transformInverse(A.fma(0.35F, B).normalize());
        ARM.rotationTo(C.set(0F, 1F, 0F), A);
        HandMesh.FIRST_PERSON.draw(pose, e.getMultiBufferSource(), FRAME.fingers[h], ARM, h == 1, tone, e.getPackedLight());
        pose.popPose();
    }

    /** クリップに書かれた視点の揺れ。手より1フレーム遅れるが、揺れは滑らかなので分からない */
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (!live || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        e.setPitch(e.getPitch() - FRAME.camRot.x);
        e.setYaw(e.getYaw() - FRAME.camRot.y);
        e.setRoll(e.getRoll() + FRAME.camRot.z);
    }
}
