package dev.kiso.ninkai.client.fx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;

/**
 * 描画の段取り。世界が描き終わった画面に重ねるだけで、バニラの描画には手を入れない。
 *
 * <pre>
 * 地形の直後   投影デカール（この後に実体が描かれるので、足や体には掛からない）
 * 世界の最後   深度と色を写す → 灯り → 粒子とメッシュ（1回で描く。光は別紙にも書く） → 光のにじみ → 歪み
 * 手の後       手元の層で同じこと
 * 最後         画面全体の演出（色調・集中線・白黒の一瞬）
 * </pre>
 * どの段でも失敗したらその機能を止めるだけで、GL の状態は必ずバニラの既定へ戻す。
 */
final class FxPipeline {
    static final FxPipeline INSTANCE = new FxPipeline();
    private static final Logger LOG = LogUtils.getLogger();
    private static final int BLOOM_LEVELS = 5;

    @Nullable private FxShader quadFull, quadPlain, quadBasic, decal, light, distort, warp, down, up, post;
    private TextureTarget scene;
    private int fxFbo, bloomTex;
    private int attachedColor = -1, attachedDepth = -1;
    private final int[] mipFbo = new int[BLOOM_LEVELS], mipTex = new int[BLOOM_LEVELS], mipW = new int[BLOOM_LEVELS], mipH = new int[BLOOM_LEVELS];
    private int warpFbo, warpTex, warpW, warpH;
    private int emptyVao;
    private int width, height;
    private boolean broken;
    final float[] fogColor = {0, 0, 0, 0};
    float fogStart = 1e6F, fogEnd = 1e6F + 1;
    private final Matrix4f inverse = new Matrix4f();
    int draws;

    void reload(ResourceManager rm) {
        for (FxShader s : new FxShader[] {quadFull, quadPlain, quadBasic, decal, light, distort, warp, down, up, post}) {
            if (s != null) s.delete();
        }
        quadFull = FxShader.load(rm, "fx_quad", "fx_quad", "DEPTH", "REFRACT", "BLOOM");
        quadPlain = FxShader.load(rm, "fx_quad", "fx_quad", "DEPTH", "REFRACT");
        quadBasic = FxShader.load(rm, "fx_quad", "fx_quad");
        decal = FxShader.load(rm, "fx_box", "fx_decal");
        light = FxShader.load(rm, "fx_box", "fx_light");
        distort = FxShader.load(rm, "fx_quad", "fx_distort");
        warp = FxShader.load(rm, "fx_screen", "fx_warp");
        down = FxShader.load(rm, "fx_screen", "fx_bloom_down");
        up = FxShader.load(rm, "fx_screen", "fx_bloom_up");
        post = FxShader.load(rm, "fx_screen", "fx_post");
        broken = quadBasic == null && quadPlain == null;
        restore();
    }

    boolean ready() {
        return !broken && (quadBasic != null || quadPlain != null) && FxTextures.spriteTex != 0;
    }

    boolean decalsUsable() {
        return decal != null && !broken;
    }

    /** 描画中の例外は1回だけ記録し、以後は描かない（ゲームは続く） */
    void fail(String where, Throwable t) {
        LOG.error("ninkai: FX描画({})で問題が起きたため、エフェクト描画を止めます", where, t);
        broken = true;
    }

    // ------------------------------------------------------------ 各段

    /** 地形の直後に、前のフレームで溜めたデカールを今のカメラで描く */
    void drawDecals(FxDraw d, Vec3 drawnFrom, Matrix4f viewProj, Vec3 cam) {
        if (d.decals.isEmpty() || decal == null) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensure(main);
        copy(main, GL11C.GL_DEPTH_BUFFER_BIT);
        FxTextures.syncRamps();
        main.bindWrite(false);
        blend(true);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11C.GL_GEQUAL);
        GlStateManager._enableCull();
        GL11C.glCullFace(GL11C.GL_FRONT);
        decal.use();
        common(decal, viewProj);
        decal.set("Shift", (float) (drawnFrom.x - cam.x), (float) (drawnFrom.y - cam.y), (float) (drawnFrom.z - cam.z));
        d.decals.draw();
        draws++;
        GL11C.glCullFace(GL11C.GL_BACK);
        restore();
    }

    /** 世界または手元の1層ぶん */
    void drawLayer(FxDraw d, Matrix4f viewProj) {
        if (d.quads.isEmpty() && d.warps.isEmpty() && d.lights.isEmpty()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensure(main);
        boolean lights = !d.lights.isEmpty() && light != null && FxQuality.lights();
        boolean soft = FxQuality.softEdges() && quadPlain != null;
        if (lights || soft) copy(main, GL11C.GL_DEPTH_BUFFER_BIT | GL11C.GL_COLOR_BUFFER_BIT);
        FxTextures.syncRamps();

        if (lights) {
            main.bindWrite(false);
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(1, 1, 0, 1);
            GlStateManager._depthMask(false);
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11C.GL_GEQUAL);
            GlStateManager._enableCull();
            GL11C.glCullFace(GL11C.GL_FRONT);
            light.use();
            common(light, viewProj);
            light.set("Shift", 0F, 0F, 0F);
            d.lights.draw();
            draws++;
            GL11C.glCullFace(GL11C.GL_BACK);
        }

        if (!d.quads.isEmpty()) {
            boolean bloom = FxQuality.bloom() && quadFull != null && down != null && up != null && attach(main);
            FxShader s = bloom ? quadFull : soft ? quadPlain : quadBasic != null ? quadBasic : quadPlain;
            if (bloom) {
                GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fxFbo);
                GL30C.glClearBufferfv(GL11C.GL_COLOR, 1, new float[] {0, 0, 0, 0});
            } else {
                main.bindWrite(false);
            }
            blend(false);
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11C.GL_LEQUAL);
            GlStateManager._disableCull();
            s.use();
            common(s, viewProj);
            s.set("DepthOnly", 0F).set("LightCount", d.lightCount).setArray4("LightPos", d.lightPos).setArray4("LightCol", d.lightCol)
                .set("ViewRight", d.right.x, d.right.y, d.right.z, d.time() / 20F).set("ViewUp", d.up.x, d.up.y, d.up.z)
                .set("NearFade", d.hand ? 0.001F : 0.9F);
            d.quads.draw(id -> {
                GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 6);
                GlStateManager._bindTexture(id);
            }, on -> {
                GlStateManager._colorMask(!on, !on, !on, !on);
                GlStateManager._depthMask(on);
                s.set("DepthOnly", on ? 1F : 0F);
            });
            draws += d.quads.lastDraws;
            if (bloom) bloom(main);
        }
        if (!d.warps.isEmpty() && FxQuality.distortion() && distort != null && warp != null) distort(d, main, viewProj);
        restore();
    }

    private void bloom(RenderTarget main) {
        GlStateManager._disableDepthTest();
        GlStateManager._disableBlend();
        down.use();
        down.set("Src", 0);
        GlStateManager._glBindVertexArray(emptyVao);
        int src = bloomTex, sw = width, sh = height;
        for (int i = 0; i < BLOOM_LEVELS; i++) {
            pass(mipFbo[i], mipW[i], mipH[i], src);
            // 1段目は4点の双線形で 1/2 に、以降は少し広めに取る
            down.set("Texel", (i == 0 ? 1F : 1.25F) / sw, (i == 0 ? 1F : 1.25F) / sh).set("First", i == 0 ? 1F : 0F);
            GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
            src = mipTex[i];
            sw = mipW[i];
            sh = mipH[i];
        }
        up.use();
        up.set("Src", 0);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(1, 1, 0, 1);
        for (int i = BLOOM_LEVELS - 1; i > 0; i--) {
            pass(mipFbo[i - 1], mipW[i - 1], mipH[i - 1], mipTex[i]);
            up.set("Texel", 1F / mipW[i], 1F / mipH[i]).set("Gain", 0.85F);
            GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        }
        main.bindWrite(true);
        // 足し込みすぎて白飛びしない「スクリーン」合成
        GlStateManager._blendFuncSeparate(1, GL11C.GL_ONE_MINUS_SRC_COLOR, 0, 1);
        bind(0, mipTex[0]);
        up.set("Texel", 1F / mipW[0], 1F / mipH[0]).set("Gain", 0.34F * dev.kiso.ninkai.client.fx.stage.Stage.bloomGain());
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        draws += BLOOM_LEVELS * 2;
    }

    private void distort(FxDraw d, RenderTarget main, Matrix4f viewProj) {
        pass(warpFbo, warpW, warpH, 0);
        GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, new float[] {0, 0, 0, 0});
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(1, 1, 1, 1);
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        distort.use();
        common(distort, viewProj);
        distort.set("ScreenSize", warpW, warpH).set("LightCount", 0);
        d.warps.draw(id -> { }, null);
        copy(main, GL11C.GL_COLOR_BUFFER_BIT);
        main.bindWrite(true);
        GlStateManager._disableBlend();
        warp.use();
        warp.set("SceneColor", 4).set("Offsets", 0).set("Power", 0.055F);
        bind(4, scene.getColorTextureId());
        bind(0, warpTex);
        GlStateManager._glBindVertexArray(emptyVao);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        draws += 2;
    }

    /** 画面全体の演出 */
    void drawPost(FxScreen screen, float partial) {
        if (post == null || !screen.active()) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensure(main);
        copy(main, GL11C.GL_COLOR_BUFFER_BIT);
        main.bindWrite(true);
        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._colorMask(true, true, true, false);
        post.use();
        bind(4, scene.getColorTextureId());
        array(1, FxTextures.tileTex);
        post.set("SceneColor", 4).set("Tiles", 1).set("NoiseLayer", (float) FxTextures.noiseLayer).set("ScreenSize", width, height).set("NearFar", 0.05F, 1F);
        screen.upload(post, partial);
        GlStateManager._glBindVertexArray(emptyVao);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        draws++;
        restore();
    }

    // ------------------------------------------------------------ 共通

    private void common(FxShader s, Matrix4f viewProj) {
        Minecraft mc = Minecraft.getInstance();
        viewProj.invert(inverse);
        s.set("ViewProj", viewProj).set("InvViewProj", inverse)
            .set("ScreenSize", width, height).set("NearFar", 0.05F, mc.gameRenderer.getDepthFar())
            .set("Sprites", 0).set("Tiles", 1).set("Ramps", 2).set("SceneDepth", 3).set("SceneColor", 4).set("LightMap", 5).set("ExtTex", 6)
            .set("PageSize", (float) FxTextures.PAGE).set("FogColor", fogColor).set("FogRange", fogStart, fogEnd);
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        int lm = RenderSystem.getShaderTexture(2);
        array(0, FxTextures.spriteTex);
        array(1, FxTextures.tileTex);
        bind(2, FxTextures.rampTex);
        bind(3, scene.getDepthTextureId());
        bind(4, scene.getColorTextureId());
        bind(5, lm);
    }

    private static void array(int unit, int tex) {
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
        GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, tex);
    }

    private static void bind(int unit, int tex) {
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(tex);
    }

    private static void pass(int fbo, int w, int h, int src) {
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbo);
        GlStateManager._viewport(0, 0, w, h);
        if (src != 0) bind(0, src);
    }

    private static void blend(boolean decal) {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ZERO, GL11C.GL_ONE);
        GlStateManager._depthMask(false);
    }

    /** main の内容を写す。サンプリングしながら書くことは出来ないため */
    private void copy(RenderTarget main, int mask) {
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, width, height, 0, 0, width, height, mask, GL11C.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);
    }

    private void ensure(RenderTarget main) {
        if (scene != null && width == main.width && height == main.height && scene.isStencilEnabled() == main.isStencilEnabled()) return;
        release();
        width = main.width;
        height = main.height;
        scene = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        if (main.isStencilEnabled()) scene.enableStencil();
        scene.setFilterMode(GL11C.GL_LINEAR);
        if (emptyVao == 0) emptyVao = GlStateManager._glGenVertexArrays();
        bloomTex = texture(width, height, GL30C.GL_R11F_G11F_B10F, GL11C.GL_RGB);
        int w = width, h = height;
        for (int i = 0; i < BLOOM_LEVELS; i++) {
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
            mipW[i] = w;
            mipH[i] = h;
            mipTex[i] = texture(w, h, GL30C.GL_R11F_G11F_B10F, GL11C.GL_RGB);
            mipFbo[i] = framebuffer(mipTex[i]);
        }
        warpW = Math.max(1, width / 2);
        warpH = Math.max(1, height / 2);
        warpTex = texture(warpW, warpH, GL30C.GL_RG16F, GL30C.GL_RG);
        warpFbo = framebuffer(warpTex);
        attachedColor = attachedDepth = -1;
        main.bindWrite(true);
    }

    private static int texture(int w, int h, int internal, int format) {
        int t = GlStateManager._genTexture();
        bind(0, t);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, 33071);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, 33071);
        GlStateManager._texImage2D(GL11C.GL_TEXTURE_2D, 0, internal, w, h, 0, format, GL11C.GL_FLOAT, null);
        return t;
    }

    private static int framebuffer(int tex) {
        int f = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, f);
        GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, tex, 0);
        return f;
    }

    /** 本画面の色と深度に「光の別紙」を足した描き先。失敗したらにじみ無しで続ける */
    private boolean attach(RenderTarget main) {
        if (fxFbo != 0 && attachedColor == main.getColorTextureId() && attachedDepth == main.getDepthTextureId()) return true;
        if (fxFbo == 0) fxFbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fxFbo);
        GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, main.getColorTextureId(), 0);
        GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT1, GL11C.GL_TEXTURE_2D, bloomTex, 0);
        GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, main.isStencilEnabled() ? GL30C.GL_DEPTH_STENCIL_ATTACHMENT : GL30C.GL_DEPTH_ATTACHMENT,
            GL11C.GL_TEXTURE_2D, main.getDepthTextureId(), 0);
        GL20C.glDrawBuffers(new int[] {GL30C.GL_COLOR_ATTACHMENT0, GL30C.GL_COLOR_ATTACHMENT1});
        if (GlStateManager.glCheckFramebufferStatus(GL30C.GL_FRAMEBUFFER) != GL30C.GL_FRAMEBUFFER_COMPLETE) {
            LOG.warn("ninkai: 光のにじみ用の描き先を作れないため、にじみ無しで描きます");
            quadFull = null;
            return false;
        }
        attachedColor = main.getColorTextureId();
        attachedDepth = main.getDepthTextureId();
        return true;
    }

    private void release() {
        if (scene == null) return;
        scene.destroyBuffers();
        GlStateManager._deleteTexture(bloomTex);
        GlStateManager._deleteTexture(warpTex);
        GlStateManager._glDeleteFramebuffers(warpFbo);
        for (int i = 0; i < BLOOM_LEVELS; i++) {
            GlStateManager._deleteTexture(mipTex[i]);
            GlStateManager._glDeleteFramebuffers(mipFbo[i]);
        }
        if (fxFbo != 0) GlStateManager._glDeleteFramebuffers(fxFbo);
        fxFbo = 0;
        scene = null;
    }

    /** バニラが各描画の間に期待している状態へ戻す */
    void restore() {
        for (int i = 6; i >= 0; i--) {
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(0);
            if (i < 2) GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, 0);
        }
        GlStateManager._glUseProgram(0);
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(0);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11C.GL_LEQUAL);
        GlStateManager._depthMask(true);
        GlStateManager._enableCull();
        GL11C.glCullFace(GL11C.GL_BACK);
        GlStateManager._disableBlend();
        RenderSystem.defaultBlendFunc();
        Minecraft mc = Minecraft.getInstance();
        if (mc.getMainRenderTarget() != null) mc.getMainRenderTarget().bindWrite(true);
    }

    /** 地形の霧を写し取る（世界を描き終わると霧は消されるため） */
    void captureFog() {
        float[] c = RenderSystem.getShaderFogColor();
        System.arraycopy(c, 0, fogColor, 0, 4);
        float far = dev.kiso.ninkai.client.fx.stage.Stage.fogStretch(); // 奥義の大物は遠くても霧に沈めない
        fogStart = RenderSystem.getShaderFogStart() * far;
        fogEnd = RenderSystem.getShaderFogEnd() * far;
    }

    void noFog() {
        fogColor[3] = 0;
    }
}
