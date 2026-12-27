package dev.kiso.ninkai.client.jutsu.suiton;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL30C;

/**
 * 白糸千条の「切れた世界」。宙の線を六本まで受け取り、画面の絵を線ごとに切り分けて少しずらす。
 * 毎フレーム {@link #cut} で頼む。頼まれなければ何もせず、影MODのシェーダーパック中と読み込みに失敗した時は出さない。
 */
final class Kire {
    private static final int MAX = 6;
    private static final Vec3[] A = new Vec3[MAX], B = new Vec3[MAX];
    private static final float[] SHIFT = new float[MAX], WHITE = new float[MAX];
    private static int count, vao;
    private static boolean tried;
    @Nullable private static FxShader shader;
    @Nullable private static TextureTarget copy;

    private Kire() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderLevelStageEvent.class, e -> {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || count == 0) return;
            try {
                if (FxShared.ready() && !FxShared.shaderPack()) run(e);
            } catch (RuntimeException ex) {
                LogUtils.getLogger().error("ninkai: 白糸千条の切れ目を描けないため、止めます", ex);
                tried = true;
                shader = null;
            }
            count = 0;
        });
    }

    /** このフレームだけ、a-b の線で絵を切る。shift=ずれ（ブロック）white=線の白さ 0..1 */
    static void cut(Vec3 a, Vec3 b, float shift, float white) {
        if (count >= MAX || Math.abs(shift) < 0.001F && white < 0.01F) return;
        A[count] = a;
        B[count] = b;
        SHIFT[count] = shift;
        WHITE[count++] = white;
    }

    private static void run(RenderLevelStageEvent e) {
        if (!tried) {
            tried = true;
            shader = FxShader.load(Minecraft.getInstance().getResourceManager(), "fx_screen", "suiton_kire");
        }
        if (shader == null) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        Matrix4f m = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        Vec3 cam = e.getCamera().getPosition();
        float[] line = new float[MAX * 4], shift = new float[MAX * 4];
        int n = 0;
        for (int i = 0; i < count; i++) {
            Vector4f a = clip(m, A[i].subtract(cam)), b = clip(m, B[i].subtract(cam));
            // 目の後ろへ回り込む端は、線の途中まで詰める
            if (a.w < 0.3F && b.w < 0.3F) continue;
            if (a.w < 0.3F) a.lerp(b, (0.3F - a.w) / (b.w - a.w));
            if (b.w < 0.3F) b.lerp(a, (0.3F - b.w) / (a.w - b.w));
            float unit = Math.abs(e.getProjectionMatrix().m11()) * 0.5F / Math.max(1, (a.w + b.w) * 0.5F);
            line[n * 4] = a.x / a.w * 0.5F + 0.5F;
            line[n * 4 + 1] = a.y / a.w * 0.5F + 0.5F;
            line[n * 4 + 2] = b.x / b.w * 0.5F + 0.5F;
            line[n * 4 + 3] = b.y / b.w * 0.5F + 0.5F;
            shift[n * 4] = Math.max(-0.05F, Math.min(0.05F, SHIFT[i] * unit));
            shift[n * 4 + 1] = Math.min(0.6F, 7 * unit);
            shift[n * 4 + 2] = WHITE[i];
            n++;
        }
        if (n == 0) return;
        if (copy == null) copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        if (vao == 0) vao = GlStateManager._glGenVertexArrays();
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);
        main.bindWrite(false);
        GlStateManager._disableBlend();
        GlStateManager._disableDepthTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableCull();
        GlStateManager._colorMask(true, true, true, true);
        shader.use();
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, copy.getColorTextureId());
        shader.set("Scene", 0).setArray4("Lines", line).setArray4("Shifts", shift).set("Count", (float) n).set("Aspect", main.width / (float) main.height);
        GlStateManager._glBindVertexArray(vao);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        FxShared.restore();
    }

    private static Vector4f clip(Matrix4f m, Vec3 p) {
        return m.transform(new Vector4f((float) p.x, (float) p.y, (float) p.z, 1));
    }
}
