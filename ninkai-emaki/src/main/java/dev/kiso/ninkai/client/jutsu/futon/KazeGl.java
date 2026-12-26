package dev.kiso.ninkai.client.jutsu.futon;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import java.io.InputStream;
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
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * 風遁の奥義だけの描画口。千本の風車・万の紙片・竜巻が運ぶ瓦礫を、GPU の側で動かして1回で描く（インスタンス描画）。
 * CPU は毎フレーム、時刻と回転の角度を数個渡すだけなので、何千枚でも軽い。
 *
 * <p>不透明の物は生き物の直後に、奥行きを書いて描く。だから水・粒子・術の光・舞台装置（版画など）と正しく重なる。
 * 影MODのシェーダーパック使用中は、世界の最後に回す。失敗したらこの口だけが止まる。
 */
final class KazeGl {
    private static final Logger LOG = LogUtils.getLogger();

    /** 舞台に置いた物。毎フレーム呼ばれ、false を返すと片付く */
    interface Scene {
        boolean draw(Frame f);

        /** 片付け（GPU の置き場を返す） */
        default void close() {}
    }

    /** このフレームの眺め */
    static final class Frame {
        final Matrix4f viewProj = new Matrix4f();
        Vec3 cam = Vec3.ZERO;
        float partial;
        long tick;
        final float[] fogColor = new float[4];
        float fogStart, fogEnd;

        /** 始まりの tick からの、小数つきの経過 */
        float age(long from) {
            return tick - from + partial;
        }

        /** 共通の値を入れて使い始める。origin=頂点の原点（ワールド） */
        FxShader use(FxShader s, Vec3 origin) {
            s.use();
            s.set("ViewProj", viewProj).set("Off", (float) (origin.x - cam.x), (float) (origin.y - cam.y), (float) (origin.z - cam.z))
                .set("FogColor", fogColor).set("FogRange", fogStart, fogEnd).set("LightMap", 5).set("Tiles", 1).set("ScreenSize", (float) Minecraft.getInstance().getMainRenderTarget().width, (float) Minecraft.getInstance().getMainRenderTarget().height).set("Time", (tick % 72000) + partial);
            Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
            int lm = RenderSystem.getShaderTexture(2);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + 5);
            GlStateManager._bindTexture(lm);
            array(1, FxShared.tiles());
            return s;
        }
    }

    /** 頂点の置き場。1頂点 = 位置3 法線3 uv2 素材1 陰1。{@link #inst} があれば、1つにつき 4×3 の値で何個でも並べる */
    static final class Mesh {
        static final int V = 10, I = 12;
        private int vao, vbo, ibo, ebo, indices;
        private final boolean instanced;
        /** 書きかけの頂点（四角形ごとに4つ） */
        float[] v = new float[V * 1024];
        int n;
        @Nullable private FloatBuffer up, upi;

        Mesh(boolean instanced) {
            this.instanced = instanced;
        }

        Mesh clear() {
            n = 0;
            return this;
        }

        void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float w, float mat, float ao) {
            if (n + V > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
            v[n] = x;
            v[n + 1] = y;
            v[n + 2] = z;
            v[n + 3] = nx;
            v[n + 4] = ny;
            v[n + 5] = nz;
            v[n + 6] = u;
            v[n + 7] = w;
            v[n + 8] = mat;
            v[n + 9] = ao;
            n += V;
        }

        int quads() {
            return n / V / 4;
        }

        /** 書いた頂点を送る */
        void upload(boolean stays) {
            if (vao == 0) create();
            GlStateManager._glBindVertexArray(vao);
            if (up == null || up.capacity() < n) {
                if (up != null) MemoryUtil.memFree(up);
                up = MemoryUtil.memAllocFloat(Math.max(n, 4096) * 5 / 4);
            }
            up.clear();
            up.put(v, 0, n).flip();
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, up, stays ? GL15C.GL_STATIC_DRAW : GL15C.GL_STREAM_DRAW);
            int q = quads();
            if (q * 6 > indices) {
                int cap = stays ? q : q * 5 / 4;
                IntBuffer ix = MemoryUtil.memAllocInt(cap * 6);
                for (int i = 0; i < cap; i++) ix.put(i * 4).put(i * 4 + 1).put(i * 4 + 2).put(i * 4 + 2).put(i * 4 + 3).put(i * 4);
                ix.flip();
                GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
                GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, ix, GL15C.GL_STATIC_DRAW);
                MemoryUtil.memFree(ix);
                indices = cap * 6;
            }
            if (stays && up != null) {
                MemoryUtil.memFree(up);
                up = null;
            }
        }

        private void create() {
            vao = GlStateManager._glGenVertexArrays();
            vbo = GlStateManager._glGenBuffers();
            ebo = GlStateManager._glGenBuffers();
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vbo);
            int[] size = {3, 3, 4};
            long at = 0;
            for (int i = 0; i < 3; i++) {
                GL20C.glEnableVertexAttribArray(i);
                GL20C.glVertexAttribPointer(i, size[i], GL11C.GL_FLOAT, false, V * 4, at);
                at += size[i] * 4L;
            }
            if (!instanced) return;
            ibo = GlStateManager._glGenBuffers();
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, ibo);
            for (int i = 0; i < 3; i++) {
                GL20C.glEnableVertexAttribArray(3 + i);
                GL20C.glVertexAttribPointer(3 + i, 4, GL11C.GL_FLOAT, false, I * 4, i * 16L);
                GL33C.glVertexAttribDivisor(3 + i, 1);
            }
        }

        /** 並べる物の値を送る。data は1つ12個 */
        void instances(float[] data, int count, boolean stays) {
            if (vao == 0) create();
            int len = count * I;
            if (upi == null || upi.capacity() < len) {
                if (upi != null) MemoryUtil.memFree(upi);
                upi = MemoryUtil.memAllocFloat(Math.max(len, 1024));
            }
            upi.clear();
            upi.put(data, 0, len).flip();
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, ibo);
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, upi, stays ? GL15C.GL_STATIC_DRAW : GL15C.GL_STREAM_DRAW);
        }

        void draw() {
            if (vao == 0 || n == 0) return;
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL11C.glDrawElements(GL11C.GL_TRIANGLES, quads() * 6, GL11C.GL_UNSIGNED_INT, 0);
        }

        void draw(int count) {
            if (vao == 0 || n == 0 || count <= 0) return;
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL31C.glDrawElementsInstanced(GL11C.GL_TRIANGLES, quads() * 6, GL11C.GL_UNSIGNED_INT, 0, count);
        }

        void delete() {
            if (up != null) MemoryUtil.memFree(up);
            if (upi != null) MemoryUtil.memFree(upi);
            up = upi = null;
            if (vao == 0) return;
            GlStateManager._glDeleteVertexArrays(vao);
            GlStateManager._glDeleteBuffers(vbo);
            GlStateManager._glDeleteBuffers(ebo);
            if (ibo != 0) GlStateManager._glDeleteBuffers(ibo);
            vao = ibo = 0;
        }
    }

    private static final List<Scene> SOLID = new ArrayList<>(), CLEAR = new ArrayList<>();
    private static final Map<String, FxShader> SHADERS = new HashMap<>();
    private static final Map<String, Integer> SHEETS = new HashMap<>();
    private static final Frame FRAME = new Frame();
    @Nullable private static ClientLevel level;
    private static boolean broken;

    private KazeGl() {}

    static void init() {
        // 舞台装置（体の型紙）より後。風車の照り返しは自前で計算する
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderLevelStageEvent.class, e -> stage(e, false));
        // 半透明の大物は、術の層（粒子・メッシュ）より先
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.class, e -> stage(e, true));
    }

    static boolean usable() {
        return !broken && FxShared.ready();
    }

    /** 不透明の物（奥行きを書く） */
    static void add(Scene s) {
        SOLID.add(s);
    }

    /** 透ける大物（雲の柱）。世界の最後、術の層の直前 */
    static void addClear(Scene s) {
        CLEAR.add(s);
    }

    private static void stage(RenderLevelStageEvent e, boolean first) {
        RenderLevelStageEvent.Stage st = e.getStage();
        if (st == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS && !first) {
            if (SOLID.isEmpty() && CLEAR.isEmpty()) return;
            System.arraycopy(RenderSystem.getShaderFogColor(), 0, FRAME.fogColor, 0, 4);
            FRAME.fogStart = RenderSystem.getShaderFogStart() * Stage.fogStretch();
            FRAME.fogEnd = RenderSystem.getShaderFogEnd() * Stage.fogStretch();
            return;
        }
        boolean pack = FxShared.shaderPack();
        if (st == RenderLevelStageEvent.Stage.AFTER_ENTITIES && !first && !pack) run(e, SOLID);
        if (st == RenderLevelStageEvent.Stage.AFTER_LEVEL && first) {
            if (pack) run(e, SOLID);
            run(e, CLEAR);
        }
    }

    private static void run(RenderLevelStageEvent e, List<Scene> list) {
        ClientLevel now = Minecraft.getInstance().level;
        if (now != level) {
            for (List<Scene> l : List.of(SOLID, CLEAR)) {
                l.forEach(Scene::close);
                l.clear();
            }
            level = now;
        }
        if (list.isEmpty()) return;
        if (!usable()) {
            list.forEach(Scene::close);
            list.clear();
            return;
        }
        FRAME.viewProj.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        FRAME.cam = e.getCamera().getPosition();
        FRAME.partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        FRAME.tick = FxEngine.ticks();
        try {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
            GlStateManager._disableBlend();
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11C.GL_LEQUAL);
            GlStateManager._depthMask(true);
            GlStateManager._colorMask(true, true, true, true);
            GlStateManager._disableCull();
            for (int i = 0; i < list.size(); i++) {
                Scene s = list.get(i);
                if (s.draw(FRAME)) continue;
                s.close();
                list.remove(i--);
            }
        } catch (RuntimeException ex) {
            LOG.error("ninkai: 風遁の描画口で問題が起きたため、ここだけを止めます", ex);
            broken = true;
        }
        FxShared.restore();
    }

    /** シェーダー。初めて使う時に読む。読めなければ null（その物は描かれない） */
    @Nullable
    static FxShader shader(String vsh, String fsh, String... defines) {
        return SHADERS.computeIfAbsent(vsh + '/' + fsh + '/' + String.join(",", defines), k -> FxShader.load(Minecraft.getInstance().getResourceManager(), vsh, fsh, defines));
    }

    @Nullable private static com.mojang.blaze3d.pipeline.TextureTarget copy;

    /** いま画面にある絵の写し（曲げて映す物のために）。呼んだ後も、描く先はもとの画面のまま */
    static int scene() {
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) copy = new com.mojang.blaze3d.pipeline.TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);
        main.bindWrite(false);
        return copy.getColorTextureId();
    }

    static void array(int unit, int tex) {
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + unit);
        GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, tex);
    }

    /** 色そのままの絵を、縦横 cols の升ごとに1枚ずつの束にする（縮小版つき。千本並べてもちらつかない） */
    static int sheet(String path, int cols, int count) {
        Integer have = SHEETS.get(path);
        if (have != null) return have;
        int tex = 0;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(NkId.of(path)); NativeImage im = NativeImage.read(in)) {
            int n = im.getWidth() / cols;
            tex = GL11C.glGenTextures();
            array(0, tex);
            IntBuffer px = MemoryUtil.memAllocInt(n * n * count);
            for (int k = 0; k < count; k++) for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) px.put(im.getPixelRGBA(k % cols * n + x, k / cols * n + y));
            px.flip();
            GlStateManager._pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 4);
            GL12C.glTexImage3D(GL30C.GL_TEXTURE_2D_ARRAY, 0, GL11C.GL_RGBA8, n, n, count, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, px);
            MemoryUtil.memFree(px);
            GL11C.glTexParameteri(GL30C.GL_TEXTURE_2D_ARRAY, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR_MIPMAP_LINEAR);
            GL11C.glTexParameteri(GL30C.GL_TEXTURE_2D_ARRAY, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
            GL30C.glGenerateMipmap(GL30C.GL_TEXTURE_2D_ARRAY);
        } catch (IOException ex) {
            LOG.error("ninkai: {} を読めません", path, ex);
        }
        SHEETS.put(path, tex);
        return tex;
    }
}
