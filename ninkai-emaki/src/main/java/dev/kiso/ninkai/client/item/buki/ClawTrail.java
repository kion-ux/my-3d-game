package dev.kiso.ninkai.client.item.buki;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 手甲鉤の軌跡: 四本の爪先が通った跡に、細い平行な裂け目が四筋だけ走り、外の筋からすぐに消える */
final class ClawTrail {
    /** 前腕の骨から見た、四本の爪の少し先(px)。相手の体の前を走るように、爪より伸ばす */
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
        float end = cut.hit + 1.6F + (again.length == 0 ? 0 : again[again.length - 1]), keep = 4F;
        FxStyle line = FxStyle.strip().ramp(KIZU).heat(1.5F).glow(0.55F).bloom(0.4F).soft(0).bias(0.08F), rim = FxStyle.strip().ramp(FxRamp.INK).glow(0).bloom(0).soft(0).bias(-0.04F).alpha(0.55F);
        FxPath path = new FxPath(), back = new FxPath();
        View[] seen = view(cut, side);
        double[] struck = new double[seen.length];
        java.util.Arrays.fill(struck, Double.NaN);
        cut.draw((int) (end - cut.hit + keep) + 1, (d, age) -> {
            boolean own = cut.own();
            if (own && seen.length > 0) {
                marks.clear();
                glance(cut, d, seen, struck, line, path, age);
                return;
            }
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
            for (int c = 0; c < 4; c++) {
                path.clear();
                float late = Mth.clamp(from + (c == 0 || c == 3 ? 0.10F : 0), 0, 0.95F);
                for (int i = 0; i <= N; i++) {
                    float u = i / (float) N;
                    Vec3 w = at(marks, late + (1 - late) * u, c);
                    path.add(w.x, w.y, w.z, (own ? 0.011F : 0.030F) * taper(u) * (1 - gone), own ? 0.75F : 1F);
                }
                if (!own) to.ribbon(rim, wide(path, back, 2.1F));
                to.ribbon(line, path);
            }
        });
    }

    /** 一人称の一掻き: 当たりの tick と、爪先が画面を走る弧の三点（中央からの傾き） */
    private record View(float hit, double[] a, double[] h, double[] b) {}

    /** 一人称の腕の動きから、この手が掻く所だけを読む。構え直しの動きは拾わない */
    private static View[] view(MeleeCut cut, int side) {
        Read c = Read.of(cut.move.anim);
        Clip.Hand h = c == null ? null : side == 0 ? c.clip.firstPerson.right() : c.clip.firstPerson.left();
        if (h == null) return new View[0];
        List<View> out = new ArrayList<>();
        int[] again = cut.move.again();
        for (int i = -1; i < again.length; i++) {
            int more = i < 0 ? 0 : again[i];
            double[] a = tip(h, c.hit + more - 1.1F), m = tip(h, c.hit + more - 0.1F), b = tip(h, c.hit + more + 0.7F);
            if (Math.hypot(b[0] - a[0], b[1] - a[1]) < 0.22) continue;
            out.add(new View(cut.hit + more / cut.speed, a, m, b));
        }
        return out.toArray(new View[0]);
    }

    private record Read(Clip clip, float hit) {
        static Read of(String anim) {
            var id = dev.kiso.ninkai.util.NkId.of("player/" + anim);
            if (!ClipLibrary.has(id)) return null;
            Clip c = ClipLibrary.get(id);
            if (c.firstPerson == null) return null;
            for (Clip.Event e : c.events) if (e.id().equals("hit")) return new Read(c, e.time());
            return null;
        }
    }

    private static double[] tip(Clip.Hand h, float t) {
        Vector3f r = h.rot().sample(t, new Vector3f()), p = h.pos().sample(t, new Vector3f());
        Vector3f v = new Quaternionf().rotationZYX(r.z * Mth.DEG_TO_RAD, r.y * Mth.DEG_TO_RAD, r.x * Mth.DEG_TO_RAD).transform(new Vector3f(0F, -10F, -2F)).add(p);
        double z = Math.max(7, -v.z);
        return new double[] {Mth.clamp(v.x / z, -0.85, 0.85), Mth.clamp(v.y / z, -0.50, 0.55)};
    }

    /** 相手の手前に、四本のなめらかな弧。振り抜きで走り、三こまで後ろから消える */
    private static void glance(MeleeCut cut, FxDraw d, View[] seen, double[] struck, FxStyle line, FxPath path, float age) {
        double now = cut.who.level().getGameTime() + (double) d.partial(), far = 1.3;
        for (int k = 0; k < seen.length; k++) {
            View v = seen[k];
            float past = age - v.hit;
            if (past < -1F) continue;
            if (Double.isNaN(struck[k])) {
                if (past > 3F) continue;
                struck[k] = now;
            }
            float since = (float) (now - struck[k]), head = Mth.clamp(since / 1.3F, 0, 1), gone = Mth.clamp((since - 1.2F) / 2.6F, 0, 1);
            if (head <= 0.04F || gone >= 1) continue;
            double dx = v.b[0] - v.a[0], dy = v.b[1] - v.a[1], l = Math.hypot(dx, dy), nx = -dy / l, ny = dx / l;
            // 弧の膨らみは、当たりの所の外れ具合から。折れて見えるほどは曲げない
            double mx = (v.a[0] + v.b[0]) / 2, my = (v.a[1] + v.b[1]) / 2, off = (v.h[0] - mx) * nx + (v.h[1] - my) * ny, bow = Mth.clamp(off, -0.22 * l, 0.22 * l);
            if (Math.abs(bow) < 0.08 * l) bow = 0.10 * l * (nx * mx + ny * (my + 0.6) < 0 ? -1 : 1);
            Vec3 o = new Vec3(mx * far, my * far, -far);
            FxPose p = new FxPose().set(true, o.x, o.y, o.z);
            p.rot.identity();
            FxDraw to = d.anchor(p);
            for (int c = 0; c < 4; c++) {
                double gap = (c - 1.5) * 0.062, slip = (c == 0 ? 0.10 : c == 3 ? 0.06 : 0), lo = slip + 0.92 * gone * gone, hi = head * (1 - slip * 0.6);
                if (hi - lo < 0.04) continue;
                path.clear();
                for (int i = 0; i <= N; i++) {
                    double u = Mth.lerp(i / (double) N, lo, hi), w = u * 2 - 1, q = bow * (1 - w * w) + gap * (0.72 + 0.28 * (1 - w * w));
                    path.add((mx + dx * w * 0.5 + nx * q) * far, (my + dy * w * 0.5 + ny * q) * far, -far, 0.0135F * taper(i / (float) N) * (1 - 0.7F * gone), 0.95F);
                }
                to.at(o).ribbon(line, path);
            }
        }
    }

    /** 白い筋の外に、細い墨の縁 */
    private static FxPath wide(FxPath p, FxPath out, float k) {
        out.clear();
        for (int i = 0; i <= N; i++) out.add(p.point(i).x, p.point(i).y, p.point(i).z, p.w(i) * k, 1);
        return out;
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
        for (int i = 0; i < 4; i++) tip[i] = new Vec3(m.transformPosition(new Vector3f(TIP_X[i], -15.5F, -2.2F)));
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
