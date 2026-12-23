package dev.kiso.ninkai.client.jutsu.raiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.combat.entity.JutsuAnchor;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷遁・雷槍の見た目。
 * 題: 十文字槍。撚り合わせた群青の稲妻が柄、金の穂先と、満ちた時に開く左右の鎌刃。
 * 流れ: 掌から柄が伸びる 30tick（満ちると鎌刃が開く）→ 投擲 3tick → 折れ曲がる太い筋が 3tick 残って千切れる → 突き立った槍から地を這う雷の根 → 1.4秒後に砕けてもう一度走る。
 * 見せ場: 構えた2.5ブロックの槍の影と、地面に焼き付く雷の樹（焦げ跡が残る）。一人称では穂先が画面の右奥で的を指す。
 */
final class RaiyariFx {
    /** 柄の群青: 紺 → 瑠璃 → 空 → 白 */
    private static final FxRamp RURI = FxRamp.stops(0F, 0x030B34, 0.20F, 0x0A2C9E, 0.42F, 0x1C66FF, 0.62F, 0x5CC4FF, 0.82F, 0xD9F5FF, 1F, 0xFFFFFF);
    /** 穂先の金: 焦げ茶 → 琥珀 → 金 → 白金 */
    private static final FxRamp KIN = FxRamp.stops(0F, 0x331200, 0.24F, 0xA85A00, 0.48F, 0xFFB81A, 0.74F, 0xFFEB8C, 1F, 0xFFFFF2);
    private static final float LEN = 2.5F;

    private RaiyariFx() {}

    static void register() {
        ChargeFx.register("raiton/raiyari", RaiyariFx::forge);
        FxRegistry.register("raiton/raiyari/throw", RaiyariFx::hurl);
        FxRegistry.registerEntity("raiton/raiyari/lance", (JutsuProjectile e) -> new Lance(e));
        FxRegistry.registerEntity("raiton/raiyari/stuck", (JutsuAnchor e) -> new Stuck(e));
        FxRegistry.register("raiton/raiyari/pierce", RaiyariFx::pierce);
        FxRegistry.register("raiton/raiyari/land", RaiyariFx::land);
        FxRegistry.register("raiton/raiyari/shatter", RaiyariFx::shatter);
    }

    // ------------------------------------------------------------ 槍そのもの

    private static final class Spear {
        final FxStyle strand = RaiBolt.paint(RURI).heat(1.45F), core = RaiBolt.light(RURI).heat(1.1F).bloom(0.8F);
        final FxStyle blade = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.8F).ramp(KIN).heat(1.15F).glow(0.14F).bloom(0.7F).soft(0);
        final FxStyle spine = FxStyle.tile("flow", "noise").uvA(1, 1).calm(1).ramp(KIN).heat(1.6F).glow(0.35F).bloom(1).soft(0).bias(0.03F);
        final FxStyle halo = FxStyle.glow().ramp(RURI).heat(0.7F).bloom(0.4F).soft(0);

        Spear front() {
            for (FxStyle s : new FxStyle[] {strand, core, blade, spine, halo}) s.front();
            return this;
        }

        Spear erode(float e) {
            strand.erode(e);
            core.erode(e);
            blade.erode(e);
            spine.erode(e);
            return this;
        }

        /**
         * @param tip 穂先 @param dir 穂先の向き @param len 全長 @param u 太さの倍率 @param open 鎌刃の開き 0..1 @param beat 稲妻を打ち直す拍
         */
        void draw(FxDraw d, Vec3 tip, Vec3 dir, float roll, float len, float u, float open, int beat) {
            Vec3 e1 = RaiBolt.across(dir, 0), e2 = RaiBolt.across(dir, 1), neck = tip.subtract(dir.scale(len * 0.27)), butt = tip.subtract(dir.scale(len));
            // 柄: 3筋の稲妻を撚る。節ごとに硬く折れる
            int n = 11;
            for (int k = 0; k < 3; k++) {
                Vec3[] p = new Vec3[n + 1];
                for (int i = 0; i <= n; i++) {
                    float t = i / (float) n, a = roll * Mth.DEG_TO_RAD + k * Mth.TWO_PI / 3 + t * 9.5F;
                    double r = u * (0.055 + 0.060 * RaiBolt.hash(beat * 31 + k * 101 + i * 7)) * Math.min(1, 0.25 + i * 0.5) * (i == n ? 1.9 : 1);
                    p[i] = neck.lerp(butt, t).add(e1.scale(Mth.cos(a) * r)).add(e2.scale(Mth.sin(a) * r));
                }
                RaiBolt.line(d, strand, p, 0.085F * u, 0.034F * u, 0, 1);
            }
            d.beam(core, neck, butt.lerp(neck, 0.12), 0.05F * u);
            // 石突からほつれる放電
            for (int k = 0; k < 3; k++) {
                Vec3 q = butt.subtract(dir.scale(len * 0.10)).add(e1.scale(RaiBolt.swing(beat * 13 + k) * 0.28 * u)).add(e2.scale(RaiBolt.swing(beat * 17 + k) * 0.28 * u));
                RaiBolt.line(d, strand, RaiBolt.kink(butt.lerp(neck, 0.08), q, 4, 0.05 * u, beat * 19 + k), 0.035F * u, 0.004F, 0, 1);
            }
            // 穂先: 平たい直刃。口金の玉と、左右へ開く鎌刃
            float head = len * 0.30F;
            Vec3 mid = tip.subtract(dir.scale(head * 0.5));
            d.at(mid).standOn(dir).rotY(roll).scale(1, 1, 0.34F).crystal(blade, 0.19F * u, head, 4);
            d.at(mid).standOn(dir).rotY(roll).scale(1, 1, 0.55F).crystal(spine, 0.065F * u, head * 0.94F, 4);
            d.at(neck.add(dir.scale(0.02 * u))).standOn(dir).rotY(roll).crystal(blade, 0.10F * u, 0.20F * u, 6);
            for (int k = -1; k <= 1; k += 2) {
                if (open <= 0.01F) break;
                float l = 0.86F * u * open;
                d.at(neck.add(dir.scale(0.05 * u))).standOn(dir).rotY(roll).rotZ(-k * Mth.lerp(open, 12, 74)).move(0, l * 0.42, 0).scale(1, 1, 0.36F).crystal(blade, 0.125F * u, l, 4).crystal(spine, 0.042F * u, l * 0.92F, 4);
                // 鎌刃の返し
                d.at(neck.add(dir.scale(0.05 * u))).standOn(dir).rotY(roll).rotZ(-k * Mth.lerp(open, 12, 74)).move(0, l * 0.88, 0).rotZ(k * 46).move(0, l * 0.12, 0).scale(1, 1, 0.36F).crystal(blade, 0.08F * u, l * 0.45F, 4);
            }
        }
    }

    /** 手の中の槍の向き。一人称は的を指すように画面奥へ、三人称は視線の向き */
    private static Vec3 grip(Entity e, FxPose p, float partial) {
        return p.view ? new Vec3(-0.21, 0.02, -1).normalize() : e.getViewVector(partial);
    }

    /** 手にした槍を描く。k=溜め具合 */
    private static void hold(FxDraw d, Spear s, Entity e, FxPose p, float k, float open, float age) {
        FxDraw o = d.anchor(p);
        float u = p.view ? 0.33F : 1, full = open >= 1 ? 1 : 0;
        Vec3 dir = grip(e, p, d.partial());
        // 一人称では拳の上に担ぐ。腕に隠れず、穂先が的の脇を指す
        Vec3 at = p.view ? p.pos().add(-0.07, 0.15, 0.02) : p.pos().add(0, 0.10, 0);
        float len = LEN * u * (0.24F + 0.76F * CoreCurve.out(k)), jitter = 0.012F * u * (0.5F + full);
        at = at.add(RaiBolt.swing((int) (age * 3)) * jitter, RaiBolt.swing((int) (age * 3) + 9) * jitter, 0);
        int beat = (int) (age / 1.5F);
        s.draw(o, at.add(dir.scale(len * 0.70)), dir, (p.view ? 62 : 90) + 4 * Mth.sin(age * 0.7F), len, u * (0.55F + 0.55F * k), open, beat);
        o.billboard(s.halo.alpha(0.55F + 0.25F * k), at, u * (0.45F + 0.35F * k), 0);
        // 手首へ這い上がる稲妻
        for (int i = 0; i < 3; i++) {
            Vec3 q = at.subtract(p.forward().scale(u * (0.35 + 0.3 * RaiBolt.hash(beat + i * 5)))).add(RaiBolt.across(p.forward(), 0).scale(u * 0.22 * RaiBolt.swing(beat * 3 + i))).add(RaiBolt.across(p.forward(), 1).scale(u * 0.22 * RaiBolt.swing(beat * 5 + i)));
            RaiBolt.line(o, s.strand, RaiBolt.kink(at, q, 4, 0.05 * u, beat * 7 + i), 0.030F * u, 0.006F * u, 0, 1);
        }
        o.light(at.add(dir.scale(len * 0.4)), p.view ? 1.8F : 6, 0x4E9BFF, (p.view ? 0.16F : 0.6F) * (1 + 1.6F * k));
    }

    // ------------------------------------------------------------ 溜め

    private static void forge(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        boolean fp = FxAnchor.firstPerson(e);
        float u = fp ? 0.33F : 1;
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        Spear s = new Spear().front();
        float[] full = {-1}, seen = {0, -1};
        FxNode[] me = new FxNode[1];
        // 溜めが終わっても1tickだけ手に残し、放つ演出の槍へ切れ目なく渡す
        me[0] = c.draw(-1, (d, t, age) -> {
            float now = level.at(d.partial());
            if (now > 0) seen[0] = now;
            else if (seen[0] > 0 || age > 5) {
                if (seen[1] < 0) seen[1] = age;
                if (age - seen[1] > 1.4F) {
                    me[0].kill();
                    return;
                }
            }
            if (!hand.resolve(d.partial(), p)) return;
            float k = seen[0];
            hold(d, s, e, p, k, full[0] < 0 ? 0 : CoreCurve.back(Math.min(1, (age - full[0]) / 3)), age);
        });
        FxStyle flash = FxStyle.flare().ramp(KIN).heat(1.4F).bloom(1).soft(0).front();
        nodes.add(c.every(-1, n -> {
            float k = level.at(1);
            if (k > 0.98F && full[0] < 0) {
                // 満ちた合図: 鎌刃が弾けるように開く
                full[0] = n;
                NkSounds.play(c.level, e.position().add(0, 1.6, 0), "raiton.raiyari.ready", 1F, 1F);
                c.draw(7, (d, t, age) -> {
                    if (!hand.resolve(d.partial(), p)) return;
                    Vec3 at = p.pos().add(grip(e, p, d.partial()).scale(LEN * u * 0.33));
                    d.anchor(p).billboard(flash, at, u * 1.5F * (1 - t), 45 * t);
                    d.anchor(p).billboard(flash, at, u * 1.0F * (1 - t), 45 + 45 * t);
                });
                if (c.mine()) FxScreen.shake(0.12F, 4);
            }
            // 足もとへ逃げる雷と、浮き上がる小石
            if (n % 4 == 0 && k > 0.15F) {
                Vec3 g = new Vec3(e.getX(), e.getY() + 0.12, e.getZ()), o = new Vec3(RaiBolt.swing(n * 7), 0, RaiBolt.swing(n * 11)).normalize();
                Vec3 a = g.add(o.scale(0.3)), b = g.add(o.scale(0.8 + 1.4 * k));
                FxStyle crawl = RaiBolt.paint(RURI).bias(0.1F);
                c.draw(5, (d, t, age) -> RaiBolt.line(d, crawl, RaiBolt.kink(a, b, 6, 0.14, n + (int) age * 3), 0.045F * (1 - t), 0.008F, 0.7F * t, 1));
                c.emit("rock_pebble").ramp(c.dustRamp(g)).matte().at(g).ring(1.1F, 0.6F).upward(6).speed(0.03F, 0.08F).gravity(0.002F).life(12, 20).size(0.03F, 0.07F).playSpeed().randomStart().burst(2);
            }
        }));
        nodes.add(c.emit(FxStyle.spark()).ramp(RURI).glow(1).bloom(1).at(hand).local().sphere(1.3F * u, 0.7F).inward().speed(0.09F * u, 0.17F * u).life(6, 11).size(0.016F * u, 0.034F * u).sizeCurve(Curve.of(0, 0, 0.3F, 1, 1, 0.4F)).streak(1.6F / u).core().rate(3, 600));
        dev.kiso.ninkai.client.sound.LoopSound.follow(e, "raiton.raiyari.charge", 0.9F, () -> level.at(1) > 0).pitch(() -> 0.8F + 0.45F * level.at(1)).fade(4, 3);
    }

    // ------------------------------------------------------------ 投擲

    /** entity=術者 params=[溜め] : 手を離れるまでの2tickと、手もとに残る放電 */
    private static void hurl(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean fp = FxAnchor.firstPerson(e);
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        Spear s = new Spear().front();
        float k = c.param(0, 1);
        c.draw(2, (d, t, age) -> {
            if (hand.resolve(d.partial(), p)) hold(d, s, e, p, k, k > 0.98F ? 1 : 0, age + 40);
        });
        float u = fp ? 0.33F : 1;
        FxStyle arc = RaiBolt.paint(RURI).front();
        c.draw(2, 9, (d, t, age) -> {
            if (!hand.resolve(d.partial(), p)) return;
            FxDraw o = d.anchor(p);
            for (int i = 0; i < 5; i++) {
                int q = i * 31 + (int) (age / 1.5F) * 7;
                Vec3 to = p.pos().add(new Vec3(RaiBolt.swing(q), RaiBolt.swing(q + 1), RaiBolt.swing(q + 2)).normalize().scale(u * (0.3 + 0.35 * RaiBolt.hash(q + 3)) * (1 - t * 0.6)));
                RaiBolt.line(o, arc, RaiBolt.kink(p.pos(), to, 5, 0.06 * u, q), 0.036F * u * (1 - t), 0.004F, 0, 1);
            }
        });
        c.after(2, () -> {
            Vec3 at = c.pos.add(c.dir.scale(1.2));
            FxStyle ring = FxStyle.ring(0.82F, 0.10F).ramp(KIN).heat(1.2F).bloom(0.8F).soft(0);
            c.draw(7, (d, t, age) -> {
                float r = (0.5F + 1.5F * CoreCurve.out(t)) * (0.7F + 0.3F * k);
                d.at(at.add(c.dir.scale(age * 0.35))).face(c.dir).quad(ring.a(0.82F, 0.12F * (1 - t)).alpha(1 - t), r, r);
            });
            c.draw(6, (d, t, age) -> d.warpRing(at.add(c.dir.scale(0.6)), 2.4F, 0.2F + 0.7F * t, 0.2F, 0.5F * (1 - t)));
            c.emit("dust_kick").ramp(c.dustRamp(e.position())).matte().at(e.position().add(0, 0.1, 0)).ring(0.5F, 0.4F).dir(c.dir.multiply(-1, 0, -1), 60).speed(0.08F, 0.2F).lift(0.02F).drag(0.86F).life(12, 20).size(0.3F, 0.6F).burst(8);
            if (c.mine()) {
                FxScreen.shake(0.35F, 7);
                FxScreen.radialBlur(0.45F * k + 0.1F, 5);
                FxScreen.speedLines(0.6F * k, 6, 0xBFE0FF);
            }
        });
    }

    // ------------------------------------------------------------ 飛ぶ槍と、残る太い筋

    private static final class Lance extends BodyFx<JutsuProjectile> {
        private final Spear s = new Spear();
        private Vec3 last, way, joint;
        private int n;

        Lance(JutsuProjectile e) {
            super(e);
            // 速すぎて、見え始めた時にはもう遠い。筋は投げた手もとから引く
            Entity o = e.getOwner();
            Vec3 from = o == null || o.distanceToSqr(e) > 400 ? e.position() : o.getEyePosition().add(c.dir.scale(0.9)).add(RaiBolt.across(c.dir, 0).scale(0.35)).add(0, -0.15, 0);
            last = joint = from;
            way = c.dir;
        }

        @Override
        protected void update() {
            Vec3 at = e.position(), v = e.velocity(), from = last;
            if (v.lengthSqr() > 1.0E-4) way = v.normalize();
            last = at;
            if (from.distanceToSqr(at) < 0.04) return;
            float w = e.fxScale(), root = n == 0 ? 0.22F : 1;
            int seed = e.seed() + 57 * n++;
            // 継ぎ目を共有する、荒く折れた太い稲妻。3tickは太く居座り、そこから千切れて落ちる
            Vec3 a = joint, b = at.add(RaiBolt.across(way, 0).scale(RaiBolt.swing(seed) * 0.22)).add(RaiBolt.across(way, 1).scale(RaiBolt.swing(seed + 1) * 0.22));
            joint = b;
            Vec3[] trunk = RaiBolt.kink(a, b, Math.max(3, (int) (a.distanceTo(b) * 1.1)), 0.34, seed), vein = RaiBolt.kink(a, b, Math.max(4, (int) (a.distanceTo(b) * 1.8)), 0.55, seed + 5);
            FxStyle body = RaiBolt.paint(RURI).heat(1.35F).warp(0.6F), thin = RaiBolt.paint(KIN), core = RaiBolt.light(RURI);
            c.draw(12, (d, t, age) -> {
                float hold = age < 3 ? 1 - age * 0.10F : 0.7F * (1 - CoreCurve.smooth((age - 3) / 9)), er = age < 3 ? 0 : 0.25F + 0.75F * (age - 3) / 9F;
                Vec3 fall = new Vec3(0, age < 3 ? 0 : -0.012 * (age - 3) * (age - 3), 0);
                Vec3[] q = moved(trunk, fall), r = moved(vein, fall);
                RaiBolt.line(d, body.erode(er), q, 0.36F * w * hold * root, 0.36F * w * hold, 0, 1);
                RaiBolt.line(d, thin.erode(er), r, 0.075F * w * hold * root, 0.075F * w * hold, 0, 1);
                if (age < 3) {
                    RaiBolt.line(d, core, q, 0.10F * w * root, 0.10F * w, 0, 1);
                    RaiBolt.forks(d, thin, q, 2, 1.1, 0.12, 0.06F * w, seed + (int) age * 3);
                    d.light(a.lerp(b, 0.5), 7, 0x4E9BFF, 1.6F);
                }
            });
            c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(1).at(a).line(b, 0.2F).outward().dir(way, 60).speed(0.05F, 0.22F).gravity(0.015F).drag(0.92F).life(8, 17).size(0.02F, 0.045F).sizeCurve(Curve.SHRINK).streak(1.4F).burst(7);
            if (n % 2 == 0) {
                FxStyle ring = FxStyle.ring(0.86F, 0.08F).ramp(KIN).heat(1.1F).bloom(0.6F).soft(0);
                Vec3 face = way;
                c.draw(6, (d, t, age) -> d.at(b).face(face).quad(ring.a(0.86F, 0.10F * (1 - t)).alpha(1 - t), w * (0.4F + 0.9F * CoreCurve.out(t)), w * (0.4F + 0.9F * CoreCurve.out(t))));
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            s.draw(d, e.at(partial).add(way.scale(0.5)), way, (age + partial) * 40, LEN * (0.55F + 0.45F * e.fxScale()), e.fxScale(), e.fxParam() > 0.98F ? 1 : 0, (int) (age + partial));
            d.light(e.at(partial), 9, 0x4E9BFF, 2.4F);
        }
    }

    private static Vec3[] moved(Vec3[] p, Vec3 by) {
        Vec3[] q = new Vec3[p.length];
        for (int i = 0; i < p.length; i++) q[i] = p[i].add(by.scale(0.4 + 1.2 * RaiBolt.hash(i * 5 + 3)));
        return q;
    }

    /** 体を貫いた瞬間。pos=貫いた点 dir=進む向き target=相手 */
    private static void pierce(FxContext c) {
        Entity t = c.targetEntity();
        Vec3 f = c.dir, a = RaiBolt.across(f, 0), b = RaiBolt.across(f, 1);
        FxStyle ray = RaiBolt.paint(KIN).heat(1.7F), back = RaiBolt.paint(RURI).heat(1.5F);
        int seed = c.raw.seed();
        // 背中側へ抜ける円錐の稲妻
        c.draw(8, (d, u, age) -> {
            float g = CoreCurve.out(age / 2.5F), gone = CoreCurve.smooth((u - 0.35F) / 0.65F);
            for (int i = 0; i < 9; i++) {
                float an = i * 0.698F + RaiBolt.hash(seed + i);
                Vec3 q = f.scale(1.0 + 0.7 * RaiBolt.hash(seed + i * 3)).add(a.scale(Mth.cos(an) * 0.75)).add(b.scale(Mth.sin(an) * 0.75)).scale(1.35 * c.scale * g);
                RaiBolt.line(d, i % 3 == 0 ? ray : back, RaiBolt.kink(c.pos, c.pos.add(q), 5, 0.16, seed + i * 7), 0.10F * (1 - u), 0.012F, 0.9F * gone, 1);
            }
            d.light(c.pos, 8, 0x6EB4FF, 2.4F * (1 - u));
        });
        c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(1).at(c.pos).dir(f, 38).speed(0.25F, 0.8F).gravity(0.03F).drag(0.93F).bounce(0.4F).life(9, 20).size(0.025F, 0.055F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(24);
        if (t != null) c.ghost(t, FxContext.ghostStyle(RURI, 0.4F).heat(1.4F).fresnel(0.8F, 0.35F), 7);
    }

    // ------------------------------------------------------------ 地を走る雷の樹

    /** 地面に広がる雷の根の1節。from/to は中心からの道のり */
    private record Root(Vec3 a, Vec3 b, float from, float to, float w, boolean tip) {}

    /** 中心から枝分かれしながら広がる雷の樹を地形に沿って作る */
    private static List<Root> tree(FxGround g, Vec3 at, float r, int seed) {
        List<Root> out = new ArrayList<>();
        int arms = 7;
        for (int i = 0; i < arms; i++) grow(g, out, at, i * Mth.TWO_PI / arms + RaiBolt.swing(seed + i) * 0.3F, 0, r * (0.75F + 0.35F * RaiBolt.hash(seed + i * 3)), 0.17F, seed + i * 1009, 0);
        return out;
    }

    private static void grow(FxGround g, List<Root> out, Vec3 p, float angle, float from, float end, float w, int seed, int depth) {
        float at = from, turn = angle;
        for (int i = 0; i < 16 && at < end; i++) {
            float step = 0.42F + 0.30F * RaiBolt.hash(seed + i * 5), dir = turn + (i % 2 == 0 ? 1 : -1) * (0.25F + 0.45F * RaiBolt.hash(seed + i * 7));
            double x = p.x + Mth.cos(dir) * step, z = p.z + Mth.sin(dir) * step, y = g.height(x, z);
            if (Double.isNaN(y) || Math.abs(y - p.y) > 1.6) return;
            Vec3 q = new Vec3(x, y + 0.05, z);
            float w0 = w * (1 - 0.75F * at / end);
            out.add(new Root(p, q, at, at + step, w0, at + step >= end));
            at += step;
            p = q;
            if (depth < 2 && i > 0 && RaiBolt.hash(seed + i * 11) > (depth == 0 ? 0.30F : 0.55F)) {
                float side = RaiBolt.hash(seed + i * 13) > 0.5F ? 1 : -1;
                grow(g, out, p, turn + side * (0.55F + 0.45F * RaiBolt.hash(seed + i * 17)), at, Math.min(end * 1.05F, at + (end - at) * 0.8F), w0 * 0.62F, seed * 3 + i * 211, depth + 1);
            }
            turn += RaiBolt.swing(seed + i * 19) * 0.22F;
        }
    }

    /** 雷の樹が走り、焦げ跡を焼き付ける。scars=焦げ跡を残すか */
    private static void roots(FxContext c, Vec3 at, float r, int seed, boolean scars) {
        FxGround g = c.ground(r + 2);
        double y = g.height(at.x, at.z);
        if (Double.isNaN(y) || Math.abs(y - at.y) > 2.5) return;
        Vec3 o = new Vec3(at.x, y + 0.05, at.z);
        List<Root> tree = tree(g, o, r, seed);
        FxStyle bolt = RaiBolt.paint(RURI).heat(1.5F).bias(0.14F), gold = RaiBolt.paint(KIN).heat(1.6F).bias(0.17F);
        FxStyle char_ = FxStyle.strip().ramp(FxRamp.INK).glow(0).bloom(0).lit(1).soft(0).bias(0.05F), ember = RaiBolt.paint(KIN).heat(0.75F).glow(0.4F).bias(0.08F);
        if (scars) c.draw(110, (d, t, age) -> {
            float reach = age * r / 2.6F, fade = CoreCurve.smooth((t - 0.6F) / 0.4F), hot = 1 - CoreCurve.smooth((age - 8) / 34);
            for (Root q : tree) {
                if (q.from > reach) continue;
                Vec3 b = q.a.lerp(q.b, Math.min(1, (reach - q.from) / (q.to - q.from)));
                d.beam(char_.alpha(0.85F * (1 - fade)), q.a, b, q.w * 0.95F);
                if (hot > 0.02F && q.w > 0.05F) d.beam(ember.alpha(hot).heat(0.35F + 0.6F * hot), q.a, b, q.w * 0.38F);
            }
        });
        c.draw(20, (d, t, age) -> {
            float reach = age * r / 2.6F, tail = Math.max(0, (age - 9) * r / 10F);
            int beat = (int) (age / 2);
            for (int i = 0; i < tree.size(); i++) {
                Root q = tree.get(i);
                if (q.from > reach || q.to < tail || age > 6 && RaiBolt.hash(i * 7 + beat * 131) < 0.28F) continue;
                Vec3 b = q.a.lerp(q.b, Math.min(1, (reach - q.from) / (q.to - q.from)));
                float w = q.w * (age < 5 ? 1.35F : 0.9F + 0.5F * RaiBolt.hash(i + beat * 17));
                Vec3 up = new Vec3(0, 0.05 + 0.05 * RaiBolt.hash(i * 3 + beat), 0);
                RaiBolt.line(d, q.w > 0.10F && age < 7 ? gold : bolt, RaiBolt.kink(q.a.add(up), b.add(up), 3, 0.07, seed + i * 5 + beat), w, w * 0.8F, 0, 1);
                // 枝先と節から立ち上がる短い稲妻
                if ((q.tip || i % 5 == 0) && RaiBolt.hash(i * 11 + beat * 7) > 0.35F) {
                    Vec3 top = b.add(RaiBolt.swing(i + beat) * 0.3, 0.45 + 0.9 * RaiBolt.hash(i * 13 + beat), RaiBolt.swing(i * 3 + beat) * 0.3);
                    RaiBolt.line(d, bolt, RaiBolt.kink(b, top, 5, 0.12, i * 17 + beat), 0.07F * (1 - t * 0.6F), 0.006F, 0, 1);
                }
            }
            d.light(o.add(0, 1, 0), r * 2.4F, 0x4E8BFF, 2.0F * (1 - t) * (0.75F + 0.25F * RaiBolt.hash(beat)));
        });
        // 中心から枝先へ跳ねる弧
        c.draw(9, (d, t, age) -> {
            int beat = (int) (age / 1.5F);
            for (int i = 0; i < 6; i++) {
                Root q = tree.get((int) (RaiBolt.hash(seed + i * 41 + beat * 3) * tree.size()));
                if (q.from < r * 0.35F) continue;
                Vec3 up = o.add(0, 0.5, 0), top = o.lerp(q.b, 0.5).add(0, 0.9 + 0.9 * RaiBolt.hash(i + beat), 0);
                RaiBolt.line(d, bolt, RaiBolt.kink(up, top, 5, 0.22, i + beat * 5), 0.10F * (1 - t), 0.07F * (1 - t), 0, 1);
                RaiBolt.line(d, bolt, RaiBolt.kink(top, q.b, 5, 0.22, i * 3 + beat * 5), 0.07F * (1 - t), 0.02F, 0, 1);
            }
        });
    }

    /** 着弾。pos=地点 dir=面の法線 scale=放電の半径 params=[突き立ったか] */
    private static void land(FxContext c) {
        float r = c.scale;
        Vec3 n = c.dir, at = c.pos.add(n.scale(0.1));
        int seed = c.raw.seed();
        roots(c, c.pos, r, seed, true);
        FxStyle star = FxStyle.flare().ramp(KIN).heat(1.5F).bloom(1.2F).soft(0).bias(0.5F), ring = FxStyle.ring(0.8F, 0.14F).ramp(RURI).heat(1.2F).bloom(0.8F).soft(0.2F);
        c.draw(6, (d, t, age) -> {
            d.billboard(star, at.add(0, 0.4, 0), r * 0.85F * (1 - t), 0);
            d.billboard(star, at.add(0, 0.4, 0), r * 0.55F * (1 - t), 45);
        });
        c.draw(9, (d, t, age) -> d.at(at).face(n).quad(ring.a(0.8F, 0.18F * (1 - t)).alpha(1 - t), r * (0.3F + 0.9F * CoreCurve.out(t)), r * (0.3F + 0.9F * CoreCurve.out(t))));
        // 土くれ・土煙
        FxRamp dust = c.dustRamp(at);
        FxGround g = c.ground(r + 2);
        FxStyle wave = FxStyle.tile("smoke", "noise").uvA(9, 1).uvB(6, 1).scrollA(0, -0.02F).ramp(dust).matte().edge(0, 0.48F).edgeSoft(0.2F).soft(0.5F);
        c.draw(16, (d, t, age) -> {
            float k = 0.5F + r * 1.05F * CoreCurve.out(t);
            d.groundRing(wave.erode(t * t).alpha(0.9F), c.pos, k * 0.68F, k, 0.75F * (1 - t) + 0.08F, g);
        });
        c.emit("smoke_billow").ramp(dust).matte().lit(0.9F).soft(1).at(at.add(0, 0.2, 0)).ring(r * 0.35F, 0.5F).dir(n.add(0, 0.2, 0), 75).speed(0.08F, 0.22F).drag(0.87F).life(18, 32).size(0.28F * r / 2, 0.52F * r / 2).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.3F))
            .alpha(0.65F, Curve.HOLD_FADE).rotation(-50, 50).burst(8);
        c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(1.1F).at(at).sphere(0.3F).dir(n.add(0, 0.5, 0), 70).speed(0.3F, 0.9F).gravity(0.035F).drag(0.96F).bounce(0.4F).life(12, 28).size(0.03F, 0.065F).sizeCurve(Curve.SHRINK).streak(1.3F).core().burst(34);
        c.debris(at.add(n.scale(0.3)), n, 0.8F, 0.42F, Math.round(5 * r), 0.22F);
        c.draw(6, (d, t, age) -> d.warpRing(at.add(0, 0.5, 0), r * 1.6F, 0.15F + 0.8F * t, 0.2F, 0.6F * (1 - t)));
        FxScreen.shake(0.5F, 10, at, 22);
        if (FxScreen.near(at, 16) > 0.3F) FxScreen.flash(0xCDE4FF, 0.16F, 4);
    }

    // ------------------------------------------------------------ 突き立って残る槍

    private static final class Stuck extends BodyFx<JutsuAnchor> {
        private final Spear s = new Spear();

        Stuck(JutsuAnchor e) {
            super(e);
        }

        @Override
        protected void update() {
            if (age % 5 != 2 || e.ending()) return;
            // 足もとへ漏れる小さな放電
            Vec3 o = e.position().add(0, 0.12, 0), q = new Vec3(RaiBolt.swing(age * 7 + e.seed()), 0, RaiBolt.swing(age * 11 + e.seed())).normalize().scale(0.9 + RaiBolt.hash(age) * 0.9);
            FxStyle crawl = RaiBolt.paint(RURI).bias(0.12F);
            int seed = age * 31;
            c.draw(5, (d, t, a) -> RaiBolt.line(d, crawl, RaiBolt.kink(o, o.add(q), 6, 0.16, seed + (int) a), 0.06F * (1 - t), 0.008F, 0.6F * t, 1));
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, k = e.fxScale(), near = Mth.clamp(a / Math.max(1, e.fxParam()), 0, 1);
            Vec3 out = Vec3.directionFromRotation(e.getXRot(), e.getYRot());
            // 突き立った勢いで撓み、砕ける前にもう一度震えだす
            float shiver = 0.16F * (float) Math.exp(-a * 0.16F) * Mth.sin(a * 3.1F) + 0.05F * CoreCurve.smooth((near - 0.65F) / 0.35F) * Mth.sin(a * 7);
            Vec3 axis = out.scale(-1).add(RaiBolt.across(out, 0).scale(shiver)).normalize(), tip = e.at(partial).add(axis.scale(0.42));
            float swell = 1 + 0.35F * CoreCurve.smooth((near - 0.7F) / 0.3F);
            s.erode(CoreCurve.smooth(e.fade(partial))).draw(d, tip, axis, 90, LEN * (0.55F + 0.45F * k), k * swell, 1, (int) (a / 2));
            d.light(e.at(partial).add(out), 7, 0x4E9BFF, (1 + swell) * (1 - e.fade(partial)) * (0.8F + 0.2F * Mth.sin(a * 3)));
        }
    }

    /** 残った槍が砕け、もう一度だけ雷が走る。pos=根元 dir=槍の軸（石突の側） scale=半径 */
    private static void shatter(FxContext c) {
        float r = c.scale;
        int seed = c.raw.seed();
        roots(c, c.pos, r, seed, false);
        FxStyle bolt = RaiBolt.paint(RURI).heat(1.5F), gold = RaiBolt.paint(KIN).heat(1.6F);
        c.draw(10, (d, t, age) -> {
            float g = CoreCurve.out(age / 3), gone = CoreCurve.smooth((t - 0.3F) / 0.7F);
            for (int i = 0; i < 13; i++) {
                Vec3 o = c.pos.add(c.dir.scale(0.2 + i * 0.16)), q = RaiBolt.across(c.dir, 0).scale(RaiBolt.swing(seed + i)).add(RaiBolt.across(c.dir, 1).scale(RaiBolt.swing(seed + i * 3))).normalize().add(c.dir.scale(0.5 * RaiBolt.swing(seed + i * 5)));
                RaiBolt.line(d, i % 4 == 0 ? gold : bolt, RaiBolt.kink(o, o.add(q.scale((0.9 + RaiBolt.hash(seed + i * 9)) * g)), 5, 0.17, seed + i * 11 + (int) (age / 2)), 0.085F * (1 - t), 0.01F, 0.9F * gone, 1);
            }
            d.light(c.pos.add(c.dir), 9, 0x6EB4FF, 2.6F * (1 - t));
        });
        c.emit(FxStyle.spark()).ramp(KIN).glow(1).bloom(1).at(c.pos).line(c.pos.add(c.dir.scale(2)), 0.15F).outward().speed(0.12F, 0.45F).gravity(0.03F).drag(0.95F).bounce(0.4F).life(10, 24).size(0.025F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(26);
        FxScreen.shake(0.22F, 6, c.pos, 14);
    }
}
