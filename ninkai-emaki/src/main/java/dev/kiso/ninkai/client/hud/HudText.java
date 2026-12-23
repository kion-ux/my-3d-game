package dev.kiso.ninkai.client.hud;

import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.MipTexture;
import dev.kiso.ninkai.jutsu.Jutsu;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;

/** 毎フレーム文字列を作らないための覚え書き。言語や資源を読み直すと作り直す。 */
final class HudText {
    /** 術1つぶんの表示用の文字と絵 */
    static final class View {
        String name, school, cost, full;
        /** 読み。言語に無ければ null */
        @Nullable String yomi;
        @Nullable ResourceLocation icon;
    }

    private static final Map<String, String> WORDS = new HashMap<>();
    private static final Map<Jutsu, View> VIEWS = new IdentityHashMap<>();
    private static final String[] NUM = new String[1000];
    private static int epoch = -1;

    private HudText() {}

    private static void check() {
        if (epoch == Kit.epoch()) return;
        epoch = Kit.epoch();
        WORDS.clear();
        VIEWS.clear();
    }

    /** 引数の無い文言 */
    static String of(String key) {
        check();
        String s = WORDS.get(key);
        if (s == null) {
            s = I18n.get(key);
            WORDS.put(key, s);
        }
        return s;
    }

    private static String fmtKey = "", fmtText = "";
    private static int fmtArg;

    /** 数字1つ入りの文言。直前と同じなら作り直さない */
    static String format(String key, int arg) {
        check();
        if (arg != fmtArg || !key.equals(fmtKey)) {
            fmtKey = key;
            fmtArg = arg;
            fmtText = I18n.get(key, arg);
        }
        return fmtText;
    }

    /** 文言があればそれ、無ければ null */
    @Nullable
    static String orNull(String key) {
        String s = of(key);
        return s.equals(key) ? null : s;
    }

    static View view(Jutsu j) {
        check();
        View v = VIEWS.get(j);
        if (v == null) {
            v = new View();
            v.name = j.displayName().getString();
            v.school = j.school().displayName().getString();
            v.full = j.fullName().getString();
            String y = j.langKey() + ".yomi";
            v.yomi = I18n.exists(y) ? I18n.get(y) : null;
            v.icon = MipTexture.icon(j.icon());
            VIEWS.put(j, v);
        }
        return v;
    }

    static String num(int n) {
        if (n < 0 || n >= NUM.length) return Integer.toString(n);
        String s = NUM[n];
        return s != null ? s : (NUM[n] = Integer.toString(n));
    }
}
