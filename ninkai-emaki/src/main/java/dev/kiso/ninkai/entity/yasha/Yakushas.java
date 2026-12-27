package dev.kiso.ninkai.entity.yasha;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/** 夜叉の番付。まだ役のない星は、果たし状を開けない */
public final class Yakushas {
    private static final Yakusha[] BY = new Yakusha[Hoshi.ALL.length];

    static {
        // 一人につき一行
        add(new dev.kiso.ninkai.entity.yasha.shino.Shinotsuki());
        add(new dev.kiso.ninkai.entity.yasha.daishou.Daishoubou());
    }

    private Yakushas() {}

    private static void add(Yakusha y) {
        BY[y.star.ordinal()] = y;
    }

    @Nullable
    public static Yakusha of(Hoshi star) {
        return BY[star.ordinal()];
    }

    public static List<Yakusha> all() {
        List<Yakusha> l = new ArrayList<>();
        for (Yakusha y : BY) if (y != null) l.add(y);
        return l;
    }

    /** 挑める星か: 役者がいて、破軍なら残り六つが灯っている */
    public static boolean open(Hoshi star, int lit) {
        return of(star) != null && (star != Hoshi.HAGUN || (lit | Hoshi.HAGUN.bit()) == Hoshi.FULL);
    }

    /** まだ灯っていない、いちばん低い星。無ければ null */
    @Nullable
    public static Hoshi next(int lit) {
        for (Hoshi h : Hoshi.ALL) if ((lit & h.bit()) == 0 && open(h, lit)) return h;
        return null;
    }
}
