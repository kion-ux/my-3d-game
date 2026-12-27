package dev.kiso.ninkai.client.jutsu.saton;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Stage;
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
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * 玻璃の原だけの描画口。何百本もの硝子の草花と木を、GPU の側で芽吹かせ・揺らし・砕いて、1種類1回で描く（インスタンス描画）。
 * 世界の最後、術の層の直前に、いま画面にある絵の写しを曲げて映しながら描く。失敗したらこの口だけが止まる。
 */
final class HariGl {
    private static final Logger LOG = LogUtils.getLogger();

    interface Scene {
        /** 地面。地形を描き終えた直後（人や獣はこの上に立つ） */
        void floor(Frame f);

        /** 草花と木。世界の最後。false を返すと片付く */
        boolean draw(Frame f);

        void close();
    }

    /** このフレームの眺め */
    static final class Frame {
        final Matrix4f viewProj = new Matrix4f(), view = new Matrix4f(), inverse = new Matrix4f();
        Vec3 cam = Vec3.ZERO;
        float partial;
        long tick;
        final float[] fog = new float[4];
        float fogStart, fogEnd;

        float age(long from) {
            return tick - from + partial;
        }

        @Nullable
        FxShader use(Vec3 origin, String... kind) {
            FxShader s = SHADERS.computeIfAbsent(String.join(",", kind), k -> FxShader.load(Minecraft.getInstance().getResourceManager(), "saton_hari", "saton_hari", kind));
            if (s == null) return null;
            var main = Minecraft.getInstance().getMainRenderTarget();
            s.use();
            s.set("ViewProj", viewProj).set("Inv", inverse).set("Off", (float) (origin.x - cam.x), (float) (origin.y - cam.y), (float) (origin.z - cam.z))
                .set("Right", view.m00(), view.m10(), view.m20()).set("Up", view.m01(), view.m11(), view.m21())
                .set("FogColor", fog).set("FogRange", fogStart, fogEnd).set("ScreenSize", (float) main.width, (float) main.height)
                .set("Tiles", 1).set("SceneColor", 2).set("SceneDepth", 3).set("LightMap", 5).set("NoiseLayer", (float) FxShared.tileLayer("noise"));
            // turnOnLightLayer は、いま開いている口へ灯りの絵を結ぶ。先に専用の口を開けておかないと、奥行きの絵が上書きされる
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 5);
            Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
            GlStateManager._bindTexture(RenderSystem.getShaderTexture(2));
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 1);
            GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, FxShared.tiles());
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 2);
            GlStateManager._bindTexture(copy == null ? 0 : copy.getColorTextureId());
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 3);
            GlStateManager._bindTexture(copy == null ? 0 : copy.getDepthTextureId());
            return s;
        }
    }

    /** 1種類の形。頂点 = 位置3 法線3 面の中心3 (面ごとの種, 色味, 根からの高さ, 厚み)4。並べる物 = 4×3 */
    static final class Mesh {
        static final int V = 13, I = 12;
        private int vao, vbo, ibo, ebo, quads, count;
        private float[] v = new float[V * 4096];
        private int n;

        void quad(float[] a, float[] b, float[] c, float[] d, float tint, float thick, int seed) {
            float ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2], wx = d[0] - b[0], wy = d[1] - b[1], wz = d[2] - b[2];
            float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx, l = (float) (1 / Math.sqrt(nx * nx + ny * ny + nz * nz + 1e-12));
            quad(a, b, c, d, new float[] {nx * l, ny * l, nz * l}, null, tint, thick, seed);
        }

        /** na=a,b の側の法線, nc=c,d の側（null なら面で平ら） */
        void quad(float[] a, float[] b, float[] c, float[] d, float[] na, @Nullable float[] nc, float tint, float thick, int seed) {
            if (n + V * 4 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            float cx = (a[0] + b[0] + c[0] + d[0]) / 4, cy = (a[1] + b[1] + c[1] + d[1]) / 4, cz = (a[2] + b[2] + c[2] + d[2]) / 4, s = SunaNami.hash(seed * 7 + n / V);
            float[][] p = {a, b, c, d};
            for (int i = 0; i < 4; i++) {
                float[] q = p[i], m = i < 2 || nc == null ? na : nc;
                float[] w = {q[0], q[1], q[2], m[0], m[1], m[2], cx, cy, cz, s, tint, q[1], thick};
                System.arraycopy(w, 0, v, n, V);
                n += V;
            }
        }

        int size() {
            return n / V / 4;
        }

        void upload(float[] data, int count) {
            this.count = count;
            quads = size();
            vao = GlStateManager._glGenVertexArrays();
            vbo = GlStateManager._glGenBuffers();
            ebo = GlStateManager._glGenBuffers();
            ibo = GlStateManager._glGenBuffers();
            GlStateManager._glBindVertexArray(vao);
            buffer(vbo, v, n);
            attributes(0, new int[] {3, 3, 3, 4}, V, 0);
            buffer(ibo, data, count * I);
            attributes(4, new int[] {4, 4, 4}, I, 1);
            IntBuffer ix = MemoryUtil.memAllocInt(quads * 6);
            for (int i = 0; i < quads; i++) ix.put(i * 4).put(i * 4 + 1).put(i * 4 + 2).put(i * 4 + 2).put(i * 4 + 3).put(i * 4);
            ix.flip();
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, ix, GL15C.GL_STATIC_DRAW);
            MemoryUtil.memFree(ix);
            v = new float[0];
        }

        private static void buffer(int id, float[] data, int len) {
            FloatBuffer b = MemoryUtil.memAllocFloat(Math.max(1, len));
            b.put(data, 0, len).flip();
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, id);
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, b, GL15C.GL_STATIC_DRAW);
            MemoryUtil.memFree(b);
        }

        private static void attributes(int first, int[] size, int stride, int div) {
            long at = 0;
            for (int i = 0; i < size.length; i++) {
                GL20C.glEnableVertexAttribArray(first + i);
                GL20C.glVertexAttribPointer(first + i, size[i], GL11C.GL_FLOAT, false, stride * 4, at);
                if (div > 0) GL33C.glVertexAttribDivisor(first + i, div);
                at += size[i] * 4L;
            }
        }

        void draw() {
            if (vao == 0 || quads == 0 || count == 0) return;
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL31C.glDrawElementsInstanced(GL11C.GL_TRIANGLES, quads * 6, GL11C.GL_UNSIGNED_INT, 0, count);
        }

        void delete() {
            if (vao == 0) return;
            GlStateManager._glDeleteVertexArrays(vao);
            GlStateManager._glDeleteBuffers(vbo);
            GlStateManager._glDeleteBuffers(ebo);
            GlStateManager._glDeleteBuffers(ibo);
            vao = 0;
        }
    }

    private static final List<Scene> SCENES = new ArrayList<>();
    private static final Map<String, FxShader> SHADERS = new HashMap<>();
    private static final Frame FRAME = new Frame();
    @Nullable private static TextureTarget copy;
    @Nullable private static ClientLevel level;
    private static boolean broken, ready;

    private HariGl() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RenderLevelStageEvent.class, HariGl::stage);
    }

    static void add(Scene s) {
        if (broken || !FxShared.ready()) s.close();
        else SCENES.add(s);
    }

    /** いま画面にある絵（と奥行き）の写し。描いた硝子ごしに次の硝子を映したい時は、もう一度呼ぶ */
    static void scene(boolean depth) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        // 型紙（ステンシル）の有無まで揃えないと、奥行きは写せない
        if (copy != null && copy.isStencilEnabled() != main.isStencilEnabled()) {
            copy.destroyBuffers();
            copy = null;
        }
        if (copy == null) {
            copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (main.isStencilEnabled()) copy.enableStencil();
        } else if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11C.GL_COLOR_BUFFER_BIT | (depth ? GL11C.GL_DEPTH_BUFFER_BIT : 0), GL11C.GL_NEAREST);
        main.bindWrite(false);
    }

    private static void stage(RenderLevelStageEvent e) {
        if (SCENES.isEmpty()) return;
        boolean ground = e.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS;
        if (ground) {
            System.arraycopy(RenderSystem.getShaderFogColor(), 0, FRAME.fog, 0, 4);
            FRAME.fogStart = RenderSystem.getShaderFogStart() * Stage.fogStretch();
            FRAME.fogEnd = RenderSystem.getShaderFogEnd() * Stage.fogStretch();
            ready = true;
        } else if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !ready) return;
        boolean pack = FxShared.shaderPack();
        if (ground && pack) return;
        ClientLevel now = Minecraft.getInstance().level;
        if (now != level) {
            // 前の世界に残った物だけを片付ける（この世界で足したばかりの物は、最初の1枚から描く）
            if (level != null) {
                SCENES.forEach(Scene::close);
                SCENES.clear();
            }
            level = now;
        }
        FRAME.viewProj.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        FRAME.viewProj.invert(FRAME.inverse);
        FRAME.view.set(e.getModelViewMatrix());
        FRAME.cam = e.getCamera().getPosition();
        FRAME.partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        FRAME.tick = FxEngine.ticks();
        try {
            GlStateManager._disableBlend();
            GlStateManager._colorMask(true, true, true, true);
            if (ground || pack) {
                // 地面: 箱の裏の面だけを描き、奥行きの写しから場所を割り出す
                scene(true);
                GlStateManager._disableDepthTest();
                GlStateManager._depthMask(false);
                GlStateManager._enableCull();
                GL11C.glCullFace(GL11C.GL_FRONT);
                for (Scene s : SCENES) s.floor(FRAME);
                GL11C.glCullFace(GL11C.GL_BACK);
            }
            if (!ground) {
                scene(false);
                GlStateManager._enableDepthTest();
                GlStateManager._depthFunc(GL11C.GL_LEQUAL);
                GlStateManager._depthMask(true);
                GlStateManager._disableCull();
                for (int i = 0; i < SCENES.size(); i++) {
                    Scene s = SCENES.get(i);
                    if (s.draw(FRAME)) continue;
                    s.close();
                    SCENES.remove(i--);
                }
            }
        } catch (RuntimeException ex) {
            LOG.error("ninkai: 玻璃の描画口で問題が起きたため、ここだけを止めます", ex);
            GL11C.glCullFace(GL11C.GL_BACK);
            SCENES.clear();
            broken = true;
        }
        FxShared.restore();
    }

    /** 箱（-1..1）。地面を塗る範囲 */
    static final class Hako {
        private int vao, vbo;

        void draw() {
            if (vao == 0) {
                vao = GlStateManager._glGenVertexArrays();
                vbo = GlStateManager._glGenBuffers();
                GlStateManager._glBindVertexArray(vao);
                float[] v = new float[108];
                int n = 0;
                for (int ax = 0; ax < 3; ax++) {
                    for (int sd = -1; sd <= 1; sd += 2) {
                        for (int k : new int[] {0, 1, 2, 2, 3, 0}) {
                            float a = k == 1 || k == 2 ? 1 : -1, b = k > 1 ? 1 : -1;
                            float[] p = new float[3];
                            p[ax] = sd;
                            p[(ax + 1) % 3] = a * sd;
                            p[(ax + 2) % 3] = b;
                            System.arraycopy(p, 0, v, n, 3);
                            n += 3;
                        }
                    }
                }
                Mesh.buffer(vbo, v, n);
                Mesh.attributes(0, new int[] {3}, 3, 0);
            }
            GlStateManager._glBindVertexArray(vao);
            GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 36);
        }

        void delete() {
            if (vao == 0) return;
            GlStateManager._glDeleteVertexArrays(vao);
            GlStateManager._glDeleteBuffers(vbo);
            vao = 0;
        }
    }
}
