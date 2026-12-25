package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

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

    /** 0=乾いている 1..5=墨が下まで届いた度合い。自作モデルのレンダラもこれと {@link #texture} で重ねる */
    public static int stage(LivingEntity e) {
        if (!NkEffects.has(e, NkEffects.SUMIZOMI)) {
            if (!SINCE.isEmpty()) SINCE.remove(e);
            return 0;
        }
        return 1 + Math.clamp((e.tickCount - SINCE.computeIfAbsent(e, x -> x.tickCount)) / STEP, 0, STAGES - 1);
    }

    public static ResourceLocation texture(int stage) {
        return TEXTURES[stage - 1];
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T e, float limb, float limbSpeed, float partial, float age, float yaw, float pitch) {
        int stage = stage(e);
        if (stage == 0 || e.isInvisible()) return;
        getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(texture(stage))), light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
    }
}
