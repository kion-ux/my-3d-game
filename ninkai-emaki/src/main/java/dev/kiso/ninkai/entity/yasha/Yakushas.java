package dev.kiso.ninkai.entity.yasha;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;

/** 夜叉の番付。まだ役のない星は、果たし状を開けない */
public final class Yakushas {
    private static final Yakusha[] BY = new Yakusha[Hoshi.ALL.length];
    /** まだ稽古中の夜叉。命令でだけ呼べて、果たし状には名が出ない。出来上がったら、ここから外す */
    private static final Set<Hoshi> KEIKO = EnumSet.noneOf(Hoshi.class);

    static {
        // 一人につき一行
        add(new dev.kiso.ninkai.entity.yasha.shino.Shinotsuki());
        add(new dev.kiso.ninkai.entity.yasha.daishou.Daishoubou());
        add(new dev.kiso.ninkai.entity.yasha.kurine.Kurine());
        add(new dev.kiso.ninkai.entity.yasha.kenkai.Kenkai());
        add(new dev.kiso.ninkai.entity.yasha.tamao.Tamao());
        add(new dev.kiso.ninkai.entity.yasha.tetsu.Tetsushin());
        add(new dev.kiso.ninkai.entity.yasha.nana.Nanashi());
    }

    private Yakushas() {}

    private static void add(Yakusha y) {
        BY[y.star.ordinal()] = y;
    }

    @Nullable
    public static Yakusha of(Hoshi star) {
        return BY[star.ordinal()];
    }

    /** 果たし状で会える夜叉 */
    public static List<Yakusha> all() {
        List<Yakusha> l = new ArrayList<>();
        for (Yakusha y : BY) if (y != null && ready(y.star)) l.add(y);
        return l;
    }

    /** 役者がいて、稽古も済んでいるか */
    public static boolean ready(Hoshi star) {
        return of(star) != null && !KEIKO.contains(star);
    }

    /** 挑める星か: 役者がいて、破軍なら残り六つが灯っている */
    public static boolean open(Hoshi star, int lit) {
        return ready(star) && (star != Hoshi.HAGUN || (lit | Hoshi.HAGUN.bit()) == Hoshi.FULL);
    }

    /** まだ灯っていない、いちばん低い星。無ければ null */
    @Nullable
    public static Hoshi next(int lit) {
        for (Hoshi h : Hoshi.ALL) if ((lit & h.bit()) == 0 && open(h, lit)) return h;
        return null;
    }
}
