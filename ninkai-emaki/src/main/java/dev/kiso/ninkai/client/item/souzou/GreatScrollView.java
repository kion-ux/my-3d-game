package dev.kiso.ninkai.client.item.souzou;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.anim.human.FpFrame;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.item.HeldView;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.item.souzou.GreatScrollItem;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 押し頂いている大絵巻。両手の間に横たえて描く（片手の分は {@link SouzouClient} が隠す） */
final class GreatScrollView {
    private static final Map<LivingEntity, NkModelInstance> SCROLLS = new WeakHashMap<>();
    private static final FpFrame FRAME = new FpFrame();

    private GreatScrollView() {}

    /** 両手で捧げている最中か。受け止めた直後もここが描く */
    static boolean raised(LivingEntity e) {
        return e.isUsingItem() && e.getUseItem().getItem() instanceof GreatScrollItem || GreatScrollFx.caught(e);
    }

    /** 紙の上の字を巡らせる。速さは度/tick */
    static void run(NkModelInstance m, float speed) {
        float[] v = SPEED.computeIfAbsent(m, k -> {
            float[] a = new float[2];
            k.animator.add((mm, motion, time, dt) -> {
                a[1] = (a[1] + a[0] * (float) Math.min(dt, 0.1) * 20F) % 360F;
                for (int i = 1; i <= 3; i++) mm.rotate(mm.bone("ji_" + i), 0F, 0F, a[1]);
            });
            return a;
        });
        v[0] = speed;
    }

    private static final Map<NkModelInstance, float[]> SPEED = new WeakHashMap<>();

    private static Matrix4f between(Vector3f r, Vector3f l, float lift, float fore) {
        Vector3f mid = new Vector3f(r).add(l).mul(0.5F), d = new Vector3f(r).sub(l);
        float roll = (float) Math.atan2(d.y, Math.max(0.5F, Math.hypot(d.x, d.z))), yaw = (float) Math.atan2(-d.z, Math.max(0.5F, d.x));
        // 模型の軸は Z。両手を結ぶ向きへ寝かせる
        return new Matrix4f().translation(mid.x, mid.y + lift, mid.z + fore).rotateY(yaw).rotateZ(roll).rotateY(Mth.HALF_PI);
    }

    static void view(RenderHandEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isInvisible() || e.getHand() != InteractionHand.MAIN_HAND || !raised(p) || !HeldView.frame(p, e.getPartialTick(), FRAME) || Math.max(FRAME.busy[0], FRAME.busy[1]) < 0.3F) return;
        paint(p, between(HeldView.tip(FRAME, 0), HeldView.tip(FRAME, 1), 3.4F, -1.2F).scale(0.72F), e.getPoseStack(), new Matrix4f().scaling(1F / 16F), e.getMultiBufferSource(), e.getPackedLight());
    }

    static void player(RenderPlayerEvent.Post e) {
        if (!(e.getEntity() instanceof AbstractClientPlayer p) || p.isInvisible() || !raised(p) || Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>) return;
        Pose b = PlayerPoser.pose(p, e.getPartialTick());
        Matrix4f root = new Matrix4f();
        PlayerPoser.root(p, e.getPartialTick(), root);
        paint(p, between(tip(b, Rig.HAND_R), tip(b, Rig.HAND_L), 3.2F, 0F), e.getPoseStack(), root, e.getMultiBufferSource(), e.getPackedLight());
    }

    private static Vector3f tip(Pose b, int hand) {
        return b.wrot[hand].transform(new Vector3f(0F, -Rig.HAND, 0F)).add(b.wpos[hand]);
    }

    private static void paint(LivingEntity who, Matrix4f at, PoseStack pose, Matrix4f space, MultiBufferSource buffers, int light) {
        NkModelInstance m = SCROLLS.computeIfAbsent(who, k -> new NkModelInstance("item/banjutsu_no_emaki"));
        if (m.model() == null) return;
        run(m, who.isUsingItem() ? 3F + who.getTicksUsingItem() * 0.9F : 3F);
        Matrix4f root = new Matrix4f(space).mul(at);
        m.update(NkClock.now(), Vec3.ZERO, root, 0.2F);
        NkDraw.model(m, pose.last().pose(), root, buffers, light, OverlayTexture.NO_OVERLAY, NkDraw.Visibility.NORMAL);
    }
}
