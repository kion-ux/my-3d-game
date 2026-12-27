package dev.kiso.ninkai.client.mise;

import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** 銭が動いた時だけ、画面の端で数が転がる小さな財布。忍モードの間は忍の計器が同じ事をするので出ない */
final class PurseHud {
    private static final float STAY = 2.6F;
    private static int mon = -1, gain;
    private static float shown, age = 99F;
    private static long last;

    private PurseHud() {}

    static void clear() {
        mon = -1;
        age = 99F;
    }

    static void render(GuiGraphics g, DeltaTracker tracker) {
        Minecraft mc = Minecraft.getInstance();
        long t = net.minecraft.Util.getNanos();
        float gap = (t - last) / 1.0E9F, dt = Math.min(0.1F, gap);
        last = t;
        if (mc.player == null) return;
        int now = NinjaData.of(mc.player).mon;
        if (mon < 0) shown = mon = now;
        if (now != mon) {
            gain = age < STAY ? gain + now - mon : now - mon;
            age = age < STAY ? Math.min(age, 0.2F) : 0F;
            mon = now;
        }
        // 店の画面や手帳を開いている間に動いた分は、そちらで見えている
        if (mc.screen != null || gap > 0.5F && age > 0F) {
            shown = mon;
            age = 99F;
        }
        if (age >= STAY) {
            shown = mon;
            return;
        }
        age += dt;
        shown = Math.abs(mon - shown) < 0.6F ? mon : Motion.approach(shown, mon, dt, 8F);
        if (NinjaStatus.of(mc.player).ninjaMode || mc.options.hideGui || Stage.isQuiet()) return;
        float a = Motion.clamp(age / 0.16F) * Motion.clamp((STAY - age) / 0.4F);
        Ink ink = Ink.on(g).alpha(a);
        String count = Zeni.number(Math.round(shown)), plus = (gain > 0 ? "+" : "−") + Zeni.number(Math.abs(gain));
        float cw = ink.width(InkFont.FUDE, count, 11F), w = Math.max(54F, cw + 30F), x = g.guiWidth() - w - 6F + (1F - Motion.outCubic(Motion.clamp(age / 0.22F))) * 14F, y = g.guiHeight() - 46F;
        KitDraw.inkPanel(ink, x, y, w, 17F, 0.66F, 1F);
        float hop = 1F + 0.22F * Math.max(0F, 1F - age / 0.35F);
        ink.center(KitSprites.get().mon, x + 11F, y + 8.5F, 11F * hop, 11F * hop, 0xFFFFFFFF);
        ink.textRight(InkFont.FUDE, count, x + w - 7F, y + 8.7F, 11F, Kit.KIN_BRIGHT);
        ink.textRight(InkFont.MIDASHI, plus, x + w - 7F, y - 5F - 4F * Motion.outCubic(Motion.clamp(age / 0.5F)), 8F, gain > 0 ? Kit.KIN_BRIGHT : 0xFFF0A088);
        ink.flush();
    }
}
