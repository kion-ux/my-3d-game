package dev.kiso.ninkai.client.jutsu.eiton;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.util.NkId;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * 夜空の窓。模型の形に世界をくり抜き、その向こうに向きだけで決まる夜空を見せる（体の表面に星の絵を貼るのではない）。
 * 型紙（体のある所と距離）を描く → 小さくしてぼかす → 夜空・縁の光・にじむ墨を重ねる、の三段。地に落ちた影も同じ窓で描く。
 * 失敗した時と影MODのシェーダーパック使用中は {@link #usable} が偽になり、呼ぶ側が模型だけで代える。
 */
final class YoruGl {
    private static final Logger LOG = LogUtils.getLogger();
    private static final ResourceLocation KAGE = NkId.of("textures/fx_mesh/eiton/kyojin_kage.png");

    /** 夜空の中身を持つ者。毎フレーム {@link #ugoku} が場所と姿を決める */
    abstract static class Mado {
        final NkModelInstance body;
        /** 足元と、模型の座標から世界（足元が原点、ブロック）への行列 */
        Vec3 ashi = Vec3.ZERO;
        final Matrix4f sugata = new Matrix4f();
        /** 銀河の傾きの基準（体の上と前の間） */
        Vec3 jiku = new Vec3(0, 1, 0);
        /** 背丈（ブロック）、体を描くか */
        float se = 60;
        boolean karada = true;
        /** 夜明けの線の高さ 0..1.4（0=夜）、千切れ、外へにじむ墨、縁の光、星、銀河、流れ星、渦 */
        float ake, kake, nijimi = 0.75F, fuchi = 1, hoshi = 1, ginga = 1, nagare = 1, uzu;
        /** 胸の中に入った目に世界がすべて夜空に見える度合いと、手前に残す半径 */
        float naka, nakaR = 15;
        /** 地の影: 足元、向き、長さ、濃さ、足元の幅（頭の幅に対する割合） */
        Vec3 ne = Vec3.ZERO, muki = new Vec3(0, 0, 1);
        float nagasa = 1, kosa, haba = 0.12F;

        Mado(String model) {
            body = new NkModelInstance(model);
        }

        /** 時刻に合わせて姿を決める。false で終わり */
        abstract boolean ugoku(float now, Vec3 cam);

        /** 胸の場所（世界） */
        Vec3 mune() {
            Vec3 p = body.worldPos("ooi");
            return p == null ? ashi.add(0, se * 0.75, 0) : p;
        }
    }

    private static final List<Mado> MADO = new ArrayList<>();
    private static final Kata KATA = new Kata();
    @Nullable private static FxShader kata, nijimi, awase;
    private static boolean hooked, broken;
    private static ClientLevel level;
    private static long start;
    private static int vao, vbo, ebo, quads, empty, w, h, maskTex, maskDepth, maskFbo, sceneTex, sceneFbo, bw, bh;
    private static final int[] blurTex = new int[2], blurFbo = new int[2];
    @Nullable private static FloatBuffer up;

    private YoruGl() {}

    static boolean usable() {
        if (!hooked) hook();
        return !broken && FxShared.ready() && !FxShared.shaderPack();
    }

    static void add(Mado m) {
        MADO.add(m);
    }

    private static void hook() {
        hooked = true;
        Minecraft mc = Minecraft.getInstance();
        load(mc.getResourceManager());
        if (mc.getResourceManager() instanceof ReloadableResourceManager r) r.registerReloadListener((ResourceManagerReloadListener) YoruGl::load);
        // 世界を描き終えた後、術の層（粒子・メッシュ）より前
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RenderLevelStageEvent.class, YoruGl::stage);
    }

    private static void load(ResourceManager rm) {
        for (FxShader s : new FxShader[] {kata, nijimi, awase}) if (s != null) s.delete();
        kata = FxShader.load(rm, "eiton_yoru", "eiton_yoru_kata");
        nijimi = FxShader.load(rm, "fx_screen", "eiton_yoru_nijimi");
        awase = FxShader.load(rm, "fx_screen", "eiton_yoru");
        broken = kata == null || nijimi == null || awase == null;
        FxShared.restore();
    }

    private static void stage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || MADO.isEmpty()) return;
        ClientLevel now = Minecraft.getInstance().level;
        if (now != level) {
            level = now;
            if (now == null) MADO.clear();
        }
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false), t = FxEngine.ticks() + partial;
        Vec3 cam = e.getCamera().getPosition();
        MADO.removeIf(m -> !m.ugoku(t, cam));
        if (MADO.isEmpty() || !usable()) return;
        try {
            Matrix4f vp = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
            for (Mado m : MADO) kaku(m, vp, cam, (FxEngine.ticks() % 72000 + partial) / 20F);
        } catch (RuntimeException ex) {
            LOG.error("ninkai: 夜空の窓の描画で問題が起きたため、ここだけを止めます", ex);
            broken = true;
        }
        FxShared.restore();
    }

    private static void kaku(Mado m, Matrix4f vp, Vec3 cam, float sec) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensure(main);
        // ---- 型紙
        Vec3 o = m.ashi.subtract(cam);
        m.body.update(NkClock.now(), m.ashi, m.sugata, 0.55F);
        int count = 0;
        if (m.karada && m.kake < 1) {
            KATA.n = -3;
            NkDraw.shape(m.body, m.sugata, KATA);
            count = (KATA.n + 3) / 12;
            float[] v = KATA.v;
            for (int i = 0; i < count * 12; i += 3) {
                v[i] += (float) o.x;
                v[i + 1] += (float) o.y;
                v[i + 2] += (float) o.z;
            }
            send(v, count);
        }
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, maskFbo);
        GlStateManager._viewport(0, 0, w, h);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, new float[] {0, 0, 0, 0});
        GL30C.glClearBufferfv(GL11C.GL_DEPTH, 0, new float[] {1});
        GlStateManager._disableBlend();
        GlStateManager._disableCull();
        if (count > 0) {
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11C.GL_LEQUAL);
            kata.use();
            kata.set("ViewProj", vp);
            GlStateManager._glBindVertexArray(vao);
            GL11C.glDrawElements(GL11C.GL_TRIANGLES, count * 6, GL11C.GL_UNSIGNED_INT, 0L);
        }
        // ---- にじみ
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._glBindVertexArray(empty);
        nijimi.use();
        nijimi.set("Src", 0);
        float step = Math.max(1F, h / 720F) * 1.25F;
        pass(blurFbo[0], maskTex, 0, 0);
        if (count > 0) for (int i = 0; i < 2; i++) {
            pass(blurFbo[1], blurTex[0], step * (1 + i * 1.6F) / bw, 0);
            pass(blurFbo[0], blurTex[1], 0, step * (1 + i * 1.6F) / bh);
        }
        // ---- 世界の奥行きを写し、重ねる
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, sceneFbo);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11C.GL_DEPTH_BUFFER_BIT, GL11C.GL_NEAREST);
        main.bindWrite(true);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11C.GL_ALWAYS);
        GlStateManager._depthMask(true);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        Vec3 c = m.mune().subtract(cam), n = m.ne.subtract(cam);
        awase.use();
        awase.set("InvViewProj", new Matrix4f(vp).invert()).set("ScreenSize", w, h).set("NearFar", 0.05F, Minecraft.getInstance().gameRenderer.getDepthFar())
            .set("Mask", 0).set("Tiles", 1).set("Nijimi", 2).set("SceneDepth", 3).set("Kage", 4)
            .set("Layers", FxShared.tileLayer("noise"), FxShared.tileLayer("flow"), FxShared.tileLayer("slash"), FxShared.tileLayer("smoke"))
            .set("Mune", (float) c.x, (float) c.y, (float) c.z, sec).set("Jiku", (float) m.jiku.x, (float) m.jiku.y, (float) m.jiku.z).set("Hoshi", m.hoshi, m.ginga, m.nagare, m.uzu)
            .set("Ashi", (float) o.x, (float) o.y, (float) o.z, m.se).set("Ake", m.ake, m.kake, m.nijimi, m.fuchi)
            .set("Ne", (float) n.x, (float) n.y, (float) n.z, Math.max(0.01F, m.nagasa)).set("Naka", m.naka, m.nakaR, 0, 0).set("Muki", (float) m.muki.x, (float) m.muki.z, m.kosa, m.haba);
        int kage = Minecraft.getInstance().getTextureManager().getTexture(KAGE).getId();
        bind(4, kage);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
        bind(3, sceneTex);
        bind(2, blurTex[0]);
        GlStateManager._activeTexture(GL13C.GL_TEXTURE1);
        GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, FxShared.tiles());
        bind(0, maskTex);
        GlStateManager._glBindVertexArray(empty);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        GlStateManager._depthFunc(GL11C.GL_LEQUAL);
        // 描く先と読む元が重ならないよう外す
        for (int i : new int[] {4, 3, 2, 0}) bind(i, 0);
    }

    private static void pass(int fbo, int src, float x, float y) {
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, fbo);
        GlStateManager._viewport(0, 0, bw, bh);
        bind(0, src);
        nijimi.set("Way", x, y);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
    }

    private static void bind(int unit, int tex) {
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(tex);
    }

    // ------------------------------------------------------------ 置き場

    private static void send(float[] v, int count) {
        if (vao == 0) {
            vao = GlStateManager._glGenVertexArrays();
            vbo = GlStateManager._glGenBuffers();
            ebo = GlStateManager._glGenBuffers();
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            GL20C.glEnableVertexAttribArray(0);
            GL20C.glVertexAttribPointer(0, 3, GL11C.GL_FLOAT, false, 12, 0L);
        }
        GlStateManager._glBindVertexArray(vao);
        if (up == null || up.capacity() < count * 12) {
            if (up != null) MemoryUtil.memFree(up);
            up = MemoryUtil.memAllocFloat(count * 15);
        }
        up.clear();
        up.put(v, 0, count * 12).flip();
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
        GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, up, GL15C.GL_STREAM_DRAW);
        if (count > quads) {
            quads = count * 5 / 4;
            IntBuffer ix = MemoryUtil.memAllocInt(quads * 6);
            for (int i = 0; i < quads; i++) ix.put(i * 4).put(i * 4 + 1).put(i * 4 + 2).put(i * 4 + 2).put(i * 4 + 3).put(i * 4);
            ix.flip();
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, ix, GL15C.GL_STATIC_DRAW);
            MemoryUtil.memFree(ix);
        }
    }

    private static void ensure(RenderTarget main) {
        if (maskTex != 0 && w == main.width && h == main.height) return;
        if (maskTex != 0) {
            for (int t : new int[] {maskTex, maskDepth, sceneTex, blurTex[0], blurTex[1]}) GlStateManager._deleteTexture(t);
            for (int f : new int[] {maskFbo, sceneFbo, blurFbo[0], blurFbo[1]}) GlStateManager._glDeleteFramebuffers(f);
        }
        w = main.width;
        h = main.height;
        bw = Math.max(1, w / 4);
        bh = Math.max(1, h / 4);
        boolean st = main.isStencilEnabled();
        maskTex = tex(w, h, GL30C.GL_RGBA32F, GL11C.GL_RGBA, GL11C.GL_FLOAT, GL11C.GL_NEAREST);
        maskDepth = tex(w, h, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, GL11C.GL_NEAREST);
        maskFbo = fbo(maskTex, maskDepth, false);
        sceneTex = st ? tex(w, h, GL30C.GL_DEPTH32F_STENCIL8, GL30C.GL_DEPTH_STENCIL, GL30C.GL_FLOAT_32_UNSIGNED_INT_24_8_REV, GL11C.GL_NEAREST) : tex(w, h, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, GL11C.GL_NEAREST);
        sceneFbo = fbo(0, sceneTex, st);
        for (int i = 0; i < 2; i++) {
            blurTex[i] = tex(bw, bh, GL30C.GL_RGBA16F, GL11C.GL_RGBA, GL11C.GL_FLOAT, GL11C.GL_LINEAR);
            blurFbo[i] = fbo(blurTex[i], 0, false);
        }
        if (empty == 0) empty = GlStateManager._glGenVertexArrays();
        LOG.debug("ninkai: 夜空の窓 {}x{}", w, h);
    }

    private static int tex(int w, int h, int internal, int format, int type, int filter) {
        int t = GlStateManager._genTexture();
        bind(0, t);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, filter);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, filter);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
        GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, internal, w, h, 0, format, type, (java.nio.ByteBuffer) null);
        return t;
    }

    private static int fbo(int color, int depth, boolean stencil) {
        int f = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, f);
        if (color != 0) GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, color, 0);
        else {
            GL11C.glDrawBuffer(GL11C.GL_NONE);
            GL11C.glReadBuffer(GL11C.GL_NONE);
        }
        if (depth != 0) GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, stencil ? GL30C.GL_DEPTH_STENCIL_ATTACHMENT : GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depth, 0);
        return f;
    }

    /** 頂点の場所だけを拾う */
    private static final class Kata implements VertexConsumer {
        float[] v = new float[12 * 6000];
        int n = -3;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            n += 3;
            if (n + 3 > v.length) v = Arrays.copyOf(v, v.length * 2);
            v[n] = x;
            v[n + 1] = y;
            v[n + 2] = z;
            return this;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float a, float b) { return this; }
        @Override public VertexConsumer setUv1(int a, int b) { return this; }
        @Override public VertexConsumer setUv2(int a, int b) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    /** 模型(px)を、足元を原点に、向き yaw・仰向けの倒れ具合（度）・大きさ（16px を何ブロックか）で置く行列 */
    static Matrix4f oku(Matrix4f m, Vec3 mae, float taore, float ookisa) {
        return m.identity().rotateY((float) Mth.atan2(mae.x, mae.z)).rotateX(-taore * Mth.DEG_TO_RAD).rotateY(Mth.PI).scale(ookisa / 16F);
    }
}
