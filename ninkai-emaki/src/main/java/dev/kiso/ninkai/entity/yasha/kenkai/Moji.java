package dev.kiso.ninkai.entity.yasha.kenkai;

/** 硯海が地に書く字。書かれている間はただの墨で、乾くと本当になる（{@link Jiba}） */
public enum Moji {
    /** 重: 乾いた時にひと押し。上では跳べず、足も重い */
    OMOI('重', 150),
    /** 滑: 氷より滑る */
    SUBERU('滑', 190),
    /** 止: 歩いては進めない。瞬歩か滑り込みなら抜けられる */
    TOMARU('止', 120),
    /** 逆: 上と下が逆さになり、宙へ落ちる */
    SAKASA('逆', 96),
    /** 燃: しばらくくすぶって、燃え上がる */
    MOERU('燃', 58),
    /** 眠: 立ち止まっていると、まぶたが落ちる */
    NEMURU('眠', 170),
    /** 無: 何も無い。刃も術も、入りも出もしない */
    NASHI('無', 130);

    static final Moji[] ALL = values();
    public final char ji;
    /** 乾いてから消えるまで */
    public final int life;

    Moji(char ji, int life) {
        this.ji = ji;
        this.life = life;
    }

    public static Moji at(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }
}
