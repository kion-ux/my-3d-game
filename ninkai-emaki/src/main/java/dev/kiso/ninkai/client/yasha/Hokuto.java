package dev.kiso.ninkai.client.yasha;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 北の空の七つ星。夜叉を破ると、その星が灯る */
public final class Hokuto {
    private static final ResourceLocation STAR = NkId.of("textures/yasha/hoshi.png");
    /** 柄杓の形。真北・仰角 {@link #UP} を 0 とした、右と上の度 */
    private static final float[][] AT = {{17, 7}, {18.5F, -1.5F}, {7, -4.5F}, {4.5F, 2}, {-5, 4}, {-13, 6.5F}, {-22, 1}};
    private static final int[] TINT = {0x9FE0FF, 0xFFD08A, 0xFF9EB8, 0xC8B6FF, 0xFFA45C, 0xA8E8B8, 0xF2F6FF};
    private static final float UP = 37, FAR = 110;
    private static int kindled = -1, age;

    private Hokuto() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && kindled >= 0) render(e);
        });
    }

    /** その星が灯る瞬間を見せる */
    public static void kindle(Hoshi h) {
        kindled = h.ordinal();
        age = 0;
    }

    static void tick() {
        if (kindled >= 0 && ++age > 200) kindled = -1;
    }

    static void clear() {
        kindled = -1;
    }

    private static void render(RenderLevelStageEvent e) {
        float t = age + e.getPartialTick().getGameTimeDeltaPartialTick(false), in = Mth.clamp(t / 16F, 0, 1) * Mth.clamp((200 - t) / 40F, 0, 1);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, STAR);
        // 視点の向きは、この段ではもう行列に入っている
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < 7; i++) {
            float tw = 0.85F + 0.15F * Mth.sin(t * 0.23F + i * 1.9F);
            star(b, i, 2.7F * tw, 0xDDE8F2, 0.80F * in * tw);
        }
        float f = t - 18;
        if (f > 0) {
            // 一度大きくはじけてから、静かに燃え続ける
            float pop = (float) Math.exp(-f / 7F), up = Mth.clamp(f / 2.5F, 0, 1);
            star(b, kindled, (7.5F + 16F * pop) * up * (1 + 0.05F * Mth.sin(t * 0.5F)), TINT[kindled], in);
            star(b, kindled, (3.6F + 5F * pop) * up, 0xFFFFFF, in);
        }
        MeshData d = b.build();
        if (d != null) BufferUploader.drawWithShader(d);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void star(BufferBuilder b, int i, float size, int rgb, float a) {
        float yaw = AT[i][0] * Mth.DEG_TO_RAD, el = (UP + AT[i][1]) * Mth.DEG_TO_RAD;
        float x = Mth.sin(yaw) * Mth.cos(el), y = Mth.sin(el), z = -Mth.cos(yaw) * Mth.cos(el);
        // 右=(cos,0,sin) 上=右×前
        float rx = Mth.cos(yaw), rz = Mth.sin(yaw), ux = -Mth.sin(yaw) * Mth.sin(el), uy = Mth.cos(el), uz = Mth.cos(yaw) * Mth.sin(el);
        int c = (int) (Mth.clamp(a, 0, 1) * 255) << 24 | rgb;
        for (int k = 0; k < 4; k++) {
            float p = (k == 0 || k == 3 ? -1 : 1) * size, q = (k < 2 ? 1 : -1) * size;
            b.addVertex(x * FAR + rx * p + ux * q, y * FAR + uy * q, z * FAR + rz * p + uz * q).setUv(p < 0 ? 0 : 1, q > 0 ? 0 : 1).setColor(c);
        }
    }
}
