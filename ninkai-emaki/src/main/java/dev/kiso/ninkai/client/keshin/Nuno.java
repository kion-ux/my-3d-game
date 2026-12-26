package dev.kiso.ninkai.client.keshin;

import net.minecraft.util.Mth;

/**
 * 化身の衣の布。格子の点を、振付が決めた「なりたい形」へ寄せながら、重さ・風・勢いで揺らす。
 * 座標は化身の足元からの相対（向きは世界のまま）。1tick に1度だけ解き、描く時は前後の2つの姿の間を滑らかにつなぐ。
 */
final class Nuno {
    private static final int STEPS = 3;
    final int cols, rows;
    /** 横がひと回りしてつながる布（胴） */
    final boolean loop;
    private final int n;
    /** 点の場所と、1つ前の刻みの場所 */
    final float[] x, y, z;
    private final float[] px, py, pz;
    /** 前の tick の終わりの場所と速さ、今の tick の終わりの場所と速さ */
    private final float[] ax, ay, az, au, av, aw, bx, by, bz, bu, bv, bw;
    /** なりたい形と、1tick でそこへ寄る割合 0..1（1 で糸で留めたように付いていく） */
    final float[] gx, gy, gz, hold;
    /** 縫い目の長さ。横・縦・斜め */
    private final float[] lu, lv, ld;
    float gravity = 13, drag = 1.5F, wind = 1, floor = Float.NEGATIVE_INFINITY;
    /** ふくらみ: 面の向きへ押す力（中の力が衣を内から張らせる） */
    float swell;
    private boolean fresh = true;

    Nuno(int cols, int rows, boolean loop) {
        this.cols = cols;
        this.rows = rows;
        this.loop = loop;
        n = cols * rows;
        x = new float[n];
        y = new float[n];
        z = new float[n];
        px = new float[n];
        py = new float[n];
        pz = new float[n];
        ax = new float[n];
        ay = new float[n];
        az = new float[n];
        au = new float[n];
        av = new float[n];
        aw = new float[n];
        bx = new float[n];
        by = new float[n];
        bz = new float[n];
        bu = new float[n];
        bv = new float[n];
        bw = new float[n];
        gx = new float[n];
        gy = new float[n];
        gz = new float[n];
        hold = new float[n];
        lu = new float[n];
        lv = new float[n];
        ld = new float[n];
    }

    int at(int c, int r) {
        return r * cols + c;
    }

    void goal(int c, int r, float x, float y, float z, float hold) {
        int i = r * cols + c;
        gx[i] = x;
        gy[i] = y;
        gz[i] = z;
        this.hold[i] = hold;
    }

    /** 今のなりたい形を、縫い上がりの寸法として覚える */
    void sew(float slack) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = at(c, r), right = c + 1 < cols ? i + 1 : loop ? at(0, r) : -1;
                lu[i] = right < 0 ? 0 : dist(i, right) * slack;
                lv[i] = r + 1 < rows ? dist(i, i + cols) * slack : 0;
                ld[i] = r + 1 < rows && right >= 0 ? dist(i, right + cols) * slack : 0;
            }
        }
    }

    private float dist(int a, int b) {
        return Mth.sqrt(Mth.square(gx[a] - gx[b]) + Mth.square(gy[a] - gy[b]) + Mth.square(gz[a] - gz[b]));
    }

    /** なりたい形へ一瞬で置く */
    void settle() {
        System.arraycopy(gx, 0, x, 0, n);
        System.arraycopy(gy, 0, y, 0, n);
        System.arraycopy(gz, 0, z, 0, n);
        rest();
    }

    /** 今ある場所に静止させる */
    void rest() {
        System.arraycopy(x, 0, px, 0, n);
        System.arraycopy(y, 0, py, 0, n);
        System.arraycopy(z, 0, pz, 0, n);
        for (float[][] p : new float[][][] {{x, ax, bx}, {y, ay, by}, {z, az, bz}}) {
            System.arraycopy(p[0], 0, p[1], 0, n);
            System.arraycopy(p[0], 0, p[2], 0, n);
        }
        for (float[] v : new float[][] {au, av, aw, bu, bv, bw}) java.util.Arrays.fill(v, 0);
        fresh = false;
    }

    /**
     * 1tick 進める。
     *
     * @param dx 足元がこの tick に動いた量（世界）。衣はその分だけ置いて行かれる
     * @param keep 置いて行かれる割合 0..1
     * @param wx 風
     */
    void tick(float dx, float dy, float dz, float keep, float wx, float wz, float time, boolean falling) {
        if (fresh) settle();
        System.arraycopy(bx, 0, ax, 0, n);
        System.arraycopy(by, 0, ay, 0, n);
        System.arraycopy(bz, 0, az, 0, n);
        System.arraycopy(bu, 0, au, 0, n);
        System.arraycopy(bv, 0, av, 0, n);
        System.arraycopy(bw, 0, aw, 0, n);
        float h = 1F / (20 * STEPS), damp = (float) Math.exp(-drag * h), sx = dx * keep / STEPS, sy = dy * keep / STEPS, sz = dz * keep / STEPS;
        for (int s = 0; s < STEPS; s++) {
            float t = time + s / (float) STEPS;
            for (int i = 0; i < n; i++) {
                int c = i % cols, r = i / cols;
                float vx = (x[i] - px[i]) * damp, vy = (y[i] - py[i]) * damp, vz = (z[i] - pz[i]) * damp;
                float k = r / (float) (rows - 1);
                // 布の上を渡っていく風のうねり
                float g = Mth.sin(t * 0.16F + c * 0.9F - r * 0.55F) + 0.6F * Mth.sin(t * 0.29F - c * 1.7F + r * 0.8F), b = Mth.cos(t * 0.13F + c * 0.6F + r * 0.35F);
                float w = wind * (0.3F + k);
                px[i] = x[i];
                py[i] = y[i];
                pz[i] = z[i];
                x[i] += vx - sx + (wx * (1 + 0.5F * g) + b * 1.6F) * w * h * h;
                y[i] += vy - sy + (-gravity + g * 1.8F * w) * h * h;
                z[i] += vz - sz + (wz * (1 + 0.5F * g) + g * 1.4F) * w * h * h;
                px[i] -= sx;
                py[i] -= sy;
                pz[i] -= sz;
            }
            if (swell != 0) push(swell * h * h);
            if (!falling) {
                float f = (s + 1F) / STEPS;
                for (int i = 0; i < n; i++) {
                    float k = hold[i];
                    if (k <= 0) continue;
                    // 留めた点は、前の tick の終わりからなりたい形まで等しく進む
                    float q = k >= 0.999F ? 1F / (STEPS - s) : 1 - (float) Math.pow(1 - k, 1.0 / STEPS);
                    x[i] += (gx[i] - x[i]) * q;
                    y[i] += (gy[i] - y[i]) * q;
                    z[i] += (gz[i] - z[i]) * q;
                }
            }
            for (int it = 0; it < 4; it++) sewn(falling);
            for (int i = 0; i < n; i++) {
                if (y[i] < floor) {
                    y[i] = floor;
                    px[i] += (x[i] - px[i]) * 0.35F;
                    pz[i] += (z[i] - pz[i]) * 0.35F;
                }
            }
        }
        for (int i = 0; i < n; i++) {
            bx[i] = x[i];
            by[i] = y[i];
            bz[i] = z[i];
            bu[i] = Mth.clamp((x[i] - px[i]) * STEPS, -2.5F, 2.5F);
            bv[i] = Mth.clamp((y[i] - py[i]) * STEPS, -2.5F, 2.5F);
            bw[i] = Mth.clamp((z[i] - pz[i]) * STEPS, -2.5F, 2.5F);
        }
    }

    /** 外から勢いを足す（刻みの速さを変える） */
    void kick(int i, float vx, float vy, float vz) {
        px[i] -= vx / STEPS;
        py[i] -= vy / STEPS;
        pz[i] -= vz / STEPS;
    }

    private void push(float p) {
        for (int r = 0; r + 1 < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = at(c, r), j = c + 1 < cols ? i + 1 : loop ? at(0, r) : i - 1, d = i + cols;
                float s = c + 1 < cols || loop ? 1 : -1;
                float ux = (x[j] - x[i]) * s, uy = (y[j] - y[i]) * s, uz = (z[j] - z[i]) * s, vx = x[d] - x[i], vy = y[d] - y[i], vz = z[d] - z[i];
                float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Mth.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1.0E-5F) continue;
                l = p / l;
                x[i] += nx * l;
                y[i] += ny * l;
                z[i] += nz * l;
            }
        }
    }

    private void sewn(boolean falling) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = r * cols + c, right = c + 1 < cols ? i + 1 : loop ? r * cols : -1;
                if (right >= 0) pull(i, right, lu[i], falling, 0.72F, 0.5F);
                if (r + 1 < rows) {
                    pull(i, i + cols, lv[i], falling, 0.90F, 1);
                    if (right >= 0) pull(i, right + cols, ld[i], falling, 0.75F, 0.35F);
                }
            }
        }
    }

    /** 縫い目。伸びは止め、縮みは least までは自由（そこで皺になる） */
    private void pull(int a, int b, float rest, boolean falling, float least, float power) {
        float dx = x[b] - x[a], dy = y[b] - y[a], dz = z[b] - z[a], l = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (l < 1.0E-5F || rest <= 0) return;
        float want = l > rest ? rest : l < rest * least ? rest * least : l;
        if (want == l) return;
        float ma = falling ? 1 : hold[a] >= 0.999F ? 0 : 1, mb = falling ? 1 : hold[b] >= 0.999F ? 0 : 1;
        if (ma + mb == 0) return;
        float k = (l - want) / l * power / (ma + mb);
        dx *= k;
        dy *= k;
        dz *= k;
        x[a] += dx * ma;
        y[a] += dy * ma;
        z[a] += dz * ma;
        x[b] -= dx * mb;
        y[b] -= dy * mb;
        z[b] -= dz * mb;
    }

    /** 縦の軸のまわりの筒の内へ入った点を外へ出す（袖が胴に刺さらないように） */
    void avoid(float cx, float cz, float radius, float top, float bottom) {
        for (int i = 0; i < n; i++) {
            if (hold[i] >= 0.999F || y[i] > top || y[i] < bottom) continue;
            float dx = x[i] - cx, dz = z[i] - cz, d = dx * dx + dz * dz;
            if (d >= radius * radius || d < 1.0E-5F) continue;
            d = Mth.sqrt(d);
            float k = (radius - d) / d * 0.5F;
            x[i] += dx * k;
            z[i] += dz * k;
        }
    }

    /** 2つの tick の間 f=0..1 の姿を out（x y z の並び）へ書く。速さもつなぐので、角が立たない */
    void pose(float f, float[] out) {
        float f2 = f * f, f3 = f2 * f, h00 = 2 * f3 - 3 * f2 + 1, h10 = f3 - 2 * f2 + f, h01 = 3 * f2 - 2 * f3, h11 = f3 - f2;
        for (int i = 0, o = 0; i < n; i++) {
            out[o++] = ax[i] * h00 + au[i] * h10 + bx[i] * h01 + bu[i] * h11;
            out[o++] = ay[i] * h00 + av[i] * h10 + by[i] * h01 + bv[i] * h11;
            out[o++] = az[i] * h00 + aw[i] * h10 + bz[i] * h01 + bw[i] * h11;
        }
    }

    int size() {
        return n;
    }
}
