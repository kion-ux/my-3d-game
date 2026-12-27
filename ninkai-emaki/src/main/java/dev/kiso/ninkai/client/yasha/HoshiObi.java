package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.hud.NinkaiHud;
import dev.kiso.ninkai.entity.yasha.Hoshi;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** 夜叉の体力の帯。上に北斗の七つ星が並び、その人の星だけが燃えている。体力は一筆の墨で、段の境に切れ目がある */
final class HoshiObi {
    private static final ResourceLocation STAR = NkId.of("textures/yasha/hoshi.png");
    /** 柄杓の形（右, 下）。空の {@link Hokuto} と同じ並び */
    private static final float[][] AT = {{34, 1}, {36, 13}, {23, 15.5F}, {20, 7}, {9.5F, 5.5F}, {0, 3}, {-10, 8}};
    private static float health = -1, trail, hurt, age, show;
    private static int of = -1;
    private static long last;

    private HoshiObi() {}

    static void init(IEventBus modBus) {
        NinkaiHud.unlabelled(e -> e instanceof Yasha);
        modBus.addListener(RegisterGuiLayersEvent.class, e -> e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, NkId.of("yasha_obi"), (g, t) -> render(g)));
    }

    static void clear() {
        of = -1;
        show = 0;
        NinkaiHud.reserveTop(0);
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        long now = net.minecraft.Util.getNanos();
        float dt = mc.isPaused() ? 0 : Math.min(0.1F, (now - last) / 1.0E9F);
        last = now;
        Butai b = YashaClient.nearest();
        Yasha y = b == null ? null : b.who;
        boolean on = y != null && b.obi() && y.role() != null;
        show = Motion.toward(show, on ? 1 : 0, dt * 2.2F);
        if (y == null || show <= 0) {
            clear();
            return;
        }
        if (of != y.getId()) {
            of = y.getId();
            health = trail = y.getHealth() / y.getMaxHealth();
            age = hurt = 0;
        }
        float p = y.getHealth() / y.getMaxHealth();
        // 段の底で止まっている 1 は、使い切ったのと同じに見せる
        if (y.phase() >= 3 && y.getHealth() <= 1.01F) p = 0;
        if (p < health - 0.002F) hurt = 0.5F;
        health = Motion.approach(health, p, dt, 16);
        hurt -= dt;
        age += dt;
        if (hurt <= 0 || trail < health) trail = Motion.approach(trail, health, dt, 4);
        if (mc.options.hideGui) return;

        Ink ink = Ink.on(g);
        KitSprites art = KitSprites.get();
        float w = 206, cx = g.guiWidth() / 2F, x = cx - w / 2F, open = Motion.outCubic(age / 0.9F), a = show;
        // 左上の列とぶつかる時は右へ寄り、それも狭ければ下の段へ
        float top = 5;
        if (NinkaiHud.headerRight() > x - 14) {
            if (NinkaiHud.headerRight() + 14 + w < g.guiWidth() - 6) x = NinkaiHud.headerRight() + 14;
            else top = NinkaiHud.headerRow() + 4;
        }
        cx = x + w / 2F;
        float line = top + 27;
        int star = y.star().ordinal(), tint = Hokuto.tint(star) | 0xFF000000;
        String name = y.role().title().getString();
        float size = ink.fit(InkFont.FUDE, name, 17, w - 74), nw = ink.width(InkFont.FUDE, name, size), left = cx - (nw + 58) / 2F, nx = left + 58;
        ink.alpha(a);
        ink.draw(art.smudge, left - 22, top - 5, nw + 102, 31, Kit.alpha(Kit.SUMI, 0.66F));
        // 星をつなぐ細い墨
        for (int i = 0; i < 6; i++) stroke(ink, art, left + 11 + AT[i][0], top + 3 + AT[i][1], left + 11 + AT[i + 1][0], top + 3 + AT[i + 1][1], Kit.alpha(0xFF8C9AA8, 0.55F));
        stroke(ink, art, left + 11 + AT[3][0], top + 3 + AT[3][1], left + 11 + AT[0][0], top + 3 + AT[0][1], Kit.alpha(0xFF8C9AA8, 0.40F));
        ink.outline(Kit.alpha(0xFF0C0A10, 0.9F), 0.7F);
        ink.brush(open, 0).text(InkFont.FUDE, name, nx, top + 11.5F, size, Kit.WASHI);
        ink.brush(1, 0);
        ink.plain();
        float shake = Motion.shake(0.5F - hurt, 0.25F) * 1.4F;
        KitDraw.bar(ink, x + shake, line, w * open, 8, health, trail, tint(tint), false);
        for (int i = 1; i < 3; i++) if (y.phase() <= 3 - i) ink.rotated(art.tick, x + shake + w * open * i / 3F, line + 4, 10, 1.8F, 78, Kit.alpha(0xFF0C0A10, 0.95F));
        ink.flush();
        for (int i = 0; i < 7; i++) {
            float sx = left + 11 + AT[i][0], sy = top + 3 + AT[i][1];
            boolean lit = (Hokuto.mine() & 1 << i) != 0;
            if (i == star) {
                float fl = 1 + 0.10F * Mth.sin(age * 9) + 0.06F * Mth.sin(age * 23);
                star(g, sx, sy, 17 * fl, tint, 0.95F * a);
                star(g, sx, sy, 8 * fl, 0xFFFFFFFF, a);
            } else star(g, sx, sy, lit ? 9 : 5.5F, lit ? 0xFFFFF0C8 : 0xFF8FA0B0, (lit ? 0.95F : 0.6F) * a);
        }
        g.setColor(1, 1, 1, 1);
        NinkaiHud.reserveTop(line + 12);
    }

    /** 帯は星の色を、絵の具に寄せて */
    private static int tint(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return 0xFF000000 | (int) (r * 0.62F + 24) << 16 | (int) (g * 0.66F + 18) << 8 | (int) (b * 0.70F + 18);
    }

    private static void stroke(Ink ink, KitSprites art, float x0, float y0, float x1, float y1, int argb) {
        float dx = x1 - x0, dy = y1 - y0;
        ink.rotated(art.tick, (x0 + x1) / 2, (y0 + y1) / 2, Mth.sqrt(dx * dx + dy * dy), 0.9F, (float) Math.toDegrees(Math.atan2(dy, dx)), argb);
    }

    private static void star(GuiGraphics g, float x, float y, float d, int rgb, float a) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.blendFunc(770, 1);
        g.setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, a);
        g.pose().pushPose();
        g.pose().translate(x - d / 2, y - d / 2, 0);
        g.pose().scale(d / 64F, d / 64F, 1);
        g.blit(STAR, 0, 0, 0, 0, 64, 64, 64, 64);
        g.pose().popPose();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
    }
}
