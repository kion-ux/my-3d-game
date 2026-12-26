package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.Sunaho.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 砂遁・砂帆の見た目 */
final class SunahoFx {
    private static final FxRamp SUNA = SunaNami.SUNA;
    /** 舟の大きさと、乗り手から舟の真ん中まで */
    private static final float OOKISA = 1.15F, MAE = 0.62F;

    private SunahoFx() {}

    static void register() {
        SunahoRide.init();
        FxRegistry.registerEntity("saton/sunaho/fune", (JutsuZone z) -> new Fune(z));
        FxRegistry.register("saton/sunaho/nami", SunahoFx::nami);
        FxRegistry.register("saton/sunaho/ikari", SunahoFx::ikari);
        FxRegistry.register("saton/sunaho/kaze", SunahoFx::kaze);
        FxRegistry.register("saton/sunaho/ataru", SunahoFx::ataru);
    }

    // ------------------------------------------------------------ 舟

    private static final class Fune extends BodyFx<JutsuZone> {
        private record Ato(Vec3 at, Vec3 f, float v) {}

        private final FxModel tai = new FxModel("jutsu/sunaho").play("tatsu");
        private final FxStyle hada = tai.plain().lit(1).glow(0).bloom(0), ho = FxStyle.sprite("sunaho_ho").ramp(SUNA).glow(0).bloom(0).lit(0.95F).soft(0).solid(true).edgeSoft(0.12F), nawa = FxStyle.strip().ramp(SUNA).heat(1.15F).glow(0).bloom(0).lit(1),
            hanami = FxStyle.tile("flow", "noise").uvA(3, 2).scrollA(0, -0.10F).uvB(5, 2).scrollB(0.02F, -0.05F).calm(0.45F).ramp(SUNA).glow(0).bloom(0).lit(0.95F).soft(0).edgeSoft(0.3F), wadachi = FxStyle.tile("noise").uvA(2, 8).calm(0.6F).ramp(SUNA).glow(0).bloom(0).lit(0.95F).soft(0).edgeSoft(0.4F);
        private final ArrayDeque<Ato> ato = new ArrayDeque<>();
        private final FxPath michi = new FxPath();
        private float yaw, yawO, roll, rollO, pitch, pitchO, speed, speedO, fuku, fukuO, fukuV;
        private Vec3 was;
        private FxGround g;

        Fune(JutsuZone z) {
            super(z);
            Entity who = z.owner();
            yaw = yawO = who == null ? 0 : who.getYRot();
            was = z.position();
            LoopSound.follow(z, "saton.sunaho.hashiru", 1.2F, () -> !z.ending()).fade(8, 10).pitch(() -> 0.82F + 0.34F * Math.min(1, speed * 1.2F)).swell(() -> 0.12F + 0.88F * Math.min(1, speed * 1.7F));
            FxGround y = FxGround.around(c.level, z.position(), 4);
            // 足もとの砂が、舟の形に盛り上がる
            c.every(12, t -> {
                for (int i = 0; i < 5; i++) {
                    float a = c.rand(0, 6.28F), r = c.rand(1.1F, 2.3F);
                    Vec3 p = z.position().add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
                    p = new Vec3(p.x, y.height(p.x, p.z) + 0.1, p.z);
                    c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(p).sphere(0.15F).dir(z.position().subtract(p).normalize().add(0, 1.2, 0), 20).speed(0.10F, 0.26F).gravity(0.016F).life(10, 20).size(0.03F, 0.09F).pickFrame().burst(5);
                }
            });
        }

        @Override
        protected void update() {
            Entity who = e.owner();
            if (who == null) return;
            Vec3 at = who.position(), step = at.subtract(was);
            was = at;
            yawO = yaw;
            rollO = roll;
            pitchO = pitch;
            speedO = speed;
            fukuO = fuku;
            float v = (float) step.horizontalDistance();
            if (v > 3) v = 0;
            float to = who instanceof Player p && SunahoRide.noru(p) ? SunahoRide.muki() : v > 0.05F ? (float) (Mth.atan2(-step.x, step.z) * Mth.RAD_TO_DEG) : yaw, d = Mth.clamp(Mth.wrapDegrees(to - yaw) * 0.55F, -16, 16);
            yaw += d;
            roll = Mth.lerp(0.25F, roll, Mth.clamp(d * 3.4F, -30, 30));
            pitch = Mth.lerp(0.32F, pitch, Mth.clamp((float) step.y * 62, -30, 34) + 2.5F * Mth.sin(age * 0.31F) * Math.min(1, v * 2));
            // 帆は、速くなる時に大きくはらみ、止まる時にしぼむ（ばね）
            float want = 0.16F + 0.62F * Math.min(1.1F, v * 1.25F) + Mth.clamp((v - speed) * 3.2F, -0.5F, 1.1F);
            fukuV = fukuV * 0.72F + (want - fuku) * 0.22F;
            fuku += fukuV;
            speed = Mth.lerp(0.5F, speed, v);
            if (age % 2 == 0 || g == null) g = FxGround.around(c.level, at.add(muki(yaw).scale(1)), 5);
            Vec3 f = muki(yaw), r = new Vec3(-f.z, 0, f.x);
            double yuka = g.height(at.x, at.z);
            boolean tsuku = at.y - yuka < KANPAN + 0.45 && !e.ending();
            if (v > 0.05F) ato.addFirst(new Ato(new Vec3(at.x, yuka, at.z), f, tsuku ? Math.min(1, v * 2) : 0));
            if (ato.size() > 34 || v <= 0.05F && !ato.isEmpty() && age % 2 == 0) ato.pollLast();
            if (tsuku && speed > 0.12F) {
                int n = Math.round(2 + 7 * speed);
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 p = at.add(f.scale(2.0)).add(r.scale(0.35 * s)).add(0, -KANPAN + 0.25, 0);
                    c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(p).sphere(0.22F).dir(r.scale(s).add(f.scale(0.5)).add(0, 0.8, 0), 24).speed(0.12F + 0.12F * speed, 0.2F + 0.34F * speed).gravity(0.028F).life(9, 20).size(0.03F, 0.09F).streak(1.1F).pickFrame().burst(n);
                }
                if (age % 3 == 0) c.emit("smoke_sand").ramp(SUNA).matte().at(at.subtract(f.scale(1.7)).add(0, -KANPAN + 0.2, 0)).sphere(0.4F).dir(f.scale(-1).add(0, 0.35, 0), 40).speed(0.02F, 0.07F).drag(0.92F).life(16, 30).size(0.5F, 1.0F + 0.5F * speed).alpha(0.5F, Curve.HOLD_FADE).burst(1);
            }
            if (e.ending() && e.fade(1) < 0.75F) {
                Vec3 p = at.add(f.scale(MAE)).add(0, -KANPAN, 0);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(p.add(0, 0.6, 0)).box(1.1F, 0.4F, 1.1F).upward(180).speed(0, 0.06F).gravity(0.026F).life(10, 22).size(0.03F, 0.10F).pickFrame().burst(18);
                c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(p.add(0, 4.0 * (1 - e.fade(1)), 0)).box(1.4F, 0.8F, 0.6F).upward(180).speed(0, 0.04F).gravity(0.022F).life(14, 28).size(0.03F, 0.08F).pickFrame().burst(16);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity who = e.owner();
            if (who == null || g == null) return;
            float t = Math.max(0, age - 1 + partial), fade = e.fade(partial), ya = Mth.rotLerp(partial, yawO, yaw), ro = Mth.lerp(partial, rollO, roll), pi = Mth.lerp(partial, pitchO, pitch), sp = Mth.lerp(partial, speedO, speed), fu = Mth.lerp(partial, fukuO, fuku);
            Vec3 at = who.getPosition(partial), f = muki(ya);
            boolean mine = FxAnchor.firstPerson(who);
            // 目が酔わないよう、一人称では傾きを控える
            if (mine) {
                ro *= 0.45F;
                pi *= 0.5F;
            }
            wadachi(d, fade);
            float up = CoreCurve.back(t / 9F), sink = 1.5F * CoreCurve.in(fade), er = Mth.clamp(0.85F * (1 - CoreCurve.smooth((t - 1) / 8F)) + CoreCurve.smooth(fade * 1.2F), 0, 1);
            double y = -KANPAN - 1.15 * (1 - up) - sink;
            d.at(at).face(f).rotX(-pi).rotZ(ro).move(0, (float) y, MAE).scale(OOKISA);
            tai.draw(d, 1, hada.erode(er));
            // 帆: 帆桁から落ちて開き、風をはらむ。目の高さより上に張る
            float hiraku = CoreCurve.back((t - 11) / 7F), nagai = 1.98F * hiraku;
            if (hiraku > 0.02F) d.cloth(ho.erode(CoreCurve.smooth(fade * 1.5F)), 14, 12, (u, v, o) -> ho(o, u, v, t, fu, sp, nagai));
            // 舳先が左右へ掻き分ける砂の波
            float k = Math.min(1.25F, sp * 1.7F) * (at.y - g.height(at.x, at.z) < KANPAN + 0.5 ? 1 : 0.2F) * (1 - fade);
            d.at(at).face(f).move(0, (float) -KANPAN, MAE);
            if (k > 0.08F) for (int s = -1; s <= 1; s += 2) {
                int si = s;
                float out = 1 + Mth.clamp(ro * si * 0.02F, -0.5F, 0.8F);
                d.cloth(hanami, 16, 7, (u, v, o) -> {
                    float q = (float) Math.pow(u, 0.6), h = k * out * (0.95F * Mth.sin(Math.min(1, 0.10F + u * 1.15F) * Mth.PI)) * (float) Math.pow(v, 0.8), x = 0.10F + 0.78F * q + (0.12F + 0.95F * u) * v * v * (0.55F + 0.6F * k);
                    o.set(si * x, h - 0.32F * v * v * v * k * (1 + u), 2.35F - 3.5F * u - 0.6F * v * u);
                    o.heat = 0.72F + 0.55F * v + 0.16F * Mth.sin(v * 16 - t * 0.8F);
                    o.erode = Mth.clamp(0.08F + 0.75F * v * v + 0.8F * CoreCurve.smooth((u - 0.6F) / 0.4F) + 0.3F * (1 - Math.min(1, k)), 0, 1);
                });
            }
            // 帆綱。帆の下の隅から、船べりの後ろへ
            Vec3 y0 = new Vec3(0, 1, 0), l0 = new Vec3(f.z, 0, -f.x);
            double cp = Math.cos(pi * Mth.DEG_TO_RAD), spn = Math.sin(pi * Mth.DEG_TO_RAD), cr = Math.cos(ro * Mth.DEG_TO_RAD), sr = Math.sin(ro * Mth.DEG_TO_RAD);
            Vec3 ff = f.scale(cp).add(y0.scale(spn)), uu = y0.scale(cp).subtract(f.scale(spn)), xx = l0.scale(cr).add(uu.scale(sr)), yy = uu.scale(cr).subtract(l0.scale(sr));
            FxDraw.Node o = new FxDraw.Node();
            if (hiraku > 0.4F && fade < 0.4F) for (int s = 0; s < 2; s++) {
                ho(o, s, 1, t, fu, sp, nagai);
                Vec3 a = new Vec3(o.x, o.y, o.z), b = new Vec3((s == 0 ? -1 : 1) * 0.58, 0.72, -0.95);
                michi.clear();
                for (int i = 0; i <= 8; i++) {
                    float q = i / 8F;
                    Vec3 p = a.lerp(b, q).add(0, -0.22 * (1 - Math.min(1, fu)) * Mth.sin(q * Mth.PI) + 0.012 * Mth.sin(t * 2.1F + i), 0).scale(OOKISA);
                    Vec3 w = at.add(xx.scale(p.x)).add(yy.scale(p.y + y)).add(ff.scale(p.z + MAE));
                    michi.add(w.x, w.y, w.z, 0.034F, 1);
                }
                d.ribbon(nawa, michi);
            }
        }

        /** 帆の形。u=左→右 v=上→下（舟の座標） */
        private static void ho(FxDraw.Node o, float u, float v, float t, float fu, float sp, float nagai) {
            float x = (u - 0.5F) * 2, hara = Mth.sin(u * Mth.PI) * 0.8F + 0.2F, tate = Mth.sin((0.12F + 0.80F * v) * Mth.PI), yure = 0.045F * Mth.sin(t * 0.9F + v * 7 + x * 4) * (0.4F + sp) * v;
            // 縦に五枚はぎ合わせた布。合わせ目がわずかに凹む
            float hagi = 0.05F * Math.abs(Mth.sin(u * 5 * Mth.PI)) * Math.max(0, fu);
            o.set(x * (1.30F - 0.05F * Math.abs(fu) * tate), 4.06F - 0.14F * x * x - nagai * v * (1 - 0.07F * Math.max(0, fu)), 0.50F + 0.85F * fu * hara * tate + hagi + yure);
            o.heat = 0.98F + 0.22F * (hara * tate * Math.min(1, fu)) - 0.20F * v * (1 - hara) + 6 * yure * 0.5F;
        }

        /** 通った跡に残る、二本の畝と舵の筋 */
        private void wadachi(FxDraw d, float fade) {
            int n = ato.size();
            if (n < 3) return;
            List<Ato> l = new ArrayList<>(ato);
            Vec3 o0 = l.get(0).at;
            d.at(o0).cloth(wadachi, 10, n - 1, (u, v, o) -> {
                float q = v * (n - 1);
                int i = Math.min(n - 2, (int) q);
                float m = q - i, x = (u - 0.5F) * 2, hiro = 0.72F + 0.016F * q, ax = Math.abs(x), une = (float) (0.13 * Math.exp(-26 * (ax - 0.66F) * (ax - 0.66F)) + 0.07 * Math.exp(-90 * x * x));
                Ato a = l.get(i), b = l.get(i + 1);
                Vec3 p = a.at.lerp(b.at, m), f = a.f.lerp(b.f, m), w = p.subtract(o0);
                float k = Mth.lerp(m, a.v, b.v), old = q / 34F;
                o.set((float) (w.x - f.z * x * hiro), (float) w.y + 0.02F + une * k * (1 - 0.7F * old), (float) (w.z + f.x * x * hiro));
                o.heat = 0.46F + 5.0F * une;
                o.erode = Mth.clamp(1 - k + 0.95F * old * old + 0.9F * CoreCurve.smooth((ax - 0.72F) / 0.28F) + 0.12F + fade, 0, 1);
            });
        }
    }

    private static Vec3 muki(float yaw) {
        return Vec3.directionFromRotation(0, yaw);
    }

    // ------------------------------------------------------------ 曲がり: 外側へ立つ砂の波

    /** 船べりから扇に立って、外へ倒れかかる砂の壁 */
    private static void nami(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        float k = 0.55F + 0.75F * c.param(0, 0.5F);
        Vec3 out = c.dir, f = new Vec3(out.z, 0, -out.x).scale(c.param(1, 1)), at = who.position().add(out.scale(0.7)).add(f.scale(0.4)).add(0, -KANPAN, 0);
        FxGround g = FxGround.around(c.level, at.add(out.scale(2)), 6);
        FxStyle s = FxStyle.tile("flow", "noise").uvA(3, 2).scrollA(0, -0.07F).uvB(5, 2).scrollB(0.03F, 0).calm(0.5F).ramp(SUNA).glow(0).bloom(0).lit(0.95F).soft(0).edgeSoft(0.28F);
        float kuse = c.rand(0, 6);
        c.draw(15, (d, t, age) -> {
            float go = CoreCurve.out((age + 1.5F) / 13F), tatsu = CoreCurve.back((age + 1) / 4F) * (1 - 0.85F * CoreCurve.in(Mth.clamp((age - 5) / 10F, 0, 1))), kuzu = CoreCurve.smooth((age - 5) / 9F);
            d.at(at).cloth(s, 22, 9, (u, v, o) -> {
                float hasi = Mth.sin(Mth.clamp(u * 0.92F + 0.06F, 0, 1) * Mth.PI), h = k * tatsu * hasi * (1.55F + 0.28F * Mth.sin(u * 13 + kuse)), ue = Mth.sin(Math.min(1, v * 1.15F) * Mth.HALF_PI);
                // 前は舟に近く、後ろほど外へ広がっている
                double x = 0.2 + (0.5 + 2.6 * go * k) * (0.45 + 0.55 * u) + 0.75 * k * v * v * tatsu, z = 1.9 - 4.1 * u;
                double px = out.x * x + f.x * z, pz = out.z * x + f.z * z;
                o.set((float) px, (float) (g.height(at.x + px, at.z + pz) - at.y + h * ue - 0.35F * v * v * v * k), (float) pz);
                o.heat = 0.60F + 0.62F * v + 0.16F * Mth.sin(v * 15 - age * 0.9F + u * 5);
                o.erode = Mth.clamp(0.05F + 0.62F * (float) Math.pow(v, 3) + kuzu + 0.7F * (1 - Math.min(1, hasi * 2.2F)), 0, 1);
            });
        });
        for (int i = 0; i < 4; i++) {
            Vec3 p = at.add(f.scale(1.4 - 1.0 * i)).add(out.scale(0.7 + 0.3 * i));
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(p.add(0, 0.6 * k, 0)).sphere(0.35F).dir(out.add(0, 0.9, 0), 24).speed(0.16F, 0.44F * k).gravity(0.030F).life(12, 26).size(0.03F, 0.11F).streak(1.2F).pickFrame().after(1).burst(Math.round(12 * k));
        }
        c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(out.scale(1.2))).box(0.5F, 0.3F, 0.5F).dir(out, 30).speed(0.05F, 0.14F).drag(0.90F).life(16, 30).size(0.6F, 1.3F * k).alpha(0.6F, Curve.HOLD_FADE).after(2).burst(4);
    }

    // ------------------------------------------------------------ 砂の錨

    /** 頭上で一回し → 放る → 四つ爪が食いこみ、縄がぴんと張る */
    private static void ikari(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        Vec3 to = c.target;
        if (who instanceof Player p && p.isLocalPlayer()) c.after(6, () -> SunahoRide.kakaru(to, p));
        FxModel m = new FxModel("jutsu/suna_ikari");
        FxStyle hada = m.plain().lit(1).glow(0).bloom(0), nawa = FxStyle.strip().ramp(SUNA).heat(1.2F).glow(0).bloom(0).lit(1);
        FxPath path = new FxPath();
        int life = 6 + KAKARU + 8;
        c.draw(life, (d, t, age) -> {
            float pa = age - (int) age;
            Vec3 at = who.getPosition(pa), te = at.add(0, FxAnchor.firstPerson(who) ? 0.9 : 1.35, 0), dir = to.subtract(at).multiply(1, 0, 1).normalize();
            float q = CoreCurve.in(Mth.clamp((age - 1.5F) / 4.5F, 0, 1)), haru = CoreCurve.smooth((age - 6) / 3F), gone = CoreCurve.smooth((age - 6 - KAKARU) / 7F);
            Vec3 p;
            if (age < 1.5F) {
                float a = age / 1.5F * Mth.TWO_PI * 0.8F;
                p = te.add(Mth.cos(a) * 1.0, 0.9, Mth.sin(a) * 1.0);
            } else p = te.add(0, 0.9 * (1 - q), 0).lerp(to.add(0, 0.25, 0), q).add(0, 2.4 * Mth.sin(q * Mth.PI) * (1 - 0.3 * q), 0);
            // 引かれて、少しだけ土を掻く
            Vec3 back = at.subtract(to).multiply(1, 0, 1).normalize();
            if (age > 6) p = p.add(back.scale(0.35 * haru)).add(0, -0.15, 0);
            d.at(p).face(age > 6 ? back : dir).rotX(age > 6 ? 62 : age * 58).scale(1.25F);
            m.draw(d, 1, hada.erode(gone));
            path.clear();
            float tarumi = age < 6 ? 0.9F * Mth.sin(q * Mth.PI) : 0.7F * (1 - haru);
            for (int i = 0; i <= 14; i++) {
                float s = i / 14F;
                Vec3 w = te.lerp(p, s).add(0, -tarumi * Mth.sin(s * Mth.PI) + (age > 7 ? 0.05 * (1 - gone) * Mth.sin(age * 2.6F) * Mth.sin(s * Mth.PI * 2) : 0.14 * Mth.sin(s * 11 + age)), 0);
                path.add(w.x, w.y, w.z, 0.05F, 1 - gone);
            }
            d.ribbon(nawa, path);
        });
        FxGround g = FxGround.around(c.level, to, 4);
        c.after(6, () -> {
            FxScreen.shake(0.3F, 7, to, 18);
            c.decal(FxStyle.sprite("rock_crack_1").ramp(SUNA).matte().heat(0.35F).alpha(0.9F), to, 1.5F, c.rand(0, 360), 60);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(to).ring(0.4F, 0.2F).upward(38).speed(0.14F, 0.42F).gravity(0.030F).life(12, 26).size(0.03F, 0.12F).streak(1.1F).pickFrame().burst(46);
            c.emit("smoke_sand").ramp(SUNA).matte().at(to.add(0, 0.2, 0)).sphere(0.4F).upward(70).speed(0.03F, 0.10F).drag(0.88F).life(14, 28).size(0.6F, 1.3F).alpha(0.65F, Curve.HOLD_FADE).burst(5);
        });
        // 舟に引かれるあいだ、爪が土を掻き続ける
        c.every(6 + KAKARU, t -> {
            if (t < 8 || t % 2 != 0) return;
            Vec3 b = who.position().subtract(to).multiply(1, 0, 1).normalize();
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(to.add(b.scale(0.4)).add(0, 0.1, 0)).sphere(0.15F).dir(b.add(0, 0.7, 0), 25).speed(0.08F, 0.24F).gravity(0.026F).life(8, 16).size(0.03F, 0.08F).pickFrame().burst(6);
        });
    }

    // ------------------------------------------------------------ 突風

    /** 帆が弾けるようにはらみ、左右へ割れる風の帯が前を掃く */
    private static void kaze(FxContext c) {
        Entity who = c.entity();
        if (who == null) return;
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x);
        if (who instanceof Player p && p.isLocalPlayer()) c.after(3, SunahoRide::kaze);
        FxStyle kaze = FxStyle.tile("flow", "noise").uvA(1, 3).scrollA(0, -0.20F).uvB(2, 4).calm(0.35F).ramp(SUNA).heat(1.35F).glow(0).bloom(0).lit(0.75F).soft(0).edgeSoft(0.30F);
        c.after(3, () -> {
            Vec3 at = who.position().add(0, 0.2, 0);
            FxGround g = FxGround.around(c.level, at.add(f.scale(4)), 8);
            FxScreen.shake(0.35F, 8, at, 16);
            for (int s = -1; s <= 1; s += 2) for (int j = 0; j < 3; j++) {
                int si = s, n = j;
                float okure = j * 1.6F;
                // 帆の下から出て、前で左右へ割れて巻き返る三段の帯
                c.draw(Math.round(okure), 14, (d, t, age) -> {
                    float run = CoreCurve.out((age + 1) / 8F), er = CoreCurve.smooth((age - 4) / 9F);
                    d.at(at).cloth(kaze, 5, 22, (u, v, o) -> {
                        float q = v * run, haba = (0.24F + 0.20F * n) * Mth.sin(Math.min(1, v * 1.1F + 0.08F) * Mth.PI) + 0.03F;
                        double z = 1.0 + 7.4 * q - 1.7 * q * q * q, x = si * (0.35 + 0.35 * n + 3.6 * q * q * q + 0.7 * q), h = 0.35 + 0.75 * n + 0.9 * Mth.sin(q * 3.0F) * (0.4 + 0.3 * n) + (u - 0.5) * haba * 2.6;
                        double px = f.x * z + r.x * x, pz = f.z * z + r.z * x;
                        o.set((float) px, (float) (Math.max(g.height(at.x + px, at.z + pz), at.y - 1.5) - at.y + h), (float) pz);
                        o.heat = 0.8F + 0.5F * Mth.sin(u * Mth.PI) + 0.2F * Mth.sin(v * 20 - age);
                        o.erode = Mth.clamp(0.10F + 0.55F * Math.abs(u - 0.5F) * 2 + er + 0.5F * CoreCurve.smooth((0.25F - v) / 0.25F), 0, 1);
                    });
                });
            }
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(at.add(f.scale(1.6)).add(0, 1.2, 0)).box(0.9F, 0.9F, 0.9F).dir(f, 26).speed(0.35F, 0.95F).drag(0.93F).gravity(0.006F).life(10, 22).size(0.02F, 0.07F).streak(2.2F).pickFrame().burst(60);
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(at.add(f.scale(0.9)).add(0, 3.6, 0)).box(1.2F, 0.8F, 0.3F).dir(f, 34).speed(0.10F, 0.36F).gravity(0.012F).life(12, 26).size(0.02F, 0.06F).pickFrame().burst(34);
        });
    }

    /** 舳先が敵を撥ねる */
    private static void ataru(FxContext c) {
        c.emit("sand_grain").ramp(SUNA).matte().heat(1.6F).at(c.pos).sphere(0.35F).dir(c.dir.add(0, 0.8, 0), 45).speed(0.14F, 0.40F).gravity(0.028F).life(10, 22).size(0.03F, 0.11F).streak(1.1F).pickFrame().burst(34);
        c.emit("smoke_sand").ramp(SUNA).matte().at(c.pos).sphere(0.3F).dir(c.dir, 60).speed(0.04F, 0.12F).drag(0.88F).life(12, 22).size(0.5F, 1.0F).alpha(0.65F, Curve.HOLD_FADE).burst(4);
    }
}
