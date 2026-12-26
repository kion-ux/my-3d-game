package dev.kiso.ninkai.jutsu.pack.yoton;

import dev.kiso.ninkai.combat.Targets;
import java.util.Arrays;
import net.minecraft.world.level.Level;

/**
 * 地形に沿って流れる熔岩。1ブロックを1升とし、低い方へ、厚い所から薄い所へ、重く粘って流れる。
 * 壁を避け、段を流れ落ち、窪みに溜まり、薄い縁から冷えて動かなくなる。
 * サーバー（当たり）とクライアント（見た目）が同じ式を同じ順で回すので、流れの形は送らなくてよい。
 */
public final class Nagare {
    /** 地面の高さを返す。near=流れ込む側の面の高さ。床が無ければ NaN、登れない壁なら +∞ */
    @FunctionalInterface
    public interface Ground {
        double at(int x, int z, double near);
    }

    /** 世界の地面。1ブロック以上の段は壁として避け、12 ブロックより深い所へは落ちて見えなくなる */
    public static Ground on(Level level) {
        return (x, z, near) -> {
            double y = Targets.groundY(level, x + 0.5, near + 0.35, z + 0.5, 1, 12);
            // 埋まったまま抜けられない＝壁
            if (Double.isNaN(y)) return Double.isNaN(Targets.groundY(level, x + 0.5, near + 3.35, z + 0.5, 0, 3)) ? Double.NaN : Double.POSITIVE_INFINITY;
            return y > near + 0.85 ? Double.POSITIVE_INFINITY : y;
        };
    }

    private static final float DRY = 0.02F, FILM = 0.24F;
    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    private static final float DIAG = 0.70711F;

    /** 一辺の升の数と、升 (0,0) の世界の座標 */
    public final int n, ox, oz;
    /** 地面・厚み・温かさ 0..1・流れの速さ（1tickあたりの升）・濡れてからの tick（-1=乾いている） */
    public final double[] ground;
    public final float[] depth, heat, vx, vz;
    public final int[] age;
    /** 前の tick の厚み（描画の補間用） */
    public final float[] was;
    /** 冷える速さの倍率。1 で、注ぐのをやめてから固まるまで約 5 秒 */
    public float cooling = 1;
    /** 粘り。小さいほど速く薄く広がる */
    public float thick = 1;
    public int time;
    private final Ground floor;
    private final float[] dd, dh, du, dw, in, out = new float[8];
    private int x0, x1, z0, z1;

    public Nagare(double cx, double cz, int radius, Ground floor) {
        n = radius * 2 + 1;
        ox = (int) Math.floor(cx) - radius;
        oz = (int) Math.floor(cz) - radius;
        this.floor = floor;
        int k = n * n;
        ground = new double[k];
        Arrays.fill(ground, Double.NEGATIVE_INFINITY);
        depth = new float[k];
        heat = new float[k];
        vx = new float[k];
        vz = new float[k];
        age = new int[k];
        Arrays.fill(age, -1);
        was = new float[k];
        dd = new float[k];
        dh = new float[k];
        du = new float[k];
        dw = new float[k];
        in = new float[k];
        x0 = z0 = n;
        x1 = z1 = -1;
    }

    /** 升の番号。範囲の外は -1 */
    public int cell(double x, double z) {
        int i = (int) Math.floor(x) - ox, j = (int) Math.floor(z) - oz;
        return i < 1 || j < 1 || i >= n - 1 || j >= n - 1 ? -1 : j * n + i;
    }

    public boolean wet(int c) {
        return c >= 0 && depth[c] > DRY;
    }

    /** その点の面の高さ。乾いていれば NaN */
    public double surface(double x, double z) {
        int c = cell(x, z);
        return wet(c) ? ground[c] + depth[c] : Double.NaN;
    }

    private double floor(int i, int j, double near) {
        int c = j * n + i;
        if (ground[c] == Double.NEGATIVE_INFINITY) ground[c] = floor.at(ox + i, oz + j, near);
        return ground[c];
    }

    /** (x, z) へ amount だけ注ぐ。u, w は押し出す向き（1tickあたりのブロック） */
    public void pour(double x, double y, double z, float amount, double u, double w) {
        int c = cell(x, z);
        if (c < 0) return;
        int i = c % n, j = c / n;
        double g = floor(i, j, y);
        if (Double.isNaN(g) || g == Double.POSITIVE_INFINITY) return;
        float d = depth[c] + amount;
        heat[c] = (heat[c] * depth[c] + amount) / d;
        vx[c] = (float) (vx[c] * 0.5 + u * 0.5);
        vz[c] = (float) (vz[c] * 0.5 + w * 0.5);
        depth[c] = d;
        touch(i, j);
    }

    private void touch(int i, int j) {
        int c = j * n + i;
        if (age[c] < 0) age[c] = 0;
        x0 = Math.min(x0, i);
        x1 = Math.max(x1, i);
        z0 = Math.min(z0, j);
        z1 = Math.max(z1, j);
    }

    public int minX() { return x0; }

    public int maxX() { return x1; }

    public int minZ() { return z0; }

    public int maxZ() { return z1; }

    /** 1tick 進める */
    public void step() {
        time++;
        if (x1 < 0) return;
        System.arraycopy(depth, 0, was, 0, was.length);
        int ax = Math.max(1, x0), bx = Math.min(n - 2, x1), az = Math.max(1, z0), bz = Math.min(n - 2, z1);
        for (int j = az; j <= bz; j++) {
            for (int i = ax; i <= bx; i++) {
                int c = j * n + i;
                float d = depth[c], h = heat[c];
                if (d <= DRY) continue;
                age[c]++;
                // 薄いほど早く冷える
                heat[c] = Math.max(0, h - cooling * (0.0035F + 0.0042F / (d + 0.18F) * 0.30F));
                float soft = clamp((h - 0.16F) / 0.34F);
                float free = d - FILM * thick * (1 + 0.8F * (1 - soft));
                if (soft <= 0 || free <= 0) {
                    vx[c] *= 0.7F;
                    vz[c] *= 0.7F;
                    continue;
                }
                double s = ground[c] + d;
                float total = 0;
                for (int k = 0; k < 8; k++) {
                    out[k] = 0;
                    int a = c + DX[k] + DZ[k] * n;
                    double g = floor(i + DX[k], j + DZ[k], s);
                    if (g == Double.POSITIVE_INFINITY) continue;
                    // 床の無い所へは落ちて消える
                    double drop = Double.isNaN(g) ? 2 : s - g - depth[a];
                    float one = k < 4 ? 1 : DIAG, push = (vx[c] * DX[k] + vz[c] * DZ[k]) * one * 3.4F;
                    // 角をすり抜けて壁の向こうへは回らない
                    if (k > 3 && (floor(i + DX[k], j, s) == Double.POSITIVE_INFINITY || floor(i, j + DZ[k], s) == Double.POSITIVE_INFINITY)) continue;
                    double head = (drop * one + push * Math.min(1, d + 0.25F) - 0.12F * thick) * (k < 4 ? 1 : 0.62F);
                    // 押されても、自分より高い面へは登らない
                    if (head <= 0 || drop < -0.55) continue;
                    out[k] = (float) Math.min(head * 0.30 / thick, 0.42) * soft;
                    total += out[k];
                }
                if (total <= 0) {
                    vx[c] *= 0.85F;
                    vz[c] *= 0.85F;
                    continue;
                }
                float most = free * 0.72F, scale = total > most ? most / total : 1;
                for (int k = 0; k < 8; k++) {
                    float f = out[k] * scale;
                    if (f <= 0) continue;
                    int a = c + DX[k] + DZ[k] * n;
                    dd[c] -= f;
                    if (Double.isNaN(ground[a])) continue;
                    dd[a] += f;
                    dh[a] += f * h;
                    // 段を落ちる時は、落ちる向きへ勢いがつく
                    float fall = (float) Math.min(0.5, Math.max(0, ground[c] - ground[a]) * 0.22);
                    du[a] += f * (vx[c] * 0.94F + DX[k] * (k < 4 ? 1 : DIAG) * (0.03F + fall));
                    dw[a] += f * (vz[c] * 0.94F + DZ[k] * (k < 4 ? 1 : DIAG) * (0.03F + fall));
                    in[a] += f;
                    if (depth[a] <= DRY) touch(i + DX[k], j + DZ[k]);
                }
            }
        }
        for (int j = Math.max(0, az - 1); j <= Math.min(n - 1, bz + 1); j++) {
            for (int i = Math.max(0, ax - 1); i <= Math.min(n - 1, bx + 1); i++) {
                int c = j * n + i;
                if (in[c] > 0) {
                    float keep = Math.max(0, depth[c] + Math.min(0, dd[c] - in[c])), sum = keep + in[c];
                    heat[c] = (heat[c] * keep + dh[c]) / sum;
                    vx[c] = (vx[c] * keep + du[c]) / sum;
                    vz[c] = (vz[c] * keep + dw[c]) / sum;
                }
                depth[c] = Math.max(0, depth[c] + dd[c]);
                vx[c] = Math.clamp(vx[c] * 0.965F, -0.6F, 0.6F);
                vz[c] = Math.clamp(vz[c] * 0.965F, -0.6F, 0.6F);
                dd[c] = dh[c] = du[c] = dw[c] = in[c] = 0;
            }
        }
    }

    private static float clamp(float v) {
        return Math.clamp(v, 0F, 1F);
    }
}
