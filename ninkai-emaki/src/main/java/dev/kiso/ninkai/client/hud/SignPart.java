package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.cast;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;
import static dev.kiso.ninkai.client.hud.Hud.now;

import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.input.ManualWeave;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

/** 印の帯（結ぶたびに朱印が捺される）と、手動結印のキー図・候補。 */
final class SignPart {
    private static final HandSign[] SIGNS = HandSign.values();
    private static final float[] stamped = new float[32];
    private static final boolean[] next = new boolean[SIGNS.length];
    private static final String[] keys = new String[SIGNS.length];
    private static final float[] pressed = new float[SIGNS.length];
    private static List<HandSign> shown = List.of();
    private static List<HandSign> entered = List.of();
    private static int lit, enteredCount;
    private static float vis, wait = 9F, manual, wrongAge = 9F;
    private static boolean broken, wasManual, wasWrong;
    private static School school = School.KATON;
    private static List<Jutsu> candidates = List.of();
    private static Jutsu match;

    private SignPart() {}

    /** 手動結印の表示の濃さ。左上の詳細はこの間だけ引っ込む */
    static float manual() {
        return manual;
    }

    static void tick() {
        boolean on = ManualWeave.active();
        if (on && !wasManual) {
            for (int i = 0; i < SIGNS.length; i++) keys[i] = i == 12 ? "" : ManualWeave.keyLabel(SIGNS[i]).getString();
            java.util.Arrays.fill(pressed, 9F);
            enteredCount = 0;
        }
        wasManual = on;
        if (!on) return;
        entered = ManualWeave.entered();
        candidates = ManualWeave.candidates();
        match = ManualWeave.match();
        java.util.Arrays.fill(next, false);
        for (Jutsu j : candidates) if (j.signs().size() > entered.size()) next[j.signs().get(entered.size()).ordinal()] = true;
        if (entered.size() < enteredCount) enteredCount = 0;
        for (; enteredCount < entered.size(); enteredCount++) pressed[entered.get(enteredCount).ordinal()] = 0F;
        boolean wrong = ManualWeave.wrong();
        if (wrong && !wasWrong) wrongAge = 0F;
        wasWrong = wrong;
    }

    static void render(GuiGraphics g) {
        boolean on = ManualWeave.active() && Hud.status.ninjaMode;
        manual = Motion.toward(manual, on ? 1F : 0F, dt * 8F);
        wrongAge += dt;
        boolean signs = cast.phase == CastState.Phase.SIGNS && !cast.signs.isEmpty() || on && !entered.isEmpty();
        if (signs) {
            List<HandSign> now = on ? entered : cast.signs;
            int l = on ? entered.size() : cast.signIndex() + 1;
            if (vis <= 0F || l < lit || shown != now && !(on && now.size() >= shown.size())) lit = 0;
            shown = now;
            broken = on && ManualWeave.wrong();
            for (; lit < Math.min(l, stamped.length); lit++) stamped[lit] = 0F;
            Jutsu j = on ? match : cast.jutsu;
            if (j != null) school = j.school();
            wait = 0F;
        } else {
            wait += dt;
            if (wait < dt * 1.5F && vis > 0F && !on) broken = lit < shown.size() || broken;
        }
        // 結び終えたら少しだけ残してから消す
        vis = Motion.toward(vis, signs || wait < 0.18F ? 1F : 0F, dt * (signs ? 12F : 4F));
        if (vis <= 0F && manual <= 0F) return;
        Hud.on(g);
        float k = HudConfig.CENTER_SCALE.get().floatValue();
        if (vis > 0F && !shown.isEmpty()) ribbon(k, on);
        if (manual > 0F) overlay(k);
        ink.flush();
    }

    private static void ribbon(float k, boolean typing) {
        int n = Math.min(shown.size(), stamped.length);
        float room = Hud.w - 24F;
        float pitch = Math.min(19F * k, room / Math.max(1, n)), d = pitch * 0.92F;
        // 腕の組み替えを隠さないよう、ホットバーのすぐ上まで下げる（低い画面では中央の下）
        float cx = Hud.w / 2F + (broken ? Motion.shake(typing ? wrongAge : wait, 0.35F) * 4F : 0F), mid = Hud.h / 2F + Hud.below + d * 0.55F, cy = Math.max(mid, Hud.h - 68F - d * 0.5F);
        float w = pitch * n;
        float a = vis * HudConfig.opacity();
        ink.alpha(a);
        // 帯は巻物のように中央から開く
        float open = Motion.outCubic(vis);
        ink.draw(art.smudge, cx - (w * 0.62F + 16F) * open, cy - d * 0.95F, (w * 1.24F + 32F) * open, d * 1.9F, Kit.alpha(Kit.SUMI, 0.62F));
        int col = broken ? 0xFF6A6470 : Kit.SHU;
        for (int i = 0; i < n; i++) {
            float x = cx - w / 2F + pitch * (i + 0.5F);
            if (i < n - 1) ink.center(art.tick, x + pitch / 2F, cy, pitch * 0.22F, 1.2F, Kit.alpha(Kit.WASHI_DIM, i < lit - 1 ? 0.8F : 0.35F));
            if (i >= lit) {
                ink.center(art.ringThin, x, cy, d * 0.86F, d * 0.86F, Kit.alpha(Kit.WASHI_DIM, 0.55F));
                ink.textCenter(InkFont.FUDE, shown.get(i).kanji, x, cy, d * 0.52F, Kit.alpha(Kit.WASHI, 0.50F));
                continue;
            }
            stamped[i] += dt;
            float t = stamped[i];
            float s = HudConfig.calm() ? 1F : Motion.stamp(t / 0.16F);
            boolean cur = i == lit - 1 && !broken;
            if (t < 0.4F && !HudConfig.calm()) {
                float q = Motion.outCubic((t - 0.05F) / 0.35F);
                ink.center(art.splash2, x, cy, d * (0.9F + 1.3F * q), d * (0.9F + 1.3F * q), Kit.alpha(Kit.mix(Kit.SHU, Kit.rgb(school.main), 0.45F), (1F - q) * 0.85F));
            }
            if (cur) ink.center(art.glow, x, cy, d * 1.9F, d * 1.9F, Kit.alpha(Kit.SHU_BRIGHT, 0.45F));
            ink.center(art.sealRound, x, cy, d * 1.02F * s, d * 1.02F * s, Kit.alpha(cur ? Kit.mix(col, Kit.SHU_BRIGHT, 0.25F) : col, Math.min(1F, t / 0.05F)));
            ink.textCenter(InkFont.FUDE, shown.get(i).kanji, x, cy, d * 0.66F * s, Kit.alpha(Kit.WASHI, Math.min(1F, t / 0.05F)));
        }
        if (cy < mid + d) Hud.below += (d + 9F) * open;
        ink.flush();
    }

    // ------------------------------------------------------------ 手動結印

    private static void overlay(float k) {
        ink.alpha(manual * HudConfig.opacity());
        float cx = Hud.w / 2F, cy = Hud.h / 2F;
        // 狭い画面では中央を空けたまま縮める
        k *= Math.min(1F, (cx - 8F) / (142F * k));
        float cell = 22F * k, gap = 1.5F * k, in = (1F - Motion.outCubic(manual)) * 14F;
        float mapW = cell * 4F + gap * 3F + 10F * k, right = cx - 32F * k - in;
        float x0 = right - mapW, y0 = cy - (cell * 3F + gap * 2F) / 2F - 6F * k;
        ink.slice(art.panelSoft, x0 - 13F * k, y0 - 13F * k, mapW + 26F * k, cell * 4F + 22F * k, Kit.alpha(Kit.SUMI, 0.66F));
        for (int i = 0; i < 12; i++) {
            int row = i / 4;
            key(i, x0 + (i % 4) * (cell + gap) + row * 5F * k, y0 + row * (cell + gap), cell, cell, k);
        }
        key(12, x0 + 16F * k, y0 + 3F * (cell + gap), cell * 3F + gap * 2F, cell * 0.78F, k);

        list(cx + 32F * k + in, y0, k, cell);
    }

    private static void key(int i, float x, float y, float w, float h, float k) {
        pressed[i] += dt;
        float t = pressed[i], push = t < 0.16F ? (1F - t / 0.16F) : 0F;
        boolean can = next[i] && !ManualWeave.wrong();
        y += push * 1.2F;
        int paper = can ? Kit.WASHI : Kit.mix(Kit.SUMI, Kit.SUMI_LIGHT, 0.75F);
        ink.slice(art.key, x, y, w, h, Kit.alpha(paper, can ? 0.98F : 0.80F), k * 1.1F);
        if (can) {
            float p = HudConfig.calm() ? 0.5F : Motion.pulse(now, 1.6F);
            ink.center(art.glow, x + w / 2F, y + h / 2F, w * 1.5F, h * 1.7F, Kit.alpha(Kit.KIN_BRIGHT, 0.10F + 0.10F * p));
        }
        if (push > 0F) ink.slice(art.key, x, y, w, h, Kit.alpha(Kit.SHU, push), k * 1.1F);
        int c = push > 0.3F ? Kit.WASHI : can ? Kit.SUMI : Kit.alpha(Kit.WASHI, 0.42F);
        boolean space = i == 12;
        ink.textCenter(InkFont.FUDE, SIGNS[i].kanji, x + w / 2F + (space ? 0F : 1.6F * k), y + h * (space ? 0.46F : 0.54F), (space ? 11.5F : 13.5F) * k, c);
        String label = keys[i];
        if (label != null && !label.isEmpty()) ink.text(InkFont.MIDASHI, label, x + 2.8F * k, y + 5.2F * k, 6.6F * k, push > 0.3F ? Kit.WASHI : can ? Kit.SHU : Kit.alpha(Kit.WASHI, 0.45F));
        if (space) {
            // 空白キーの記号
            float mx = x + w - 11F * k, my = y + h * 0.5F;
            ink.fill(mx - 4F * k, my + 1.4F * k, 8F * k, 0.9F * k, Kit.alpha(c, 0.8F));
            ink.fill(mx - 4F * k, my - 0.8F * k, 0.9F * k, 2.4F * k, Kit.alpha(c, 0.8F));
            ink.fill(mx + 3.1F * k, my - 0.8F * k, 0.9F * k, 2.4F * k, Kit.alpha(c, 0.8F));
        }
    }

    /** 右側: いまの列から続く術。次に結ぶ印から並べる */
    private static void list(float x, float y0, float k, float cell) {
        float w = Math.min(138F * k, Hud.w - x - 8F), rowH = 14.5F * k, y = y0 + 6F * k;
        int max = 5, n = Math.min(max, candidates.size());
        boolean wrong = ManualWeave.wrong();
        ink.slice(art.panelSoft, x - 13F * k, y0 - 13F * k, w + 26F * k, cell * 4F + 22F * k, Kit.alpha(Kit.SUMI, 0.66F));
        Hud.outline();
        if (wrong) {
            float s = Motion.shake(wrongAge, 0.3F) * 3F;
            ink.center(art.cross, x + 6F * k + s, y + 1F, 9F * k, 9F * k, Kit.SHU_BRIGHT);
            String t = HudText.of("fail.ninkai.no_match");
            ink.text(InkFont.MIDASHI, t, x + 14F * k + s, y + 1F, ink.fit(InkFont.MIDASHI, t, 8.5F * k, w - 14F * k), Kit.SHU_BRIGHT);
            String r = HudText.of("hud.ninkai.weave.retry");
            ink.text(InkFont.MIDASHI, r, x, y + 14F * k, ink.fit(InkFont.MIDASHI, r, 7.5F * k, w), Kit.alpha(Kit.WASHI, 0.8F));
            return;
        }
        int size = entered.size();
        for (int i = 0; i < n; i++) {
            Jutsu j = candidates.get(i);
            boolean ready = j.signs().size() == size;
            float ry = y + i * rowH;
            if (ready) {
                ink.draw(art.fat, x - 9F * k, ry - rowH * 0.62F, w + 16F * k, rowH * 1.24F, Kit.alpha(Kit.SHU, 0.92F));
            }
            KitDraw.rank(ink, j.rank(), x + 4.5F * k, ry, 10.5F * k, 1F);
            String name = HudText.view(j).name;
            int rest = Math.min(6, j.signs().size() - size);
            float restW = ready ? 0F : rest * 8.6F * k + 2F, room = w - 13F * k - restW - 3F * k;
            float fs = ink.fit(InkFont.MIDASHI, name, 9.2F * k, room);
            ink.text(InkFont.MIDASHI, name, x + 12F * k, ry, fs, ready ? Kit.WASHI : Kit.schoolText(j.school()));
            for (int q = 0; q < rest; q++) {
                HandSign s = j.signs().get(size + q);
                float sx = x + w - restW + 4.3F * k + q * 8.6F * k;
                if (q == 0) ink.center(art.sealRound, sx, ry, 9.6F * k, 9.6F * k, Kit.SHU);
                ink.textCenter(InkFont.FUDE, s.kanji, sx, ry, 7F * k, Kit.alpha(Kit.WASHI, q == 0 ? 1F : 0.6F));
            }
        }
        float ly = y0 + cell * 4F - 6F * k;
        if (candidates.size() > max) {
            String more = HudText.format("hud.ninkai.weave.more", candidates.size() - max);
            ink.text(InkFont.MIDASHI, more, x, y + max * rowH - 1.5F * k, 7.2F * k, Kit.alpha(Kit.WASHI_DIM, 0.9F));
        }
        float hx = x;
        hx += KitDraw.binding(ink, HudKeys.WEAVE, "G", hx, ly, 8.6F * k, match != null, 1F) + 3F * k;
        String t = HudText.of(match != null ? "hud.ninkai.weave.release" : size == 0 ? "hud.ninkai.weave.start" : "hud.ninkai.weave.next");
        ink.text(InkFont.MIDASHI, t, hx, ly, ink.fit(InkFont.MIDASHI, t, 8F * k, x + w - hx), match != null ? Kit.KIN_BRIGHT : Kit.alpha(Kit.WASHI, 0.85F));
    }

    /** 結印中かどうか（知らせの類を控える） */
    static boolean busy() {
        return manual > 0F || cast.phase == CastState.Phase.SIGNS && Util.getMillis() > 0;
    }
}
