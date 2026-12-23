package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/** 凍えの段階に応じて体に霜が広がる。凍結すると全身が白く覆われる。 */
public final class FrostLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    /** 霜の量ごとの3枚。段階が進むほど覆う面積が増える（透明度だけでなく模様も広がる） */
    private static final ResourceLocation[] TEXTURES = {
        NkId.of("textures/combat/frost_0.png"), NkId.of("textures/combat/frost_1.png"), NkId.of("textures/combat/frost_2.png")};

    public FrostLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    /** 0=霜なし 1..4=凍えの段階 5=凍結。自作モデルのレンダラもこれと {@link #texture} で霜を重ねられる */
    public static int level(LivingEntity e) {
        return CombatState.has(e, NkEffects.FROZEN) ? 5 : CombatState.chill(e);
    }

    public static ResourceLocation texture(int level) {
        return TEXTURES[level >= 5 ? 2 : level >= 3 ? 1 : 0];
    }

    public static int color(int level) {
        int a = switch (level) {
            case 1 -> 0x8C;
            case 2 -> 0xD8;
            case 3 -> 0xB8;
            case 4 -> 0xF0;
            default -> 0xE8;
        };
        return a << 24 | 0xFFFFFF;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T e, float limb, float limbSpeed, float partial, float age, float yaw, float pitch) {
        int level = level(e);
        if (level == 0 || e.isInvisible()) return;
        getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(texture(level))), light, OverlayTexture.NO_OVERLAY, color(level));
    }
}
