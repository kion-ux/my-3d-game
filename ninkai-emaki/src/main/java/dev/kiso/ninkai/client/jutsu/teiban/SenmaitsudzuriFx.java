package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.util.NkId;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static dev.kiso.ninkai.jutsu.pack.teiban.Senmaitsudzuri.*;

/**
 * 封癒術・起爆札千枚綴りの見た目。
 * 題: 綴じ紐でつながった通し番号の札。流れ: 一枚を投げる(4) → 裏から次の札がめくれ、帯が龍のように空を走る → 敵の足もとから螺旋に巻き上がる(16〜42)
 * → 下から順に「ぱたたっ」と札が立ち、敵を囲む爆の字の柱になる(44) → 静まり返る → 鳴らす(56) → 下から一段ずつ炎の踏み板になって昇る(58〜76)
 * → 天辺が筒花火に噴き、焦げた紙片が雪になる → 舞い残った「一」の札が、敵の頭の上で「ぽん」(88)。
 */
public final class SenmaitsudzuriFx {
    private static final FxRamp HI = FxRamp.stops(0F, 0x1A0A0C, 0.18F, 0x5A1416, 0.38F, 0xB8301A, 0.58F, 0xEE6A22, 0.76F, 0xFFAE48, 0.9F, 0xFFE09A, 1F, 0xFFFBE6);
    private static final FxRamp SUSU = FxRamp.stops(0F, 0x0D0A0A, 0.4F, 0x241C1B, 0.75F, 0x50423C, 1F, 0x8E7A6C);
    /** 焼け残りの紙 */
    private static final FxRamp KOGE = FxRamp.stops(0F, 0x1A100C, 0.28F, 0x5A3A22, 0.5F, 0xB8935E, 0.75F, 0xE4CFA2, 1F, 0xF8ECCE);
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x8A7452, 0.5F, 0xD8C49A, 1F, 0xFFF6DE);
    private static final SkyTone YOI = SkyTone.of(0x161830, 0x4A4258, 0xC98A5E).glow(0xF0B070, 0.25F).cloud(0.45F, 0x3A3448, 0xD89A70).land(0xC8A48C, 0.26F, 0.14F);
    private static final Kage HIBANA = Kage.of(0xF3D9A0, 0x1A0C0A, 0xD8401C, 2).then(0x2A0E0C, 0xFFD890, 0xFFFFFF, 1);
    private static final Map<Integer, Obi> IMA = new HashMap<>();

    private SenmaitsudzuriFx() {}

    public static void register() {
        Tuti.oku();
        FxRegistry.register("fuuin/senmaitsudzuri/nageru", c -> {
            if (!(c.entity() instanceof LivingEntity me)) return;
            Obi old = IMA.get(me.getId());
            if (old != null) old.kill();
            IMA.put(me.getId(), FxEngine.add(new Obi(c, me)));
        });
        FxRegistry.register("fuuin/senmaitsudzuri/maku", c -> {
            Obi o = ima(c);
            if (o != null) o.maku(c.target);
        });
        FxRegistry.register("fuuin/senmaitsudzuri/hazeru", c -> {
            Obi o = ima(c);
            if (o != null) o.hazeta = o.t;
        });
        FxRegistry.register("fuuin/senmaitsudzuri/pon", c -> {
            Obi o = ima(c);
            if (o != null) o.saigo = false;
            pon(c, c.target);
        });
    }

    private static Obi ima(FxContext c) {
        return c.entity() == null ? null : IMA.get(c.entity().getId());
    }

    private static final class Obi extends FxNode {
        final FxContext c;
        final LivingEntity me;
        final Entity foe;
        final FxStyle[] fuda = new FxStyle[4];
        final FxStyle ura = FxStyle.texture(NkId.of("textures/jutsu/teiban/tsudzuri.png")).window(0.8F, 0, 1, 1).tint(0xD8CCB4),
            honoo = FxStyle.tile("flame", "noise").uvA(1.4F, 0.6F).scrollA(0, 0.05F).uvB(1.2F, 0.9F).scrollB(0.004F, 0.07F).warp(0.4F).calm(0.45F).ramp(HI).glow(0.20F).bloom(0.4F).edge(0.04F, 0.22F).edgeSoft(0.10F).soft(0.2F),
            nusi = FxStyle.tile("flame", "noise").uvA(5F, 0.8F).scrollA(0.02F, 0.045F).uvB(4F, 1F).warp(0.4F).calm(0.4F).ramp(HI).glow(0.16F).bloom(0.35F).edge(0.02F, 0.34F).edgeSoft(0.12F).soft(0.3F);
        final boolean[] kieta = new boolean[MAISU];
        final float[] itu = new float[MAISU];
        final Vec3[] moto = new Vec3[MAISU];
        final FxPath michi = new FxPath();
        /** 飛ぶ道の点と、そこまでの長さ */
        final Vec3[] ten = new Vec3[33];
        final double[] naga = new double[33];
        final float th0;
        Vec3 te, f, sin, sinO;
        double tobi;
        int t, hazeta = -1;
        boolean makiduita, saigo = true;

        Obi(FxContext c, LivingEntity me) {
            super(-1);
            this.c = c;
            this.me = me;
            foe = c.param(0, -1) < 0 ? null : c.level.getEntity((int) c.param(0, -1));
            sin = sinO = c.target;
            f = c.target.subtract(c.pos).multiply(1, 0, 1);
            f = f.lengthSqr() < 0.01 ? c.dir.multiply(1, 0, 1).normalize() : f.normalize();
            th0 = (float) Math.atan2(-f.x, f.z);
            te = c.pos.add(0, 1.35, 0).add(f.scale(0.6)).add(-f.z * 0.35, 0, f.x * 0.35);
            for (int i = 0; i < 4; i++) fuda[i] = FxStyle.texture(NkId.of("textures/jutsu/teiban/tsudzuri.png")).window((i + 1) * 0.2F, 0, i * 0.2F, 1); // quad は +Z から見ると左右が逆なので、字の側を返しておく
            michiwo();
            butai();
        }

        private void butai() {
            Stage.sky(sin.add(0, 5, 0), 80, YOI, 14, UE - 12, 34).glowAt(() -> sin.add(f.scale(60)).add(0, 8, 0));
            if (!c.mine()) return;
            CutList l = CutList.of(me, JutsuRank.A);
            // 一: 投げた札が画面の横をかすめ、次々めくれて帯になる
            l.cut(17).from(l.me(1.5, 0.9, 3.4)).to(l.me(2.2, 1.4, 4.6)).look(l.me(0, 1.5, 0)).lookTo(l.me(0.4, 2.3, 1.5)).fov(0.10F, 0.24F).roll(-4, 1);
            // 二: 敵の足もとから見上げ、巻き上がる帯と一緒に昇る
            int s = l.side(sin, 5.5, 1, 3);
            Vec3 yoko = new Vec3(-f.z, 0, f.x).scale(s);
            l.cut(TATU + 7 - 17).from(() -> sin.add(yoko.scale(5.6)).add(f.scale(-3.0)).add(0, 0.7, 0)).to(() -> sin.add(yoko.scale(4.6)).add(f.scale(-5.0)).add(0, 2.6, 0)).look(() -> sin.add(0, 1.4, 0)).lookTo(() -> sin.add(0, 3.1, 0)).fov(0.22F, 0.14F).roll(3, -2).free();
            // 三: 術者の肩ごし。静まり返った柱へ、一打
            l.cut(UE + 13 - TATU - 7).from(l.me(1.35, 1.75, -2.3)).to(l.me(1.7, 1.55, -2.9)).look(() -> sin.add(0, 2.2, 0)).lookTo(() -> sin.add(0, 3.1, 0)).fov(-0.06F, 0.10F).roll(0, 1).wipe(Sakuga.Wipe.SUMI, 6, 0x14100F);
            l.gaze(5, 5, () -> basho(kasira(t)), 0.6F).gaze(16, 5, () -> sin.add(0, 1, 0), 0.8F).gaze(24, 18, () -> sin.add(0, 4.4, 0), 0.7F, 3, 0).gaze(TATU + 2, 8, () -> sin.add(0, 1.8, 0), 0.85F, 0, 0).gaze(HAZERU + 1, 16, () -> sin.add(0, 5.4, 0), 0.75F, -3, 0.15F).gaze(UE + 4, 6, () -> sin.add(0, 2.4, 0), 0.6F, 0, 0).gaze(PON + 4, 8, null, 0);
            l.play();
            c.after(TATU + 6, () -> Stage.quiet(NARASU - TATU - 7));
        }

        // -------------------------------------------------------- 道のり

        private float ookisa() {
            return (float) (HANKEI * (1 + 0.30 * (1 - CoreCurve.back(Mth.clamp((t - MAKIOE + 1) / 5F, 0, 1)))));
        }

        private Vec3 uzu(double q, float r) {
            double th = th0 + q / HANKEI;
            return sin.add(Math.cos(th) * r, 0.35 + q / (MAISU * NAGASA) * TAKASA, Math.sin(th) * r);
        }

        /** 手から渦の口までの道を引き直す */
        private void michiwo() {
            Vec3 b = uzu(0, ookisa()), d = b.subtract(te);
            double far = d.length();
            Vec3 v0 = f.scale(far * 1.1).add(0, 2.6 + far * 0.42, 0), v1 = f.scale(far * 0.75).add(0, -far * 0.42 - 1.2, 0);
            for (int i = 0; i < ten.length; i++) {
                double u = i / (ten.length - 1.0), u2 = u * u, u3 = u2 * u;
                ten[i] = te.scale(2 * u3 - 3 * u2 + 1).add(v0.scale(u3 - 2 * u2 + u)).add(b.scale(-2 * u3 + 3 * u2)).add(v1.scale(u3 - u2));
                naga[i] = i == 0 ? 0 : naga[i - 1] + ten[i].distanceTo(ten[i - 1]);
            }
            tobi = naga[ten.length - 1];
        }

        /** 帯の先頭が進んだ長さ */
        private double kasira(float x) {
            if (x < NAGERU) return 0;
            if (x < MAKU) return tobi * (x - NAGERU) / (MAKU - NAGERU);
            return tobi + MAISU * NAGASA * CoreCurve.smooth(0.12F + 0.88F * Mth.clamp((x - MAKU) / (float) (MAKIOE - MAKU), 0, 1));
        }

        private Vec3 basho(double s) {
            if (s >= tobi) return uzu(s - tobi, ookisa());
            int i = 1;
            while (i < naga.length - 1 && naga[i] < s) i++;
            double k = Mth.clamp((s - naga[i - 1]) / Math.max(1.0E-4, naga[i] - naga[i - 1]), 0, 1), en = Math.sin(Math.PI * Mth.clamp(s / tobi, 0, 1));
            Vec3 p = ten[i - 1].lerp(ten[i], k);
            // 龍のうねり
            double n = s * 0.95 - t * 0.55;
            return p.add(-f.z * Math.sin(n) * 0.42 * en, Math.cos(n * 0.8) * 0.34 * en, f.x * Math.sin(n) * 0.42 * en);
        }

        // -------------------------------------------------------- 毎tick

        void maku(Vec3 at) {
            sin = at;
            makiduita = true;
        }

        @Override
        protected void tick() {
            t++;
            sinO = sin;
            if (!makiduita && foe != null && foe.isAlive() && t < MAKU + 4 && foe.position().distanceToSqr(c.target) < 100) sin = sin.lerp(foe.position(), 0.5);
            if (t <= MAKU + 1) michiwo();
            if (hazeta < 0 && t > HAZERU + 8 || t > PON + 60) {
                if (hazeta < 0) otiru();
                kill();
                IMA.remove(me.getId(), this);
                return;
            }
            if (t == NAGERU) c.emit("kaishi").ramp(KAMI).matte().at(te).sphere(0.15F).dir(f, 30).speed(0.12F, 0.3F).drag(0.86F).gravity(0.012F).life(12, 22).size(0.05F, 0.10F).tumble().burst(6);
            if (t > NAGERU && t < MAKIOE) { // 先頭が風を切り、紙がこすれる
                Vec3 h = basho(kasira(t));
                c.emit("wind_streak").ramp(KAMI).glow(0.1F).lit(0.6F).at(h).sphere(0.2F).dir(h.subtract(basho(kasira(t) - 1)), 12).speed(0.10F, 0.2F).drag(0.85F).life(5, 8).size(0.16F, 0.3F).burst(1);
                if (t > MAKU) c.emit("dust_kick").ramp(Tuti.iro(c, sin)).matte().soft(0.4F).at(sin.add(0, 0.1, 0)).ring(2.1F, 0.4F).outward().speed(0.03F, 0.08F).drag(0.88F).life(8, 14).size(0.14F, 0.28F).burst(1);
            }
            if (t == MAKIOE + 3) { // きゅっと締まる
                FxStyle w = FxStyle.brushRing(0.86F, 0.07F).ramp(KAMI).glow(0.1F).lit(0.6F);
                c.draw(8, (d, tt, age) -> {
                    float r = Mth.lerp(CoreCurve.out(tt), 3.4F, 2.0F);
                    d.at(sin.add(0, 0.12, 0)).floor(w.brush(1, 0.2F).erode(0.15F + 0.85F * tt), r, r);
                });
                if (c.mine()) FxScreen.shake(0.18F, 5, sin, 20);
            }
            if (hazeta >= 0) hazeru();
        }

        /** 下から n 枚目が爆ぜる時（hazeta からの tick） */
        private static float toki(int i) {
            return (UE - HAZERU) * (MAISU - 1 - i) / (MAISU - 1F);
        }

        private void hazeru() {
            int a = t - hazeta;
            if (a == 1) {
                FxScreen.shake(0.35F, 20, sin, 26);
                c.emit("dust_ring").ramp(Tuti.iro(c, sin)).matte().soft(0.5F).at(sin.add(0, 0.2, 0)).life(16, 18).size(3.0F, 3.2F).burst(1);
            }
            for (int i = MAISU - 1; i >= 1; i--) {
                if (kieta[i] || toki(i) > a) continue;
                kieta[i] = true;
                itu[i] = t;
                Vec3 p = moto[i] = basho(kasira(t) - i * NAGASA - NAGASA / 2), o = p.subtract(sin.x, p.y, sin.z).normalize();
                c.emit("blast_small").ramp(HI).glow(0.22F).bloom(0.45F).lit(0.2F).soft(0.5F).at(p).dir(o, 20).speed(0.05F, 0.14F).drag(0.84F).life(11, 16).size(0.62F, 0.95F).rotation(-180, 180).burst(1);
                if (i % 2 == 0) c.emit("smoke_poof").ramp(SUSU).matte().soft(0.6F).at(p.add(o.scale(0.3))).dir(o.add(0, 0.5, 0), 25).speed(0.06F, 0.14F).lift(0.012F).drag(0.88F).life(20, 32).size(0.35F, 0.65F).erode(Curve.of(0, 0.1F, 0.4F, 0.3F, 1, 1)).rotation(-40, 40).burst(1);
                c.emit("fire_spark").ramp(HI).glow(0.7F).bloom(0.8F).at(p).dir(o.add(0, 0.3, 0), 45).speed(0.2F, 0.5F).drag(0.88F).gravity(0.02F).life(8, 14).size(0.10F, 0.2F).burst(2);
                kami(p, 1);
            }
            if (a == UE - HAZERU) itadaki();
            // 爆ぜた札の跡は、下から天辺までの螺旋のまま燃え続け、最後は下から順に消える
            int nokoru = UE - HAZERU + 12;
            if (a < nokoru) for (int i = 1; i < MAISU; i++) {
                if (moto[i] == null || (t + i) % 4 != 0 || t - itu[i] < 5 || a > nokoru - 9F * i / MAISU) continue;
                c.emit("fire_tongue").ramp(HI).glow(0.24F).bloom(0.4F).at(moto[i]).sphere(0.18F).dir(new Vec3(0, 1, 0), 16).speed(0.05F, 0.12F).drag(0.9F).life(7, 12).size(0.24F, 0.44F).erode(Curve.of(0, 0, 0.45F, 0.2F, 1, 1)).burst(1);
            }
            if (a > 6 && a < UE - HAZERU + 14 && a % 2 == 0) kami(sin.add(c.rand(-1.6F, 1.6F), c.rand(2.5F, 7F), c.rand(-1.6F, 1.6F)), 2);
        }

        /** 焼け残りの紙片。雪のように、揺れながら降る */
        private void kami(Vec3 p, int n) {
            c.emit("kaishi").ramp(KOGE).matte().at(p).sphere(0.4F).outward().lift(0.09F).speed(0.05F, 0.22F).drag(0.93F).gravity(0.0036F).turbulence(0.014F, 0.45F).life(60, 110).size(0.05F, 0.13F).tumble().erode(Curve.of(0, 0.12F, 0.7F, 0.2F, 1, 1)).burst(n);
        }

        /** 天辺が筒花火のように噴く */
        private void itadaki() {
            Vec3 p = sin.add(0, TAKASA + 0.4, 0);
            if (c.mine()) {
                Stage.kage(HIBANA, () -> sin.add(0, 3, 0));
                c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 5, 6, 0x1C0E0C, 0xF2D8A4));
            }
            Stage.shine(() -> sin.add(0, 3, 0), 22, 0xFFB060, 1.0F, 1, 4, 16);
            FxScreen.shake(0.7F, 14, sin, 28);
            c.draw(12, (d, tt, age) -> d.warpRing(sin.add(0, 2.4, 0), 7, 0.15F + 0.75F * CoreCurve.out(tt), 0.15F, 0.65F * (1 - tt)));
            c.emit("fire_spark").ramp(HI).glow(0.75F).bloom(0.9F).at(p).sphere(0.3F).dir(new Vec3(0, 1, 0), 24).speed(0.4F, 1.0F).drag(0.93F).gravity(0.045F).life(20, 36).size(0.14F, 0.30F).burst(34);
            c.emit("fire_tongue").ramp(HI).glow(0.25F).bloom(0.45F).at(p.add(0, -0.6, 0)).ring(1.7F, 0.3F).dir(new Vec3(0, 1, 0), 8).speed(0.35F, 0.7F).drag(0.86F).life(9, 15).size(0.26F, 0.5F).erode(Curve.of(0, 0, 0.4F, 0.15F, 1, 1)).burst(12);
            c.decal(FxStyle.sprite("ink_blot").ramp(FxRamp.INK).glow(0).bloom(0).lit(1).alpha(0.75F).frame(15.9F), sin, 3.6F, c.rand(0, 360), 130);
            kami(p, 10);
        }

        /** 鳴らせなかった帯は、綴じ紐がほどけて散る */
        private void otiru() {
            for (int i = 0; i < MAISU; i += 2) {
                double s = kasira(t) - i * NAGASA;
                if (s > 0) c.emit("kaishi").ramp(KAMI).matte().at(basho(s)).sphere(0.2F).outward().speed(0.02F, 0.08F).drag(0.93F).gravity(0.008F).turbulence(0.01F, 0.5F).life(30, 60).size(0.12F, 0.24F).tumble().burst(1);
            }
        }

        // -------------------------------------------------------- 描く

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), a = t + p;
            if (a < NAGERU) return;
            double head = kasira(a);
            for (int i = 0; i < MAISU; i++) {
                if (kieta[i]) continue;
                double s = head - i * NAGASA - NAGASA / 2;
                if (s < 0) break; // まだ手の中の束
                if (i == 0 && hazeta >= 0 && t - hazeta >= UE - HAZERU) {
                    if (saigo) nokori(d, a);
                    continue;
                }
                float kuru = hazeta < 0 ? 0 : Mth.clamp(1 - (toki(i) - (a - hazeta)) / 2.2F, 0, 1);
                ichimai(d, i, s, a, kuru);
            }
            if (hazeta >= 0) fumiita(d, a);
        }

        private void ichimai(FxDraw d, int i, double s, float a, float kuru) {
            Vec3 at = basho(s), tan = basho(s + 0.2).subtract(basho(s - 0.2)).normalize();
            Vec3 yoko = new Vec3(-tan.z, 0, tan.x), ue = tan.cross(yoko.lengthSqr() < 1.0E-3 ? new Vec3(1, 0, 0) : yoko.normalize());
            if (ue.y < 0) ue = ue.scale(-1);
            float maki = CoreCurve.smooth(Mth.clamp((float) (s - tobi + 3) / 3.5F, 0, 1));
            Vec3 soto = at.subtract(sin).multiply(1, 0, 1).normalize(), n = ue.scale(1 - maki).add(soto.scale(maki)).normalize();
            Vec3 w = tan.cross(n).normalize();
            n = w.cross(tan).normalize();
            Matrix4f m = d.at(at).matrix();
            m.mul(new Matrix4f((float) w.x, (float) w.y, (float) w.z, 0, (float) tan.x, (float) tan.y, (float) tan.z, 0, (float) n.x, (float) n.y, (float) n.z, 0, 0, 0, 0, 1));
            if (maki < 1) d.rotY((1 - maki) * 46 * Mth.sin((float) s * 0.42F - a * 0.2F)); // 走る間は、帯ごとゆるくねじれる
            // 手もとでは蛇腹に畳まれた束から、裏返りながら抜けてくる
            float oru = Mth.clamp((float) (1 - s / 2.6), 0, 1);
            if (oru > 0) d.rotX((i % 2 == 0 ? 1 : -1) * 150 * oru).scale(1 - 0.35F * oru);
            // 下から順に、ぱたたっと立つ
            float tatu = Mth.clamp((a - TATU - 5F * (MAISU - 1 - i) / (MAISU - 1F)) / 2.4F, 0, 1);
            float kaku = 90 * CoreCurve.back(tatu);
            if (tatu > 0) d.rotZ(kaku).rotY(tatu < 1 ? Mth.sin(tatu * Mth.PI) * 70 : 0);
            else d.rotX(5 * Mth.sin(a * 0.9F + i * 1.7F));
            if (kuru > 0) d.scale(1 + 0.18F * kuru);
            FxStyle o = fuda[i == 0 ? 0 : i % 4];
            o.tint(kuru > 0 ? iro(kuru) : 0xFFFFFF).glow(0.75F * kuru).bloom(0.7F * kuru);
            d.quad(o, 0.295F, 0.59F).move(0, 0, -0.012F).quad(ura, 0.27F, 0.56F);
        }

        /** 火が回る: 紙の色 → 橙 → 白 */
        private static int iro(float k) {
            int g = Math.round(Mth.lerp(k, 255, 190)), b = Math.round(Mth.lerp(k, 255, 96));
            return 0xFF0000 | g << 8 | b;
        }

        /** 爆ぜた札の跡に残る、炎の踏み板。下から昇り、下から消える */
        private void fumiita(FxDraw d, float a) {
            michi.clear();
            double head = kasira(a);
            for (int i = MAISU - 1; i >= 1; i--) {
                if (!kieta[i]) break;
                float x = a - itu[i], ato = CoreCurve.smooth((a - hazeta - (UE - HAZERU) - 1 - 4F * (MAISU - 1 - i) / (MAISU - 1F)) / 10F);
                if (ato >= 1) continue;
                double s = head - i * NAGASA - NAGASA / 2;
                Vec3 at = basho(s);
                float hiraku = CoreCurve.back(Mth.clamp(x / 4F, 0, 1)), er = Math.max(0.42F * CoreCurve.smooth((x - 5) / 12F), ato);
                michi.add(at.x, at.y + 0.12, at.z, 0.52F * (1 - 0.5F * er), 1 - er);
                if (i % 2 != 0) continue;
                Vec3 o = at.subtract(sin).multiply(1, 0, 1).normalize();
                d.at(at.x, at.y - 0.1, at.z).face(o).move(0, 0, -0.15F).rotX(-90 + 8).quad(honoo.erode(0.10F + 0.9F * er).heat(1.1F - 0.4F * er), 0.62F * hiraku, 0.95F * hiraku);
            }
            if (michi.size() > 1) d.ribbon(nusi.erode(0.12F), michi);
        }

        /** 生き残った「一」の札。木の葉のように舞い降りる */
        private void nokori(FxDraw d, float a) {
            float k = Mth.clamp((a - hazeta - (UE - HAZERU)) / (PON - UE), 0, 1);
            Vec3 ue = sin.add(0, TAKASA + 1.4 + 1.2 * Math.sin(Math.min(1, k * 2.2) * Math.PI * 0.5), 0), sita = foe != null && foe.isAlive() ? foe.getPosition(d.partial()).add(0, foe.getBbHeight() + 0.5, 0) : sin.add(0, 1.2, 0);
            float o = (float) Math.pow(k, 1.6), yure = Mth.sin(k * 11);
            Vec3 at = ue.lerp(sita, o).add(-f.z * yure * 0.55 * (1 - k), 0, f.x * yure * 0.55 * (1 - k));
            FxStyle s = fuda[0].tint(0xFFFFFF).glow(0.1F).bloom(0);
            d.at(at).face(f.scale(-1)).rotZ(28 * yure).rotX(-30 + 20 * Mth.cos(k * 11)).quad(s, 0.295F, 0.59F).move(0, 0, -0.012F).quad(ura, 0.27F, 0.56F);
        }
    }

    // ------------------------------------------------------------ 最後の一枚

    private static void pon(FxContext c, Vec3 at) {
        FxStyle w = FxStyle.brushRing(0.86F, 0.09F).ramp(KAMI).glow(0.15F).lit(0.5F);
        c.draw(9, (d, t, age) -> d.at(at).faceCamera().quad(w.brush(1, 0.3F).erode(0.1F + 0.9F * t), 0.3F + 1.0F * CoreCurve.out(t), 0.3F + 1.0F * CoreCurve.out(t)));
        c.emit("blast_small").ramp(HI).glow(0.25F).bloom(0.4F).lit(0.2F).soft(0.3F).at(at).life(13, 14).size(0.7F, 0.75F).burst(1);
        c.emit("smoke_poof_small").ramp(SUSU).matte().soft(0.4F).at(at).sphere(0.2F).outward().speed(0.03F, 0.08F).lift(0.02F).drag(0.88F).life(14, 22).size(0.2F, 0.4F).erode(Curve.of(0, 0.1F, 1, 1)).burst(5);
        c.emit("kaishi").ramp(KOGE).matte().at(at).sphere(0.1F).outward().lift(0.08F).speed(0.06F, 0.14F).drag(0.92F).gravity(0.004F).turbulence(0.012F, 0.4F).life(40, 70).size(0.05F, 0.11F).tumble().burst(7);
    }
}
