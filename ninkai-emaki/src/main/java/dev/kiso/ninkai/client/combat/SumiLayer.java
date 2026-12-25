package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 墨染みの体。頭と肩から掛かった墨が、筋になって足の方へ伝い落ちていく（tools/combat/art.py の sumi） */
public final class SumiLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    /** 伝い落ちる段の数と、1段の tick */
    private static final int STAGES = 5, STEP = 6;
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[STAGES];
    /** 濡れ始めの時刻 */
    private static final Map<LivingEntity, Integer> SINCE = new WeakHashMap<>();

    static {
        for (int i = 0; i < STAGES; i++) TEXTURES[i] = NkId.of("textures/combat/sumi_" + i + ".png");
    }

    public SumiLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    /** 0=乾いている 1..5=墨が下まで届いた度合い。自作モデルのレンダラもこれと {@link #coat} で重ねる */
    public static int stage(LivingEntity e) {
        if (!NkEffects.has(e, NkEffects.SUMIZOMI)) {
            if (!SINCE.isEmpty()) SINCE.remove(e);
            return 0;
        }
        return 1 + Math.clamp((e.tickCount - SINCE.computeIfAbsent(e, x -> x.tickCount)) / STEP, 0, STAGES - 1);
    }

    private static ResourceLocation texture(int stage) {
        return TEXTURES[stage - 1];
    }

    /** 頂点の高さと面の向きから墨の筋を貼る。体の展開図に関わらず、筋は必ず真下へ落ちる */
    public static VertexConsumer coat(MultiBufferSource buffers, LivingEntity e, float partial, int stage) {
        Vec3 o = e.getPosition(partial).subtract(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        return new Coat(buffers.getBuffer(RenderType.entityTranslucent(texture(stage))), (float) o.x, (float) o.y, (float) o.z, Math.max(0.3F, e.getBbHeight() * 1.04F));
    }

    private record Coat(VertexConsumer to, float ox, float oy, float oz, float tall) implements VertexConsumer {
        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            float q = Mth.sqrt(nx * nx + nz * nz), dx = x - ox, dz = z - oz, down = Mth.clamp(1 - (y - oy) / tall, 0.01F, 0.99F);
            // 上を向く面は溜まりの所を、横を向く面は面に沿って
            if (q < 0.35F) to.addVertex(x, y, z, color, dx * 0.5F, Mth.clamp(down * 0.3F + Mth.abs(dz) * 0.12F, 0.01F, 0.99F), overlay, light, nx, ny, nz);
            else to.addVertex(x, y, z, color, (dx * nz - dz * nx) / q * 0.5F + (Mth.abs(nx) > Mth.abs(nz) ? 0.37F : 0), down, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T e, float limb, float limbSpeed, float partial, float age, float yaw, float pitch) {
        int stage = stage(e);
        if (stage == 0 || e.isInvisible()) return;
        getParentModel().renderToBuffer(pose, coat(buffers, e, partial, stage), light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
    }
}
