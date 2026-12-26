package dev.kiso.ninkai.client.fx.stage;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;

/**
 * 舞台装置の描画。使っていない間は何もしない。どこかで失敗したら、その回から舞台装置だけを止める。
 *
 * <pre>
 * 空の直後     塗り替えた空を全面へ
 * 地形の直後   奥行きを写す ┐ 差が「体」になる
 * 生き物の直後 体の型紙     ┘
 * 世界の最後   術の模型の型紙 → 体の照り返し → 光の溢れ
 * 手の後       影絵
 * </pre>
 */
public final class StageGl {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int LEVELS = 6;
    @Nullable private static FxShader sky, mask, shine, bright, down, up, kage;
    private static TextureTarget copy;
    private static int maskTex, maskFbo, vao, width, height;
    private static final int[] tex = new int[LEVELS], fbo = new int[LEVELS], tw = new int[LEVELS], th = new int[LEVELS];
    private static boolean broken, masked;
    private static double fov = 70;

    private StageGl() {}

    public static void reload(ResourceManager rm) {
        for (FxShader s : new FxShader[] {sky, mask, shine, bright, down, up, kage}) {
            if (s != null) s.delete();
        }
        sky = FxShader.load(rm, "fx_screen", "stage_sky");
        mask = FxShader.load(rm, "fx_screen", "stage_mask");
        shine = FxShader.load(rm, "fx_screen", "stage_shine");
        bright = FxShader.load(rm, "fx_screen", "stage_bright");
        down = FxShader.load(rm, "fx_screen", "fx_bloom_down");
        up = FxShader.load(rm, "fx_screen", "fx_bloom_up");
        kage = FxShader.load(rm, "fx_screen", "stage_kage");
        broken = false;
        SakugaGl.reload(rm);
        FxShared.restore();
    }

    private static boolean wantsMask() {
        return mask != null && (!Stage.SHINES.isEmpty() && FxShared.lights() || Stage.kagePending());
    }

    static void stage(RenderLevelStageEvent e, boolean before) {
        if (broken || !FxShared.ready() || FxShared.shaderPack()) return;
        RenderLevelStageEvent.Stage st = e.getStage();
        try {
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            if (st == RenderLevelStageEvent.Stage.AFTER_SKY) {
                if (before) return;
                if (Stage.skyWeight() > 0.002F && sky != null && e.getCamera().getFluidInCamera() == FogType.NONE) sky(e, partial);
            } else if (st == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
                if (before) return;
                masked = false;
                if (!wantsMask()) return;
                ensure();
                copy(GL11C.GL_DEPTH_BUFFER_BIT);
                masked = true;
            } else if (st == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                if (!before && masked) mask(0);
            } else if (st == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                if (before) {
                    if (masked) copy(GL11C.GL_DEPTH_BUFFER_BIT);
                    return;
                }
                SakugaGl.afterLevel();
                if (masked) {
                    mask(1);
                    if (!Stage.SHINES.isEmpty() && shine != null && FxShared.lights()) shine(e, partial);
                }
                float b = Stage.bloomLevel(partial);
                if (b > 0.01F && bright != null && down != null && up != null && FxShared.bloom()) bloom(b);
            }
        } catch (RuntimeException ex) {
            fail(st.toString(), ex);
        }
    }

    private static void fail(String where, RuntimeException ex) {
        LOG.error("ninkai: 舞台装置の描画({})で問題が起きたため、舞台装置だけを止めます", where, ex);
        broken = true;
        FxShared.restore();
    }

    // ------------------------------------------------------------ 各段

    private static Matrix4f inverse(RenderLevelStageEvent e) {
        return new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()).invert();
    }

    private static void sky(RenderLevelStageEvent e, float partial) {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        flat();
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        sky.use();
        tiles(sky);
        Vec3 g = Stage.skyGlow();
        sky.set("InvViewProj", inverse(e)).set("ScreenSize", width, height).set("NearFar", 0.05F, 1F)
            .setArray4("Tone", java.util.Arrays.copyOf(Stage.tone(), 32)).set("Glow", (float) g.x, (float) g.y, (float) g.z, Stage.seconds(partial))
            .set("Weight", Stage.skyWeight());
        triangle();
        FxShared.restore();
    }

    private static void mask(int pass) {
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, maskFbo);
        GlStateManager._viewport(0, 0, width, height);
        flat();
        if (pass == 0) {
            GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, new float[] {0, 0, 0, 0});
            GlStateManager._disableBlend();
        } else {
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(1, 1, 1, 1);
        }
        mask.use();
        bind(3, copy.getDepthTextureId());
        bind(4, Minecraft.getInstance().getMainRenderTarget().getDepthTextureId());
        mask.set("Before", 3).set("After", 4).set("Pass", (float) pass);
        triangle();
        FxShared.restore();
    }

    private static void shine(RenderLevelStageEvent e, float partial) {
        Camera cam = e.getCamera();
        float[] pos = new float[16], col = new float[16];
        int n = 0;
        for (Glow g : Stage.SHINES) {
            float p = g.level(partial) * g.power;
            if (p <= 0.01F || n >= 4) continue;
            Vec3 at = g.at.get();
            if (at == null || at.distanceTo(cam.getPosition()) > g.reach + 96) continue;
            Vec3 d = at.subtract(cam.getPosition());
            pos[n * 4] = (float) d.x;
            pos[n * 4 + 1] = (float) d.y;
            pos[n * 4 + 2] = (float) d.z;
            pos[n * 4 + 3] = g.reach;
            for (int k = 0; k < 3; k++) col[n * 4 + k] = (g.rgb >> 16 - k * 8 & 255) / 255F * p;
            col[n * 4 + 3] = Math.min(0.8F, g.shade * Math.min(1, p));
            n++;
        }
        if (n == 0) return;
        copy(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        flat();
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_ONE, GL11C.GL_SRC_ALPHA, 0, 1);
        shine.use();
        bind(3, copy.getDepthTextureId());
        bind(4, copy.getColorTextureId());
        bind(5, maskTex);
        var l = cam.getLeftVector();
        var u = cam.getUpVector();
        var f = cam.getLookVector();
        shine.set("Depth", 3).set("SceneColor", 4).set("Mask", 5).set("InvViewProj", inverse(e)).set("ScreenSize", width, height).set("NearFar", 0.05F, Minecraft.getInstance().gameRenderer.getDepthFar())
            .setArray4("Pos", pos).setArray4("Col", col).set("Count", n).set("Right", -l.x, -l.y, -l.z).set("Up", u.x, u.y, u.z).set("Fwd", f.x, f.y, f.z)
            .set("Focal", e.getProjectionMatrix().m11() * height / 2F);
        triangle();
        FxShared.restore();
    }

    private static void bloom(float power) {
        ensure();
        copy(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
        flat();
        GlStateManager._disableBlend();
        bright.use();
        int c = Stage.bloomColor;
        bright.set("Src", 0).set("Dye", (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 0.74F);
        bind(3, copy.getDepthTextureId());
        bright.set("Depth", 3);
        pass(0, copy.getColorTextureId());
        triangle();
        down.use();
        down.set("Src", 0).set("First", 0F);
        for (int i = 1; i < LEVELS; i++) {
            pass(i, tex[i - 1]);
            down.set("Texel", 1.25F / tw[i - 1], 1.25F / th[i - 1]);
            triangle();
        }
        up.use();
        up.set("Src", 0);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(1, 1, 0, 1);
        for (int i = LEVELS - 1; i > 0; i--) {
            pass(i - 1, tex[i]);
            up.set("Texel", 1F / tw[i], 1F / th[i]).set("Gain", 0.9F);
            triangle();
        }
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        GlStateManager._blendFuncSeparate(1, GL11C.GL_ONE_MINUS_SRC_COLOR, 0, 1);
        bind(0, tex[0]);
        up.set("Texel", 1F / tw[0], 1F / th[0]).set("Gain", 0.17F * power);
        triangle();
        FxShared.restore();
    }

    /** 手を描いた後・影絵の前に、画面へ絵を重ねる者（化身の面の内側など）。中から {@link #overlay} を呼ぶ */
    public static final java.util.List<java.util.function.Consumer<Float>> OVERLAYS = new java.util.ArrayList<>();

    /** 今の画面の写し（SceneColor）を渡して、画面いっぱいの絵を1枚描く */
    public static void overlay(FxShader s, Runnable uniforms) {
        if (broken || !FxShared.ready()) return;
        try {
            ensure();
            copy(GL11C.GL_COLOR_BUFFER_BIT);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            flat();
            GlStateManager._disableBlend();
            GlStateManager._colorMask(true, true, true, false);
            s.use();
            tiles(s);
            bind(4, copy.getColorTextureId());
            s.set("SceneColor", 4).set("ScreenSize", width, height);
            uniforms.run();
            triangle();
            FxShared.restore();
        } catch (RuntimeException ex) {
            fail("重ね絵", ex);
        }
    }

    /** 手を描いた後、画面演出の前（FxEngine から） */
    public static void afterHand(float partial) {
        for (java.util.function.Consumer<Float> o : OVERLAYS) o.accept(partial);
        kage(partial);
        SakugaGl.afterHand(partial);
    }

    private static void kage(float partial) {
        if (broken || kage == null || !FxShared.ready()) return;
        Kage.Koma k = Stage.koma();
        boolean pack = FxShared.shaderPack();
        float w = Stage.skyWeight();
        if (!(pack ? w > 0.01F : k != null && masked)) return;
        try {
            ensure();
            copy(GL11C.GL_COLOR_BUFFER_BIT | GL11C.GL_DEPTH_BUFFER_BIT);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            flat();
            GlStateManager._disableBlend();
            GlStateManager._colorMask(true, true, true, false);
            kage.use();
            tiles(kage);
            bind(3, copy.getDepthTextureId());
            bind(4, copy.getColorTextureId());
            bind(5, maskTex);
            kage.set("HandDepth", 3).set("SceneColor", 4).set("Mask", 5).set("ScreenSize", width, height).set("NearFar", 0.05F, 1F).set("Mode", pack ? 1F : 0F);
            if (pack) {
                float[] t = Stage.tone();
                kage.set("Ground", t[21], t[22], t[23], w * t[29]);
            } else {
                Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
                float[] q = Stage.project(Stage.kageFocus(), cam, fov, width / (float) height);
                rgb("Ground", k.ground(), 1);
                rgb("Figure", k.figure(), Stage.kageSeed() * 0.37F);
                rgb("Light", k.light(), k.brush());
                kage.set("Focus", q[0], q[1], q[0] - 0.5F, Math.max(0.15F, q[1] - 0.4F));
            }
            triangle();
            FxShared.restore();
        } catch (RuntimeException ex) {
            fail("影絵", ex);
        }
    }

    private static void rgb(String n, int c, float a) {
        kage.set(n, (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, a);
    }

    static void fov(double v) {
        fov = v;
    }

    // ------------------------------------------------------------ 共通

    static void flat() {
        if (vao == 0) vao = GlStateManager._glGenVertexArrays();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableCull();
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        width = main.width;
        height = main.height;
    }

    static void triangle() {
        GlStateManager._glBindVertexArray(vao);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
    }

    static void tiles(FxShader s) {
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 1);
        GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, FxShared.tiles());
        s.set("Tiles", 1).set("Layers", FxShared.tileLayer("noise"), FxShared.tileLayer("flow"), FxShared.tileLayer("fude"), FxShared.tileLayer("smoke"));
    }

    static void bind(int unit, int t) {
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(t);
    }

    private static void pass(int i, int src) {
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbo[i]);
        GlStateManager._viewport(0, 0, tw[i], th[i]);
        bind(0, src);
    }

    private static void copy(int what) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, what, GL11C.GL_NEAREST);
        main.bindWrite(true);
    }

    private static void ensure() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy != null && copy.width == main.width && copy.height == main.height && copy.isStencilEnabled() == main.isStencilEnabled()) return;
        if (copy != null) {
            copy.destroyBuffers();
            GlStateManager._deleteTexture(maskTex);
            GlStateManager._glDeleteFramebuffers(maskFbo);
            for (int i = 0; i < LEVELS; i++) {
                GlStateManager._deleteTexture(tex[i]);
                GlStateManager._glDeleteFramebuffers(fbo[i]);
            }
        }
        copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        if (main.isStencilEnabled()) copy.enableStencil();
        copy.setFilterMode(GL11C.GL_LINEAR);
        width = main.width;
        height = main.height;
        maskTex = texture(width, height, GL11C.GL_RGBA8, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, GL11C.GL_NEAREST);
        maskFbo = target(maskTex);
        int w = width, h = height;
        for (int i = 0; i < LEVELS; i++) {
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
            tw[i] = w;
            th[i] = h;
            tex[i] = texture(w, h, GL30C.GL_R11F_G11F_B10F, GL11C.GL_RGB, GL11C.GL_FLOAT, GL11C.GL_LINEAR);
            fbo[i] = target(tex[i]);
        }
        main.bindWrite(true);
    }

    private static int texture(int w, int h, int internal, int format, int type, int filter) {
        int t = GlStateManager._genTexture();
        bind(0, t);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, filter);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, filter);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, 33071);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, 33071);
        GlStateManager._texImage2D(GL11C.GL_TEXTURE_2D, 0, internal, w, h, 0, format, type, null);
        return t;
    }

    private static int target(int t) {
        int f = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, f);
        GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, t, 0);
        return f;
    }
}
