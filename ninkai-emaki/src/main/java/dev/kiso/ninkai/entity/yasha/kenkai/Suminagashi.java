package dev.kiso.ninkai.entity.yasha.kenkai;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;

/**
 * 墨流し。水に落とした滴は、前の滴を外へ押しのけて輪になる。面積は変わらないので、点の行き先も、来た所も、式ひとつで分かる。
 * サーバーは「足元が墨か」を、見せる側は「輪の縁」を、同じ並びから出す。
 */
public final class Suminagashi {
    /** 滴。kuro=墨（でなければ松脂で、紙の白が残る）。at=落ちる時（芸が始まってから） */
    public record Shizuku(double x, double z, double r, boolean kuro, int at) {}

    /** 落とす時刻（筆の六度）と、墨の後に白を落とすまで */
    public static final int HAJIME = 16, AIDA = 16, SHIRO = 7;
    /** 紙を伏せて写し取る三度。最後の前に、水面をひと混ぜする */
    public static final int[] UTSUSU = {76, 124, 178};
    public static final int MAZE = 130, MAZE_NAGASA = 26;
    /** 模様の届く先 */
    public static final double HIRO = 13;
    private static final int HIRAKU = 13;

    private Suminagashi() {}

    /** 滴の並び。seed で決まる */
    public static List<Shizuku> nagare(int seed) {
        java.util.Random r = new java.util.Random(seed * 7919L + 17);
        double a = r.nextDouble() * Math.PI * 2;
        List<Shizuku> l = new ArrayList<>();
        double[][] c = {{0, 0}, {0, 0}, {5.6, 0}, {5.6, 0.9}, {-4.4, 2.2}, {-1.2, -4.6}};
        for (int i = 0; i < 6; i++) {
            double x = c[i][0] + r.nextGaussian() * 0.7, z = c[i][1] + r.nextGaussian() * 0.7, u = x * Math.cos(a) - z * Math.sin(a), v = x * Math.sin(a) + z * Math.cos(a);
            int t = HAJIME + AIDA * i;
            l.add(new Shizuku(u, v, 3.9 + 0.3 * r.nextDouble(), true, t));
            l.add(new Shizuku(u, v, 3.1 + 0.3 * r.nextDouble(), false, t + SHIRO));
        }
        return l;
    }

    /** t の時の滴の大きさ */
    public static double hirogari(Shizuku s, float t) {
        float u = Mth.clamp((t - s.at) / HIRAKU, 0, 1);
        return s.r * Math.sqrt(1 - (1 - u) * (1 - u) * (1 - u));
    }

    private static double uzu(double d, float t) {
        float u = Mth.clamp((t - MAZE) / MAZE_NAGASA, 0, 1);
        return 2.7 * u * u * (3 - 2 * u) * Math.exp(-d * d / 58);
    }

    /** 中心から見た (x,z) は、t の時、墨の上か */
    public static boolean kuro(List<Shizuku> l, double x, double z, float t) {
        double d = Math.sqrt(x * x + z * z);
        // 盆の外は、溜めた墨
        if (d > HIRO) return true;
        double a = -uzu(d, t), px = x * Math.cos(a) - z * Math.sin(a), pz = x * Math.sin(a) + z * Math.cos(a);
        for (int i = l.size() - 1; i >= 0; i--) {
            Shizuku s = l.get(i);
            double r = hirogari(s, t);
            if (r <= 0) continue;
            double dx = px - s.x, dz = pz - s.z, q = dx * dx + dz * dz;
            if (q < r * r) return s.kuro;
            double k = Math.sqrt(1 - r * r / q);
            px = s.x + dx * k;
            pz = s.z + dz * k;
        }
        return false;
    }

    /** 滴 i の縁の向き a（ラジアン）の点が、後の滴とひと混ぜに押されて行き着く所。out[0]=x out[1]=z。rim=縁を 1 とした内側 */
    public static void fuchi(List<Shizuku> l, int i, double a, double rim, float t, double[] out) {
        Shizuku s = l.get(i);
        double r = hirogari(s, t) * rim, x = s.x + Math.cos(a) * r, z = s.z + Math.sin(a) * r;
        for (int j = i + 1; j < l.size(); j++) {
            Shizuku n = l.get(j);
            double q = hirogari(n, t);
            if (q <= 0) continue;
            double dx = x - n.x, dz = z - n.z, d = dx * dx + dz * dz;
            if (d < 1.0E-6) {
                dx = Math.cos(a) * 1.0E-3;
                dz = Math.sin(a) * 1.0E-3;
                d = dx * dx + dz * dz;
            }
            double k = Math.sqrt(1 + q * q / d);
            x = n.x + dx * k;
            z = n.z + dz * k;
        }
        double w = uzu(Math.sqrt(x * x + z * z), t);
        out[0] = x * Math.cos(w) - z * Math.sin(w);
        out[1] = x * Math.sin(w) + z * Math.cos(w);
    }
}
