package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;

import dev.kiso.ninkai.client.core.CastFeedback;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.jutsu.Jutsu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** 右から滑り込む和紙の札。3枚まで重ね、残りは順番を待つ。 */
final class NoticePart {
    private static final class Card {
        NinkaiHud.NoticeCard c;
        String title, detail;
        float age, y = Float.NaN;
        boolean stamped;
    }

    private static final List<Card> CARDS = new ArrayList<>();
    private static float gap;

    private NoticePart() {}

    static void tick() {
        CastFeedback.Notice n;
        while (NinkaiHud.NOTICES.size() < 20 && (n = CastFeedback.pollNotice()) != null) {
            NinkaiHud.Seal seal = switch (n.kind()) {
                case LEVEL_UP -> NinkaiHud.Seal.LEVEL;
                case TITLE -> NinkaiHud.Seal.TITLE;
                case LEARNED -> NinkaiHud.Seal.LEARNED;
                case MASTERY -> NinkaiHud.Seal.MASTERY;
                case FIRST_USE -> NinkaiHud.Seal.FIRST;
                case REPUTATION -> NinkaiHud.Seal.FAME;
            };
            boolean grand = seal == NinkaiHud.Seal.LEVEL || seal == NinkaiHud.Seal.TITLE;
            NinkaiHud.NOTICES.add(new NinkaiHud.NoticeCard(seal, n.title(), n.detail(), n.jutsu(), grand));
        }
        if (!HudConfig.NOTICES.get()) NinkaiHud.NOTICES.clear();
    }

    static void render(GuiGraphics g) {
        gap -= dt;
        if (CARDS.size() < 3 && gap <= 0F && !NinkaiHud.NOTICES.isEmpty() && SignPart.manual() <= 0F) {
            Card c = new Card();
            c.c = NinkaiHud.NOTICES.poll();
            c.title = c.c.title().getString();
            c.detail = c.c.detail().getString();
            CARDS.add(c);
            gap = 0.35F;
            (c.c.grand() ? UiSounds.LEVEL_UP : UiSounds.NOTICE).play();
        }
        if (CARDS.isEmpty()) return;
        Hud.on(g);
        float hold = NinkaiHud.NOTICES.isEmpty() ? 4.6F : 2.6F;
        float y = Hud.h * 0.52F;
        for (int i = 0; i < CARDS.size(); i++) {
            Card c = CARDS.get(i);
            c.age += dt;
            if (Float.isNaN(c.y)) c.y = y;
            c.y = Motion.approach(c.y, y, dt, 12F);
            y += card(c, hold) + 3F;
            if (c.age > hold + 0.35F) CARDS.remove(i--);
        }
        ink.flush();
    }

    private static float card(Card c, float hold) {
        boolean grand = c.c.grand();
        Jutsu j = c.c.jutsu();
        float h = grand ? 34F : 28F, ts = grand ? 10F : 8.5F, max = Math.min(190F, Hud.w * 0.46F);
        InkFont df = grand || j != null ? InkFont.FUDE : InkFont.MIDASHI;
        float ds = df == InkFont.FUDE ? (grand ? 15F : 12.5F) : 10F;
        float left = h + 3F, right = j != null ? 24F : 13F;
        ts = ink.fit(InkFont.MIDASHI, c.title, ts, max - left - right);
        ds = ink.fit(df, c.detail, ds, max - left - right);
        float w = Math.max(104F, left + right + Math.max(ink.width(InkFont.MIDASHI, c.title, ts), ink.width(df, c.detail, ds)));
        float in = Motion.outCubic(c.age / 0.35F), out = Motion.inCubic(Motion.span(c.age, hold, hold + 0.35F));
        float x = Hud.w - w + 6F + (HudConfig.calm() ? 0F : (1F - in + out) * (w + 10F)), y = c.y;
        ink.alpha(HudConfig.opacity() * Math.min(in, 1F - out));
        ink.slice(art.panelSoft, x - 8F, y - 5F, w + 16F, h + 12F, Kit.alpha(0xFF0C0A10, 0.42F));
        ink.slice(art.slip, x, y, w, h, 0xFFFFFFFF);
        float t = (c.age - 0.28F) / 0.2F;
        if (t > 0F && !c.stamped) {
            c.stamped = true;
            UiSounds.STAMP.play();
        }
        float s = HudConfig.calm() ? 1F : Motion.stamp(t), sx = x + h * 0.56F, sy = y + h * 0.5F, sd = h * 0.74F * s;
        if (t > 0F || HudConfig.calm()) {
            ink.center(art.seal, sx, sy, sd, sd, Kit.alpha(c.c.seal().argb, Motion.clamp(t * 3F)));
            ink.textCenter(InkFont.FUDE, c.c.seal().kanji, sx, sy, sd * 0.70F, Kit.alpha(Kit.WASHI, Motion.clamp(t * 3F)));
        }
        ink.text(InkFont.MIDASHI, c.title, x + left, y + h * 0.29F, ts, Kit.mix(c.c.seal().argb, Kit.SUMI, 0.35F));
        ink.brush(HudConfig.calm() ? 1F : Motion.outCubic((c.age - 0.2F) / 0.4F), 0F);
        ink.text(df, c.detail, x + left, y + h * 0.66F, ds, 0xFF221C20);
        ink.brush(1F, 0F);
        if (j != null) KitDraw.jutsuIcon(ink, HudText.view(j).icon, j.school(), x + w - 14F, y + h * 0.5F, 17F, 1F);
        ink.flush();
        return h;
    }
}
