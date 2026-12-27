package dev.kiso.ninkai.world.chikei;

import static dev.kiso.ninkai.world.chikei.Nami.at;
import static dev.kiso.ninkai.world.chikei.Nami.step;

/** 大地に立てる岩: 岩峰（柱）か、谷に渡る岩門 */
public final class Rock {
    /** 岩門か */
    public final boolean gate;
    public final double x, z, reach;
    /** 足元の高さと、てっぺん */
    public final int low;
    public final double top;
    /** 岩峰: 半径と傾き。岩門: 谷の幅の半分・厚み・谷を横切る向き */
    public final double r, lx, lz;
    private final double ground;
    /** 岩峰の切り口の、長い方の向き */
    private final double ax, az;
    /** 岩門の、流れに沿った厚み */
    private final double wide;

    /** 岩峰 */
    Rock(double x, double z, double ground, double height, double r, double lx, double lz) {
        gate = false;
        this.x = x;
        this.z = z;
        this.ground = ground;
        this.low = (int) ground - 14;
        this.top = ground + height;
        this.r = r;
        this.lx = lx;
        this.lz = lz;
        this.reach = r * 1.2 + 6 + Math.hypot(lx, lz);
        double a = x * 0.37 + z * 0.91;
        this.ax = Math.cos(a);
        this.az = Math.sin(a);
        this.wide = 0;
    }

    /** 岩門 */
    Rock(double x, double z, double top, double span, double nx, double nz, double wide, boolean g) {
        gate = true;
        this.x = x;
        this.z = z;
        this.ground = Land.SEA;
        this.ax = 1;
        this.az = 0;
        this.top = top;
        this.low = (int) top - 30;
        this.r = span;
        this.lx = nx;
        this.lz = nz;
        this.wide = wide;
        this.reach = span + 4;
    }

    double inside(Land land, int px, int y, int pz, double o) {
        double dx = px - x, dz = pz - z;
        if (y < low || y > top + 3 || dx * dx + dz * dz > reach * reach) return -9;
        double n = at(land.seed + 90, px + y * 0.31, pz - y * 0.23, 8.5);
        if (gate) {
            double d = dx * lx + dz * lz, a = dx * -lz + dz * lx, q = Math.min(1, Math.abs(d) / r);
            double over = top + 2.2 * q * q + n * 0.9 - y, under = y - (top - 6 - 20 * q * q * q + n * 1.2);
            double thick = wide * (0.72 + 0.6 * q * q) + n * 1.3 + o * 0.5 - Math.abs(a);
            return Math.min(Math.min(over, under), thick);
        }
        double t = Math.max(0, (y - ground) / (top - ground));
        dx -= lx * t;
        dz -= lz * t;
        // 足は細く、肩が張り、上へ行くほど痩せて、頭は丸い。切り口は楕円
        double w = r * (0.72 + 0.32 * step(0.02, 0.38, t) - 0.30 * step(0.45, 1, t)) + 1.8 * at(land.seed + 91, px + y * 0.12, pz - y * 0.17, 23);
        double head = top - y;
        if (head < 7) w *= Math.sqrt(Math.max(0, 1 - Math.pow((7 - Math.max(head, 0)) / 8.0, 2)));
        if (y < ground + 4) w += (ground + 4 - y) * 0.35;
        w += n * 1.7 + o * 0.85;
        double long1 = dx * ax + dz * az, short1 = dx * -az + dz * ax;
        return Math.min(w - Math.sqrt(long1 * long1 * 0.72 + short1 * short1 * 1.30), head + n);
    }
}
