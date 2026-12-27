package dev.kiso.ninkai.client.jutsu.katon;

import static dev.kiso.ninkai.jutsu.pack.katon.TsuriChouchin.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 宵祭りの軒先。あたたかく、きれいで、頭の上に吊られた油壺でもある。
 * 流れ: 指先の火が宙へ飛ぶ → 見えない軒に糸が掛かり、畳んだ提灯がからりと伸びて弾む → ぽっと灯る → 夜風に揺れ続ける → 糸を切ると、上の糸は跳ね、提灯は火を引いて落ち → 紙が裂けて、火の油が王冠のように立ち、輪に広がる。
 */
final class TsuriChouchinFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 油の火: 臙脂 → 緋 → 橙 → 山吹 */
    private static final FxRamp HI = FxRamp.stops(0F, 0x3A0808, 0.22F, 0xA01614, 0.44F, 0xF04A16, 0.64F, 0xFF9428, 0.84F, 0xFFD870, 1F, 0xFFFBE4);
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x2A0A08, 0.35F, 0x9C1A14, 0.65F, 0xE84A28, 0.9F, 0xFFB868, 1F, 0xFFF0C8);
    private static final FxRamp ITO = FxRamp.stops(0F, 0x5A2A18, 0.5F, 0xD8A060, 1F, 0xFFF4D4);
    /** 提灯の大きさ（ブロック/16px）と、釣り手から見えない軒までの糸 */
    private static final String[] JI = {"jutsu/chouchin_0", "jutsu/chouchin_1", "jutsu/chouchin_2", "jutsu/chouchin_3", "jutsu/chouchin_4", "jutsu/chouchin_2"};
    private static final float SZ = 1.0F, TSURI = 12.6F / 16, NAGA = 1.5F;

    private TsuriChouchinFx() {}

    static void register() {
        FxRegistry.register("katon/tsuri_chouchin/tobasu", TsuriChouchinFx::tobasu);
        FxRegistry.registerEntity("katon/tsuri_chouchin/akari", (JutsuZone e) -> new Akari(e));
        FxRegistry.registerEntity("katon/tsuri_chouchin/abura", (JutsuZone e) -> new Abura(e));
        FxRegistry.register("katon/tsuri_chouchin/ito", TsuriChouchinFx::ito);
        FxRegistry.register("katon/tsuri_chouchin/wareru", TsuriChouchinFx::wareru);
    }

    /** 指先の火を、吊る所へ放る */
    private static void tobasu(FxContext c) {
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        Vec3 to = c.target.add(0, 0.9 + NAGA * 0.5, 0);
        Vec3[] from = {null};
        FxStyle dot = FxStyle.glow().ramp(HI).heat(1.3F).glow(1).bloom(1).soft(0), tail = FxStyle.strip().ramp(HI).glow(0.7F).bloom(0.8F).soft(0), tongue = Homura.fire(HI, 1.1F, 0.7F, 0.10F).glow(0.3F).bloom(0.8F).front();
        FxPath path = new FxPath();
        c.draw(9, (d, t, a) -> {
            if (hand.resolve(d.partial(), p)) {
                float s = p.view ? 0.34F : 1, k = CoreCurve.back(a / 1.5F) * (1 - CoreCurve.smooth((a - 1.5F) / 2));
                if (k > 0) d.anchor(p).at(p.pos().add(0, 0.12 * s, 0)).faceCamera().petal(tongue.heat(1.4F), 0.5F * s * k, 0.2F * s * k, 88, 6, 0.2F, 0.6F, 0.05F);
                if (from[0] == null && a > 1) from[0] = p.view ? cam().add(c.target.subtract(cam()).normalize().scale(0.9)).add(0, -0.25, 0) : p.pos();
            }
            if (from[0] == null || a > 7) return;
            path.clear();
            for (int j = 0; j <= 8; j++) {
                float u = CoreCurve.clamp((a - 1) / 4 - (1 - j / 8F) * 0.35F);
                Vec3 q = from[0].lerp(to, u).add(0, 1.0 * Math.sin(Math.PI * u), 0);
                path.add(q, 0.07F * j / 8F);
            }
            d.ribbon(tail.heat(1.2F).alpha(1 - CoreCurve.smooth((a - 5) / 2)), path);
            if (a < 5.2F) {
                Vec3 q = path.point(8);
                d.billboard(dot, q, 0.24F, 0);
                d.light(q, 4, 0xFF9040, 1.3F);
            }
        });
    }

    // ------------------------------------------------------------ 吊られた提灯

    private static final class Akari extends BodyFx<JutsuZone> {
        private final int no = (int) e.fxParam() % 10;
        private final FxModel body = new FxModel(JI[no]);
        private final FxStyle skin = body.plain().lit(0.22F), dark = body.plain().lit(0.75F);
        private final FxStyle halo = FxStyle.glow().ramp(HI).heat(0.70F).glow(1).bloom(0.5F).soft(0.2F), core = FxStyle.glow().ramp(HI).heat(1.15F).glow(1).bloom(0.7F).soft(0), line = FxStyle.strip().ramp(ITO).heat(0.75F).glow(0.25F).bloom(0.15F).lit(0.2F).soft(0), gold = line.copy().heat(1F).glow(0.8F).bloom(0.7F);
        private final FxStyle flame = Homura.fire(HI, 2.2F, 1.0F, 0.10F).glow(0.25F).bloom(0.8F);
        private final FxPath path = new FxPath();
        private final float seed = (e.seed() & 1023) * 0.37F;
        /** 吊った所と、字の向き（術者の方） */
        private final Vec3 home, front;
        /** 揺れ（度）と速さ。x と z */
        private float sx, sz, vx, vz, sxO, szO, fallAt = -1, wobAt = -1;

        Akari(JutsuZone e) {
            super(e);
            home = e.position();
            Vec3 v = e.owner() == null ? new Vec3(0, 0, 1) : e.owner().position().subtract(home).multiply(1, 0, 1);
            front = (v.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : v.normalize()).yRot(0.3F * Mth.sin(seed));
            LoopSound.follow(e, "katon.tsuri_chouchin.akari", 0.35F, () -> e.isAlive() && fallAt < 0).fade(10, 3);
        }

        @Override
        protected void update() {
            sxO = sx;
            szO = sz;
            int st = (int) e.fxParam() / 10;
            if (st >= 1 && wobAt < 0) {
                wobAt = age;
                vx += 5;
                vz -= 4;
            }
            if (st >= 2 && fallAt < 0) {
                fallAt = age;
                hajiku();
            }
            float wind = Mth.sin(age * 0.055F + seed) * 0.16F + Mth.sin(age * 0.021F + seed * 2) * 0.12F;
            if (wobAt >= 0) {
                vx += (Mth.sin(age * 2.3F) * 2.4F);
                vz += (Mth.cos(age * 1.9F) * 2.4F);
            }
            vx = (vx - sx * 0.075F + wind) * 0.955F;
            vz = (vz - sz * 0.075F + wind * 0.6F) * 0.955F;
            sx = Mth.clamp(sx + vx, -38, 38);
            sz = Mth.clamp(sz + vz, -38, 38);
            if (age == 6) {
                // ぽっと灯る。畳まれていた紙の埃が落ちる
                c.emit("fire_ember").ramp(HI).glow(0.7F).bloom(0.6F).at(home.add(0, -0.4, 0)).sphere(0.3F).speed(0.01F, 0.04F).gravity(0.006F).drag(0.95F).life(12, 26).size(0.04F, 0.09F).burst(6);
                vx += 2.2F;
                vz += 1.4F;
            }
            if (fallAt < 0 && age > 10 && age % 26 == no * 4) c.emit("fire_ember").ramp(HI).glow(0.7F).bloom(0.5F).at(home.add(0, 0.6, 0)).sphere(0.12F).upward(30).speed(0.01F, 0.03F).lift(0.004F).drag(0.97F).turbulence(0.006F, 0.6F).life(24, 44).size(0.03F, 0.07F).burst(1);
            if (fallAt >= 0) c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(e.position().add(0, 0.7, 0)).sphere(0.25F).upward(50).speed(0.04F, 0.14F).drag(0.93F).gravity(0.012F).life(8, 18).size(0.02F, 0.045F).streak(1.3F).burst(4);
        }

        /** 糸が切れて、上の糸だけが跳ね上がる */
        private void hajiku() {
            Vec3 top = home.add(0, TSURI + NAGA, 0);
            FxPath p = new FxPath();
            c.draw(9, (d, t, a) -> {
                p.clear();
                float len = NAGA * (1 - 0.75F * CoreCurve.out(t));
                for (int j = 0; j <= 10; j++) {
                    float v = j / 10F;
                    p.add(top.x + 0.30 * t * Mth.sin(v * 9 - a * 2) * v, top.y - len * v, top.z + 0.24 * t * Mth.cos(v * 8 - a * 1.7F) * v, 0.018F, Math.min(1, v * 2) * (1 - t));
                }
                d.ribbon(gold, p);
            });
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), left = e.life() - t, gone = e.ending() || fallAt < 0 && left < 12 ? CoreCurve.smooth(1 - Math.max(0, left) / 12F) : 0;
            boolean fall = fallAt >= 0;
            // 畳まれて下り、からりと伸びて、二度弾む
            float open = t < 1.5F ? 0.10F : 0.10F + 0.90F * CoreCurve.back((t - 1.5F) / 5.5F), lit = CoreCurve.clamp((t - 6) / 2.5F) * (1 - gone), fl = 1 + 0.05F * Mth.sin(t * 0.83F + seed) + 0.04F * Mth.sin(t * 1.9F + seed * 3);
            if (t > 7 && t < 22) open *= 1 + 0.09F * Mth.sin((t - 7) * 0.95F) * (1 - (t - 7) / 15F);
            Vec3 at = e.at(partial), hook = fall ? at.add(0, TSURI, 0) : home.add(0, TSURI, 0), roof = home.add(0, TSURI + NAGA, 0);
            float x = Mth.lerp(partial, sxO, sx), z = Mth.lerp(partial, szO, sz), k = fall ? 1.15F : 1;
            // 糸と、見えない軒
            if (!fall) {
                d.at(roof).face(front).rotX(x).rotZ(z);
                Vec3 low = d.toWorld(0, -NAGA, 0);
                path.clear();
                for (int j = 0; j <= 8; j++) path.add(roof.x + (low.x - roof.x) * j / 8, roof.y + (low.y - roof.y) * j / 8, roof.z + (low.z - roof.z) * j / 8, 0.014F, CoreCurve.smooth(j / 6F) * CoreCurve.clamp(t / 1.5F) * (1 - gone));
                d.ribbon(line, path);
                if (t < 16) {
                    // 掛けた一瞬だけ、軒の線が金に浮く
                    float w = 1.5F * CoreCurve.out(t / 6), al = CoreCurve.clamp(t / 2) * (1 - CoreCurve.smooth((t - 6) / 10));
                    Vec3 r = new Vec3(-front.z, 0, front.x);
                    for (int s = 0; s < 2; s++) {
                        path.clear();
                        for (int j = -6; j <= 6; j++) path.add(roof.x + r.x * w * j / 6, roof.y + s * 0.13 + 0.10 * (j * j / 36F) + 0.02, roof.z + r.z * w * j / 6, 0.030F - 0.012F * s, al * (1 - Math.abs(j) / 6.2F));
                        d.ribbon(gold, path);
                    }
                }
                hook = low;
            }
            d.at(hook).face(front);
            if (fall) d.rotX(x + (t - fallAt) * 2.4F).rotZ(z + (t - fallAt) * 1.6F);
            else d.rotX(x * k).rotZ(z * k);
            d.move(0, -TSURI * SZ * (0.15F + 0.85F * open), 0).push().scale(1 + 0.10F * (1 - open), open, 1 + 0.10F * (1 - open));
            body.draw(d, SZ, (lit > 0.4F ? skin : dark).heat(0.62F + 0.46F * lit * fl).erode(gone));
            d.pop();
            Vec3 mid = d.toWorld(0, -0.08F, 0), mouth = d.toWorld(0, 0.62F * SZ, 0);
            if (lit > 0) {
                d.billboard(halo.alpha(0.42F * lit * fl), mid, 1.15F, 0);
                d.billboard(core.alpha(0.30F * lit * fl), mid, 0.52F, 0);
                d.light(mid, fall ? 8 : 9.5F, 0xFF7A38, (1.15F + (wobAt >= 0 ? 0.35F * Mth.sin(t * 3) : 0)) * lit * fl);
            }
            if (fall) {
                // 口から火が逆巻き、尾を引いて落ちる
                float a = t - fallAt, h = 0.5F + 0.16F * Math.min(8, a);
                d.at(mouth).lathe(flame.heat(1.25F), 14, 8, (u, v, o) -> {
                    o.set(0.24F * Homura.candle(v) * (1 + 0.15F * Mth.sin(v * 8 - a * 2)), h * v, 1, 1.4F - 0.6F * v);
                    o.dx = Mth.sin(v * 5 - a * 1.3F) * 0.10F * v;
                    o.erode = 0.7F * CoreCurve.smooth((v - 0.35F) / 0.65F);
                });
            }
        }
    }

    // ------------------------------------------------------------ 糸を切る

    /** 一人称で糸をはじく手のある所（画面の右下）。どの糸もここから扇に張る */
    private static Vec3 yubi() {
        var cm = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 look = new Vec3(cm.getLookVector()), left = new Vec3(cm.getLeftVector()), up = new Vec3(cm.getUpVector());
        return cm.getPosition().add(look).subtract(left.scale(0.66)).subtract(up.scale(0.24));
    }

    /** 指から提灯の釣り手へ、金の糸が一瞬だけ光って切れる */
    private static void ito(FxContext c) {
        FxAnchor hand = c.bone("hand_r");
        FxPose p = new FxPose();
        FxStyle line = FxStyle.strip().ramp(ITO).heat(1.1F).glow(0.9F).bloom(0.8F).soft(0), star = FxStyle.flare().ramp(HI).heat(1.4F).glow(1).bloom(1).soft(0);
        FxPath path = new FxPath();
        Vec3[] from = {null};
        Vec3 to = c.target;
        c.draw(8, (d, t, a) -> {
            if (from[0] == null) {
                if (!hand.resolve(d.partial(), p)) return;
                from[0] = p.view ? yubi() : p.pos();
            }
            float cut = CoreCurve.out((a - 1.5F) / 5), w = Mth.clamp((float) from[0].distanceTo(cam()) * 0.0014F, 0.006F, 0.02F);
            for (int s = 0; s < 2; s++) {
                // 真ん中で切れて、両側へ縮む
                path.clear();
                for (int j = 0; j <= 12; j++) {
                    float u = s == 0 ? j / 12F * 0.5F * (1 - cut) : 1 - j / 12F * 0.5F * (1 - cut);
                    Vec3 q = from[0].lerp(to, u);
                    path.add(q.x, q.y - 0.5 * Math.sin(Math.PI * u) * cut + 0.10 * cut * Mth.sin(u * 30 - a * 3), q.z, w, 1 - t);
                }
                d.ribbon(line, path);
            }
            if (a < 4) d.billboard(star.alpha(1 - a / 4), from[0].lerp(to, 0.5), 0.5F * (1 - a / 5), a * 30);
        });
    }

    // ------------------------------------------------------------ 割れる・燃える

    private static void wareru(FxContext c) {
        Vec3 at = c.pos;
        float yaw = c.rand(0, 360);
        FxGround ground = c.ground(4);
        FxStyle crown = Homura.fire(HI, 1.3F, 0.8F, 0.10F).glow(0.3F).bloom(0.8F), core = FxStyle.glow().ramp(HI).heat(1.45F).glow(1).bloom(1.1F).soft(0), ring = FxStyle.tile("flame", "noise").uvA(9, 0.8F).scrollA(0.01F, 0.09F).uvB(12, 1.2F).scrollB(-0.01F, 0.13F).warp(0.4F).calm(0.45F).ramp(HI).glow(0.35F).bloom(0.7F).edge(0F, 0.4F).edgeSoft(0.2F), hoop = FxStyle.brushRing(0.90F, 0.05F).ramp(KAMI).heat(0.85F).glow(0.3F).bloom(0.3F).soft(0);
        FxPath path = new FxPath();
        int n = 9;
        float[] sp = new float[n], hi = new float[n];
        for (int i = 0; i < n; i++) {
            sp[i] = c.rand(1.7F, 3.3F);
            hi[i] = c.rand(0.9F, 2.0F);
        }
        FxStyle oil = FxStyle.strip().ramp(HI).glow(0.7F).bloom(0.8F).soft(0), drop = FxStyle.glow().ramp(HI).heat(1.2F).glow(1).bloom(0.9F).soft(0);
        c.draw(17, (d, t, a) -> {
            float k = CoreCurve.out(a / 4), burn = CoreCurve.smooth((a - 3) / 12F);
            // 王冠: 油が跳ね上がり、外へ倒れる
            d.at(at.add(0, 0.05, 0)).rotY(yaw).petals(crown.heat(1.5F - 0.6F * t), 11, 0.35F + 0.5F * k, 1.55F * k, 0.75F, 66 - 34 * k, 26, 0.5F, 0.45F, burn);
            d.at(at.add(0, 0.05, 0)).rotY(yaw + 20).petals(crown.heat(1.7F - 0.7F * t), 6, 0.15F, 2.2F * k, 0.8F, 86, -8, 0.4F, 0.6F, burn);
            float R = 0.4F + 2.5F * CoreCurve.out(a / 8);
            d.groundRing(ring.heat(1.35F - 0.5F * t).erode(0.05F + 0.95F * CoreCurve.smooth((a - 6) / 10)), at, R * 0.82F, R, 0.55F * (1 - 0.5F * t), ground);
            // 竹ひごの輪が三つ、ばらけて飛ぶ
            for (int i = 0; i < 3; i++) {
                float an = (yaw + i * 120) * Mth.DEG_TO_RAD, u = a / 17F;
                Vec3 q = at.add(Mth.cos(an) * 1.6 * u, 0.4 + 2.6 * u - 3.4 * u * u + 0.2 * i, Mth.sin(an) * 1.6 * u);
                d.at(q).rotY(an * 57).rotX(a * 24 + i * 60).quad(hoop.erode(CoreCurve.smooth((t - 0.5F) * 2)), 0.40F, 0.40F);
            }
            // 飛び散る油の玉
            for (int i = 0; i < n; i++) {
                float an = (yaw + i * 360F / n) * Mth.DEG_TO_RAD, u = CoreCurve.clamp(a / 9F);
                if (u >= 1) continue;
                path.clear();
                for (int j = 0; j <= 5; j++) {
                    float v = Math.max(0, u - (5 - j) * 0.035F);
                    path.add(at.x + Mth.cos(an) * sp[i] * v, at.y + 0.2 + hi[i] * 4 * v * (1 - v), at.z + Mth.sin(an) * sp[i] * v, 0.07F * j / 5F, 1);
                }
                d.ribbon(oil.heat(1.15F), path);
                d.billboard(drop, path.point(5), 0.17F, 0);
            }
            if (a < 5) d.billboard(core.alpha(1 - a / 5), at.add(0, 0.5, 0), 1.7F, 0);
            d.light(at.add(0, 0.9, 0), 10, 0xFF7C30, 2.8F * (1 - t) * (1 - t));
        });
        // 破れた赤い紙が、縁を燃やしながら舞う
        c.emit("paper_fold").ramp(KAMI).lit(0.4F).glow(0.2F).bloom(0.3F).at(at.add(0, 0.6, 0)).sphere(0.4F).outward().speed(0.06F, 0.22F).lift(0.10F).gravity(0.010F).drag(0.93F).turbulence(0.014F, 0.7F).life(26, 50).size(0.10F, 0.22F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(12);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(1).at(at.add(0, 0.4, 0)).sphere(0.3F).upward(62).speed(0.14F, 0.42F).gravity(0.022F).drag(0.94F).bounce(0.35F).life(10, 28).size(0.02F, 0.05F).streak(1.4F).burst(22);
        c.emit("smoke_loop").ramp(FxRamp.stops(0F, 0x100809, 0.5F, 0x3C2A2A, 1F, 0x8A6E66)).lit(0.6F).glow(0).bloom(0).at(at.add(0, 0.8, 0)).sphere(0.7F).upward(24).speed(0.02F, 0.06F).lift(0.022F).drag(0.94F).life(26, 44).size(0.22F, 0.50F).sizeCurve(Curve.POP).alpha(0.42F, Curve.HOLD_FADE).rotation(0, 360).randomStart().after(6).burst(5);
        c.decal(FxStyle.sprite("ink_blot").ramp(Homura.SOOT).glow(0).bloom(0).lit(0.5F).frame(8), at, 2.3F, yaw, 220);
        FxScreen.shake(0.24F, 6, at, 22);
    }

    /** 燃える油の輪。縁に低い炎が並び、内側は舐めるように揺れて、外から途切れていく */
    private static final class Abura extends BodyFx<JutsuZone> {
        private final FxStyle tongue = Homura.fire(HI, 1.1F, 0.7F, 0.085F).glow(0.2F).bloom(0.6F), pool = FxStyle.tile("flame", "noise").uvA(3, 3).scrollA(0.004F, 0.006F).uvB(4, 4).scrollB(-0.006F, 0.004F).warp(0.6F).calm(0.4F).ramp(HI).heat(0.72F).glow(0.45F).bloom(0.4F).edgeSoft(0.4F);
        private final FxGround ground = c.ground(4);
        private final float seed = (e.seed() & 255) * 0.7F;

        Abura(JutsuZone e) {
            super(e);
            LoopSound.follow(e, "katon.tsuri_chouchin.abura", 0.7F, e::isAlive).fade(3, 8);
        }

        @Override
        protected void update() {
            if (age % 2 == 0) c.emit("fire_ember").ramp(HI).glow(0.7F).bloom(0.5F).at(e.position().add(0, 0.2, 0)).ring(e.radius() * 0.85F, 0.3F).upward(24).speed(0.02F, 0.07F).lift(0.010F).drag(0.96F).turbulence(0.010F, 0.6F).life(14, 28).size(0.04F, 0.09F).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float t = Math.max(0, age - 1 + partial), R = e.radius(partial), left = CoreCurve.clamp((e.life() - t) / 16F), in = CoreCurve.clamp(t / 4);
            Vec3 at = e.at(partial);
            d.groundRing(pool.erode(0.18F + 0.82F * (1 - left)).alpha(0.85F * in), at, 0.05F, R, 0.03F, ground);
            int n = 26;
            for (int i = 0; i < n; i++) {
                boolean rim = i < 17;
                float an = rim ? i * Mth.TWO_PI / 17 + seed : i * 2.4F + seed, r = rim ? R * (0.90F + 0.08F * Mth.sin(i * 5.3F)) : R * (0.25F + 0.45F * Hanabi.hash(i)), x = (float) at.x + Mth.cos(an) * r, z = (float) at.z + Mth.sin(an) * r;
                float live = CoreCurve.clamp(left * 1.6F - 0.6F * Hanabi.hash(i * 7 + 3)), h = (rim ? 0.62F : 0.44F) * (0.7F + 0.5F * Hanabi.hash(i * 3)) * (1 + 0.24F * Mth.sin(t * 0.62F + i * 2.1F)) * in * live;
                if (h < 0.04F) continue;
                d.at(x, ground.height(x, z) + 0.02, z).rotY(-an * Mth.RAD_TO_DEG + 90).petal(tongue.heat(1.15F + 0.12F * Mth.sin(t * 0.5F + i)), h, h * 0.62F, 82 + 8 * Mth.sin(t * 0.4F + i), 14, 0.35F, 0.45F, 0.05F + 0.6F * (1 - live));
            }
            d.light(at.add(0, 0.6, 0), 8, 0xFF7430, (1.3F + 0.12F * Mth.sin(t * 0.9F)) * in * left);
        }
    }

    private static Vec3 cam() {
        return net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }
}
