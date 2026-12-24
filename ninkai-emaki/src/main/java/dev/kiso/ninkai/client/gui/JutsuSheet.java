package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import dev.kiso.ninkai.client.gui.kit.KitSprites;
import dev.kiso.ninkai.client.gui.kit.KeyLabels;
import dev.kiso.ninkai.client.gui.kit.Motion;
import dev.kiso.ninkai.client.gui.kit.UiSounds;
import dev.kiso.ninkai.client.input.ManualWeave;
import dev.kiso.ninkai.combat.Element;
import dev.kiso.ninkai.jutsu.CastType;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.JutsuMath;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** 術ひとつの詳しい札。中身は上から順に組み、長ければ札の中だけを送る。 */
final class JutsuSheet {
    private static final int INK = JutsuScrollScreen.INK, DIM = JutsuScrollScreen.INK_DIM;

    /** 上から積む1段。draw の y は段の上端 */
    private interface Row {
        void draw(Ink ink, float x, float y, float w, float a);
    }

    private record Item(float h, Row row) {}

    final Jutsu jutsu;
    final String signature;
    float scroll;
    private float target;
    private final List<Item> rows = new ArrayList<>();
    private float content;
    private float px, py, pw, ph, room;
    private final Mannequin doll;
    private NkScreen screen;
    private float age;
    /** 試し結び: ここまで正しく結んだ数と、最後に触ってからの秒数 */
    private int tried;
    private boolean missed;
    private float triedAge = 9F;

    JutsuSheet(Ink ink, Jutsu j, float width, String signature, float scroll, Mannequin doll) {
        this.doll = doll;
        this.jutsu = j;
        this.signature = signature;
        this.scroll = target = scroll;
        build(ink, width - 24F);
        for (Item i : rows) content += i.h;
    }

    /** これが変わったら組み直す */
    static String signature(Jutsu j, float w) {
        LocalPlayer p = Minecraft.getInstance().player;
        NinjaData d = NinjaData.of(p);
        return j.id() + "|" + (int) w + "|" + Flow.SIZE + "|" + Kit.epoch() + "|" + d.knows(j.id()) + "|" + d.mastery(j.id()) + "|" + d.level + "|"
            + Math.round(JutsuMath.cost(p, j)) + "|" + KeyLabels.of(Lang.key(j.school()), "") + KeyLabels.of("key.use", "") + KeyLabels.of("key.ninkai.weave", "");
    }

    static void paper(Ink ink, float x, float y, float w, float h) {
        // 絵の外側18画素ほどは落ち影
        Art.nine(ink, "sheet", x - 3F, y - 3F, w + 7F, h + 7F, 1152F, 640F, 56F, 0.25F, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------ 組む

    private void build(Ink ink, float w) {
        LocalPlayer p = Minecraft.getInstance().player;
        NinjaData d = NinjaData.of(p);
        boolean known = d.knows(jutsu.id());
        School s = jutsu.school();

        if (!known) learn(ink, w, d);
        para(ink, w, jutsu.description().getString(), INK);
        gap(3F);

        head(known ? "gui.ninkai.sheet.use" : "gui.ninkai.sheet.use_later");
        CastType type = jutsu.castType();
        String how = Lang.of("gui.ninkai.use." + type.name().toLowerCase(java.util.Locale.ROOT)).replace("{school}", "{" + Lang.key(s) + "}");
        para(ink, w, how, INK);
        Jutsu.FollowUp f = jutsu.followUp();
        if (f != null) para(ink, w, Lang.of("gui.ninkai.use.follow", Lang.of(f.langKey())), INK);
        gap(3F);

        signs(ink, w);
        numbers(w, p, type);
        matchup(ink, w, s);
        if (known) mastery(w, d);
    }

    private void head(String key) {
        String t = Lang.of(key);
        rows.add(new Item(12F, (ink, x, y, w, a) -> {
            KitSprites k = KitSprites.get();
            ink.draw(k.tick, x - 1F, y + 1.5F, 7F, 7F, Kit.alpha(Kit.SHU, a));
            float tw = ink.text(InkFont.MIDASHI, t, x + 8F, y + 5F, 8.5F, Kit.alpha(0xFF7A2A20, a));
            ink.fill(x + tw + 12F, y + 5.5F, w - tw - 12F, ink.px(), Kit.alpha(0xFFB39C78, 0.8F * a));
        }));
    }

    private void gap(float h) {
        rows.add(new Item(h, (ink, x, y, w, a) -> {}));
    }

    private void para(Ink ink, float w, String text, int color) {
        for (Flow.Line l : Flow.wrap(ink, text, w)) rows.add(new Item(Flow.LINE, (i, x, y, ww, a) -> l.draw(i, x, y + 5.5F, color, a)));
    }

    /** 印と構え。左の小窓で手本の人形が演じ、右に印の並び（上に漢字、下に手動で結ぶ時のキー） */
    private void signs(Ink ink, float w) {
        List<HandSign> signs = jutsu.signs();
        head(signs.isEmpty() ? "gui.ninkai.sheet.pose" : "gui.ninkai.sheet.signs");
        float fw = Math.min(64F, w * 0.36F), gap = 7F, room = w - fw - gap;
        int per = Math.max(3, Math.min(signs.size() <= 4 ? 4 : signs.size() <= 6 && room > 88F ? 3 : 4, (int) (room / 17F)));
        float step = Math.min(24F, room / per), box = Math.min(18F, step * 0.84F), line = box + 11F;
        List<Flow.Line> text = Flow.wrap(ink, Lang.of(signs.isEmpty() ? "gui.ninkai.use.signless" : "gui.ninkai.use.weave"), room);
        int lines = (signs.size() + per - 1) / per;
        float below = lines * line + (lines > 0 ? 2F : 0F), high = Math.max(76F, below + text.size() * Flow.LINE);
        School s = jutsu.school();
        rows.add(new Item(high + 4F, (i, x, y, ww, a) -> {
            KitSprites k = KitSprites.get();
            i.fill(x, y, fw, high, Kit.alpha(0xFFF9F1DE, 0.75F * a));
            float sh = Math.min(high, fw * 0.8F), su = fw / (sh * 1024F / 384F);
            Art.draw(i, "scene/" + s.getSerializedName(), x, y + high - sh, fw, sh, 0F, 0F, Math.min(1F, su), 1F, Kit.alpha(0x9CFFFFFF, a));
            i.center(k.enso, x + fw / 2F, y + high / 2F, fw * 1.02F, fw * 1.02F, Kit.alpha(INK, 0.20F * a));
            screen.clip(i, x + 0.8F, y + 0.8F, fw - 1.6F, high - 1.6F);
            if (a > 0.5F) doll.draw(i, jutsu, trying(), x, y, fw, high);
            screen.unclip(i);
            BookScreen.frame(i, x, y, fw, high, a);
            int now = tried > 0 ? -1 : Mannequin.sign(jutsu, age);
            float flash = 1F - Motion.span(triedAge, 0F, 0.5F), bad = missed ? flash : 0F;
            for (int n = 0; n < signs.size(); n++) {
                boolean last = n == signs.size() - 1;
                float cx = x + fw + gap + box / 2F + n % per * step, cy = y + box / 2F + 0.5F + n / per * line;
                boolean done = n < tried;
                float light = done ? 0.40F + (n == tried - 1 || tried == signs.size() ? 0.45F * flash : 0F) : n == now ? 0.55F : 0F;
                if (light > 0F) i.center(k.glow, cx, cy, box * 2.3F, box * 2.3F, Kit.alpha(done ? Kit.KIN_BRIGHT : Kit.SHU_BRIGHT, light * a));
                if (bad > 0F) cx += (float) Math.sin(triedAge * 60F) * 1.5F * bad;
                float z = n == now ? box * 1.10F : done && n == tried - 1 ? box * (1F + 0.25F * flash) : box;
                i.center(last ? k.sealRound : k.beadRing, cx, cy, z, z, Kit.alpha(last ? Kit.SHU : 0xFF4A434A, a));
                i.textCenter(InkFont.FUDE, signs.get(n).kanji, cx, cy, z * 0.66F, Kit.alpha(last ? 0xFFF9EFD9 : INK, a));
                String key = ManualWeave.keyLabel(signs.get(n)).getString();
                i.textCenter(InkFont.MIDASHI, key, cx, cy + box / 2F + 5F, i.fit(InkFont.MIDASHI, key, 7.5F, step - 2F), Kit.alpha(done ? 0xFFA32A20 : DIM, a));
                if (!last && n % per < per - 1) i.rotated(k.chevron, cx + step / 2F, cy, 5.5F, 4F, 90F, Kit.alpha(0xFFB39C78, a));
            }
            float ty = y + below + 5.5F;
            for (Flow.Line l : text) {
                l.draw(i, x + fw + gap, ty, DIM, a);
                ty += Flow.LINE;
            }
        }));
        gap(1F);
    }

    /** 人形に見せる時刻。試し結びの間は、最後に結んだ印で待つ */
    private float trying() {
        int n = jutsu.signs().size();
        if (tried == 0) return age;
        return tried < n ? (tried - 0.5F) * Mannequin.SIGN : n * Mannequin.SIGN + Math.min(triedAge, Mannequin.length(jutsu) - n * Mannequin.SIGN - 0.02F);
    }

    /** 試し結び。印のキーを順に押すと灯っていき、揃えば人形が術の構えを取る */
    void practise(HandSign sign) {
        List<HandSign> signs = jutsu.signs();
        if (signs.isEmpty()) return;
        if (tried == signs.size()) tried = 0;
        triedAge = 0F;
        missed = signs.get(tried) != sign;
        if (missed) {
            tried = 0;
            UiSounds.DENY.play();
            return;
        }
        tried++;
        if (tried == signs.size()) UiSounds.READY.play();
        else UiSounds.SELECT.play(0.9F + 0.08F * tried);
    }

    private void numbers(float w, LocalPlayer p, CastType type) {
        head("gui.ninkai.sheet.numbers");
        List<String[]> cells = new ArrayList<>();
        cells.add(new String[] {"gui.ninkai.sheet.chakra", Integer.toString(Math.round(JutsuMath.cost(p, jutsu)))});
        if (jutsu.upkeepPerSecond() > 0F) cells.add(new String[] {"gui.ninkai.sheet.upkeep", Integer.toString(Math.round(JutsuMath.upkeepPerTick(p, jutsu) * 20F))});
        cells.add(new String[] {"gui.ninkai.sheet.cooldown", seconds(Math.round(JutsuMath.compute(p, jutsu, false).cooldown))});
        if (type == CastType.CHARGE) cells.add(new String[] {"gui.ninkai.sheet.charge", seconds(jutsu.maxChargeTicks())});
        if (type == CastType.CHANNEL) cells.add(new String[] {"gui.ninkai.sheet.hold", seconds(jutsu.maxChannelTicks())});
        rows.add(new Item(23F, (ink, x, y, ww, a) -> {
            float cw = ww / cells.size();
            for (int i = 0; i < cells.size(); i++) {
                float cx = x + cw * i;
                if (i > 0) ink.fill(cx - 2F, y + 2F, ink.px(), 17F, Kit.alpha(0xFFB39C78, 0.7F * a));
                String label = Lang.of(cells.get(i)[0]);
                ink.text(InkFont.MIDASHI, label, cx + 1F, y + 4F, ink.fit(InkFont.MIDASHI, label, 6.5F, cw - 6F), Kit.alpha(DIM, a));
                ink.text(InkFont.MIDASHI, cells.get(i)[1], cx + 1F, y + 14F, ink.fit(InkFont.MIDASHI, cells.get(i)[1], 11F, cw - 6F), Kit.alpha(INK, a));
            }
        }));
    }

    static String seconds(int ticks) {
        float s = ticks / 20F;
        return (s == (int) s ? Integer.toString((int) s) : String.format(java.util.Locale.ROOT, "%.1f", s)) + Lang.of("hud.ninkai.seconds");
    }

    private void matchup(Ink ink, float w, School s) {
        Element e = Element.of(s);
        if (e == Element.NONE) return;
        Element strong = e.beats(), weak = Element.NONE;
        for (Element o : Element.values()) if (o != Element.NONE && o.beats() == e) weak = o;
        School a1 = emblem(strong), a2 = emblem(weak);
        head("gui.ninkai.sheet.match");
        rows.add(new Item(17F, (i, x, y, ww, a) -> {
            float half = ww / 2F;
            pair(i, a1, Lang.of("gui.ninkai.sheet.strong"), x, y + 7.5F, half - 3F, 0xFF7A2A20, a);
            pair(i, a2, Lang.of("gui.ninkai.sheet.weak"), x + half, y + 7.5F, half - 3F, DIM, a);
        }));
    }

    private static void pair(Ink ink, School s, String text, float x, float cy, float w, int color, float a) {
        KitDraw.schoolIcon(ink, s, x + 7F, cy, 13F, 0F, a, true);
        ink.text(InkFont.MIDASHI, text, x + 17F, cy, ink.fit(InkFont.MIDASHI, text, 8F, w - 17F), Kit.alpha(color, a));
    }

    private static School emblem(Element e) {
        return switch (e) {
            case FIRE -> School.KATON;
            case WIND -> School.FUTON;
            case LIGHTNING -> School.RAITON;
            case EARTH -> School.DOTON;
            default -> School.SUITON;
        };
    }

    private void mastery(float w, NinjaData d) {
        int value = d.mastery(jutsu.id());
        Mastery stage = Mastery.of(value);
        head("gui.ninkai.sheet.mastery");
        rows.add(new Item(17F, (ink, x, y, ww, a) -> {
            String name = stage.displayName().getString();
            float nw = ink.text(InkFont.FUDE, name, x + 1F, y + 7F, 12F, Kit.alpha(INK, a)) + 7F;
            String num = value + " / " + Mastery.MAX;
            float right = ink.width(InkFont.MIDASHI, num, 7F);
            ink.textRight(InkFont.MIDASHI, num, x + ww, y + 7F, 7F, Kit.alpha(DIM, a));
            bar(ink, x + nw, y + 5F, ww - nw - right - 5F, 5F, value / (float) Mastery.MAX, Kit.rgb(jutsu.school().main), a);
        }));
    }

    /** 紙の上の筆の棒（薄墨の地に色） */
    static void bar(Ink ink, float x, float y, float w, float h, float v, int color, float a) {
        KitSprites k = KitSprites.get();
        ink.draw(k.bar, x, y, w, h, Kit.alpha(0xFFB7A88C, 0.55F * a));
        if (v > 0.002F) ink.reveal(0F, Math.max(0.03F, v), v >= 0.999F ? 0 : 14).draw(k.bar, x, y, w, h, Kit.alpha(Kit.mix(color, 0xFF5A1F18, 0.28F), a));
    }

    /** 未習得: 要る忍レベルと、巻物の見つかる所 */
    private void learn(Ink ink, float w, NinjaData d) {
        head("gui.ninkai.sheet.learn");
        boolean ready = d.level >= jutsu.rank().level;
        String need = Lang.of(ready ? "gui.ninkai.learn.ready" : "gui.ninkai.learn.level", jutsu.rank().level, d.level);
        para(ink, w, need, ready ? INK : 0xFFA32A20);
        para(ink, w, Lang.of("gui.ninkai.find." + jutsu.school().getSerializedName()), INK);
        gap(3F);
    }

    // ------------------------------------------------------------ 描く

    void draw(NkScreen screen, Ink ink, float x, float y, float w, float h, float age, float stamped) {
        this.screen = screen;
        this.age = age;
        triedAge += screen.dt;
        if (tried > 0 && triedAge > (tried == jutsu.signs().size() ? 3F : 5F)) tried = 0;
        px = x;
        py = y;
        pw = w;
        ph = h;
        paper(ink, x, y, w, h);
        LocalPlayer p = Minecraft.getInstance().player;
        boolean known = NinjaData.of(p).knows(jutsu.id());
        School s = jutsu.school();
        Lang.View v = Lang.view(jutsu);
        KitSprites k = KitSprites.get();
        float a = Motion.clamp(age / 0.12F);

        // ---- 見出し
        boolean low = h < 200F; // 低い画面では見出しを詰めて、本文に場所を譲る
        float ic = low ? 28F : 34F, ix = x + 12F + ic / 2F, iy = y + (low ? 9F : 11F) + ic / 2F, tx = ix + ic / 2F + 7F, right = x + w - 12F;
        ink.reveal(Motion.outCubic(age / 0.3F)).center(k.splashWide, x + w * 0.55F, iy + 1F, w * 0.86F, 32F, Kit.alpha(Kit.mix(Kit.rgb(s.main), 0xFFF2E6CC, 0.2F), 0.26F * a));
        if (known) KitDraw.jutsuIcon(ink, v.icon, s, ix, iy, ic, a);
        else JutsuScrollScreen.shadow(ink, v, s, ix, iy, ic, a);
        float rank = low ? 15F : 17F, room0 = right - rank - 6F - tx;
        KitDraw.rank(ink, jutsu.rank(), right - rank / 2F, y + (low ? 9F : 11F) + rank / 2F, rank * Motion.stamp(Motion.clamp(age / 0.2F)), a);
        String small = Lang.school(s) + "　" + Lang.of("rank.ninkai." + jutsu.rank().getSerializedName());
        ink.text(InkFont.MIDASHI, small, tx, y + (low ? 11.5F : 15F), ink.fit(InkFont.MIDASHI, small, low ? 7F : 7.5F, room0), Kit.alpha(DIM, a));
        ink.brush(Motion.clamp(age / 0.22F), 0.12F);
        ink.text(InkFont.FUDE, v.name, tx, y + (low ? 22.5F : 28F), ink.fit(InkFont.FUDE, v.name, low ? 15F : 18F, room0), Kit.alpha(INK, a));
        ink.plain();
        if (v.reading != null) ink.text(InkFont.MIDASHI, v.reading, tx, y + (low ? 34F : 42F), ink.fit(InkFont.MIDASHI, v.reading, low ? 7F : 7.5F, right - tx), Kit.alpha(DIM, a));
        KitDraw.divider(ink, x + w / 2F, y + (low ? 41F : 50F), w - 20F, Kit.alpha(0xFF8A6A3C, 0.9F * a), Motion.outCubic(age / 0.25F));

        // ---- 本文
        float top = y + (low ? 45F : 55F);
        room = y + h - 10F - top;
        target = Math.max(0F, Math.min(content - room, target));
        scroll = Motion.approach(scroll, target, screen.dt, 18F);
        screen.clip(ink, x + 8F, top - 1F, w - 16F, room + 1F);
        float yy = top - scroll;
        int n = 0;
        for (Item i : rows) {
            float in = a * Motion.span(age, 0.04F + n * 0.008F, 0.16F + n * 0.008F);
            if (yy + i.h > top - 2F && yy < top + room + 2F) i.row.draw(ink, x + 12F, yy, w - 24F, in);
            yy += i.h;
            n++;
        }
        ink.flush();
        if (content > room + 1F) {
            if (scroll < content - room - 1F) Art.shade(ink, x + 9F, top + room - 10F, w - 18F, 10F, 0x00EEE4CD, 0xF2EEE4CD);
            if (scroll > 1F) Art.shade(ink, x + 9F, top - 1F, w - 18F, 8F, 0xF2EEE4CD, 0x00EEE4CD);
        }
        screen.unclip(ink);
        if (content > room + 1F) {
            float track = room - 4F, len = Math.max(10F, track * room / content), ty = top + 2F + (track - len) * (scroll / Math.max(1F, content - room));
            ink.fill(right + 4F, top + 2F, 1F, track, Kit.alpha(0xFFB39C78, 0.5F * a));
            ink.fill(right + 3.5F, ty, 2F, len, Kit.alpha(Kit.SHU, 0.85F * a));
        }
    }

    boolean has(float x, float y) {
        return x >= px && y >= py && x < px + pw && y < py + ph;
    }

    /** 送れたら true。端まで来ていても札の上なら true（系統がめくれてしまわないように） */
    boolean scroll(float by) {
        if (content <= room + 1F) return false;
        target -= by * 22F;
        return true;
    }
}
