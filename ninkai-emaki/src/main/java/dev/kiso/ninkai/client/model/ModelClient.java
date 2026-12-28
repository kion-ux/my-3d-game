package dev.kiso.ninkai.client.model;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.util.NkId;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** 独自モデル(nk_models)エンジン */
public final class ModelClient {
    private ModelClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ModelConfig.SPEC, "ninkai/model-client.toml");
        BoneSources.register(e -> NkEntityRenderer.of(e) != null, NkEntityRenderer.SOURCE);
        NkAnchor.register();

        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> {
            e.registerReloadListener(NkModelLibrary.INSTANCE);
            e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) r -> dev.kiso.ninkai.client.cloth.Cloths.reload());
        });
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), NkId.of("nk_dissolve"), DefaultVertexFormat.NEW_ENTITY), NkRenderTypes::dissolveShader);
            } catch (IOException ex) {
                LogUtils.getLogger().error("ninkai: 溶解シェーダーを読めません。半透明で代用します", ex); // 演出が落ちるだけなので起動は止めない
            }
        });
        // 登録はほかの分野の初期化で行われるので、必ず全部出揃った後に拾う
        modBus.addListener(EventPriority.LOWEST, RegisterClientExtensionsEvent.class, NkItemRenderer::extensions);
        modBus.addListener(ModelEvent.ModifyBakingResult.class, NkItemRenderer::wrapModels);
        modBus.addListener(EntityRenderersEvent.AddLayers.class, ModelClient::layers);

        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            NkClock.tick();
            if (Minecraft.getInstance().level != null) NkInstances.tick();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderFrameEvent.Pre.class, e -> NkClock.beginFrame());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.class, ModelClient::stage);
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, e -> {
            if (!e.getLevel().isClientSide()) return;
            NkInstances.clear();
            NkWearables.clear();
        });
        if (Boolean.getBoolean("ninkai.model.samples")) NkModelSamples.init(modBus);
    }

    private static void stage(RenderLevelStageEvent e) {
        RenderLevelStageEvent.Stage s = e.getStage();
        if (s == RenderLevelStageEvent.Stage.AFTER_SKY) NkClock.beginWorld();
        else if (s == RenderLevelStageEvent.Stage.AFTER_LEVEL) NkClock.endWorld();
        else if (s == RenderLevelStageEvent.Stage.AFTER_ENTITIES) NkModelDebug.render(e.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource());
    }

    private static void layers(EntityRenderersEvent.AddLayers e) {
        for (PlayerSkin.Model skin : e.getSkins()) if (e.getSkin(skin) instanceof LivingEntityRenderer<?, ?> r) NkWearableLayer.attach(r);
        for (EntityType<?> type : e.getEntityTypes()) {
            EntityRenderer<?> r = e.getRenderer(type);
            if (r instanceof LivingEntityRenderer<?, ?> living) NkWearableLayer.attach(living);
        }
    }
}
