package dev.kiso.ninkai.keshin;

/**
 * 化身の振り（動きの名）と、その間合い。時刻は振りの始まりからの tick。
 * 絵（クライアント）と当たり（サーバー）は、どちらもここの数字だけを見る。
 */
public enum Furi {
    NONE(0, 0, 0),
    /** 左クリックの三段。右から左へ薙ぐ → 返す → 両手で打ち下ろす */
    NAGI(7, 11, 20),
    KAESHI(6, 11, 20),
    OTOSHI(11, 17, 28),
    /** 瞬身: 裾で払う */
    SUSO(0, 6, 12),
    /** 術: 袖で最後の印を結ぶ */
    SODE(4, 8, 16),
    /** 弾いた時に、持ち物を鳴らす */
    HAJIKI(1, 5, 12);

    /** 当たる tick、次の振りへつなげる tick、終わり */
    public final int hit, chain, end;

    private static final Furi[] ALL = values();

    Furi(int hit, int chain, int end) {
        this.hit = hit;
        this.chain = chain;
        this.end = end;
    }

    static Furi at(int i) {
        return i < 0 || i >= ALL.length ? NONE : ALL[i];
    }

    boolean combo() {
        return this == NAGI || this == KAESHI || this == OTOSHI;
    }

    Furi next() {
        return switch (this) {
            case NAGI -> KAESHI;
            case KAESHI -> OTOSHI;
            default -> NAGI;
        };
    }
}
