package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.entity.yasha.Yasha;

/**
 * 大鐘坊の拍。世界の時刻だけから決まるので、サーバーも見ている者も同じ拍を数える。
 * 打ち・輪・太鼓・石畳・落ち葉、この戦いの動く物はすべてここに乗る。
 */
public final class Hyoushi {
    /** 最後の一打の拍。数えられるように、ゆっくり */
    public static final int SAIGO = 24;

    private Hyoushi() {}

    /** 一拍の長さ。半分も割り切れるよう、必ず偶数 */
    public static int period(Yasha y) {
        return (y.phase() <= 1 ? 28 : y.phase() == 2 ? 24 : 20) - (y.serious() ? 2 : 0);
    }

    /** 拍の頭から何 tick 経ったか */
    public static int in(long now, int step) {
        return (int) Math.floorMod(now, (long) step);
    }

    /** いちばん近い拍の頭からのずれ。負なら早い */
    public static int off(long now, int step) {
        int i = in(now, step);
        return i > step / 2 ? i - step : i;
    }

    /** now から least tick 以上先にある、最初の拍の頭 */
    public static long next(long now, int step, int least) {
        long t = now + least;
        return t + Math.floorMod(-t, (long) step);
    }
}
