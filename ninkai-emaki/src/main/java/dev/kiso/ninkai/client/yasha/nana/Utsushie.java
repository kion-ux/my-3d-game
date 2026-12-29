package dev.kiso.ninkai.client.yasha.nana;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/** 水鏡の、紙と筆。逆さの世界を別の紙に写し、水の面を塗る。何を写すかは {@link Suikyou} が決める */
final class Utsushie {
    @Nullable private static FxShader shader;
    @Nullable private static TextureTarget kami;
    private static boolean egaku;

    private Utsushie() {}

    static void init(IEventBus modBus) {
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener((ResourceManagerReloadListener) rm -> {
            if (shader != null) shader.delete();
            shader = FxShader.load(rm, "yasha_hoshimizu", "yasha_hoshimizu");
        }));
    }

    /** 逆さの紙に描いている間か */
    static boolean egaku() {
        return egaku;
    }

    /** 紙に写せるか。影の仕組みを替える MOD の下では、空だけを映す */
    static boolean utsuru() {
        return shader != null && !FxShared.shaderPack();
    }

    /** y の水面で折り返した世界を、紙に描く。sora=空の星 hito=映す者 hoka=ほかに立つ物 */
    static void utsusu(RenderLevelStageEvent e, double y, Runnable sora, Predicate<Entity> hito, Runnable hoka) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 c = e.getCamera().getPosition();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        RenderTarget main = mc.getMainRenderTarget();
        int w = Math.max(1, main.width), h = Math.max(1, main.height);
        if (kami == null || kami.width != w || kami.height != h) {
            if (kami != null) kami.destroyBuffers();
            kami = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            kami.setFilterMode(GL11C.GL_LINEAR);
            kami.setClearColor(0, 0, 0, 0);
        }
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        kami.clear(Minecraft.ON_OSX);
        kami.bindWrite(true);
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix().set(e.getModelViewMatrix()).translate(0, (float) (2 * (y - c.y)), 0).scale(1, -1, 1);
        RenderSystem.applyModelViewMatrix();
        GL11C.glFrontFace(GL11C.GL_CW);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        boolean boxes = d.shouldRenderHitBoxes();
        d.setRenderHitBoxes(false);
        d.setRenderShadow(false);
        egaku = true;
        try {
            // 空は遠くにあるので、折り返しても場所は動かない。目の高さぶんを戻してから描く
            stack.pushMatrix().translate(0, (float) (2 * (y - c.y)), 0);
            RenderSystem.applyModelViewMatrix();
            sora.run();
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            for (Entity x : mc.level.entitiesForRendering()) {
                if (x instanceof AbstractClientPlayer p && (p.isSpectator() || x == mc.player && mc.options.getCameraType().isFirstPerson() && !e.getCamera().isDetached())) continue;
                if (x.isInvisible() || !hito.test(x)) continue;
                Vec3 at = x.getPosition(pt).subtract(c);
                d.render(x, at.x, at.y, at.z, x.getViewYRot(pt), pt, new PoseStack(), buffers, LightTexture.pack(4, 12));
            }
            hoka.run();
            buffers.endBatch();
        } finally {
            egaku = false;
            d.setRenderShadow(true);
            d.setRenderHitBoxes(boxes);
            GL11C.glFrontFace(GL11C.GL_CCW);
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            main.bindWrite(true);
        }
    }

    /** 水の面を塗る。wa=輪を四つずつ */
    static void mizu(RenderLevelStageEvent e, MeshData mesh, boolean utsuru, float[] toki, float[] iro, float[] wa, int kazu) {
        if (shader == null) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11C.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, 0, 1);
        shader.use();
        GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
        GlStateManager._bindTexture(utsuru && kami != null ? kami.getColorTextureId() : 0);
        shader.set("Mirror", 0).set("ViewProj", new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix())).set("ScreenSize", (float) main.width, (float) main.height)
            .set("Toki", toki[0], utsuru ? toki[1] : 0, toki[2], toki[3]).set("Ue", iro[0], iro[1], iro[2]).set("Naka", iro[3], iro[4], iro[5]).set("Oki", iro[6], iro[7], iro[8])
            .set("Fukasa", iro[9], iro[10], iro[11]).set("Hikari", iro[12], iro[13], iro[14], iro[15]).setArray4("Wa", wa).set("WaN", kazu);
        BufferUploader.draw(mesh);
        FxShared.restore();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
