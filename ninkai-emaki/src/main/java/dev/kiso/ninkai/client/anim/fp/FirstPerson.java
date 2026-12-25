package dev.kiso.ninkai.client.anim.fp;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.client.anim.human.ChakraArms;
import dev.kiso.ninkai.client.anim.human.FpFrame;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.model.NkClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一人称の両腕。忍モードの間は、本人のバニラの腕を2本とも構えて見せる。持ち物は、腕を使っていない間はバニラに任せる */
public final class FirstPerson {
    /** 待機の手首と肘(視点座標px) */
    private static final Vector3f[] REST = {new Vector3f(8.6F, -8.2F, -13.0F), new Vector3f(-9.0F, -7.8F, -13.6F)};
    private static final Vector3f[] ELBOW = {new Vector3f(11.6F, -14.5F, -6.6F), new Vector3f(-11.6F, -14.5F, -7.0F)};
    private static final float BUSY = 0.3F;
    private static final Quaternionf[] REST_ROT = {look(0), look(1)};

    private static final FpFrame FRAME = new FpFrame();
    private static boolean live;
    /** 本人の腕を描いた側 */
    private static final boolean[] SHOWN = new boolean[2];

    /** 残像: 少し前の両腕。印を速く結ぶほど尾を引く */
    private static final int TRAIL = 24;
    private static final Vector3f[][] PAST_POS = new Vector3f[TRAIL][2];
    private static final Quaternionf[][] PAST_ROT = new Quaternionf[TRAIL][2];
    private static final double[] PAST_AT = new double[TRAIL];
    private static int head;

    static {
        for (int i = 0; i < TRAIL; i++) {
            PAST_AT[i] = Double.NEGATIVE_INFINITY;
            for (int h = 0; h < 2; h++) {
                PAST_POS[i][h] = new Vector3f();
                PAST_ROT[i][h] = new Quaternionf();
            }
        }
    }

    /** 一人称の腕に重ねて描く物（籠手・術の鎧など）。pose は手首の支点が原点の骨座標(px、腕は +Y が肘の側、-Y が腕の先) */
    @FunctionalInterface
    public interface ArmLayer {
        void draw(LocalPlayer p, int hand, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light, float partial);
    }

    public static final java.util.List<ArmLayer> LAYERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private FirstPerson() {}

    /** 前腕が肘→手首に沿い、甲が上を向いた向き */
    private static Quaternionf look(int h) {
        Vector3f y = new Vector3f(ELBOW[h]).sub(REST[h]).normalize();
        Vector3f z = new Vector3f(1F, 0F, 0F).cross(y).normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(new Vector3f(y).cross(z), y, z));
    }

    public static void hand(RenderHandEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        HumanAnimator a = p == null ? null : HumanAnimator.peek(p);
        if (a == null || !a.arms() || p.isScoping()) {
            live = SHOWN[0] = SHOWN[1] = false;
            return;
        }
        if (e.getHand() == InteractionHand.MAIN_HAND || !live) frame(p, a, e.getPartialTick());
        live = true;
        if (e.getHand() == InteractionHand.MAIN_HAND) legs(e, p, a);
        int h = (e.getHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT) ? 0 : 1;
        SHOWN[h] = false;
        if (!e.getItemStack().isEmpty() && FRAME.busy[h] < BUSY && !dev.kiso.ninkai.client.combat.melee.Bosom.hides(p, e.getItemStack())) return;
        e.setCanceled(true);
        if (FRAME.hidden > 0.98F || p.isInvisible()) return;
        SHOWN[h] = true;
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.scale(1F / 16F, 1F / 16F, 1F / 16F);
        pose.pushPose();
        place(pose, FRAME.pos[h], FRAME.rot[h]);
        PlayerPoser.drawViewArm(p, h, pose, e.getMultiBufferSource(), e.getPackedLight());
        for (ArmLayer l : LAYERS) l.draw(p, h, pose, e.getMultiBufferSource(), e.getPackedLight(), e.getPartialTick());
        int glow = ChakraArms.color(a, e.getPartialTick());
        if (glow != 0) PlayerPoser.drawViewArm(p, h, pose, e.getMultiBufferSource().getBuffer(ChakraArms.TYPE), e.getPackedLight(), glow, ChakraArms.flow());
        pose.popPose();
        trail(e, p, a, h);
        pose.popPose();
    }

    /** 滑り込みの間、行く手へ突き出した左足と、畳んだ右膝が画面の下に見える */
    private static void legs(RenderHandEvent e, LocalPlayer p, HumanAnimator a) {
        float w = a.sliding();
        if (w < 0.02F || p.isInvisible()) return;
        PoseStack pose = e.getPoseStack();
        float t = p.tickCount + e.getPartialTick(), sink = (1F - w) * 9F;
        pose.pushPose();
        pose.scale(1F / 16F, 1F / 16F, 1F / 16F);
        for (int h = 0; h < 2; h++) {
            float shake = 0.10F * Mth.sin(t * 1.9F + h * 2F) + 0.06F * Mth.sin(t * 3.1F + h);
            pose.pushPose();
            pose.translate(h == 0 ? 5.2F : -1.9F, (h == 0 ? -7.9F : -7.7F) + shake - sink, h == 0 ? -8.5F : -9.5F + sink * 0.5F);
            pose.mulPose(new Quaternionf().rotationYXZ((h == 0 ? -16F : 5F) * Mth.DEG_TO_RAD, (h == 0 ? 118F : 98F) * Mth.DEG_TO_RAD, (h == 0 ? 16F : -4F) * Mth.DEG_TO_RAD));
            PlayerPoser.drawViewLeg(p, h, pose, e.getMultiBufferSource(), e.getPackedLight(), h == 0 ? 104F : 7F, h == 0 ? -10F : 14F);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void place(PoseStack pose, Vector3f w, Quaternionf q) {
        pose.translate(w.x, w.y, w.z);
        pose.mulPose(q);
    }

    private static void trail(RenderHandEvent e, LocalPlayer p, HumanAnimator a, int h) {
        float k = a.signs.speed * a.signs.weight;
        if (k < 0.05F) return;
        VertexConsumer out = null;
        double now = NkClock.now();
        Vector3f w = new Vector3f();
        Quaternionf q = new Quaternionf();
        for (int i = 1; i <= 3; i++) {
            if (!past(now - i * 0.42, h, w, q)) return;
            float far = Mth.clamp((w.distance(FRAME.pos[h]) - 0.25F) / 1.6F, 0F, 1F);
            int alpha = (int) (k * far * (0.44F - i * 0.10F) * 255F);
            if (alpha < 4) continue;
            if (out == null) out = e.getMultiBufferSource().getBuffer(RenderType.entityTranslucentEmissive(p.getSkin().texture()));
            PoseStack pose = e.getPoseStack();
            pose.pushPose();
            place(pose, w, q);
            PlayerPoser.drawViewArm(p, h, pose, out, e.getPackedLight(), alpha << 24 | a.auraColor() & 0xFFFFFF, 0F);
            pose.popPose();
        }
    }

    /** t の時の腕を、控えの間を補って取り出す */
    private static boolean past(double t, int h, Vector3f pos, Quaternionf rot) {
        for (int i = 0; i < TRAIL - 1; i++) {
            int b = Math.floorMod(head - i, TRAIL), a = Math.floorMod(b - 1, TRAIL);
            if (PAST_AT[a] > t) continue;
            if (PAST_AT[b] < t || t - PAST_AT[a] > 3) return false;
            float k = (float) ((t - PAST_AT[a]) / Math.max(PAST_AT[b] - PAST_AT[a], 1.0e-4));
            PAST_POS[a][h].lerp(PAST_POS[b][h], k, pos);
            PAST_ROT[a][h].slerp(PAST_ROT[b][h], k, rot);
            return true;
        }
        return false;
    }

    /** 画面に見えている腕の先の位置。視点座標（ブロック単位） */
    public static boolean anchor(String bone, FxPose out) {
        if (!live) return false;
        Vector3f v = new Vector3f(), d = new Vector3f(0F, 0F, -1F);
        switch (bone) {
            case "hand_r", "item_r", "forearm_r", "hand_l", "item_l", "forearm_l" -> {
                int h = bone.endsWith("_r") ? 0 : 1;
                tip(h, v);
                FRAME.rot[h].transform(d.set(0F, -1F, 0F));
            }
            case "mouth", "eyes", "head" -> v.set(0F, -2.5F, -6F);
            default -> v.add(tip(0, new Vector3f())).add(tip(1, new Vector3f())).mul(0.5F);
        }
        out.set(true, v.x / 16F, v.y / 16F, v.z / 16F).look(d.x, d.y, d.z);
        return true;
    }

    /** 画面に見えている前腕（0=右 1=左）の骨の行列。骨の局所(px) → 視点座標(ブロック)。腕に重ねる鎧などに使う。その腕を描いていなければ false */
    public static boolean arm(int h, Matrix4f out) {
        if (!live || !SHOWN[h]) return false;
        out.scaling(1F / 16F).translate(FRAME.pos[h]).rotate(FRAME.rot[h]).translate(0F, Rig.LOWER, 0F);
        return true;
    }

    private static Vector3f tip(int h, Vector3f out) {
        return FRAME.rot[h].transform(out.set(0F, -Rig.HAND, 0F)).add(FRAME.pos[h]);
    }

    private static void frame(LocalPlayer p, HumanAnimator a, float partial) {
        float age = p.tickCount + partial, drop = (1F - a.stance(partial)) * 11F;
        for (int h = 0; h < 2; h++) {
            float s = Mth.sin(age * 0.07F + h * 1.1F);
            FRAME.pos[h].set(REST[h]).add(0F, s * 0.16F - drop, 0F);
            FRAME.rot[h].set(REST_ROT[h]);
        }
        Pose body = PlayerPoser.pose(p, partial);
        a.firstPerson(p, FRAME, body, partial);
        dev.kiso.ninkai.client.anim.body.BodyView.apply(p, FRAME);
        for (int h = 0; h < 2; h++) FRAME.pos[h].y -= FRAME.hidden * 11F;
        head = (head + 1) % TRAIL;
        PAST_AT[head] = NkClock.now();
        for (int h = 0; h < 2; h++) {
            PAST_POS[head][h].set(FRAME.pos[h]);
            PAST_ROT[head][h].set(FRAME.rot[h]);
        }
    }

    /** クリップに書かれた視点の揺れ。腕より1フレーム遅れるが、揺れは滑らかなので分からない */
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (!live || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        e.setPitch(e.getPitch() - FRAME.camRot.x);
        e.setYaw(e.getYaw() - FRAME.camRot.y);
        e.setRoll(e.getRoll() + FRAME.camRot.z);
    }
}
