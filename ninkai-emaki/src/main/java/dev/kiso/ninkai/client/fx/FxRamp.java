package dev.kiso.ninkai.client.fx;

import dev.kiso.ninkai.jutsu.School;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * 色階段。画像の「熱」0..1 を 暗い縁→基調→明るい芯 の色へ引き当てる。
 * 階段はいくつ作ってもよい。画像に積めるのは256段なので、描く時に段を借り、しばらく使われない物から明け渡す。
 * 毎フレーム作らないこと（同じ引数なら同じ物が返る）。
 */
public final class FxRamp {
    private static final Map<String, FxRamp> CACHE = new HashMap<>();
    /** 画像に積まれている階段。番号が画像の段 */
    static final FxRamp[] ROWS = new FxRamp[256];
    /** 地面の模様は前のコマに集めた物を描くので、直前の数コマで使った段は渡さない */
    private static final int KEEP = 4;
    static boolean dirty = true;
    private static long frame;

    /** 白い煙（口寄せ・分身の煙） */
    public static final FxRamp SMOKE = stops(0F, 0x8E8A99, 0.35F, 0xC9C5CC, 0.7F, 0xF1EEE8, 1F, 0xFFFFFF);
    public static final FxRamp DARK_SMOKE = stops(0F, 0x0E0B10, 0.4F, 0x2C262B, 0.75F, 0x5B514F, 1F, 0x8D8079);
    /** 灰階調そのまま。tint で色を付ける素材（塵・葉・紙）用 */
    public static final FxRamp GREY = stops(0F, 0x3A3A3A, 0.5F, 0xB0B0B0, 1F, 0xFFFFFF);
    public static final FxRamp INK = stops(0F, 0x08070B, 0.5F, 0x141318, 0.85F, 0x26242C, 1F, 0x4A4652);
    public static final FxRamp FIRE = stops(0F, 0x2A0604, 0.18F, 0x7A1408, 0.42F, 0xE0400F, 0.65F, 0xFF8A24, 0.84F, 0xFFD877, 1F, 0xFFFFF0);
    /** 青い種火 */
    public static final FxRamp BLUE_FIRE = stops(0F, 0x060A2A, 0.3F, 0x1B3AA8, 0.6F, 0x45A0FF, 0.85F, 0xBFEBFF, 1F, 0xFFFFFF);
    /** 黒い炎（中心は墨、縁だけ青紫） */
    public static final FxRamp BLACK_FIRE = stops(0F, 0x7A66FF, 0.14F, 0x3A2A8C, 0.32F, 0x120C22, 1F, 0x050308);
    public static final FxRamp WATER = stops(0F, 0x0B2F63, 0.35F, 0x1F6FBE, 0.62F, 0x5CBDEB, 0.85F, 0xC9F4FF, 1F, 0xFFFFFF);
    public static final FxRamp LAVA = stops(0F, 0x120607, 0.30F, 0x3A0C06, 0.48F, 0xB32406, 0.68F, 0xFF7A1A, 0.86F, 0xFFD45A, 1F, 0xFFFBD8);
    public static final FxRamp GOLD = stops(0F, 0x3E2408, 0.35F, 0xA8651A, 0.65F, 0xF0B94A, 0.88F, 0xFFECA8, 1F, 0xFFFFFF);
    /** 火花（打撃・鍔迫り合い） */
    public static final FxRamp SPARK = stops(0F, 0x7A1E06, 0.3F, 0xF0701C, 0.6F, 0xFFC04A, 0.85F, 0xFFF2BE, 1F, 0xFFFFFF);
    public static final FxRamp WHITE = stops(0F, 0xD8E2EA, 0.5F, 0xF6FAFF, 1F, 0xFFFFFF);
    public static final FxRamp WIND = stops(0F, 0x4FA596, 0.4F, 0xA9EBDA, 0.75F, 0xEFFFFA, 1F, 0xFFFFFF);
    public static final FxRamp FROST = stops(0F, 0x245A86, 0.35F, 0x7FC6EA, 0.7F, 0xDDF7FF, 1F, 0xFFFFFF);
    public static final FxRamp VERMILION = stops(0F, 0x5E1016, 0.45F, 0xC23A2C, 0.8F, 0xFF9A78, 1F, 0xFFF1DA);

    private int row = -1;
    private long used;
    final int[] table = new int[256];

    private FxRamp() {}

    /** 新しいコマを集めはじめる */
    static void nextFrame() {
        frame++;
    }

    /** 画像の段。載っていなければ、いちばん長く使われていない段を借りる */
    int row() {
        used = frame;
        if (row >= 0) return row;
        int best = -1;
        for (int i = 0; i < ROWS.length; i++) {
            FxRamp r = ROWS[i];
            if (r == null) {
                best = i;
                break;
            }
            if (frame - r.used > KEEP && (best < 0 || r.used < ROWS[best].used)) best = i;
        }
        if (best < 0) return 0; // 一度に256色を超えた時だけ、先頭の段で代用
        if (ROWS[best] != null) ROWS[best].row = -1;
        ROWS[best] = this;
        row = best;
        dirty = true;
        return row;
    }

    /** {@code stops(0F, 0x200000, 0.5F, 0xFF5A1E, 1F, 0xFFFFFF)} — 位置と 0xRRGGBB を交互に */
    public static FxRamp stops(Object... posColor) {
        String key = Arrays.toString(posColor);
        FxRamp r = CACHE.get(key);
        if (r != null) return r;
        r = new FxRamp();
        int n = posColor.length / 2;
        for (int i = 0; i < 256; i++) {
            float t = i / 255F;
            int k = 0;
            while (k < n - 2 && t > pos(posColor, k + 1)) k++;
            float a = pos(posColor, k), b = pos(posColor, k + 1);
            float f = Math.max(0, Math.min(1, (t - a) / Math.max(1e-4F, b - a)));
            f = f * f * (3 - 2 * f) * 0.5F + f * 0.5F;
            r.table[i] = 0xFF000000 | mix((Integer) posColor[k * 2 + 1], (Integer) posColor[k * 2 + 3], f);
        }
        CACHE.put(key, r);
        return r;
    }

    private static float pos(Object[] p, int i) {
        return ((Number) p[i * 2]).floatValue();
    }

    /** 暗→基調→明→白 の標準形 */
    public static FxRamp of(int dark, int main, int bright) {
        return stops(0F, mix(dark, 0x000000, 0.45F), 0.2F, dark, 0.5F, main, 0.8F, bright, 1F, 0xFFFFFF);
    }

    public static FxRamp school(School s) {
        return switch (s) {
            case KATON -> FIRE;
            case SUITON -> WATER;
            case YOTON -> LAVA;
            case HYOTON -> FROST;
            // 影は「光を吸う黒＋紫の縁」。芯に向かって暗くなる
            case EITON -> stops(0F, 0xD9B8FF, 0.12F, 0x8A5CC8, 0.34F, 0x34205A, 0.6F, 0x140C22, 1F, 0x07050C);
            case RAITON -> stops(0F, 0x1A1550, 0.25F, 0x4038B0, 0.5F, 0x7C8CFF, 0.78F, 0xC8D8FF, 1F, 0xFFFFFF);
            case NINPO -> stops(0F, 0x4A4652, 0.35F, 0xA9A294, 0.7F, 0xE9E2D0, 1F, 0xFFFFFF);
            default -> of(s.dark, s.main, s.bright);
        };
    }

    /** 光として使う系統色。影のように暗い階段を持つ系統でも、溜めの玉などは光って見せる */
    public static FxRamp aura(School s) {
        return s == School.EITON || s == School.NINPO ? of(s.dark, s.main, s.bright) : school(s);
    }

    /** 1色から階段を作る（ブロックの色で塵を染める等） */
    public static FxRamp from(int rgb) {
        int q = rgb & 0xF0F0F0; // 細かい違いで段を取り合わないよう丸める
        return stops(0F, mix(q, 0x140F1E, 0.62F), 0.45F, q, 0.8F, mix(q, 0xFFF4DC, 0.35F), 1F, mix(q, 0xFFFFFF, 0.62F));
    }

    public static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int l = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | l;
    }

    /** 階段の色を CPU 側で読む（灯りの色など） */
    public int at(float heat) {
        return table[Math.max(0, Math.min(255, Math.round(heat * 255)))] & 0xFFFFFF;
    }
}
