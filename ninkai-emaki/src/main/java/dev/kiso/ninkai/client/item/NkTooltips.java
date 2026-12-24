package dev.kiso.ninkai.client.item;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.scroll.JutsuScrolls;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.ninja.Mastery;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 忍界の品の説明。言語ファイルに {@code <品のキー>.lore}（ひとこと）と {@code .use} {@code .use2} {@code .use3}（使い方）を書けば自動で付く。
 * 使い方の中の %1$s=使う %2$s=しゃがむ %3$s=攻撃 %4$s=跳ぶ は、いまのキー割り当てに置き換わる。
 */
public final class NkTooltips {
    private static final int LORE = 0xB8A784, USE = 0x93A3B5, KEY = 0xF1D58A, OK = 0x9CC98A, BAD = 0xE0604A, DIM = 0x8A8A92;
    private static final String[] USES = {".use", ".use2", ".use3"};
    private static final int WIDTH = 210;

    private NkTooltips() {}

    static void add(ItemTooltipEvent e) {
        ItemStack stack = e.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals(Ninkai.MOD_ID)) return;
        List<Component> out = new ArrayList<>();
        if (stack.is(NkItems.JUTSU_MAKIMONO.get())) scroll(stack, e.getEntity(), out);
        else describe(stack, out);
        List<Component> tip = e.getToolTip();
        tip.addAll(Math.min(1, tip.size()), out);
    }

    private static void describe(ItemStack stack, List<Component> out) {
        String key = stack.getDescriptionId();
        Language lang = Language.getInstance();
        if (lang.has(key + ".lore")) wrap(Component.translatable(key + ".lore").withStyle(s -> s.withColor(LORE).withItalic(true)), out);
        List<School> two = stack.get(NkComponents.CANDIDATES);
        if (two != null && two.size() >= 2) {
            Component a = school(two.get(0)), b = school(two.get(1));
            wrap(Component.translatable(key + ".pick", a, b).withColor(USE), out);
            wrap(Component.translatable(key + ".pick2", key("key.use"), key("key.sneak"), a, b).withColor(USE), out);
            return;
        }
        for (String u : USES) {
            if (lang.has(key + u)) wrap(Component.translatable(key + u, key("key.use"), key("key.sneak"), key("key.attack"), key("key.jump")).withColor(USE), out);
        }
    }

    private static MutableComponent key(String id) {
        return Component.keybind(id).withColor(KEY);
    }

    public static MutableComponent school(School s) {
        // 忍法の白や影の暗い紫でも読めるよう、基調色と明るい色の間を使う
        return s.displayName().withColor(net.minecraft.util.FastColor.ARGB32.lerp(0.35F, 0xFF000000 | s.main, 0xFF000000 | s.bright) & 0xFFFFFF);
    }

    /** 術・読み・系統・等級・印・条件・熟練 */
    private static void scroll(ItemStack stack, @javax.annotation.Nullable Player viewer, List<Component> out) {
        Jutsu j = JutsuScrolls.jutsu(stack);
        if (j == null) {
            out.add(Component.translatable("tooltip.ninkai.jutsu.blank").withColor(DIM));
            return;
        }
        String yomi = j.langKey() + ".yomi";
        if (Language.getInstance().has(yomi)) out.add(Component.translatable(yomi).withColor(DIM));
        out.add(Component.translatable("tooltip.ninkai.jutsu.kind", school(j.school()), Component.translatable("rank.ninkai." + j.rank().getSerializedName()).withColor(j.rank().color)));
        wrap(j.description().copy().withStyle(s -> s.withColor(LORE)), out);
        MutableComponent signs = Component.empty();
        for (HandSign s : j.signs()) signs.append(signs.getSiblings().isEmpty() ? "" : " ").append(s.displayName());
        if (!j.signs().isEmpty()) out.add(Component.translatable("tooltip.ninkai.jutsu.signs", signs.withColor(0xE9E2D0)).withColor(USE));
        if (viewer == null) return;
        NinjaData d = NinjaData.of(viewer);
        if (d.knows(j.id())) {
            int m = d.mastery(j.id());
            Component stage = Component.translatable("mastery.ninkai." + Mastery.of(m).id);
            out.add(Component.translatable("tooltip.ninkai.jutsu.known", stage, m).withColor(OK));
            out.add(Component.translatable(m >= Mastery.MAX ? "tooltip.ninkai.jutsu.mastered" : "tooltip.ninkai.jutsu.known_read").withColor(USE));
            return;
        }
        boolean able = d.level >= j.rank().level || !CoreRules.of(viewer.level()).levelRequired();
        out.add(able ? Component.translatable("tooltip.ninkai.jutsu.level", j.rank().level).withColor(OK)
            : Component.translatable("tooltip.ninkai.jutsu.level_short", j.rank().level, d.level).withColor(BAD));
        if (able) out.add(Component.translatable("tooltip.ninkai.jutsu.read", key("key.use")).withColor(USE));
    }

    /** 長い文は折り返す（日本語は空白が無くても折れる） */
    private static void wrap(Component text, List<Component> out) {
        Font font = Minecraft.getInstance().font;
        if (font == null || font.width(text) <= WIDTH + 14) {
            out.add(text);
            return;
        }
        if (text.getString().codePoints().anyMatch(ch -> ch >= 0x3040 && ch < 0xA000)) {
            japanese(font, text, out);
            return;
        }
        for (FormattedText line : font.getSplitter().splitLines(text, WIDTH, Style.EMPTY)) {
            MutableComponent c = Component.empty();
            line.visit((style, s) -> {
                c.append(Component.literal(s).withStyle(style));
                return java.util.Optional.empty();
            }, Style.EMPTY);
            out.add(c);
        }
    }

    /** 行の頭に置けない字と、行の尻に置けない字 */
    private static final String NO_HEAD = "。、）」』］・ーっゃゅょぁぃぅぇぉッャュョ＋", NO_TAIL = "「（『［＋";

    /** 和文の折り返し。鍵の名と欧文は切らず、句読点は前の字に付ける */
    private static void japanese(Font font, Component text, List<Component> out) {
        List<MutableComponent> words = new ArrayList<>();
        String[] last = {""};
        text.visit((style, s) -> {
            boolean key = style.getColor() != null && style.getColor().getValue() == KEY;
            for (int i = 0, n; i < s.length(); i += n) {
                n = key ? s.length() : Character.charCount(s.codePointAt(i));
                if (!key && s.charAt(i) < 0x80) while (i + n < s.length() && s.charAt(i + n) < 0x80 && s.charAt(i + n - 1) != ' ') n++;
                String w = s.substring(i, i + n);
                MutableComponent c = Component.literal(w).withStyle(style);
                if (!words.isEmpty() && (NO_HEAD.indexOf(w.charAt(0)) >= 0 || !last[0].isEmpty() && NO_TAIL.indexOf(last[0].charAt(last[0].length() - 1)) >= 0)) words.getLast().append(c);
                else words.add(c);
                last[0] = w;
            }
            return java.util.Optional.empty();
        }, Style.EMPTY);
        MutableComponent line = Component.empty();
        int w = 0, total = font.width(text), rows = (total + WIDTH - 1) / WIDTH;
        // 最後の行に一、二文字だけ残さないよう、行の長さをならす
        int limit = Math.min(WIDTH, total / rows + 16);
        for (MutableComponent c : words) {
            int cw = font.width(c);
            if (w > 0 && w + cw > limit) {
                out.add(line);
                line = Component.empty();
                w = 0;
            }
            line.append(c);
            w += cw;
        }
        out.add(line);
    }
}
