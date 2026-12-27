package dev.kiso.ninkai.client.jutsu.raiton;

import static dev.kiso.ninkai.jutsu.pack.raiton.IkazuchiTorii.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Bakuen;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 雷鳥居・千里矢。
 * 題: 参道。稲妻で描いた七つの鳥居が、奥へ行くほど大きく的まで続く。暮れの空に、白い鳥居と一本の線。
 * 流れ: 鳥居が順に立つ(6〜19) → 引きしぼる → 投げる(27) → くぐるたびに速く、細く、白くなる → 見えなくなる(37) → 音のない間。的の胸に光の点 → 来た順に爆ぜる(44〜) → 音が追いつく(53)。
 * 見せ場の1枚: 三人称は、七つの鳥居の一番奥に立つ的と、それを貫く細い線。一人称は、入れ子になった鳥居の真ん中へ吸い込まれる苦無。
 */
final class IkazuchiToriiFx {
    private static final FxRamp INA = TengenFx.INA;
    private static final FxRamp KUMO = FxRamp.stops(0F, 0x120E2C, 0.25F, 0x2C2458, 0.5F, 0x5C4A8E, 0.75F, 0xC08CA0, 1F, 0xFFE2C4);
    private static final FxRamp SUMI = FxRamp.stops(0F, 0x07060E, 0.5F, 0x15121E, 0.75F, 0x3A2C5E, 1F, 0x9FB8FF);
    /** 暮れ: 紫紺の天頂から、低い空の桃色へ */
    private static final SkyTone KURE = SkyTone.of(0x0B0A2C, 0x35286E, 0xD88A94).stars(0.5F).cloud(0.45F, 0x2A2052, 0xFFC9A8).glow(0xFFB890, 0.45F).land(0xC8B8F0, 0.42F, 0.24F).dim(0.36F);
    private static final Kage KAGE = Kage.of(0xEAF3FF, 0x10123A, 0x3C5CE0, 1).then(0x10123A, 0xEAF3FF, 0x9FC4FF, 1);
    private static final int BLUE = 0xA8CCFF;
    /** 模型の高さ(px) */
    private static final double TAKE = 72;

    private IkazuchiToriiFx() {}

    static void register() {
        FxRegistry.register("raiton/ikazuchi_torii/michi", c -> new Sandou(c).hajime());
    }

    private static float clamp(float v) {
        return CoreCurve.clamp(v);
    }

    /** 参道 */
    private static final class Sandou {
        final FxContext c;
        final Vec3 from, way, at, muki, side;
        final double len;
        final LivingEntity who;
        final int seed;
        /** 鳥居の根元の真ん中 / 苦無がくぐる点 / 模型 16px の大きさ */
        final Vec3[] ne = new Vec3[KAZU], ana = new Vec3[KAZU];
        final float[] size = new float[KAZU];
        final FxGround ground;
        boolean yaburu;
        /** 始まってからの tick。カメラが苦無の今の場所を求めるのに使う */
        int koku;

        Sandou(FxContext c) {
            this.c = c;
            from = c.pos;
            at = c.target;
            len = Math.max(1, at.distanceTo(from));
            way = at.subtract(from).normalize();
            who = c.entity() instanceof LivingEntity e ? e : null;
            seed = c.raw.seed() & 0xFFFF;
            ground = FxGround.around(c.level, from.lerp(at, 0.5), (float) Math.min(30, len * 0.5 + 6));
            Vec3 flat = way.multiply(1, 0, 1);
            boolean kyuu = Math.abs(way.y) > 0.55;
            muki = kyuu ? way : flat.normalize();
            side = flat.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : new Vec3(-flat.z, 0, flat.x).normalize();
            for (int i = 0; i < KAZU; i++) {
                double h = takasa(i, len);
                Vec3 p = ana[i] = from.add(way.scale(michi(i, len)));
                double g = ground.height(p.x, p.z);
                size[i] = (float) (h * 16 / TAKE);
                // 地面が近ければ地に立ち、宙なら矢の道に合わせて浮かぶ
                ne[i] = !kyuu && p.y - g > -1.5 && p.y - g < h * 0.62 ? new Vec3(p.x, g, p.z) : p.add(0, -h * 0.34, 0);
            }
        }

        /** 苦無の道のり。手を離れてからの tick で */
        double susumi(float t) {
            float a = NAGE;
            double p = 0;
            for (int i = 0; i < KAZU; i++) {
                float b = kuguru(i);
                double q = michi(i, len);
                if (t < b) return Mth.lerp((t - a) / (b - a), p, q);
                a = b;
                p = q;
            }
            return len + (t - a) * 30;
        }

        Vec3 yajiri(float t) {
            return from.add(way.scale(Math.min(susumi(t), len)));
        }

        void hajime() {
            Sky sky = Stage.sky(from.lerp(at, 0.5), 110, KURE, 5, OITSUKU + 6, 26).glowAt(at.add(way.scale(60)).add(0, 6, 0));
            c.every(NAGE, i -> {
                if (!yaburu && who != null && !who.isAlive()) {
                    yaburu = true;
                    sky.end();
                }
            });
            c.every(ATARU + 6, i -> koku = i);
            nerai();
            kunai();
            for (int i = 0; i < KAZU; i++) torii(i);
            sen();
            c.after(OITSUKU, () -> {
                if (!yaburu) oitsuku();
            });
            if (c.mine()) {
                c.after(ATARU, () -> {
                    if (yaburu) return;
                    Stage.hush(5);
                    Sakuga.hold(4, 0.03F);
                });
                c.after(OITSUKU, () -> {
                    if (!yaburu) Stage.kage(KAGE, () -> at);
                });
                if (who != null) cuts();
            }
        }

        // ------------------------------------------------------------ 狙い

        /** 指した左手から的の胸へ、張りつめた細い雷。引きしぼるほど真っ直ぐになる */
        private void nerai() {
            FxAnchor yubi = c.bone("hand_l");
            FxPose p = new FxPose();
            FxStyle ito = RaiBolt.light(INA), halo = FxStyle.glow().ramp(INA).heat(0.9F).bloom(0.8F).soft(0), hoshi = FxStyle.flare().ramp(INA).heat(1.2F).glow(1).bloom(1).soft(0);
            c.draw(NAGE, (d, t, age) -> {
                if (yaburu || !yubi.resolve(d.partial(), p)) return;
                float go = CoreCurve.out(clamp((age - 2) / 3)), haru = clamp((age - 4) / 13);
                Vec3 a = RaiBolt.world(p);
                Vec3[] q = RaiBolt.kink(a, at, 22, 0.26 * (1 - 0.8 * haru), seed + (int) (age / 2) * 31);
                RaiBolt.line(d, ito.alpha(0.75F), q, 0.018F, 0.05F, 0, go);
                if (go >= 1) {
                    d.billboard(halo.alpha(0.55F), at, 0.55F + 0.1F * Mth.sin(age * 1.9F), 0);
                    d.billboard(hoshi.alpha(0.9F), at, 0.30F, age * 9);
                }
            });
        }

        // ------------------------------------------------------------ 苦無

        private void kunai() {
            FxModel ya = new FxModel("item/kunai");
            FxStyle tetsu = ya.plain().lit(0.45F).glow(0).bloom(0.05F).soft(0), shiro = ya.skin(INA).glow(0.9F).heat(1.4F).bloom(1).soft(0);
            FxStyle halo = FxStyle.glow().ramp(INA).heat(0.9F).bloom(0.8F).soft(0), nuri = RaiBolt.paint(INA), shin = RaiBolt.light(INA);
            FxAnchor te = c.bone("hand_r");
            FxPose p = new FxPose();
            // 手の中。逆手に抜いて、耳の後ろで光を帯びる
            c.draw(NAGE, (d, t, age) -> {
                if (yaburu || age < 2 || !te.resolve(d.partial(), p)) return;
                boolean fp = p.view;
                float hi = clamp((age - 10) / 14);
                FxDraw o = d.anchor(p);
                ya.draw(o.move(0, 0, fp ? 0.06 : 0.10), fp ? 0.52F : 0.80F, tetsu.front(), shiro.alpha(0.55F * hi));
                if (hi > 0) o.billboard(halo.alpha(0.6F * hi), (fp ? 0.20F : 0.55F) * (0.8F + 0.3F * RaiBolt.hash(seed + (int) (age / 2))), 0);
            });
            c.draw(NAGE, ATARU - NAGE + 1, (d, t, age) -> {
                if (yaburu) return;
                float now = age + NAGE, k = 0;
                for (int i = 0; i < KAZU; i++) if (now > kuguru(i)) k = (i + 1F) / KAZU;
                Vec3 q = yajiri(now), ato = from.add(way.scale(Math.max(0, Math.min(susumi(now), len) - 1.5 - 8 * k)));
                if (k < 0.99F) {
                    d.at(q).face(way).rotZ(now * 50).scale(1 - 0.72F * k, 1 - 0.72F * k, 1 + 1.6F * k);
                    ya.draw(d, 1.15F, tetsu.alpha(1), shiro.alpha(0.25F + 0.75F * k));
                }
                d.beam(nuri.alpha(0.9F), ato, q, 0.16F - 0.08F * k);
                d.beam(shin, ato, q, 0.07F);
                d.billboard(halo.alpha(0.6F), q, 0.30F + 0.22F * k, 0);
                d.light(q, 8, BLUE, 1.3F);
            });
        }

        // ------------------------------------------------------------ 鳥居

        private void torii(int i) {
            int t0 = tatsu(i), n = seed + i * 1009;
            float kg = kuguru(i), hj = hajikeru(i), s = size[i];
            double h = takasa(i, len);
            Vec3 b = ne[i], ue = b.add(0, h, 0);
            FxModel m = new FxModel("jutsu/ikazuchi_torii").wind(0.5F).play("ikazuchi_torii/tatsu");
            FxStyle hada = m.plain().lit(0).glow(0.10F).bloom(0.42F).soft(0), fuchi = m.skin(INA).heat(0.42F).glow(0).bloom(0).soft(0).fresnel(1, 0.62F);
            FxStyle nuri = RaiBolt.paint(INA), shin = RaiBolt.light(INA), halo = FxStyle.glow().ramp(INA).heat(0.85F).bloom(0.7F).soft(0.4F);
            // 柱の根へ落ちる二本
            c.draw(t0, 7, (d, t, age) -> {
                if (yaburu) return;
                for (int k = -1; k <= 1; k += 2) {
                    float u = age - (k > 0 ? 0 : 1.1F);
                    if (u < 0 || u > 5) continue;
                    Vec3 ashi = b.add(side.scale(k * 24 * s / 16));
                    Vec3[] z = RaiBolt.kink(ashi.add(side.scale(k * h * 0.3)).add(0, h * 2.1, 0), ashi, 8, h * 0.13, n + k);
                    float w = (0.10F + 0.030F * (float) h) * (1 - u / 5);
                    RaiBolt.line(d, nuri, z, w * 1.6F, w * 2.4F, 0, clamp(u / 0.8F));
                    RaiBolt.line(d, shin, z, w * 0.6F, w, 0, clamp(u / 0.8F));
                    if (u > 0.6F) RaiBolt.forks(d, shin, z, 3, h * 0.35, h * 0.05, w * 0.6F, n + 5 * k);
                    d.billboard(halo.alpha(1 - u / 5), ashi, (float) h * 0.32F, 0);
                }
                d.light(b.add(0, 1, 0), 6 + (float) h, BLUE, 1.8F * (1 - t));
            });
            c.after(t0, () -> {
                if (yaburu) return;
                for (int k = -1; k <= 1; k += 2) {
                    Vec3 ashi = b.add(side.scale(k * 24 * s / 16));
                    c.emit("dust_kick").ramp(c.dustRamp(ashi)).matte().at(ashi).ring(0.3F, 0.1F).outward().speed(0.05F, 0.14F).drag(0.88F).life(9, 16).size(0.35F + 0.07F * (float) h, 0.6F + 0.09F * (float) h).burst(5);
                    c.emit("bolt_spark").ramp(INA).glow(1).bloom(0.8F).at(ashi.add(0, 0.2, 0)).upward(60).speed(0.10F, 0.34F).gravity(0.02F).drag(0.92F).life(6, 13).size(0.14F, 0.30F).burst(7);
                }
            });
            c.decal(FxStyle.sprite("rock_crack_2").ramp(SUMI).glow(0).lit(1), b, (float) h * 0.40F, n % 360, 500);
            // 立っている間
            c.draw(t0, Math.round(kg) - t0 + 1, (d, t, age) -> {
                if (yaburu || age + t0 > kg) return;
                tateru(d, m, b, s, hada.erode(0).alpha(1), fuchi);
                hau(d, shin, b, s, n + (int) (age / 3) * 13, 3);
                if (age > 4 && i % 2 == 0) d.light(b.add(0, h * 0.5, 0), 5 + (float) h * 0.8F, BLUE, 0.6F);
            });
            // くぐられた
            FxModel m2 = new FxModel("jutsu/ikazuchi_torii").wind(2).play("ikazuchi_torii/nukeru");
            FxStyle hada2 = m2.plain().lit(0).glow(0.16F).bloom(0.55F).soft(0), fuchi2 = m2.skin(INA).heat(0.42F).glow(0).bloom(0).soft(0).fresnel(1, 0.62F);
            int k0 = (int) Math.ceil(kg);
            c.draw(k0, Math.round(hj) - k0, (d, t, age) -> {
                if (yaburu) return;
                tateru(d, m2, b, s, hada2, fuchi2);
                hau(d, shin, b, s, n + 7 + (int) (age / 2) * 17, 4);
            });
            wa(i, k0);
            c.after(Math.round(hj), () -> {
                if (!yaburu) hajike(i);
            });
        }

        private void tateru(FxDraw d, FxModel m, Vec3 b, float s, FxStyle hada, FxStyle fuchi) {
            m.draw(d.at(b).face(muki), s, hada, fuchi);
        }

        /** 柱と笠木を這う細い雷 */
        private void hau(FxDraw d, FxStyle shin, Vec3 b, float s, int n, int kazu) {
            double k = s / 16;
            for (int j = 0; j < kazu; j++) {
                int q = n + j * 71;
                double sg = RaiBolt.hash(q) < 0.5 ? -1 : 1;
                Vec3 a, e;
                if (j % 3 == 2) {
                    a = b.add(side.scale(sg * 34 * k)).add(0, 66 * k, 0);
                    e = b.add(side.scale(-sg * 30 * k * RaiBolt.hash(q + 1))).add(0, (62 + 6 * RaiBolt.hash(q + 2)) * k, 0);
                } else {
                    double y0 = 6 + 34 * RaiBolt.hash(q + 3);
                    a = b.add(side.scale(sg * (24 - y0 * 0.06) * k)).add(0, y0 * k, 0);
                    e = b.add(side.scale(sg * (22 + 6 * RaiBolt.swing(q + 4)) * k)).add(0, (y0 + 16) * k, 0);
                }
                RaiBolt.line(d, shin.alpha(0.9F), RaiBolt.kink(a, e, 6, 2.6 * k, q), 0.7F * (float) k, 0.25F * (float) k, 0, 1);
            }
        }

        /** 鋸の歯の輪。苦無の道に直角に、鳥居の口いっぱいまで開く */
        private void wa(int i, int k0) {
            double h = takasa(i, len);
            Vec3 p = ana[i];
            FxStyle ha = FxStyle.sprite("senri_wa").ramp(INA).glow(0.18F).heat(1.0F).bloom(0.5F).soft(0), halo = FxStyle.glow().ramp(INA).heat(0.9F).bloom(0.8F).soft(0);
            int life = 9;
            c.draw(k0, life, (d, t, age) -> {
                if (yaburu) return;
                float r = 0.5F + (float) h * 0.34F * CoreCurve.out(t);
                d.at(p.add(way.scale(0.4 + 1.5 * t))).face(way).rotZ(i * 53 + age * 2).quad(ha.frame(Math.min(3, t * 4)).erode(CoreCurve.smooth((t - 0.35F) / 0.65F)), r, r);
                d.at(p.add(way.scale(0.2 - 0.7 * t))).face(way).rotZ(i * 91 + 40).quad(ha.frame(Math.min(3, 1 + t * 3)).erode(CoreCurve.smooth((t - 0.2F) / 0.6F)), r * 0.6F, r * 0.6F);
                if (age < 4) d.billboard(halo.alpha(0.5F * (1 - age / 4)), p, 0.4F + (float) h * 0.06F, 0);
                d.warpRing(p, r * 1.4F, 0.65F, 0.2F, 0.35F * (1 - t));
            });
            c.after(k0, () -> {
                if (!yaburu) c.emit("bolt_spark").ramp(INA).glow(1).bloom(0.8F).at(p).dir(way, 38).speed(0.3F, 0.8F).drag(0.86F).life(5, 11).size(0.12F, 0.28F).streak(1.2F).burst(9);
            });
        }

        // ------------------------------------------------------------ 線

        /** 苦無の通った道。髪一筋の白い線が、的を抜けて地平まで残る。鳥居が爆ぜるたび、そこまでが太る */
        private void sen() {
            FxStyle shin = RaiBolt.light(INA), nuri = RaiBolt.paint(INA), halo = FxStyle.glow().ramp(INA).bloom(1).soft(0), hoshi = FxStyle.flare().ramp(INA).heat(1.3F).glow(1).bloom(1).soft(0);
            c.draw(ATARU, OITSUKU - ATARU + 5, (d, t, age) -> {
                if (yaburu) return;
                float now = age + ATARU, kieru = 1 - clamp((now - OITSUKU) / 5);
                Vec3 e = at.add(way.scale(70));
                float w = 0.030F + 0.012F * Mth.sin(age * 2.3F);
                d.beam(shin.alpha(kieru), from.add(way.scale(1.2)), at, w);
                d.beam(shin.alpha(0.8F * kieru), at, e, w * 0.8F);
                for (int i = 0; i < KAZU - 1; i++) {
                    float u = now - hajikeru(i);
                    if (u < 0) break;
                    Vec3 a = ana[i], b = a.lerp(ana[i + 1], clamp(u / 1.25F));
                    float ww = (0.30F + 0.10F * i) * (1 - clamp(u / 9)) * kieru;
                    d.beam(nuri.alpha(kieru), a, b, ww * 2.2F);
                    d.beam(shin.alpha(kieru), a, b, ww);
                }
                if (now < OITSUKU) {
                    float mi = 0.75F + 0.25F * Mth.sin(age * 1.4F);
                    d.billboard(halo.heat(1).alpha(0.8F * mi), at, 0.9F, 0);
                    d.billboard(hoshi, at, 0.55F * mi, 0);
                    d.billboard(hoshi, at, 0.34F * mi, 45);
                    d.light(at, 7, BLUE, 1.8F * mi);
                }
            });
        }

        // ------------------------------------------------------------ 爆ぜる

        private void hajike(int i) {
            double h = takasa(i, len);
            Vec3 p = ana[i], b = ne[i];
            float s = size[i];
            int n = seed + i * 4001;
            FxModel m = new FxModel("jutsu/ikazuchi_torii").wind(2).play("ikazuchi_torii/hajikeru");
            FxStyle hada = m.plain().lit(0).glow(0.22F).bloom(0.7F).soft(0), fuchi = m.skin(INA).heat(0.42F).glow(0).bloom(0).soft(0).fresnel(1, 0.62F);
            c.draw(16, (d, t, age) -> {
                float er = CoreCurve.smooth((age - 3) / 12);
                m.draw(d.at(b).face(muki), s, hada.erode(er), fuchi.erode(er));
            });
            FxStyle nuri = RaiBolt.paint(INA), shin = RaiBolt.light(INA), halo = FxStyle.glow().ramp(INA).heat(1.1F).bloom(1).soft(0.3F), ha = FxStyle.sprite("senri_wa").ramp(INA).glow(0.16F).heat(1.0F).bloom(0.5F).soft(0);
            Vec3 mid = b.add(0, h * 0.45, 0);
            c.draw(10, (d, t, age) -> {
                float r = (float) h * (0.30F + 0.62F * CoreCurve.out(t));
                d.at(mid).face(way).rotZ(i * 31).quad(ha.frame(Math.min(3, t * 4)).erode(CoreCurve.smooth((t - 0.3F) / 0.7F)), r, r);
                if (age < 3) d.billboard(halo.alpha(0.6F * (1 - age / 3)), mid, (float) h * 0.45F, 0);
                // 参道の外へ、斜め前に割れる太い雷
                for (int k = 0; k < 7; k++) {
                    float u = clamp(age / 1.6F), q = 1 - clamp((age - 1) / (5 + 3 * RaiBolt.hash(n + k)));
                    if (q <= 0) continue;
                    double a = (k + 0.4 * RaiBolt.swing(n + k * 3)) / 7 * Mth.TWO_PI;
                    Vec3 out = side.scale(Math.cos(a)).add(0, Math.sin(a) * 0.85 + 0.12, 0).add(way.scale(0.35)).normalize();
                    Vec3[] z = RaiBolt.kink(mid.add(out.scale(h * 0.18)), mid.add(out.scale(h * (0.62 + 0.45 * RaiBolt.hash(n + k * 7)))), 6, h * 0.075, n + k * 11);
                    float w = (0.05F + 0.030F * (float) h) * q;
                    RaiBolt.line(d, nuri, z, w * 2, w * 0.5F, 0, u);
                    RaiBolt.line(d, shin, z, w * 0.8F, w * 0.15F, 0, u);
                }
                d.light(mid, 7 + (float) h, BLUE, 2.2F * (1 - t));
            });
            c.emit("bolt_spark").ramp(INA).glow(1).bloom(0.8F).at(mid).sphere((float) h * 0.3F).outward().speed(0.2F, 0.6F).gravity(0.02F).drag(0.92F).life(8, 18).size(0.16F, 0.40F).burst(12);
            c.emit("smoke_poof").ramp(KUMO).glow(0).bloom(0.05F).lit(0.2F).soft(0.8F).at(b.add(0, 0.4, 0)).ring((float) h * 0.35F, 0.4F).outward().speed(0.10F, 0.26F).lift(0.02F).drag(0.90F).life(16, 30).size(0.35F + 0.04F * (float) h, 0.6F + 0.06F * (float) h).erode(Curve.of(0, 0.1F, 0.35F, 0.35F, 1, 1)).rotation(-40, 40).burst(4);
            FxScreen.shake(0.22F + 0.05F * i, 6, mid, 40);
        }

        /** 音が的へ追いつく。矢の先へ、裂けた空気が槍の穂のように抜ける */
        private void oitsuku() {
            int n = seed + 90001;
            FxStyle nuri = RaiBolt.paint(INA), shin = RaiBolt.light(INA), halo = FxStyle.glow().ramp(INA).heat(1.2F).bloom(1).soft(0.5F), ha = FxStyle.sprite("senri_wa").ramp(INA).glow(0.5F).heat(1.3F).bloom(1).soft(0);
            FxStyle ana = FxStyle.tile("flow", "noise").uvA(3, 1.2F).scrollA(0.02F, -0.10F).uvB(4, 1.6F).scrollB(-0.03F, -0.14F).calm(0.25F).ramp(INA).glow(0.35F).bloom(0.8F).edge(0, 0.45F).edgeSoft(0.12F).soft(0.5F);
            Vec3 g = new Vec3(at.x, ground.height(at.x, at.z), at.z);
            c.draw(22, (d, t, age) -> {
                // 穂: 前へ細長く伸びる円錐が二重
                for (int k = 0; k < 2; k++) {
                    float u = CoreCurve.out(clamp((age - k) / 9));
                    d.at(at.subtract(way.scale(1.5))).face(way).cone(ana.heat(1.7F - 0.6F * k - 0.8F * t).erode(CoreCurve.smooth((age - 3 - 2 * k) / 13)), 0.5F, (2.6F + 1.6F * k) * (0.5F + 0.5F * u), (9 + 7 * u) * (1 - 0.3F * k));
                }
                for (int k = 0; k < 16; k++) {
                    float w0 = RaiBolt.hash(n + k * 3), u = clamp((age - w0 * 1.5F) / 1.8F), q = 1 - clamp((age - 2) / (7 + 6 * RaiBolt.hash(n + k)));
                    if (u <= 0 || q <= 0) continue;
                    double a = (k + 0.5 * RaiBolt.swing(n + k * 5)) / 16 * Mth.TWO_PI, spread = 0.25 + 0.75 * w0;
                    Vec3 out = side.scale(Math.cos(a) * spread).add(0, Math.sin(a) * spread * 0.8 + 0.1, 0).add(way.scale(0.95 - 0.5 * spread)).normalize();
                    Vec3[] z = RaiBolt.kink(at.add(out.scale(0.6)), at.add(out.scale(6 + 7 * RaiBolt.hash(n + k * 9))), 8, 0.9, n + k * 13);
                    float w = (0.16F + 0.22F * w0) * q;
                    RaiBolt.line(d, nuri, z, w * 2.1F, w * 0.4F, 0, u);
                    RaiBolt.line(d, shin, z, w * 0.8F, w * 0.12F, 0, u);
                }
                for (int k = 0; k < 3; k++) {
                    float u = clamp((age - k * 2) / 11);
                    if (u > 0 && u < 1) d.at(at.add(way.scale(k * 3.2 + 3 * u))).face(way).rotZ(k * 47).quad(ha.frame(Math.min(3, u * 4)).erode(CoreCurve.smooth((u - 0.4F) / 0.6F)), (2.2F + 4.4F * CoreCurve.out(u)) * (1 - 0.22F * k), (2.2F + 4.4F * CoreCurve.out(u)) * (1 - 0.22F * k));
                }
                if (age < 6) d.billboard(halo.alpha(1 - age / 6), at, 7 * (1 - age / 10), 0);
                d.light(at, 24, BLUE, 5 * (1 - t) * (1 - t));
            });
            // 参道の下の地が、矢羽の形に裂けて光る
            Vec3 mid = from.lerp(at, 0.56);
            Vec3 gm = new Vec3(mid.x, ground.height(mid.x, mid.z), mid.z);
            if (Math.abs(way.y) < 0.55 && mid.y - gm.y < 5) {
                float yaw = (float) Math.toDegrees(Math.atan2(muki.x, muki.z)), L = (float) (len * 0.5 + 1.5);
                FxStyle sake = FxStyle.sprite("senri_sakure").ramp(INA).glow(0.8F).bloom(1), ato = FxStyle.sprite("senri_sakure").ramp(SUMI).heat(0.6F).glow(0).lit(1);
                c.draw(40, (d, t, age) -> d.decal(sake.heat(1.5F - t).erode(CoreCurve.smooth((age - 5) / 32)), gm, RaiBolt.UP, L * 0.36F, L, yaw, 3));
                c.draw(3, 500, (d, t, age) -> d.decal(ato.erode(CoreCurve.smooth((age - 440) / 60)), gm, RaiBolt.UP, L * 0.36F, L, yaw, 3));
            }
            c.debris(at, way.add(0, 0.5, 0), 40, 0.9F, 18, 0.30F);
            // 煙は立ち上らせない。矢の抜けた向きへ、低く千切れて流す
            Bakuen.nagare(c, g.add(way.multiply(1, 0, 1).scale(2)).add(0, 0.6, 0), 2.6F, Bakuen.RAI, 7);
            c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g.add(0, 0.1, 0)).ring(1.2F, 0.4F).dir(way.multiply(1, 0, 1).add(0, 0.12, 0), 70).speed(0.35F, 1.0F).drag(0.84F).life(12, 22).size(0.9F, 1.8F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(16);
            // 千切れた紙垂が、参道いちめんに舞い落ちる
            for (int i = 0; i < KAZU; i++) c.emit("senri_shide").ramp(FxRamp.WHITE).glow(0).lit(0.6F).bloom(0.15F).at(ne[i].add(0, takasa(i, len) * 0.7, 0)).box(size[i] * 1.6F, size[i], 1).dir(way.add(0, 0.3, 0), 60).speed(0.10F, 0.42F).gravity(0.012F).turbulence(0.012F, 0.35F).drag(0.94F).life(44, 90).size(0.14F, 0.30F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(5);
            FxScreen.shake(0.85F, 16, at, 60);
            if (FxScreen.near(at, 50) > 0) FxScreen.radialBlur(0.45F * FxScreen.near(at, 50), 8);
        }

        // ------------------------------------------------------------ カット割り

        private void cuts() {
            CutList l = CutList.of(who, JutsuRank.A);
            // 一: 右の斜め後ろから。手前に引きしぼる体、奥へ次々に立つ鳥居の列
            l.cut(NAGE + 1).from(l.me(3.4, 1.7, -2.6)).to(l.me(4.6, 1.0, -3.4)).look(() -> from.lerp(at, 0.26).add(0, 0.4, 0)).lookTo(() -> from.lerp(at, 0.42).add(0, takasa(6, len) * 0.30, 0)).roll(-5, 2).fov(0.10F, 0.24F);
            // 二: 苦無の後ろについて、鳥居をくぐる
            l.cut(ATARU - NAGE + 1).from(() -> ushiro(2.6)).to(() -> ushiro(1.7)).look(() -> ushiro(-9)).roll(-10, 14).fov(0.18F, 0.42F).ease(CutList::linear).free().wipe(Sakuga.Wipe.KIRI, 4, 0xDCEBFF);
            // 三: 的のそば。胸の光、奥から順に爆ぜてくる鳥居
            int lr = l.side(at, 6.5, 2.4, 3.5, from.lerp(at, 0.5));
            double h = takasa(6, len);
            l.cut(OITSUKU - ATARU - 1).from(l.aim(at, lr * 3.2, 0.4, -2.6)).to(l.aim(at, lr * 5.0, 1.0, -4.4)).look(() -> at.add(way.scale(-1.2))).lookTo(() -> at.add(way.scale(-3)).add(0, 0.7, 0)).roll(lr * -7, lr * -3).fov(0.04F, 0.12F).free();
            l.cut(24).from(l.aim(at, lr * (h * 0.9 + 4), h * 0.28, 5)).to(l.aim(at, lr * (h * 1.1 + 7), h * 0.45, 6)).look(() -> at.add(way.scale(1.0)).add(0, 0.8, 0)).lookTo(() -> at.add(way.scale(2)).add(0, 1.4, 0)).roll(lr * 5, 0).fov(0.14F, 0.22F).free();
            l.out(12);
            l.gaze(8, 8, () -> from.lerp(at, 0.6).add(0, 1.0, 0), 0.30F).gaze(NAGE + 1, 4, () -> at, 0.85F, 0, -0.4F).gaze(HAJIKE, 5, () -> from.lerp(at, 0.7), 0.6F).gaze(OITSUKU + 1, 4, () -> at.add(0, 1.2, 0), 0.6F, 2, 0.8F).gaze(OITSUKU + 14, 12, null, 0);
            l.play();
        }

        /** 苦無の back ブロック後ろ（負なら前）。いまの刻はカメラが読む時に求める */
        private Vec3 ushiro(double back) {
            float now = koku + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
            return from.add(way.scale(Math.min(susumi(now), len) - back)).add(0, back > 0 ? 0.42 : 0, 0).add(side.scale(back > 0 ? 0.32 : 0));
        }

    }
}
