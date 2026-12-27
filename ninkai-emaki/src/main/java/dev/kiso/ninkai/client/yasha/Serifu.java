package dev.kiso.ninkai.client.yasha;

import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.entity.yasha.Yasha;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 夜叉の一言。画面の右寄りに、筆で縦に一行ずつ書かれて消える（英語は下に横書き）。見せ場で表示が消えている間も出る */
public final class Serifu {
    private static List<String> lines = List.of();
    private static long at;
    @Nullable private static Yasha who;

    private Serifu() {}

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class, e -> render(e.getGuiGraphics()));
    }

    static void say(Yasha y, String key) {
        if (!I18n.exists(key)) return;
        lines = new ArrayList<>(List.of(I18n.get(key).split("\n")));
        at = net.minecraft.Util.getMillis();
        who = y;
    }

    static void clear() {
        lines = List.of();
        who = null;
    }

    private static void render(GuiGraphics g) {
        if (who == null || lines.isEmpty()) return;
        float t = (net.minecraft.Util.getMillis() - at) / 1000F;
        int n = 0;
        for (String s : lines) n += s.length();
        boolean tate = Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ja");
        float step = tate ? 0.055F : 0.018F, stay = n * step + 1.5F + n * (tate ? 0.05F : 0.02F), out = Mth.clamp((t - stay) / 0.5F, 0, 1);
        if (out >= 1) {
            clear();
            return;
        }
        float w = g.guiWidth(), h = g.guiHeight();
        Ink ink = Ink.on(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 420);
        ink.pose();
        int i = 0;
        if (tate) {
            float size = h * 0.062F, x = w * 0.80F + (lines.size() - 1) * size * 0.75F;
            for (int c = 0; c < lines.size(); c++) {
                String s = lines.get(c);
                float y = h * 0.20F + c * size * 1.2F;
                for (int k = 0; k < s.length(); k++, i++) {
                    float a = Mth.clamp((t - i * step) / 0.16F, 0, 1);
                    if (a <= 0) continue;
                    char ch = s.charAt(k);
                    float dx = 0, dy = 0;
                    if (ch == '、' || ch == '。') {
                        dx = size * 0.55F;
                        dy = -size * 0.45F;
                    }
                    glyph(ink, String.valueOf(ch), x + dx, y + dy + (1 - a) * -size * 0.12F, size, a * (1 - out));
                    y += size * (ch == '、' || ch == '。' ? 0.62F : 1.02F);
                }
                x -= size * 1.5F;
            }
        } else {
            float size = h * 0.048F, y = h * 0.74F;
            for (String s : lines) {
                float fit = ink.fit(InkFont.FUDE, s, size, w * 0.8F), a = Mth.clamp(t / 0.3F, 0, 1) * (1 - out);
                glyph(ink, s, w / 2, y, fit, a);
                y += size * 1.3F;
            }
        }
        ink.flush();
        ink.plain();
        g.pose().popPose();
    }

    private static void glyph(Ink ink, String s, float x, float y, float size, float a) {
        ink.outline(Kit.alpha(0xFF0A0D14, 0.92F * a), Math.max(1F, size * 0.10F));
        ink.textCenter(InkFont.FUDE, s, x, y, size, Kit.alpha(Kit.WASHI, a));
    }
}
