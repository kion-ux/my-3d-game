package dev.kiso.ninkai.dev.world;

import dev.kiso.ninkai.world.chikei.Land;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.RandomState;

/** 忍びの国の地形を、ゲームを起動せずに絵と数字で確かめる（tools/dev/chikei_lab.sh）。 */
public final class ChikeiLab {
    private ChikeiLab() {}

    static HolderLookup.Provider boot() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        return VanillaRegistries.createLookup();
    }

    static Land land(RandomState rs) {
        return new Land(rs.getOrCreateNoise(Noises.SHIFT), rs.getOrCreateNoise(Noises.CONTINENTALNESS), rs.getOrCreateNoise(Noises.EROSION), rs.getOrCreateNoise(Noises.RIDGE));
    }

    public static void main(String[] a) throws Exception {
        System.setProperty("java.awt.headless", "true");
        HolderLookup.Provider reg = boot();
        int size = Integer.parseInt(a[1]), step = Integer.parseInt(a[2]);
        for (int i = 4; i < a.length; i++) {
            String[] s = a[i].split(",");
            long seed = Long.parseLong(s[0]);
            int cx = s.length > 1 ? Integer.parseInt(s[1]) : 0, cz = s.length > 2 ? Integer.parseInt(s[2]) : 0;
            RandomState rs = RandomState.create(reg.asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, seed);
            Land land = land(rs);
            if (a[0].equals("sights")) { // 眺めの良い所を並べる
                for (var v : dev.kiso.ninkai.world.chikei.Meisho.list(land, cx, cz, size * step / 2)) System.out.println(v);
                continue;
            }
            if (a[0].equals("kawa")) { // 川筋: size 歩ずつ step ブロック進む。両岸60ブロックの高さと、山の度合い
                double x = cx, z = cz, px = 0, pz = -1;
                for (int n = 0; n < size; n++) {
                    Land.View w = land.view((int) x, (int) z);
                    double hi = Math.max(land.view((int) (x - pz * 40), (int) (z + px * 40)).height(), 0), lo = land.view((int) (x + pz * 40), (int) (z - px * 40)).height();
                    if (n % 4 == 0) System.out.printf("%d %d m%.1f 川%.0f 底%.0f 岸%.0f/%.0f%n", (int) x, (int) z, w.m(), w.g(), w.height(), hi, lo);
                    double gx = (land.view((int) x + 6, (int) z).g() - land.view((int) x - 6, (int) z).g()) / 12, gz = (land.view((int) x, (int) z + 6).g() - land.view((int) x, (int) z - 6).g()) / 12, l = Math.max(0.05, Math.hypot(gx, gz));
                    double pull = Math.max(-4, Math.min(4, w.g() / l)), tx = -gz / l, tz = gx / l;
                    if (tx * px + tz * pz < 0) {
                        tx = -tx;
                        tz = -tz;
                    }
                    x += tx * step - gx / l * pull;
                    z += tz * step - gz / l * pull;
                    px = tx;
                    pz = tz;
                }
                continue;
            }
            if (a[0].equals("trees")) { // 大杉を1本ずつ（根もとの高さ、山の度合い、川筋まで）
                for (var v : dev.kiso.ninkai.world.chikei.Meisho.trees(land, cx, cz, size * step / 2)) {
                    Land.View w = land.view(v.x(), v.z());
                    System.out.printf("%d %d %d m%.1f 川%.0f%n", v.x(), v.y(), v.z(), w.m(), w.g());
                }
                continue;
            }
            if (a[0].equals("walk")) { // 歩きの下調べ（式の高さだけ）
                System.out.println(a[i] + ChikeiProbe.walk(new ChikeiProbe.Copy(land, cx, cz, size * step / 2), 200));
                continue;
            }
            long t = System.nanoTime();
            float[] h = new float[size * size], mm = new float[size * size];
            boolean vanilla = a[0].equals("vanilla");
            DensityFunction depth = rs.router().depth();
            IntStream.range(0, size).parallel().forEach(j -> {
                for (int k = 0; k < size; k++) {
                    int x = cx + (k - size / 2) * step, z = cz + (j - size / 2) * step;
                    if (vanilla) h[j * size + k] = (float) (128 * depth.compute(new DensityFunction.SinglePointContext(x, 0, z)) + 0);
                    else {
                        Land.View v = land.view(x, z);
                        h[j * size + k] = (float) v.height();
                        mm[j * size + k] = (float) v.m();
                    }
                }
            });
            double ms = (System.nanoTime() - t) / 1e6;
            stats(h, mm, size, step, seed, ms);
            ImageIO.write(shade(h, size, step), "png", new File(a[3] + "_" + a[0] + "_" + s[0] + (s.length > 1 ? "_" + cx + "_" + cz : "") + ".png"));
        }
        System.exit(0);
    }

    static void stats(float[] h, float[] m, int n, int step, long seed, double ms) {
        int land = 0, gentle = 0, mount = 0, d = Math.max(1, 16 / step);
        for (int j = d; j < n - d; j++) for (int i = d; i < n - d; i++) {
            float y = h[j * n + i];
            if (y < 62) continue;
            land++;
            if (m[j * n + i] > 0.5) mount++;
            double sx = Math.abs(h[j * n + i + d / 2] - h[j * n + i - (d - d / 2)]), sz = Math.abs(h[(j + d / 2) * n + i] - h[(j - (d - d / 2)) * n + i]);
            if (Math.hypot(sx, sz) / (d * step) < 0.364) gentle++;
        }
        System.out.printf("seed %d  land %.0f%%  gentle %.1f%%  mountain %.1f%%  (%.0f ms, %.2f us/column)%n", seed, 100.0 * land / (n * n), 100.0 * gentle / land, 100.0 * mount / land, ms, ms * 1000 / n / n);
    }

    static BufferedImage shade(float[] h, int n, int step) {
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            float y = h[j * n + i];
            float gx = h[j * n + Math.min(n - 1, i + 1)] - h[j * n + Math.max(0, i - 1)], gz = h[Math.min(n - 1, j + 1) * n + i] - h[Math.max(0, j - 1) * n + i];
            double nx = -gx / (2 * step), nz = -gz / (2 * step), l = Math.sqrt(nx * nx + nz * nz + 1), s = (nx * -0.55 + nz * -0.55 + 0.63) / l;
            s = 0.35 + 0.85 * Math.max(0, s);
            double r, g, b;
            if (y < 62.5) {
                double k = Math.max(0, Math.min(1, (62.5 - y) / 30));
                r = 70 - 50 * k; g = 120 - 70 * k; b = 190 - 70 * k;
                s = 1;
            } else {
                double[][] c = {{63, 120, 160, 90}, {80, 95, 145, 75}, {105, 85, 125, 65}, {135, 125, 125, 90}, {165, 150, 140, 125}, {190, 185, 180, 175}, {215, 245, 245, 250}, {400, 255, 255, 255}};
                int q = 0;
                while (q < c.length - 2 && y > c[q + 1][0]) q++;
                double t = Math.max(0, Math.min(1, (y - c[q][0]) / (c[q + 1][0] - c[q][0])));
                r = c[q][1] + (c[q + 1][1] - c[q][1]) * t; g = c[q][2] + (c[q + 1][2] - c[q][2]) * t; b = c[q][3] + (c[q + 1][3] - c[q][3]) * t;
            }
            img.setRGB(i, j, cl(r * s) << 16 | cl(g * s) << 8 | cl(b * s));
        }
        return img;
    }

    private static int cl(double v) {
        return (int) Math.max(0, Math.min(255, v));
    }
}
