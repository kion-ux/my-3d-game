package dev.kiso.ninkai.entity.yasha.kurine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 地に描かれる綾取りの形。形と向きが同じなら、当てる側と見せる側で同じ糸になる。
 * 糸は地を這っていて、引かれた瞬間に腰まで跳ね上がる。糸と糸の間か、跳んでいれば当たらない。
 */
public final class Aya {
    /** 川・舟・箒・橋・星。星だけは、真ん中が空いている */
    public static final int KAWA = 0, FUNE = 1, HOUKI = 2, HASHI = 3, HOSHI = 4, KAZU = 5;
    /** 場の広さ・糸からこれより離れていれば当たらない・跳ね上がる高さ */
    public static final double HIRO = 7.2, WIDE = 0.5, TAKASA = 1.05;

    private Aya() {}

    /** 一本の糸 */
    public record Ito(Vec3 a, Vec3 b) {
        /** 足元 p と糸の、水平の離れ */
        public double far(Vec3 p) {
            double dx = b.x - a.x, dz = b.z - a.z, l = dx * dx + dz * dz, u = l < 1e-6 ? 0 : Mth.clamp(((p.x - a.x) * dx + (p.z - a.z) * dz) / l, 0, 1);
            double x = a.x + dx * u - p.x, z = a.z + dz * u - p.z;
            return Math.sqrt(x * x + z * z);
        }
    }

    /** yaw=度 */
    public static List<Ito> draw(int kata, Vec3 center, float yaw) {
        List<double[]> l = new ArrayList<>();
        double r = HIRO;
        switch (kata) {
            case KAWA -> {
                for (int i = -2; i <= 2; i++) l.add(new double[] {i * 2.7, -r, i * 2.7 + 0.35 * i, r});
            }
            case FUNE -> {
                // 舳先と艫、二枚の舷、真ん中の竿、帆を張る二本
                l.add(new double[] {-r, 0, 0, -3.3});
                l.add(new double[] {0, -3.3, r, 0});
                l.add(new double[] {-r, 0, 0, 3.3});
                l.add(new double[] {0, 3.3, r, 0});
                l.add(new double[] {-r, 0, r, 0});
                l.add(new double[] {-r, 0, -2.2, r});
                l.add(new double[] {r, 0, 2.2, r});
                l.add(new double[] {-2.2, r, 2.2, r});
            }
            case HOUKI -> {
                for (int i = -2; i <= 2; i++) l.add(new double[] {0, -r, i * 4.4, r});
                l.add(new double[] {-2.4, -3.4, 2.4, -3.4});
            }
            case HASHI -> {
                l.add(new double[] {-3.3, -r, -3.3, r});
                l.add(new double[] {3.3, -r, 3.3, r});
                for (int i = -2; i <= 2; i++) l.add(new double[] {-3.3, i * 2.7, 3.3, i * 2.7});
            }
            default -> {
                for (int i = 0; i < 5; i++) {
                    double p = i * Math.PI * 0.4, q = p + Math.PI * 0.8;
                    l.add(new double[] {Math.sin(p) * r, Math.cos(p) * r, Math.sin(q) * r, Math.cos(q) * r});
                }
            }
        }
        double s = Math.sin(yaw * Mth.DEG_TO_RAD), c = Math.cos(yaw * Mth.DEG_TO_RAD);
        List<Ito> out = new ArrayList<>(l.size());
        for (double[] v : l) out.add(new Ito(center.add(v[0] * c - v[1] * s, 0, v[0] * s + v[1] * c), center.add(v[2] * c - v[3] * s, 0, v[2] * s + v[3] * c)));
        return out;
    }

    /** 足元 p の者に、引かれた糸が届くか。up=地面からの高さ */
    public static boolean hits(List<Ito> l, Vec3 p, double up) {
        if (up > TAKASA) return false;
        for (Ito i : l) if (i.far(p) < WIDE) return true;
        return false;
    }
}
