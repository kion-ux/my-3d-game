package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import dev.kiso.ninkai.client.core.CastFeedback;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.Sprite;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 画面中央上の大きな筆文字: 発動した術の名と、里に入った時の題字。 */
final class TitlePart {
    // 術名
    @Nullable private static Jutsu jutsu;
    private static String name = "";
    @Nullable private static String user, yomi;
    private static float age = 99F, hold;
    private static long seen;
    @Nullable private static Jutsu lastShown;
    private static float sinceShown = 99F;

    // 題字
    @Nullable private static NinkaiHud.Area area;
    private static String areaName = "", areaSub = "";
    private static float areaAge;

    private static final Ink.GlyphMotion WRITE = (i, n, g) -> {
        float t = Motion.clamp((age - i * stepOf(n)) / 0.16F), e = Motion.outCubic(t);
        g.reveal = HudConfig.calm() ? 1F : e;
        g.alpha = Motion.clamp(t * 3F);
        g.scale = HudConfig.calm() ? 1F : 1.38F - 0.38F * e;
        g.rot = HudConfig.calm() ? 0F : (1F - e) * -7F;
        g.dx = (1F - e) * 6F;
    };
    private static final Ink.GlyphMotion AREA_WRITE = (i, n, g) -> {
        float t = Motion.clamp((areaAge - 0.25F - i * 0.22F) / 0.42F), e = Motion.smooth(t);
        g.reveal = HudConfig.calm() ? 1F : e;
        g.alpha = Motion.clamp(t * 4F);
        g.scale = 1.10F - 0.10F * Motion.outCubic(t);
    };

    private TitlePart() {}

    private static float stepOf(int n) {
        return Math.min(0.055F, 0.30F / Math.max(1, n));
    }

    static void call(Jutsu j, String text, @Nullable Component by) {
        // 連射する小技で画面を埋めない: 同じ下位の術は、間が空いた時だけ名を出す
        boolean small = j.rank().ordinal() <= JutsuRank.D.ordinal();
        if (by == null && small && j == lastShown && sinceShown < 5F && text.equals(name)) {
            sinceShown = 0F;
            return;
        }
        jutsu = lastShown = j;
        name = text;
        user = by == null ? null : by.getString();
        HudText.View v = HudText.view(j);
        yomi = text.equals(v.name) ? v.yomi : null;
        age = sinceShown = 0F;
        hold = small ? 0.85F : j.rank().ordinal() >= JutsuRank.A.ordinal() ? 1.75F : 1.2F;
    }

    static void render(GuiGraphics g) {
        CastFeedback.LastCast c = CastFeedback.lastCast();
        sinceShown += dt;
        if (c != null && c.at() != seen) {
            seen = c.at();
            if (c.age() < 1000 && HudConfig.CALLOUT.get() && !Daiji.covers(c.jutsu())) call(c.jutsu(), c.title().getString(), null);
        }
        Hud.on(g);
        if (jutsu != null) {
            age += dt;
            if (age > hold + 0.35F) jutsu = null;
            else callout();
        }
        if (area == null && !NinkaiHud.AREAS.isEmpty() && jutsu == null) {
            area = NinkaiHud.AREAS.peek();
            areaName = area.name().getString();
            areaSub = area.subtitle() == null ? "" : area.subtitle().getString();
            areaAge = 0F;
            UiSounds.AREA.play();
        }
        if (area != null) {
            areaAge += dt;
            if (areaAge > 5.4F) {
                area = null;
                NinkaiHud.AREAS.poll();
            } else {
                area();
            }
        }
        ink.flush();
    }

    /** 術名は画面右端に縦書きで出す。術そのもの（画面の中央）と手元を隠さない */
    private static void callout() {
        School s = jutsu.school();
        JutsuRank r = jutsu.rank();
        float k = HudConfig.CALLOUT_SCALE.get().floatValue() * Math.min(1F, Hud.w / 440F + 0.15F);
        float want = (switch (r) {
            case E, D -> 24F;
            case C -> 27F;
            case B -> 30F;
            case A -> 33F;
            case S -> 37F;
        }) * k;
        boolean grand = r.ordinal() >= JutsuRank.A.ordinal(), calm = HudConfig.calm();
        int[] cs = name.codePoints().toArray();
        int n = Math.max(1, cs.length);
        float size = Math.min(want, Hud.h * 0.60F / (n * STEP + 1.6F)), len = n * size * STEP;
        float cx = Hud.w - size * 1.55F - Hud.w * 0.012F, top = Math.max(Hud.h * 0.075F + size * 1.25F, Hud.h * 0.42F - len / 2F), mid = top + len / 2F;
        float out = Motion.span(age, hold, hold + 0.35F), a = (1F - out) * HudConfig.opacity();
        float in = Motion.outCubic(age / 0.22F);
        int main = Kit.rgb(s.main), dark = Kit.mix(Kit.SUMI, Kit.rgb(s.dark), 0.45F);
        float drift = calm ? 0F : age * 1.6F;
        ink.alpha(a);
        float sl = len * 1.16F + size * 2.5F;
        // 上から下へ一息に刷く。墨のしぶき → 系統の色を帯びた太い筆 → 傍らの細い線
        if (grand) ink.reveal(0F, calm ? 1F : in, 40).rotated(art.splashWide, cx - size * 0.04F, mid + drift, sl * (0.86F + 0.14F * in), size * 2.25F, 90F, Kit.alpha(dark, 0.86F));
        ink.reveal(0F, calm ? 1F : in, 26).rotated(art.fat, cx - size * 0.04F, mid + drift * 0.5F, sl * 0.90F, size * (grand ? 1.50F : 1.36F), 90F, Kit.alpha(dark, grand ? 0.80F : 0.86F));
        ink.reveal(0F, calm ? 1F : Motion.outCubic((age - 0.08F) / 0.3F), 20).rotated(art.line, cx - size * 0.66F, mid + size * 0.2F, len + size * 1.2F, size * 0.17F, 90F, Kit.alpha(main, 0.95F));
        if (grand && !calm) {
            float q = Motion.outCubic((age - 0.05F) / 0.55F);
            for (int i = 0; i < 9; i++) {
                float ang = i * 2.39996F + r.ordinal(), dist = (0.35F + 0.65F * ((i * 7) % 9) / 9F) * q;
                float fx = cx + (float) Math.cos(ang) * size * 1.25F * dist, fy = mid + (float) Math.sin(ang) * (len * 0.55F + size) * dist;
                ink.center(art.blot, fx, fy, size * (0.13F + 0.012F * i), size * (0.13F + 0.012F * i), Kit.alpha(i % 3 == 0 ? main : dark, 0.9F * (1F - q * 0.35F)));
            }
        }
        // 系統の印を頭に
        float is = size * 0.80F, iy = top - is * 0.72F;
        float st = calm ? 1F : Motion.stamp((age - 0.10F) / 0.2F);
        if (age > 0.08F || calm) {
            ink.center(Kit.frame(s), cx, iy, is * 1.35F * st, is * 1.35F * st, main);
            ink.center(art.disc, cx, iy, is * 0.96F * st, is * 0.96F * st, Kit.alpha(Kit.mix(0xFF16141A, Kit.rgb(s.dark), 0.5F), 1F));
            ink.center(Kit.school(s), cx, iy, is * 0.66F * st, is * 0.66F * st, Kit.mix(main, Kit.rgb(s.bright), 0.3F));
        }
        ink.outline(Kit.alpha(0xFF0C0A10, 0.9F), Math.max(0.7F, size * 0.045F));
        column(InkFont.FUDE, cs, cx, top, size, STEP, Kit.WASHI, WRITE);
        // 読みは右脇に小さく（縦書きのふりがな）
        float sub = Math.max(5.6F, size * 0.20F), sa = Motion.span(age, 0.2F, 0.4F);
        ink.outline(Kit.alpha(0xFF0C0A10, 0.8F), 0.6F);
        if (yomi != null && user == null) {
            int[] ys = yomi.codePoints().toArray();
            float ystep = Math.min(1.12F, len / (Math.max(1, ys.length) * sub));
            column(InkFont.MIDASHI, ys, cx + size * 0.70F, mid - ys.length * sub * ystep / 2F, sub, ystep, Kit.alpha(Kit.WASHI, 0.88F * sa), STILL);
        }
        if (user != null) ink.textRight(InkFont.MIDASHI, user, Math.min(Hud.w - 5F, cx + ink.width(InkFont.MIDASHI, user, sub * 1.2F) / 2F), top + len + size * 1.05F, sub * 1.2F, Kit.alpha(Kit.SHU_BRIGHT, sa));
        ink.flush();
        if (age > 0.2F) KitDraw.rank(ink, r, cx, top + len + size * 0.34F, size * 0.62F * (calm ? 1F : Motion.stamp((age - 0.24F) / 0.2F)), Motion.span(age, 0.24F, 0.3F));
        ink.flush();
        ink.plain();
    }

    /** 縦書きの字送り */
    private static final float STEP = 1.05F;
    private static final Ink.GlyphMotion STILL = (i, n, g) -> {};

    /** 一文字ずつ上から下へ。伸ばし棒などは寝かせる */
    private static void column(InkFont f, int[] chars, float cx, float top, float size, float step, int argb, Ink.GlyphMotion motion) {
        int n = chars.length;
        for (int i = 0; i < n; i++) {
            int at = i;
            String c = Character.toString(chars[i]);
            boolean lie = "ー〜～―…（）()".contains(c);
            ink.glyphs(f, c, cx - ink.width(f, c, size) / 2F, top + size * step * (i + 0.5F), size, argb, (j, m, g) -> {
                motion.apply(at, n, g);
                if (lie) g.rot += 90F;
            });
        }
    }

    private static void area() {
        float in = Motion.outCubic(areaAge / 0.7F), out = Motion.span(areaAge, 4.4F, 5.4F), a = (1F - Motion.smooth(out)) * HudConfig.opacity();
        float size = ink.fit(InkFont.FUDE, areaName, Math.min(54F, Hud.h * 0.17F) * HudConfig.CALLOUT_SCALE.get().floatValue(), Hud.w * 0.6F);
        float w = ink.width(InkFont.FUDE, areaName, size), cx = Hud.w / 2F, cy = Math.max(Hud.h * 0.31F, Math.max(Hud.headerRowBottom, Hud.bossBottom) + size * 0.95F);
        int c = area.argb();
        ink.alpha(a);
        ink.reveal(0F, in, 40).center(art.panelSoft, cx, cy + size * 0.12F, w + size * 4.6F, size * 2.7F, Kit.alpha(Kit.SUMI, 0.60F));
        Sprite crest = area.crest() == null ? art.enso : Kit.sprite("crest_" + area.crest());
        // 後ろに大きく紋、手前に題字
        float cs = size * 2.35F, turn = HudConfig.calm() ? 0F : (1F - in) * -14F;
        ink.reveal(0F, in, 30).rotated(crest, cx, cy, cs, cs, turn, Kit.alpha(Kit.mix(c, 0xFF000000, 0.12F), 0.78F));
        float line = Motion.outCubic((areaAge - 0.5F) / 0.8F);
        KitDraw.divider(ink, cx, cy + size * 0.74F, w + size * 2.2F, Kit.alpha(Kit.WASHI, 0.9F), line);
        ink.outline(Kit.alpha(0xFF0C0A10, 0.92F), Math.max(0.9F, size * 0.04F));
        ink.glyphs(InkFont.FUDE, areaName, cx - w / 2F, cy, size, Kit.WASHI, AREA_WRITE);
        if (!areaSub.isEmpty()) {
            float ss = ink.fit(InkFont.MIDASHI, areaSub, Math.max(9F, size * 0.2F), Hud.w * 0.7F);
            ink.outline(Kit.alpha(0xFF0C0A10, 0.85F), 0.6F);
            ink.textCenter(InkFont.MIDASHI, areaSub, cx, cy + size * 1.0F, ss, Kit.alpha(Kit.WASHI, Motion.span(areaAge, 0.9F, 1.5F)));
        }
        ink.flush();
        ink.plain();
    }
}
