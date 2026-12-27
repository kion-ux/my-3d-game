package dev.kiso.ninkai.client.jutsu.hyoton;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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
import org.lwjgl.opengl.GL31C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * 氷遁の奥義だけの描画口。後ろの景色を曲げて映す氷と、世界の奥行きから場所を起こして掛ける影・霜のために、
 * 世界を描き終えた直後（術の粒子やメッシュより先）に、画面の色と奥行きの写しを持って描く。
 * 失敗したらこの口だけが止まる。
 */
final class KooriGl {
    private static final Logger LOG = LogUtils.getLogger();

    /** 舞台に置いた物。毎フレーム呼ばれ、false を返すと片付く */
    interface Scene {
        boolean draw(Frame f);

        /** 片付け（GPU の置き場を返す） */
        default void close() {}
    }

    /** このフレームの眺め */
    static final class Frame {
        final Matrix4f viewProj = new Matrix4f(), inverse = new Matrix4f();
        Vec3 cam = Vec3.ZERO;
        float partial;
        long tick;

        /** 使い始める。ScreenSize ViewProj InvViewProj はここで入る */
        FxShader use(FxShader s) {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            s.use();
            return s.set("ViewProj", viewProj).set("InvViewProj", inverse).set("ScreenSize", (float) main.width, (float) main.height);
        }

        FxShader at(FxShader s, String name, Vec3 p) {
            return s.set(name, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z));
        }
    }

    /** 四角形の集まり。頂点の値の並びは作る時に決める */
    static final class Mesh {
        private final int[] parts;
        private final int stride;
        float[] v = new float[4096];
        int n;
        private int vao, vbo, ebo;

        Mesh(int... parts) {
            this.parts = parts;
            int s = 0;
            for (int p : parts) s += p;
            stride = s;
        }

        void put(float... a) {
            if (n + a.length > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            System.arraycopy(a, 0, v, n, a.length);
            n += a.length;
        }

        int quads() {
            return n / stride / 4;
        }

        private void upload() {
            vao = GlStateManager._glGenVertexArrays();
            vbo = GlStateManager._glGenBuffers();
            ebo = GlStateManager._glGenBuffers();
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            FloatBuffer f = MemoryUtil.memAllocFloat(n);
            f.put(v, 0, n).flip();
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, f, GL15C.GL_STATIC_DRAW);
            MemoryUtil.memFree(f);
            IntBuffer q = MemoryUtil.memAllocInt(quads() * 6);
            for (int i = 0; i < quads(); i++) q.put(i * 4).put(i * 4 + 1).put(i * 4 + 2).put(i * 4 + 2).put(i * 4 + 3).put(i * 4);
            q.flip();
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, q, GL15C.GL_STATIC_DRAW);
            MemoryUtil.memFree(q);
            long at = 0;
            for (int i = 0; i < parts.length; i++) {
                GL20C.glEnableVertexAttribArray(i);
                GL20C.glVertexAttribPointer(i, parts[i], GL11C.GL_FLOAT, false, stride * 4, at);
                at += parts[i] * 4L;
            }
        }

        /** copies 個（gl_InstanceID で並べる） */
        void draw(int copies) {
            if (n == 0) return;
            if (vao == 0) upload();
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL31C.glDrawElementsInstanced(GL11C.GL_TRIANGLES, quads() * 6, GL11C.GL_UNSIGNED_INT, 0, copies);
        }

        void delete() {
            if (vao == 0) return;
            GlStateManager._glDeleteVertexArrays(vao);
            GlStateManager._glDeleteBuffers(vbo);
            GlStateManager._glDeleteBuffers(ebo);
            vao = 0;
        }
    }

    private static final List<Scene> LIVE = new ArrayList<>();
    private static final Map<String, FxShader> SHADERS = new HashMap<>();
    private static final Frame FRAME = new Frame();
    @Nullable private static ClientLevel level;
    private static boolean broken, listening;
    @Nullable private static TextureTarget copy;
    private static int emptyVao;

    private KooriGl() {}

    static boolean usable() {
        return !broken && FxShared.ready();
    }

    static void add(Scene s) {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.class, KooriGl::stage);
        }
        ClientLevel now = Minecraft.getInstance().level;
        if (now != level) {
            // 前の世界の残りだけを片付ける。いま足した物まで消さないよう、ここで世界を覚える
            LIVE.forEach(Scene::close);
            LIVE.clear();
            level = now;
        }
        LIVE.add(s);
    }

    private static void stage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || LIVE.isEmpty()) return;
        ClientLevel now = Minecraft.getInstance().level;
        if (now != level || !usable()) {
            LIVE.forEach(Scene::close);
            LIVE.clear();
            level = now;
            return;
        }
        FRAME.viewProj.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        FRAME.inverse.set(FRAME.viewProj).invert();
        FRAME.cam = e.getCamera().getPosition();
        FRAME.partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        FRAME.tick = FxEngine.ticks();
        try {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
            plain();
            for (int i = 0; i < LIVE.size(); i++) {
                Scene s = LIVE.get(i);
                if (s.draw(FRAME)) continue;
                s.close();
                LIVE.remove(i--);
            }
        } catch (RuntimeException ex) {
            LOG.error("ninkai: 氷遁の描画口で問題が起きたため、ここだけを止めます", ex);
            broken = true;
        }
        FxShared.restore();
    }

    /** 塗りつぶし・奥行きを比べて書く・裏も描く */
    static void plain() {
        GlStateManager._disableBlend();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11C.GL_LEQUAL);
        GlStateManager._depthMask(true);
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._disableCull();
    }

    /** 画面全体を塗り直す時。奥行きは見ないし書かない */
    static void gamen() {
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableBlend();
        GlStateManager._disableCull();
    }

    /** 重ね塗り。奥行きは書かない。add=光として足す */
    static void over(boolean add) {
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(add ? GL11C.GL_ONE : GL11C.GL_SRC_ALPHA, add ? GL11C.GL_ONE : GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        GlStateManager._depthMask(false);
    }

    /** シェーダー。初めて使う時に読む。読めなければ null（その物は描かれない） */
    @Nullable
    static FxShader shader(String vsh, String fsh, String... defines) {
        String k = vsh + '/' + fsh + '/' + String.join(",", defines);
        if (!SHADERS.containsKey(k)) SHADERS.put(k, FxShader.load(Minecraft.getInstance().getResourceManager(), vsh, fsh, defines));
        return SHADERS.get(k);
    }

    /** いま画面にある絵（と奥行き）の写しを取る。描く先はもとの画面のまま */
    static void copy(boolean depth) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) {
            copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (main.isStencilEnabled()) copy.enableStencil();
        } else if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11C.GL_COLOR_BUFFER_BIT | (depth ? GL11C.GL_DEPTH_BUFFER_BIT : 0), GL11C.GL_NEAREST);
        main.bindWrite(false);
    }

    /** 写しを読む口へ挿す */
    static void bindCopy(int colorUnit, int depthUnit) {
        if (copy == null) return;
        bind(colorUnit, copy.getColorTextureId());
        if (depthUnit >= 0) bind(depthUnit, copy.getDepthTextureId());
    }

    static void bind(int unit, int tex) {
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
        GlStateManager._bindTexture(tex);
    }

    /** 画面全体を覆う三角形（fx_screen 用） */
    static void screen() {
        if (emptyVao == 0) emptyVao = GlStateManager._glGenVertexArrays();
        GlStateManager._glBindVertexArray(emptyVao);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
    }

    /** 計算で作った絵を、縮小版つきで送る */
    static int texture(byte[] rgba, int w, int h) {
        int t = GlStateManager._genTexture();
        bind(0, t);
        ByteBuffer b = MemoryUtil.memAlloc(rgba.length);
        b.put(rgba).flip();
        GlStateManager._pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 4);
        GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, w, h, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, b);
        MemoryUtil.memFree(b);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 7);
        GL30C.glGenerateMipmap(GL11C.GL_TEXTURE_2D);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR_MIPMAP_LINEAR);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
        return t;
    }

    static void delete(int tex) {
        if (tex != 0) GlStateManager._deleteTexture(tex);
    }
}
