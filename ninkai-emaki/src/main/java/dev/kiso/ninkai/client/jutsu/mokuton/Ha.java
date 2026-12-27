package dev.kiso.ninkai.client.jutsu.mokuton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.util.NkId;
import java.util.Arrays;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 一枚ずつ置く葉。毎フレーム {@link #clear} して {@link #put} を重ね、{@link #draw} で一度に描く。
 * 絵は fx_mesh/mokuton/maku の 8 種: 0-2 若葉 / 3-4 日に透けた葉 / 5 紅の差した新芽 / 6 影の葉 / 7 下地。
 */
final class Ha {
    static final ResourceLocation MAKU = NkId.of("textures/fx_mesh/mokuton/maku.png");
    private static final int MAI = 48;
    private float[] v;
    private int n;
    private Vec3 o = Vec3.ZERO;

    Ha(int max) {
        v = new float[max * MAI];
    }

    static FxStyle style() {
        return FxStyle.texture(MAKU).lit(0.85F).soft(0).solid(true);
    }

    Ha clear(Vec3 origin) {
        o = origin;
        n = 0;
        return this;
    }

    int count() {
        return n / MAI;
    }

    /** 付け根 at から along へ伸びる葉。nor=表の向き、bend=先の沈み（長さに対する割合） */
    Ha put(Vec3 at, Vec3 along, Vec3 nor, float len, float wide, float bend, int cell, float shade) {
        if (n + MAI > v.length || len < 0.01F) return this;
        Vec3 a = along.normalize(), w = a.cross(nor);
        w = (w.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : w.normalize()).scale(wide * 0.5);
        Vec3 up = w.cross(a).normalize(), m = at.add(a.scale(len * 0.52)).add(up.scale(len * 0.10)), b = at.add(a.scale(len)).subtract(up.scale(len * bend));
        float u0 = cell / 8F + 0.002F, u1 = u0 + 0.121F;
        vert(at.subtract(w), u0, 0, shade * 0.72F);
        vert(at.add(w), u1, 0, shade * 0.72F);
        vert(m.add(w), u1, 0.5F, shade);
        vert(m.subtract(w), u0, 0.5F, shade);
        vert(m.subtract(w), u0, 0.5F, shade);
        vert(m.add(w), u1, 0.5F, shade);
        vert(b.add(w), u1, 1, Math.min(1, shade * 1.08F));
        vert(b.subtract(w), u0, 1, Math.min(1, shade * 1.08F));
        return this;
    }

    private void vert(Vec3 p, float u, float w, float shade) {
        v[n++] = (float) (p.x - o.x);
        v[n++] = (float) (p.y - o.y);
        v[n++] = (float) (p.z - o.z);
        v[n++] = u;
        v[n++] = w;
        v[n++] = shade;
    }

    void draw(FxDraw d, FxStyle s) {
        if (n > 0) d.at(o).mesh(s, n == v.length ? v : Arrays.copyOf(v, n));
    }

    /** 葉の付け根の場所と種類（剥がれて舞う時の出発点）。x y z 種類 */
    float[] roots(Vec3 from) {
        float[] r = new float[count() * 4];
        for (int i = 0; i < count(); i++) {
            int k = i * MAI + 12;
            r[i * 4] = (float) (v[k] + o.x - from.x);
            r[i * 4 + 1] = (float) (v[k + 1] + o.y - from.y);
            r[i * 4 + 2] = (float) (v[k + 2] + o.z - from.z);
            r[i * 4 + 3] = Mth.floor(v[k + 3] * 8);
        }
        return r;
    }
}
