package dev.kiso.ninkai.client.fx.stage;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 空に残る、絵の具のような太い筆跡（槍の穂・爪・龍の尾・大きな腕の振り）。先頭の場所を毎フレーム渡すと、
 * 筆の毛の筋を引きながら伸び、古い所から掠れて千切れる。
 *
 * <pre>
 * BrushTrail fude = new BrushTrail(SHU, 14);                       // 色の階段と、残る tick
 * c.draw(-1, (d, t, age) -> fude.add(d.time(), tip, across, 0.9F).draw(d));
 * </pre>
 */
public final class BrushTrail {
    private record Dab(Vec3 at, Vec3 across, float width, float time, float dist) {}

    private static final int MAX = 96;
    private final Deque<Dab> dabs = new ArrayDeque<>();
    private final float life;
    private final FxStyle rim, body, core;
    private float time;
    private boolean lifted = true;

    /** @param life 1点が残る tick */
    public BrushTrail(FxRamp ramp, float life) {
        this.life = life;
        rim = FxStyle.tile("fude", "noise").uvA(1, 0.8F).uvB(1, 1.4F).calm(0.25F).ramp(ramp).heat(0.55F).glow(0).bloom(0.1F).edge(0.02F, 0.34F).edgeSoft(0.10F).soft(0);
        body = FxStyle.tile("fude", "noise").uvA(1, 0.55F).uvB(1, 1.1F).calm(0.20F).ramp(ramp).heat(1.05F).glow(0.10F).bloom(0.35F).edge(0.02F, 0.26F).edgeSoft(0.08F).soft(0);
        core = FxStyle.tile("fude", "noise").uvA(1, 0.35F).uvB(1, 0.8F).calm(0.10F).ramp(ramp).heat(1.75F).glow(0.55F).bloom(0.8F).edge(0.02F, 0.40F).edgeSoft(0.16F).soft(0);
    }

    /** 素材を直接いじる（0=縁 1=胴 2=芯） */
    public FxStyle layer(int i) {
        return i == 0 ? rim : i == 1 ? body : core;
    }

    /** @param across 筆の幅の向き（例: 柄の向き） @param width 幅の半分 */
    public BrushTrail add(float now, Vec3 at, Vec3 across, float width) {
        time = now;
        Dab l = lifted ? null : dabs.peekFirst();
        if (lifted) dabs.clear();
        lifted = false;
        double gap = l == null ? 1 : at.distanceTo(l.at);
        if (l != null && gap < width * 0.12) return this;
        Vec3 w = across.normalize();
        if (l != null && w.dot(l.across) < 0) w = w.scale(-1);
        dabs.addFirst(new Dab(at, w, width, now, l == null ? 0 : l.dist + (float) gap));
        while (dabs.size() > MAX) dabs.removeLast();
        return this;
    }

    /** 筆を離す。残りは掠れて消え、次の add から新しい筆跡になる */
    public void lift() {
        lifted = true;
    }

    public BrushTrail draw(FxDraw d) {
        time = d.time();
        while (!dabs.isEmpty() && time - dabs.peekLast().time > life) dabs.removeLast();
        int n = dabs.size();
        if (n < 3) return this;
        Dab[] q = dabs.toArray(new Dab[0]);
        Vec3 o = q[0].at;
        float len = Math.max(0.5F, q[0].dist - q[n - 1].dist), rep = Math.max(0.4F, len / (q[0].width * 7));
        int cols = Math.min(120, n * 4);
        d.at(o);
        for (int k = 0; k < 3; k++) {
            FxStyle s = layer(k);
            // 模様は筆跡に貼り付いたまま動かない
            s.uvA(rep, k == 0 ? 0.8F : k == 1 ? 0.55F : 0.35F);
            float wide = k == 0 ? 1.12F : k == 1 ? 1 : 0.55F, slip = k == 2 ? -0.18F : 0, up = k * 0.012F;
            d.cloth(s, cols, 4, (u, v, p) -> {
                float f = u * (n - 1);
                int i = Math.min(n - 2, (int) f);
                float t = f - i;
                Dab a = q[i], b = q[i + 1];
                Vec3 at = spline(q[Math.max(0, i - 1)].at, a.at, b.at, q[Math.min(n - 1, i + 2)].at, t), w = spline(q[Math.max(0, i - 1)].across, a.across, b.across, q[Math.min(n - 1, i + 2)].across, t);
                float old = Mth.clamp((time - Mth.lerp(t, a.time, b.time)) / life, 0, 1), width = Mth.lerp(t, a.width, b.width);
                // 入りは細く、すぐ太り、終わりで掠れる
                float press = Math.min(1, 0.25F + u * 9) * (1 - 0.35F * old * old), h = ((v * 2 - 1) * wide + slip) * width * press;
                p.set((float) (at.x - o.x + w.x * h), (float) (at.y - o.y + w.y * h) + up, (float) (at.z - o.z + w.z * h));
                p.heat = 1.12F - 0.60F * old;
                p.erode = Mth.clamp((old - 0.25F) / 0.75F, 0, 1);
            });
        }
        return this;
    }

    private static Vec3 spline(Vec3 a, Vec3 b, Vec3 c, Vec3 e, float t) {
        return b.scale(2).add(c.subtract(a).scale(t)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(e).scale(t * t)).add(b.scale(3).subtract(a).subtract(c.scale(3)).add(e).scale(t * t * t)).scale(0.5);
    }
}
