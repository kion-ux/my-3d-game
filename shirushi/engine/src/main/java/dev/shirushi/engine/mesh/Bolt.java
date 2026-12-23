package dev.shirushi.engine.mesh;

import dev.shirushi.engine.math.Rand;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 稲妻の骨格。中点変位で折れ、途中から枝が分かれる。 */
public final class Bolt {
    /** 一本の折れ線。width は幹1に対する太さ、start は幹の根元からの割合（伸びる演出用）。 */
    public record Strand(List<Vector3f> points, float width, float start) {}

    private Bolt() {}

    /**
     * @param chaos  折れの大きさ（長さに対する比。0.1〜0.25が稲妻らしい）
     * @param detail 分割の深さ（5なら33点）
     * @param branches 枝の本数
     */
    public static List<Strand> make(Vector3f from, Vector3f to, float chaos, int detail, int branches, long seed) {
        Rand r = new Rand(seed);
        List<Strand> out = new ArrayList<>();
        List<Vector3f> trunk = displace(from, to, chaos, detail, r);
        out.add(new Strand(trunk, 1f, 0f));
        float len = from.distance(to);
        Vector3f dir = new Vector3f(to).sub(from).normalize();
        for (int i = 0; i < branches; i++) {
            float s = r.range(0.12f, 0.85f);
            int k = Math.min(trunk.size() - 2, Math.max(1, (int) (s * trunk.size())));
            Vector3f a = trunk.get(k), d = r.inCone(dir, 0.9f, new Vector3f());
            float bl = len * r.range(0.12f, 0.35f) * (1f - s * 0.5f);
            Vector3f b = new Vector3f(a).add(d.mul(bl));
            List<Vector3f> br = displace(a, b, chaos * 1.25f, Math.max(2, detail - 2), r);
            out.add(new Strand(br, r.range(0.3f, 0.55f), s));
            if (r.chance(0.5f)) {
                Vector3f c = br.get(br.size() / 2), e = new Vector3f(c).add(r.inCone(dir, 1.1f, new Vector3f()).mul(bl * 0.5f));
                out.add(new Strand(displace(c, e, chaos * 1.4f, Math.max(2, detail - 3), r), 0.22f, s + 0.1f));
            }
        }
        return out;
    }

    private static List<Vector3f> displace(Vector3f from, Vector3f to, float chaos, int detail, Rand r) {
        List<Vector3f> p = new ArrayList<>(List.of(new Vector3f(from), new Vector3f(to)));
        float amp = from.distance(to) * chaos;
        Vector3f off = new Vector3f(), dir = new Vector3f(to).sub(from).normalize();
        for (int d = 0; d < detail; d++) {
            List<Vector3f> q = new ArrayList<>(p.size() * 2);
            for (int i = 0; i < p.size() - 1; i++) {
                Vector3f a = p.get(i), b = p.get(i + 1);
                q.add(a);
                r.onSphere(off);
                off.sub(new Vector3f(dir).mul(off.dot(dir) * 0.7f)).mul(amp * r.range(0.4f, 1f));
                q.add(new Vector3f(a).lerp(b, r.range(0.4f, 0.6f)).add(off));
            }
            q.add(p.get(p.size() - 1));
            p = q;
            amp *= 0.52f;
        }
        return p;
    }
}
