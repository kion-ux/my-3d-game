package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * {@link NkWearables} の物をバニラの人型レンダラに重ねる層。{@link BoneSource} が骨を知っていれば肘・手首・膝まで付いて動き、
 * 知らなければバニラの {@link ModelPart}（頭・胴・腕・脚）に付く。プレイヤーと人型モブには自動で付くので、直接使うのは独自の人型レンダラだけ。
 */
public final class NkWearableLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    /** 体の骨 → バニラのどの部品に付くか */
    private static final Map<String, Integer> PARTS = Map.ofEntries(Map.entry("head", 0), Map.entry("hips", 1), Map.entry("torso", 1), Map.entry("chest", 1),
        Map.entry("arm_r", 2), Map.entry("forearm_r", 2), Map.entry("hand_r", 2), Map.entry("item_r", 2),
        Map.entry("arm_l", 3), Map.entry("forearm_l", 3), Map.entry("hand_l", 3), Map.entry("item_l", 3),
        Map.entry("leg_r", 4), Map.entry("shin_r", 4), Map.entry("foot_r", 4), Map.entry("leg_l", 5), Map.entry("shin_l", 5), Map.entry("foot_l", 5));

    private final Matrix4f root = new Matrix4f(), part = new Matrix4f();
    private final Quaternionf q = new Quaternionf();

    public NkWearableLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbAmount, float partial, float age, float headYaw, float headPitch) {
        Minecraft mc = Minecraft.getInstance();
        NkDraw.Visibility vis = !entity.isInvisible() ? NkDraw.Visibility.NORMAL
            : mc.player != null && !entity.isInvisibleTo(mc.player) ? NkDraw.Visibility.GHOST : NkDraw.Visibility.HIDDEN;
        if (vis == NkDraw.Visibility.HIDDEN) return;
        // バニラのモデル空間 (x,y,z) = (-X, 24-Y, Z)
        root.translation(0F, 1.5F, 0F).scale(-1F / 16F, -1F / 16F, 1F / 16F);
        BoneSource source = BoneSources.find(entity);
        boolean slim = entity instanceof AbstractClientPlayer p && p.getSkin().model() == PlayerSkin.Model.SLIM;
        M model = getParentModel();
        NkWearables.render(entity, (b, out) -> source != null && source.bone(entity, b.name, partial, out) || vanilla(model, b, out), slim, pose.last().pose(), root, buffers, light,
            LivingEntityRenderer.getOverlayCoords(entity, 0F), vis, 0F);
    }

    private boolean vanilla(M model, NkModel.Bone b, Matrix4f out) {
        Integer i = PARTS.get(b.name);
        if (i == null) return false;
        ModelPart p = switch (i) {
            case 0 -> model.head;
            case 1 -> model.body;
            case 2 -> model.rightArm;
            case 3 -> model.leftArm;
            case 4 -> model.rightLeg;
            default -> model.leftLeg;
        };
        PartPose bind = p.getInitialPose();
        // 部品の動き = 今の姿勢 × 束縛姿勢の逆（束縛の角度は人型では0）
        q.rotationZYX(p.zRot, -p.yRot, -p.xRot);
        part.translation(-p.x, 24F - p.y, p.z).rotate(q).scale(p.xScale, p.yScale, p.zScale);
        out.set(part).translate(b.px + bind.x, b.py - (24F - bind.y), b.pz - bind.z);
        return true;
    }

    /** 見つかった人型レンダラすべてに付ける */
    @Nullable
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void attach(LivingEntityRenderer<?, ?> renderer) {
        if (renderer.getModel() instanceof HumanoidModel<?>) ((LivingEntityRenderer) renderer).addLayer(new NkWearableLayer((LivingEntityRenderer) renderer));
    }
}
