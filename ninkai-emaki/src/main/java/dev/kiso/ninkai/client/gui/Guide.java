package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Ink;
import java.util.List;

/** 手引きと「ベータ版について」の中身。文は言語ファイル gui.ninkai.guide.* / gui.ninkai.beta.* にある。 */
final class Guide {
    static final String[] TOPICS = {"start", "cast", "weave", "guard", "clash", "kamae", "move", "combo", "scroll", "craft", "keys"};

    private Guide() {}

    private static String t(String key) {
        return Lang.of("gui.ninkai." + key);
    }

    static List<Doc.Page> guide(Ink ink, float w, float h) {
        Doc d = new Doc(ink, w, h);
        for (int i = 0; i < TOPICS.length; i++) {
            String id = "guide." + TOPICS[i];
            if (TOPICS[i].equals("keys")) d.turn();
            d.topic(i, t(id));
            if (!TOPICS[i].equals("craft") && !TOPICS[i].equals("kamae") && !TOPICS[i].equals("keys")) d.figure(TOPICS[i]);
            switch (TOPICS[i]) {
                case "craft" -> {
                    d.para(t(id + ".1"));
                    d.recipes("kunai", "shuriken", "washi", "sumi", "aranawa", "kaginawa", "kemuridama", "makibishi", "bakufu", "hyourougan", "houtai", "migawari_fuda");
                    d.head(t(id + ".h2"));
                    d.para(t(id + ".2"));
                    d.recipes("shinobi_no_sho", "kannoushi", "fude", "hakushi_makimono");
                }
                case "combo" -> {
                    body(d, id);
                    d.head(t(id + ".wheel"));
                    d.wheel();
                    d.para(t(id + ".wheel.1"));
                }
                case "clash" -> {
                    body(d, id);
                    d.recipes("uchikomi_mokujin");
                }
                default -> body(d, id);
            }
        }
        return d.pages();
    }

    /** .1 .2 … を順に。.hN があればその前に小見出し。「・」で始まる文は箇条書き */
    private static void body(Doc d, String id) {
        for (int n = 1; Lang.has("gui.ninkai." + id + "." + n); n++) {
            if (Lang.has("gui.ninkai." + id + ".h" + n)) d.head(t(id + ".h" + n));
            String s = t(id + "." + n);
            if (s.startsWith("・")) d.dot(s.substring(1));
            else d.para(s);
        }
    }

    static List<Doc.Page> beta(Ink ink, float w, float h) {
        Doc d = new Doc(ink, w, h);
        String[] parts = {"in", "next", "note"};
        for (int i = 0; i < parts.length; i++) {
            d.topic(i, t("beta." + parts[i]));
            body(d, "beta." + parts[i]);
        }
        return d.pages();
    }
}
