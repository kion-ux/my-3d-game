package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.client.input.ManualWeave;
import dev.kiso.ninkai.client.input.NinjaKeys;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * 忍術絵巻（Tab）。2本の軸の間に広がる1枚の絵巻で、系統を替えると紙が横へ送られる。
 * 左に術の一覧、右に選んだ術の詳しい札。習得済みは色つきで先に、未習得は薄墨の影で並ぶ。
 */
final class JutsuScrollScreen extends NkScreen {
    /** 本紙の上での墨の色 */
    static final int INK = 0xFF26222A, INK_DIM = 0xFF6B6055, INK_FAINT = 0xFF83766A;

    private School school;
    /** いま見えている紙の位置（系統の番号）。{@link #school} を追いかける */
    private float at;
    private final Map<School, Jutsu> focus = new EnumMap<>(School.class);
    private final Map<School, List<Jutsu>> lists = new EnumMap<>(School.class);
    private int listTick = -1;

    private float stamped = 9F;
    @Nullable private JutsuSheet sheet;
    private final Mannequin doll = new Mannequin();
    private float sheetAge, turn;
    private float listScroll, listTarget;

    /** 探す言葉。null なら探していない */
    @Nullable private String query;
    /** 0=すべて 1=習得済み 2=未習得 */
    private int filter;
    /** 押している札と、押した所。離すまでに動かせば並べ替え、動かさなければ選ぶ */
    @Nullable private Jutsu grab;
    private float grabX, grabY;
    private boolean dragging;

    // 一覧の置き方（描くたびに決まる）
    private int columns = 1;
    private float listX, listW, listTop, listH;

    JutsuScrollScreen() {
        this(JutsuSelection.school());
    }

    JutsuScrollScreen(School first) {
        super(Component.translatable("gui.ninkai.scroll"), NinjaKeys.LIST);
        school = first;
        at = first.ordinal();
        Jutsu now = JutsuSelection.selected(first);
        if (now != null) focus.put(first, now);
    }

    // ------------------------------------------------------------ 中身

    private static NinjaData data() {
        return NinjaData.of(Minecraft.getInstance().player);
    }

    /** 見せてよい系統。秘伝は末尾なので、添字はいつも {@link School} の順のまま */
    private static School[] schools() {
        return JutsuSelection.schools().toArray(School[]::new);
    }

    /** 習得済みを先に、それぞれ利用者の並び順のまま */
    private List<Jutsu> list(School s) {
        int now = minecraft.player == null ? 0 : minecraft.player.tickCount;
        if (now != listTick) {
            listTick = now;
            lists.clear();
        }
        return lists.computeIfAbsent(s, k -> {
            NinjaData d = data();
            List<Jutsu> out = new ArrayList<>();
            List<Jutsu> rest = new ArrayList<>();
            boolean find = k == school && query != null && !query.isBlank();
            // 探している間は、すべての系統から集める
            for (School from : find ? schools() : new School[] {k}) {
                for (Jutsu j : JutsuSelection.all(from)) {
                    boolean knows = d.knows(j.id());
                    if (k == school && (filter == 1 && !knows || filter == 2 && knows) || find && !Finder.match(j, query)) continue;
                    (knows ? out : rest).add(j);
                }
            }
            out.addAll(rest);
            return out;
        });
    }

    @Nullable
    private Jutsu focused(School s) {
        List<Jutsu> l = list(s);
        Jutsu j = focus.get(s);
        if (j != null && l.contains(j)) return j;
        return l.isEmpty() ? null : l.get(0);
    }

    private boolean searching() {
        return query != null || filter != 0;
    }

    private void refresh() {
        listTick = -1;
        listScroll = listTarget = 0F;
    }

    private void search(@Nullable String q) {
        Jutsu j = focused(school);
        query = q;
        refresh();
        if (q == null && j != null && j.school() != school) { // 見つけた術の巻へ移る
            focus.put(j.school(), j);
            school = j.school();
        }
    }

    private void show(School s) {
        if (s == school) return;
        school = s;
        query = null;
        filter = 0;
        refresh();
        UiSounds.TAB.play();
    }

    private void focus(Jutsu j) {
        if (focused(school) == j) return;
        focus.put(school, j);
        reveal(list(school).indexOf(j));
    }

    /** 押した時: 札をめくり、習得済みならそのまま唱える術にする */
    private void choose(Jutsu j) {
        focus(j);
        if (!data().knows(j.id())) {
            UiSounds.CLICK.play();
            return;
        }
        if (JutsuSelection.hidden(j)) JutsuSelection.setHidden(j, false);
        if (!equipped(j)) {
            JutsuSelection.select(j);
            stamped = 0F;
            UiSounds.STAMP.play();
        } else {
            UiSounds.CLICK.play();
        }
    }

    private static boolean equipped(Jutsu j) {
        return JutsuSelection.school() == j.school() && JutsuSelection.selected() == j;
    }

    // ------------------------------------------------------------ 描く

    @Override
    protected void paint(Ink ink) {
        stamped += dt;
        turn = at;
        at = Motion.approach(at, school.ordinal(), dt, 11F);
        turn = at - turn;

        float o = open();
        float top = 39F, foot = 17F;
        float sw = Math.min(vw - 12F, 900F), sh = Math.min(vh - top - foot, 460F);
        float sx = (vw - sw) / 2F, sy = top + (vh - top - foot - sh) / 2F;
        float rw = vw < 400F ? 17F : Math.min(30F, sh * 0.125F);
        float half = rw * 0.9F + (sw / 2F - rw * 0.9F) * o;
        float left = vw / 2F - half, right = vw / 2F + half;
        float silk = Math.max(8F, sh * 0.052F);

        clip(ink, left + rw / 2F, sy - 2F, right - left - rw, sh + 8F);
        paper(ink, sx, sy, sw, sh, silk);
        float ix = sx + rw + 6F, iw = sw - rw * 2F - 12F, iy = sy + silk + 3F, ih = sh - silk * 2F - 6F;
        for (School s : schools()) {
            float off = (s.ordinal() - at) * sw;
            if (Math.abs(off) >= sw) continue;
            contents(ink, s, ix + off, iy, iw, ih);
        }
        unclip(ink);

        float spin = at * sw + half;
        roller(ink, left, sy, rw, sh, spin, false);
        roller(ink, right - rw, sy, rw, sh, spin, true);
        tabs(ink, o, sy);
        if (vw < 520F) hints(ink, vw / 2F, vh - 7F, "↑↓", "gui.ninkai.hint.move", "←→", "gui.ninkai.hint.school", "Enter", "gui.ninkai.hint.choose", "/", "gui.ninkai.hint.search", "Esc", "gui.ninkai.hint.close");
        else hints(ink, vw / 2F, vh - 7F, "↑↓", "gui.ninkai.hint.move", "←→", "gui.ninkai.hint.school", "Enter", "gui.ninkai.hint.choose", "/", "gui.ninkai.hint.search", "key.attack", "gui.ninkai.hint.drag", "key.use", "gui.ninkai.hint.hide", "Esc", "gui.ninkai.hint.close");
    }

    private void paper(Ink ink, float x, float y, float w, float h, float silk) {
        float ph = h - silk * 2F, tile = ph * 1024F / 448F, shift = at * w;
        School near = School.values()[Math.max(0, Math.min(schools().length - 1, Math.round(at)))];
        Art.shade(ink, x, y + h, w, 6F, 0x70000000, 0x00000000);
        Art.tile(ink, "paper", x, y + silk, w, ph, tile, shift, 0F, 1F, 0xFFFFFFFF);
        for (School s : schools()) {
            float off = (s.ordinal() - at) * w;
            if (Math.abs(off) >= w) continue;
            float sceneH = Math.min(ph, w * 0.375F);
            Art.draw(ink, "scene/" + s.getSerializedName(), x + off, y + silk + ph - sceneH, w, sceneH, 0F, 1F - sceneH / (w * 0.375F), 1F, 1F, 0x8CFFFFFF);
        }
        int cloth = Kit.mix(Kit.rgb(near.dark), Kit.rgb(near.main), 0.28F);
        float st = silk * 960F / 72F;
        for (int i = 0; i < 2; i++) {
            float yy = i == 0 ? y : y + h - silk;
            Art.tile(ink, "silk", x, yy, w, silk, st, shift, 0F, 0.5F, cloth);
            Art.tile(ink, "silk", x, yy, w, silk, st, shift, 0.5F, 1F, 0xE6FFFFFF);
        }
        Art.shade(ink, x, y + silk, w, 4F, 0x50201408, 0x00201408);
    }

    private void roller(Ink ink, float x, float y, float w, float h, float spin, boolean mirror) {
        School near = School.values()[Math.max(0, Math.min(schools().length - 1, Math.round(at)))];
        int cloth = Kit.mix(Kit.rgb(near.dark), Kit.rgb(near.main), 0.14F);
        float rod = w * 1.05F, rh = rod * 160F / 128F, cx = x + w / 2F;
        // 絵は中央に軸の細い所がある。胴に少し隠れる位置まで差し込む
        Art.draw(ink, "rod", cx - rod / 2F, y - rh * 0.72F, rod, rh, 0xFFFFFFFF);
        Art.draw(ink, "rod", cx - rod / 2F, y + h - rh * 0.28F, rod, rh, 0F, 1F, 1F, 0F, 0xFFFFFFFF);
        // 紙に落ちる影
        KitSprites s = KitSprites.get();
        ink.draw(s.glow, mirror ? x - w * 0.55F : x + w * 0.4F, y - 4F, w * 1.2F, h + 8F, 0x50100A06);
        float tile = h * 480F / 448F;
        float yy = y - 1.5F, hh = h + 3F;
        Art.tile(ink, "roll", x, yy, w, hh, tile, mirror ? spin : -spin, 0F, 0.5F, 0F, 1F, cloth);
        Art.tile(ink, "roll", x, yy, w, hh, tile, mirror ? spin : -spin, 0.5F, 1F, 0F, 1F, 0xFFFFFFFF);
        Art.draw(ink, "shade", x, yy, w, hh, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------ 系統の札

    private void tabs(Ink ink, float o, float sy) {
        School[] all = schools();
        float step = Math.min(27F, (vw - 26F) / all.length), d = Math.min(18F, step * 0.86F);
        float x = vw / 2F - step * (all.length - 1) / 2F, y = 13F;
        NinjaData data = data();
        School named = school;
        for (School s : all) {
            float cx = x + s.ordinal() * step;
            float in = Motion.outCubic(Motion.span(time, 0.04F + s.ordinal() * 0.008F, 0.24F + s.ordinal() * 0.008F));
            float h = zone("school/" + s.ordinal(), cx - step / 2F, 0F, step, 27F, () -> show(s));
            float sel = Motion.clamp(1F - Math.abs(at - s.ordinal()));
            boolean any = list(s).stream().anyMatch(j -> data.knows(j.id()));
            KitDraw.schoolIcon(ink, s, cx, y - (1F - in) * 8F - h * 1.2F, d * (1F + 0.10F * sel + 0.08F * h), Math.max(sel, h * 0.45F), in * (list(s).isEmpty() ? 0.75F : 1F), any || s == school);
            if (hovered("school/" + s.ordinal())) named = s;
        }
        // 名前は選んでいる札（かざした札）の下に
        float cx = x + named.ordinal() * step;
        String name = Lang.school(named);
        float size = 8.5F, w = ink.width(InkFont.MIDASHI, name, size);
        cx = Math.max(w / 2F + 24F, Math.min(vw - w / 2F - 24F, cx));
        ink.outline(0xC0100E16, 0.7F);
        ink.textCenter(InkFont.MIDASHI, name, cx, 29.5F, size, Kit.alpha(Kit.schoolText(named), o));
        ink.plain();
    }

    // ------------------------------------------------------------ 1系統ぶんの紙面

    private void contents(Ink ink, School s, float x, float y, float w, float h) {
        float in = Motion.span(time, 0.12F, 0.34F);
        List<Jutsu> l = list(s);
        if (l.isEmpty() && !(s == school && searching())) {
            unwritten(ink, s, x, y, w, h, in);
            return;
        }
        boolean title = w > 330F;
        float tw = title ? Math.min(46F, w * 0.082F) : 0F;
        if (title) title(ink, s, x, y, tw, h, in);
        float dw = Math.max(128F, Math.min(300F, (w - tw) * 0.49F));
        float dx = x + w - dw;
        float lx = x + tw + 2F, lw = dx - lx - 6F;
        float bar = 14F;
        strip(ink, s, lx, y, lw, in);
        rows(ink, s, l, lx, y + bar, lw, h - bar, in);
        if (l.isEmpty()) {
            String none = Lang.of("gui.ninkai.search.none");
            ink.textCenter(InkFont.FUDE, none, lx + lw / 2F, y + h * 0.45F, ink.fit(InkFont.FUDE, none, 13F, lw - 8F), Kit.alpha(INK_DIM, in));
        }

        Jutsu j = focused(s);
        if (j == null) return;
        float rise = (1F - Motion.outCubic(in)) * 10F;
        if (s != school) {
            JutsuSheet.paper(ink, dx, y - 2F + rise, dw, h + 4F);
            return;
        }
        String sign = JutsuSheet.signature(j, dw);
        if (sheet == null || !sheet.signature.equals(sign)) {
            boolean other = sheet == null || sheet.jutsu != j;
            sheet = new JutsuSheet(ink, j, dw, sign, other ? 0F : sheet.scroll, doll);
            if (other) sheetAge = 0F;
        }
        sheetAge += dt;
        sheet.draw(this, ink, dx, y - 2F + rise, dw, h + 4F, sheetAge, stamped);
    }

    private void title(Ink ink, School s, float x, float y, float w, float h, float in) {
        String name = Lang.school(s);
        boolean vertical = Lang.cjk(name);
        boolean find = s == school && query != null && !query.isBlank();
        String big = find ? "探" : vertical ? name : s.kanji;
        float size = Math.min(w * 0.94F, h * 0.2F), cx = x + w / 2F - 1F, yy = y + size * 0.62F;
        ink.brush(Motion.clamp(in * 1.2F), 0.28F);
        for (int i = 0; i < big.length(); i++) {
            ink.textCenter(InkFont.FUDE, big.substring(i, i + 1), cx, yy, size, Kit.alpha(INK, in));
            yy += size * 1.02F;
        }
        ink.plain();
        NinjaData d = data();
        int known = (int) list(s).stream().filter(j -> d.knows(j.id())).count();
        KitDraw.divider(ink, cx, yy - size * 0.28F, w * 0.8F, Kit.alpha(Kit.SHU, in), in);
        String a = Lang.of("gui.ninkai.scroll.known", known), b = Lang.of("gui.ninkai.scroll.of", list(s).size());
        ink.textCenter(InkFont.MIDASHI, a, cx, yy + size * 0.10F, ink.fit(InkFont.MIDASHI, a, 8F, w), Kit.alpha(INK, in));
        ink.textCenter(InkFont.MIDASHI, b, cx, yy + size * 0.10F + 9.5F, ink.fit(InkFont.MIDASHI, b, 7F, w), Kit.alpha(INK_DIM, in));
        KitSprites k = KitSprites.get();
        float seal = Math.min(18F, w * 0.6F);
        ink.center(k.seal, cx, y + h - seal * 0.75F, seal, seal, Kit.alpha(Kit.SHU, 0.92F * in));
        ink.center(Kit.school(s), cx, y + h - seal * 0.75F, seal * 0.72F, seal * 0.72F, Kit.alpha(0xFFF4E9D4, in));
    }

    private void unwritten(Ink ink, School s, float x, float y, float w, float h, float in) {
        KitSprites k = KitSprites.get();
        float cx = x + w / 2F, cy = y + h * 0.44F, d = Math.min(h * 0.72F, 170F);
        ink.reveal(Motion.outCubic(in)).center(k.enso, cx, cy, d, d, Kit.alpha(Kit.mix(INK, Kit.rgb(s.dark), 0.4F), 0.30F));
        ink.center(Kit.school(s), cx, cy - d * 0.13F, d * 0.32F, d * 0.32F, Kit.alpha(Kit.mix(INK, Kit.rgb(s.dark), 0.5F), 0.55F * in));
        String line = Lang.of("gui.ninkai.scroll.unwritten", Lang.school(s));
        float size = ink.fit(InkFont.FUDE, line, Math.min(20F, h * 0.105F), w * 0.82F);
        ink.brush(in, 0.2F);
        ink.textCenter(InkFont.FUDE, line, cx, cy + d * 0.17F, size, Kit.alpha(INK, in));
        ink.plain();
        KitDraw.divider(ink, cx, cy + d * 0.17F + size * 0.95F, Math.min(w * 0.5F, 150F), Kit.alpha(Kit.SHU, in), in);
        float yy = cy + d * 0.17F + size * 0.95F + 11F;
        for (Flow.Line l : Flow.wrap(ink, Lang.of("gui.ninkai.scroll.unwritten.more"), Math.min(w * 0.86F, 250F))) {
            l.draw(ink, cx - l.width() / 2F, yy, INK_DIM, in);
            yy += Flow.LINE;
        }
    }

    // ------------------------------------------------------------ 一覧

    /** 一覧の上の細い帯。左に探す言葉、右に絞り込み */
    private void strip(Ink ink, School s, float x, float y, float w, float in) {
        boolean live = s == school;
        float cy = y + 5.5F, size = 7.5F;
        String f = Lang.of("gui.ninkai.filter." + (live ? filter : 0));
        float fw = ink.width(InkFont.MIDASHI, f, size) + 14F, sw = w - fw - 5F;
        KitSprites k = KitSprites.get();
        float hf = live ? zone("filter", x + w - fw, y - 1F, fw, 13F, this::nextFilter) : 0F;
        ink.draw(k.smudge, x + w - fw, y - 1F, fw, 13F, Kit.alpha(filter != 0 && live ? Kit.SHU : 0xFF6B5A44, (0.30F + 0.3F * hf) * in));
        ink.rotated(k.chevron, x + w - 5F, cy + 0.3F, 5F, 3.5F, 180F, Kit.alpha(filter != 0 && live ? Kit.SHU : INK_DIM, in));
        ink.textCenter(InkFont.MIDASHI, f, x + w - fw / 2F - 3F, cy, size, Kit.alpha(filter != 0 && live ? 0xFFA32A20 : INK_DIM, in));

        boolean on = live && query != null;
        float hs = live ? zone("search", x, y - 1F, sw, 13F, () -> {
            if (query == null) search("");
            UiSounds.CLICK.play();
        }) : 0F;
        // 虫眼鏡は筆の輪と一画で
        ink.center(k.enso, x + 5F, cy - 0.5F, 8F, 8F, Kit.alpha(on ? Kit.SHU : INK_DIM, in));
        ink.rotated(k.bar, x + 9.4F, cy + 3.6F, 4.4F, 1.6F, 45F, Kit.alpha(on ? Kit.SHU : INK_DIM, in));
        String text = on ? query : Lang.of("gui.ninkai.search.hint");
        float tw = sw - 17F, width = ink.width(InkFont.MIDASHI, text, size), shift = 0F;
        if (on) {
            clip(ink, x + 13F, y - 2F, tw + 3F, 15F);
            shift = Math.max(0F, width - tw + 2F);
        }
        ink.text(InkFont.MIDASHI, text, x + 14F - shift, cy, on ? size : ink.fit(InkFont.MIDASHI, text, size, tw), Kit.alpha(on ? INK : INK_FAINT, in));
        if (on) {
            if (time % 1F < 0.55F) ink.fill(x + 14.8F - shift + width, cy - 4F, 0.8F, 8F, Kit.SHU);
            unclip(ink);
        }
        ink.draw(k.line, x + 12F, y + 9.6F, sw - 13F, 2F, Kit.alpha(on ? Kit.SHU : INK_FAINT, (0.45F + 0.4F * Math.max(hs, on ? 1F : 0F)) * in));
    }

    private void nextFilter() {
        filter = (filter + 1) % 3;
        refresh();
        UiSounds.CLICK.play();
    }

    /** つまんだ札がいま重なっている札。並べ替えられない所なら null */
    @Nullable
    private Jutsu under() {
        if (searching()) return null;
        List<Jutsu> l = list(school);
        float pitch = listPitch(), cw = listW / columns;
        int i = (int) ((my - listTop + listScroll) / pitch) * columns + Math.max(0, Math.min(columns - 1, (int) ((mx - listX) / cw)));
        if (my < listTop || my >= listTop + listH || i < 0 || i >= l.size()) return null;
        return data().knows(l.get(i).id()) ? l.get(i) : null;
    }

    /** a を b の所へ */
    private void place(Jutsu a, Jutsu b) {
        List<Jutsu> l = list(school);
        boolean down = l.indexOf(a) < l.indexOf(b);
        List<Jutsu> rest = JutsuSelection.all(school);
        rest.remove(a);
        JutsuSelection.move(a, rest.indexOf(b) + (down ? 1 : 0));
        listTick = -1;
        UiSounds.SELECT.play(1.2F);
    }

    private void hide(Jutsu j) {
        if (!data().knows(j.id())) return;
        JutsuSelection.setHidden(j, !JutsuSelection.hidden(j));
        UiSounds.CLICK.play(JutsuSelection.hidden(j) ? 0.8F : 1.1F);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button != 0 || grab == null) return super.mouseDragged(x, y, button, dx, dy);
        mx = (float) x / k;
        my = (float) y / k;
        if (!dragging && Math.abs(mx - grabX) + Math.abs(my - grabY) > 5F && !searching() && data().knows(grab.id())) dragging = true;
        if (dragging) {
            Jutsu over = under();
            if (over != null && over != grab) place(grab, over);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && grab != null) {
            Jutsu j = grab;
            grab = null;
            if (dragging) UiSounds.CLICK.play();
            else choose(j);
            dragging = false;
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    private void rows(Ink ink, School s, List<Jutsu> l, float x, float y, float w, float h, float in) {
        int cols = w >= 150F ? 2 : 1;
        int lines = (l.size() + cols - 1) / cols;
        float gap = 3F, full = cols == 2 ? 5F : 10F;
        float ch = Math.max(cols == 2 ? 27F : 16F, Math.min(cols == 2 ? 62F : 26F, (h - 2F) / Math.max(full, Math.min(lines, full)) - 1.5F));
        float cw = (w - gap * (cols - 1)) / cols, pitch = ch + 1.5F, need = lines * pitch;
        boolean mine = s == school;
        if (mine) {
            columns = cols;
            listX = x;
            listW = w;
            listTop = y;
            listH = h;
            listTarget = Math.max(0F, Math.min(need - h, listTarget));
            listScroll = Motion.approach(listScroll, listTarget, dt, 16F);
        }
        float scroll = mine ? listScroll : 0F;
        Jutsu now = focused(s);
        for (int i = 0; i < l.size(); i++) {
            Jutsu j = l.get(i);
            float cx = x + (i % cols) * (cw + gap), cy = y + (i / cols) * pitch - scroll;
            if (cy + ch < y || cy > y + h) continue;
            float a = Motion.outCubic(Motion.span(time, 0.14F + i * 0.012F, 0.34F + i * 0.012F));
            float edge = Math.min(Motion.clamp((cy + ch - y) / ch), Motion.clamp((y + h - cy) / ch));
            card(ink, j, cx, cy + (1F - a) * 5F, cw, ch, a * edge, j == now, mine);
        }
    }

    private void card(Ink ink, Jutsu j, float x, float y, float w, float h, float a, boolean focused, boolean live) {
        KitSprites k = KitSprites.get();
        NinjaData d = data();
        School s = j.school();
        boolean known = d.knows(j.id());
        String id = "jutsu/" + j.id().getPath();
        float hot = live ? zone(id, x, y, w, h, () -> {
            grab = j;
            grabX = mx;
            grabY = my;
        }, () -> hide(j)) : 0F;
        if (dragging && j == grab) {
            // つまんだ札は紙から浮く
            y -= 2.5F;
            x += 1.5F;
            ink.center(KitSprites.get().glow, x + w / 2F, y + h / 2F + 4F, w * 1.1F, h * 1.4F, 0x60201408);
        }
        Lang.View v = Lang.view(j);
        boolean small = h < 24F;

        if (focused) ink.center(k.smudge, x + w / 2F, y + h / 2F, w * 1.04F, h * 1.12F, Kit.alpha(Kit.mix(Kit.rgb(s.main), 0xFFF2E6CC, 0.25F), 0.50F * a));
        else if (hot > 0F) ink.reveal(Motion.smooth(hot)).center(k.smudge, x + w / 2F, y + h / 2F, w * 1.04F, h * 1.08F, Kit.alpha(Kit.mix(Kit.rgb(s.dark), 0xFFF2E6CC, 0.45F), 0.28F * a));

        float ic = small ? h * 0.92F : Math.min(h * 0.86F, w * 0.32F), ix = x + ic / 2F + 2F, iy = y + h / 2F;
        if (known) KitDraw.jutsuIcon(ink, v.icon, s, ix, iy, ic * (1F + 0.05F * hot), a);
        else shadow(ink, v, s, ix, iy, ic, a);

        float rank = small ? h * 0.72F : Math.min(15F, h * 0.40F);
        float tx = ix + ic / 2F + 5F, right = x + w - 2F, tw = right - rank - 5F - tx;
        int text = known ? INK : INK_FAINT;
        KitDraw.rank(ink, j.rank(), right - rank / 2F, small ? iy : y + h * 0.33F, rank, known ? a : 0.45F * a);

        float size = small ? h * 0.62F : Math.min(17F, h * 0.36F), ny = small ? iy : y + h * (v.reading == null ? 0.40F : 0.35F);
        float fit = ink.fit(InkFont.FUDE, v.name, size, tw);
        boolean two = fit < size * 0.72F && !small;
        if (two) {
            // 長い英名は2行に割る
            int cut = split(v.name);
            String one = v.name.substring(0, cut).trim(), rest = v.name.substring(cut).trim();
            float f2 = Math.min(ink.fit(InkFont.MIDASHI, one, size * 0.68F, tw), ink.fit(InkFont.MIDASHI, rest, size * 0.68F, tw));
            ink.text(InkFont.MIDASHI, one, tx, y + h * 0.22F, f2, Kit.alpha(text, a));
            ink.text(InkFont.MIDASHI, rest, tx, y + h * 0.22F + f2 * 0.98F, f2, Kit.alpha(text, a));
        } else {
            ink.text(InkFont.FUDE, v.name, tx, ny, fit, Kit.alpha(text, a));
        }
        float under = small ? y + h - 1.2F : two ? y + h * 0.64F : ny + size * 0.66F;
        if (!small) {
            float ry = y + h * 0.76F, rs = Math.min(8F, h * 0.19F);
            float bead = rs * 0.72F, bx = right - bead * 0.6F;
            if (known) {
                Mastery stage = d.masteryStage(j.id());
                for (int i = 3; i >= 0; i--) {
                    ink.center(k.dot, bx, ry, bead * 1.5F, bead * 1.5F, Kit.alpha(i <= stage.ordinal() ? Kit.SHU : 0xFFB9AB92, (i <= stage.ordinal() ? 0.95F : 0.7F) * a));
                    bx -= bead * 1.25F;
                }
            }
            if (v.reading != null) ink.text(InkFont.MIDASHI, v.reading, tx, ry, ink.fit(InkFont.MIDASHI, v.reading, rs, bx - tx - 1F), Kit.alpha(known ? INK_DIM : INK_FAINT, a));
        }
        float line = Math.max(focused ? 1F : 0F, Motion.smooth(hot));
        if (line > 0.01F) ink.reveal(line).draw(k.line, tx - 3F, under - 1.2F, w - (tx - x) - rank - 1F, 3F, Kit.alpha(focused ? Kit.SHU : Kit.mix(INK, Kit.rgb(s.main), 0.5F), 0.9F * a));

        if (!known) return;
        if (equipped(j)) {
            float t = Motion.clamp(stamped / 0.22F), z = Math.max(9F, ic * 0.46F) * (live ? Motion.stamp(t) : 1F);
            ink.flush();
            ink.center(k.seal, ix + ic * 0.34F, iy + ic * 0.30F, z, z, Kit.alpha(Kit.SHU, a * Math.min(1F, t * 2F)));
            ink.textCenter(InkFont.FUDE, "唱", ix + ic * 0.34F, iy + ic * 0.30F, z * 0.72F, Kit.alpha(0xFFF9EFD9, a * Math.min(1F, t * 2F)));
        } else if (JutsuSelection.hidden(j)) {
            ink.flush();
            ink.center(k.cross, ix + ic * 0.34F, iy + ic * 0.30F, ic * 0.4F, ic * 0.4F, Kit.alpha(Kit.SUMI, a));
        }
    }

    /** 未習得: 絵柄は伏せ、薄墨の丸に系統の紋だけが透ける */
    static void shadow(Ink ink, Lang.View v, School s, float cx, float cy, float d, float a) {
        KitSprites k = KitSprites.get();
        ink.center(k.disc, cx, cy, d, d, Kit.alpha(0xFF4A434A, 0.42F * a));
        if (v.icon != null) ink.roundIcon(v.icon, cx, cy, d * 0.86F, Kit.alpha(0xFF2A2430, 0.55F * a));
        else ink.center(Kit.school(s), cx, cy, d * 0.6F, d * 0.6F, Kit.alpha(0xFF2A2430, 0.5F * a));
        ink.center(k.ringThin, cx, cy, d, d, Kit.alpha(0xFF6B6055, 0.6F * a));
    }

    private static int split(String s) {
        int best = s.length() / 2, dist = Integer.MAX_VALUE;
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) == ' ' && Math.abs(i - s.length() / 2) < dist) {
                dist = Math.abs(i - s.length() / 2);
                best = i;
            }
        }
        return best;
    }

    // ------------------------------------------------------------ 入力

    private void reveal(int index) {
        if (listH <= 0F) return;
        float pitch = listPitch(), y = index / columns * pitch;
        if (y < listTarget) listTarget = y;
        if (y + pitch > listTarget + listH) listTarget = y + pitch - listH;
    }

    private float listPitch() {
        return columns == 2 ? Math.max(28.5F, Math.min(63.5F, (listH - 2F) / 5F)) : Math.max(17.5F, Math.min(27.5F, (listH - 2F) / 10F));
    }

    private void step(int by) {
        List<Jutsu> l = list(school);
        if (l.isEmpty()) return;
        int i = Math.max(0, l.indexOf(focused(school)));
        int to = Math.max(0, Math.min(l.size() - 1, i + by));
        if (to == i) return;
        if (shift && !searching()) { // Shift を添えると、札そのものを動かす
            if (data().knows(l.get(i).id()) && data().knows(l.get(to).id())) place(l.get(i), l.get(to));
            return;
        }
        focus(l.get(to));
        UiSounds.SELECT.play();
    }

    private void turnTo(int by) {
        School[] all = schools();
        show(all[Math.floorMod(school.ordinal() + by, all.length)]);
    }

    /** 探し始めた「/」そのものは言葉に入れない */
    private boolean swallow;

    @Override
    public boolean charTyped(char c, int mods) {
        if (swallow) {
            swallow = false;
            if (c == '/') return true;
        }
        if (query == null || c < ' ' || c == 127 || query.length() >= 24) return false;
        search(query + c);
        return true;
    }

    /** 手動で結ぶ時の印のキー。系統のキーと重なっていたら系統を優先する */
    @Nullable
    private static HandSign sign(int key, int scan) {
        for (School s : School.values()) if (NinjaKeys.school(s).matches(key, scan)) return null;
        String name = key == GLFW.GLFW_KEY_SPACE ? Lang.of("key.keyboard.space") : GLFW.glfwGetKeyName(key, scan);
        if (name == null) return null;
        for (HandSign s : HandSign.values()) if (ManualWeave.keyLabel(s).getString().equalsIgnoreCase(name)) return s;
        return null;
    }

    @Override
    protected boolean pressed(int key, int scan) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (!searching()) return false;
            filter = 0;
            search(null);
            return true;
        }
        if (key == GLFW.GLFW_KEY_SLASH && query == null || key == GLFW.GLFW_KEY_F && control) {
            swallow = key == GLFW.GLFW_KEY_SLASH;
            if (query == null) search("");
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE && query != null) {
            if (query.isEmpty()) search(null);
            else search(control ? "" : query.substring(0, query.offsetByCodePoints(query.length(), -1)));
            return true;
        }
        boolean typing = query != null && key < GLFW.GLFW_KEY_ESCAPE;
        if (typing) return true; // 文字は charTyped で受ける
        HandSign sign = sign(key, scan);
        if (sign != null && sheet != null) {
            sheet.practise(sign);
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_UP -> step(-1);
            case GLFW.GLFW_KEY_DOWN -> step(1);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP -> turnTo(-1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN -> turnTo(1);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                Jutsu j = focused(school);
                if (j == null) return true;
                if (equipped(j)) onClose();
                else if (data().knows(j.id())) choose(j);
                else UiSounds.DENY.play();
            }
            default -> {
                for (School s : schools()) {
                    if (NinjaKeys.school(s).matches(key, scan)) {
                        if (s == school) {
                            // 忍モードと同じ操作: 同じ系統のキーでもう一度押すと次の術へ
                            List<Jutsu> l = list(s);
                            if (!l.isEmpty()) {
                                focus(l.get((l.indexOf(focused(s)) + 1) % l.size()));
                                UiSounds.SELECT.play();
                            }
                        } else {
                            show(s);
                        }
                        return true;
                    }
                }
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        float px = (float) x / k, py = (float) y / k;
        if (sheet != null && sheet.has(px, py) && sheet.scroll((float) dy)) return true;
        if (px >= listX && px < listX + listW && py >= listTop && py < listTop + listH) {
            float before = listTarget;
            listTarget -= (float) dy * listPitch();
            int lines = (list(school).size() + columns - 1) / columns;
            listTarget = Math.max(0F, Math.min(lines * listPitch() - listH, listTarget));
            if (before != listTarget) return true;
        }
        turnTo(dy > 0 ? -1 : 1);
        return true;
    }
}
