package dev.kiso.ninkai.client.gui;

import dev.kiso.ninkai.client.gui.kit.Ink;
import dev.kiso.ninkai.client.gui.kit.InkFont;
import dev.kiso.ninkai.client.gui.kit.Kit;
import dev.kiso.ninkai.client.gui.kit.KeyLabels;
import dev.kiso.ninkai.client.gui.kit.KitDraw;
import java.util.ArrayList;
import java.util.List;

/**
 * 文の中にキーの札を挟める、折り返しのある文章。
 * <pre>
 * {key.ninkai.guard}  いま割り当てられているキーかマウスの札
 * *強調*              朱の字
 * </pre>
 * 日本語はどこでも、英語は語の切れ目で折る。句読点と閉じ括弧は行頭に置かない。
 */
public final class Flow {
    /** 字・行・札の高さ。1単位が3画素以上ある画面では少し詰めても十分に読める */
    public static float SIZE = 8.8F, LINE = 12F, KEY = 10F;

    static void tune(double pixels) {
        boolean fine = pixels >= 2.9D;
        SIZE = fine ? 7.8F : 8.8F;
        LINE = fine ? 10.6F : 12F;
        KEY = fine ? 9F : 10F;
    }

    private static final String NO_HEAD = "、。，．・：；？！）」』】〉》ーぁぃぅぇぉっゃゅょァィゥェォッャュョ々…,.!?:;)%";
    private static final String NO_TAIL = "（「『【〈《(";

    /** 行の中の一片。mapping があればキー、無ければ文字 */
    public record Piece(float x, String text, boolean key, boolean strong) {}

    public record Line(List<Piece> pieces, float width) {
        public void draw(Ink ink, float x, float y, int argb, float alpha) {
            for (Piece p : pieces) {
                if (p.key) KitDraw.binding(ink, p.text, "?", x + p.x, y, KEY, false, alpha);
                else ink.text(InkFont.MIDASHI, p.text, x + p.x, y, SIZE, Kit.alpha(p.strong ? 0xFFA32A20 : argb, alpha));
            }
        }
    }

    private record Unit(String text, float w, boolean key, boolean strong, boolean space) {}

    private Flow() {}

    static float keyWidth(Ink ink, String mapping, float h) {
        int m = KeyLabels.mouse(mapping);
        return m >= 0 && m <= 2 ? h * 1.18F * 0.78F : KitDraw.keyWidth(ink, KeyLabels.of(mapping, "?"), h);
    }

    public static List<Line> wrap(Ink ink, String text, float max) {
        List<Line> out = new ArrayList<>();
        for (String para : text.split("\n", -1)) {
            List<Line> best = new ArrayList<>();
            para(ink, para, max, best);
            // 最後の行に一、二字だけ落ちるなら、行数を変えずに少し狭く組んで字を送る
            int rows = best.size();
            for (float m = max - 3F; rows > 1 && m > max * 0.7F && best.get(rows - 1).width < SIZE * 2.6F; m -= 3F) {
                List<Line> tight = new ArrayList<>();
                para(ink, para, m, tight);
                if (tight.size() > rows) break;
                best = tight;
            }
            out.addAll(best);
        }
        return out;
    }

    private static void para(Ink ink, String text, float max, List<Line> out) {
        List<Unit> units = units(ink, text);
        List<Unit> row = new ArrayList<>();
        float x = 0F;
        for (int i = 0; i < units.size(); i++) {
            Unit u = units.get(i);
            if (u.space && row.isEmpty()) continue;
            float need = u.w;
            // 次が行頭に置けない字なら、合わせて収まるかを見る
            for (int n = i + 1; n < units.size() && head(units.get(n)); n++) need += units.get(n).w;
            // キーの札は、すぐ後の語と離さない
            if (u.key) for (int n = i + 1; n < units.size(); n++) {
                need += units.get(n).w;
                if (!units.get(n).space) break;
            }
            boolean glued = head(u) && !row.isEmpty();
            if (x + need > max + 0.01F && !row.isEmpty() && !u.space && !glued) {
                Unit carry = null;
                if (row.size() > 1 && tail(row.get(row.size() - 1))) carry = row.remove(row.size() - 1);
                out.add(line(ink, row));
                row.clear();
                x = 0F;
                if (carry != null) {
                    row.add(carry);
                    x = carry.w;
                }
            }
            row.add(u);
            x += u.w;
        }
        out.add(line(ink, row));
    }

    private static boolean head(Unit u) {
        return !u.key && !u.text.isEmpty() && NO_HEAD.indexOf(u.text.charAt(0)) >= 0;
    }

    private static boolean tail(Unit u) {
        return !u.key && !u.text.isEmpty() && NO_TAIL.indexOf(u.text.charAt(u.text.length() - 1)) >= 0;
    }

    private static Line line(Ink ink, List<Unit> row) {
        List<Piece> pieces = new ArrayList<>();
        float x = 0F, start = 0F;
        StringBuilder run = new StringBuilder();
        boolean strong = false;
        for (Unit u : row) {
            if (!run.isEmpty() && (u.key || u.strong != strong)) {
                pieces.add(new Piece(start, run.toString(), false, strong));
                x = start + ink.width(InkFont.MIDASHI, run.toString(), SIZE);
                run.setLength(0);
            }
            if (u.key) {
                pieces.add(new Piece(x + 1.5F, u.text, true, false));
                x += u.w;
                start = x;
            } else {
                if (run.isEmpty()) start = x;
                strong = u.strong;
                run.append(u.text);
            }
        }
        if (!run.isEmpty()) {
            pieces.add(new Piece(start, run.toString(), false, strong));
            x = start + ink.width(InkFont.MIDASHI, run.toString(), SIZE);
        }
        return new Line(pieces, x);
    }

    private static List<Unit> units(Ink ink, String s) {
        List<Unit> out = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        boolean strong = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int close = c == '{' ? s.indexOf('}', i) : -1;
            if (c == '*' || close > 0) {
                word(ink, word, strong, out);
                if (close > 0) {
                    String key = s.substring(i + 1, close);
                    out.add(new Unit(key, keyWidth(ink, key, KEY) + 3F, true, false, false));
                    i = close;
                } else {
                    strong = !strong;
                }
            } else if (c == ' ' || c > 0x2E80) {
                word(ink, word, strong, out);
                out.add(new Unit(String.valueOf(c), ink.width(InkFont.MIDASHI, String.valueOf(c), SIZE), false, strong, c == ' ' || c == '　'));
            } else {
                word.append(c);
            }
        }
        word(ink, word, strong, out);
        return out;
    }

    private static void word(Ink ink, StringBuilder w, boolean strong, List<Unit> out) {
        if (w.isEmpty()) return;
        String s = w.toString();
        w.setLength(0);
        out.add(new Unit(s, ink.width(InkFont.MIDASHI, s, SIZE), false, strong, false));
    }
}
