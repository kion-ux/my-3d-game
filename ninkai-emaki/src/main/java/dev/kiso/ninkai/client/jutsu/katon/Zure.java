package dev.kiso.ninkai.client.jutsu.katon;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import java.util.ArrayList;
import java.util.List;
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
import org.slf4j.Logger;

/**
 * 陽炎斬りの「世界のずれ」。宙の線をはさんで、いま画面にある絵を線の向きへ食い違わせる（術の絵もいっしょにずれる）。
 * 毎フレーム {@link #cut} で頼み、頼まれなければ何もしない。影MODのシェーダーパック中と、読み込みに失敗した時は出さない。
 */
final class Zure {
    private static final Logger LOG = LogUtils.getLogger();

    private record Kiri(Vec3 a, Vec3 b, float shift, float wide, float heat) {}

    private static final List<Kiri> CUTS = new ArrayList<>();
    @Nullable private static FxShader shader;
    @Nullable private static TextureTarget copy;
    private static int vao;
    private static boolean tried;

    private Zure() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderLevelStageEvent.class, e -> {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || CUTS.isEmpty()) return;
            try {
                if (FxShared.ready() && !FxShared.shaderPack()) run(e);
            } catch (RuntimeException ex) {
                LOG.error("ninkai: 陽炎斬りのずれを描けないため、止めます", ex);
                tried = true;
                shader = null;
            }
            CUTS.clear();
        });
    }

    /** このフレームだけ、a-b の線で世界をずらす。shift=ずれ幅 wide=効く幅（どちらもブロック）heat=切り口の熱 0..1 */
    static void cut(Vec3 a, Vec3 b, float shift, float wide, float heat) {
        if (CUTS.size() < 4 && Math.abs(shift) > 0.001F) CUTS.add(new Kiri(a, b, shift, wide, heat));
    }

    private static void run(RenderLevelStageEvent e) {
        if (!tried) {
            tried = true;
            shader = FxShader.load(Minecraft.getInstance().getResourceManager(), "fx_screen", "katon_zure");
        }
        if (shader == null) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        else if (copy.width != main.width || copy.height != main.height) copy.resize(main.width, main.height, Minecraft.ON_OSX);
        if (vao == 0) vao = GlStateManager._glGenVertexArrays();
        Matrix4f m = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        Vec3 cam = e.getCamera().getPosition();
        float asp = main.width / (float) main.height;
        for (Kiri k : CUTS) {
            Vector4f a = clip(m, k.a.subtract(cam)), b = clip(m, k.b.subtract(cam));
            if (a.w < 0.1F || b.w < 0.1F) continue;
            float unit = m.m11() == 0 ? 1 : Math.abs(e.getProjectionMatrix().m11()) * 0.5F / ((a.w + b.w) * 0.5F);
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
            shader.set("Scene", 0).set("Line", a.x / a.w * 0.5F + 0.5F, a.y / a.w * 0.5F + 0.5F, b.x / b.w * 0.5F + 0.5F, b.y / b.w * 0.5F + 0.5F).set("Shift", Math.min(0.12F, k.shift * unit), Math.min(0.7F, k.wide * unit), k.heat, asp);
            GlStateManager._glBindVertexArray(vao);
            GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        }
        FxShared.restore();
    }

    private static Vector4f clip(Matrix4f m, Vec3 p) {
        return m.transform(new Vector4f((float) p.x, (float) p.y, (float) p.z, 1));
    }
}
