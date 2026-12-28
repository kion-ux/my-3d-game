package dev.kiso.ninkai.entity.yasha.tamao;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 空の式。玉の割れ方、昇る灯籠、逆さ花火の輪の在りかを、サーバーと見せる側が同じ式で解く。
 * どれも「時刻と種」だけで決まり、途中の位置は配らない。
 */
public final class Sora {
    /** 玉の種: 菊 牡丹 柳 蜂 龍勢（矢） 鼠 尺玉 四尺玉 */
    public static final int KIKU = 0, BOTAN = 1, YANAGI = 2, HACHI = 3, YA = 4, NEZUMI = 5, SHAKU = 6, YONSHAKU = 7;
    /** 種ごとの、割れた時の広さ。牡丹は {@link #BOTAN_NAKA} より内が空いている */
    public static final double[] HIRO = {4.2, 5.2, 3.4, 7.0, 1.6, 1.3, 6.2, 9.0};
    public static final double BOTAN_NAKA = 2.1;
    /** 柳の火の粉が残る長さ・蜂の走る長さと数 */
    public static final int YANAGI_NAGA = 80, HACHI_NAGA = 26, HACHI_KAZU = 9;

    /** 蜂の i 匹目が、割れてから t tick 後にいる所（中心から） */
    public static Vec3 hachi(int seed, int i, double t) {
        double a = i * Math.PI * 2 / HACHI_KAZU + (seed & 63) * 0.1, u = Math.min(1, t / HACHI_NAGA), r = HIRO[HACHI] * (1 - (1 - u) * (1 - u));
        double w = Math.sin(t * 0.55 + i * 2.1 + seed) * 0.42 * Math.min(1, t / 6);
        return new Vec3(Math.cos(a + w) * r, 0.35 + 0.30 * Math.abs(Math.sin(t * 0.5 + i)), Math.sin(a + w) * r);
    }

    // ------------------------------------------------------------ 昇り灯籠

    /** 灯籠の数・昇りきる高さ・一tickに昇る高さ・上に乗れる広さの半分 */
    public static final int TOUROU = 34;
    public static final double TAKE = 17, NOBORU = 0.074, NORU = 1.05;
    /** 天の玉の高さ */
    public static final double TEN = 14.2;

    /** i 番目の灯籠の、上の面の真ん中。t は昇りはじめてからの tick。下から順に灯り、ひと巡りするとまた地から昇る */
    public static Vec3 tourou(Vec3 c, int i, double t) {
        double h = i * TAKE / TOUROU + NOBORU * t, n = Math.floor(h / TAKE);
        h -= n * TAKE;
        double g = (i + n * 7) * 0.6180339887, r = (2.6 + 5.2 * (g - Math.floor(g))) * (1 - 0.42 * h / TAKE), a = (i + n * 3) * 2.399963 + t * 0.0016;
        return c.add(Math.cos(a) * r, h - 0.4, Math.sin(a) * r);
    }

    // ------------------------------------------------------------ 逆さ花火

    /** 連れて行かれる高さ・一tickに落ちる長さ・花の層の数・一番上の層までの間・層と層の間 */
    public static final double TAKASA = 42, OCHIRU = 0.205, SOU_HAJIME = 8, SOU_AIDA = 5.2;
    public static final int SOU = 6;
    /** 花の輪の空いた所の広さ・花の広さ・舵で一tickに進める長さ */
    public static final double ANA = 3.0, HANA = 12, KAJI = 0.38;
    /** 底で凧の待つ高さ・そこへ打ち込める幅 */
    public static final double SOKO = 5.0;

    /** 層 k の高さ（地から） */
    public static double sou(int k) {
        return TAKASA - SOU_HAJIME - SOU_AIDA * k;
    }

    /** 層 k の、花の空いた所（場の真ん中から）。隣の層とは、舵で届く所にしかない */
    public static Vec3 ana(int seed, int k) {
        RandomSource r = RandomSource.create(seed * 7919L + 13);
        double x = 0, z = 0;
        for (int i = 0; i <= k; i++) {
            float a = r.nextFloat() * Mth.TWO_PI;
            double d = 3.6 + r.nextDouble() * 2.6, nx = x + Math.cos(a) * d, nz = z + Math.sin(a) * d;
            if (nx * nx + nz * nz > 49) {
                nx = x - Math.cos(a) * d;
                nz = z - Math.sin(a) * d;
            }
            double l = Math.sqrt(nx * nx + nz * nz);
            if (l > 7.5) {
                nx *= 7.5 / l;
                nz *= 7.5 / l;
            }
            x = nx;
            z = nz;
        }
        return new Vec3(x, 0, z);
    }

    // ------------------------------------------------------------ 乱れ筒

    /** 筒の一本。shiro=揚げ薬（乗れば空へ） due=火を噴く時 */
    public record Tsutsu(Vec3 at, boolean shiro, int due) {}

    /** 筒の並ぶ度数・一度の長さ・並んでから白が噴くまで・赤が噴くまで・赤の広さ・白の広さ */
    public static final int TSUTSU_DO = 3, TSUTSU_AIDA = 58, TSUTSU_SHIRO = 32, TSUTSU_AKA = 44;
    public static final double AKA_HIRO = 1.75, SHIRO_HIRO = 1.35;

    /**
     * 相手の足元を真ん中に、三重の輪に筒を並べる。白は二本だけで、必ず三歩から六歩の所にある。
     * 立っている所は、必ず赤
     */
    public static List<Tsutsu> tsutsu(int seed, int n, Vec3 c) {
        RandomSource r = RandomSource.create(seed * 31L + n);
        List<Tsutsu> l = new ArrayList<>();
        float turn = r.nextFloat() * Mth.TWO_PI;
        int w1 = r.nextInt(6), w2 = 6 + (w1 * 2 + 5 + r.nextInt(3)) % 12;
        int due = n * TSUTSU_AIDA;
        l.add(new Tsutsu(c, false, due + TSUTSU_AKA));
        for (int i = 0; i < 18; i++) {
            int ring = i < 6 ? 0 : 1, k = i < 6 ? i : i - 6, m = i < 6 ? 6 : 12;
            double a = turn + k * Math.PI * 2 / m + ring * 0.26, d = ring == 0 ? 3.1 : 6.1;
            boolean w = i == w1 || i == w2;
            l.add(new Tsutsu(c.add(Math.cos(a) * d, 0, Math.sin(a) * d), w, due + (w ? TSUTSU_SHIRO : TSUTSU_AKA + ring * 3 + k % 3)));
        }
        return l;
    }

    // ------------------------------------------------------------ 滝仕掛け

    /** 火の滝の縄。yaw=進む向き take=縄の高さ due=動き出す時 */
    public record Taki(float yaw, double take, int due) {}

    /** 縄の半分の長さ・動き出す所（真ん中から）・一tickに進む長さ・横切る長さ・当たりの厚さ */
    public static final double TAKI_HABA = 12, TAKI_TOKU = 12, TAKI_HAYASA = 0.30, TAKI_ATSU = 0.55;
    public static final int TAKI_NAGA = (int) (TAKI_TOKU * 2 / TAKI_HAYASA);

    /** 三度。初めは一本、次は横から、終いは二本が十字に来る。どれも縄の上は空いている */
    public static List<Taki> taki(int seed, float yaw, int from) {
        int s = (seed & 1) == 0 ? 1 : -1;
        return List.of(new Taki(yaw, 2.5, from), new Taki(yaw + 90 * s, 2.9, from + 58), new Taki(yaw + 180, 2.5, from + 122), new Taki(yaw - 90 * s, 2.5, from + 122));
    }

    // ------------------------------------------------------------ 線香花火

    /** 別れの線香花火: 火を点ける・蕾・牡丹・松葉・柳・散り菊・玉が落ちる */
    public static final int SENKOU_TOMOSU = 74, SENKOU_BOTAN = 108, SENKOU_MATSUBA = 148, SENKOU_YANAGI = 200, SENKOU_CHIRU = 244, SENKOU_OWARI = 292;

    private Sora() {}
}
