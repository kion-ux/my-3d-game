package dev.kiso.ninkai.client.combat.melee;

import dev.kiso.ninkai.client.anim.clip.Clip;
import dev.kiso.ninkai.client.anim.clip.ClipLibrary;
import dev.kiso.ninkai.client.anim.human.HumanAnimator;
import dev.kiso.ninkai.client.anim.rig.Pose;
import dev.kiso.ninkai.client.anim.rig.Rig;
import dev.kiso.ninkai.client.combat.MeleeArcs;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.model.BoneSource;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 刃の軌跡。白く太い三日月が、両端を細くして 0.35 秒残る（docs/MOTION.md 2-6）。
 * 描く度の姿勢を結ぶのではなく、クリップそのものを細かく読んで刃の通り道を出すので、こま数が少なくても角ばらない。
 * 体の物理で動いた分は、いま見えている刃に合わせてずらす。
 */
public final class BladeTrail {
    /** 刃の通った1点。a=刃先 b=刃もと */
    private record Mark(Vec3 a, Vec3 b, float t, boolean view) {}

    /** 1手分の読み物: 当たりの時刻と、正面から見た刃の走る向き・突きかどうか */
    private record Line(Clip clip, float hit, float tilt, boolean left, boolean thrust) {}

    private static final float BEFORE = 2.7F, AFTER = 2.3F, STEP = 0.14F, LAST = 7F, SPAN = 5.4F;
    private static final Map<String, Line> LINES = new HashMap<>();
    /** 紙の白。暗い側は鋼の青みを少し */
    private static final FxRamp SHIRO = FxRamp.stops(0F, 0x8FA3B8, 0.35F, 0xCBD8E4, 0.7F, 0xF4F8FB, 1F, 0xFFFFFF), SUMI = FxRamp.stops(0F, 0x0E1428, 0.6F, 0x18223E, 1F, 0x2A3A60);

    /** 一人称の筆のかすれ: 刃先側の白い毛と、内側の淡い藍の毛 */
    private static final FxRamp USUAI = FxRamp.stops(0F, 0x2C3C66, 0.45F, 0x6C82AC, 1F, 0xBFD0E6);
    private static final float KEEP = 2.8F, PEAK = 0.64F;

    private static final FxStyle SOLID = FxStyle.tile("noise", "noise").uvA(0.3F, 0.2F).uvB(1.6F, 0.8F).calm(0.92F).ramp(SHIRO).glow(0.35F).bloom(0.35F).lit(0.15F).edge(0.01F, 0.16F).edgeSoft(0.30F).soft(0.05F);

    private BladeTrail() {}

    /** 資源を読み直した時 */
    public static void forget() {
        LINES.clear();
    }

    @Nullable
    private static Line line(MeleeCut cut) {
        Line l = LINES.get(cut.move.anim);
        if (l != null && l.clip == ClipLibrary.get(NkId.of("player/" + cut.move.anim))) return l;
        if (!ClipLibrary.has(NkId.of("player/" + cut.move.anim))) return null;
        Clip c = ClipLibrary.get(NkId.of("player/" + cut.move.anim));
        if (c.firstPerson == null || c.firstPerson.right() == null || c.firstPerson.right().item() == null) return null;
        float hit = c.length * 0.4F;
        for (Clip.Event e : c.events) if (e.id().equals("hit")) hit = e.time();
        Vector3f[] p = new Vector3f[3];
        Vector3f base = new Vector3f(), dir = new Vector3f(), way = new Vector3f();
        for (int i = 0; i < 3; i++) {
            body(c, hit - 1.2F + 0.6F * i, false, base, dir);
            p[i] = new Vector3f(base).fma(16F, dir);
            if (i == 0) way.set(dir);
        }
        Vector3f v = new Vector3f(p[2]).sub(p[0]);
        // 突き: 刃の向きは変わらず、刃先が前へまっすぐ走る
        boolean thrust = v.length() > 0.5F && way.dot(dir) > 0.93F && Math.abs(new Vector3f(v).normalize().dot(dir)) > 0.55F;
        l = new Line(c, hit, (float) Math.toDegrees(v.x < 0 ? Math.atan2(-v.y, -v.x) : Math.atan2(v.y, v.x)), v.x < 0, thrust);
        LINES.put(cut.move.anim, l);
        return l;
    }

    /** この手の刃の走る向き。得物の動きでなければ null。[傾き(度), 右から左なら1] */
    @Nullable
    public static float[] way(MeleeCut cut) {
        Line l = line(cut);
        return l == null ? null : new float[] {l.tilt, l.left ? 1 : 0};
    }

    // ------------------------------------------------------------ クリップを読む

    private static final Pose POSE = new Pose();
    private static final Vector3f V = new Vector3f();
    private static final Quaternionf Q = new Quaternionf();

    private static Quaternionf euler(Vector3f deg, Quaternionf out) {
        return out.rotationZYX(deg.z * Mth.DEG_TO_RAD, deg.y * Mth.DEG_TO_RAD, deg.x * Mth.DEG_TO_RAD);
    }

    private static Quaternionf flip(Quaternionf q) {
        return q.set(q.x, -q.y, -q.z, q.w);
    }

    /** 三人称: 時刻 t の握りと刃の向き（モデル座標 px） */
    private static void body(Clip c, float t, boolean left, Vector3f base, Vector3f dir) {
        POSE.reset();
        for (Map.Entry<String, Clip.Bone> en : c.bones.entrySet()) {
            int i = Rig.index(en.getKey());
            if (i < 0 || Rig.lowerBody(i) && !en.getKey().equals("hips")) continue;
            if (left) i = Rig.mirror(i);
            if (en.getValue().rot() != null) {
                euler(en.getValue().rot().sample(t, V), POSE.rot[i]);
                if (left) flip(POSE.rot[i]);
            }
            if (en.getValue().pos() != null) {
                en.getValue().pos().sample(t, POSE.pos[i]);
                if (left) POSE.pos[i].x *= -1;
            }
        }
        POSE.solve();
        int hand = left ? Rig.HAND_L : Rig.HAND_R;
        POSE.wrot[hand - 1].transform(base.set(0F, -1.8F, 0F)).add(POSE.wpos[hand]);
        POSE.wrot[hand].transform(dir.set(0F, 0F, -1F));
    }

    /** 一人称: 時刻 t の握りと刃の向き（視点座標 px） */
    private static void view(Clip c, float t, boolean left, Vector3f base, Vector3f dir) {
        Clip.Hand h = c.firstPerson.right();
        Quaternionf r = euler(h.rot().sample(t, V), new Quaternionf()), i = euler(h.item().sample(t, V), Q);
        r.transform(base.set(0F, -1.8F, 0F)).add(h.pos().sample(t, V));
        r.mul(i).transform(dir.set(0F, 0F, -1F));
        if (left) {
            base.x *= -1;
            dir.x *= -1;
        }
    }

    // ------------------------------------------------------------ 描く

    public static void play(MeleeCut cut) {
        Line l = line(cut);
        if (l == null) {
            MeleeArcs.play(cut);
            return;
        }
        new Sweep(cut, l).start();
    }

    private static final class Sweep {
        final MeleeCut cut;
        final Line line;
        final List<Mark> marks = new ArrayList<>();
        final boolean left;
        final float from, to, wide, share, end, last;
        final int[] again;
        final boolean kunai, heavy;
        float read = Float.NaN;
        Matrix4f rootO;
        Vec3 feetO, slipA = Vec3.ZERO, slipB = Vec3.ZERO;
        int dust;
        /** 一太刀ごとの、当たった時の世界の時刻。止めの間も消えていくように、手の時刻では数えない */
        final double[] struck;
        final int seed;

        Sweep(MeleeCut cut, Line line) {
            this.cut = cut;
            this.line = line;
            left = cut.who.getMainArm() == HumanoidArm.LEFT;
            String edge = cut.move.edge == null ? cut.style.edge : cut.move.edge;
            float a = 3, b = 20;
            int i = edge.indexOf(':'), k = edge.indexOf(',');
            if (i > 0 && k > i) {
                a = Float.parseFloat(edge.substring(i + 1, k));
                b = Float.parseFloat(edge.substring(k + 1));
            }
            float[] own = cut.move.edge == null ? MeleeTrails.blade(cut.who) : null;
            if (own != null) {
                a = own[0];
                b = own[1];
            }
            if (cut.style == dev.kiso.ninkai.combat.melee.MeleeStyles.HEAVY) b *= 1.2F; // 見かけの膨らみ(Emono)に合わせる
            again = cut.move.again();
            struck = new double[again.length + 1];
            java.util.Arrays.fill(struck, Double.NaN);
            seed = cut.who.getRandom().nextInt(4096);
            end = line.hit + AFTER + (again.length == 0 ? 0 : again[again.length - 1]);
            if (edge.startsWith("item_l")) { // 石突きの側
                a = -a;
                b = -b;
            }
            from = a;
            to = b;
            kunai = Math.abs(b) < 14;
            heavy = cut.style.timing.first() >= 8;
            last = cut.style.timing.first() <= 4 ? LAST * 0.62F : LAST; // 拍の速い得物は、弧も早く消える
            wide = kunai ? 0.95F : heavy ? 0.92F : 0.80F;
            share = own != null && own[2] > 0 ? own[2] : kunai ? 0.13F : heavy ? 0.28F : 0.18F;
        }

        void start() {
            FxStyle rim = FxStyle.tile("noise", "noise").uvA(0.3F, 0.2F).uvB(1.6F, 0.8F).calm(0.92F).ramp(SUMI).glow(0).bloom(0).lit(0.3F).edge(0.01F, 0.05F).edgeSoft(0.10F).soft(0.05F).bias(-0.04F);
            FxStyle body = FxStyle.tile("wind", "noise").uvA(0.8F, 0.7F).uvB(1.6F, 1.0F).calm(0.72F).ramp(SHIRO).glow(0.28F).bloom(0.30F).lit(0.22F).edge(0.01F, 0.10F).edgeSoft(0.10F).soft(0.05F);
            FxStyle core = FxStyle.strip().ramp(SHIRO).heat(1.4F).glow(0.55F).bloom(0.5F).soft(0).bias(0.08F);
            FxPath path = new FxPath();
            cut.draw((int) ((end - line.hit + last) / Math.max(0.6F, cut.speed)) + 3, (d, age) -> {
                boolean own = cut.own();
                float t = time(age);
                if (own && !line.thrust) {
                    marks.clear();
                    glance(d, path, t);
                    return;
                }
                gather(d.partial(), t, own);
                float beat = line.hit;
                for (int a : again) if (t > line.hit + a - 1.4F) beat = line.hit + a;
                float gone = Mth.clamp((t - (line.thrust ? beat : end - AFTER) - 1.6F) / last, 0, 1);
                if (line.thrust) {
                    while (!marks.isEmpty() && marks.get(0).t < Math.min(t, end) - SPAN) marks.remove(0);
                    if (marks.size() >= 4 && gone < 1) lance(d, body, core, path, gone, own, t - beat);
                    return;
                }
                // 続けざまの太刀は、一太刀ごとに自分の弧を持ち、順に消える
                for (int g = -1; g < again.length; g++) {
                    float hit = line.hit + (g < 0 ? 0 : again[g]), fade = Mth.clamp((t - hit - 1.6F) / last, 0, 1);
                    if (t > hit - BEFORE && fade < 1) crescent(d, rim, body, core, path, stroke(hit), fade, own);
                }
            });
        }

        /** いま流れているクリップの時刻 */
        float time(float age) {
            HumanAnimator a = HumanAnimator.peek(cut.who);
            float t = a == null ? Float.NaN : a.clipTime(line.clip);
            return Float.isNaN(t) ? age * cut.speed : t;
        }

        void gather(float partial, float t, boolean own) {
            if (!marks.isEmpty() && marks.get(0).view != own) marks.clear();
            BoneSource src = BoneSources.find(cut.who);
            Matrix4f root = new Matrix4f();
            if (src != null) src.root(cut.who, partial, root);
            Vec3 feet = cut.who.getPosition(partial);
            float t0 = Float.isNaN(read) ? line.hit - BEFORE : Math.max(read, line.hit - BEFORE), t1 = Math.min(t, end);
            Vector3f b = new Vector3f(), v = new Vector3f();
            if (t1 > t0 && src != null) {
                Vec3 sa = slipA, sb = slipB;
                if (!own) {
                    // いま見えている刃と、クリップだけの刃とのずれ
                    String q = left ? "l" : "r";
                    Matrix4f fore = new Matrix4f(), hand = new Matrix4f();
                    if (BoneSources.matrix(cut.who, "forearm_" + q, partial, fore) && BoneSources.matrix(cut.who, "hand_" + q, partial, hand)) {
                        Vector3f g = fore.transformDirection(new Vector3f(0F, -1.8F, 0F)).add(hand.transformPosition(new Vector3f()));
                        Vector3f n = hand.transformDirection(new Vector3f(0F, 0F, -1F));
                        body(line.clip, t1, left, b, v);
                        Vector3f ca = root.transformPosition(new Vector3f(b).fma(to, v)), cb = root.transformPosition(new Vector3f(b).fma(from, v));
                        sa = new Vec3(new Vector3f(g).fma(to, n).sub(ca));
                        sb = new Vec3(new Vector3f(g).fma(from, n).sub(cb));
                        if (sa.length() > 0.9) sa = sa.normalize().scale(0.9);
                        if (sb.length() > 0.9) sb = sb.normalize().scale(0.9);
                    }
                }
                if (rootO == null || marks.isEmpty()) {
                    rootO = root;
                    feetO = feet;
                    slipA = sa;
                    slipB = sb;
                }
                int n = Math.max(1, Mth.ceil((t1 - t0) / STEP));
                for (int i = marks.isEmpty() ? 0 : 1; i <= n; i++) {
                    float k = i / (float) n, u = Mth.lerp(k, t0, t1);
                    if (own) {
                        view(line.clip, u, left, b, v);
                        // 手元の刃より先の空を切る。目の前を塞がず、相手の体の所に弧が見える
                        Vector3f a = new Vector3f(b).fma(to * 1.75F, v), c = new Vector3f(b).fma(to * 0.75F, v);
                        marks.add(new Mark(new Vec3(a.div(16F)), new Vec3(c.div(16F)), u, true));
                    } else {
                        body(line.clip, u, left, b, v);
                        Vector3f a = new Vector3f(b).fma(to, v), c = new Vector3f(b).fma(from, v);
                        Vec3 a0 = new Vec3(rootO.transformPosition(new Vector3f(a))).add(feetO), a1 = new Vec3(root.transformPosition(a)).add(feet);
                        Vec3 c0 = new Vec3(rootO.transformPosition(new Vector3f(c))).add(feetO), c1 = new Vec3(root.transformPosition(c)).add(feet);
                        marks.add(new Mark(a0.lerp(a1, k).add(slipA.lerp(sa, k)), c0.lerp(c1, k).add(slipB.lerp(sb, k)), u, false));
                    }
                }
                slipA = sa;
                slipB = sb;
                read = t1;
                if (!own && heavy) scrape();
            }
            rootO = root;
            feetO = feet;
        }

        /** 大物の先が地を掻く: 砂と火花 */
        void scrape() {
            Mark m = marks.get(marks.size() - 1);
            double y = Targets.groundY(cut.who.level(), m.a.x, m.a.y + 0.4, m.a.z, 0, 1);
            if (Double.isNaN(y) || m.a.y > y + 0.22 || dust > 9) return;
            dust++;
            Vec3 at = new Vec3(m.a.x, y + 0.04, m.a.z), way = m.a.subtract(marks.get(Math.max(0, marks.size() - 5)).a).normalize();
            cut.fx.emit(FxStyle.spark()).ramp(FxRamp.SPARK).glow(1).bloom(0.8F).at(at).dir(way.add(0, 0.7, 0).normalize(), 26).speed(0.14F, 0.46F).gravity(0.045F).drag(0.9F).bounce(0.4F).life(5, 13).size(0.022F, 0.045F)
                .sizeCurve(Curve.SHRINK).alpha(Curve.ONE).streak(1.2F).burst(4);
            cut.fx.emit("dust_kick").ramp(cut.fx.dustRamp(at)).matte().at(at.add(0, 0.12, 0)).dir(way.add(0, 0.4, 0).normalize(), 30).speed(0.05F, 0.16F).drag(0.86F).life(9, 18).size(0.25F, 0.5F).burst(2);
        }

        /** 当たりを通る一筆だけを取り出す。振りかぶりの返しと、抜けた後の戻りで折れる所から先は捨てる */
        List<Mark> stroke(float hit) {
            List<Mark> m = new ArrayList<>();
            for (Mark k : marks) if (k.t >= hit - BEFORE && k.t <= hit + AFTER) m.add(k);
            if (m.size() < 4) return m;
            float[] len = lengths(m);
            float all = len[len.length - 1];
            if (all < 0.4F) return m;
            int n = 18, mid = 0;
            Mark[] p = new Mark[n + 1];
            for (int i = 0; i <= n; i++) {
                p[i] = at(m, len, i / (float) n);
                if (p[i].t <= hit - 0.4F) mid = i;
            }
            mid = Mth.clamp(mid, 1, n - 1);
            int lo = mid, hi = mid;
            while (lo > 0 && lo < n && !bent(p, lo)) lo--;
            while (hi < n && (hi == mid || !bent(p, hi))) hi++;
            float from = p[lo].t, to = p[hi].t;
            m.removeIf(k -> k.t < from || k.t > to);
            return m;
        }

        /** i の所で、刃先の道が折れているか */
        private static boolean bent(Mark[] p, int i) {
            Vec3 u = p[i].a.subtract(p[i - 1].a), v = p[i + 1].a.subtract(p[i].a);
            double q = u.length() * v.length();
            return q > 1.0E-7 && u.dot(v) / q < 0.75;
        }

        /** 弧の長さで k(0..1) の所の点 */
        static Mark at(List<Mark> marks, float[] len, float k) {
            float x = Mth.clamp(k, 0, 1) * len[len.length - 1];
            int i = 1;
            while (i < len.length - 1 && len[i] < x) i++;
            float d = len[i] - len[i - 1], u = d < 1.0E-5F ? 0 : (x - len[i - 1]) / d;
            Mark p = marks.get(i - 1), q = marks.get(i);
            return new Mark(p.a.lerp(q.a, u), p.b.lerp(q.b, u), Mth.lerp(u, p.t, q.t), p.view);
        }

        static float[] lengths(List<Mark> marks) {
            float[] len = new float[marks.size()];
            for (int i = 1; i < len.length; i++) len[i] = len[i - 1] + (float) marks.get(i).a.distanceTo(marks.get(i - 1).a);
            return len;
        }

        /**
         * 一人称の三日月。振りの面はほとんど目を通るので、刃の通り道をそのまま張ると糸になる。
         * 当たりの前後で刃先が画面のどこを走るかだけをクリップから読み、相手の手前に1枚の弧として張る。
         */
        void glance(FxDraw d, FxPath path, float t) {
            double now = cut.who.level().getGameTime() + (double) d.partial();
            for (int g = -1; g < again.length; g++) {
                float hit = line.hit + (g < 0 ? 0 : again[g]), past = t - hit;
                if (past < -1.4F) continue;
                if (Double.isNaN(struck[g + 1])) {
                    if (past > 4F) continue; // 途中から一人称へ替えた時、終わった太刀は描かない
                    if (past >= -0.1F) struck[g + 1] = now;
                }
                float since = Double.isNaN(struck[g + 1]) ? 0 : (float) (now - struck[g + 1]);
                float gone = Mth.clamp((since - 0.5F) / KEEP, 0, 1), head = Mth.clamp(Math.max((past + 1.4F) / 2.1F, since == 0 ? 0 : 0.66F + since * 0.45F), 0, 1);
                if (head <= 0.05F || gone >= 1) continue;
                double[] a = onScreen(hit - 1.3F), h = onScreen(hit), b = onScreen(hit + 1.1F);
                double x = b[0] - a[0], y = b[1] - a[1], l = Math.hypot(x, y);
                if (l < 0.25) {
                    // 目の前でほとんど動かない手は、体の振りの傾きで
                    double q = Math.toRadians(line.tilt);
                    x = Math.cos(q) * (line.left ? -1 : 1);
                    y = Math.sin(q) * (line.left ? -1 : 1);
                    l = 1;
                }
                x /= l;
                y /= l;
                double half = Mth.clamp(l * 0.62, kunai ? 0.55 : 0.80, kunai ? 0.85 : 1.15), cx = Mth.clamp(h[0] * 0.5, -0.30, 0.30), cy = Mth.clamp(h[1] * 0.5, -0.24, 0.12);
                // 膨らむ側は、構えた胸元（画面の下の中ほど）から遠い側
                double ox = -y, oy = x;
                if (ox * cx + oy * (cy + 0.9) < 0) {
                    ox = -ox;
                    oy = -oy;
                }
                brush(d, path, cx, cy, x, y, ox, oy, half, head, gone, g + 1);
            }
        }

        /**
         * 筆で払った弧を、毛の一本ずつの筋で描く。始まりは細く、当たる所でいちばん太く、抜けて急に細る。
         * 刃先側の三分の一だけが白く、内側は淡い藍で空が透ける。後ろは毛が割れて、かすれて消える。
         */
        void brush(FxDraw d, FxPath path, double cx, double cy, double x, double y, double ox, double oy, double half, float head, float gone, int stroke) {
            double bow = half * 0.34, far = 1.3, fat = kunai ? 0.10 : 0.09 + 0.42 * share;
            int hairs = kunai ? 9 : heavy ? 17 : 12, n = 30;
            Vec3 o = new Vec3(cx * far, cy * far, -far);
            FxPose pose = new FxPose().set(true, o.x, o.y, o.z);
            pose.rot.identity();
            FxDraw to = d.anchor(pose);
            FxStyle ink = FxStyle.strip().ramp(SUMI).heat(1F).glow(0).bloom(0).soft(0).bias(-0.02F).alpha(0.55F * (1 - gone));
            FxStyle pale = FxStyle.strip().ramp(USUAI).heat(1.1F).glow(0.10F).bloom(0).soft(0).alpha(0.62F);
            FxStyle white = FxStyle.strip().ramp(SHIRO).heat(1.4F).glow(0.45F).bloom(0.35F).soft(0).bias(0.08F);
            for (int s = -1; s < hairs; s++) {
                float v = s < 0 ? -0.045F : (s + 0.5F) / hairs, r1 = hash(s, stroke, 1), r2 = hash(s, stroke, 2), r3 = hash(s, stroke, 3);
                // 毛ごとに、後ろから先へ吸い込まれる早さが違う
                float lo = Mth.clamp(0.05F * r1 + 0.22F * v * r2 + (0.62F + 0.34F * r1) * (float) Math.pow(gone, 0.75), 0, 0.97F) * head, hi = head * (1 - 0.07F * v * r3);
                if (hi - lo < 0.04F) continue;
                boolean edge = v < 0.34F;
                path.clear();
                for (int i = 0; i <= n; i++) {
                    float u = Mth.lerp(i / (float) n, lo, hi), q = u / head, shape = blade(q);
                    double w = u * 2 - 1, up = bow * (0.6 - w * w) - fat * shape * v;
                    float full = Mth.clamp((q - 0.30F) / 0.36F, 0, 1);
                    full = full * full * (3 - 2 * full);
                    // かすれ: 後ろほど、時がたつほど、毛の途中が切れる
                    float dry = 0.5F + 0.5F * Mth.sin(q * (17 + 13 * r2) + r3 * 40) * Mth.sin(q * (7 + 5 * r1) + r2 * 21), cut = (1 - full) * 0.42F + gone * 0.40F;
                    float inked = Mth.clamp((dry - cut) / 0.22F + (s < 0 ? 0.6F : 0), 0, 1), ends = Mth.clamp(Math.min(i, n - i) / 5F, 0, 1);
                    double wide = fat * far * shape / hairs * Mth.lerp(full, 0.34, 0.80) * (0.75 + 0.5 * r1) * (1 - 0.5 * gone);
                    path.add((cx + x * half * w + ox * up) * far, (cy + y * half * w + oy * up) * far, -far, (float) Math.max(wide, 0.0012) * inked * ends, Mth.lerp(full, 0.45F, 1F) * inked);
                }
                to.at(o).ribbon(s < 0 ? ink : edge ? white : pale, path);
            }
        }

        private float hash(int s, int stroke, int k) {
            double q = Math.sin((s + 3) * 127.1 + stroke * 311.7 + k * 74.7 + seed * 0.37) * 43758.5453;
            return (float) (q - Math.floor(q));
        }

        /** 払いの太さ。当たる所(PEAK)まで育ち、抜けて急に細る */
        private static float blade(float u) {
            if (u <= PEAK) return (float) Math.pow(Mth.clamp(u / PEAK, 0, 1), 1.35);
            float q = Mth.clamp((u - PEAK) / (1 - PEAK), 0, 1);
            return (float) Math.pow(1 - q * q, 0.8);
        }

        /** 時刻 u の刃先が見える所（画面の中央からの傾き。上下 0.7 で画面の端） */
        double[] onScreen(float u) {
            Vector3f b = new Vector3f(), v = new Vector3f();
            view(line.clip, u, left, b, v);
            b.fma(to, v);
            double z = Math.max(6, -b.z);
            return new double[] {Mth.clamp(b.x / z, -1.6, 1.6), Mth.clamp(b.y / z, -1.1, 1.1)};
        }

        void crescent(FxDraw d, FxStyle rim, FxStyle body, FxStyle core, FxPath path, List<Mark> one, float gone, boolean own) {
            if (one.size() < 4) return;
            float[] len = lengths(one);
            if (len[len.length - 1] < 0.4F) return;
            // 振り抜くまでは頭が刃に付き、抜けた後は尾から細って先へ吸い込まれる
            float tail = 0.42F * gone * gone;
            int n = 34;
            Mark[] m = new Mark[n + 1];
            for (int i = 0; i <= n; i++) m[i] = at(one, len, tail + (1 - tail) * i / n);
            // クリップの刻みの角を丸める
            for (int r = 0; r < 7; r++) {
                Mark old = m[0];
                for (int i = 1; i < n; i++) {
                    Mark p = m[i], q = m[i + 1];
                    m[i] = new Mark(old.a.add(q.a).scale(0.25).add(p.a.scale(0.5)), old.b.add(q.b).scale(0.25).add(p.b.scale(0.5)), p.t, p.view);
                    old = p;
                }
            }
            sheet(d, rim, body, core, path, m, gone, own);
        }

        void sheet(FxDraw d, FxStyle rim, FxStyle body, FxStyle core, FxPath path, Mark[] m, float gone, boolean own) {
            int n = m.length - 1;
            float fat = (own ? 1 : wide) * (1 - 0.45F * gone), alpha = own ? 0.90F : 0.96F;
            Vec3 o = m[n].a;
            FxDraw to = d;
            if (own) {
                FxPose p = new FxPose().set(true, o.x, o.y, o.z);
                p.rot.identity();
                to = d.anchor(p);
            }
            float erode = Mth.clamp((gone - 0.25F) / 0.75F, 0, 1);
            // 白い筋を藍墨で縁取る。明るい空の上でも、雪の上でも弧が読める
            float size = Math.max(0.2F, (float) m[n / 2].a.distanceTo(m[n / 2].b)), white = own ? Mth.clamp(share * 2.2F, 0.26F, 0.62F) : share * (1 - 0.35F * gone);
            float line = (own ? 0.014F : 0.026F + 0.05F * share) / size;
            to.at(o).cloth(body.alpha(alpha * (own ? 0.38F : 0.50F)).erode(0.95F * erode), n, 4, (u, v, k) -> put(k, m, u, v, fat, 1.02F, o, 0.40F + 0.50F * v));
            to.at(o).cloth(rim.alpha((own ? 0.62F : 0.88F) * (1 - gone * gone)).erode(erode), n, 3, (u, v, k) -> put(k, m, u, v, white + 2.6F * line, 1.02F + line * taper(u), o, 0.55F));
            to.at(o).cloth(SOLID.alpha(alpha * (own ? 0.86F : 1F) * (1 - gone * gone)).erode(0.95F * erode), n, 3, (u, v, k) -> put(k, m, u, v, white, 1.02F, o, 0.62F + 0.5F * v));
            path.clear();
            float thin = (kunai ? 0.018F : heavy ? 0.040F : 0.030F) * (own ? 0.55F : 1);
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n;
                Vec3 w = m[i].b.lerp(m[i].a, 1.02);
                path.add(w.x, w.y, w.z, thin * taper(u) * (1 - gone), 0.95F);
            }
            to.ribbon(core, path);
            if (heavy && !own) {
                // 大物は、内側にもう一筋の風
                path.clear();
                for (int i = 0; i <= n; i++) {
                    float u = i / (float) n;
                    Vec3 w = m[i].a.lerp(m[i].b, 0.95 * taper(u));
                    path.add(w.x, w.y, w.z, 0.022F * taper(u) * (1 - gone), 0.6F);
                }
                to.ribbon(core, path);
            }
        }

        private void put(FxDraw.Node k, Mark[] m, float u, float v, float fat, float reach, Vec3 o, float heat) {
            float x = Mth.clamp(u, 0, 1) * (m.length - 1);
            int i = Math.min(m.length - 2, (int) x);
            float f = x - i;
            Vec3 a = m[i].a.lerp(m[i + 1].a, f), b = m[i].b.lerp(m[i + 1].b, f);
            Vec3 w = b.lerp(a, reach).lerp(b, (1 - v) * fat * taper(u)).subtract(o);
            k.set((float) w.x, (float) w.y, (float) w.z);
            k.heat = heat;
        }

        /** 両端が針の先になる三日月の太さ。頭寄りがいちばん太い */
        private static float taper(float u) {
            return (float) Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.003F, 0.997F), 1.55)), 0.72);
        }

        /** 突き: 刃先の走った線に沿う、先の尖った風の槍と、抜けた先で開く輪 */
        void lance(FxDraw d, FxStyle body, FxStyle core, FxPath path, float gone, boolean own, float t) {
            Mark h = marks.get(marks.size() - 1), s = marks.get(0);
            Vec3 way = h.a.subtract(h.b).normalize();
            float run = Mth.clamp((t + 1.2F) / 1.6F, 0, 1), reach = (own ? 1.4F : heavy ? 2.0F : 1.55F) * run;
            Vec3 tip = h.a.add(way.scale(reach * 0.55)), end = h.b.subtract(way.scale(own ? -0.2 : 0.55)), o = h.a;
            FxDraw to = d;
            if (own) {
                FxPose p = new FxPose().set(true, o.x, o.y, o.z);
                p.rot.identity();
                to = d.anchor(p);
            }
            Vec3 side = way.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(way);
            float r = (kunai ? 0.10F : 0.17F) * (own ? 0.8F : 1) * (1 + 1.2F * gone), erode = Mth.clamp((gone - 0.15F) / 0.7F, 0, 1);
            for (int i = 0; i < 3; i++) {
                double a = i * Math.PI / 3 + 0.4;
                Vec3 n = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                to.at(o).cloth(body.alpha(own ? 0.55F : 0.85F).erode(erode), 18, 3, (u, v, k) -> {
                    Vec3 w = end.lerp(tip, Mth.lerp(u, 0.75F * gone * gone, 1F)).add(n.scale((v - 0.5) * 2 * r * Math.pow(Math.sin(Math.PI * Math.pow(Mth.clamp(u, 0.004F, 0.996F), 0.75)), 0.9))).subtract(o);
                    k.set((float) w.x, (float) w.y, (float) w.z);
                    k.heat = 1.2F - 1.1F * Math.abs(v - 0.5F);
                });
            }
            path.clear();
            for (int i = 0; i <= 12; i++) {
                float u = i / 12F;
                Vec3 w = end.lerp(tip, Mth.lerp(u, 0.75F * gone, 1F));
                path.add(w.x, w.y, w.z, 0.034F * (own ? 0.5F : 1) * (float) Math.sin(Math.PI * Mth.clamp(u, 0.02F, 0.98F)) * (1 - gone), 1);
            }
            to.ribbon(core, path);
            if (run > 0.6F && !own) {
                float open = 1 - (1 - gone) * (1 - gone);
                FxStyle ring = FxStyle.brushRing(0.72F, 0.14F * (1 - gone) + 0.02F).ramp(SHIRO).glow(0.3F).bloom(0.2F).soft(0.05F).brush(Mth.clamp(0.3F + gone * 3F, 0, 1), 0.2F).alpha(0.8F * (1 - gone));
                to.at(h.a.add(way.scale(0.15))).face(way).quad(ring, 0.25F + 0.55F * open, 0.25F + 0.55F * open);
            }
        }
    }
}
