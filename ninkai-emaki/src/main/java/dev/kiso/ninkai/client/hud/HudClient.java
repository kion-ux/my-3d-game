package dev.kiso.ninkai.client.hud;

import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.util.NkId;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/**
 * HUD の登録。バニラの層の間に差し込み、体力や満腹度の段は {@code leftHeight / rightHeight} を通じて譲り合う。
 * 部品は「tick で値を集める」「render で動かして描く」に分かれる。
 */
public final class HudClient {
    private static final ResourceLocation AIM_RETICLE = NkId.of("reticle"), AIM_LOCK = NkId.of("lock_on");

    private HudClient() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, HudConfig.SPEC, "ninkai/hud-client.toml");
        modBus.addListener(HudClient::layers);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(RenderLevelStageEvent.class, HudWorld::capture);
        bus.addListener(EventPriority.HIGHEST, RenderGuiEvent.Pre.class, e -> Hud.begin(e.getPartialTick()));
        bus.addListener(EventPriority.LOWEST, RenderGuiEvent.Pre.class, e -> Daiji.render(e.getGuiGraphics()));
        bus.addListener(ClientTickEvent.Post.class, e -> tick());
        bus.addListener(EventPriority.HIGH, RenderGuiLayerEvent.Pre.class, HudClient::hideOthers);
        bus.addListener(EventPriority.HIGH, CustomizeGuiOverlayEvent.BossEventProgress.class, BossPart::bar);
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            BossPart.clear();
            MidarePart.clear();
            KamaePart.clear();
        });
    }

    private static void layers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, NkId.of("hud_nameplate"), layer(NameplatePart::render));
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, NkId.of("hud_center"), layer(CenterPart::render));
        e.registerAbove(VanillaGuiLayers.AIR_LEVEL, NkId.of("hud_status"), layer(StatusPart::effects));
        e.registerAbove(VanillaGuiLayers.AIR_LEVEL, NkId.of("hud_gauge"), layer(GaugePart::render));
        e.registerAbove(NkId.of("hud_gauge"), NkId.of("hud_midare"), layer(MidarePart::own));
        e.registerAbove(NkId.of("hud_midare"), NkId.of("hud_kamae"), layer(KamaePart::render));
        e.registerAbove(NkId.of("hud_nameplate"), NkId.of("hud_midare_foes"), layer(MidarePart::foes));
        e.registerBelow(VanillaGuiLayers.EFFECTS, NkId.of("hud_header"), layer(g -> {
            HeaderPart.render(g);
            StatusPart.toggles(g);
        }));
        e.wrapLayer(VanillaGuiLayers.EFFECTS, old -> (g, t) -> {
            float dy = effectShift(g);
            g.pose().pushPose();
            g.pose().translate(0F, dy, 0F);
            old.render(g, t);
            g.pose().popPose();
        });
        e.wrapLayer(VanillaGuiLayers.BOSS_OVERLAY, old -> (g, t) -> {
            BossPart.before(g);
            old.render(g, t);
            BossPart.after(g);
        });
        e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, NkId.of("hud_sign"), layer(SignPart::render));
        e.registerAbove(NkId.of("hud_sign"), NkId.of("hud_prompt"), layer(PromptPart::render));
        e.registerAbove(NkId.of("hud_prompt"), NkId.of("hud_mission"), layer(MissionPart::render));
        e.registerAbove(NkId.of("hud_mission"), NkId.of("hud_title"), layer(TitlePart::render));
        e.registerAbove(NkId.of("hud_title"), NkId.of("hud_notice"), layer(NoticePart::render));
    }

    private static LayeredDraw.Layer layer(Consumer<GuiGraphics> part) {
        return (g, t) -> {
            if (Hud.ready() && Hud.data != null && !Hud.MC.options.hideGui && HudConfig.ENABLED.get()) part.accept(g);
        };
    }

    private static void tick() {
        if (!Hud.ready() || Hud.data == null || Hud.MC.isPaused()) return;
        HeaderPart.tick();
        TargetWatch.tick();
        SignPart.tick();
        StatusPart.tick();
        MissionPart.tick();
        NameplatePart.tick();
        NoticePart.tick();
    }

    /** 見せ場の間と、専用の照準を出す間は、バニラと肩越し用の照準を止める */
    private static void hideOthers(RenderGuiLayerEvent.Pre e) {
        ResourceLocation n = e.getName();
        if (Stage.isQuiet() && (n.equals(VanillaGuiLayers.HOTBAR) || n.equals(VanillaGuiLayers.EXPERIENCE_BAR) || n.equals(VanillaGuiLayers.EXPERIENCE_LEVEL) || n.equals(VanillaGuiLayers.SELECTED_ITEM_NAME))) {
            e.setCanceled(true);
            return;
        }
        if (!n.equals(VanillaGuiLayers.CROSSHAIR) && !n.equals(AIM_RETICLE) && !n.equals(AIM_LOCK)) return;
        if (Stage.isQuiet() || CenterPart.ownCrosshair() && !(n.equals(VanillaGuiLayers.CROSSHAIR) && Hud.debugOpen())) e.setCanceled(true);
    }

    /** 右上の効果アイコン。系統の列に届くほど並んだら、列の下へ下げる */
    private static float effectShift(GuiGraphics g) {
        int good = 0, bad = 0;
        for (MobEffectInstance i : Hud.player == null ? java.util.List.<MobEffectInstance>of() : Hud.player.getActiveEffects()) {
            if (!i.showIcon()) continue;
            if (i.getEffect().value().isBeneficial()) good++;
            else bad++;
        }
        int cols = Math.max(good, bad);
        float dy = cols > 0 && g.guiWidth() - cols * 25F < Hud.headerRight + 4F ? Hud.headerRowBottom : 0F;
        Hud.effectBottom = cols == 0 ? 0F : dy + (bad > 0 ? 52F : 26F);
        return dy;
    }
}
