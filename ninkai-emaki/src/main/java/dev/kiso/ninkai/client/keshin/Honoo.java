package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 化身の中身の筆づかい。襟から昇るたてがみ、袖口からこぼれる舌、裾の下の渦。色は系統ごと */
final class Honoo {
    static final FxRamp FIRE = FxRamp.stops(0F, 0x3A0608, 0.18F, 0x9A1710, 0.40F, 0xE8440F, 0.62F, 0xFF8A20, 0.82F, 0xFFD064, 1F, 0xFFFBE4);
    static final FxRamp FIRE_DEEP = FxRamp.stops(0F, 0x1C0407, 0.30F, 0x5E0C0E, 0.60F, 0xB3240F, 0.85F, 0xF0661A, 1F, 0xFFB850);
    static final FxRamp SOOT = FxRamp.stops(0F, 0x0B0709, 0.5F, 0x241A1D, 0.85F, 0x4A3432, 1F, 0x8A5A44);

    private Honoo() {}

    /** 塗りの炎。模様は根元から先へ流れる */
    static FxStyle paint(FxRamp r, float u, float v, float speed) {
        return FxStyle.tile("flame", "noise").uvA(u, v).scrollA(speed, 0.003F).uvB(u * 1.4F, v + 1).scrollB(speed * 1.5F, -0.005F).warp(0.45F).calm(0.45F).ramp(r).glow(0.12F).bloom(0.35F).edgeSoft(0.08F);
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
