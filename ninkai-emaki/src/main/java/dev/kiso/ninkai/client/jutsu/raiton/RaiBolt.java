package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁の稲妻を描く筆。光として足すのではなく、濃い縁→鮮やかな胴→白い芯を1本の帯で塗る（昼の空でも形が消えない）。
 * 折れ方は術ごとに変える: 節の数・振れ幅・太さの抑揚を {@link #kink} と {@link #line} の引数で決める。
 */
final class RaiBolt {
    static final Vec3 UP = new Vec3(0, 1, 0);

    private RaiBolt() {}

    /** 塗りの稲妻の素材 */
    static FxStyle paint(FxRamp ramp) {
        return FxStyle.strip().ramp(ramp).glow(0.18F).heat(1.5F).bloom(0.8F).soft(0);
    }

    /** 白い芯・細い放電だけに使う、足す光の素材 */
    static FxStyle light(FxRamp ramp) {
        return FxStyle.strip().ramp(ramp).glow(1).heat(1.2F).bloom(1).soft(0);
    }

    /** 0..1。術の種（大きな整数）を足しても偏らない */
    static float hash(int n) {
        int h = (n ^ n >>> 15) * 0x2C1B3C6D;
        h = (h ^ h >>> 12) * 0x297A2D39;
        return (h >>> 15 & 0xFFFF) / 65536F;
    }

    /** -1..1 */
    static float swing(int n) {
        return hash(n) * 2 - 1;
    }

    /** 手の先の世界座標。一人称では画面に見えている手の位置を世界へ直すので、手から世界へまっすぐ線を引ける */
    static Vec3 world(FxPose p) {
        if (!p.view) return p.pos();
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        return cam.getPosition().subtract(new Vec3(cam.getLeftVector()).scale(p.x)).add(new Vec3(cam.getUpVector()).scale(p.y)).subtract(new Vec3(cam.getLookVector()).scale(p.z));
    }

    /** d に直交する2本の軸のうち n 番目 */
    static Vec3 across(Vec3 d, int n) {
        Vec3 e = d.cross(Math.abs(d.y) > 0.92 ? new Vec3(1, 0, 0) : UP).normalize();
        return n == 0 ? e : e.cross(d).normalize();
    }

    /** a から b へ、左右へ交互に折れながら進む線。amp=振れ幅（ブロック）。両端は動かない */
    static Vec3[] kink(Vec3 a, Vec3 b, int n, double amp, int seed) {
        Vec3[] p = new Vec3[n + 1];
        Vec3 d = b.subtract(a), dir = d.lengthSqr() < 1.0E-8 ? UP : d.normalize(), e1 = across(dir, 0), e2 = across(dir, 1);
        float turn = hash(seed) * Mth.TWO_PI;
        p[0] = a;
        p[n] = b;
        for (int i = 1; i < n; i++) {
            float t = (i + swing(seed + i * 5) * 0.32F) / n, side = (i % 2 == 0 ? 1 : -1) * (0.35F + 0.9F * hash(seed + i * 7 + 1)), th = turn + swing(seed + i * 11) * 0.9F;
            double k = amp * side * Math.min(1, Math.min(i, n - i) * 0.75);
            p[i] = a.add(d.scale(t)).add(e1.scale(Math.cos(th) * k)).add(e2.scale(Math.sin(th) * k));
        }
        return p;
    }

    /** 折れ線を from..to（長さの割合）だけ描く。w0→w1 で細り、折れ目は尖ったまま太さを保つ */
    static void line(FxDraw d, FxStyle s, Vec3[] p, float w0, float w1, float from, float to) {
        if (to - from < 0.004F) return;
        double total = 0;
        for (int i = 1; i < p.length; i++) total += p[i].distanceTo(p[i - 1]);
        if (total < 1.0E-4) return;
        FxPath path = new FxPath();
        double at = 0, a = from * total, b = to * total;
        for (int i = 1; i < p.length; i++) {
            double len = p[i].distanceTo(p[i - 1]), end = at + len;
            if (end > a && at < b) {
                if (path.size() == 0) put(path, p[i - 1].lerp(p[i], Math.max(0, (a - at) / Math.max(1.0E-6, len))), width(w0, w1, Math.max(a, at) / total));
                boolean last = end >= b;
                Vec3 q = last ? p[i - 1].lerp(p[i], (b - at) / Math.max(1.0E-6, len)) : p[i];
                float w = width(w0, w1, Math.min(b, end) / total);
                if (!last && i < p.length - 1) {
                    double cos = p[i].subtract(p[i - 1]).normalize().dot(p[i + 1].subtract(p[i]).normalize());
                    w /= (float) Math.max(0.55, Math.sqrt(Math.max(0, (1 + cos) * 0.5)));
                }
                put(path, q, w);
                if (last) break;
            }
            at = end;
        }
        d.ribbon(s, path);
    }

    private static void put(FxPath path, Vec3 q, float w) {
        path.add(q.x, q.y, q.z, w, 1F);
    }

    private static float width(float w0, float w1, double t) {
        return Mth.lerp((float) t, w0, w1);
    }

    /** 幹の途中から先へ向かって分かれる枝 */
    static void forks(FxDraw d, FxStyle s, Vec3[] trunk, int count, double len, double amp, float w, int seed) {
        for (int i = 0; i < count; i++) {
            int k = 1 + (int) (hash(seed + i * 17) * (trunk.length - 2));
            Vec3 at = trunk[k], dir = trunk[Math.min(trunk.length - 1, k + 1)].subtract(at).normalize();
            Vec3 out = dir.add(across(dir, 0).scale(swing(seed + i * 23) * 1.3)).add(across(dir, 1).scale(swing(seed + i * 29) * 1.3)).normalize();
            line(d, s, kink(at, at.add(out.scale(len * (0.55 + 0.6 * hash(seed + i * 31)))), 4, amp, seed + i * 37), w, 0.004F, 0, 1);
        }
    }

    /** 0..1 の外では消えている、短い一生 */
    static float life(float age, float birth, float len) {
        return (age - birth) / len;
    }
}
