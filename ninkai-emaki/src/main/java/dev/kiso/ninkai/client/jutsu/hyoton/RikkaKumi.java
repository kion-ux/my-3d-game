package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.jutsu.pack.hyoton.RikkaKata;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;

/** ひとつの六花の、描くための部品一式（絵・骨・板・光の粉）。計算は裏で済ませ、置き場は一つの術で一度だけ作る。 */
final class RikkaKumi {
    private static final int KATA = 18, DAN = 4, KONA = 5200;
    final KooriGl.Mesh hone = new KooriGl.Mesh(4, 4, 4, 1), ita = new KooriGl.Mesh(2, 4), kona = new KooriGl.Mesh(4, 4, 2);
    private final CompletableFuture<byte[]> paint;
    private int tex;
    private boolean closed;

    RikkaKumi(int tane) {
        RikkaKata k = RikkaKata.ori(tane);
        int i = 0;
        for (RikkaKata.Bou b : k.bou()) if (b.big()) bou(b, i++);
        ita(new Random(tane));
        paint = CompletableFuture.supplyAsync(() -> {
            byte[] e = k.paint();
            kona(e, new Random(tane * 31L + 5));
            return e;
        }, Util.backgroundExecutor());
    }

    /** 絵ができて、描ける状態か */
    boolean ready() {
        if (closed) return false;
        if (tex == 0) {
            if (!paint.isDone() || paint.isCompletedExceptionally()) return false;
            tex = KooriGl.texture(paint.join(), RikkaKata.W, RikkaKata.H);
        }
        return true;
    }

    int tex() {
        return tex;
    }

    void close() {
        closed = true;
        hone.delete();
        ita.delete();
        kona.delete();
        KooriGl.delete(tex);
        tex = 0;
    }

    /** 稜の立った六面の棒 */
    private void bou(RikkaKata.Bou b, int seed) {
        float[][] s = {{-1, 0.22F}, {0, 1}, {1, 0.22F}, {1, -0.22F}, {0, -1}, {-1, -0.22F}};
        for (int i = 0; i < 6; i++) {
            float[] p = s[i], q = s[(i + 1) % 6];
            ten(b, seed, p, 0);
            ten(b, seed, q, 0);
            ten(b, seed, q, 1);
            ten(b, seed, p, 1);
        }
    }

    private void ten(RikkaKata.Bou b, int seed, float[] s, float u) {
        hone.put(b.ax(), b.ay(), b.bx(), b.by(), b.w0(), b.w1(), b.h(), seed, b.t0(), b.t1(), s[0], u, s[1]);
    }

    /** 十八に割った扇を四段。割れ口は枝の筋と、不揃いな輪 */
    private void ita(Random r) {
        float[] dan = {0, 0.21F, 0.45F, 0.72F, 1.06F};
        float[][] x = new float[DAN + 1][KATA], y = new float[DAN + 1][KATA];
        for (int j = 0; j <= DAN; j++) {
            for (int i = 0; i < KATA; i++) {
                boolean fuchi = j == 0 || j == DAN;
                double a = (i + (fuchi || i % 3 == 0 ? 0 : (r.nextDouble() - 0.5) * 0.55)) * Math.PI * 2 / KATA, d = dan[j] + (fuchi ? 0 : (r.nextDouble() - 0.5) * 0.13);
                x[j][i] = (float) (Math.cos(a) * d);
                y[j][i] = (float) (Math.sin(a) * d);
            }
        }
        for (int j = 0; j < DAN; j++) {
            for (int i = 0; i < KATA; i++) {
                int n = (i + 1) % KATA;
                float[] px = {x[j][i], x[j + 1][i], x[j + 1][n], x[j][n]}, py = {y[j][i], y[j + 1][i], y[j + 1][n], y[j][n]};
                float cx = (px[0] + px[1] + px[2] + px[3]) / 4, cy = (py[0] + py[1] + py[2] + py[3]) / 4, s = r.nextFloat(), t = r.nextFloat();
                for (int k = 0; k < 4; k++) ita.put(px[k], py[k], cx, cy, s, t);
            }
        }
    }

    /** 結晶の形の上だけに粒を置く */
    private void kona(byte[] e, Random r) {
        int n = 0;
        for (int guard = 0; n < KONA && guard < KONA * 30; guard++) {
            float x = r.nextFloat(), y = r.nextFloat() * RikkaKata.TAN * x;
            if (r.nextFloat() > x) continue;
            int o = (Math.min(RikkaKata.H - 1, (int) (y / RikkaKata.TAN * RikkaKata.H)) * RikkaKata.W + Math.min(RikkaKata.W - 1, (int) (x * RikkaKata.W))) * 4;
            int a = e[o + 3] & 255;
            if (a < 90 || a < 160 && r.nextInt(3) != 0) continue;
            double k = r.nextInt(6) * Math.PI / 3, c = Math.cos(k), s = Math.sin(k);
            if (r.nextBoolean()) y = -y;
            float px = (float) (c * x - s * y), py = (float) (s * x + c * y), seed = r.nextFloat(), size = 0.030F + 0.055F * r.nextFloat() * r.nextFloat(), hue = r.nextFloat(), up = r.nextFloat(), late = r.nextFloat();
            // 半分は一息で散り、残りがいつまでも漂う
            float life = n % 2 == 0 ? 40 + 50 * r.nextFloat() : 220 + 160 * r.nextFloat();
            for (int q = 0; q < 4; q++) kona.put(px, py, seed, size, life, up, hue, late * 3, q == 0 || q == 3 ? -1 : 1, q < 2 ? -1 : 1);
            n++;
        }
    }
}
