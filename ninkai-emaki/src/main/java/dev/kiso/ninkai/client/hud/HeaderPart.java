package dev.kiso.ninkai.client.hud;

import static dev.kiso.ninkai.client.hud.Hud.art;
import static dev.kiso.ninkai.client.hud.Hud.data;
import static dev.kiso.ninkai.client.hud.Hud.dt;
import static dev.kiso.ninkai.client.hud.Hud.ink;
import static dev.kiso.ninkai.client.hud.Hud.now;

import dev.kiso.ninkai.client.core.CastFeedback;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMath;
import dev.kiso.ninkai.jutsu.JutsuModes;
import dev.kiso.ninkai.jutsu.School;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;

/** 左上: 15系統（秘伝を知る者には16）の列と、選択中の術。術装モード中は {@link ModePart} に席を譲る。 */
final class HeaderPart {
    private static final int N = School.values().length;
    private static final School[] SCHOOLS = School.values();
    /** 5つ目（五行）のあとを少し空ける */
    private static final float GROUP_GAP = 6F;

    // 毎tick集める値
    private static final int[] count = new int[N];
    private static final int[] index = new int[N];
    private static final float[] cooling = new float[N];
    private static float cost, coolLeft;
    private static int school;
    @Nullable private static Jutsu selected, previous;
    private static int gather;
    private static int knownCount = -1;
    /** いま並べている系統の数。秘伝は知るまで数に入れない */
    private static int row = N - 1;

    // 動き
    private static final float[] sel = new float[N];
    private static final float[] punch = new float[N];
    private static float nameAge = 9F, slide, busy;
    @Nullable private static Jutsu shown;
    private static float shakeAge = 9F;
    private static long failSeen;
    private static String coolText = "";
    private static int coolTenths = -1;
    static float show = 1F;

    private HeaderPart() {}

    static void tick() {
        School s = JutsuSelection.school();
        Jutsu before = selected;
        boolean changed = s.ordinal() != school;
        school = s.ordinal();
        selected = JutsuSelection.selected();
        previous = JutsuSelection.previous();
        if (changed || before != selected) busy = 0F;
        if (gather-- <= 0 || changed || before != selected || knownCount != data.learned.size()) {
            gather = 10;
            knownCount = data.learned.size();
            for (int i = 0; i < N; i++) {
                List<Jutsu> ring = JutsuSelection.ring(SCHOOLS[i]);
                count[i] = ring.size();
                index[i] = Math.max(0, ring.indexOf(JutsuSelection.selected(SCHOOLS[i])));
            }
            row = JutsuSelection.schools().size();
        }
        for (int i = 0; i < N; i++) {
            Jutsu j = count[i] == 0 ? null : JutsuSelection.selected(SCHOOLS[i]);
            cooling[i] = j == null ? 0F : remaining(j);
        }
        cost = selected == null ? 0F : JutsuMath.cost(Hud.player, selected);
        coolLeft = selected == null ? 0F : ticksLeft(selected) / 20F;
    }

    static float cost() {
        return cost;
    }

    @Nullable
    static Jutsu selected() {
        return selected;
    }

    static int ticksLeft(Jutsu j) {
        Long until = data.cooldownUntil.get(j.id());
        return until == null ? 0 : (int) Math.max(0, until - Hud.player.level().getGameTime());
    }

    /** クールダウンの残り 1→0 */
    static float remaining(Jutsu j) {
        int left = ticksLeft(j);
        if (left <= 0) return 0F;
        int total = Math.max(1, data.cooldownTotal.getOrDefault(j.id(), j.cooldownTicks()));
        return Motion.clamp((left - Hud.partial) / total);
    }

    static void render(GuiGraphics g) {
        boolean modeOn = Hud.status.mode != null && JutsuModes.byId(Hud.status.mode) != null;
        slide = Motion.toward(slide, modeOn ? 1F : 0F, dt * 6F);
        idle();
        float a = Hud.mode * show * (Hud.debugOpen() ? 0F : 1F);
        Hud.headerRight = Hud.headerRowBottom = Hud.headerBottom = Hud.infoRight = 0F;
        if (a <= 0.01F) return;
        float k = HudConfig.HEADER_SCALE.get().floatValue();
        float x0 = HudConfig.HEADER_X.get(), y0 = HudConfig.HEADER_Y.get();
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0);
        g.pose().scale(k, k, 1F);
        Hud.on(g);
        float room = (Hud.w - x0 - 8F) / k;
        if (slide < 1F) {
            ink.alpha(HudConfig.opacity() * a * (1F - slide));
            schools(room, x0, y0, k);
        }
        if (slide > 0F) {
            ink.alpha(HudConfig.opacity() * a * slide);
            ModePart.render(room, x0, y0, k, slide);
        }
        ink.flush();
        g.pose().popPose();
    }

    /** 何もしていない間は薄くして景色を見せる */
    private static void idle() {
        CastFeedback.Failure f = CastFeedback.failure();
        boolean active = Hud.cast.phase != CastState.Phase.NONE || coolLeft > 0F || Hud.status.mode != null || f != null && f.age() < 2000
            || Hud.player.hurtTime > 0 || Hud.mode < 1F;
        busy = active ? 0F : busy + dt;
        boolean fade = HudConfig.IDLE_FADE.get() && busy > HudConfig.IDLE_SECONDS.get();
        show = Motion.approach(show, fade ? HudConfig.IDLE_ALPHA.get().floatValue() : 1F, dt, fade ? 1.6F : 14F);
    }

    static void poke() {
        busy = 0F;
    }

    private static void schools(float room, float x0, float y0, float k) {
        CastFeedback.Failure f = CastFeedback.failure();
        if (f != null && f.at() != failSeen) {
            failSeen = f.at();
            shakeAge = 0F;
        }
        shakeAge += dt;
        float pitch = Math.min(22.5F, Math.max(15F, (room - GROUP_GAP * (row > 15 ? 2F : 1F) - 4F) / row));
        float d = pitch - 3.4F;
        float cy = 3F + 22.5F * 0.5F;
        float rowW = pitch * row + GROUP_GAP * (row > 15 ? 2F : 1F);
        boolean calm = HudConfig.calm();
        // 列の後ろの薄墨
        ink.draw(art.smudge, -14F, cy - 17F, rowW + 60F, 40F, Kit.alpha(Kit.SUMI, HudConfig.HIGH_CONTRAST.get() ? 0.75F : 0.42F));
        float open = Motion.outCubic(Hud.mode);
        for (int i = 0; i < row; i++) {
            boolean on = i == school;
            float before = sel[i];
            sel[i] = Motion.approach(sel[i], on ? 1F : 0F, dt, 16F);
            if (on && before < 0.02F) punch[i] = 0F;
            punch[i] = Math.min(9F, punch[i] + dt);
            if (i == school) continue;
            icon(i, cx(i, pitch) + (1F - open) * -(6F + i * 3F), cy, d, calm);
        }
        icon(school, cx(school, pitch) + (1F - open) * -(6F + school * 3F), cy, d, calm);
        float gapX = pitch * 5 + GROUP_GAP / 2F;
        ink.rotated(art.tick, gapX, cy, 13F, 2.4F, 90F, Kit.alpha(Kit.WASHI_DIM, 0.55F));
        if (row > 15) ink.rotated(art.tick, pitch * 15 + GROUP_GAP * 1.5F, cy, 13F, 2.4F, 90F, Kit.alpha(Kit.WASHI_DIM, 0.55F));
        Hud.headerRight = x0 + (rowW + 4F) * k;
        Hud.headerRowBottom = y0 + (cy + d * 0.5F + 11F) * k;
        info(cy + d / 2F + 12F, room, x0, y0, k);
    }

    private static float cx(int i, float pitch) {
        return pitch * (i + 0.5F) + (i >= 5 ? GROUP_GAP : 0F) + (i >= 15 ? GROUP_GAP : 0F);
    }

    private static void icon(int i, float cx, float cy, float d, boolean calm) {
        School s = SCHOOLS[i];
        boolean known = count[i] > 0;
        float e = sel[i], size = d * (1F + 0.24F * e);
        if (e > 0.02F && !calm) size *= 1F + 0.16F * (1F - Motion.outCubic(punch[i] / 0.28F)) * e;
        float ox = i == school ? Motion.shake(shakeAge, 0.32F) * 2.2F : 0F;
        if (e > 0.02F && known) {
            float p = calm ? 0.6F : 0.55F + 0.25F * Motion.pulse(now, 2.4F);
            ink.center(art.halo, cx + ox, cy, size * 1.56F, size * 1.56F, Kit.alpha(Kit.rgb(s.main), e * p));
        }
        KitDraw.schoolIcon(ink, s, cx + ox, cy, size, e, 1F, known);
        if (cooling[i] > 0F) {
            // 使えない間は面を暗くし、輪が戻っていく
            ink.center(art.disc, cx + ox, cy, size, size, Kit.alpha(0xFF0E0C12, 0.55F));
            ink.reveal(0F, 1F - cooling[i], 4).center(art.ringBrush, cx + ox, cy, size * 1.17F, size * 1.17F, Kit.alpha(Kit.rgb(s.bright), 0.9F));
        }
        float ky = cy + d / 2F + 1.2F + 1.6F * e;
        String key = HudKeys.school(s);
        float kh = 8F + 0.8F * e;
        KitDraw.key(ink, key, cx - KitDraw.keyWidth(ink, key, kh) / 2F, ky, kh, i == school, known ? 1F : 0.5F);
        // 習得数だけの点。選択中の術の位置が大きく光る
        int n = Math.min(10, count[i]);
        if (n > 0) {
            float step = Math.min(2.5F, (d + 1F) / n), sx = cx - step * (n - 1) / 2F, dy = cy + d / 2F + 8F + 1.2F * e;
            int at = Math.min(n - 1, index[i]);
            for (int q = 0; q < n; q++) {
                boolean cur = q == at;
                float r = cur ? 2.5F : 1.5F;
                ink.center(art.dot, sx + q * step, dy, r + 0.7F, r + 0.7F, Kit.alpha(0xFF0C0A10, 0.7F));
                ink.center(art.dot, sx + q * step, dy, r, r, Kit.alpha(cur ? Kit.mix(Kit.WASHI, Kit.rgb(s.bright), e) : Kit.WASHI_DIM, cur ? 1F : 0.42F));
            }
        }
    }

    // ------------------------------------------------------------ 選択中の術

    private static void info(float y, float room, float x0, float y0, float k) {
        if (shown != selected) {
            shown = selected;
            nameAge = 0F;
        }
        nameAge += dt;
        School s = SCHOOLS[school];
        int tone = Kit.schoolText(s);
        boolean hints = HudConfig.SHOW_HINTS.get();
        String schoolName = HudText.of("school.ninkai." + s.getSerializedName());
        HudText.View v = selected == null ? null : HudText.view(selected);
        String name = v == null ? HudText.of("hud.ninkai.none") : v.name;
        float size = ink.fit(InkFont.FUDE, name, 19F, Math.min(210F, room - 30F));
        boolean yomi = v != null && v.yomi != null && HudConfig.SHOW_YOMI.get();
        float nameW = ink.width(InkFont.FUDE, name, size);
        float nameX = v == null ? 1F : 18F;
        float hintW = 0F;

        // 1行目: 系統 n/m ｜ もう一度 [2] で次の術へ
        float l1 = y + 5F;
        float nameY = l1 + (yomi ? 20.5F : 16.5F);
        float barY = nameY + 12.5F;
        float right = Math.max(nameX + nameW, 100F);
        ink.slice(art.panelSoft, -15F, y - 7F, Math.min(room + 10F, right + 52F), barY - y + (hints || v == null ? 28F : 18F),
            Kit.alpha(Kit.SUMI, HudConfig.HIGH_CONTRAST.get() ? 0.88F : 0.60F));
        Hud.outline();
        float x = 1F;
        x += ink.text(InkFont.MIDASHI, schoolName, x, l1, 9F, tone) + 5F;
        if (count[school] > 0) {
            x += ink.text(InkFont.MIDASHI, HudText.num(index[school] + 1), x, l1, 8.5F, Kit.WASHI);
            x += ink.text(InkFont.MIDASHI, "/", x + 0.8F, l1, 7.5F, Kit.WASHI_DIM) + 1.6F;
            x += ink.text(InkFont.MIDASHI, HudText.num(count[school]), x, l1, 8.5F, Kit.WASHI_DIM) + 5F;
        }
        if (hints && count[school] > 1) {
            ink.rotated(art.tick, x + 0.5F, l1, 8F, 1.6F, 90F, Kit.alpha(Kit.WASHI_DIM, 0.6F));
            x += 5F;
            String pre = HudText.of("hud.ninkai.cycle.pre"), post = HudText.of("hud.ninkai.cycle.post");
            if (!pre.isEmpty()) x += ink.text(InkFont.BODY, pre, x, l1, 8F, Kit.alpha(Kit.WASHI, 0.82F)) + 2F;
            x += KitDraw.key(ink, HudKeys.school(s), x, l1, 8.6F, false, 1F) + 2F;
            x += ink.text(InkFont.BODY, post, x, l1, 8F, Kit.alpha(Kit.WASHI, 0.82F));
            hintW = x;
        }
        if (v == null) {
            ink.text(InkFont.MIDASHI, name, nameX, nameY, 10F, Kit.alpha(Kit.WASHI, 0.7F));
            String tip = HudText.of("hud.ninkai.none.tip");
            ink.text(InkFont.BODY, tip, nameX, nameY + 12F, 8F, Kit.alpha(Kit.WASHI_DIM, 0.9F));
            Hud.infoRight = x0 + (Math.max(hintW, 140F) + 6F) * k;
            Hud.headerBottom = y0 + (nameY + 20F) * k;
            return;
        }

        // 2行目: 等級印・術名（筆が走る）
        float sweep = HudConfig.calm() ? 1F : Motion.outCubic(nameAge / 0.34F);
        float ox = Motion.shake(shakeAge, 0.32F) * 1.6F;
        float stamp = HudConfig.calm() ? 1F : Motion.stamp((nameAge - 0.08F) / 0.22F);
        KitDraw.rank(ink, selected.rank(), 7.5F, nameY + 0.5F, 15.5F * stamp, Motion.clamp(nameAge / 0.12F));
        if (yomi) ink.text(InkFont.MIDASHI, v.yomi, nameX + 1.5F, nameY - 12.2F, 5.6F, Kit.alpha(Kit.WASHI, 0.72F * sweep));
        ink.outline(Kit.alpha(0xFF0C0A10, 0.8F), 0.7F);
        ink.brush(sweep, 0F).text(InkFont.FUDE, name, nameX + ox - (1F - sweep) * 5F, nameY, size, Kit.WASHI);
        ink.brush(1F, 0F);
        Hud.outline();

        // 3行目: 戻り具合の帯と消費
        float barW = Motion.clamp((right - 4F) / 150F) * 150F;
        float rem = remaining(selected);
        int main = Kit.rgb(s.main);
        KitDraw.bar(ink, 1F, barY, barW, 4.6F, 1F - rem, 0F, rem > 0F ? Kit.mix(main, Kit.rgb(s.dark), 0.35F) : Kit.mix(main, Kit.rgb(s.bright), 0.12F), false);
        float cx = barW + 6F, cyy = barY + 2.2F;
        if (rem > 0F) {
            int tenths = (int) Math.ceil(coolLeft * 10F);
            if (tenths != coolTenths) {
                coolTenths = tenths;
                coolText = tenths >= 100 ? HudText.num((tenths + 9) / 10) : tenths / 10 + "." + tenths % 10;
            }
            ink.text(InkFont.MIDASHI, coolText, cx, cyy, 8.5F, tone);
        } else {
            int c = Math.round(cost);
            if (c > 0) {
                boolean lack = data.chakra < cost && !Hud.player.isCreative();
                ink.center(art.chakra, cx + 3.6F, cyy, 7.5F, 7.5F, Kit.alpha(lack ? Kit.SHU_BRIGHT : Kit.CHAKRA, 1F));
                ink.text(InkFont.MIDASHI, HudText.num(c), cx + 9F, cyy, 8.5F, lack ? Kit.SHU_BRIGHT : Kit.WASHI);
            }
        }
        float bottom = barY + 9F;
        // 4行目: 直前の術と、一覧のキー
        if (hints) {
            float l4 = barY + 13F;
            float hx = 1F;
            if (previous != null && previous != selected && dev.kiso.ninkai.client.input.InputController.prevKeyFree()) {
                HudText.View p = HudText.view(previous);
                hx += KitDraw.binding(ink, HudKeys.PREV, "Z", hx, l4, 8.6F, false, 0.95F) + 3F;
                ink.center(Kit.school(previous.school()), hx + 3.5F, l4, 7F, 7F, Kit.schoolText(previous.school()));
                hx += 9F;
                hx += ink.text(InkFont.BODY, p.name, hx, l4, 8F, Kit.alpha(Kit.WASHI, 0.85F)) + 8F;
            }
            hx += KitDraw.binding(ink, HudKeys.LIST, "Tab", hx, l4, 8.6F, false, 0.95F) + 3F;
            hx += ink.text(InkFont.BODY, HudText.of("hud.ninkai.list"), hx, l4, 8F, Kit.alpha(Kit.WASHI, 0.85F));
            hintW = Math.max(hintW, hx);
            bottom = l4 + 7F;
        }
        Hud.infoRight = x0 + (Math.max(hintW, Math.max(right, cx + 24F)) + 6F) * k;
        Hud.headerBottom = y0 + bottom * k;
    }
}
