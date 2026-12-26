package dev.kiso.ninkai.client.jutsu.futon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuBeam;
import dev.kiso.ninkai.jutsu.pack.futon.Daitoppuu;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 風遁・大突風の見た目。
 * 題: 野分。旅人の懐紙と菅笠が、突風に巻き上げられて宙に列をなす街道の一瞬。風は墨を含んだ大筆の「払い」で描く。
 * 流れ: 落ち葉と細い筋が口元へ吸い寄せられる(4) → 太い払いが何本も一気に走る(3) → 払いが次々に入れ替わり、懐紙が波打つ列になって飛び、草が風下へ伏す(〜50) → 吐き切ると、風の尻尾が口元から離れて駆け抜け、草が起き直る(16)
 * 見せ場: 三人称=横長の画面いっぱいに走る筆の払いと、S字に連なる白い懐紙。一人称=視界の縁を後ろから前へ走る筆と紙、中央で後ずさる的
 */
final class DaitoppuuFx {
    /** 野分の空: 墨藍 → 鈍色 → 胡粉 */
    private static final FxRamp NOWAKI = FxRamp.stops(0F, 0x2C3C4C, 0.16F, 0x5C7484, 0.32F, 0x9DB2B8, 0.50F, 0xD6DFDC, 0.72F, 0xF6F7F0, 1F, 0xFFFFFF);
    private static final FxRamp WASHI = FxRamp.stops(0F, 0x2A2430, 0.30F, 0x6E6258, 0.60F, 0xD8CCB2, 0.85F, 0xF6EFDC, 1F, 0xFFFDF4);
    private static final FxRamp WARA = FxRamp.stops(0F, 0x3E2A14, 0.35F, 0x8A6630, 0.65F, 0xD2A95C, 1F, 0xF6DFA0);
    private static final float TAN = (float) Math.tan(Math.toRadians(Daitoppuu.SPREAD - 2));

    private DaitoppuuFx() {}

    static void register() {
        FxRegistry.register("futon/daitoppuu/inhale", DaitoppuuFx::inhale);
        FxRegistry.registerEntity("futon/daitoppuu/gale", (JutsuBeam e) -> new Gale(e));
        FxRegistry.register("futon/daitoppuu/slam", DaitoppuuFx::slam);
        FxRegistry.register("futon/daitoppuu/kindle", DaitoppuuFx::kindle);
    }

    /** 息を吸う: 前の空気が細い筋になって口へ集まる */
    private static void inhale(FxContext c) {
        FxAnchor mouth = c.entity() == null ? FxAnchor.at(c.pos) : FxAnchor.bone(c.entity(), "mouth");
        Vec3 dir = c.dir.normalize(), r = Kaze.UP.cross(dir).normalize(), u = dir.cross(r), at = c.pos;
        FxStyle line = Kaze.brush(NOWAKI, 1.2F, 0.5F, -0.06F).edge(0.20F, 0.16F).heat(1.3F);
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        if (!fp) c.draw(7, (d, t, age) -> {
            for (int i = 0; i < 7; i++) {
                float an = i * 0.898F * 2, head = 1.1F * CoreCurve.out(t * 1.1F);
                d.at(at).cloth(line.erode(0.10F + 0.6F * t), 20, 2, (q, v, o) -> {
                    // 外から渦を巻いて口へ
                    float s = 1 - q, rad = 0.05F + 1.15F * s * s, a = an + s * 1.7F + (v - 0.5F) * 0.20F * s, z = 0.05F + 2.1F * s;
                    float x = Mth.cos(a) * rad, y = Mth.sin(a) * rad;
                    o.set((float) (r.x * x + u.x * y + dir.x * z), (float) (r.y * x + u.y * y + dir.y * z), (float) (r.z * x + u.z * y + dir.z * z));
                    o.erode = q > head || q < head - 0.75F ? 1 : 0;
                    o.heat = 0.7F + 0.5F * q;
                });
            }
        });
        for (int i = 1; i <= 3; i++) c.emit("leaf_" + i).ramp(Kaze.leafy(c, at.subtract(0, 1.4, 0))).matte().at(at.add(dir.scale(2.2))).sphere(1.1F).speed(0, 0.05F).attract(() -> mouthPos(c, at), 0.09F, 0.3F).life(6, 9).size(0.05F, 0.09F).tumble().randomStart().burst(4);
    }

    private static Vec3 mouthPos(FxContext c, Vec3 or) {
        return c.entity() == null ? or : c.entity().getEyePosition().subtract(0, 0.15, 0);
    }

    // ------------------------------------------------------------ 暴風

    private static final class Gale extends BodyFx<JutsuBeam> {
        private static final int STROKES = 16;
        private final FxStyle stroke = Kaze.brush(NOWAKI, 1.0F, 0.85F, -0.10F).calm(0.22F).edge(0.02F, 0.16F).edgeSoft(0.12F).heat(1.12F).lit(0.35F), hair = Kaze.brush(NOWAKI, 1.4F, 0.4F, -0.14F).edge(0.16F, 0.2F).heat(1.35F);
        private final FxStyle straw = FxStyle.tile("fude", "noise").uvA(1, 9).uvB(1, 6).calm(0.15F).ramp(WARA).matte().lit(0.9F).soft(0).solid(true);
        private final FxStyle shell = Kaze.brush(NOWAKI, 7, 1.1F, 0).scrollA(0.02F, -0.05F).scrollB(-0.015F, -0.08F).calm(0.26F).edge(0, 0.10F).edgeSoft(0.16F).heat(1.05F).lit(0.25F);
        private final FxStyle face = Kaze.brush(NOWAKI, 3, 1.6F, 0).scrollA(0, 0.09F).scrollB(0.01F, 0.13F).calm(0.62F).edge(0, 0.04F).edgeSoft(0.10F).heat(1.0F).lit(0.35F).solid(true).soft(0);
        private final FxStyle haze = FxStyle.tile("smoke", "noise").uvA(2, 0.9F).scrollA(0.004F, -0.045F).uvB(3, 1.3F).scrollB(-0.006F, -0.07F).calm(0.45F).ramp(NOWAKI).heat(0.98F).glow(0).bloom(0).lit(0.4F).alpha(0.40F).edge(0, 0.30F).edgeSoft(0.24F).soft(0.9F);
        private final Hanabira kaishi = new Hanabira(64, "kaishi", WASHI, e.seed());
        private final Map<Long, Optional<FxRamp>> soil = new HashMap<>();
        private final FxStyle[] kusa = new FxStyle[4];
        private FxGround ground;
        private Vec3 measured = Vec3.ZERO, r = new Vec3(1, 0, 0), u = Kaze.UP, f = new Vec3(0, 0, 1);
        private int stop = -1;

        Gale(JutsuBeam e) {
            super(e);
            LoopSound.follow(e, "futon.daitoppuu.loop", 1.5F, () -> !e.ending()).fade(3, 10);
        }

        private boolean fp() {
            LivingEntity o = e.owner();
            return o != null && FxAnchor.firstPerson(o);
        }

        @Override
        protected void update() {
            Vec3 at = e.start(1), tip = e.end(1), dir = tip.subtract(at).normalize();
            if (ground == null || at.distanceToSqr(measured) > 9) {
                ground = FxGround.around(c.level, at, 16);
                measured = at;
            }
            if (age == 0) {
                boolean fp = fp();
                c.draw(9, (d, t, a) -> {
                    d.warpRing(at.add(dir.scale(1.5 + 5 * t)), 3.6F + 2 * t, t, 0.25F, 1.1F * (1 - t));
                });
                FxScreen.shake(0.30F, 8, at, 14);
                if (fp) FxScreen.radialBlur(0.20F, 8);
            }
            if (e.ending()) {
                if (stop < 0) {
                    stop = age;
                    settle(at, dir);
                }
                return;
            }
            float reach = (float) Math.min(at.distanceTo(tip), 2 + age * Daitoppuu.FRONT);
            // 地をなめる土煙・木の葉
            Vec3 flat = dir.multiply(1, 0, 1).normalize();
            for (int i = 0; i < 2; i++) {
                float s = 2 + c.random.nextFloat() * (reach - 2);
                Vec3 p = at.add(dir.scale(s)).add(r.scale(c.rand(-1, 1) * s * TAN * 0.9));
                double y = ground.height(p.x, p.z);
                if (Math.abs(y - p.y) > 1.2 + s * TAN) continue;
                Vec3 g = new Vec3(p.x, y, p.z);
                Kaze.dust(c, c.dustRamp(g), 0.85F).alpha(0.42F, Curve.HOLD_FADE).at(g.add(0, 0.3, 0)).dir(flat.add(0, 0.12, 0), 14).speed(0.45F, 0.85F).drag(0.92F).burst(1);
                c.emit("leaf_" + (1 + age % 4)).ramp(Kaze.leafy(c, g)).matte().at(g.add(0, 0.2, 0)).box(0.8F, 0.2F, 0.8F).dir(flat.add(0, 0.22, 0), 18).speed(0.5F, 0.95F).drag(0.96F).turbulence(0.02F, 0.6F).gravity(0.006F).life(16, 30).size(0.06F, 0.11F).tumble().randomStart().burst(2);
            }
            c.emit("wind_streak").ramp(NOWAKI).heat(1.5F).glow(0.1F).at(at.add(dir.scale(3))).sphere(1.2F).dir(dir, 16).speed(0.9F, 1.4F).drag(0.96F).life(7, 11).size(0.4F, 0.9F).alpha(0.8F, Curve.FADE).burst(1);
            if (age % 5 == 0) FxScreen.shake(0.11F, 7, at, 12);
            if (c.entity() != null && fp() && age % 10 == 2) FxScreen.speedLines(0.16F, 10, 0xEAF0EE);
        }

        /** 風が抜けた後、懐紙がひらひらと舞い落ちて草の上に残る */
        private void settle(Vec3 at, Vec3 dir) {
            for (int i = 0; i < 26; i++) {
                float s = 2.5F + 0.42F * i;
                Vec3 p = at.add(dir.scale(s)).add(r.scale(c.rand(-0.9F, 0.9F) * s * TAN)).add(0, c.rand(0.1F, 0.9F) * s * TAN, 0);
                c.emit("kaishi").ramp(WASHI).matte().at(p).dir(dir, 24).speed(0.10F, 0.34F).drag(0.93F).turbulence(0.012F, 0.5F).gravity(0.010F).life(46, 80).size(0.17F, 0.26F).tumble().randomStart().alpha(1F, Curve.HOLD_FADE).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, te = stop < 0 ? -1 : a - stop, gone = te < 0 ? 0 : CoreCurve.clamp(te / 16F);
            Vec3 at = e.start(partial), tip = e.end(partial);
            if (te < 0) {
                f = tip.subtract(at).normalize();
                r = Math.abs(f.y) > 0.97 ? new Vec3(1, 0, 0) : Kaze.UP.cross(f).normalize();
                u = f.cross(r);
            }
            boolean fp = fp(), wall = e.blocked();
            float full = (float) Daitoppuu.REACH, reach = wall ? (float) at.distanceTo(tip) : full, front = Math.min(reach, 0.6F + a * (float) Daitoppuu.FRONT * 1.2F), tail = te < 0 ? 0 : te * 1.3F;
            if (!fp) kasumi(d, at, a, te, front, tail);
            strokes(d, at, a, te, fp, front, tail, reach, wall);
            walls(d, at, a, te, fp, reach);
            if (!fp) lead(d, at, a, te, reach);
            papers(d, at, a, te, fp, reach, wall);
            if (!fp) hat(d, at, a);
            grass(d, at, a, te, front, tail);
            if (te < 0) d.warpHeat(at.add(f.scale(Math.min(front, 6))), 3.4F, 0.40F);
        }

        /** 空気の壁。息の一押しごとに、押し固められた空気が前へ膨らんだ椀になって走る。縁だけが白く破れる */
        private void walls(FxDraw d, Vec3 at, float a, float te, boolean fp, float reach) {
            for (int i = 0; i < 6; i++) {
                float born = i * 9.5F, t = a - born;
                if (t < 0 || te >= 0 && born > stop) continue;
                float s = 0.5F + 1.25F * t, over = CoreCurve.smooth((s - reach + 4.2F) / 4.2F), big = 0.25F + s * TAN * (i == 0 ? 1.12F : 0.98F), ph = i * 1.9F;
                boolean first = i == 0;
                if (over >= 1) continue;
                Vec3 p = at.add(f.scale(Math.min(s, reach)));
                d.at(p).standOn(f).lathe(shell.erode(0.10F + 0.90F * over), 44, 7, (u, v, o) -> {
                    float lump = 1 + 0.07F * Mth.sin(u * 5 * Mth.TWO_PI + ph + t * 0.4F) + 0.04F * Mth.sin(u * 11 * Mth.TWO_PI - ph * 2), q = 0.42F + 0.58F * v;
                    o.set(big * q * lump, big * (0.62F * (1 - q * q) - (v > 0.8F ? (v - 0.8F) * 1.1F : 0)), 1, 0.60F + 0.75F * v * v);
                    // 真ん中は澄んで、縁へ向かって濃い。一人称では的を隠さない
                    // 輪は閉じない。三つの弧に破れて、息ごとに違う所が切れる
                    float gap = CoreCurve.smooth((0.02F - 0.55F * Mth.sin(u * 3 * Mth.TWO_PI + ph * 2.3F) - 0.35F * Mth.sin(u * Mth.TWO_PI + ph)) / 0.7F);
                    o.erode = Mth.clamp((fp ? 1.45F : 1.05F) * (1 - v) + (v > 0.92F ? 0.25F : 0) + 0.72F * gap + 0.6F * (1 - CoreCurve.clamp(t / 4F)) * (first ? 0 : 1), 0, 1);
                });
                d.warpRing(p, big * 1.25F, 0.72F, 0.16F, (first ? 0.55F : 0.22F) * (1 - over));
            }
        }

        /** 帯の後ろに広がる薄い霞。外と内が違う速さで流れ、大きな切れ間から向こうが透ける */
        private void kasumi(FxDraw d, Vec3 at, float a, float te, float front, float tail) {
            float end = te < 0 ? 0 : CoreCurve.smooth(te / 14F), z0 = Math.max(0.9F, tail), z1 = front + 0.8F;
            if (z1 - z0 < 1) return;
            for (int k = 0; k < 2; k++) {
                float wide = k == 0 ? 1.12F : 0.74F, ph = k * 2.4F;
                d.at(at).standOn(f).rotY(a * (k == 0 ? 1.6F : -2.3F)).lathe(haze.erode(0.16F + 0.10F * k + 0.74F * end), 32, 9, (u, v, o) -> {
                    float s = Mth.lerp(v, z0, z1), lump = 1 + 0.10F * Mth.sin(u * 3 * Mth.TWO_PI + s * 0.8F - a * 0.5F + ph);
                    o.set((0.12F + s * TAN * wide) * lump, s, 1, 0.62F + 0.32F * v);
                    o.erode = Mth.clamp(0.34F + 0.40F * Mth.sin(u * 2 * Mth.TWO_PI + s * 0.35F - a * 0.22F + ph) + 0.62F * v * v * v, 0, 1);
                });
            }
        }

        /** 顔は暴風の先頭に居続け、息の一押しごとに前へ突き出す。払いはすべて、この顔の鬣になる */
        private void lead(FxDraw d, Vec3 at, float a, float te, float reach) {
            float far = Math.max(1.2F, reach - 2.6F), beat = Mth.positiveModulo(a, 9.5F), kick = (float) Math.exp(-beat * 0.42F) * CoreCurve.clamp(beat / 1.2F), s = Math.min(far, 0.4F + a * (float) Daitoppuu.FRONT * 0.95F);
            boolean there = s >= far;
            float run = te < 0 ? 0 : te * 0.75F, size = (0.45F + 1.45F * CoreCurve.smooth(s / 9F)) * (1 + 0.10F * kick * (there ? 1 : 0));
            Vec3 p = at.add(f.scale(s + (there ? 0.9F * kick + 0.25F * Mth.sin(a * 0.33F) : 0) + run)).add(u.scale(0.25F * size + 0.14F * Mth.sin(a * 0.21F)));
            kao(d, p, size, a, te < 0 ? 0 : CoreCurve.clamp(te / 13F));
        }

        /** 風の先頭の顔。天狗のように反り上がった長い鼻、せり出す眉、落ち窪んだ眼。鬣は後ろへ千切れていく */
        private void kao(FxDraw d, Vec3 p, float size, float t, float over) {
            float grow = size * CoreCurve.out((t + 1) / 4F), gone = CoreCurve.smooth(over * 1.25F);
            if (gone >= 1) return;
            d.at(p).cloth(face.erode(0.02F + 0.98F * gone), 44, 26, (u, v, o) -> {
                float th = (u * 2 - 1) * Mth.PI, sx = Mth.sin(th), cy = Mth.cos(th), at = Math.abs(th), rad, z, up, heat, er = 0;
                if (v < 0.36F) {
                    float n = v / 0.36F, tip = 1 - n;
                    rad = 0.03F + 0.19F * (float) Math.pow(n, 0.6);
                    z = 0.30F + 1.75F * tip;
                    up = 0.08F + 0.46F * (float) Math.pow(tip, 1.7);
                    heat = 0.80F + 0.34F * tip + 0.16F * cy;
                } else if (v < 0.74F) {
                    float n = (v - 0.36F) / 0.38F, mid = bell(n, 0.45F, 0.26F), brow = bell(at, 0.62F, 0.34F) * mid, eye = bell(at, 1.22F, 0.26F) * bell(n, 0.42F, 0.20F), mouth = bell(at, Mth.PI, 0.72F) * bell(n, 0.50F, 0.15F), cheek = bell(at, 1.95F, 0.34F) * mid;
                    rad = 0.22F + 0.70F * n;
                    z = 0.30F - 0.44F * n * n + 0.42F * brow - 0.24F * eye - 0.22F * mouth + 0.20F * cheek;
                    up = 0.08F * (1 - n);
                    heat = 0.66F + 0.16F * cy + 0.34F * brow - 0.72F * eye - 0.60F * mouth + 0.18F * cheek;
                } else {
                    float n = (v - 0.74F) / 0.26F, lock = 0.5F + 0.5F * Mth.sin(th * 9 + 1.3F * Mth.sin(th * 2));
                    rad = 0.92F + (0.06F + 0.20F * lock) * n + 0.05F * Mth.sin(n * 7 - t * 1.4F + th * 3);
                    z = -0.14F - (0.7F + 1.25F * lock) * n;
                    up = 0.20F * n * n;
                    heat = 0.58F + 0.42F * lock - 0.15F * n;
                    er = Mth.clamp(n * n * (1.05F - 0.55F * lock) + 0.45F * n * (1 - lock), 0, 1);
                }
                float x = sx * rad * grow, y = (cy * rad * 1.08F + up) * grow, w = z * grow;
                o.set((float) (r.x * x + u0().x * y + f.x * w), (float) (r.y * x + u0().y * y + f.y * w), (float) (r.z * x + u0().z * y + f.z * w));
                o.heat = heat;
                o.erode = er;
            });
        }

        private Vec3 u0() { return u; }

        private static float bell(float x, float mid, float wide) {
            float q = (x - mid) / wide;
            return (float) Math.exp(-q * q);
        }

        /** 大筆の払い。起筆は太く重く、走るほど割れて掠れ、終いは波頭のように巻く */
        private void strokes(FxDraw d, Vec3 at, float a, float te, boolean fp, float front, float tail, float reach, boolean wall) {
            for (int i = 0; i < STROKES; i++) {
                boolean thin = i % 5 > 1;
                float span = 15 + 3 * (i % 4), born = i * 0.45F, n = (a - born) / span;
                if (n < 0) continue;
                int turn = (int) n;
                float q = n - turn;
                // 吐き終えた後に生まれる筆は描かない
                if (te >= 0 && a - q * span > stop) continue;
                int seed = i * 131 + turn * 17;
                // 太い払いは六方へ等間隔に開き、間に空を残す。細い筋がその間を縫う
                int fat = i / 5 * 2 + i % 5;
                float ang = (thin ? Mth.frac(i * 0.381966F + turn * 0.27F) : (fat + 0.35F * Mth.frac(seed * 0.44F) + turn * 0.37F) / 7F) * Mth.TWO_PI, rho = thin ? 0.35F + 0.65F * Mth.frac(seed * 0.618F) : 0.74F + 0.26F * Mth.frac(seed * 0.618F), wid = (thin ? 0.10F : 0.62F + 0.42F * Mth.frac(seed * 0.347F)) * (fp ? 0.6F : 1), bend = (Mth.frac(seed * 0.71F) - 0.5F) * 0.7F, curl = 0.46F + 0.34F * Mth.frac(seed * 0.29F);
                if (fp) rho = 0.95F + 0.35F * Mth.frac(seed * 0.618F);
                float s0 = (fp ? 1.6F : 0.02F) + (thin ? 2.6F : 0.4F) * Mth.frac(seed * 0.53F), s1 = Math.min(reach + 1.2F, (thin ? 7F : fp ? 8.5F : 7.2F) + (thin || fp ? 4.5F : 3.2F) * Mth.frac(seed * 0.83F)), head = 1.05F * CoreCurve.out(q * 2.1F), end = CoreCurve.smooth((q - 0.42F) / 0.58F), rr = rho, aa = ang, ph = i;
                boolean roll = !thin && !wall;
                d.at(at).cloth((thin ? hair : stroke).erode(0.03F + 0.72F * end), 40, thin ? 2 : 5, (w, v, o) -> {
                    float k = Math.min(1, w / 0.66F), s = s0 + (s1 - s0) * k + 2.2F * q, side = (v - 0.5F) * wid * (0.30F + 1.0F * Mth.sin(Mth.PI * Mth.clamp(0.16F + w * 0.80F, 0, 1))) * (1 + s * 0.05F) * (w > 0.62F ? 1 - 0.90F * CoreCurve.smooth((w - 0.62F) / 0.38F) : 1);
                    float an = aa + bend * k * k + 0.05F * Mth.sin(s * 0.9F - a * 0.7F + ph), rad = 0.06F + s * TAN * rr * (0.82F + 0.18F * k) + 0.10F * Mth.sin(s * 1.1F - a * 0.8F + ph * 2), z = s;
                    if (w > 0.66F && roll) {
                        // 波頭の巻き。外へ起き上がって内へ巻き込む
                        float c0 = (w - 0.66F) / 0.34F, th = c0 * 1.25F * Mth.TWO_PI, cr = curl * (1 + s1 * 0.045F) * (1 - 0.72F * c0);
                        z += Mth.sin(th) * cr;
                        rad += curl * (1 + s1 * 0.045F) - Mth.cos(th) * cr;
                    } else if (w > 0.66F) z += (w - 0.66F) * 3;
                    // 帯の面は外を向く
                    float ca = Mth.cos(an), sa = Mth.sin(an), x = ca * rad - sa * side, y = sa * rad + ca * side;
                    o.set((float) (r.x * x + u.x * y + f.x * z), (float) (r.y * x + u.y * y + f.y * z), (float) (r.z * x + u.z * y + f.z * z));
                    o.heat = 0.52F + 0.55F * k + 0.25F * (v - 0.5F);
                    o.erode = w > head || z < tail || z > front + 1.5F ? 1 : 0.42F * w * w * w + 0.55F * CoreCurve.clamp(end * 1.6F - w) + (w > 0.55F ? (w - 0.55F) * (0.5F + 0.5F * Mth.sin(v * 17 + ph * 3)) * 0.9F : 0);
                });
            }
        }

        /** 懐紙の列。同じ流れの線に乗るので、S字に連なって見える */
        private void papers(FxDraw d, Vec3 at, float a, float te, boolean fp, float reach, boolean wall) {
            kaishi.begin();
            for (int i = 0; i < kaishi.n; i++) {
                float b = kaishi.b[i], q = kaishi.c[i], g = kaishi.e[i];
                int lane = i % 3;
                float period = 26 + 5 * lane, off = kaishi.a[i] * period, run = a - off * 0.55F;
                if (run < 0) continue;
                float t = Mth.positiveModulo(run, period), born = a - t;
                if (te >= 0 && born > stop) continue;
                float s = 0.7F + 0.30F * t + 0.030F * t * t, over = Math.max(0, s - reach + 0.12F);
                if (s > reach + (wall ? 5 : 6)) continue;
                float base = lane * 2.1F + 0.6F, an = base + 0.62F * Mth.sin(s * 0.42F - a * 0.10F + lane) + (b - 0.5F) * 0.42F, rad = 0.10F + s * TAN * (0.42F + 0.20F * lane + 0.18F * (q - 0.5F)) + 0.34F * Mth.sin(s * 0.75F - a * 0.22F + lane * 2);
                if (fp) rad = Math.max(rad, 0.35F + s * TAN * 0.72F);
                float roll = a * (0.30F + 0.35F * g) + i, len = (0.15F + 0.075F * g) * CoreCurve.out(t / 3F), lx, ly, lz, ux, uy, uz, fold = 0.35F + 0.25F * Mth.sin(a * 0.7F + i);
                float z = s, ca = Mth.cos(an), sa = Mth.sin(an);
                if (wall && over > 0) {
                    // 壁に貼りつき、風に押されて外へずれていく
                    z = reach - 0.07F;
                    rad += over * 0.45F;
                    lx = (float) (r.x * Mth.cos(i) + u.x * Mth.sin(i));
                    ly = (float) (r.y * Mth.cos(i) + u.y * Mth.sin(i));
                    lz = (float) (r.z * Mth.cos(i) + u.z * Mth.sin(i));
                    ux = (float) f.x;
                    uy = (float) f.y;
                    uz = (float) f.z;
                    roll = 0.16F * Mth.sin(a * 1.3F + i);
                    fold = 0.10F;
                    len *= 1 - CoreCurve.smooth((over - 3.5F) / 1.5F);
                } else {
                    float cx = Mth.cos(a * 0.21F + i * 1.3F), sx = Mth.sin(a * 0.21F + i * 1.3F);
                    lx = (float) (f.x * 0.8F + u.x * cx + r.x * sx);
                    ly = (float) (f.y * 0.8F + u.y * cx + r.y * sx);
                    lz = (float) (f.z * 0.8F + u.z * cx + r.z * sx);
                    ux = (float) (r.x * ca + u.x * sa);
                    uy = (float) (r.y * ca + u.y * sa);
                    uz = (float) (r.z * ca + u.z * sa);
                    len *= 1 - CoreCurve.smooth((s - (float) Daitoppuu.REACH - 2.5F) / 3.5F);
                }
                float x = ca * rad, y = sa * rad + (wall ? 0 : 0.012F * s * s * (q - 0.2F));
                kaishi.put(i, (float) (r.x * x + u.x * y + f.x * z), (float) (r.y * x + u.y * y + f.y * z), (float) (r.z * x + u.z * y + f.z * z), lx, ly, lz, ux, uy, uz, roll, len * 1.15F, len * 0.86F, fold, 0.82F + 0.18F * q);
            }
            kaishi.draw(d.at(at));
        }

        /** 飛ばされた菅笠がひとつ、くるくると */
        private void hat(FxDraw d, Vec3 at, float a) {
            float t = a - 5;
            if (t < 0 || t > 34) return;
            float s = 1.0F + 0.34F * t + 0.007F * t * t, x = 0.8F * Mth.sin(t * 0.16F + 0.5F) - 0.3F, y = 0.35F + 0.055F * t + 0.35F * Mth.sin(t * 0.22F);
            float size = 0.42F * CoreCurve.out(t / 3F) * (1 - CoreCurve.smooth((t - 28) / 6F));
            d.at(at.add(f.scale(s)).add(r.scale(x)).add(u.scale(y))).face(f).rotZ(t * 13).rotX(40 + t * 19).rotY(t * 24).lathe(straw, 20, 5, (q, v, o) -> {
                o.set(size * (1 - v) + 0.015F, size * 0.52F * (float) Math.pow(v, 0.85), 1, 0.78F + 0.30F * v + 0.10F * Mth.sin(q * 10 * Mth.TWO_PI) - (v < 0.1F ? 0.35F : 0));
            });
        }

        /** 風下へ伏した草。突風の波が何度も通り過ぎる */
        private void grass(FxDraw d, Vec3 at, float a, float te, float front, float tail) {
            if (ground == null) return;
            Vec3 flat = f.multiply(1, 0, 1);
            if (flat.lengthSqr() < 0.05) return;
            flat = flat.normalize();
            double step = 0.64;
            float far = front + 1, yaw = (float) Mth.atan2(flat.x, flat.z);
            int R = Mth.ceil(far / step);
            int cx = Mth.floor(at.x / step), cz = Mth.floor(at.z / step);
            for (int ix = -R; ix <= R; ix++) for (int iz = -R; iz <= R; iz++) {
                long key = (long) (cx + ix) << 32 ^ (cz + iz) & 0xFFFFFFFFL;
                int h = (int) (key * 0x9E3779B97F4A7C15L >>> 40);
                double x = (cx + ix + 0.15 + 0.7 * ((h & 255) / 255.0)) * step, z = (cz + iz + 0.15 + 0.7 * ((h >> 8 & 255) / 255.0)) * step;
                double dx = x - at.x, dz = z - at.z, s = dx * flat.x + dz * flat.z, w = Math.abs(dx * flat.z - dz * flat.x);
                if (s < 1.0 || s > far || w > 0.3 + s * TAN * 0.92) continue;
                double y = ground.height(x, z);
                // 風の円錐が地面に触れている所だけ
                double axis = at.y + f.y / Math.max(0.2, Math.sqrt(f.x * f.x + f.z * f.z)) * s;
                if (axis - y > 1.0 + s * TAN || axis - y < -1.5) continue;
                FxRamp ramp = soil.computeIfAbsent(key, k -> Optional.ofNullable(Kaze.grass(c, new Vec3(x, y, z)))).orElse(null);
                if (ramp == null) continue;
                float edge = CoreCurve.clamp((float) (0.3 + s * TAN * 0.92 - w) * 1.6F), born = CoreCurve.back((float) (front - s) / 2.5F), wave = 0.5F + 0.5F * Mth.sin((float) s * 1.1F - a * 0.85F + (h & 7) * 0.2F), up = te < 0 ? 0 : CoreCurve.clamp((float) (tail * 1.4F - s) / 9F);
                float lie = Mth.clamp((0.62F + 0.45F * wave) * born * (0.5F + 0.5F * edge) - 0.7F * up, 0, 1.1F), size = (0.42F + 0.26F * ((h >> 16 & 15) / 15F)) * edge * Math.min(1, born * 1.4F);
                if (size < 0.05F) continue;
                int k = h & 3;
                if (kusa[k] == null) kusa[k] = Kaze.kusa(ramp, k);
                Kaze.tuft(d, kusa[k].ramp(ramp).heat(0.92F + 0.30F * wave).erode(CoreCurve.smooth((up - 0.35F) / 0.65F)), new Vec3(x, y, z), (float) flat.x + 0.18F * ((h >> 20 & 7) / 3.5F - 1) * (float) flat.z, (float) flat.z - 0.18F * ((h >> 20 & 7) / 3.5F - 1) * (float) flat.x, size, lie);
            }
        }
    }

    // ------------------------------------------------------------ 壁に叩きつけられる

    private static void slam(FxContext c) {
        Vec3 n = c.dir.normalize(), at = c.pos.add(n.scale(0.05));
        FxRamp dust = c.dustRamp(c.pos);
        float s = c.scale, yaw = c.rand(0, 360);
        FxStyle splash = Kaze.brush(NOWAKI, 0.9F, 0.8F, -0.06F).calm(0.2F).edge(0.02F, 0.12F).heat(1.15F);
        c.decal(FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(FxRamp.INK).matte(), c.pos, n, 1.15F * s, yaw, 80);
        c.draw(12, (d, t, age) -> {
            d.at(at).standOn(n).rotY(yaw);
            // 壁にぶつかった風が、菊の花のように四方へ割れる
            for (int i = 0; i < 11; i++) {
                float l = (1.0F + 0.55F * Mth.frac(i * 0.618F)) * s, w = 0.30F * s, head = 1.05F * CoreCurve.out(age / 4.5F), tail = CoreCurve.smooth((age - 3.5F) / 8F);
                d.push().rotY(i * 360F / 11 + 9 * Mth.sin(i * 2.1F)).cloth(splash.erode(0.06F + 0.8F * CoreCurve.smooth(t)), 18, 3, (q, v, o) -> {
                    float k = 0.25F * s + l * 1.25F * q, up = 0.05F + (q > 0.6F ? (q - 0.6F) * (q - 0.6F) * 3.4F * s : 0);
                    o.set((v - 0.5F) * w * (0.35F + Mth.sin(Mth.PI * Mth.clamp(q, 0.05F, 1))), up, k);
                    o.heat = 0.6F + 0.55F * q;
                    o.erode = q > head || q < tail ? 1 : 0;
                }).pop();
            }
        });
        Kaze.dust(c, dust, 0.75F * s).at(at).sphere(0.4F).dir(n, 75).speed(0.10F, 0.26F).burst(7);
        c.debris(at.add(n.scale(0.2)), n, 0.8F, 0.35F, 9, 0.13F);
        c.draw(6, (d, t, age) -> d.warpRing(at.add(n.scale(0.3)), 2.6F * s, t, 0.24F, 1.0F * (1 - t)));
        FxScreen.shake(0.20F, 6, at, 12);
    }

    // ------------------------------------------------------------ 煽られた火

    private static void kindle(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0.4, 1).normalize(), at = c.pos;
        FxRamp fire = FxRamp.stops(0F, 0x2A0A08, 0.22F, 0x8E1D0C, 0.45F, 0xE04A12, 0.68F, 0xFF962A, 0.86F, 0xFFDC7A, 1F, 0xFFFBE4);
        float s = c.scale;
        FxStyle flame = FxStyle.tile("flame", "noise").uvA(0.8F, 1.1F).scrollA(0, -0.07F).uvB(1, 1.4F).scrollB(0.01F, -0.11F).warp(0.12F).calm(0.45F).ramp(fire).glow(0.30F).bloom(0.5F).edge(0.30F, 0.02F).edgeSoft(0.10F).soft(0.2F);
        c.draw(20, (d, t, age) -> {
            // 風下へ這う炎の舌
            for (int i = 0; i < 7; i++) {
                float l = (2.6F + 1.7F * Mth.frac(i * 0.618F)) * s, w = (0.55F + 0.3F * Mth.frac(i * 0.37F)) * s, off = (i - 3) * 0.24F * s, go = CoreCurve.out((age - i % 3) / 7F), ph = i;
                if (age < i % 3) continue;
                d.at(at).face(f).rotZ(i % 2 == 0 ? 25 + i * 9 : -28 - i * 7).cloth(flame.erode(0.04F + 0.96F * CoreCurve.smooth((t - 0.30F) / 0.70F)), 5, 16, (u, v, o) -> {
                    float k = v * l * go, side = (u - 0.5F) * w * Mth.sin(Mth.PI * Mth.clamp(0.10F + 0.86F * (float) Math.pow(v, 0.8), 0, 1));
                    o.set(off * (1 + v) + side + 0.16F * Mth.sin(v * 5 - age * 0.7F + ph) * v, 0.10F + 0.34F * v * Mth.sin(v * 4 - age * 0.5F + ph), k + 0.9F * t * v);
                    o.heat = 1.12F - 0.72F * v;
                    o.erode = 0.45F * v * v;
                });
            }
        });
        c.emit("spark").ramp(fire).at(at).sphere(0.4F).dir(f, 22).speed(0.3F, 0.8F).drag(0.94F).gravity(0.004F).turbulence(0.03F, 0.6F).life(12, 26).size(0.03F, 0.06F).streak(2.2F).burst(22);
        c.light(6, 0xFF8A3A, 1.4F, 18);
    }
}
