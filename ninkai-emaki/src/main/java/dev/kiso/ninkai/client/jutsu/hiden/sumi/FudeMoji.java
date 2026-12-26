package dev.kiso.ninkai.client.jutsu.hiden.sumi;

import dev.kiso.ninkai.client.combat.melee.MeleeCut;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 空に書かれた墨の字。大筆の一打ごとに一画が引かれ、「永」の八画（永字八法）がそろうと朱の印を捺して前へ飛ぶ。
 * 一画ずつが厚みのある墨の塊で、字は打ち手を囲む浅い筒の内側に立つ。横から見ても線に潰れない。
 */
final class FudeMoji {
    static final FxRamp SHU = FxRamp.stops(0F, 0x5E120C, 0.45F, 0xA6261A, 0.8F, 0xD0402A, 1F, 0xF0A488);
    /** 流れるのを止めた字が、乾いて欠けるまで */
    private static final int KEEP = 14, DRY = 10;
    /** 印を捺してから飛ぶまで（FudeStyle#tobu の遅れと同じ） */
    private static final int HOLD = 6;
    private static final Map<LivingEntity, FudeMoji> LIVE = new WeakHashMap<>();

    /** 画の形。局所座標（右・上・前）での芯・面の法線・半幅 */
    interface Shape {
        void at(float t, float[] o);
    }

    /** 一画。from..to は「当たりからの tick」 */
    private static final class Stroke {
        final Shape shape;
        final MeleeCut cut;
        final float from, to;
        final int seed;
        /** 払い・はね。先へ行くほど毛が割れる（止めで終わる画は、途中だけ掠れて終わりは濡れている） */
        final boolean taper;
        boolean done;
        float age;

        Stroke(Shape shape, MeleeCut cut, float from, float to, int seed) {
            this.shape = shape;
            this.cut = cut;
            this.from = from;
            this.to = to;
            this.seed = seed;
            float[] e = new float[8];
            shape.at(1, e);
            taper = e[6] < 0.07F;
        }

        float progress(float partial) {
            if (done) return 1;
            float a = cut.age(partial) - cut.hit;
            if (a >= to) done = true;
            return Mth.clamp((a - from) / (to - from), 0, 1);
        }
    }

    private final FxContext fx;
    private final LivingEntity who;
    /** 字の大きさ・打ち手からの遠さ・筒の半径 */
    private final float size;
    private final double depth;
    private final boolean glyph;
    private final List<Stroke> strokes = new ArrayList<>();
    private Vec3 pos, was, dir = new Vec3(0, 0, 1);
    private float yaw;
    private int idle, dry = -1, flown = -1, stamped = -1;
    private double reach;
    private float speed;
    private FxNode node;
    /** 走り抜ける体に付いて進む画。置き去りにすると、後ろのカメラを塞ぐ */
    private boolean along;
    private int keep = KEEP, dryLen = DRY;
    /** 一人称で相手が目の前に居る時、字を手前へ小さく寄せる。見かけの大きさは変わらず、相手の体に埋まらない */
    private float near = 1, nearWas = 1;

    private FudeMoji(MeleeCut cut, boolean glyph, float size, double depth) {
        fx = cut.fx;
        who = cut.who;
        this.glyph = glyph;
        this.size = size;
        this.depth = depth;
        yaw = who.getViewYRot(1);
        pos = was = home();
        dir = Vec3.directionFromRotation(0, yaw);
        near = nearWas = room();
        pos = was = home();
        node = fx.draw(-1, (d, t, age) -> render(d));
        fx.every(400, i -> tick());
    }

    // ------------------------------------------------------------ 打撃から

    /** 一打が始まった。手の名前で、書く画を決める */
    static void begin(MeleeCut cut) {
        int seed = cut.fx.random.nextInt(9999);
        switch (cut.move.anim) {
            case "fude_ten" -> moji(cut, true).add(cut, TEN, -1.6F, 0.6F, seed);
            case "fude_yoko" -> moji(cut, false).add(cut, YOKO, -2.2F, 0.5F, seed);
            case "fude_tate" -> moji(cut, false).add(cut, TATE, -1.6F, 0.5F, seed);
            case "fude_hane" -> {
                FudeMoji m = moji(cut, false);
                m.add(cut, HANE, -1.6F, -0.2F, seed);
                m.add(cut, SAKU, -0.4F, 1.2F, seed + 7);
            }
            case "fude_harai" -> {
                FudeMoji m = moji(cut, false);
                m.add(cut, RYAKU, -5.4F, -3.4F, seed);
                m.add(cut, TAKU, -2.6F, -1.5F, seed + 3);
                m.add(cut, HARAI, -1.5F, 0.6F, seed + 9);
            }
            case "fude_air_1" -> free(cut, 1.5F, 2.3).add(cut, MIKAZUKI, -1.6F, 1.6F, seed);
            case "fude_air_2" -> free(cut, 1.9F, 0.2).add(cut, WA, -4.2F, 1.4F, seed);
            case "fude_air_3" -> free(cut, 1.7F, 2.5).add(cut, TAKI, -1.2F, 0.6F, seed);
            case "fude_dash" -> {
                FudeMoji m = free(cut, 1.75F, 2.7);
                m.add(cut, NAGARE, -2.2F, 1.8F, seed);
                m.along = true;
                if (cut.own()) {
                    m.keep = 0;
                    m.dryLen = 3;
                }
            }
            case "fude_tame" -> {
                FudeMoji m = free(cut, 2.1F, 2.9);
                m.add(cut, ICHI, -1.5F, 0.9F, seed);
                LIVE.put(cut.who, m);
            }
            default -> {}
        }
    }

    private static FudeMoji moji(MeleeCut cut, boolean first) {
        FudeMoji m = LIVE.get(cut.who);
        if (m == null || first || !m.glyph || m.dry >= 0 || m.flown >= 0) {
            if (m != null && m.dry < 0 && m.flown < 0) m.dry = 0;
            LIVE.put(cut.who, m = new FudeMoji(cut, true, cut.own() ? 0.80F : 1.75F, cut.own() ? 1.75 : 2.2));
        }
        return m;
    }

    private static FudeMoji free(MeleeCut cut, float size, double depth) {
        return new FudeMoji(cut, false, size, depth);
    }

    private void add(MeleeCut cut, Shape s, float from, float to, int seed) {
        strokes.add(new Stroke(s, cut, from, to, seed));
        idle = 0;
        yaw = Mth.rotLerp(strokes.size() == 1 ? 1 : 0.7F, yaw, who.getViewYRot(1));
    }

    /** 締め。印を捺し、字ごと dir へ飛ばす */
    static void fly(FxContext c) {
        FudeMoji m = c.entity() instanceof LivingEntity e ? LIVE.remove(e) : null;
        if (m == null || m.dry >= 0) return;
        m.dir = c.dir.normalize();
        m.yaw = (float) (Mth.atan2(-c.dir.x, c.dir.z) * Mth.RAD_TO_DEG);
        m.speed = c.param(0, 1.15F);
        m.reach = c.param(1, 10);
        m.stamped = 0;
        for (Stroke s : m.strokes) s.done = true;
        BlockHitResult h = c.level.clip(new ClipContext(m.pos, m.pos.add(m.dir.scale(m.reach + 0.5)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, m.who));
        if (h.getType() != HitResult.Type.MISS) m.reach = Math.max(0.5, h.getLocation().distanceTo(m.pos) - 0.2);
    }

    // ------------------------------------------------------------ 時の流れ

    private Vec3 home() {
        Vec3 at = who.position().add(0, who.getBbHeight() * (glyph ? size < 1 ? 0.92 : 0.98 : 0.66), 0), f = Vec3.directionFromRotation(0, yaw);
        if (depth < 1) return at.add(f.scale(depth));
        BlockHitResult h = who.level().clip(new ClipContext(at, at.add(f.scale(depth * near + 0.3)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
        return at.add(f.scale(h.getType() == HitResult.Type.MISS ? depth * near : Math.max(0.8 * near, h.getLocation().distanceTo(at) - 0.3)));
    }

    /** 字の立つ所まで、何割の奥行きが空いているか */
    private float room() {
        if (!glyph || size >= 1) return 1;
        Vec3 eye = who.getEyePosition(), f = Vec3.directionFromRotation(0, yaw);
        double free = depth;
        for (LivingEntity t : who.level().getEntitiesOfClass(LivingEntity.class, who.getBoundingBox().inflate(3), t -> t != who && t.isAlive())) {
            Vec3 to = t.position().subtract(eye).multiply(1, 0, 1);
            double go = to.dot(f), half = t.getBbWidth() * 0.5;
            if (go > 0 && to.subtract(f.scale(go)).length() < half + 0.9) free = Math.min(free, go - half - 0.35);
        }
        return (float) Mth.clamp(free / depth, 0.42, 1);
    }

    private void tick() {
        if (!node.alive()) return;
        was = pos;
        nearWas = near;
        near = Mth.lerp(0.6F, near, stamped >= HOLD ? 1 : room());
        if (stamped >= 0 && stamped++ >= HOLD) {
            if (flown < 0) flown = 0;
            double step = speed * Math.min(1, 0.35 + flown * 0.35);
            if (flown * speed > reach) {
                burst();
                return;
            }
            pos = pos.add(dir.scale(step));
            flown++;
            if (flown % 2 == 0) {
                for (int i = 0; i < 2; i++) SumiInk.drops(fx, world(strokes.get(fx.random.nextInt(strokes.size())), fx.random.nextFloat()), 0.15F, dir.add(0, 0.2, 0), 30, 0.2F, 0.5F, 0.04F, 0.10F, 3);
                SumiInk.stain(fx, pos.add(fx.rand(-1, 1), 0, fx.rand(-1, 1)), fx.rand(0.35F, 0.9F), 120);
            }
            return;
        }
        if (stamped < 0) {
            if (glyph) pos = pos.lerp(home(), 0.30);
            else if (along && dry < 0) pos = pos.lerp(home(), 0.65);
            boolean all = true;
            for (Stroke s : strokes) if (!s.done) all = false;
            if (all && dry < 0 && ++idle > keep) {
                dry = 0;
                if (LIVE.get(who) == this) LIVE.remove(who);
            }
            if (all && idle == 2) for (int i = 0; i < 2; i++) SumiInk.drops(fx, world(strokes.getLast(), i == 0 ? 0.98F : 0.6F), 0.05F, new Vec3(0, -1, 0), 14, 0, 0.05F, 0.05F, 0.10F, 2);
        }
        if (dry >= 0 && ++dry > dryLen) end();
    }

    private void end() {
        node.kill();
        if (LIVE.get(who) == this) LIVE.remove(who);
    }

    /** 飛び切った字が、墨のしぶきに砕ける */
    private void burst() {
        end();
        Vec3 out = dir.scale(0.8).add(0, 0.35, 0);
        for (Stroke s : strokes) for (int i = 0; i < 3; i++) {
            Vec3 p = world(s, (i + 0.5F) / 3);
            SumiInk.drops(fx, p, 0.2F, out, 46, 0.12F, 0.62F, 0.05F, 0.17F, glyph ? 5 : 9);
            if (i == 1) SumiInk.stain(fx, p.add(dir.scale(fx.rand(0.2F, 1.6F))), fx.rand(0.7F, 1.5F), 150);
        }
        SumiInk.mist(fx, pos, 0.9F, dir.scale(0.10), 0.7F, 1.5F, 7, 0.55F);
        fx.emit(SumiInk.sprite("ink_hit", SumiInk.KAMI)).at(pos.add(dir.scale(-0.05))).life(8, 8).size(2.0F).rotation(0, 360).burst(1);
        fx.emit(SumiInk.sprite("ink_hit", SumiInk.KOI)).at(pos).life(9, 9).size(1.9F).rotation(0, 360).burst(1);
    }

    // ------------------------------------------------------------ 描く

    private static final float[] o = new float[8], o2 = new float[8];

    /** 画の上の1点（世界座標） */
    private Vec3 world(Stroke s, float t) {
        s.shape.at(t, o);
        Vec3 f = Vec3.directionFromRotation(0, yaw), r = f.cross(SumiInk.UP);
        return pos.add(r.scale(o[0] * size * near)).add(0, o[1] * size * near, 0).add(f.scale(o[2] * size * near));
    }

    private void render(FxDraw d) {
        float partial = d.partial(), gone = dry < 0 ? 0 : CoreCurve.smooth((dry + partial) / dryLen), fl = flown < 0 ? 0 : flown + partial, grow = 1 + Math.min(0.5F, fl * 0.07F);
        Minecraft mc = Minecraft.getInstance();
        boolean own = who == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        Vec3 at = was.lerp(pos, partial), f = Vec3.directionFromRotation(0, yaw), r = f.cross(SumiInk.UP);
        // 印を捺す一瞬、字が締まってから弾ける
        float snap = stamped < 0 ? 0 : Mth.sin(Mth.clamp((stamped + partial) / (HOLD + 1F), 0, 1) * Mth.PI) * 0.10F;
        float k = size * grow * (1 - snap) * Mth.lerp(partial, nearWas, near);
        for (Stroke s : strokes) {
            float p = s.progress(partial);
            if (p <= 0) continue;
            paint(d, s, at, r, f, k, p, gone, fl, own ? 0.94F : 1, 26);
        }
        if (stamped >= 0 && glyph) {
            float q = CoreCurve.back(Mth.clamp((stamped + partial - 0.5F) / 2F, 0, 1));
            Vec3 c = at.add(r.scale(0.72 * k)).add(0, -1.02 * k, 0).add(f.scale(-0.12));
            hanko(d, c, r, k * 0.20F * (2.2F - 1.2F * q), Math.min(1, q * 1.5F));
        }
    }

    static void paint(FxDraw d, Shape sh, int seed, Vec3 at, Vec3 r, Vec3 f, float k, float p, float gone, int cols) {
        paint(d, new Stroke(sh, null, 0, 0, seed), at, r, f, k, p, gone, 0, 1, cols);
    }

    private static void paint(FxDraw d, Stroke s, Vec3 at, Vec3 r, Vec3 f, float k, float p, float gone, float fl, float a, int cols) {
        float bleed = 0.25F + 0.5F * gone;
        // にじみ → 紙の白 → 割れた毛先 → 厚い芯
        FxStyle wash = SumiInk.brush(SumiInk.USU, 0.9F, 0.16F).uvA(1.2F, 0.5F).alpha(0.30F * a);
        FxStyle kami = SumiInk.brush(SumiInk.KAMI, 0.9F, 0.04F).uvA(1.1F, 0.6F).lit(0.40F).alpha(0.42F * a);
        FxStyle hair = SumiInk.brush(SumiInk.KOI, 0.8F, 0.03F).uvA(1.3F, 0.8F).alpha(a);
        FxStyle core = FxStyle.tile("fude", "noise").ramp(SumiInk.KOI).heat(1.5F).glow(0).bloom(0).lit(0.35F).calm(0.62F).edge(0, 0).edgeSoft(0.06F).soft(0).uvA(0.7F, 1.0F).alpha(a);
        sheet(d, cols, wash, s, at, r, f, k, p, 1.62F, 0.09F, gone + 0.32F, 0.2F);
        sheet(d, cols, kami, s, at, r, f, k, p, 1.15F, 0.05F, gone + 0.22F, 0.35F);
        sheet(d, cols, hair, s, at, r, f, k, p, 1.20F, 0.015F, gone + bleed * 0.6F, 0.5F);
        ring(d, cols, core, s, at, r, f, k, p, gone);
        // 飛白。墨が切れた所だけ、毛の筋のあいだから紙の白が覗く。入りはたっぷりと濡れている
        FxStyle suji = SumiInk.brush(SumiInk.KAMI, 0.8F, 0.10F).uvA(cols > 30 ? 2.0F : 0.6F, 0.8F).lit(0.45F).alpha(0.55F * a).bias(0.02F);
        sheet(d, cols, suji, s, at, r, f, k, p, 0.86F, -1, gone + 1F, s.taper ? -0.46F : -0.30F);
        if (fl > 0.2F) {
            // 飛ぶ字は、後ろへ墨の幕を引く
            float len = Math.min(2.6F, fl * 0.55F);
            FxStyle veil = SumiInk.brush(SumiInk.KOI, 0.7F, 0).uvA(0.8F, 1.4F).edge(0, 0).alpha(0.8F * a);
            int n = 18;
            d.at(at).cloth(veil, 5, n, (u, v, c) -> {
                point(s, v * p, r, f, k, o);
                float b = u * len * (0.45F + 0.55F * hash(s.seed + (int) (v * 9)));
                c.set(o[0] - (float) f.x * b, o[1] - (float) f.y * b, o[2] - (float) f.z * b);
                c.erode = Mth.clamp(0.25F + 0.75F * u, 0, 1);
                c.alpha = 1 - 0.6F * u;
            });
        }
    }

    private static float hash(int i) {
        return Mth.frac(Mth.sin(i * 12.9898F + 4.1F) * 43758.547F);
    }

    /** なめらかな乱れ -1..1 */
    static float wob(float x, int seed) {
        int i = Mth.floor(x);
        float t = x - i;
        t = t * t * (3 - 2 * t);
        return Mth.lerp(t, hash(seed + i), hash(seed + i + 1)) * 2 - 1;
    }

    /** o に 芯x y z（世界の向き）・法線x y z・半幅 を入れる */
    private static void point(Stroke s, float t, Vec3 r, Vec3 f, float k, float[] o) {
        s.shape.at(t, o);
        float x = o[0] * k, y = o[1] * k, z = o[2] * k, nx = o[3], ny = o[4], nz = o[5];
        o[0] = (float) (r.x * x + f.x * z);
        o[1] = y;
        o[2] = (float) (r.z * x + f.z * z);
        o[3] = (float) (r.x * nx + f.x * nz);
        o[4] = ny;
        o[5] = (float) (r.z * nx + f.z * nz);
        o[6] *= k;
    }

    /** 芯と法線から、幅の向き（進む向き×法線）を求める。side[0..2] */
    private static void frame(Stroke s, float t, Vec3 r, Vec3 f, float k, float[] side) {
        float e = 0.02F, t0 = Math.max(0, t - e), t1 = Math.min(1, t + e);
        point(s, t1, r, f, k, o2);
        float ax = o2[0], ay = o2[1], az = o2[2];
        point(s, t0, r, f, k, o2);
        ax -= o2[0]; ay -= o2[1]; az -= o2[2];
        point(s, t, r, f, k, o);
        float sx = ay * o[5] - az * o[4], sy = az * o[3] - ax * o[5], sz = ax * o[4] - ay * o[3], q = Mth.invSqrt(sx * sx + sy * sy + sz * sz + 1e-9F);
        side[0] = sx * q;
        side[1] = sy * q;
        side[2] = sz * q;
    }

    private static final float[] side = new float[3];

    /** 入りと終わりの丸み。引きかけの先は、穂の腹のぶん長く丸い */
    private static float caps(float t, float p) {
        float in = Mth.clamp((t + 0.012F) / 0.07F, 0, 1), out = Mth.clamp((p - t + 0.008F) / (p < 1 ? 0.10F : 0.06F), 0, 1);
        // 丸太の切り口にしない。角の立った起筆と止め
        in = Mth.sqrt(in * (2 - in));
        return Mth.sqrt(in) * (p < 1 ? Mth.sqrt(out * (2 - out)) : Mth.sqrt(Mth.sqrt(out * (2 - out))));
    }

    /** 筆は左上から 45 度で紙に入る。画の両端を、その向きに斜めへ切る。e=幅の中の位置 -1..1。o の芯をずらす */
    private static void slant(float t, float p, Vec3 r, float e, float w) {
        float edge = Math.min(t, p < 1 ? 1 : 1 - t), k = 1 - CoreCurve.smooth(edge / 0.30F);
        if (k <= 0) return;
        float tx = o[4] * side[2] - o[5] * side[1], ty = o[5] * side[0] - o[3] * side[2], tz = o[3] * side[1] - o[4] * side[0];
        float along = tx * (float) r.x + tz * (float) r.z - ty, across = side[0] * (float) r.x + side[2] * (float) r.z - side[1];
        float s = Mth.clamp(along * across / (across * across + 0.12F), -0.9F, 0.9F) * e * w * k;
        o[0] += tx * s;
        o[1] += ty * s;
        o[2] += tz * s;
    }

    /** 一枚の墨の面。back=面の裏へ引く量 tail=払いの先の掠れ */
    private static void sheet(FxDraw d, int cols, FxStyle st, Stroke s, Vec3 at, Vec3 r, Vec3 f, float k, float p, float wide, float back, float erode, float tail) {
        d.at(at).cloth(st, cols, 4, (u, v, c) -> {
            frame(s, u * p, r, f, k, side);
            float e = v * 2 - 1, len = u * p, w = o[6] * wide * caps(len, p) * (1 + 0.09F * wob(len * 13, s.seed + (v < 0.5F ? 0 : 50))), bk = back < 0 ? -o[6] * 0.44F : back;
            slant(len, p, r, e, w);
            c.set(o[0] + side[0] * e * w + o[3] * bk, o[1] + side[1] * e * w + o[4] * bk, o[2] + side[2] * e * w + o[5] * bk);
            c.erode = Mth.clamp(erode + tail * (back >= 0 ? CoreCurve.smooth((len - 0.62F) / 0.38F) : s.taper ? CoreCurve.smooth((len - 0.40F) / 0.45F) : Mth.sin(Mth.clamp((len - 0.22F) / 0.62F, 0, 1) * Mth.PI)), 0, 1);
        });
    }

    /** 厚みのある芯。上の肩が濡れて光る */
    private static void ring(FxDraw d, int cols, FxStyle st, Stroke s, Vec3 at, Vec3 r, Vec3 f, float k, float p, float gone) {
        d.at(at).cloth(st, cols, 10, (u, v, c) -> {
            float t = u * p;
            frame(s, t, r, f, k, side);
            float an = v * Mth.TWO_PI, cs = Mth.cos(an), sn = Mth.sin(an);
            float w = o[6] * (1 + 0.05F * wob(t * 9, s.seed + (cs > 0 ? 50 : 0))), h = o[6] * 0.42F;
            float cap = caps(t, p);
            w *= cap;
            h *= cap;
            slant(t, p, r, cs, w);
            c.set(o[0] + side[0] * cs * w - o[3] * sn * h, o[1] + side[1] * cs * w - o[4] * sn * h, o[2] + side[2] * cs * w - o[5] * sn * h);
            float up = side[1] * cs * 0.75F - o[4] * sn + Math.max(0, sn) * 0.55F, sheen = (float) Math.pow(Mth.clamp(up, 0, 1), 7);
            c.heat = 0.22F + 1.1F * sheen;
            c.erode = Mth.clamp(gone * 1.15F + (s.taper ? 0.62F * CoreCurve.smooth((t - 0.66F) / 0.34F) * (0.35F + 0.65F * Math.abs(cs)) : 0), 0, 1);
        });
    }

    /** 朱の落款。白抜きの印 */
    private static void hanko(FxDraw d, Vec3 at, Vec3 r, float h, float a) {
        FxStyle shu = FxStyle.tile("noise").ramp(SHU).heat(1.6F).glow(0).bloom(0).lit(0.5F).calm(0.6F).uvA(0.7F, 0.7F).edge(0.05F, 0.05F).edgeSoft(0.05F).soft(0).alpha(a);
        FxStyle shiro = FxStyle.tile("noise").ramp(SumiInk.KAMI).heat(1.2F).glow(0).bloom(0).lit(0.6F).calm(0.7F).edge(0.06F, 0.12F).edgeSoft(0.05F).soft(0).alpha(a).bias(0.02F);
        float rx = (float) r.x, rz = (float) r.z;
        d.at(at).cloth(shu, 2, 2, (u, v, c) -> c.set(rx * (u * 2 - 1) * h, (v * 2 - 1) * h * 1.1F, rz * (u * 2 - 1) * h));
        // 印の彫り: 枠と、筆を立てた形
        bar(d, shiro, at, rx, rz, h, -0.78F, 0.78F, 0.78F, 0.09F, true);
        bar(d, shiro, at, rx, rz, h, -0.78F, 0.78F, -0.78F, 0.09F, true);
        bar(d, shiro, at, rx, rz, h, -0.78F, 0.78F, -0.78F, 0.09F, false);
        bar(d, shiro, at, rx, rz, h, -0.78F, 0.78F, 0.78F, 0.09F, false);
        bar(d, shiro, at, rx, rz, h, -0.48F, 0.52F, 0, 0.13F, false);
        bar(d, shiro, at, rx, rz, h, -0.46F, 0.46F, 0.22F, 0.10F, true);
        bar(d, shiro, at, rx, rz, h, -0.30F, 0.30F, -0.26F, 0.10F, true);
    }

    private static void bar(FxDraw d, FxStyle s, Vec3 at, float rx, float rz, float h, float a, float b, float at2, float w, boolean flat) {
        d.at(at).cloth(s, 2, 1, (u, v, c) -> {
            float l = Mth.lerp(u, a, b), e = at2 + (v * 2 - 1) * w, x = (flat ? l : e) * h, y = (flat ? e : l) * h * 1.1F;
            c.set(rx * x, y, rz * x);
        });
    }

    // ------------------------------------------------------------ 永字八法

    /** 字の面。筒の内側（半径 1.35）に立てる。x=右 y=上。w は (t, 半幅) の並び */
    private static Shape kaku(float x0, float y0, float x1, float y1, float x2, float y2, float... w) {
        return (t, o) -> {
            float u = 1 - t, x = u * u * x0 + 2 * u * t * x1 + t * t * x2, y = u * u * y0 + 2 * u * t * y1 + t * t * y2;
            shell(o, x, y, 1.35F);
            o[6] = width(w, t);
        };
    }

    private static void shell(float[] o, float x, float y, float rad) {
        float a = x / rad, s = Mth.sin(a), c = Mth.cos(a);
        o[0] = rad * s;
        o[1] = y;
        o[2] = rad * (c - 1);
        o[3] = s;
        o[4] = 0;
        o[5] = c;
    }

    static float width(float[] w, float t) {
        for (int i = 2; i < w.length; i += 2) if (t <= w[i]) {
            float q = (t - w[i - 2]) / (w[i] - w[i - 2]);
            return Mth.lerp(q * q * (3 - 2 * q), w[i - 1], w[i + 1]);
        }
        return w[w.length - 1];
    }

    private static final Shape
        TEN = kaku(-0.24F, 1.16F, 0.04F, 1.06F, 0.17F, 0.72F, 0, 0.012F, 0.30F, 0.07F, 0.74F, 0.165F, 0.92F, 0.13F, 1, 0.03F),
        YOKO = kaku(-0.64F, 0.40F, -0.28F, 0.52F, 0.10F, 0.53F, 0, 0.09F, 0.12F, 0.13F, 0.5F, 0.085F, 0.85F, 0.115F, 1, 0.12F),
        TATE = kaku(0.07F, 0.60F, 0.12F, 0, 0.09F, -0.86F, 0, 0.13F, 0.08F, 0.145F, 0.5F, 0.105F, 0.9F, 0.135F, 1, 0.12F),
        HANE = kaku(0.11F, -0.84F, -0.04F, -0.94F, -0.30F, -0.58F, 0, 0.13F, 0.4F, 0.10F, 1, 0.006F),
        SAKU = kaku(-0.98F, 0.00F, -0.62F, 0.08F, -0.20F, 0.20F, 0, 0.07F, 0.14F, 0.115F, 0.6F, 0.075F, 1, 0.05F),
        RYAKU = kaku(-0.20F, 0.20F, -0.34F, -0.36F, -1.02F, -0.76F, 0, 0.07F, 0.35F, 0.115F, 0.7F, 0.10F, 1, 0.006F),
        TAKU = kaku(0.78F, 0.50F, 0.48F, 0.28F, 0.14F, 0.10F, 0, 0.05F, 0.2F, 0.125F, 1, 0.012F),
        HARAI = kaku(0.13F, 0.12F, 0.44F, -0.44F, 1.12F, -0.78F, 0, 0.03F, 0.45F, 0.10F, 0.78F, 0.20F, 1, 0.012F);

    /** 溜めの「一」。打ち手の右から左へ引く（向かい合う相手には左から右の一） */
    private static final Shape ICHI = (t, o) -> {
        float x = 1.25F - 2.5F * t;
        shell(o, x, -0.04F + 0.10F * Mth.sin(t * Mth.PI) - 0.06F * t, 1.7F);
        o[6] = width(new float[] {0, 0.10F, 0.10F, 0.22F, 0.45F, 0.15F, 0.85F, 0.19F, 1, 0.05F}, t);
    };
    /** 空の三日月。左下から右上へ */
    private static final Shape MIKAZUKI = (t, o) -> {
        float a = -2.35F + 2.75F * t;
        shell(o, 0.95F * Mth.cos(a - 0.35F) - 0.05F, 0.95F * Mth.sin(a - 0.35F) + 0.35F, 1.4F);
        o[6] = 0.20F * (float) Math.pow(Mth.sin(Mth.clamp(t * 0.96F + 0.03F, 0, 1) * Mth.PI), 0.8) + 0.004F;
    };
    /** 前宙の輪。少し傾けて、後ろからも輪に見せる */
    private static final Shape WA = (t, o) -> {
        float a = 2.1F - 6.9F * t, c = Mth.cos(a), s = Mth.sin(a), til = 0.55F;
        float y = 0.86F * s, z = 0.86F * c + 0.10F * t;
        o[0] = -Mth.sin(til) * y + (t - 0.5F) * 0.22F;
        o[1] = Mth.cos(til) * y;
        o[2] = z;
        o[3] = Mth.cos(til);
        o[4] = Mth.sin(til);
        o[5] = 0;
        o[6] = width(new float[] {0, 0.02F, 0.2F, 0.12F, 0.65F, 0.17F, 0.88F, 0.13F, 1, 0.01F}, t);
    };
    /** 真下へ落ちる縦の大画 */
    private static final Shape TAKI = (t, o) -> {
        shell(o, 0.05F * Mth.sin(t * 5), 1.30F - 2.25F * t, 1.4F);
        o[2] += 0.35F * Mth.sin(t * Mth.PI) - 0.10F;
        o[6] = width(new float[] {0, 0.05F, 0.12F, 0.20F, 0.55F, 0.17F, 0.9F, 0.26F, 1, 0.16F}, t);
    };
    /** 走り抜けの一筆。右の地すれすれから、行く手を斜めに横切って左の肩へ抜ける */
    private static final Shape NAGARE = (t, o) -> {
        float x = 1.35F - 2.75F * t;
        shell(o, x, -0.72F + 0.16F * t + 0.92F * t * t + 0.10F * Mth.sin(t * 7), 1.6F);
        o[6] = width(new float[] {0, 0.02F, 0.18F, 0.13F, 0.55F, 0.23F, 0.84F, 0.15F, 1, 0.006F}, t);
    };
}
