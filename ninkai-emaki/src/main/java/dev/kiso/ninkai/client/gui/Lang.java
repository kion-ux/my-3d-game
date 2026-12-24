package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.MipTexture;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;

/** 画面の文言の覚え書き。言語や資源を読み直すと作り直す。 */
final class Lang {
    /** 術1つぶんの文字と絵 */
    static final class View {
        String name, romaji;
        /** 読み。日本語なら仮名、ほかの言語ではローマ字。無ければ null */
        @Nullable String reading;
        @Nullable String yomi;
        @Nullable ResourceLocation icon;
    }

    private static final Map<String, String> WORDS = new HashMap<>();
    private static final Map<Jutsu, View> VIEWS = new IdentityHashMap<>();
    private static int epoch = -1;

    private Lang() {}

    private static void check() {
        if (epoch == Kit.epoch()) return;
        epoch = Kit.epoch();
        WORDS.clear();
        VIEWS.clear();
    }

    static String of(String key) {
        check();
        return WORDS.computeIfAbsent(key, I18n::get);
    }

    static String of(String key, Object... args) {
        return I18n.get(key, args);
    }

    static boolean has(String key) {
        return I18n.exists(key);
    }

    static String school(School s) {
        return of("school.ninkai." + s.getSerializedName());
    }

    static String key(School s) {
        return "key.ninkai.school_" + (s.ordinal() + 1);
    }

    /** 漢字・仮名だけの文字列か（縦書きにできるか） */
    static boolean cjk(String s) {
        return !s.isEmpty() && s.chars().allMatch(c -> c > 0x2E80);
    }

    static View view(Jutsu j) {
        check();
        View v = VIEWS.get(j);
        if (v == null) {
            v = new View();
            v.name = j.displayName().getString();
            String path = j.id().getPath();
            StringBuilder b = new StringBuilder();
            for (String w : path.substring(path.indexOf('/') + 1).split("_")) {
                if (!w.isEmpty()) b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
            v.romaji = b.toString();
            String y = j.langKey() + ".yomi";
            v.yomi = I18n.exists(y) && !I18n.get(y).equalsIgnoreCase(v.name) ? I18n.get(y) : null;
            v.reading = v.yomi != null ? v.yomi : v.romaji.equalsIgnoreCase(v.name) ? null : v.romaji;
            v.icon = MipTexture.icon(j.icon());
            VIEWS.put(j, v);
        }
        return v;
    }
}
