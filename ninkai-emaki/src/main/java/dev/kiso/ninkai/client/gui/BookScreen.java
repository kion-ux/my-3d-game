package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.core.CastControl;
import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.KeyLabels;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.client.input.JutsuSelection;
import dev.kiso.ninkai.client.input.NinjaKeys;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import dev.kiso.ninkai.ninja.NinjaTitle;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** 忍の書（H）。見開きの和綴じ本。右の布札で章を替え、頁をめくって読む。 */
final class BookScreen extends NkScreen {
    enum Chapter {
        STATUS(0xFF8C2A22), SCHOOLS(0xFF24386A), GUIDE(0xFF3F5A34), BETA(0xFF6A4A22);

        final int color;

        Chapter(int color) {
            this.color = color;
        }

        String title() {
            return Lang.of("gui.ninkai.book." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static final int INK = JutsuScrollScreen.INK, DIM = JutsuScrollScreen.INK_DIM;
    /** 閉じても読みかけの所を覚えておく */
    private static Chapter last = Chapter.STATUS;
    private static final Map<Chapter, Integer> SPREAD = new EnumMap<>(Chapter.class);

    private Chapter chapter = last;
    private float age = 9F, flip = 9F;
    private int flipDir = 1;

    private String built = "";
    private List<Doc.Page> guide = List.of(), beta = List.of();
    private final float[] shown = new float[NinjaStat.values().length];
    private final float[] bump = new float[NinjaStat.values().length];
    private float expShown = -1F;

    BookScreen() {
        super(Component.translatable("gui.ninkai.book"), NinjaKeys.BOOK);
        Arrays.fill(shown, -1F);
        Arrays.fill(bump, 9F);
    }

    private NinjaData data() {
        return NinjaData.of(minecraft.player);
    }

    private int spread() {
        return Math.max(0, Math.min(spreads() - 1, SPREAD.getOrDefault(chapter, 0)));
    }

    private int spreads() {
        return switch (chapter) {
            case STATUS, SCHOOLS -> 1;
            case GUIDE -> 1 + guide.size() / 2; // 1枚目の左は目次
            case BETA -> Math.max(1, (beta.size() + 1) / 2);
        };
    }

    void open(Chapter c) {
        if (c == chapter) return;
        flipDir = c.ordinal() > chapter.ordinal() ? 1 : -1;
        chapter = last = c;
        age = flip = 0F;
        UiSounds.TAB.play();
    }

    private void go(int to) {
        int now = spread(), next = Math.max(0, Math.min(spreads() - 1, to));
        if (now == next) return;
        SPREAD.put(chapter, next);
        flipDir = next > now ? 1 : -1;
        age = flip = 0F;
        UiSounds.TAB.play(1.08F);
    }

    // ------------------------------------------------------------ 描く

    @Override
    protected void paint(Ink ink) {
        age += dt;
        flip += dt;
        float o = open();
        float tab = Math.min(52F, vw * 0.115F);
        float bw = Math.min(vw - 8F - tab, 700F), bh = Math.min(vh - 22F, 402F);
        bw = Math.min(bw, bh * 1.9F);
        bh = Math.min(bh, bw / 1.36F);
        float bx = (vw - tab - bw) / 2F, by = (vh - 14F - bh) / 2F + (1F - o) * 14F;
        ink.alpha(Motion.clamp(time / 0.14F));

        cloths(ink, bx + bw * 1.012F, by + bh * 0.06F, tab, bh);
        Art.draw(ink, "book", bx - bw * 0.012F, by - bh * 0.02F, bw * 1.024F, bh * 1.04F, 0xFFFFFFFF);

        float pw = bw * 0.405F, ph = bh * 0.845F, py = by + bh * 0.062F;
        float lx = bx + bw * 0.052F, rx = bx + bw - bw * 0.052F - pw;
        build(ink, pw, ph - 9F);
        float a = Motion.smooth(Motion.span(age, 0.10F, 0.28F)) * Motion.span(time, 0.08F, 0.24F);
        switch (chapter) {
            case STATUS -> {
                self(ink, lx, py, pw, ph, a);
                training(ink, rx, py, pw, ph, a);
            }
            case SCHOOLS -> {
                schools(ink, 0, 8, lx, py, pw, ph, a);
                schools(ink, 8, JutsuSelection.schools().size(), rx, py, pw, ph, a);
            }
            case GUIDE -> {
                int s = spread();
                if (s == 0) index(ink, lx, py, pw, ph, a);
                else page(ink, guide, s * 2 - 1, lx, py, pw, ph, a);
                page(ink, guide, s * 2, rx, py, pw, ph, a);
                turns(ink, lx, rx, py, pw, ph, a);
            }
            case BETA -> {
                page(ink, beta, spread() * 2, lx, py, pw, ph, a);
                page(ink, beta, spread() * 2 + 1, rx, py, pw, ph, a);
                turns(ink, lx, rx, py, pw, ph, a);
            }
        }
        leaf(ink, bx, by, bw, bh);
        ink.alpha(o);
        if (spreads() > 1) hints(ink, vw / 2F, vh - 7F, "←→", "gui.ninkai.hint.page", "↑↓", "gui.ninkai.hint.chapter", "Esc", "gui.ninkai.hint.close");
        else hints(ink, vw / 2F, vh - 7F, "↑↓", "gui.ninkai.hint.chapter", "Esc", "gui.ninkai.hint.close");
        ink.alpha(1F);
    }

    /** めくれていく1枚 */
    private void leaf(Ink ink, float x, float y, float w, float h) {
        float t = flip / 0.24F;
        if (t >= 1F) return;
        t = Motion.smooth(t);
        float c = (float) Math.cos(t * Math.PI) * flipDir, mid = x + w / 2F, pw = w * 0.478F * Math.abs(c), rise = (1F - Math.abs(c)) * h * 0.035F;
        float top = y + h * 0.03F - rise, hh = h * 0.94F + rise * 2F;
        if (c > 0F) Art.draw(ink, "book", mid, top, pw, hh, 0.503F, 0.045F, 0.965F, 0.955F, 0xFFFFFFFF);
        else Art.draw(ink, "book", mid - pw, top, pw, hh, 0.035F, 0.045F, 0.497F, 0.955F, 0xFFFFFFFF);
        ink.fill(c > 0F ? mid : mid - pw, top, pw, hh, Kit.alpha(0xFF1A120C, 0.10F + 0.34F * (1F - Math.abs(c))));
    }

    /** @param edge 本の右の縁。札はそこから下へ少し差し込む */
    private void cloths(Ink ink, float edge, float y, float w, float bh) {
        float x = edge - 11F;
        float h = Math.min(30F, bh * 0.135F), pitch = h * 1.14F;
        for (Chapter c : Chapter.values()) {
            float in = Motion.outCubic(Motion.span(time, 0.10F + c.ordinal() * 0.03F, 0.30F + c.ordinal() * 0.03F));
            boolean on = c == chapter;
            float hot = zone("chapter/" + c, x + 4F, y + c.ordinal() * pitch, w, h, () -> open(c));
            float out = (on ? 0F : -w * 0.10F + hot * w * 0.06F) - (1F - in) * w * 0.8F, yy = y + c.ordinal() * pitch;
            int col = on ? Kit.mix(c.color, 0xFFFFE9C8, 0.10F) : Kit.mix(c.color, 0xFF15121A, 0.30F - 0.2F * hot);
            Art.draw(ink, "cloth", x + out, yy, w * 1.03F, h * 1.08F, 0F, 0F, 1F, 1F, col);
            String s = c.title();
            // 本の縁から出ている分の真ん中に書く
            float from = edge + 1F, to = x + out + w * 0.97F;
            float size = ink.fit(InkFont.MIDASHI, s, 9F, to - from - 5F);
            ink.outline(0x90140E10, 0.5F);
            ink.textCenter(InkFont.MIDASHI, s, (from + to) / 2F, yy + h * 0.48F, size, Kit.alpha(on ? 0xFFFFF3DA : Kit.WASHI_DIM, in));
            ink.plain();
        }
    }

    // ------------------------------------------------------------ 状態

    private void heading(Ink ink, String text, float x, float y, float w, float a) {
        ink.brush(a, 0.1F);
        ink.text(InkFont.FUDE, text, x + 1F, y + 7F, ink.fit(InkFont.FUDE, text, 15F, w - 4F), Kit.alpha(INK, a));
        ink.plain();
        KitDraw.divider(ink, x + w / 2F, y + 17F, w, Kit.alpha(0xFF8A6A3C, 0.9F * a), a);
    }

    private void self(Ink ink, float x, float y, float w, float h, float a) {
        LocalPlayer p = minecraft.player;
        NinjaData d = data();
        KitSprites k = KitSprites.get();
        heading(ink, p.getGameProfile().getName(), x, y, w, a);
        NinjaTitle title = d.title();

        // ---- 肖像
        float fy = y + 22F, fh = h - 22F - 62F, fw = w;
        School s = d.affinity;
        ink.fill(x, fy, fw, fh, Kit.alpha(0xFFF6EEDB, 0.65F * a));
        float sh = Math.min(fh, fw * 0.62F), su = Math.min(1F, fw / (sh * 1024F / 384F));
        Art.draw(ink, "scene/" + (s == null ? School.NINPO : s).getSerializedName(), x, fy + fh - sh, fw, sh, 0.5F - su / 2F, 0F, 0.5F + su / 2F, 1F, Kit.alpha(0xC0FFFFFF, a));
        float ed = Math.min(fw, fh) * 1.02F;
        ink.reveal(a).center(k.enso, x + fw / 2F, fy + fh * 0.5F, ed, ed, Kit.alpha(Kit.mix(INK, s == null ? Kit.SHU : Kit.rgb(s.dark), 0.5F), 0.38F * a));
        frame(ink, x, fy, fw, fh, a);
        if (a > 0.5F) figure(ink, p, x + fw / 2F, fy + fh * 0.93F, fh * 0.44F, x, fy, fw, fh);
        // 称号の印
        String t = title.displayName().getString();
        ink.flush();
        if (Lang.cjk(t)) {
            float sz = Math.min(12F, fh * 0.13F), sx = x + fw - sz * 0.95F, sy = fy + 5F;
            ink.slice(k.seal, sx - sz * 0.72F, sy, sz * 1.44F, sz * (t.length() + 0.55F), Kit.alpha(Kit.SHU, 0.95F * a), 0.5F);
            for (int i = 0; i < t.length(); i++) ink.textCenter(InkFont.FUDE, t.substring(i, i + 1), sx, sy + sz * (0.78F + i), sz, Kit.alpha(0xFFF9EFD9, a));
        } else {
            float tw = ink.width(InkFont.MIDASHI, t, 8F) + 8F;
            ink.slice(k.seal, x + fw - tw - 3F, fy + 4F, tw, 12F, Kit.alpha(Kit.SHU, 0.95F * a), 0.5F);
            ink.textCenter(InkFont.MIDASHI, t, x + fw - tw / 2F - 3F, fy + 10F, 8F, Kit.alpha(0xFFF9EFD9, a));
        }

        // ---- 忍レベルと経験
        float yy = fy + fh + 9F;
        int need = NinjaLogic.expToNext(d.level);
        boolean max = d.level >= CoreRules.of(p.level()).maxLevel();
        float lw = ink.text(InkFont.MIDASHI, Lang.of("gui.ninkai.book.level"), x + 1F, yy, 8F, Kit.alpha(DIM, a)) + 4F;
        lw += ink.text(InkFont.FUDE, Integer.toString(d.level), x + lw, yy - 0.5F, 14F, Kit.alpha(0xFFA32A20, a)) + 6F;
        float v = max ? 1F : d.exp / (float) Math.max(1, need);
        expShown = expShown < 0F ? 0F : Motion.approach(expShown, v, dt, 7F);
        String exp = max ? Lang.of("gui.ninkai.book.max") : d.exp + " / " + need;
        ink.textRight(InkFont.MIDASHI, exp, x + w, yy - 4.5F, 6.5F, Kit.alpha(DIM, a));
        JutsuSheet.bar(ink, x + lw, yy + 0.5F, w - lw, 5.5F, expShown, Kit.SHU, a);

        // ---- 適性・所持金・器
        yy += 13F;
        float half = w / 2F;
        cell(ink, x, yy, half - 3F, "gui.ninkai.book.affinity", s == null ? Lang.of("gui.ninkai.book.affinity.none") : Lang.school(s), s, a);
        cell(ink, x + half, yy, half, "gui.ninkai.book.money", Lang.of("gui.ninkai.book.money.value", d.mon), null, a);
        ink.center(k.mon, x + half + 7F, yy + 4F, 13F, 13F, Kit.alpha(Kit.KIN, a));
        yy += 19F;
        cell(ink, x, yy, half - 3F, "gui.ninkai.book.chakra", Math.round(d.chakra) + " / " + Math.round(d.maxChakra()), null, a);
        ink.center(k.chakra, x + 7F, yy + 4F, 11F, 11F, Kit.alpha(0xFF2E6FA6, a));
        cell(ink, x + half, yy, half, "gui.ninkai.book.stamina", Math.round(d.stamina) + " / " + Math.round(d.maxStamina()), null, a);
        ink.center(k.stamina, x + half + 7F, yy + 4F, 11F, 11F, Kit.alpha(0xFF5E8A34, a));
    }

    private void cell(Ink ink, float x, float y, float w, String label, String value, School icon, float a) {
        if (icon != null) KitDraw.schoolIcon(ink, icon, x + 7F, y + 4F, 13F, 0F, a, true);
        else if (label.endsWith("affinity")) ink.center(KitSprites.get().beadRing, x + 7F, y + 4F, 12F, 12F, Kit.alpha(DIM, 0.8F * a));
        String l = Lang.of(label);
        ink.text(InkFont.MIDASHI, l, x + 17F, y - 0.5F, ink.fit(InkFont.MIDASHI, l, 6.5F, w - 17F), Kit.alpha(DIM, a));
        ink.text(InkFont.MIDASHI, value, x + 17F, y + 8.5F, ink.fit(InkFont.MIDASHI, value, 9F, w - 17F), Kit.alpha(INK, a));
    }

    static void frame(Ink ink, float x, float y, float w, float h, float a) {
        int c = Kit.alpha(0xFF5A4632, 0.9F * a);
        float t = Math.max(ink.px(), 0.7F);
        ink.fill(x, y, w, t, c);
        ink.fill(x, y + h - t, w, t, c);
        ink.fill(x, y, t, h, c);
        ink.fill(x + w - t, y, t, h, c);
        int g = Kit.alpha(0xFFC79A45, 0.75F * a);
        float i = 2.2F, u = ink.px();
        ink.fill(x + i, y + i, w - i * 2F, u, g);
        ink.fill(x + i, y + h - i - u, w - i * 2F, u, g);
        ink.fill(x + i, y + i, u, h - i * 2F, g);
        ink.fill(x + w - i - u, y + i, u, h - i * 2F, g);
    }

    /** 本人の姿。かざした方を向く。足元は (cx, feet)、size=1マスの高さ */
    void figure(Ink ink, LocalPlayer p, float cx, float feet, float size, float x, float y, float w, float h) {
        clip(ink, x + 1F, y + 1F, w - 2F, h - 2F);
        float ax = (float) Math.atan((cx - mx) / 40F), ay = (float) Math.atan((feet - size * 1.6F - my) / 40F);
        Quaternionf turn = new Quaternionf().rotateZ((float) Math.PI), tilt = new Quaternionf().rotateX(ay * 7F * (float) (Math.PI / 180));
        turn.mul(tilt);
        float body = p.yBodyRot, bodyO = p.yBodyRotO, yaw = p.getYRot(), yawO = p.yRotO, pitch = p.getXRot(), pitchO = p.xRotO, headO = p.yHeadRotO, head = p.yHeadRot;
        p.yBodyRot = p.yBodyRotO = 180F + ax * 16F;
        p.setYRot(180F + ax * 34F);
        p.yRotO = p.getYRot();
        p.setXRot(-ay * 11F);
        p.xRotO = p.getXRot();
        p.yHeadRot = p.yHeadRotO = p.getYRot();
        InventoryScreen.renderEntityInInventory(ink.gui(), cx, feet, size / p.getScale(), new Vector3f(), turn, tilt, p);
        p.yBodyRot = body;
        p.yBodyRotO = bodyO;
        p.setYRot(yaw);
        p.yRotO = yawO;
        p.setXRot(pitch);
        p.xRotO = pitchO;
        p.yHeadRotO = headO;
        p.yHeadRot = head;
        unclip(ink);
    }

    // ------------------------------------------------------------ 修練点

    private void training(Ink ink, float x, float y, float w, float h, float a) {
        NinjaData d = data();
        KitSprites k = KitSprites.get();
        heading(ink, Lang.of("gui.ninkai.book.training"), x, y, w, a);
        String left = Integer.toString(d.points);
        float seal = 17F;
        ink.center(k.sealRound, x + w - seal / 2F, y + 7F, seal, seal, Kit.alpha(d.points > 0 ? Kit.SHU : 0xFF9C8F7C, a));
        ink.textCenter(InkFont.MIDASHI, left, x + w - seal / 2F, y + 7F, ink.fit(InkFont.MIDASHI, left, 10F, seal * 0.8F), Kit.alpha(0xFFF9EFD9, a));
        String lab = Lang.of("gui.ninkai.book.points");
        ink.textRight(InkFont.MIDASHI, lab, x + w - seal - 3F, y + 8F, 7F, Kit.alpha(DIM, a));

        int cap = CoreRules.of(minecraft.player.level()).statCap();
        List<Flow.Line> note = Flow.wrap(ink, Lang.of(d.points > 0 ? "gui.ninkai.book.points.spend" : "gui.ninkai.book.points.none"), w);
        float foot = note.size() * Flow.LINE + 1F, row = Math.min(40F, (h - 23F - foot) / 6F), yy = y + 22F;
        for (NinjaStat s : NinjaStat.values()) {
            int i = s.ordinal(), v = d.stat(s);
            shown[i] = shown[i] < 0F ? 0F : Motion.approach(shown[i], v, dt, 9F);
            bump[i] += dt;
            float cy = yy + row / 2F, box = Math.min(19F, row * 0.80F);
            boolean can = d.points > 0 && v < cap;
            float hot = zone("stat/" + s.id, x, yy, w, row, can ? () -> spend(s) : null);
            if (hot > 0F) ink.reveal(hot).center(k.smudge, x + w / 2F, cy, w * 1.03F, row * 1.05F, Kit.alpha(0xFFC79A45, 0.30F * a));
            float z = bump[i] < 0.24F ? Motion.stamp(bump[i] / 0.24F) : 1F;
            ink.center(k.seal, x + box / 2F, cy, box * z, box * z, Kit.alpha(0xFF7A2A20, 0.92F * a));
            ink.textCenter(InkFont.FUDE, s.kanji, x + box / 2F, cy, box * 0.70F * z, Kit.alpha(0xFFF9EFD9, a));
            float plus = can ? 13F : 0F, tx = x + box + 6F, right = x + w - plus - (can ? 5F : 0F);
            String num = Integer.toString(v);
            float nw = Math.max(12F, ink.width(InkFont.MIDASHI, num, 12F));
            ink.textRight(InkFont.MIDASHI, num, right, cy, 12F, Kit.alpha(v > 0 ? 0xFFA32A20 : DIM, a));
            float room = right - nw - 5F - tx;
            String desc = Lang.of("stat.ninkai." + s.id + ".desc");
            List<Flow.Line> lines = Flow.wrap(ink, desc, room);
            float size = 8F;
            if (lines.size() > 1 && row < 30F) size = Math.max(6F, ink.fit(InkFont.MIDASHI, desc, 8F, room));
            ink.text(InkFont.MIDASHI, desc, tx, cy - 3.5F, Math.min(size, ink.fit(InkFont.MIDASHI, desc, 8F, room)), Kit.alpha(INK, a));
            JutsuSheet.bar(ink, tx, cy + 3F, room, 4F, shown[i] / Math.max(1, cap), 0xFF8C6A2E, a);
            if (can) {
                float px = x + w - plus / 2F, d2 = plus * (1F + 0.12F * hot);
                ink.center(k.sealRound, px, cy, d2, d2, Kit.alpha(Kit.mix(0xFF3A342E, Kit.SHU, 0.35F + 0.65F * hot), a));
                ink.textCenter(InkFont.MIDASHI, "+", px, cy - 0.3F, 11F, Kit.alpha(0xFFF9EFD9, a));
            }
            yy += row;
        }
        yy = y + h - note.size() * Flow.LINE + 6F;
        for (Flow.Line l : note) {
            l.draw(ink, x, yy, DIM, a);
            yy += Flow.LINE;
        }
    }

    private void spend(NinjaStat s) {
        int n = hasShiftDown() ? Math.min(5, data().points) : 1;
        n = Math.min(n, CoreRules.of(minecraft.player.level()).statCap() - data().stat(s));
        if (n <= 0) return;
        CastControl.allocate(s, n);
        bump[s.ordinal()] = 0F;
        UiSounds.STAMP.play(1.05F);
    }

    // ------------------------------------------------------------ 術の進み

    private void schools(Ink ink, int from, int to, float x, float y, float w, float h, float a) {
        NinjaData d = data();
        KitSprites k = KitSprites.get();
        School[] all = School.values();
        if (from == 0) {
            heading(ink, Lang.of("gui.ninkai.book.schools.head"), x, y, w, a);
        } else {
            List<Jutsu> every = NkJutsu.REGISTRY.stream().filter(j -> !j.school().secret()).toList();
            long known = every.stream().filter(j -> d.knows(j.id())).count(), top = every.stream().filter(j -> d.masteryStage(j.id()) == Mastery.KAIDEN && d.knows(j.id())).count();
            String sum = Lang.of("gui.ninkai.book.schools.sum", known, every.size(), top);
            ink.text(InkFont.MIDASHI, sum, x + 1F, y + 8F, ink.fit(InkFont.MIDASHI, sum, 9F, w - 2F), Kit.alpha(INK, a));
            KitDraw.divider(ink, x + w / 2F, y + 17F, w, Kit.alpha(0xFF8A6A3C, 0.9F * a), a);
        }
        float row = Math.min(36F, (h - 24F) / Math.max(8, to - from)), yy = y + 22F;
        for (int i = from; i < to; i++) {
            School s = all[i];
            List<Jutsu> l = NkJutsu.bySchool(s);
            int known = 0, sum = 0;
            for (Jutsu j : l) {
                if (!d.knows(j.id())) continue;
                known++;
                sum += d.mastery(j.id());
            }
            float cy = yy + row / 2F, icon = Math.min(20F, row * 0.86F), tx = x + icon + 7F;
            float hot = zone("open/" + s.ordinal(), x, yy, w, row, () -> minecraft.setScreen(new JutsuScrollScreen(s)));
            if (hot > 0F) ink.reveal(hot).center(k.smudge, x + w / 2F, cy, w * 1.03F, row * 1.05F, Kit.alpha(Kit.mix(Kit.rgb(s.main), 0xFFF2E6CC, 0.3F), 0.42F * a));
            KitDraw.schoolIcon(ink, s, x + icon / 2F, cy, icon, hot * 0.6F, a * (l.isEmpty() ? 0.6F : 1F), known > 0);
            String name = Lang.school(s);
            String num = l.isEmpty() ? Lang.of("gui.ninkai.book.schools.blank") : known + " / " + l.size();
            float nw = ink.width(InkFont.MIDASHI, num, 8F);
            ink.textRight(InkFont.MIDASHI, num, x + w, cy - 3.5F, 8F, Kit.alpha(known > 0 ? 0xFFA32A20 : JutsuScrollScreen.INK_FAINT, a));
            ink.text(InkFont.MIDASHI, name, tx, cy - 3.5F, ink.fit(InkFont.MIDASHI, name, 9.5F, x + w - nw - 4F - tx), Kit.alpha(l.isEmpty() ? JutsuScrollScreen.INK_FAINT : INK, a));
            JutsuSheet.bar(ink, tx, cy + 3F, x + w - tx, 4F, known == 0 ? 0F : sum / (float) (Mastery.MAX * l.size()), Kit.rgb(s.main), a);
            for (int n = 0; n < l.size() && l.size() <= 12; n++) {
                // 習得した数だけ、棒の上に墨の点を打つ
                float bx = tx + (x + w - tx) * (n + 0.5F) / l.size();
                ink.center(k.dot, bx, cy + 5F, n < known ? 3.4F : 2F, n < known ? 3.4F : 2F, Kit.alpha(n < known ? INK : 0xFF8F7F66, (n < known ? 0.85F : 0.5F) * a));
            }
            yy += row;
        }
    }

    // ------------------------------------------------------------ 読み物

    private void build(Ink ink, float w, float h) {
        StringBuilder keys = new StringBuilder();
        for (KeyMapping m : NinjaKeys.all()) keys.append(KeyLabels.of(m.getName(), "")).append(',');
        String now = (int) w + "x" + (int) h + "/" + Flow.SIZE + "/" + Kit.epoch() + keys;
        if (now.equals(built)) return;
        built = now;
        guide = Guide.guide(ink, w, h);
        beta = Guide.beta(ink, w, h);
    }

    private void page(Ink ink, List<Doc.Page> pages, int index, float x, float y, float w, float h, float a) {
        if (index < 0 || index >= pages.size()) return;
        pages.get(index).draw(this, ink, x, y, w, a);
        ink.textCenter(InkFont.MIDASHI, "— " + (index + 1) + " —", x + w / 2F, y + h, 6.5F, Kit.alpha(DIM, 0.9F * a));
    }

    private void index(Ink ink, float x, float y, float w, float h, float a) {
        heading(ink, Lang.of("gui.ninkai.guide.index"), x, y, w, a);
        float row = Math.min(24F, (h - 26F) / Guide.TOPICS.length), yy = y + 23F;
        for (int i = 0; i < Guide.TOPICS.length; i++) {
            int at = i;
            int where = 0;
            for (int n = 0; n < guide.size(); n++) if (guide.get(n).topics().contains(i)) where = n;
            int to = (where + 1) / 2;
            float hot = zone("topic/" + i, x, yy, w, row, () -> go(to)), cy = yy + row / 2F;
            String s = Lang.of("gui.ninkai.guide." + Guide.TOPICS[at]), num = Integer.toString(where + 1);
            KitDraw.roundSeal(ink, Integer.toString(i + 1), x + 6F, cy, Math.min(12F, row * 0.7F), Kit.mix(0xFF4A434A, Kit.SHU, 0.3F + 0.7F * hot), a);
            float tw = ink.text(InkFont.MIDASHI, s, x + 17F, cy, ink.fit(InkFont.MIDASHI, s, 9.5F, w - 36F), Kit.alpha(INK, a));
            ink.textRight(InkFont.MIDASHI, num, x + w, cy, 8F, Kit.alpha(DIM, a));
            float dx = x + 17F + tw + 5F, end = x + w - 13F;
            for (; dx < end; dx += 4F) ink.fill(dx, cy + 2.5F, 1.2F, ink.px(), Kit.alpha(0xFF9C8460, 0.8F * a));
            if (hot > 0F) ink.reveal(Motion.smooth(hot)).draw(KitSprites.get().line, x + 14F, cy + 4F, tw + 8F, 3F, Kit.alpha(Kit.SHU, 0.9F * a));
            yy += row;
        }
    }

    private void turns(Ink ink, float lx, float rx, float y, float w, float h, float a) {
        KitSprites k = KitSprites.get();
        int s = spread();
        if (s > 0) {
            float hot = zone("prev", lx - 6F, y + h - 7F, 24F, 14F, () -> go(s - 1));
            ink.rotated(k.chevron, lx + 4F - hot * 2F, y + h, 10F, 7F, -90F, Kit.alpha(Kit.mix(DIM, Kit.SHU, hot), a));
        }
        if (s < spreads() - 1) {
            float hot = zone("next", rx + w - 18F, y + h - 7F, 24F, 14F, () -> go(s + 1));
            ink.rotated(k.chevron, rx + w - 4F + hot * 2F, y + h, 10F, 7F, 90F, Kit.alpha(Kit.mix(DIM, Kit.SHU, hot), a));
        }
    }

    // ------------------------------------------------------------ 入力

    @Override
    protected boolean pressed(int key, int scan) {
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP -> go(spread() - 1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN -> go(spread() + 1);
            case GLFW.GLFW_KEY_UP -> open(Chapter.values()[Math.max(0, chapter.ordinal() - 1)]);
            case GLFW.GLFW_KEY_DOWN -> open(Chapter.values()[Math.min(Chapter.values().length - 1, chapter.ordinal() + 1)]);
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        go(spread() + (dy < 0 ? 1 : -1));
        return true;
    }
}
