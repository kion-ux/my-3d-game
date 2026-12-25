package dev.kiso.ninkai.client.item.buki;

import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.model.BoneSources;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 手甲鉤の軌跡: 四本の爪先が通った跡に、平行な四筋の白い傷が走り、外の筋から消える */
final class ClawTrail {
    /** 前腕の骨から見た、四本の爪先(px)。根もとの側は少し手前 */
    private static final float[] TIP_X = {-2.2F, -0.73F, 0.73F, 2.2F};
    private static final FxRamp KIZU = FxRamp.stops(0F, 0x8F9CA8, 0.4F, 0xD3DDE4, 0.75F, 0xF6FAFC, 1F, 0xFFFFFF);
    private static final int N = 22;

    /** ある瞬間の爪先四つ */
    private record Mark(Vec3[] tip, Vec3 pivot, float age, boolean view) {}

    private ClawTrail() {}

    static void play(MeleeCut cut) {
        String edge = cut.move.edge == null ? cut.style.edge : cut.move.edge;
        for (String b : edge.split("\\+")) hand(cut, b.charAt(b.length() - 1) == 'l' ? 1 : 0);
    }

    private static void hand(MeleeCut cut, int side) {
        List<Mark> marks = new ArrayList<>();
        int[] again = cut.move.again();
        float end = cut.hit + 1.6F + (again.length == 0 ? 0 : again[again.length - 1]), keep = again.length == 0 ? 7F : 3.6F;
        FxStyle line = FxStyle.strip().ramp(KIZU).heat(1.3F).glow(0.45F).bloom(0.35F).soft(0).bias(0.08F);
        FxStyle wind = FxStyle.tile("wind", "noise").uvA(0.8F, 0.6F).uvB(1.4F, 0.9F).calm(0.7F).ramp(KIZU).glow(0.15F).bloom(0.15F).lit(0.3F).edge(0.02F, 0.14F).edgeSoft(0.2F).soft(0.05F);
        FxPath path = new FxPath();
        cut.draw((int) (end - cut.hit + keep) + 1, (d, age) -> {
            boolean own = cut.own();
            if (age >= cut.hit - 2.8F && age <= end) mark(cut, side, own, d.partial(), age, marks);
            marks.removeIf(m -> age - m.age > keep);
            float gone = Mth.clamp((age - end) / (keep - 1.6F), 0, 1);
            if (marks.size() < 3 || gone >= 1) return;
            Vec3 o = marks.get(marks.size() - 1).tip[1];
            FxDraw to = d;
            if (own) {
                FxPose p = new FxPose().set(true, o.x, o.y, o.z);
                p.rot.identity();
                to = d.anchor(p);
            }
            float from = 0.7F * gone;
            to.at(o).cloth(wind.alpha((own ? 0.22F : 0.42F) * (1 - gone)).erode(gone), N, 3, (u, v, n) -> {
                float k = from + (1 - from) * u, fat = taper(u);
                Vec3 a = at(marks, k, 0), b = at(marks, k, 3), w = a.lerp(b, 0.5 + (v - 0.5) * fat).subtract(o);
                n.set((float) w.x, (float) w.y, (float) w.z);
                n.heat = 0.8F;
            });
            for (int c = 0; c < 4; c++) {
                path.clear();
                float late = Mth.clamp(from + (c == 0 || c == 3 ? 0.10F : 0), 0, 0.95F);
                for (int i = 0; i <= N; i++) {
                    float u = i / (float) N;
                    Vec3 w = at(marks, late + (1 - late) * u, c);
                    path.add(w.x, w.y, w.z, (own ? 0.012F : 0.034F) * taper(u) * (1 - gone), own ? 0.7F : 0.95F);
                }
                to.ribbon(line, path);
            }
        });
    }

    private static float taper(float u) {
        return (float) Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.004F, 0.996F), 1.6)), 0.8);
    }

    private static void mark(MeleeCut cut, int side, boolean own, float partial, float age, List<Mark> marks) {
        Mark last = marks.isEmpty() ? null : marks.get(marks.size() - 1);
        if (last != null && last.view != own) {
            marks.clear();
            last = null;
        }
        if (last != null && age - last.age < 0.04F) return;
        Matrix4f m = new Matrix4f();
        if (own ? !FirstPerson.arm(side, m) : !BoneSources.matrix(cut.who, side == 0 ? "forearm_r" : "forearm_l", partial, m)) return;
        Vec3[] tip = new Vec3[4];
        for (int i = 0; i < 4; i++) tip[i] = new Vec3(m.transformPosition(new Vector3f(TIP_X[i], -12.2F, -2.4F)));
        Mark now = new Mark(tip, new Vec3(m.transformPosition(new Vector3f(0F, 5F, 0F))), age, own);
        if (last != null) {
            // こまの間は、肩のまわりの弧で埋める
            int n = (int) Math.min(7, last.tip[1].distanceTo(tip[1]) / (own ? 0.10 : 0.16));
            for (int i = 1; i < n; i++) {
                float k = i / (float) n;
                Vec3 o = last.pivot.lerp(now.pivot, k);
                Vec3[] q = new Vec3[4];
                for (int c = 0; c < 4; c++) {
                    Vec3 v = last.tip[c].lerp(tip[c], k).subtract(o);
                    double l = Mth.lerp(k, last.tip[c].distanceTo(last.pivot), tip[c].distanceTo(now.pivot));
                    q[c] = v.lengthSqr() < 0.01 ? o.add(v) : o.add(v.normalize().scale(l));
                }
                marks.add(new Mark(q, o, Mth.lerp(k, last.age, age), own));
            }
        }
        marks.add(now);
    }

    private static Vec3 at(List<Mark> m, float k, int c) {
        float x = Mth.clamp(k, 0, 1) * (m.size() - 1);
        int i = Math.min(m.size() - 2, (int) x);
        float t = x - i, t2 = t * t, t3 = t2 * t;
        Vec3 p0 = p(m, i - 1, c), p1 = p(m, i, c), p2 = p(m, i + 1, c), p3 = p(m, i + 2, c);
        return p1.scale(1.5 * t3 - 2.5 * t2 + 1).add(p0.scale(-0.5 * t3 + t2 - 0.5 * t)).add(p2.scale(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(p3.scale(0.5 * t3 - 0.5 * t2));
    }

    private static Vec3 p(List<Mark> m, int i, int c) {
        return m.get(Mth.clamp(i, 0, m.size() - 1)).tip[c];
    }
}
