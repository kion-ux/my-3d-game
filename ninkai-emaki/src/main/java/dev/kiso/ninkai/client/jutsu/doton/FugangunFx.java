package dev.kiso.ninkai.client.jutsu.doton;

import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDebris;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.doton.Fugangun;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 枯山水。その土地の大岩が、草の根をぶら下げたまま浮いて巡り、下の地面に砂紋を掻く。守る時は噛み合って石垣になる。
 * 流れ: 掌が地を起こし、六つの岩が順に土を破って跳ね上がる(1〜8) → 行き過ぎて止まり、傾いた輪になって巡る → 撃つ岩は一瞬引かれてから飛ぶ → 砕けて角ばった欠けになり、土が低く割れて散る。
 * 見せ場: 三人称は肩越しに巡る六つの岩と、地に残る輪の筋。一人称は足もとから立ち上がって目の下をよぎる岩、撃った岩が的で砕ける様。
 */
final class FugangunFx {
    private static final float RISE = 13;

    private FugangunFx() {}

    static void register() {
        FxRegistry.registerEntity("doton/fugangun/iwa", (JutsuZone e) -> new Ring(e));
        FxRegistry.registerEntity("doton/fugangun/tobi", (JutsuProjectile e) -> new Tobi(e));
        FxRegistry.register("doton/fugangun/ataru", FugangunFx::ataru);
        FxRegistry.register("doton/fugangun/fureru", FugangunFx::fureru);
        FxRegistry.register("doton/fugangun/nerai", FugangunFx::nerai);
    }

    private static Iwakumi stone(int i) {
        return Iwakumi.of("uki_" + (1 + i % 3));
    }

    private static float size(int i) {
        return Fugangun.SIZE * 2 * (0.92F + 0.20F * RockMesh.hash(i * 13 + 5));
    }

    // ------------------------------------------------------------ 巡る輪

    private static final class Ring extends BodyFx<JutsuZone> {
        private final FxStyle[] skin;
        private final FxRamp dust;
        private final FxStyle suji;
        private final LivingEntity who;
        /** 岩ごとの今の場所。撃った・組んだの切り替えを滑らかにつなぐ */
        private final Vec3[] at = new Vec3[6], was = new Vec3[6];
        @SuppressWarnings("unchecked") private final Deque<Vec3>[] trail = new Deque[6];
        private final Vec3 birth;
        private final double[] floor = new double[6];
        private float wall, wallWas, yaw, yawWas;
        private int mask;

        Ring(JutsuZone e) {
            super(e);
            who = e.owner();
            birth = who != null ? who.position() : e.position();
            skin = Iwakumi.skins(c, birth);
            dust = RockMesh.dust(c, birth.add(0, 0.2, 0));
            suji = FxStyle.tile("noise").uvA(3, 1).calm(0.75F).ramp(dust).tint(0xB89878).glow(0).bloom(0).lit(1).edge(0.02F, 0.30F).edgeSoft(0.10F).soft(0);
            yaw = yawWas = who == null ? 0 : who.getYRot();
            for (int i = 0; i < 6; i++) {
                trail[i] = new ArrayDeque<>();
                Vec3 s = Fugangun.seat(i, 1 + i, birth, yaw);
                floor[i] = Iwakumi.ground(c.level, new Vec3(s.x, birth.y + 0.4, s.z), birth.y);
            }
            LoopSound.follow(e, "doton.fugangun.loop", 0.7F, () -> !e.isRemoved() && !e.ending() && e.fxParam() > 0).fade(14, 8);
        }

        private Vec3 feet(float partial) {
            return who == null || who.isRemoved() ? e.getPosition(partial) : who.getPosition(partial);
        }

        @Override
        protected void update() {
            mask = (int) e.fxParam();
            yawWas = yaw;
            yaw += Mth.wrapDegrees((who == null ? yaw : who.getYRot()) - yaw) * 0.35F;
            wallWas = wall;
            boolean w = (mask & Fugangun.WALL) != 0;
            wall = Mth.clamp(wall + (w ? 0.30F : -0.22F), 0, 1);
            Vec3 feet = feet(1);
            int n = Integer.bitCount(mask & 63);
            for (int i = 0; i < 6; i++) {
                was[i] = at[i];
                if ((mask & 1 << i) == 0) {
                    at[i] = null;
                    trail[i].addLast(Vec3.ZERO);
                } else {
                    Vec3 s = Fugangun.seat(i, age, feet, yaw), k = Fugangun.stack(Fugangun.order(mask & 63, i), n, feet, yaw);
                    Vec3 want = s.lerp(k, CoreCurve.smooth(wall));
                    float a = age - i * 1.1F;
                    if (a < RISE) {
                        // 土を破って跳ね上がり、行き過ぎてから席に着く
                        float up = a <= 0 ? 0 : (float) CoreCurve.back(Math.min(1, a / RISE));
                        want = new Vec3(want.x, Mth.lerp(up, floor[i] - 0.75, want.y), want.z);
                    }
                    if (at[i] != null && wall > 0 && wall < 1) want = at[i].lerp(want, 0.55);
                    at[i] = want;
                    if (was[i] == null) was[i] = want;
                    double g = Targets.groundY(c.level, want.x, want.y, want.z, 1, 3);
                    trail[i].addLast(Double.isNaN(g) || wall > 0.5F ? Vec3.ZERO : new Vec3(want.x, g + 0.035, want.z));
                    if (a > 0 && a <= 1.1F) burst(i);
                    // 土くれと根の土がこぼれ、下の地面が細く煙る
                    if (c.random.nextInt(a < 20 ? 2 : 9) == 0) c.emit("rock_pebble").ramp(dust).matte().at(want.subtract(0, 0.45, 0)).sphere(0.3F).dir(new Vec3(0, -1, 0), 30).speed(0.01F, 0.05F).gravity(0.045F).bounce(0.3F).life(14, 26).size(0.03F, 0.075F).playSpeed().randomStart().burst(a < 20 ? 3 : 1);
                    if (!Double.isNaN(g) && c.random.nextInt(5) == 0) c.emit("dust_kick").ramp(dust).matte().soft(0.4F).at(new Vec3(want.x, g + 0.08, want.z)).sphere(0.2F).speed(0.02F, 0.05F).drag(0.9F).life(10, 18).size(0.14F, 0.28F).alpha(Curve.of(0, 0.7F, 0.5F, 0.6F, 1, 0)).burst(1);
                }
                while (trail[i].size() > 26) trail[i].removeFirst();
            }
            if (e.ending() && age > 3) crumble();
        }

        private boolean fallen;

        /** 術が解ける: 残った岩は力を失って落ち、割れる */
        private void crumble() {
            if (fallen) return;
            fallen = true;
            for (int i = 0; i < 6; i++) {
                if (at[i] == null) continue;
                Vec3 p = at[i];
                int k = i;
                double g = Iwakumi.ground(c.level, p, p.y - 1.2) + 0.35;
                double fall = Math.sqrt(Math.max(0.2, p.y - g) / 0.03);
                c.after((int) Math.ceil(fall), () -> {
                    Vec3 q = new Vec3(p.x, g, p.z);
                    dustCrown(c, q.subtract(0, 0.3, 0), 1.1F, dust, 5);
                    FxDebris.burst(c.level, RockMesh.soil(c, q), q, new Vec3(0, 1, 0), 0.9F, 0.28F, 3, 0.2F, c.random);
                });
                c.draw((int) Math.ceil(fall) + 30, (d, t, a) -> {
                    float f = (float) Math.min(a, fall);
                    d.at(new Vec3(p.x, Math.max(g, p.y - 0.03 * f * f), p.z)).litFrom(p.add(0, 0.5, 0)).rotY(turn(k, age)).rotX(f * 2).scale(size(k));
                    stone(k).shatter(d, skin, (float) Math.max(0, a - fall), 28, Vec3.ZERO, 0.075F, 0.006F, k * 7);
                });
            }
        }

        private void burst(int i) {
            Vec3 g = new Vec3(at[i].x, floor[i] + 0.1, at[i].z), out = g.subtract(birth).multiply(1, 0, 1).normalize();
            dustCrown(c, g, 1.0F, dust, 7);
            FxDebris.burst(c.level, RockMesh.soil(c, g.add(0, 0.2, 0)), g.add(0, 0.2, 0), new Vec3(0, 1, 0).add(out.scale(0.5)).normalize(), 0.7F, 0.42F, 5, 0.22F, c.random);
            c.decal(FxStyle.sprite("rock_crack_" + (1 + i % 3)).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.55F).frame(11.9F), g, 0.95F, c.rand(0, 360), 150);
            FxScreen.shake(0.30F, 6, g, 14);
        }

        private float turn(int i, float a) {
            return i * 77 + a * (i % 2 == 0 ? 1.5F : -1.1F);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial;
            furrows(d, partial);
            if (fallen) return;
            Vec3 feet = feet(partial).subtract(feet(1));
            float w = Mth.lerp(partial, wallWas, wall), y = Mth.lerp(partial, yawWas, yaw);
            for (int i = 0; i < 6; i++) {
                if (at[i] == null || was[i] == null) continue;
                float b = a - i * 1.1F;
                if (b <= 0) continue;
                Vec3 p = was[i].lerp(at[i], partial);
                float lock = CoreCurve.smooth(w), s = size(i) * (1 + 0.22F * lock);
                // 組む時は、岩の広い面を敵へ向けて並べる
                d.at(p).litFrom(p.add(0, 0.6, 0)).rotY(Mth.rotLerp(lock, turn(i, a), -y + 40 * (i % 3) - 40)).rotX((1 - lock) * 7 * Mth.sin(a * 0.09F + i)).rotZ((1 - lock) * 7 * Mth.cos(a * 0.075F + i * 2)).scale(s);
                stone(i).draw(d, skin);
            }
        }

        /** 砂紋: 岩の通った下に、熊手で掻いた三本の筋が残る */
        private void furrows(FxDraw d, float partial) {
            for (int i = 0; i < 6; i++) {
                Vec3[] p = trail[i].toArray(new Vec3[0]);
                int n = p.length;
                for (int from = 0; from < n; ) {
                    while (from < n && p[from] == Vec3.ZERO) from++;
                    int to = from;
                    while (to + 1 < n && p[to + 1] != Vec3.ZERO && Math.abs(p[to + 1].y - p[to].y) < 0.8 && p[to + 1].distanceToSqr(p[to]) < 4) to++;
                    if (to - from >= 2) {
                        int f = from, m = to - from;
                        Vec3 o = p[f];
                        for (int k = -1; k <= 1; k++) {
                            float off = k * 0.20F;
                            d.at(o).cloth(suji, m, 1, (u, v, q) -> {
                                int j = Math.min(f + Math.round(u * m), n - 1);
                                Vec3 way = p[Math.min(j + 1, f + m)].subtract(p[Math.max(j - 1, f)]).normalize();
                                float old = (n - 1 - j + partial) / 26F, e = off + (v - 0.5F) * 0.13F * (1 - 0.4F * old);
                                q.set((float) (p[j].x - o.x - way.z * e), (float) (p[j].y - o.y), (float) (p[j].z - o.z + way.x * e));
                                q.erode = CoreCurve.clamp((old - 0.45F) / 0.55F) * 0.9F + 0.05F;
                                q.heat = 0.42F;
                            });
                        }
                    }
                    from = to + 1;
                }
            }
        }
    }

    // ------------------------------------------------------------ 飛ぶ岩

    private static final class Tobi extends BodyFx<JutsuProjectile> {
        private final FxStyle[] skin;
        private final FxRamp dust;
        private final int kind;
        private final FxStyle wake;
        private final Deque<Vec3> path = new ArrayDeque<>();
        private Vec3 way = Vec3.ZERO;

        Tobi(JutsuProjectile e) {
            super(e);
            kind = (int) e.fxParam();
            Vec3 on = c.entity() == null ? c.pos : c.entity().position();
            skin = Iwakumi.skins(c, on);
            dust = RockMesh.dust(c, on.add(0, 0.2, 0));
            wake = FxStyle.tile("smoke", "noise").uvA(3, 1).scrollA(-0.06F, 0).uvB(5, 2).scrollB(-0.09F, 0.01F).calm(0.6F).ramp(dust).matte().alpha(0.8F).edge(0.04F, 0.34F).edgeSoft(0.24F).soft(0.4F);
        }

        @Override
        protected void update() {
            Vec3 v = e.velocity(), at = e.position();
            if (v.lengthSqr() > 1.0E-4) way = v.normalize();
            path.addLast(at);
            while (path.size() > 7) path.removeFirst();
            if (age == 0) {
                wave(c, at, way, 1.2F, dust, 9);
                c.emit("dust_kick").ramp(dust).matte().soft(0.5F).at(at).dir(way.scale(-1), 40).speed(0.1F, 0.25F).drag(0.84F).life(10, 18).size(0.3F, 0.55F).rotation(-40, 40).burst(4);
                if (c.mine()) FxScreen.shake(0.28F, 5);
            }
            c.emit("rock_pebble").ramp(dust).matte().at(at.subtract(way.scale(0.4))).sphere(0.4F).dir(way.scale(-1), 40).speed(0.02F, 0.10F).inherit(v.scale(0.4)).gravity(0.04F).bounce(0.3F).life(14, 26).size(0.03F, 0.08F).playSpeed().randomStart().burst(2);
            if (age % 2 == 1) c.emit("smoke_poof_small").ramp(dust).matte().soft(0.4F).at(at.subtract(way.scale(0.7))).sphere(0.25F).inherit(v.scale(0.12)).speed(0.01F, 0.04F).drag(0.9F).life(9, 16).size(0.16F, 0.32F).alpha(Curve.of(0, 0.7F, 0.5F, 0.6F, 1, 0)).rotation(-40, 40).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, s = size(kind) * e.fxScale();
            Vec3 at = e.at(partial);
            // 撃たれた瞬間だけ進む向きに伸びる
            float st = 1 + 0.22F * Math.max(0, 1 - a / 4);
            Vec3 b = way.lengthSqr() < 0.1 ? new Vec3(0, 0, 1) : way;
            d.at(at).litFrom(at.add(0, 0.4, 0)).face(b).scale(s / (float) Math.sqrt(st), s / (float) Math.sqrt(st), s * st).rotX(a * 17).rotY(kind * 60);
            stone(kind).draw(d, skin);
            // 風を割る平たい筋が二枚
            float len = Math.min(3.6F, a * 1.1F);
            if (len > 0.5F) for (int k = 0; k < 2; k++) d.at(at.subtract(b.scale(0.1))).face(b.scale(-1)).rotZ(k * 90 + a * 9).cone(wake, s * 0.50F, s * 0.10F, len);
        }
    }

    // ------------------------------------------------------------ 当たる

    /** 向きに直角に開く土の輪。花弁のように欠けていて、細くなって消える */
    private static void wave(FxContext c, Vec3 at, Vec3 dir, float r, FxRamp dust, int life) {
        FxStyle s = FxStyle.tile("smoke", "noise").uvA(4, 0.6F).scrollA(0.004F, 0.04F).uvB(3, 1).calm(0.6F).ramp(dust).matte().edge(0.10F, 0.30F).edgeSoft(0.18F).soft(0.3F);
        float z = c.rand(0, 6);
        c.draw(life, (d, t, a) -> {
            float k = CoreCurve.out(t);
            d.at(at).face(dir).cloth(s.erode(0.10F + 0.9F * t * t), 28, 2, (u, v, o) -> {
                float th = u * Mth.TWO_PI, lobe = 0.8F + 0.24F * Mth.sin(th * 5 + z) + 0.12F * Mth.sin(th * 9 - z);
                float q = r * lobe * (0.25F + 0.75F * k) - (1 - v) * r * 0.42F * (1 - 0.6F * t);
                o.set(Mth.sin(th) * q, Mth.cos(th) * q, -0.35F * v * r * k);
            });
        });
    }


    /** 低い冠: 土が花弁のように外へ割れて開く */
    static void dustCrown(FxContext c, Vec3 g, float r, FxRamp dust, int life) {
        FxStyle s = FxStyle.tile("smoke", "noise").uvA(5, 0.9F).scrollA(0.004F, 0.05F).uvB(3, 1.3F).scrollB(-0.006F, 0.07F).warp(0.4F).calm(0.6F).ramp(dust).matte().edge(0.05F, 0).edgeSoft(0.22F).soft(0.5F);
        float z = c.rand(0, 6), kind = 4 + c.random.nextInt(3);
        c.draw(life + 9, (d, t, a) -> {
            float k = CoreCurve.out(a / (life * 0.8F));
            d.at(g).cloth(s.erode(0.05F + 0.95F * CoreCurve.smooth((t - 0.2F) / 0.8F)), 28, 5, (u, v, o) -> {
                float th = u * Mth.TWO_PI, lobe = 0.62F + 0.38F * Mth.sin(th * kind + z) + 0.16F * Mth.sin(th * 11 + z * 3);
                float out = r * (0.35F + (0.55F + 1.1F * lobe) * v * k + 0.25F * k), up = r * 1.15F * lobe * k * (v - 0.62F * v * v * (1 + t));
                o.set(Mth.sin(th) * out, up - 0.05F, Mth.cos(th) * out);
                o.heat = 0.55F + 0.35F * v;
                o.erode = 0.6F * CoreCurve.smooth((v - 0.45F) / 0.55F);
            });
        });
    }

    private static void ataru(FxContext c) {
        int k = (int) c.param(0, 0);
        boolean lob = c.param(1, 0) > 2;
        float s = size(k) * c.scale;
        Vec3 at = c.pos, d0 = c.dir.normalize();
        FxStyle[] skin = Iwakumi.skins(c, c.pos);
        FxRamp dust = RockMesh.dust(c, at.add(0, 0.2, 0));
        Vec3 push = d0.scale(0.11).add(0, lob ? 0.05 : 0.02, 0);
        double g = Iwakumi.ground(c.level, at, Double.NaN);
        boolean low = !Double.isNaN(g) && at.y - g < 1.6;
        Vec3 foot = new Vec3(at.x, low ? g + 0.03 : at.y, at.z);
        c.draw(40, (d, t, a) -> {
            d.at(at).litFrom(at.subtract(d0.scale(0.6)).add(0, 0.5, 0)).scale(s * 1.15F);
            stone(k).shatter(d, skin, a, 40, push, 0.155F, 0.0062F, k * 11 + 3);
        });
        FxDebris.burst(c.level, IwayariFx.stone(c, at), at, d0.scale(-0.6).add(0, 0.8, 0).normalize(), 0.9F, lob ? 0.52F : 0.40F, lob ? 9 : 6, 0.20F, c.random);
        // 打点の一瞬: 尖った石の光と、面に開く割れ
        if (!lob) wave(c, at, d0, 2.3F, dust, 10);
        c.emit(FxStyle.spark()).ramp(FxRamp.FIRE).heat(1.2F).glow(1).bloom(0.8F).at(at).dir(d0.scale(-1).add(0, 0.6, 0), 70).speed(0.2F, 0.6F).gravity(0.03F).drag(0.92F).life(5, 11).size(0.02F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(8);
        c.emit("smoke_billow").ramp(dust).matte().soft(0.8F).at(at).sphere(0.4F).dir(d0.scale(-0.4).add(0, 0.5, 0), 75).speed(0.12F, 0.30F).drag(0.84F).life(18, 32).size(0.55F * s, 1.2F * s).sizeCurve(Curve.of(0, 0.35F, 0.35F, 1, 1, 1.3F)).erode(Curve.of(0, 0, 0.35F, 0.15F, 1, 1)).rotation(-50, 50).burst(lob ? 7 : 5);
        c.emit("rock_pebble").ramp(dust).matte().at(at).sphere(0.4F).outward().speed(0.2F, 0.55F).gravity(0.045F).drag(0.97F).bounce(0.4F).life(18, 34).size(0.04F, 0.12F).playSpeed().randomStart().burst(12);
        if (low) {
            dustCrown(c, foot, lob ? 2.6F : 1.7F, dust, 10);
            c.decal(FxStyle.sprite("rock_crack_" + (1 + k % 3)).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.65F).frame(11.9F), foot, lob ? 2.0F : 1.3F, c.rand(0, 360), 150);
        }
        FxScreen.shake(lob ? 0.6F : 0.42F, 8, at, 20);
    }

    private static void fureru(FxContext c) {
        FxRamp dust = RockMesh.dust(c, c.pos);
        wave(c, c.pos, c.dir, 1.0F, dust, 8);
        c.emit(FxStyle.spark()).ramp(FxRamp.FIRE).heat(1.1F).glow(1).bloom(0.7F).at(c.pos).dir(c.dir, 60).speed(0.15F, 0.45F).gravity(0.03F).drag(0.92F).life(4, 9).size(0.018F, 0.04F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(7);
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos).sphere(0.2F).dir(c.dir, 50).speed(0.1F, 0.3F).gravity(0.045F).bounce(0.4F).life(12, 24).size(0.03F, 0.09F).playSpeed().randomStart().burst(6);
        c.emit("dust_kick").ramp(dust).matte().soft(0.4F).at(c.pos).dir(c.dir, 40).speed(0.05F, 0.14F).drag(0.86F).life(8, 15).size(0.2F, 0.42F).rotation(-40, 40).burst(3);
        FxScreen.shake(0.3F, 5, c.pos, 8);
    }

    /** 落岩の影。落ちるにつれて濃く締まる */
    private static void nerai(FxContext c) {
        int life = Math.max(6, (int) c.param(0, 24));
        FxStyle s = FxStyle.tile("noise").uvA(3, 2).calm(0.9F).ramp(FxRamp.INK).glow(0).bloom(0).lit(1).edge(0.10F, 0.10F).edgeSoft(0.5F).soft(0);
        var g = c.ground(4);
        c.draw(life + 1, (d, t, a) -> d.groundRing(s.alpha(0.18F + 0.34F * t * t).erode(0.1F), c.pos, 0, 2.6F - 1.7F * CoreCurve.smooth(t), 0.02F, g));
    }
}
