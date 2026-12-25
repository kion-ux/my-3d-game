package dev.kiso.ninkai.entity;

import static dev.kiso.ninkai.combat.clash.Quarter.*;

import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Pattern;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * 敵の忍の攻めの型。職能ごとに拍が違い、覚えれば弾き続けられる。
 * 数字は前の当たりからの tick。10 前後の頭 → 走り → ためを置いた締め、の並びを型ごとに変える。
 */
public final class Patterns {
    private static final Map<String, Pattern> ALL = new HashMap<>();

    private Patterns() {}

    private static Beat kesa(int gap, double p) { return Beat.of("uchi_kesa", gap, LEFT_UP, p); }
    private static Beat gyaku(int gap, double p) { return Beat.of("uchi_gyaku", gap, RIGHT_UP, p); }
    private static Beat nagi(int gap, double p) { return Beat.of("uchi_nagi", gap, LEFT_DOWN, p); }
    private static Beat ura(int gap, double p) { return Beat.of("uchi_ura", gap, RIGHT_DOWN, p); }
    private static Beat tame(int gap, double p) { return Beat.of("uchi_tame", gap, RIGHT_UP, p); }
    private static Beat tsuki(int gap, double p) { return Beat.of("uchi_tsuki", gap, LEFT_UP, p, Beat.Kind.THRUST); }
    private static Beat ashi(int gap, double p) { return Beat.of("uchi_ashi", gap, LEFT_DOWN, p, Beat.Kind.SWEEP); }
    private static Beat tsukami(int gap, double p) { return Beat.of("uchi_tsukami", gap, LEFT_UP, p, Beat.Kind.GRAB); }

    private static void add(String name, Beat... beats) {
        ALL.put(name, Pattern.of(name, beats));
    }

    static {
        for (Pattern p : new Pattern[] {Pattern.SANDAN, Pattern.FUTATSU, Pattern.SAMIDARE, Pattern.HAYAGANE, Pattern.YURI, Pattern.HITOTSUKI, Pattern.KARI, Pattern.KARAME}) ALL.put(p.name(), p);
        // 黒縄の下っ端: 「とん、とん」と「とん……とん」。まずこの二つで弾きを覚える
        add("ton_ton", kesa(12, .5), gyaku(8, .55));
        add("ton_machi", kesa(12, .45), tame(16, .8));
        // 影走り: 足音のない三つ打ち。最後だけ半拍早い
        add("kasumi", nagi(8, .3), ura(5, .3), kesa(3, .42));
        add("kasumi_tsuki", ura(8, .3), nagi(5, .3), tsuki(14, .9));
        // 術者: 寄られた時だけの払い
        add("harai", gyaku(10, .4), ura(9, .4));
        // 剛力: 遅くて重い。拍がはっきり空く
        add("iwa", kesa(17, .9), gyaku(15, .9));
        add("iwa_gake", gyaku(16, .8), ashi(18, 1.0));
        add("iwa_dume", kesa(15, .7), tsukami(18, 1.0));
        // 野盗: 荒っぽく、そろわない拍
        add("ara", kesa(9, .5), gyaku(10, .5), kesa(6, .5));
        add("ara_uchi", tame(18, 1.0));
        // 金棒: 大振りの往復。二つ目の後に息が上がる
        add("fune", nagi(18, .95), ura(14, .95));
        add("fune_oroshi", nagi(18, .8), ura(13, .8), tame(20, 1.25));
        // 組頭: 縄をなうような二・三・一
        add("nawa_nai", kesa(9, .32), gyaku(4, .32), nagi(9, .32), ura(4, .32), kesa(4, .32), tame(13, .9));
        add("nawa_tsuki", gyaku(9, .34), kesa(5, .34), tsuki(16, 1.0));
        add("nawa_ashi", ura(9, .34), nagi(5, .34), ashi(15, .85), tame(14, .85));
        // 大将: 太鼓の「どん、どどん、どん」
        add("oodaiko", kesa(13, .6), gyaku(9, .45), kesa(5, .45), tame(15, 1.1));
        add("oodaiko_harai", tame(14, .8), ashi(16, 1.0), kesa(11, .6));
        add("oodaiko_tsukami", gyaku(12, .5), kesa(6, .5), tsukami(17, 1.1));
    }

    @Nullable
    public static Pattern get(String name) {
        return ALL.get(name);
    }
}
