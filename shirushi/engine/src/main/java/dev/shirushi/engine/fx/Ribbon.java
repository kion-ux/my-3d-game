package dev.shirushi.engine.fx;

import dev.shirushi.engine.gl.Shader;
import dev.shirushi.engine.gl.VertexStream;
import dev.shirushi.engine.math.MathX;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 時間とともに消える軌跡。二通りの使い方がある。
 * push(p, 幅) … カメラを向く帯（飛び道具の尾、光の筋）
 * push(根元, 先端) … 刃が通った面そのもの（刀・苦無の振り）
 */
public final class Ribbon {
    private static final class P { final Vector3f a = new Vector3f(), b = new Vector3f(); float width, age; boolean blade; }

    private final List<P> pts = new ArrayList<>();
    private final float life;
    private final int maxPoints;

    public Ribbon(float lifeSec, int maxPoints) { this.life = lifeSec; this.maxPoints = maxPoints; }

    public void push(Vector3f p, float width) { add(p, p, width, false); }

    public void push(Vector3f base, Vector3f tip) { add(base, tip, 0, true); }

    private void add(Vector3f a, Vector3f b, float w, boolean blade) {
        if (!pts.isEmpty()) {
            P l = pts.get(pts.size() - 1);
            if (l.b.distanceSquared(b) < 1e-6f && l.a.distanceSquared(a) < 1e-6f) { l.age = 0; return; }
        }
        P p = new P();
        p.a.set(a); p.b.set(b); p.width = w; p.blade = blade;
        pts.add(p);
        if (pts.size() > maxPoints) pts.remove(0);
    }

    public void update(float dt) {
        for (P p : pts) p.age += dt;
        pts.removeIf(p -> p.age >= life);
    }

    public boolean isEmpty() { return pts.size() < 2; }

    public void clear() { pts.clear(); }

    /** 原点が動いたとき、過去の点を世界に留めるために引く。 */
    public void shift(float dx, float dy, float dz) { for (P p : pts) { p.a.sub(dx, dy, dz); p.b.sub(dx, dy, dz); } }

    /** uv.x=古い0→新しい1, uv.y=根元0→先端1（帯では端→端）。aData.x=その点の年齢0..1。 */
    public void render(FxContext c, Shader s, float r, float g, float b, float alpha) {
        int n = pts.size();
        if (n < 2) return;
        VertexStream vs = c.stream();
        final int sub = 4;
        Vector3f camL = c.cameraLocal(new Vector3f()), t = new Vector3f(), side = new Vector3f(), prevSide = new Vector3f();
        Vector3f a = new Vector3f(), e = new Vector3f(), pa = new Vector3f(), pe = new Vector3f(), nx = new Vector3f();
        float pu = 0, pAge = 0;
        int total = (n - 1) * sub;
        for (int k = 0; k <= total; k++) {
            int i = Math.min(n - 2, k / sub);
            float f = k == total ? 1f : (k % sub) / (float) sub;
            P p0 = pts.get(Math.max(0, i - 1)), p1 = pts.get(i), p2 = pts.get(i + 1), p3 = pts.get(Math.min(n - 1, i + 2));
            spline(p0.a, p1.a, p2.a, p3.a, f, a);
            float ag = MathX.lerp(p1.age, p2.age, f) / life, u = k / (float) total;
            if (p1.blade) spline(p0.b, p1.b, p2.b, p3.b, f, e);
            else {
                float w = MathX.lerp(p1.width, p2.width, f) * 0.5f;
                spline(p0.a, p1.a, p2.a, p3.a, Math.min(1, f + 0.05f), t);
                t.sub(a);
                if (t.lengthSquared() < 1e-12f) t.set(p2.a).sub(p1.a);
                side.set(camL).sub(a).cross(t);
                if (side.lengthSquared() < 1e-12f) side.set(prevSide); else side.normalize();
                if (prevSide.lengthSquared() > 0 && side.dot(prevSide) < 0) side.negate();
                prevSide.set(side);
                e.set(a).fma(w, side);
                a.fma(-w, side);
            }
            if (k > 0) {
                nx.set(e).sub(a);
                vs.vertex(pa.x, pa.y, pa.z, pu, 0, r, g, b, alpha, nx.x, nx.y, nx.z, pAge, 0, 0, 0);
                vs.vertex(pe.x, pe.y, pe.z, pu, 1, r, g, b, alpha, nx.x, nx.y, nx.z, pAge, 0, 0, 0);
                vs.vertex(e.x, e.y, e.z, u, 1, r, g, b, alpha, nx.x, nx.y, nx.z, ag, 0, 0, 0);
                vs.vertex(a.x, a.y, a.z, u, 0, r, g, b, alpha, nx.x, nx.y, nx.z, ag, 0, 0, 0);
            }
            pa.set(a); pe.set(e); pu = u; pAge = ag;
        }
        c.flushQuads(s);
    }

    private static void spline(Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3, float t, Vector3f out) {
        out.set(cr(p0.x, p1.x, p2.x, p3.x, t), cr(p0.y, p1.y, p2.y, p3.y, t), cr(p0.z, p1.z, p2.z, p3.z, t));
    }

    private static float cr(float a, float b, float c, float d, float t) {
        return 0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }
}
