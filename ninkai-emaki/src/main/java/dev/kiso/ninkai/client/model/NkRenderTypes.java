package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.BiFunction;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

/**
 * モデル用の描画種別。主役の描画はバニラの {@code entityCutout} / {@code entityTranslucentCull} をそのまま使い、
 * ここには発光・深度だけ・溶解の補助だけを置く。発光と深度はバニラのシェーダーと頂点形式なので、描画系MODの差し替えも効く。
 */
public final class NkRenderTypes extends RenderType {
    @Nullable private static ShaderInstance dissolveShader;

    private static final Function<ResourceLocation, RenderType> GLOW = Util.memoize(tex -> create("ninkai_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536,
        false, false, CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER).setTextureState(new TextureStateShard(tex, false, false))
            .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setWriteMaskState(COLOR_WRITE).setOverlayState(OVERLAY).createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> GLOW_ADD = Util.memoize(tex -> create("ninkai_glow_add", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
        1536, false, false, CompositeState.builder().setShaderState(RENDERTYPE_EYES_SHADER).setTextureState(new TextureStateShard(tex, false, false))
            .setTransparencyState(LIGHTNING_TRANSPARENCY).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));

    private static final Function<ResourceLocation, RenderType> DEPTH = Util.memoize(tex -> create("ninkai_depth", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536,
        false, false, CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_SHADER).setTextureState(new TextureStateShard(tex, false, false))
            .setTransparencyState(NO_TRANSPARENCY).setWriteMaskState(DEPTH_WRITE).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(false)));

    private static final BiFunction<ResourceLocation, NkModelInstance.Dissolve, RenderType> DISSOLVE = Util.memoize((tex, style) -> create("ninkai_dissolve",
        DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, false, CompositeState.builder()
            .setShaderState(new ShaderStateShard(() -> dissolveShader)).setTextureState(new TextureStateShard(tex, false, false)).setTransparencyState(NO_TRANSPARENCY)
            .setLightmapState(LIGHTMAP).setTexturingState(new RenderStateShard.TexturingStateShard("ninkai_dissolve_" + style.name(), () -> {
                if (dissolveShader != null) {
                    dissolveShader.safeGetUniform("EdgeColor").set((style.color >> 16 & 255) / 255F, (style.color >> 8 & 255) / 255F, (style.color & 255) / 255F, style.glow);
                }
            }, () -> { })).createCompositeState(false)));

    private NkRenderTypes(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }

    static void dissolveShader(ShaderInstance shader) {
        dissolveShader = shader;
    }

    /** 溶解シェーダーが使えるか。使えない環境では半透明で代用する */
    static boolean canDissolve() {
        return dissolveShader != null && !NkCompat.shaderPack();
    }

    public static RenderType glow(ResourceLocation texture, boolean additive) {
        return (additive ? GLOW_ADD : GLOW).apply(texture);
    }

    /** 深度だけを書く。半透明の体の内側が透けて見えるのを防ぐ下塗り */
    public static RenderType depth(ResourceLocation texture) {
        return DEPTH.apply(texture);
    }

    static RenderType dissolve(ResourceLocation texture, NkModelInstance.Dissolve style) {
        return DISSOLVE.apply(texture, style);
    }
}
