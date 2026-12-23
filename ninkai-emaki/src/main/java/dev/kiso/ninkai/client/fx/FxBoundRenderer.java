package dev.kiso.ninkai.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/** 見た目がすべて {@link EntityFx} で出る実体のための「何も描かない」レンダラー。{@code event.registerEntityRenderer(TYPE, FxBoundRenderer::new)} */
public class FxBoundRenderer<T extends Entity> extends EntityRenderer<T> {
    public FxBoundRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double x, double y, double z) {
        return false;
    }

    @Override
    public void render(T entity, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {}

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
