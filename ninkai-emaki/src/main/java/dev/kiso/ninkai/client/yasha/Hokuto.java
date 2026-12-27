package dev.kiso.ninkai.client.yasha;

import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.multiplayer.ClientLevel;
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
    /** 北辰。柄杓の口の二つ星を、五つ分のばした先 */
    private static final float[] HOKUSHIN = {23, -27};
    private static final float UP = 37, FAR = 110;
    private static int kindled = -1, age, lit;

    private Hokuto() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && kindled >= 0) render(e);
            else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY && kindled < 0 && lit != 0) night(e);
        });
    }

    /** 自分が灯した星 */
    static int mine() {
        return lit;
    }

    static void lit(int stars) {
        lit = stars;
    }

    static int tint(int star) {
        return TINT[star];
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

    /** 晴れた夜の北の空に、灯した星だけが座を占めている */
    private static void night(RenderLevelStageEvent e) {
        ClientLevel l = Minecraft.getInstance().level;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (l == null || l.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL) return;
        float a = Mth.clamp(l.getStarBrightness(pt) * 2.2F, 0, 1) * (1 - l.getRainLevel(pt)), t = l.getGameTime() % 24000 + pt;
        if (a <= 0.02F || Ame.weight() > 0.01F) return;
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().mul(e.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, STAR);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < 7; i++) {
            float tw = 0.88F + 0.12F * Mth.sin(t * 0.11F + i * 1.9F);
            if ((lit & 1 << i) != 0) {
                star(b, i, 6.4F * tw, TINT[i], 0.85F * a);
                star(b, i, 3.2F * tw, 0xFFFFFF, a);
            } else star(b, i, 1.7F, 0x9FB0C4, 0.55F * a);
        }
        if (lit == Hoshi.FULL) {
            star(b, HOKUSHIN, 11 + 0.8F * Mth.sin(t * 0.07F), 0xDCE8FF, 0.8F * a);
            star(b, HOKUSHIN, 5, 0xFFFFFF, a);
        }
        MeshData d = b.build();
        if (d != null) BufferUploader.drawWithShader(d);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void render(RenderLevelStageEvent e) {
        draw(e.getPartialTick().getGameTimeDeltaPartialTick(false));
    }

    /** 灯った瞬間の七つ星を、水鏡の中にも置く。行列は呼ぶ側が逆さにしてある */
    static void mirror(float pt) {
        if (kindled >= 0) draw(pt);
    }

    private static void draw(float pt) {
        float t = age + pt, in = Mth.clamp(t / 16F, 0, 1) * Mth.clamp((200 - t) / 40F, 0, 1);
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
            star(b, i, 5.0F * tw, 0xDDE8F2, in * tw);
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
        star(b, AT[i], size, rgb, a);
    }

    private static void star(BufferBuilder b, float[] at, float size, int rgb, float a) {
        float yaw = at[0] * Mth.DEG_TO_RAD, el = (UP + at[1]) * Mth.DEG_TO_RAD;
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
