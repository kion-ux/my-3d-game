package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 自分が状態異常にかかった時の画面の縁。霜・闇・紅の3枚を強さで重ねる */
final class ScreenFx {
    private static final ResourceLocation FROST = NkId.of("textures/combat/screen_frost.png"), EDGE = NkId.of("textures/combat/screen_edge.png");
    private static float frost, frostO, dark, darkO, mind, mindO, wound, woundO;

    private ScreenFx() {}

    static void tick(LocalPlayer p) {
        frostO = frost;
        darkO = dark;
        mindO = mind;
        woundO = wound;
        frost = Mth.lerp(0.25F, frost, CombatState.has(p, NkEffects.FROZEN) ? 1F : CombatState.chill(p) * 0.17F);
        dark = Mth.lerp(0.15F, dark, CombatState.has(p, NkEffects.SLUMBER) ? 1F : CombatState.has(p, NkEffects.TERROR) ? 0.8F : CombatState.has(p, NkEffects.SEALED) ? 0.35F : 0F);
        mind = Mth.lerp(0.15F, mind, CombatState.has(p, NkEffects.CONFUSION) ? 0.6F : CombatState.has(p, NkEffects.TERROR) ? 0.35F : 0F);
        wound = Mth.lerp(0.2F, wound, CombatState.has(p, NkEffects.BLEED) ? 0.3F + 0.1F * Mth.sin(p.tickCount * 0.35F) : 0F);
    }

    static void clear() {
        frost = frostO = dark = darkO = mind = mindO = wound = woundO = 0;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        if (Minecraft.getInstance().options.hideGui && !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        float t = delta.getGameTimeDeltaPartialTick(true);
        draw(g, FROST, Mth.lerp(t, frostO, frost), 0xFFFFFF);
        draw(g, EDGE, Mth.lerp(t, darkO, dark), 0x05030A);
        draw(g, EDGE, Mth.lerp(t, mindO, mind), 0x7A0A34);
        draw(g, EDGE, Mth.lerp(t, woundO, wound), 0x6E0808);
    }

    private static void draw(GuiGraphics g, ResourceLocation tex, float a, int rgb) {
        if (a < 0.02F) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        g.setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, Math.min(1F, a));
        g.blit(tex, 0, 0, g.guiWidth(), g.guiHeight(), 0, 0, 256, 144, 256, 144);
        g.setColor(1F, 1F, 1F, 1F);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
