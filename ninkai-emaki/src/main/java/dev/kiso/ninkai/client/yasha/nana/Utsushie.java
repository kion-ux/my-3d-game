package dev.kiso.ninkai.client.yasha.nana;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.entity.look.PeopleModels;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.model.NkClock;
import dev.kiso.ninkai.client.model.NkDraw;
import dev.kiso.ninkai.client.model.NkHeldItems;
import dev.kiso.ninkai.client.model.NkModelInstance;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Yakusha;
import dev.kiso.ninkai.entity.yasha.Yakushas;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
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
        NkDraw.eye((float) (2 * (y - c.y)));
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
            NkDraw.eye(0);
            d.setRenderShadow(true);
            d.setRenderHitBoxes(boxes);
            GL11C.glFrontFace(GL11C.GL_CCW);
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            main.bindWrite(true);
        }
    }

    // ------------------------------------------------------------ 写し身の体

    private static final Matrix4f NE = new Matrix4f(), TE = new Matrix4f();

    /** 写し身ひとりの、体と手の物 */
    static final class Karada {
        private static final float OOKISA = 0.9375F / 16;
        private final NpcLook look;
        private final ItemStack mochi;
        @Nullable private NkModelInstance m;
        private String tatsu = "player/nana_tatsu", oita = "";
        private final List<Object[]> machi = new ArrayList<>();

        Karada(int who) {
            NpcLooks.orBuiltIn();
            Yakusha y = Yakushas.of(who < 0 ? Hoshi.HAGUN : Hoshi.at(who));
            look = y == null ? NpcLook.EMPTY : y.look();
            mochi = y == null ? ItemStack.EMPTY : who < 0 ? new Nana.Sugata(0, true, 0).stack() : y.held();
        }

        void tatsu(String clip) {
            tatsu = clip;
        }

        void odoru(String clip, float speed) {
            machi.add(new Object[] {clip, speed});
        }

        void kaku(Hitokage h, Vec3 cam, float pt, float k, boolean sakasa) {
            var id = PeopleModels.model(look);
            if (m == null || !m.id().equals(id)) {
                m = new NkModelInstance(id);
                m.springsEnabled = true;
                oita = "";
            }
            if (!tatsu.equals(oita)) m.animator.locomotion().clear().idle(oita = tatsu);
            if (m.model() == null) return;
            for (Object[] o : machi) m.animator.play((String) o[0], (Float) o[1]);
            machi.clear();
            for (String f : new String[] {"face_blink", "face_angry", "face_hurt"}) m.visible(f, false);
            for (int i = 0; i < 4; i++) m.visible("ware_" + (i < 2 ? 1 : 2) + "_" + i, false);
            m.visible("sword_hilt", false);
            Vec3 at = h.atO.lerp(h.at, pt);
            NE.identity().scale(look.height).rotateY((180 - Mth.rotLerp(pt, h.yawO, h.yaw)) * Mth.DEG_TO_RAD).scale(OOKISA);
            m.update(NkClock.now(), at, NE, 0.4F);
            m.color = Math.round(k * 255) << 24 | h.iro;
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            int light = LightTexture.pack(4 + Math.round(11 * h.akari), 12);
            PoseStack pose = new PoseStack();
            pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            NkDraw.model(m, pose.last().pose(), NE, buffers, light, OverlayTexture.NO_OVERLAY, NkDraw.Visibility.NORMAL);
            if (k > 0.6F && m.matrix("item_r", TE)) NkHeldItems.render(null, mochi, HumanoidArm.RIGHT, pose, NE.mul(TE, TE), buffers, light);
            if (!sakasa) buffers.endBatch();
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
