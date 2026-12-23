package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/** 戦闘の描画に使う RenderType */
final class CombatRenderTypes extends RenderStateShard {
    /** 加算・両面・奥行きを書かない。軌跡と稲妻用 */
    static final RenderType GLOW = RenderType.create("ninkai_combat_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
        RenderType.CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
            .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));

    private CombatRenderTypes() {
        super("ninkai_combat", () -> { }, () -> { });
    }
}
