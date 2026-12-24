package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 素手の軌跡。実際の拳と足の通った跡を描く: 拳は先の太い風の筋、蹴りは脛から爪先までが掃いた広い三日月。
 * 気を纏えば系統の色、そうでなければ白い風。
 */
final class LimbTrail {
    /** 足（または拳）の通った1点。a=爪先 b=脛の中ほど */
    private record Mark(Vec3 a, Vec3 b, float age, boolean view) {}

    /** 白い風。冷たい鋼にしない */
    private static final FxRamp KAZE = FxRamp.stops(0F, 0xA9B7BD, 0.4F, 0xDDE6E6, 0.75F, 0xF8FAF6, 1F, 0xFFFFFF);
    private static final float KEEP = 5.5F;

    private LimbTrail() {}

    static void play(MeleeCut cut) {
        String edge = cut.move.edge == null ? cut.style.edge : cut.move.edge;
        for (String bone : edge.split("\\+")) limb(cut, bone.split(":")[0]);
    }

    private static void limb(MeleeCut cut, String bone) {
        boolean kick = bone.startsWith("shin") || bone.startsWith("foot");
        String q = bone.substring(bone.length() - 1);
        List<Mark> marks = new ArrayList<>();
        FxPose pose = new FxPose();
        FxRamp ramp = cut.chi ? Kiken.ramp(cut.fx) : KAZE;
        boolean slow = cut.move.kind == MeleeMove.Kind.SLAM || cut.move.kind == MeleeMove.Kind.SPRINT || cut.move.isFinisher();
        float lead = slow ? 3.4F : 2.4F;
        FxStyle body = FxStyle.tile("slash", "noise").uvA(1, 1).uvB(2, 0.8F).warp(0.05F).calm(0.6F).ramp(ramp).glow(cut.chi ? 0.45F : 0.15F).bloom(cut.chi ? 0.5F : 0.15F).lit(cut.chi ? 0 : 0.35F).edge(0.03F, 0.14F).edgeSoft(0.16F).soft(0.05F);
        FxStyle core = FxStyle.strip().ramp(ramp).heat(1.3F).glow(cut.chi ? 0.75F : 0.35F).bloom(cut.chi ? 0.8F : 0.25F).soft(0).bias(0.1F);
        FxPath path = new FxPath();
        cut.draw(9, (d, age) -> {
            boolean own = cut.own();
            if (age >= cut.hit - lead && age <= cut.hit + 1.5F && !(own && kick)) {
                Mark last = marks.isEmpty() ? null : marks.get(marks.size() - 1);
                if (last == null || age - last.age > 0.03F) {
                    Mark m;
                    if (kick) {
                        String foot = "foot_" + q, shin = "shin_" + q;
                        m = new Mark(BoneSources.pos(cut.who, foot, d.partial(), 0, -2, -3), BoneSources.pos(cut.who, shin, d.partial(), 0, 0, 0), age, false);
                    } else {
                        FxAnchor.bone(cut.who, "hand_" + q).resolve(d.partial(), pose);
                        m = new Mark(pose.pos(), pose.pos(), age, pose.view);
                    }
                    if (last != null && last.view != m.view) marks.clear();
                    if (last == null || m.a.distanceToSqr(last.a) > 4.0E-4) marks.add(m);
                }
            }
            marks.removeIf(m -> age - m.age > KEEP);
            if (marks.size() < 3) return;
            float gone = Mth.clamp((age - cut.hit - 0.8F) / 5F, 0, 1);
            if (gone >= 1) return;
            if (kick) sweep(d, body, core, path, marks, gone, cut.chi);
            else streak(d, core, path, marks, gone, cut.chi, own);
        });
    }

    private static Vec3 at(List<Mark> m, float k, boolean tip) {
        float x = Mth.clamp(k, 0, 1) * (m.size() - 1);
        int i = Math.min(m.size() - 2, (int) x);
        float t = x - i, t2 = t * t, t3 = t2 * t;
        Vec3 p0 = p(m, i - 1, tip), p1 = p(m, i, tip), p2 = p(m, i + 1, tip), p3 = p(m, i + 2, tip);
        return p1.scale(1.5 * t3 - 2.5 * t2 + 1).add(p0.scale(-0.5 * t3 + t2 - 0.5 * t)).add(p2.scale(-1.5 * t3 + 2 * t2 + 0.5 * t)).add(p3.scale(0.5 * t3 - 0.5 * t2));
    }

    private static Vec3 p(List<Mark> m, int i, boolean tip) {
        Mark k = m.get(Mth.clamp(i, 0, m.size() - 1));
        return tip ? k.a : k.b;
    }

    private static void sweep(FxDraw d, FxStyle body, FxStyle core, FxPath path, List<Mark> m, float gone, boolean chi) {
        Vec3 o = m.get(m.size() - 1).a;
        float from = gone * 0.55F;
        d.at(o).cloth(body.alpha(chi ? 0.9F : 0.62F).erode(0.08F + 0.9F * gone), 26, 3, (u, v, n) -> {
            float k = from + (1 - from) * u;
            Vec3 a = at(m, k, true), b = at(m, k, false);
            // 爪先が濃く、脛へ向かって細る。尾は針の先になる
            float wide = (float) Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.004F, 0.996F), 1.9)), 0.7) * (1 - 0.5F * gone);
            Vec3 w = a.add(a.subtract(b).scale(0.16)).lerp(b, (1 - v) * 0.95 * wide).subtract(o);
            n.set((float) w.x, (float) w.y, (float) w.z);
            n.heat = 0.42F + 0.62F * v;
        });
        path.clear();
        for (int i = 0; i <= 26; i++) {
            float u = i / 26F, k = from + (1 - from) * u;
            Vec3 a = at(m, k, true), b = at(m, k, false), w = a.add(a.subtract(b).scale(0.16));
            path.add(w.x, w.y, w.z, 0.035F * (float) Math.sin(Math.PI * Mth.clamp(u, 0.01F, 0.99F)) * (1 - gone), chi ? 1 : 0.8F);
        }
        d.ribbon(core, path);
    }

    private static void streak(FxDraw d, FxStyle core, FxPath path, List<Mark> m, float gone, boolean chi, boolean own) {
        path.clear();
        float w = (chi ? 0.085F : 0.05F) * (own ? 0.55F : 1), from = gone * 0.8F;
        for (int i = 0; i <= 20; i++) {
            float u = i / 20F;
            Vec3 a = at(m, from + (1 - from) * u, true);
            path.add(a.x, a.y, a.z, w * (float) Math.pow(u, 1.4) * (1 - gone), (own ? 0.35F : 0.7F) * u);
        }
        FxPose view = new FxPose().set(m.get(0).view, path.point(20).x, path.point(20).y, path.point(20).z);
        view.rot.identity();
        d.anchor(view).ribbon(core, path);
    }
}
