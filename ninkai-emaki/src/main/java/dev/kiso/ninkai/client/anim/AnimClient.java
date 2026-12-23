package dev.kiso.ninkai.client.anim;

import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.anim.hand.HandLayer;
import dev.kiso.ninkai.client.anim.hand.HandMesh;
import dev.kiso.ninkai.client.anim.hand.SkinTone;
import dev.kiso.ninkai.client.anim.human.AnimWorld;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.human.PlayerPoser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** プレイヤー/人型の骨格アニメと一人称の手 */
public final class AnimClient {
    private AnimClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        modBus.addListener(RegisterClientReloadListenersEvent.class, e -> {
            e.registerReloadListener(ClipLibrary.INSTANCE);
            e.registerReloadListener(HandMesh.FIRST_PERSON);
            e.registerReloadListener(HandMesh.THIRD_PERSON);
        });
        modBus.addListener(EntityRenderersEvent.AddLayers.class, AnimClient::layers);
        PlayerBones.register();

        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.isPaused()) return;
            for (AbstractClientPlayer p : mc.level.players()) HumanAnimator.tickPlayer(p);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderFrameEvent.Pre.class, e -> {
            AnimWorld.set(false);
            PlayerPoser.beginFrame();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.class, e -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) AnimWorld.set(true);
            else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) AnimWorld.set(false);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderPlayerEvent.Pre.class, e -> {
            if (e.getEntity() instanceof AbstractClientPlayer p) PlayerPoser.begin(p);
        });
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, e -> PlayerPoser.end());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, RenderHandEvent.class, FirstPerson::hand);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, FirstPerson::camera);
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, e -> {
            if (!e.getLevel().isClientSide()) return;
            HumanAnimator.reset();
            SkinTone.clear();
        });
    }

    private static void layers(EntityRenderersEvent.AddLayers e) {
        PlayerPoser.modelsReloaded();
        for (PlayerSkin.Model skin : e.getSkins()) if (e.getSkin(skin) instanceof PlayerRenderer r) r.addLayer(new HandLayer(r));
    }
}
