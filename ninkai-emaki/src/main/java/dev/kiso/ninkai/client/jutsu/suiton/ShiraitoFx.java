package dev.kiso.ninkai.client.jutsu.suiton;

import static dev.kiso.ninkai.jutsu.pack.suiton.Shiraito.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 光の当たった所だけ見える、髪ほどの水の糸。千本。
 * 流れ: 両手を開くと糸が音もなく飛んで宙に張られる(1-9) → 静けさ。見る向きが変わるたび、別の糸が光る → 雫が一つ、糸を伝って指へ(15-30) → 指を閉じる。糸が残らず張りつめ(36)、敵を抜けて引かれ、切り分けられた景色が線に沿ってずれる → ずれが戻り、糸は水に戻って、滝の白糸のように落ちる(47-)
 * 見せ場: 影絵の一瞬のあと、白い線で切り分けられた景色が、音もなく滑る一枚。
 */
final class ShiraitoFx {
    /** 糸の色。陰は藍鼠、光れば白 */
    private static final FxRamp ITO = FxRamp.stops(0F, 0x1B2F4C, 0.3F, 0x5D86AE, 0.6F, 0xC6E2F2, 0.85F, 0xF6FCFF, 1F, 0xFFFFFF);
    private static final FxRamp TSUYU = FxRamp.stops(0F, 0x0C2A4A, 0.3F, 0x2F78A6, 0.55F, 0x8CCDE2, 0.8F, 0xE9F9FC, 1F, 0xFFFFFF);
    /** 墨を引いたような宵 */
    private static final SkyTone YOI = SkyTone.of(0x070B18, 0x182742, 0x55718C).cloud(0.55F, 0x0D1424, 0x6E8CA6).glow(0xC9DDEA, 0.30F).land(0x7F93B0, 0.62F, 0.34F).dim(0.42F).haze(0.10F);
    private static final Kage KAGE = Kage.of(0x9DB9CC, 0x03060E, 0xF7FCFF, 3);
    /** 糸に当たる光の来る方（術者から見て左奥の上） */
    private static final float SUN_F = 0.45F, SUN_S = 0.42F, SUN_Y = 0.79F;

    private static final List<Ito> NOW = new ArrayList<>();

    private ShiraitoFx() {}

    static void register() {
        Kire.init();
        FxRegistry.register("suiton/shiraito/call", ShiraitoFx::call);
        FxRegistry.register("suiton/shiraito/kire", ShiraitoFx::kire);
        FxRegistry.registerEntity("suiton/shiraito/ito", (JutsuZone e) -> new Ito(e));
    }

    @Nullable
    private static Ito near(Vec3 p) {
        NOW.removeIf(i -> i.gone());
        for (Ito i : NOW) if (i.at.distanceToSqr(p) < 4) return i;
        return null;
    }

    private static void call(FxContext c) {
        Vec3 at = c.target, f = c.dir, s = new Vec3(f.z, 0, -f.x);
        Stage.sky(at, 80, YOI, 6, 42, 20).glowAt(at.add(f.scale(60)).add(s.scale(30)).add(0, 40, 0));
        Stage.shine(() -> at.add(f.scale(16)).add(s.scale(14)).add(0, 18, 0), 60, 0xDCEBF5, 0.7F, 6, 44, 16);
        if (!(c.entity() instanceof LivingEntity e)) return;
        Bosom.keep(e, END + 8);
        if (c.mine()) {
            c.after(HIKU - 5, () -> Stage.hush(5));
            c.after(HIKU, () -> Stage.kage(KAGE, () -> at.add(0, 1.2, 0)));
            c.after(HIKU + 4, () -> Sakuga.hold(3, 0.03F));
        }
        double far = at.subtract(e.position()).horizontalDistance();
        CutList cuts = CutList.of(e, JutsuRank.A);
        // 一: 低い正面。開いた手から、糸が目の横をかすめて飛ぶ
        cuts.cut(16).from(cuts.me(-1.5, 0.85, 3.3)).to(cuts.me(-1.1, 0.7, 2.6)).look(cuts.me(0.1, 1.35, 0)).roll(-4, -1).fov(0.0F, 0.06F);
        // 二: 糸の間から術者へ。雫といっしょに糸を伝っていく
        int k = cuts.side(at.add(0, 2, 0), 5, 2, 0);
        double go = Math.max(2.4, far - 2.4);
        cuts.cut(20).from(CutList.at(at.add(s.scale(1.7 * k)).add(f.scale(2.6)).add(0, 1.9, 0))).to(CutList.at(at.subtract(f.scale(go)).add(s.scale(0.85 * k)).add(0, 1.55, 0))).look(cuts.me(0.1, 1.3, 0)).lookTo(cuts.me(0.15, 1.25, 0.2)).fov(0.12F, -0.02F).roll(3, 0).free();
        // 三: 引き絞る。切り分けられた景色と、落ちる白糸
        int q = cuts.side(at.add(0, 2, 0), 14, 5, 5);
        cuts.cut(38).from(CutList.at(at.add(s.scale(11.5 * q)).subtract(f.scale(6.5)).add(0, 3.4, 0))).to(CutList.at(at.add(s.scale(13.5 * q)).subtract(f.scale(8)).add(0, 4.6, 0))).look(CutList.at(at.add(0, 2.2, 0))).lookTo(CutList.at(at.add(0, 2.6, 0))).fov(0.02F, 0.0F).roll(-3, 0).free().wipe(Sakuga.Wipe.HARAI, 5, 0xDDEBF4);
        cuts.gaze(3, 8, CutList.at(at.add(0, 4.2, 0)), 0.45F, 0, 0.12F).gaze(SHIZUKU, 14, () -> {
            Ito i = near(at);
            return i == null ? at : i.drop;
        }, 0.7F, 0, -0.10F).gaze(HIKU - 3, 4, CutList.at(at.add(0, 1.3, 0)), 0.85F, 5, -0.18F).gaze(HIKU + 3, 6, CutList.at(at.add(0, 2.0, 0)), 0.6F, -3, 0.12F).gaze(OCHIRU + 4, 12, null, 0);
        cuts.out(10).play();
    }

    // ------------------------------------------------------------ 体を抜ける白い線

    private static void kire(FxContext c) {
        Entity t = c.entity();
        if (t == null) return;
        int n = Math.round(c.param(0, 8));
        float w = t.getBbWidth(), h = t.getBbHeight();
        float[] r = new float[n * 5];
        for (int i = 0; i < r.length; i++) r[i] = c.random.nextFloat();
        FxStyle line = FxStyle.strip().ramp(ITO).heat(1.4F).glow(0.75F).bloom(0.25F).edge(0.42F, 0).soft(0).bias(0.6F);
        float step = n > 8 ? 0.36F : 1;
        c.draw((int) (n * step) + 9, (d, tt, age) -> {
            Vec3 o = t.getPosition(d.partial()).add(0, h * 0.5, 0);
            for (int i = 0; i < n; i++) {
                float k = (age - i * step) / 7F;
                if (k <= 0 || k >= 1) continue;
                float yaw = r[i * 5] * Mth.PI, tilt = (r[i * 5 + 1] - 0.5F) * 2.2F, len = (0.8F + 0.9F * r[i * 5 + 2]) * Math.max(1, h * 0.7F), y = (r[i * 5 + 3] - 0.5F) * h * 0.85F, off = (r[i * 5 + 4] - 0.5F) * w;
                Vec3 u = new Vec3(Mth.cos(yaw) * Mth.cos(tilt), Mth.sin(tilt), Mth.sin(yaw) * Mth.cos(tilt)), m = o.add(-Mth.sin(yaw) * off, y, Mth.cos(yaw) * off);
                float run = CoreCurve.out(k * 3.2F);
                d.beam(line.erode(CoreCurve.smooth((k - 0.35F) / 0.65F)), m.subtract(u.scale(len)), m.add(u.scale(len * (2 * run - 1))), 0.030F * (1 - 0.6F * k));
            }
        });
        Mizu.drops(c, 0.035F).ramp(TSUYU).at(t.position().add(0, h * 0.5, 0)).box(w * 0.5F, h * 0.4F, w * 0.5F).speed(0.05F, 0.22F).life(8, 16).burst(n > 8 ? 26 : 5);
    }

    // ------------------------------------------------------------ 糸

    /** 糸一本。両端（中心から）、張られる tick、揺れの種 */
    private record Suji(Vec3 a, Vec3 b, float born, float seed) {}

    /** 落ちる水の一筋 */
    private record Shizuku(float x, float z, float y, float at) {}

    private static final class Ito extends BodyFx<JutsuZone> {
        final Vec3 at, f, s;
        private final List<Suji> suji = new ArrayList<>();
        private final List<Vec3> te = new ArrayList<>();
        private final List<Shizuku> taki = new ArrayList<>();
        private final Suji[] kiru = new Suji[6];
        private final FxStyle ito = FxStyle.strip().ramp(ITO).glow(0.55F).bloom(0.10F).edge(0, 0).soft(0), hikari = FxStyle.strip().ramp(ITO).heat(1.5F).glow(0.9F).bloom(0.4F).edge(0.3F, 0).soft(0);
        private final FxStyle tama = FxStyle.glow().ramp(ITO).glow(0.9F).bloom(0.3F).soft(0), shizuku = Mizu.body(1.4F, 1, 0.02F, 0.01F).ramp(TSUYU).heat(1.25F).fresnel(0.7F, 0.45F), kage = FxStyle.flare().ramp(ITO).glow(1).bloom(0.5F).soft(0);
        private final FxStyle ochi = FxStyle.strip().ramp(ITO).glow(0.42F).bloom(0.08F).edge(0.25F, 0).soft(0.1F);
        Vec3 drop;

        Ito(JutsuZone e) {
            super(e);
            at = e.position();
            Entity o = e.getOwner();
            Vec3 d = o == null ? new Vec3(0, 0, 1) : at.subtract(o.position()).multiply(1, 0, 1);
            f = d.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : d.normalize();
            s = new Vec3(f.z, 0, -f.x);
            drop = at.add(f.scale(6)).add(0, 4, 0);
            Random r = new Random(e.seed());
            for (int i = 0; i < 104; i++) {
                Vec3 m = new Vec3(r.nextGaussian() * 2.7, 0.5 + 3.8 * r.nextFloat(), r.nextGaussian() * 2.7);
                double yaw = r.nextFloat() * Math.PI, tilt = (r.nextFloat() - 0.5) * (i % 3 == 0 ? 2.6 : 1.3);
                Vec3 u = new Vec3(Math.cos(yaw) * Math.cos(tilt), Math.sin(tilt), Math.sin(yaw) * Math.cos(tilt));
                Vec3 a = m.subtract(u.scale(reach(m, u.scale(-1)))), b = m.add(u.scale(reach(m, u)));
                // 術者の側の端から伸びる
                if (a.dot(f) > b.dot(f)) {
                    Vec3 q = a;
                    a = b;
                    b = q;
                }
                suji.add(new Suji(a, b, 1.0F + 5.5F * (float) (a.dot(f) + R) / (2 * R) + 2 * r.nextFloat(), r.nextFloat() * 6.28F));
            }
            for (int i = 0; i < 22; i++) {
                double yaw = (r.nextFloat() - 0.5) * 2.6;
                te.add(f.scale(-Math.cos(yaw) * R).add(s.scale(Math.sin(yaw) * R)).add(0, 0.4 + 6.4 * r.nextFloat(), 0));
            }
            for (int i = 0; i < 150; i++) {
                Suji j = suji.get(r.nextInt(suji.size()));
                Vec3 q = i % 3 == 0 ? j.b : j.a.lerp(j.b, r.nextFloat());
                taki.add(new Shizuku((float) q.x, (float) q.z, (float) Math.max(1.6, q.y + 0.6), OCHIRU - 4 + 9 * r.nextFloat()));
            }
            // 景色を切る六本。画面で交わる角度がすべて違うように選ぶ
            double[] tilt = {0.32, -0.62, 0.95, -0.16, -1.12, 0.62}, high = {1.5, 2.4, 2.0, 0.8, 2.6, 3.4};
            for (int i = 0; i < 6; i++) {
                double yaw = i * 0.55 - 1.2;
                Vec3 u = s.scale(Math.cos(yaw) * Math.cos(tilt[i])).add(f.scale(Math.sin(yaw) * Math.cos(tilt[i]))).add(0, Math.sin(tilt[i]), 0), m = s.scale((r.nextFloat() - 0.5) * 3).add(0, high[i], 0);
                kiru[i] = new Suji(m.subtract(u.scale(10)), m.add(u.scale(10)), 0, i);
            }
            NOW.removeIf(Ito::gone);
            NOW.add(this);
        }

        boolean gone() {
            return e.isRemoved();
        }

        /** m から u の向きに、糸の間の端か地面までの長さ */
        private static double reach(Vec3 m, Vec3 u) {
            double a = u.x * u.x + u.z * u.z, b = m.x * u.x + m.z * u.z, c0 = m.x * m.x + m.z * m.z - R * R, t = a < 1.0E-4 ? 99 : (-b + Math.sqrt(Math.max(0, b * b - a * c0))) / a;
            if (u.y < -1.0E-3) t = Math.min(t, (0.04 - m.y) / u.y);
            if (u.y > 1.0E-3) t = Math.min(t, (HIGH - m.y) / u.y);
            return Math.max(0.5, t);
        }

        private Vec3 hand(boolean right, float partial) {
            Entity o = e.getOwner();
            if (o == null) return at.subtract(f.scale(8)).add(0, 1.3, 0);
            FxPose p = new FxPose();
            FxAnchor.bone(o, right ? "hand_r" : "hand_l").resolve(partial, p);
            if (!p.view) return p.pos();
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            var l = cam.getLookVector();
            var up = cam.getUpVector();
            var lf = cam.getLeftVector();
            return cam.getPosition().add(new Vec3(l).scale(-p.z)).add(new Vec3(up).scale(p.y)).add(new Vec3(lf).scale(-p.x));
        }

        @Override
        protected void update() {
            float a = age;
            if (e.ending()) return;
            if (age == TODOKU) {
                Vec3 h = hand(true, 1);
                c.draw(8, (d, t, y) -> d.at(h).faceCamera().quad(FxStyle.ring(0.15F + 0.75F * CoreCurve.out(t), 0.03F * (1 - t)).ramp(ITO).glow(0.9F).erode(t * 0.8F).soft(0), 0.7F, 0.7F));
                Mizu.drops(c, 0.03F).ramp(TSUYU).at(h).sphere(0.04F).upward(60).speed(0.05F, 0.14F).life(8, 14).burst(9);
            }
            if (age == HIKU) {
                FxScreen.shake(0.9F, 10, at, 34);
                for (int i = 0; i < 40; i++) {
                    Suji j = suji.get(c.random.nextInt(suji.size()));
                    Mizu.drops(c, 0.035F).ramp(TSUYU).at(at.add(j.a.lerp(j.b, c.random.nextFloat()))).sphere(0.1F).speed(0.04F, 0.2F).life(10, 20).burst(3);
                }
            }
            if (age == HIKU + 4 || age == HIKU + 8) FxScreen.shake(0.4F, 6, at, 34);
            if (a >= OCHIRU + 2 && a < OCHIRU + 22) {
                for (Shizuku q : taki) {
                    float t = (float) Math.sqrt((q.y) / 0.040F) + q.at;
                    if (age != Math.round(t)) continue;
                    Vec3 g = ground(q);
                    c.emit("water_ripple").ramp(Mizu.SHIZUKU).glow(0.05F).lit(0.4F).at(g.add(0, 0.05, 0)).flat().speed(0, 0).life(12, 20).size(0.20F, 0.44F).alpha(0.8F, Curve.of(0, 1, 0.6F, 0.8F, 1, 0)).burst(1);
                    if (c.random.nextInt(3) == 0) Mizu.drops(c, 0.03F).ramp(TSUYU).at(g.add(0, 0.08, 0)).sphere(0.05F).upward(40).speed(0.08F, 0.18F).life(7, 12).burst(3);
                }
                if (age == OCHIRU + 6) for (int i = 0; i < 4; i++) Mizu.wet(c, at.add(c.rand(-4, 4), 0.05, c.rand(-4, 4)), Mizu.UP, 3.2F, 260);
            }
        }

        private Vec3 ground(Shizuku q) {
            double x = at.x + q.x, z = at.z + q.z;
            return new Vec3(x, c.ground(R + 1).height(x, z), z);
        }

        // ---- 描く

        private Vec3 cam, sun;
        private float a, sweep;

        /** そこの糸が、今この目に光って見える強さ。糸と、光・目の真ん中の向きが直角に近い時だけ光る */
        private float shine(Vec3 p, Vec3 u) {
            Vec3 v = cam.subtract(p), h = v.normalize().add(sun).normalize();
            double k = u.dot(h);
            float spec = (float) Math.pow(Math.max(0, 1 - k * k), 46);
            double g = (p.x - at.x) * f.x + (p.z - at.z) * f.z + 0.5 * ((p.x - at.x) * s.x + (p.z - at.z) * s.z) + 0.6 * (p.y - at.y - 3) - sweep;
            return Math.min(1, 0.045F + 0.72F * spec + 0.62F * (float) Math.exp(-g * g * 0.42));
        }

        private void line(FxDraw d, FxStyle st, Vec3 a0, Vec3 b0, float seed, float taut, float power, float fat) {
            Vec3 u = b0.subtract(a0);
            double len = u.length();
            if (len < 0.05) return;
            u = u.scale(1 / len);
            int n = Math.max(3, Math.min(9, (int) (len * 0.7)));
            FxPath p = new FxPath();
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n;
                Vec3 q = a0.lerp(b0, t);
                float slack = (1 - taut) * Mth.sin(t * Mth.PI), hum = taut * 0.05F * Mth.sin(t * Mth.PI) * Mth.sin(a * 2.6F + seed * 5) * power;
                q = q.add(0, -0.10 * slack - 0.02 * slack * Mth.sin(a * 0.35F + seed) + hum, 0);
                float dist = (float) q.distanceTo(cam), w = Math.max(0.0085F, dist * 0.00115F) * fat, al = Math.min(1, Math.max(shine(q, u), power));
                p.add(q.x, q.y, q.z, w, al * Mth.clamp((dist - 0.25F) / 0.5F, 0, 1));
            }
            d.ribbon(st, p);
        }

        @Override
        public void render(FxDraw d, float partial) {
            a = age + partial;
            cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            sun = f.scale(SUN_F).add(s.scale(SUN_S)).add(0, SUN_Y, 0).normalize();
            sweep = a < 22 ? Mth.lerp((a - 6) / 15F, -R - 3, R + 4) : Mth.lerp((a - 23) / 12F, R + 4, -R - 3);
            float pull = (a - HIKU) / 3.2F, gone = CoreCurve.smooth((a - HIKU - 4) / 7F);
            if (gone < 1) {
                float taut = CoreCurve.smooth((a - HIKU + 7) / 6F), power = pull < 0 ? 0.10F * taut : 1;
                FxStyle st = pull < 0 ? ito : ito.copy().heat(1.4F).glow(0.75F).bloom(0.25F).erode(gone);
                for (Suji j : suji) {
                    float g = CoreCurve.out((a - j.born) / 3.4F);
                    if (g <= 0) continue;
                    Vec3 x = j.a, y = j.a.lerp(j.b, g);
                    if (pull > 0) {
                        // 引かれた糸は、真ん中へ向かって敵の体を抜ける
                        Vec3 m = j.a.lerp(j.b, 0.5), off = new Vec3(m.x, (m.y - 1.2) * 0.8, m.z).scale(-1.25 * CoreCurve.out(pull));
                        x = x.add(off);
                        y = y.add(off);
                    }
                    line(d, st, at.add(x), at.add(y), j.seed, taut, power * (g < 1 ? 1 : 1), pull > 0 ? 1.5F : 1);
                    if (g < 1) d.billboard(tama.alpha(0.8F * (1 - g)), at.add(y), 0.07F, 0);
                }
                // 手と糸の間をつなぐ糸
                for (int i = 0; i < te.size(); i++) {
                    float g = CoreCurve.out((a - 0.6F - i * 0.10F) / 2.4F);
                    if (g <= 0) continue;
                    Vec3 h = hand(i % 2 == 0, partial), q = at.add(te.get(i));
                    if (pull > 0) q = q.lerp(h, 0.35 * CoreCurve.out(pull));
                    line(d, st, h, h.lerp(q, g), i * 1.7F, taut, Math.max(power, a < 8 ? 0.55F : 0.12F), 1);
                }
                // 糸に結んだ露
                if (a > 8 && pull < 0.4F)
                    for (int i = 0; i < 84; i++) {
                        Suji j = suji.get(i);
                        float u = 0.5F + 0.42F * Mth.sin(i * 2.399F);
                        Vec3 q = at.add(j.a.lerp(j.b, u)).add(0, -0.10 * (1 - taut) * Mth.sin(u * Mth.PI) - 0.02, 0);
                        float b = Math.min(1, shine(q, new Vec3(0, 1, 0)) * 0.6F + 0.25F + 0.3F * Mth.sin(a * 0.4F + i));
                        d.billboard(tama.alpha(b * Math.min(1, (a - 8) / 5F)), q, 0.034F + 0.02F * (i % 3), 0);
                    }
            }
            // 雫: 奥から敵の肩ごしに、糸を伝って指へ
            Vec3 h = hand(true, partial), from = at.add(f.scale(6.5)).add(s.scale(1.2)).add(0, 4.4, 0), mid = at.add(0, 2.35, 0).add(s.scale(0.35));
            if (a > SHIZUKU - 4 && a < HIKU + 2) {
                float k = CoreCurve.clamp((a - SHIZUKU) / (TODOKU - SHIZUKU)), e1 = k * k * (3 - 2 * k) * 0.6F + 0.4F * k * k;
                line(d, ito, from, mid, 2, 1, 0.30F, 1.3F);
                line(d, ito, mid, h, 3, 1, 0.30F, 1.3F);
                drop = path(from, mid, h, e1);
                if (k > 0 && k < 1) {
                    Vec3 back = path(from, mid, h, Math.max(0, e1 - 0.10F));
                    d.beam(hikari, back, drop, 0.030F);
                    d.at(drop.add(0, -0.07, 0)).sphere(shizuku, 0.135F + 0.012F * Mth.sin(a * 1.7F));
                    d.billboard(kage.alpha(0.75F), drop.add(0, 0.02, 0), 0.34F, a * 4);
                    d.light(drop, 4, 0xDDF0FF, 0.7F);
                }
            }
            // 切り分けられた景色
            if (a > HIKU && a < HIKU + 17)
                for (int i = 0; i < 6; i++) {
                    float t = a - HIKU - 0.7F * i, slide = CoreCurve.out(t / 4F) * (1 - CoreCurve.smooth((a - HIKU - 11) / 5F));
                    if (t > 0) Kire.cut(at.add(kiru[i].a), at.add(kiru[i].b), (i % 2 == 0 ? 0.42F : -0.36F) * slide, 0.9F * (1 - CoreCurve.smooth((t - 2) / 9F)));
                }
            // 糸は水に戻って、まっすぐ落ちる
            if (a > OCHIRU - 4)
                for (Shizuku q : taki) {
                    float t = a - q.at;
                    if (t < -3) continue;
                    double g = ground(q).y, y = at.y + q.y - (t > 0 ? 0.040 * t * t : 0);
                    double len = 0.35 + (t > 0 ? 0.16 * t : 0);
                    if (y - g < -len) continue;
                    double lo = Math.max(g, y - len * 0.5);
                    Vec3 o = new Vec3(at.x + q.x, 0, at.z + q.z);
                    float dist = (float) Math.sqrt(o.add(0, y, 0).distanceToSqr(cam));
                    d.beam(ochi.alpha(Math.min(1, (t + 3) / 3F) * 0.9F), o.add(0, lo, 0), o.add(0, Math.max(lo + 0.02, y + len), 0), Math.max(0.012F, dist * 0.0013F));
                }
        }

        private static Vec3 path(Vec3 a, Vec3 m, Vec3 b, float t) {
            double x = a.distanceTo(m), y = m.distanceTo(b), k = x / (x + y);
            return t < k ? a.lerp(m, t / k) : m.lerp(b, (t - k) / (1 - k));
        }
    }
}
