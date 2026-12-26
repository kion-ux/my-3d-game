package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.client.fx.core.CastHooks;
import dev.kiso.ninkai.client.sound.CastSounds;
import dev.kiso.ninkai.client.fx.core.CoreFx;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.joml.Matrix4f;

/** エフェクトエンジン */
public final class FxClient {
    private FxClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, FxConfig.SPEC, "ninkai/fx-client.toml");
        modBus.addListener(ModConfigEvent.Reloading.class, e -> {
            if (e.getConfig().getSpec() == FxConfig.SPEC) FxGovernor.reset();
        });
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(new SimplePreparableReloadListener<FxTextures.Prepared>() {
            @Override
            protected FxTextures.Prepared prepare(ResourceManager rm, ProfilerFiller p) {
                return FxTextures.prepare(rm);
            }

            @Override
            protected void apply(FxTextures.Prepared data, ResourceManager rm, ProfilerFiller p) {
                FxTextures.upload(data);
                FxPipeline.INSTANCE.reload(rm);
                dev.kiso.ninkai.client.fx.stage.StageGl.reload(rm);
            }
        }));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> FxEngine.tick());
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, FxClient::stage);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (e.getLevel().isClientSide) EntityFxRuntime.joined(e.getEntity());
        });
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, e -> {
            float p = (float) e.getPartialTick();
            e.setYaw(e.getYaw() + FxEngine.SCREEN.shakeAngle(0, p));
            e.setPitch(e.getPitch() + FxEngine.SCREEN.shakeAngle(1, p));
            e.setRoll(e.getRoll() + FxEngine.SCREEN.shakeAngle(2, p) * 0.7F);
        });
        dev.kiso.ninkai.client.fx.stage.Stage.init();
        CoreFx.register();
        CastHooks.init();
        CastSounds.init();
        BodyFire.init();
    }

    private static void stage(RenderLevelStageEvent e) {
        FxPipeline p = FxPipeline.INSTANCE;
        RenderLevelStageEvent.Stage st = e.getStage();
        Camera cam = e.getCamera();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        try {
            if (st == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
                p.captureFog();
                if (p.ready() && !FxQuality.shaderPack()) FxEngine.renderDecals(viewProj(e), cam.getPosition());
            } else if (st == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                FxEngine.renderSolid(e.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(), cam.getPosition(), partial);
            } else if (st == RenderLevelStageEvent.Stage.AFTER_LEVEL && p.ready()) {
                p.draws = 0;
                dev.kiso.ninkai.client.fx.wind.WindLines.projection(e.getProjectionMatrix());
                FxEngine.renderWorld(viewProj(e), cam.getPosition(), cam.rotation(), partial);
            }
        } catch (RuntimeException ex) {
            p.fail(st.toString(), ex);
            p.restore();
        }
    }

    private static Matrix4f viewProj(RenderLevelStageEvent e) {
        return new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
    }

    /** 手を描き終えた直後（GUIの前）に Mixin から呼ばれる */
    public static void afterHand(Matrix4f handViewProj, boolean handVisible, float partial) {
        FxPipeline p = FxPipeline.INSTANCE;
        if (!p.ready() || Minecraft.getInstance().level == null) return;
        try {
            FxEngine.renderHand(handViewProj, handVisible, partial);
            dev.kiso.ninkai.client.fx.wind.WindLines.render(partial);
        } catch (RuntimeException ex) {
            p.fail("hand", ex);
            p.restore();
        }
    }
}
