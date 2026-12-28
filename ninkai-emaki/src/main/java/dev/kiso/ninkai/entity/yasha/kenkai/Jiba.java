package dev.kiso.ninkai.entity.yasha.kenkai;

import net.minecraft.world.phys.Vec3;

/**
 * 地に書かれた一字の場。サーバーと見せる側で同じ物を持ち、同じ数え方をする（足を取られるのは、見せる側の本人の体で起きる）。
 * @param born 書き始めた時（世界の時計）
 * @param yaw 字の向き。読む者から見て正しい向きに書く
 */
public record Jiba(int id, Moji moji, Vec3 at, float r, float yaw, long born) {
    /** 筆順で書かれていく長さと、乾いて本当になるまで */
    public static final int KAKU = 16, KAWAKU = 26;
    /** 効き目の届く高さ */
    public static final double TAKASA = 5.4;

    /** 本当になっているか */
    public boolean makoto(long now) {
        long t = now - born;
        return t >= KAWAKU && t < KAWAKU + moji.life;
    }

    public boolean over(long now) {
        return now - born >= KAWAKU + moji.life;
    }

    /** その足が、字の上にあるか */
    public boolean holds(Vec3 feet) {
        double x = feet.x - at.x, z = feet.z - at.z, y = feet.y - at.y;
        return x * x + z * z < r * r && y > -1.2 && y < TAKASA;
    }
}
