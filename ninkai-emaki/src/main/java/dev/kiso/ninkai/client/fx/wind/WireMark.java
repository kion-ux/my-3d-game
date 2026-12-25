package dev.kiso.ninkai.client.fx.wind;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.client.camera.Reticle;
import dev.kiso.ninkai.client.input.move.WireEngine;
import dev.kiso.ninkai.client.input.move.WireSearch;
import dev.kiso.ninkai.mobility.wire.WireKind;
import javax.annotation.Nullable;
import dev.kiso.ninkai.client.model.NkClock;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** 鉤が掛かる一番良い所に出す、小さな筆の印。候補が移る時は点から点へ滑る */
final class WireMark {
    private static final ResourceLocation MARK = NkId.of("textures/gui/aim/wire.png");
    @Nullable private static Vec3 at, atO;
    private static float show, showO, pop, popO;
    private static boolean enemy;
    private static double missed = -100;

    private WireMark() {}

    static void register(IEventBus modBus) {
        modBus.addListener(RegisterGuiLayersEvent.class, e -> e.registerBelow(VanillaGuiLayers.CROSSHAIR, NkId.of("wire_mark"), WireMark::draw));
    }

    /** 何にも掛からなかった。照準の所で爪が閉じ、右へ左へ小さく振れて消える */
    static void miss() {
        missed = NkClock.now();
    }

    private static void drawMiss(GuiGraphics g) {
        float t = (float) ((NkClock.now() - missed) / 9);
        if (t < 0 || t >= 1) return;
        float x = g.guiWidth() / 2F + (float) Math.sin(t * 19) * 5F * (1 - t) * (1 - t), k = 2.1F - 0.6F * Math.min(1, t * 4);
        g.pose().pushPose();
        g.pose().translate(x, g.guiHeight() / 2F, 0F);
        g.pose().scale(k * (0.55F + 0.45F * (1 - Math.min(1, t * 4))), k, 1F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(0.72F, 0.74F, 0.78F, Math.min(1, (1 - t) * 2.2F) * 0.95F);
        g.blit(MARK, -9, -9, 18, 18, 0F, 0F, 36, 36, 72, 36);
        g.setColor(1F, 1F, 1F, 1F);
        g.pose().popPose();
    }

    static void tick(Minecraft mc) {
        WireSearch.Spot s = mc.player == null ? null : WireEngine.spot();
        showO = show;
        popO = pop;
        atO = at;
        show = Mth.approach(show, s != null ? 1F : 0F, s != null ? 0.34F : 0.25F);
        pop *= 0.6F;
        if (s != null) {
            Vec3 want = s.at();
            boolean foe = s.kind() == WireKind.ENTITY;
            if (at == null || showO <= 0F) at = atO = want;
            else {
                if (at.distanceToSqr(want) > 9 || foe != enemy) pop = 1F;
                at = at.lerp(want, 0.55);
            }
            enemy = foe;
        } else if (show <= 0F) at = atO = null;
    }

    private static void draw(GuiGraphics g, DeltaTracker time) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.hideGui && mc.player != null) drawMiss(g);
        if (at == null || atO == null || mc.options.hideGui || mc.player == null) return;
        float partial = time.getGameTimeDeltaPartialTick(true), a = Mth.lerp(partial, showO, show);
        if (a <= 0.01F) return;
        Vec3 p = atO.lerp(at, partial);
        float[] s = Reticle.project(p, g);
        if (s == null || s[2] < 0.5F || s[0] < 6 || s[1] < 6 || s[0] > g.guiWidth() - 6 || s[1] > g.guiHeight() - 6) return;
        double d = p.distanceTo(mc.gameRenderer.getMainCamera().getPosition());
        float k = (float) Mth.clamp(1.3 - d * 0.012, 0.8, 1.2) * (1.35F - 0.35F * a) * (1F + 0.35F * Mth.lerp(partial, popO, pop));
        g.pose().pushPose();
        g.pose().translate(s[0], s[1], 0F);
        g.pose().scale(k, k, 1F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1F, 1F, 1F, a * 0.92F);
        // 画像は左が地形用（生成り）、右が生き物用（朱）
        g.blit(MARK, -9, -9, 18, 18, enemy ? 36F : 0F, 0F, 36, 36, 72, 36);
        g.setColor(1F, 1F, 1F, 1F);
        g.pose().popPose();
    }
}
