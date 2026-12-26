package dev.kiso.ninkai.client.jutsu.mokuton;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxQuality;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.util.NkId;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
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
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * 木立の描画。枝も葉も一度だけ GPU に送り、伸びる・太る・しなる・色づく・舞い散る・崩れるは頂点の計算で動かす。
 * 日の向きから影の地図を起こし、世界の最後に、地面と生き物へ本物の木の影と木漏れ日の筋を掛ける。
 * 失敗したら木立だけを止める（ゲームは続く）。
 */
public final class MoriGl {
    private static final Logger LOG = LogUtils.getLogger();
    /** 葉の絵の列: 桜 / 青葉 / 紅葉 / ちぎれた葉 / 合歓の羽 / 合歓の花 / 竹の葉 / 若葉 */
    static final int SAKURA = 0, AOBA = 1, MOMIJI = 2, CHIRI = 3, NEMU = 4, NEMU_HANA = 5, TAKE = 6, WAKABA = 7;
    private static final ResourceLocation BARK = NkId.of("textures/fx_mesh/mokuton/juhi.png"), LEAVES = NkId.of("textures/fx_mesh/mokuton/konoha.png");
    private static final List<Mori> GROVES = new ArrayList<>();

    @Nullable private static FxShader wood, leaf, woodShade, leafShade, veil;
    private static boolean hooked, broken;
    private static int shadeTex, shadeFbo, shadeSize, depthTex, depthFbo, depthW, depthH, vao;

    private MoriGl() {}

    /** GPU に載せた頂点 */
    static final class Mesh {
        int vao, vbo, ebo, count;
    }

    static void add(Mori m) {
        if (!hooked) hook();
        if (!broken) GROVES.add(m);
    }

    /** 最初の1本を植える時に、描画の段と読み込み直しへ加わる */
    private static void hook() {
        hooked = true;
        Minecraft mc = Minecraft.getInstance();
        load(mc.getResourceManager());
        if (mc.getResourceManager() instanceof ReloadableResourceManager r) r.registerReloadListener((ResourceManagerReloadListener) MoriGl::load);
        // 舞台装置が「術の前の奥行き」を写した後、術の層より前に入る（HIGH の中では登録順）
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RenderLevelStageEvent.class, MoriGl::stage);
    }

    private static void load(ResourceManager rm) {
        for (FxShader s : new FxShader[] {wood, leaf, woodShade, leafShade, veil}) if (s != null) s.delete();
        wood = FxShader.load(rm, "mokuton_ki", "mokuton_ki");
        leaf = FxShader.load(rm, "mokuton_ha", "mokuton_ha");
        woodShade = FxShader.load(rm, "mokuton_ki", "mokuton_ki", "SHADE");
        leafShade = FxShader.load(rm, "mokuton_ha", "mokuton_ha", "SHADE");
        veil = FxShader.load(rm, "fx_screen", "mokuton_komorebi");
        broken = wood == null || leaf == null;
        FxShared.restore();
    }

    private static void stage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || GROVES.isEmpty()) return;
        try {
            GROVES.removeIf(m -> {
                if (!m.dead && Minecraft.getInstance().level != null) return false;
                free(m.wood);
                free(m.leaf);
                return true;
            });
            if (broken) return;
            Matrix4f vp = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
            Vec3 cam = e.getCamera().getPosition();
            for (Mori m : GROVES) {
                upload(m);
                if (m.ready()) draw(m, vp, cam);
            }
        } catch (RuntimeException ex) {
            LOG.error("ninkai: 木立の描画で問題が起きたため、木立だけを止めます", ex);
            broken = true;
        }
        FxShared.restore();
    }

    // ------------------------------------------------------------ 描く

    private static void draw(Mori m, Matrix4f vp, Vec3 cam) {
        float[] tree = new float[Mori.MAX * 4], form = new float[Mori.MAX * 4], more = new float[Mori.MAX * 4];
        for (int i = 0; i < m.trees; i++) {
            Vec3 b = m.base[i].subtract(cam);
            tree[i * 4] = (float) b.x;
            tree[i * 4 + 1] = (float) b.y;
            tree[i * 4 + 2] = (float) b.z;
            tree[i * 4 + 3] = m.grow[i];
            form[i * 4] = m.size[i];
            form[i * 4 + 1] = m.thick[i];
            form[i * 4 + 2] = m.morph[i];
            form[i * 4 + 3] = m.crumble[i];
            more[i * 4] = m.lift[i];
            more[i * 4 + 1] = m.hue[i];
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        boolean shade = m.shadows && FxQuality.current() != FxQuality.LOW && woodShade != null && leafShade != null && m.veil > 0.01F;
        Matrix4f light = m.under == null || m.under.dead ? null : m.under.light;
        if (!shade) m.light = null;
        else {
            shadeTarget(FxQuality.current() == FxQuality.HIGH ? 2048 : 1024);
            light = m.light = lightView(m, cam);
            GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, shadeFbo);
            GlStateManager._viewport(0, 0, shadeSize, shadeSize);
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11C.GL_LEQUAL);
            GlStateManager._depthMask(true);
            GlStateManager._disableBlend();
            GlStateManager._disableCull();
            GL11C.glClear(GL11C.GL_DEPTH_BUFFER_BIT);
            if (m.wood != null) mesh(woodShade, m, light, cam, tree, form, more, m.wood, null);
            if (m.leaf != null && m.open > 0.02F) mesh(leafShade, m, light, cam, tree, form, more, m.leaf, null);
        }
        main.bindWrite(true);
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11C.GL_LEQUAL);
        GlStateManager._depthMask(true);
        GlStateManager._disableBlend();
        GlStateManager._disableCull();
        if (m.wood != null) mesh(wood, m, vp, cam, tree, form, more, m.wood, light);
        if (m.leaf != null && m.open > 0.02F) mesh(leaf, m, vp, cam, tree, form, more, m.leaf, light);
        if (shade && veil != null) veil(m, vp, cam, light, main);
    }

    private static void mesh(FxShader s, Mori m, Matrix4f vp, Vec3 cam, float[] tree, float[] form, float[] more, Mesh g, @Nullable Matrix4f light) {
        s.use();
        float[] v = m.iro.v;
        Vec3 c = m.center.subtract(cam);
        s.set("ViewProj", vp).setArray4("Tree", tree).setArray4("Form", form).setArray4("More", more)
            .set("Wind", (float) m.windDir.x, (float) m.windDir.z, m.wind, m.time).set("Center", (float) c.x, (float) c.y, (float) c.z, m.radius)
            .set("Leaf", (float) m.leafA, (float) m.leafB, m.turn, m.open).set("Fly", m.shed, m.shedSpan, m.settle, m.bury).set("Fold", m.fold, m.sweep, 0, 0)
            .set("SunDir", (float) m.sun.x, (float) m.sun.y, (float) m.sun.z).set("SunCol", v[0], v[1], v[2]).set("SkyCol", v[3], v[4], v[5]).set("LandCol", v[6], v[7], v[8])
            .set("FogCol", v[9], v[10], v[11], v[24]).set("Bark0", v[15], v[16], v[17]).set("Bark1", v[18], v[19], v[20]).set("Bark2", v[21], v[22], v[23]).set("Cover", v[25], v[26], v[27], 0)
            .set("Skin", 0).set("Shade", 1).set("ShadeOn", light == null ? 0F : m.under == null ? m.veil : m.under.veil).set("ShadeSize", (float) Math.max(1, shadeSize));
        if (light != null) s.set("LightProj", light);
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        GlStateManager._bindTexture(texture(s == wood || s == woodShade ? BARK : LEAVES));
        if (light != null) {
            GlStateManager._activeTexture(GL13C.GL_TEXTURE1);
            GlStateManager._bindTexture(shadeTex);
        }
        GlStateManager._glBindVertexArray(g.vao);
        GL11C.glDrawElements(GL11C.GL_TRIANGLES, g.count, GL11C.GL_UNSIGNED_INT, 0L);
    }

    /** 日の側から森を見下ろす箱 */
    private static Matrix4f lightView(Mori m, Vec3 cam) {
        float r = Math.max(m.radius * 1.35F, m.tall * 0.62F);
        Vec3 c = m.center.add(0, m.tall * 0.40, 0).subtract(cam);
        Vector3f dir = new Vector3f((float) m.sun.x, (float) m.sun.y, (float) m.sun.z), at = new Vector3f((float) c.x, (float) c.y, (float) c.z);
        Vector3f up = Math.abs(dir.y) > 0.95F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        return new Matrix4f().ortho(-r, r, -r, r, 0.1F, r * 4).lookAt(new Vector3f(at).fma(r * 2, dir), at, up);
    }

    /** 影と木漏れ日の筋。奥行きから場所を起こし、日の側から見えない所を沈める */
    private static void veil(Mori m, Matrix4f vp, Vec3 cam, Matrix4f light, RenderTarget main) {
        depthTarget(main.width, main.height);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, depthFbo);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11C.GL_DEPTH_BUFFER_BIT, GL11C.GL_NEAREST);
        main.bindWrite(true);
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11C.GL_ONE, GL11C.GL_SRC_ALPHA, 0, 1);
        float[] v = m.iro.v;
        Vec3 c = m.center.subtract(cam);
        veil.use();
        veil.set("InvViewProj", new Matrix4f(vp).invert()).set("LightProj", light).set("ScreenSize", main.width, main.height).set("NearFar", 0.05F, Minecraft.getInstance().gameRenderer.getDepthFar())
            .set("Center", (float) c.x, (float) c.y, (float) c.z, m.radius).set("Tall", m.tall).set("SunCol", v[0], v[1], v[2]).set("ShadeCol", v[12], v[13], v[14])
            .set("SunDir", (float) m.sun.x, (float) m.sun.y, (float) m.sun.z).set("Power", m.veil, v[27], m.time, 0).set("Depth", 3).set("Shade", 1).set("Steps", FxQuality.current() == FxQuality.HIGH ? 26F : 14F);
        GlStateManager._activeTexture(GL13C.GL_TEXTURE1);
        GlStateManager._bindTexture(shadeTex);
        GlStateManager._activeTexture(GL13C.GL_TEXTURE3);
        GlStateManager._bindTexture(depthTex);
        if (vao == 0) vao = GlStateManager._glGenVertexArrays();
        GlStateManager._glBindVertexArray(vao);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        // 描く先と読む元が同じ奥行きにならないよう、必ず外す
        GlStateManager._bindTexture(0);
        GlStateManager._activeTexture(GL13C.GL_TEXTURE1);
        GlStateManager._bindTexture(0);
    }

    // ------------------------------------------------------------ 置き場

    /** 遠くでざらつかないよう、縮めた絵を用意した GL の絵 */
    private static int texture(ResourceLocation id) {
        AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(id);
        int n = t.getId();
        GlStateManager._bindTexture(n);
        if (GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL) != 4) {
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 4);
            GL30C.glGenerateMipmap(GL11C.GL_TEXTURE_2D);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST_MIPMAP_LINEAR);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        }
        return n;
    }

    private static void upload(Mori m) {
        if (m.mesh == null || !m.mesh.isDone()) return;
        Ki k;
        try {
            k = m.mesh.join();
        } catch (RuntimeException ex) {
            LOG.error("ninkai: 木の設計に失敗", ex);
            m.mesh = null;
            m.dead = true;
            return;
        }
        m.mesh = null;
        m.wood = send(k.wood, Ki.WOOD, new int[] {3, 3, 3, 3, 4, 4});
        m.leaf = send(k.leaf, Ki.LEAF, new int[] {4, 4, 4, 4});
    }

    @Nullable
    private static Mesh send(Ki.Buf b, int stride, int[] parts) {
        if (b.n == 0) return null;
        int verts = b.n / stride, quads = verts / 4;
        Mesh g = new Mesh();
        g.count = quads * 6;
        g.vao = GlStateManager._glGenVertexArrays();
        g.vbo = GlStateManager._glGenBuffers();
        g.ebo = GlStateManager._glGenBuffers();
        GlStateManager._glBindVertexArray(g.vao);
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, g.vbo);
        FloatBuffer f = MemoryUtil.memAllocFloat(b.n);
        IntBuffer q = MemoryUtil.memAllocInt(g.count);
        try {
            f.put(b.v, 0, b.n).flip();
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, f, GL15C.GL_STATIC_DRAW);
            for (int i = 0; i < quads; i++) q.put(i * 4).put(i * 4 + 1).put(i * 4 + 2).put(i * 4).put(i * 4 + 2).put(i * 4 + 3);
            q.flip();
            GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, g.ebo);
            GL15C.glBufferData(GL15C.GL_ELEMENT_ARRAY_BUFFER, q, GL15C.GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(f);
            MemoryUtil.memFree(q);
        }
        int o = 0;
        for (int i = 0; i < parts.length; i++) {
            GL20C.glEnableVertexAttribArray(i);
            GL20C.glVertexAttribPointer(i, parts[i], GL11C.GL_FLOAT, false, stride * 4, o * 4L);
            o += parts[i];
        }
        GlStateManager._glBindVertexArray(0);
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, 0);
        return g;
    }

    private static void free(@Nullable Mesh g) {
        if (g == null) return;
        GL30C.glDeleteVertexArrays(g.vao);
        GlStateManager._glDeleteBuffers(g.vbo);
        GlStateManager._glDeleteBuffers(g.ebo);
    }

    private static void shadeTarget(int size) {
        if (shadeTex != 0 && shadeSize == size) return;
        if (shadeTex != 0) {
            GlStateManager._deleteTexture(shadeTex);
            GlStateManager._glDeleteFramebuffers(shadeFbo);
        }
        shadeSize = size;
        shadeTex = depth(size, size, false);
        shadeFbo = target(shadeTex);
    }

    private static void depthTarget(int w, int h) {
        if (depthTex != 0 && depthW == w && depthH == h) return;
        if (depthTex != 0) {
            GlStateManager._deleteTexture(depthTex);
            GlStateManager._glDeleteFramebuffers(depthFbo);
        }
        depthW = w;
        depthH = h;
        depthTex = depth(w, h, Minecraft.getInstance().getMainRenderTarget().isStencilEnabled());
        depthFbo = target(depthTex);
    }

    private static int depth(int w, int h, boolean stencil) {
        int t = GlStateManager._genTexture();
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        GlStateManager._bindTexture(t);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
        if (stencil) GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_DEPTH32F_STENCIL8, w, h, 0, GL30C.GL_DEPTH_STENCIL, GL30C.GL_FLOAT_32_UNSIGNED_INT_24_8_REV, (java.nio.ByteBuffer) null);
        else GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_DEPTH_COMPONENT, w, h, 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, (java.nio.ByteBuffer) null);
        return t;
    }

    private static int target(int tex) {
        int f = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, f);
        boolean st = tex != shadeTex && Minecraft.getInstance().getMainRenderTarget().isStencilEnabled();
        GlStateManager._glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, st ? GL30C.GL_DEPTH_STENCIL_ATTACHMENT : GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, tex, 0);
        GL11C.glDrawBuffer(GL11C.GL_NONE);
        GL11C.glReadBuffer(GL11C.GL_NONE);
        return f;
    }
}
