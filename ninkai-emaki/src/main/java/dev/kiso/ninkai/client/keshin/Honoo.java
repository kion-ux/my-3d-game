package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.keshin.Keshin;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 化身の中身の筆づかい。襟から昇るたてがみ、袖口からこぼれる舌、裾の下の渦。色は系統ごと */
final class Honoo {
    static final FxRamp FIRE = FxRamp.stops(0F, 0x3A0608, 0.18F, 0x9A1710, 0.40F, 0xE8440F, 0.62F, 0xFF8A20, 0.82F, 0xFFD064, 1F, 0xFFFBE4);
    static final FxRamp FIRE_DEEP = FxRamp.stops(0F, 0x1C0407, 0.30F, 0x5E0C0E, 0.60F, 0xB3240F, 0.85F, 0xF0661A, 1F, 0xFFB850);
    static final FxRamp SOOT = FxRamp.stops(0F, 0x0B0709, 0.5F, 0x241A1D, 0.85F, 0x4A3432, 1F, 0x8A5A44);

    private Honoo() {}

    static FxRamp ramp(Keshin k) {
        return switch (k) {
            case HIOUGI -> FIRE;
            case MIO -> FxRamp.WATER;
            case CHIHAYA -> FxRamp.WIND;
            default -> FxRamp.school(k.school);
        };
    }

    static FxRamp deep(Keshin k) {
        return switch (k) {
            case HIOUGI -> FIRE_DEEP;
            default -> ramp(k);
        };
    }

    /** 塗りの炎。模様は根元から先へ流れる */
    static FxStyle paint(FxRamp r, float u, float v, float speed) {
        return FxStyle.tile("flame", "noise").uvA(u, v).scrollA(speed, 0.003F).uvB(u * 1.4F, v + 1).scrollB(speed * 1.5F, -0.005F).warp(0.45F).calm(0.45F).ramp(r).glow(0.12F).bloom(0.35F).edgeSoft(0.08F);
    }

    /** 襟から面の後ろへ昇る、たてがみのような炎の束。根元は襟の中、先は風に流れて千切れる */
    static final class Mane {
        private static final int N = 9, J = 12;
        private final Curl[] curls = new Curl[N];
        private final FxStyle back, front;

        Mane(Keshin k) {
            back = paint(deep(k), 1.1F, 1, 0.055F).edge(0.10F, 0.34F);
            front = paint(ramp(k), 1.3F, 1, 0.070F).edge(0.10F, 0.40F).bias(0.05F);
            for (int i = 0; i < N; i++) curls[i] = new Curl(J, i);
        }

        void draw(FxDraw d, Vec3 neck, Vec3 up, Vec3 backward, Vec3 left, float size, float power, float dt) {
            if (power <= 0.02F) return;
            for (int i = 0; i < N; i++) {
                float s = (i - (N - 1) / 2F) / ((N - 1) / 2F), in = 1 - s * s;
                Vec3 root = neck.add(left.scale(s * 0.42 * size)).add(backward.scale((0.10 + 0.22 * in) * size)), dir = up.scale(1.0).add(left.scale(s * 0.95)).add(backward.scale(0.55 + 0.25 * in)).normalize();
                float len = size * (1.9F + 1.0F * in + 0.25F * ((i * 37) % 5 - 2)) * (0.55F + 0.45F * power);
                curls[i].advance(root, dir, len, dt);
                float w = size * (0.40F + 0.16F * in) * (0.7F + 0.3F * power);
                float gone = Mth.clamp(1 - power, 0, 1);
                curls[i].draw(d, back.erode(0.10F + 0.9F * gone), w * 1.35F, i);
                curls[i].draw(d, front.erode(0.20F + 0.8F * gone), w * 0.80F, i + 3);
            }
        }
    }

    /** 昇りながらうねる舌の1本。根元の動きに遅れて付いてくる */
    static final class Curl {
        private final int n, seed;
        private final double[] x, y, z, vx, vy, vz;
        private boolean fresh = true;
        private double time;
        private final FxPath path = new FxPath();

        Curl(int n, int seed) {
            this.n = n;
            this.seed = seed;
            x = new double[n];
            y = new double[n];
            z = new double[n];
            vx = new double[n];
            vy = new double[n];
            vz = new double[n];
        }

        /** @param dt 進める tick（小数） */
        void advance(Vec3 root, Vec3 dir, float len, float dt) {
            double seg = len / (n - 1);
            if (fresh || Mth.square(x[0] - root.x) + Mth.square(y[0] - root.y) + Mth.square(z[0] - root.z) > 400) {
                for (int i = 0; i < n; i++) {
                    x[i] = root.x + dir.x * seg * i;
                    y[i] = root.y + dir.y * seg * i;
                    z[i] = root.z + dir.z * seg * i;
                }
                fresh = false;
            }
            dt = Math.min(dt, 3);
            time += dt;
            int steps = Math.max(1, Mth.ceil(dt * 2));
            double h = dt / steps;
            for (int s = 0; s < steps && h > 0; s++) {
                x[0] = root.x;
                y[0] = root.y;
                z[0] = root.z;
                for (int i = 1; i < n; i++) {
                    double k = i / (n - 1.0), a = Math.sin(time * 0.34 - k * 5.4 + seed * 1.9), b = Math.cos(time * 0.27 - k * 4.6 + seed * 2.7);
                    // 根元の向きから、だんだん真上へ
                    double dx = dir.x * (1 - 0.6 * k) + a * 0.42 * k, dy = dir.y * (1 - k) + k * 1.0, dz = dir.z * (1 - 0.6 * k) + b * 0.42 * k, l = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    double tx = x[i - 1] + dx / l * seg, ty = y[i - 1] + dy / l * seg, tz = z[i - 1] + dz / l * seg, f = 0.55 - 0.34 * k;
                    x[i] += (tx - x[i]) * (1 - Math.pow(1 - f, h));
                    y[i] += (ty - y[i]) * (1 - Math.pow(1 - f, h));
                    z[i] += (tz - z[i]) * (1 - Math.pow(1 - f, h));
                }
            }
        }

        void draw(FxDraw d, FxStyle s, float width, int no) {
            path.clear();
            for (int i = 0; i < n; i++) {
                float k = i / (n - 1F), w = width * (k < 0.3F ? 0.55F + 0.45F * Mth.sin(k / 0.3F * Mth.HALF_PI) : (float) Math.pow(1 - (k - 0.3F) / 0.7F, 0.9)) * (1 + 0.18F * Mth.sin((float) time * 0.5F - k * 8 + no * 2.1F));
                path.add(x[i], y[i], z[i], Math.max(0.01F, w), 1);
            }
            d.ribbon(s, path);
        }

        Vec3 tip() {
            return new Vec3(x[n - 1], y[n - 1], z[n - 1]);
        }
    }

    /** 裾の下で回る炎の輪。地面に着かず、衣を下から照らす */
    static void hem(FxDraw d, FxStyle s, Vec3 at, float r, float h, float age, float power) {
        if (power <= 0.02F) return;
        d.at(at).lathe(s.erode(0.22F + 0.78F * (1 - Math.min(1, power))), 40, 9, (u, v, o) -> {
            float a = u * Mth.TWO_PI, lick = 0.5F + 0.5F * Mth.sin(a * 7 + age * 0.21F + Mth.sin(a * 3 - age * 0.13F) * 1.6F);
            o.set(r * (1.02F - 0.30F * v + 0.05F * Mth.sin(a * 5 - age * 0.3F)), h * v * (0.35F + 0.75F * lick), 1, 0.95F - 0.55F * v);
            o.erode = 0.75F * v * v;
            o.du = v * 0.12F;
        });
    }

    /** 扇の振りが残す炎の帯。通った所を覚えておき、尾から焼け落ちる */
    static final class Ato {
        private static final int MAX = 26;
        private final Vec3[] in = new Vec3[MAX], out = new Vec3[MAX];
        private final float[] when = new float[MAX], hot = new float[MAX];
        private int count;

        void add(Vec3 inner, Vec3 outer, float now, float heat) {
            if (count > 0 && now - when[0] < 0.18F) return;
            for (int i = Math.min(count, MAX - 1); i > 0; i--) {
                in[i] = in[i - 1];
                out[i] = out[i - 1];
                when[i] = when[i - 1];
                hot[i] = hot[i - 1];
            }
            in[0] = inner;
            out[0] = outer;
            when[0] = now;
            hot[0] = heat;
            count = Math.min(MAX, count + 1);
        }

        void draw(FxDraw d, FxStyle s, float now, float life) {
            while (count > 0 && now - when[count - 1] > life) count--;
            if (count < 3) return;
            Vec3 o = in[0];
            d.at(o).cloth(s, Math.min(48, (count - 1) * 3), 6, (u, v, q) -> {
                float f = u * (count - 1);
                int i = Math.min(count - 2, (int) f);
                float t = f - i, age = Mth.lerp(t, now - when[i], now - when[i + 1]) / life, h = Mth.lerp(t, hot[i], hot[i + 1]);
                Vec3 a = spline(in, i, t), b = spline(out, i, t);
                double w = v + 0.10 * age * Math.sin(u * 21 + v * 5), rise = age * age * 0.9;
                q.set((float) (a.x + (b.x - a.x) * w - o.x), (float) (a.y + (b.y - a.y) * w - o.y + rise), (float) (a.z + (b.z - a.z) * w - o.z));
                q.heat = Mth.clamp(1.1F - 0.8F * age - 0.35F * (1 - v), 0.05F, 1.2F);
                q.erode = Mth.clamp((1 - h) + 0.08F + 1.05F * age + 0.30F * (1 - v) * (1 - v), 0, 1);
            });
        }

        private Vec3 spline(Vec3[] p, int i, float t) {
            Vec3 a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], e = p[Math.min(count - 1, i + 2)];
            float t2 = t * t, t3 = t2 * t;
            return a.scale(-0.5F * t3 + t2 - 0.5F * t).add(b.scale(1.5F * t3 - 2.5F * t2 + 1)).add(c.scale(-1.5F * t3 + 2 * t2 + 0.5F * t)).add(e.scale(0.5F * t3 - 0.5F * t2));
        }
    }
}
