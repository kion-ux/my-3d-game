package dev.kiso.ninkai.entity.yasha.tetsu;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 月の大橋の寸法と、橋の上を走る物の式。戦う側と見せる側が、同じ数を見る */
public final class Hashi {
    /** 真ん中から欄干まで・真ん中から橋の端まで・欄干の柱の頭の高さ */
    public static final double HABA = 11.5, NAGASA = 30, HASHIRA = 2.6;

    private Hashi() {}

    /** 橋の向き。升目に揃える */
    public static Vec3 jiku(float yaw) {
        Vec3 f = Vec3.directionFromRotation(0, yaw);
        return Math.abs(f.x) > Math.abs(f.z) ? new Vec3(Math.signum(f.x), 0, 0) : new Vec3(0, 0, f.z >= 0 ? 1 : -1);
    }

    public static Vec3 migi(Vec3 f) {
        return new Vec3(-f.z, 0, f.x);
    }

    /** 線 from + dir * n から、横へどれだけ離れているか */
    public static double yoko(Vec3 p, Vec3 from, Vec3 dir) {
        Vec3 d = p.subtract(from);
        return d.x * -dir.z + d.z * dir.x;
    }

    public static double saki(Vec3 p, Vec3 from, Vec3 dir) {
        Vec3 d = p.subtract(from);
        return d.x * dir.x + d.z * dir.z;
    }

    /** 点 p から線分 a-b までの、平らな距離 */
    public static double hedatari(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a).multiply(1, 0, 1);
        double l = d.lengthSqr(), u = l < 1.0E-6 ? 0 : Mth.clamp(p.subtract(a).multiply(1, 0, 1).dot(d) / l, 0, 1);
        return p.subtract(a.add(d.scale(u))).horizontalDistance();
    }

    // ---- 星縫い

    /** 北斗の七つの星の、突く所。右への寄り・高さ（足元から） */
    public static final double[][] HOSHI = {{-1.5, 2.05}, {-1.15, 1.25}, {-0.35, 0.95}, {-0.25, 1.65}, {0.45, 1.95}, {1.0, 2.2}, {1.7, 2.75}};

    public static Vec3 hoshi(int i, Vec3 center, Vec3 dir) {
        double[] h = HOSHI[Math.floorMod(i, HOSHI.length)];
        return center.add(migi(dir).scale(h[0])).add(0, h[1], 0);
    }

    // ---- 橋桁

    /** 引き抜いた大木の長さと、握った所から根元まで */
    public static final double KETA = 9.5, KETA_NE = 1.2;
}
