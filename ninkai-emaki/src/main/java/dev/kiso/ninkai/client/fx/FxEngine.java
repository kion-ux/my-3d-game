package dev.kiso.ninkai.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.slf4j.Logger;

/** 進行役。部品・粒子・画面演出を毎tick進め、毎フレーム集めて {@link FxPipeline} に渡す。 */
public final class FxEngine {
    private static final Logger LOG = LogUtils.getLogger();
    static final FxDraw WORLD = new FxDraw(false), HAND = new FxDraw(true);
    static final List<FxNode> NODES = new ArrayList<>();
    private static final List<FxNode> INCOMING = new ArrayList<>();
    static final FxParticles PARTICLES = new FxParticles();
    static final FxScreen SCREEN = new FxScreen();
    private static long ticks;
    private static ClientLevel level;
    private static Vec3 decalCam = Vec3.ZERO;
    private static boolean collected;
    static long collectNanos, drawNanos;

    static {
        WORLD.world = HAND.world = WORLD;
        WORLD.handLayer = HAND.handLayer = HAND;
    }

    private FxEngine() {}

    /** 部品を加える。次のtickから進む（描画は今のフレームから） */
    public static <T extends FxNode> T add(T node) {
        INCOMING.add(node);
        return node;
    }

    /** 今の世界時計（tick） */
    public static long ticks() {
        return ticks;
    }

    public static void clear() {
        NODES.clear();
        INCOMING.clear();
        PARTICLES.clear();
        SCREEN.clear();
        FxDebris.clear();
        WORLD.decals.clear();
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        FxQuality.refresh();
        if (mc.level != level) {
            level = mc.level;
            clear();
            EntityFxRuntime.clear();
        }
        if (level == null || mc.isPaused() || !level.tickRateManager().runsNormally()) return;
        ticks++;
        EntityFxRuntime.tick(level);
        NODES.addAll(INCOMING);
        INCOMING.clear();
        for (int i = 0; i < NODES.size(); i++) {
            FxNode n = NODES.get(i);
            if (n.dead) continue;
            if (n.delay > 0) {
                n.delay--;
                continue;
            }
            try {
                n.tick();
            } catch (RuntimeException e) {
                LOG.error("ninkai: FX部品 {} を止めました", n.getClass().getName(), e);
                n.dead = true;
            }
            if (++n.age >= n.life && n.life >= 0) n.dead = true;
        }
        NODES.removeIf(n -> n.dead);
        PARTICLES.tick(level);
        FxDebris.tick(level);
        SCREEN.tick();
    }

    /** 不透明の段（実体の直後）。破片や龍頭のモデル */
    static void renderSolid(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, float partial) {
        if (NODES.isEmpty() && FxDebris.isEmpty()) return;
        WORLD.camX = cam.x;
        WORLD.camY = cam.y;
        WORLD.camZ = cam.z;
        for (FxNode n : NODES) {
            if (n.dead || n.delay > 0) continue;
            ps.pushPose();
            try {
                n.solid(ps, buffers, WORLD, partial);
            } catch (RuntimeException e) {
                LOG.error("ninkai: FX部品 {} を止めました", n.getClass().getName(), e);
                n.dead = true;
            }
            ps.popPose();
        }
        FxDebris.render(ps, buffers, cam, partial);
        buffers.endBatch();
    }

    static void renderDecals(Matrix4f viewProj, Vec3 cam) {
        FxPipeline.INSTANCE.drawDecals(WORLD, decalCam, viewProj, cam);
    }

    /** 世界の最後。集めて描く */
    static void renderWorld(Matrix4f viewProj, Vec3 cam, Quaternionf rot, float partial) {
        long t0 = System.nanoTime();
        float time = (float) (ticks % 72000) + partial;
        FxTextures.syncRamps();
        FxRamp.nextFrame();
        WORLD.begin(cam, rot, time, partial);
        HAND.begin(cam, rot, time, partial);
        decalCam = cam;
        collect(NODES, partial);
        collect(INCOMING, partial);
        EntityFxRuntime.render(WORLD, partial);
        PARTICLES.render(WORLD, HAND, partial);
        collected = true;
        long t1 = System.nanoTime();
        if (FxQuality.shaderPack()) FxPipeline.INSTANCE.drawDecals(WORLD, cam, viewProj, cam);
        FxPipeline.INSTANCE.drawLayer(WORLD, viewProj);
        collectNanos = t1 - t0;
        drawNanos = System.nanoTime() - t1;
        FxGovernor.frame(WORLD.quads.lastQuads);
    }

    private static void collect(List<FxNode> list, float partial) {
        for (int i = 0; i < list.size(); i++) {
            FxNode n = list.get(i);
            if (n.dead || n.delay > 0) continue;
            try {
                float age = n.age + partial;
                n.render(WORLD, n.life > 0 ? Math.min(age, n.life) : age);
            } catch (RuntimeException e) {
                LOG.error("ninkai: FX部品 {} を止めました", n.getClass().getName(), e);
                n.dead = true;
            }
        }
    }

    /** 手の描画の後。手元の層と画面演出 */
    static void renderHand(Matrix4f viewProj, boolean handVisible, float partial) {
        if (collected && handVisible) FxPipeline.INSTANCE.drawLayer(HAND, viewProj);
        collected = false;
        dev.kiso.ninkai.client.fx.stage.StageGl.afterHand(partial);
        FxPipeline.INSTANCE.drawPost(SCREEN, partial);
    }

    static int textureId(ResourceLocation tex) {
        return Minecraft.getInstance().getTextureManager().getTexture(tex).getId();
    }

    /** 0xBS の明るさを 0..1 の見た目の明るさへ */
    static float lightLevel(int packed) {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null) return 1;
        float day = Mth.clamp(l.getSkyDarken(1F), 0.12F, 1F);
        float b = (packed >> 4 & 15) / 15F, s = (packed & 15) / 15F;
        b = b / (4 - 3 * b);
        s = s / (4 - 3 * s) * day;
        return Mth.clamp(Math.max(b, s) + 0.06F, 0, 1);
    }
}
