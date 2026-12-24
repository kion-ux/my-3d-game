package dev.kiso.ninkai.client.fx.stage;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 点を結んだ布の帯（吹き流し・天衣・注連縄の紙垂・尾）。根元を毎フレーム渡すと、重さと風と勢いで遅れて付いてくる。
 * 1本につき1つ作って使い回す。計算は 1/60 秒きざみで、画面の速さによらず同じ動きになる。
 *
 * <pre>
 * Ribbon nobori = new Ribbon(14, 1.6F).width(Curve.of(0, 0.10F, 0.7F, 0.14F, 1, 0.02F)).wind(0.5F);
 * c.draw(-1, (d, t, age) -> nobori.root(tip, back).draw(d, cloth, edge));
 * </pre>
 */
public final class Ribbon {
    private static final double DT = 1 / 60.0;
    private final int n;
    private final double seg;
    private final double[] x, y, z, px, py, pz;
    private Curve width = t -> 0.12F;
    private double gravity = 9, wind = 0.35, drag = 1.6, stiff = 0.10;
    private Vec3 breeze = new Vec3(1, 0, 0.35);
    private Vec3 root = Vec3.ZERO, dir = new Vec3(0, -1, 0), last = Vec3.ZERO, side = new Vec3(1, 0, 0);
    private double time = Double.NaN, left;
    private float twist;
    private final int seed = System.identityHashCode(this) & 1023;

    /** @param joints 節の数（12〜16） @param length 長さ（ブロック） */
    public Ribbon(int joints, float length) {
        n = Math.max(4, joints);
        seg = length / (n - 1);
        x = new double[n];
        y = new double[n];
        z = new double[n];
        px = new double[n];
        py = new double[n];
        pz = new double[n];
    }

    /** 根元 0 → 先 1 の、幅の半分（ブロック） */
    public Ribbon width(Curve c) {
        width = c;
        return this;
    }

    /** 風の受け方 0..2 と、風の向き */
    public Ribbon wind(double power, Vec3 toward) {
        wind = power;
        breeze = toward;
        return this;
    }

    public Ribbon wind(double power) {
        wind = power;
        return this;
    }

    /** 重さ（1秒2乗あたりのブロック。布 9、霊気の帯 0〜2、負で昇る） */
    public Ribbon gravity(double v) {
        gravity = v;
        return this;
    }

    /** 空気の重さ。大きいほど、ゆっくり大きくなびく（巨大な物は 3〜5） */
    public Ribbon drag(double v) {
        drag = v;
        return this;
    }

    /** 折れにくさ 0..0.5 */
    public Ribbon stiff(double v) {
        stiff = v;
        return this;
    }

    /** 幅の向きと、先までのねじれ（度） */
    public Ribbon side(Vec3 across, float twistDeg) {
        side = across;
        twist = twistDeg;
        return this;
    }

    /** 根元の場所と、帯の出ていく向き */
    public Ribbon root(Vec3 at, Vec3 out) {
        root = at;
        dir = out.normalize();
        return this;
    }

    private void step(double ox, double oy, double oz, double t) {
        double keep = Math.exp(-drag * DT);
        for (int i = 1; i < n; i++) {
            double vx = (x[i] - px[i]) * keep, vy = (y[i] - py[i]) * keep, vz = (z[i] - pz[i]) * keep, k = i / (double) (n - 1);
            // 帯を伝わっていく風のうねり
            double g = wind * 14 * k, a = Math.sin(t * 2.6 - k * 5.2 + seed) + 0.6 * Math.sin(t * 5.3 - k * 9.1 + seed * 1.7), b = Math.cos(t * 1.9 - k * 4.1 + seed * 0.7);
            px[i] = x[i];
            py[i] = y[i];
            pz[i] = z[i];
            x[i] += vx + (breeze.x * g * (0.7 + 0.5 * b) + side.x * a * g * 0.9) * DT * DT;
            y[i] += vy + (breeze.y * g - gravity + a * g * 0.55 + side.y * a * g * 0.9) * DT * DT;
            z[i] += vz + (breeze.z * g * (0.7 + 0.5 * b) + side.z * a * g * 0.9) * DT * DT;
        }
        x[0] = ox;
        y[0] = oy;
        z[0] = oz;
        for (int it = 0; it < 5; it++) {
            // 根元の1節は、出ていく向きへそろえる
            x[1] += (ox + dir.x * seg - x[1]) * 0.35;
            y[1] += (oy + dir.y * seg - y[1]) * 0.35;
            z[1] += (oz + dir.z * seg - z[1]) * 0.35;
            for (int i = 2; i < n; i++) { // 折れにくさ
                double mx = 2 * x[i - 1] - x[i - 2], my = 2 * y[i - 1] - y[i - 2], mz = 2 * z[i - 1] - z[i - 2];
                x[i] += (mx - x[i]) * stiff;
                y[i] += (my - y[i]) * stiff;
                z[i] += (mz - z[i]) * stiff;
            }
            for (int i = 1; i < n; i++) {
                double dx = x[i] - x[i - 1], dy = y[i] - y[i - 1], dz = z[i] - z[i - 1], len = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-9;
                double f = (len - seg) / len, w = i == 1 ? 1 : 0.62;
                x[i] -= dx * f * w;
                y[i] -= dy * f * w;
                z[i] -= dz * f * w;
                if (i > 1) {
                    x[i - 1] += dx * f * (1 - w);
                    y[i - 1] += dy * f * (1 - w);
                    z[i - 1] += dz * f * (1 - w);
                }
            }
        }
    }

    private void advance(double ticks) {
        double now = ticks / 20;
        if (Double.isNaN(time) || now < time || now - time > 1 || last.distanceToSqr(root) > 900) { // 始まり・飛んだ時は、まっすぐに置き直す
            for (int i = 0; i < n; i++) {
                x[i] = px[i] = root.x + dir.x * seg * i;
                y[i] = py[i] = root.y + dir.y * seg * i;
                z[i] = pz[i] = root.z + dir.z * seg * i;
            }
            last = root;
            time = now;
            left = 0;
            return;
        }
        double dt = now - time;
        time = now;
        left += dt;
        int k = (int) (left / DT);
        for (int i = 1; i <= k; i++) {
            Vec3 o = last.lerp(root, i / (double) k);
            step(o.x, o.y, o.z, now - left + i * DT);
        }
        if (k > 0) last = root;
        left -= k * DT;
    }

    /** 節の今の場所（0=根元） */
    public Vec3 joint(int i) {
        return new Vec3(x[i], y[i], z[i]);
    }

    /** 進めて描く。素材は奥から順に重ねる。模様の u=長さ、v=幅 */
    public Ribbon draw(FxDraw d, FxStyle... layers) {
        advance(d.time());
        Vec3[] across = new Vec3[n];
        Vec3 w = side;
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            Vec3 t = new Vec3(x[b] - x[a], y[b] - y[a], z[b] - z[a]).normalize();
            Vec3 q = w.subtract(t.scale(w.dot(t)));
            w = q.lengthSqr() < 1e-6 ? w : q.normalize();
            double an = Math.toRadians(twist) * i / (n - 1);
            across[i] = w.scale(Math.cos(an)).add(t.cross(w).scale(Math.sin(an)));
        }
        d.at(root);
        for (FxStyle s : layers) {
            d.cloth(s, (n - 1) * 2, 3, (u, v, o) -> {
                float f = u * (n - 1);
                int i = Math.min(n - 2, (int) f);
                float t = f - i, h = (v * 2 - 1) * width.at(u);
                Vec3 e = across[i].lerp(across[i + 1], t);
                o.set((float) (spline(x, i, t) - root.x + e.x * h), (float) (spline(y, i, t) - root.y + e.y * h), (float) (spline(z, i, t) - root.z + e.z * h));
                o.heat = 0.80F + 0.28F * Mth.sin(u * 17 - (float) time * 5 + v * 1.6F); // 折り目の明暗
            });
        }
        return this;
    }

    private double spline(double[] a, int i, float t) {
        double p0 = a[Math.max(0, i - 1)], p1 = a[i], p2 = a[i + 1], p3 = a[Math.min(n - 1, i + 2)];
        return 0.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t * t * t);
    }
}
