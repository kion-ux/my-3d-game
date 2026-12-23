package dev.kiso.ninkai.client.gui.kit;

import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.School;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** 部品の描き方。HUD と画面(GUI)の両方がここを使い、見た目を1つに揃える。 */
public final class KitDraw {
    private KitDraw() {}

    // ------------------------------------------------------------ 面

    /** 墨の滲みの面。open=0..1 で縁から染み出すように開く */
    public static void inkPanel(Ink ink, float x, float y, float w, float h, float opacity, float open) {
        ink.reveal(0F, open, 30).slice(KitSprites.get().panelInk, x, y, w, h, Kit.alpha(Kit.SUMI, opacity));
    }

    /** ちぎれた縁の和紙 */
    public static void washi(Ink ink, float x, float y, float w, float h) {
        ink.slice(KitSprites.get().washi, x, y, w, h, 0xFFFFFFFF);
    }

    /** 上下に軸の付いた巻物。open=0..1 で上から下へ開く */
    public static void scroll(Ink ink, float x, float y, float w, float h, float open) {
        KitSprites s = KitSprites.get();
        float hh = 14F + (h - 14F) * Motion.outCubic(open);
        ink.slice(s.washi, x + 6F, y + 3F, w - 12F, hh - 6F, 0xFFFFFFFF);
        ink.slice(s.rod, x, y - 2F, w, 10F, 0xFFFFFFFF);
        ink.slice(s.rod, x, y + hh - 8F, w, 10F, 0xFFFFFFFF);
    }

    /** 中央から両側へ走る区切り線 */
    public static void divider(Ink ink, float cx, float y, float w, int argb, float open) {
        ink.reveal(open).center(KitSprites.get().div, cx, y, w, Math.min(5F, w / 24F + 1F), argb);
    }

    // ------------------------------------------------------------ 棒

    /**
     * 筆の棒。value=0..1。trail は減った直後に残す量（value より大きい時だけ薄く出る）。
     * 右から左へ伸ばすなら mirror=true
     */
    public static void bar(Ink ink, float x, float y, float w, float h, float value, float trail, int argb, boolean mirror) {
        KitSprites s = KitSprites.get();
        int back = Kit.alpha(Kit.SUMI, 0.80F);
        if (mirror) ink.flipped(s.barBg, x - 1.5F, y - h * 0.22F, w + 3F, h * 1.44F, back);
        else ink.draw(s.barBg, x - 1.5F, y - h * 0.22F, w + 3F, h * 1.44F, back);
        if (trail > value + 0.004F) {
            ink.reveal(Math.max(0F, value - 0.01F), trail, 14);
            stroke(ink, s.bar, x, y, w, h, Kit.alpha(Kit.WASHI, 0.75F), mirror);
        }
        if (value > 0.002F) {
            ink.reveal(0F, value, value >= 0.999F ? 0 : 14);
            stroke(ink, s.bar, x, y, w, h, argb, mirror);
        }
    }

    private static void stroke(Ink ink, Sprite s, float x, float y, float w, float h, int argb, boolean mirror) {
        if (mirror) ink.flipped(s, x, y, w, h, argb);
        else ink.draw(s, x, y, w, h, argb);
    }

    // ------------------------------------------------------------ 印章

    /** 等級印 */
    public static void rank(Ink ink, JutsuRank r, float cx, float cy, float size, float alpha) {
        ink.reveal(1F).center(Kit.rank(r), cx, cy, size, size, Kit.alpha(rankColor(r), alpha));
    }

    /** 等級の色。鮮やかすぎる色を朱肉・顔料の色味へ寄せてある（形と文字でも見分けられる） */
    public static int rankColor(JutsuRank r) {
        return switch (r) {
            case E -> 0xFF9A948A;
            case D -> 0xFF6FA35A;
            case C -> 0xFF4A92C4;
            case B -> 0xFF8E67C2;
            case A -> 0xFFD98E2E;
            case S -> 0xFFD2362A;
        };
    }

    /** 丸い朱印に1〜3文字 */
    public static void roundSeal(Ink ink, String text, float cx, float cy, float size, int argb, float alpha) {
        ink.center(KitSprites.get().sealRound, cx, cy, size, size, Kit.alpha(argb, alpha));
        float fs = size * (text.length() <= 1 ? 0.66F : text.length() == 2 ? 0.52F : 0.40F);
        ink.textCenter(text.length() == 1 && text.charAt(0) > 0x2E80 ? InkFont.FUDE : InkFont.MIDASHI, text, cx, cy, fs, Kit.alpha(Kit.WASHI, alpha));
    }

    // ------------------------------------------------------------ 丸アイコン

    /** 系統の紋を入れた丸。selected=0..1 で飾り枠と光が付く */
    public static void schoolIcon(Ink ink, School school, float cx, float cy, float d, float selected, float alpha, boolean known) {
        KitSprites s = KitSprites.get();
        int main = Kit.rgb(school.main);
        if (selected > 0.01F) {
            ink.center(s.glow, cx, cy, d * 2.2F, d * 2.2F, Kit.alpha(main, 0.40F * selected * alpha));
            ink.center(Kit.frame(school), cx, cy, d * 1.4444F, d * 1.4444F, Kit.alpha(main, selected * alpha));
        }
        ink.center(s.disc, cx, cy, d, d, Kit.alpha(Kit.mix(0xFF1C1A22, Kit.rgb(school.dark), 0.25F + 0.35F * selected), (0.80F + 0.15F * selected) * alpha));
        if (selected < 0.99F) ink.center(s.ringThin, cx, cy, d, d, Kit.alpha(known ? Kit.WASHI_DIM : Kit.SUMI_LIGHT, (known ? 0.75F : 0.5F) * (1F - selected) * alpha));
        int c = known ? Kit.mix(main, Kit.rgb(school.bright), 0.12F + 0.2F * selected) : 0xFF8A8690;
        float k = d * (0.64F + 0.03F * selected);
        ink.center(Kit.school(school), cx, cy, k, k, Kit.alpha(c, (known ? 1F : 0.38F) * alpha));
    }

    /** 術のアイコン。画像が無い術は系統の紋で代用する */
    public static void jutsuIcon(Ink ink, @Nullable ResourceLocation tex, School school, float cx, float cy, float d, float alpha) {
        KitSprites s = KitSprites.get();
        ink.center(s.disc, cx, cy, d, d, Kit.alpha(Kit.mix(0xFF1C1A22, Kit.rgb(school.dark), 0.45F), 0.92F * alpha));
        if (tex != null) {
            ink.roundIcon(tex, cx, cy, d * 0.86F, Kit.alpha(0xFFFFFFFF, alpha));
        } else {
            ink.center(Kit.school(school), cx, cy, d * 0.62F, d * 0.62F, Kit.alpha(Kit.mix(Kit.rgb(school.main), Kit.rgb(school.bright), 0.15F), alpha));
        }
        ink.center(s.ringThin, cx, cy, d, d, Kit.alpha(Kit.mix(Kit.rgb(school.main), Kit.WASHI, 0.35F), 0.85F * alpha));
    }

    // ------------------------------------------------------------ キーの札

    /** キーの札の幅（{@link #key} の戻り値と同じ） */
    public static float keyWidth(Ink ink, String label, float h) {
        return Math.max(h * 0.95F, ink.width(InkFont.MIDASHI, label, h * 0.74F) + h * 0.52F);
    }

    /** 文字の札。cy=中心の高さ。戻り値は幅 */
    public static float key(Ink ink, String label, float x, float cy, float h, boolean lit, float alpha) {
        KitSprites s = KitSprites.get();
        float w = keyWidth(ink, label, h);
        ink.slice(lit ? s.keyOn : s.key, x, cy - h / 2F, w, h, Kit.alpha(lit ? Kit.KIN : 0xFF45414E, alpha * (lit ? 1F : 0.95F)), h / 14F);
        ink.textCenter(InkFont.MIDASHI, label, x + w / 2F, cy - h * 0.05F, h * 0.74F, Kit.alpha(lit ? 0xFF2A1E12 : Kit.WASHI, alpha));
        return w;
    }

    /** 割り当て中のキーかマウスの絵。戻り値は幅 */
    public static float binding(Ink ink, String mapping, String fallback, float x, float cy, float h, boolean lit, float alpha) {
        int m = KeyLabels.mouse(mapping);
        return m >= 0 && m <= 2 ? mouse(ink, m, x, cy, h, lit, alpha) : key(ink, KeyLabels.of(mapping, fallback), x, cy, h, lit, alpha);
    }

    /** マウスの絵。button 0=左 1=右 2=中 */
    public static float mouse(Ink ink, int button, float x, float cy, float h, boolean lit, float alpha) {
        KitSprites s = KitSprites.get();
        float d = h * 1.18F;
        ink.draw(button == 0 ? s.mouseL : button == 1 ? s.mouseR : s.mouseM, x - d * 0.12F, cy - d / 2F, d, d, Kit.alpha(lit ? Kit.KIN_BRIGHT : Kit.WASHI, alpha));
        return d * 0.78F;
    }
}
