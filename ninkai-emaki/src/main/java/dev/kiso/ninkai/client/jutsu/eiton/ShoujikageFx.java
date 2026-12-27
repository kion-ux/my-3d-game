package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Shoujikage.*;

import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.fx.CutGuard;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * 障子影の見た目。
 * 四面の障子に、中の灯が人の姿を映す。影は、その時その場の本人たちの姿（FxCapture）を紙の上へ押し倒した物で、紙と組子の間に挟まる。
 * どの面の外から見ても同じ芝居に見えるよう、舞台の左右は面ごとに決める（x: 外から見て右が正、中央 0）。
 */
final class ShoujikageFx {
    private static final SkyTone YOI = SkyTone.of(0x0A0F2A, 0x232650, 0x5A4058).cloud(0.55F, 0x11132C, 0x4A3A5C).glow(0xE8A070, 0.18F).land(0x7C86B8, 0.55F, 0.10F).dim(0.52F), KURA = SkyTone.of(0x04050E, 0x080A18, 0x10101E).cloud(0.4F, 0x04040A, 0x10101C).glow(0, 0F).land(0x4A4E70, 0.8F, 0.05F).dim(0.82F);
    /** 灯の透けた紙 / 消えた紙 / 紙に映る影 */
    private static final FxRamp AKARI = FxRamp.stops(0F, 0x6A2C10, 0.30F, 0xC06A26, 0.55F, 0xF2AE52, 0.78F, 0xFFDC92, 1F, 0xFFF8DC), KAMI = FxRamp.stops(0F, 0x4A4C5A, 0.5F, 0x9A9AA2, 1F, 0xDAD8D2), KAGE = FxRamp.stops(0F, 0x140806, 0.6F, 0x1E0D08, 1F, 0x321810), KIRI = FxRamp.stops(0F, 0x7A3A18, 0.34F, 0xD89A54, 0.62F, 0xFFE0A0, 0.8F, 0xFFF6D8, 1F, 0xFFFFFF);
    private static final FxRamp SEN = FxRamp.stops(0F, 0x0A0812, 0.5F, 0x5A3AA8, 0.8F, 0xD8C8FF, 1F, 0xFFFFFF);
    private static final int[] JUN = {3, 0, 2, 1};
    private static final float ITA = 9.2F / 16, UE = 47.6F / 16, HABA = 43F / 16;

    private ShoujikageFx() {}

    static void register() {
        FxRegistry.register("eiton/shoujikage/zashiki", ShoujikageFx::zashiki);
    }

    // ------------------------------------------------------------ 芝居の段取り

    /** 術者の影の立ち位置: {x, y, 向き(1=右 -1=左、間は振り向く途中), 欠け} */
    private static float[] yaku(float t) {
        float x, y = 0, m = 1, k = 1 - CoreCurve.smooth((t - DERU) / 5);
        if (t < ICHI - 1.5F) x = Mth.lerp(CoreCurve.out((t - DERU) / 7), -2.0F, -1.45F) - 0.12F * CoreCurve.smooth((t - ICHI + 5) / 3);
        else if (t < NI - 1.5F) {
            x = Mth.lerp(CoreCurve.out((t - ICHI + 1.5F) / 3.4F), -1.57F, 1.72F);
            m = 1 - 2 * CoreCurve.smooth((t - NI + 6) / 3);
        } else if (t < SAN - 6) {
            x = Mth.lerp(CoreCurve.out((t - NI + 1.5F) / 3.4F), 1.72F, -1.68F);
            m = -1 + 2 * CoreCurve.smooth((t - SAN + 10) / 3);
        } else {
            float u = CoreCurve.clamp((t - SAN + 6) / 6);
            x = Mth.lerp(u, -1.68F, 0.06F);
            y = 0.52F * Mth.sin(Mth.PI * u);
        }
        return new float[] {x, y, m, k};
    }

    /** 灯の明るさ 0..1。太刀風で揺れる */
    private static float hi(float t) {
        if (t < HI || t > KESHI + 2) return 0;
        float up = CoreCurve.back((t - HI) / 4F), out = 1 - CoreCurve.in(CoreCurve.clamp((t - KESHI) / 2)), yure = 0.03F * Mth.sin(t * 1.9F) + 0.02F * Mth.sin(t * 4.7F);
        for (int k : new int[] {ICHI, NI, SAN}) if (t > k) yure -= 0.30F * (float) Math.exp(-(t - k) * 0.55) * Mth.cos((t - k) * 1.5F);
        return Mth.clamp((up + yure) * out, 0, 1.25F);
    }

    /** 閉まり具合 0=開 1=閉。閉まる時は桟に当たってわずかに跳ねる */
    private static float shimari(float t, int men) {
        float s = TOJI + SHIME * JUN[men], u = (t - s) / SHIME, open = CoreCurve.out((t - AKI) / 3.2F);
        float v = u <= 0 ? 0 : u < 1 ? u * u * (1.6F - 0.6F * u) : 1 - 0.035F * (float) Math.exp(-(t - s - SHIME) * 0.9) * Math.abs(Mth.sin((t - s - SHIME) * 1.8F));
        return v * (1 - open);
    }

    // ------------------------------------------------------------ 座敷

    private static void zashiki(FxContext c) {
        if (!(c.entity() instanceof LivingEntity me)) return;
        Vec3 at = c.target, f = c.dir, r = new Vec3(-f.z, 0, f.x);
        float han = c.param(0, 2.65F), taka = c.param(1, 1), hx = han / 2.65F;
        LivingEntity foe = c.param(2, -1) >= 0 && c.level.getEntity((int) c.param(2, -1)) instanceof LivingEntity l ? l : null;
        Vec3 kasa = me.position();
        Stage.sky(at, 70, YOI, 9, KESHI - 10, 6);
        c.after(KESHI, () -> Stage.sky(at, 70, KURA, 2, AKI - KESHI + 1, 16));
        float t0 = FxEngine.ticks();
        // 術者は自分の影へ沈み、向こう側で起き上がる
        Kage.mizu(c, kasa, 1.0F, HI - 7, 18);
        Kage.shizumeru(me, p -> {
            float t = FxEngine.ticks() + p - t0;
            return !me.isAlive() || t > OWARI || t < 0 ? Float.NaN : t < HI - 5 ? 0 : t < HI - 1 ? 2.3F * CoreCurve.in((t - HI + 5) / 4) : t < AKI + 1 ? Kage.NAI : t < AKI + 4 ? 1.9F * (1 - CoreCurve.out((t - AKI - 1) / 3)) : Float.NaN;
        });
        c.after(AKI + 1, () -> Kage.mizu(c, me.position(), 1.1F, 0, 16));
        List<LivingEntity> naka = new ArrayList<>();
        c.every(KESHI, i -> {
            if (i % 5 != 0) return;
            naka.clear();
            naka.addAll(c.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(han + 0.4, 5, han + 0.4), e -> e != me && e != foe && e.isAlive() && !e.isInvisible()));
            if (foe != null && foe.isAlive()) naka.add(0, foe);
        });
        FxModel panel = new FxModel("jutsu/shouji").wind(0), waku = new FxModel("jutsu/shouji_waku").wind(0);
        FxStyle ki = panel.plain().lit(1).solid(true), wk = waku.plain().lit(1).solid(true), kami = FxStyle.sprite("shouji_washi").ramp(KAMI).glow(0).bloom(0).lit(0.95F).soft(0).solid(true), akari = FxStyle.sprite("shouji_washi").ramp(AKARI).glow(0.22F).bloom(0.45F).lit(0).soft(0);
        FxStyle kire = FxStyle.sprite("shouji_kire").ramp(KIRI).glow(0.45F).bloom(0.7F).lit(0).soft(0), sumi = FxStyle.sprite("ink_splash_1").ramp(KAGE).glow(0).bloom(0).lit(0).soft(0), katana = FxStyle.tile("noise").calm(1).ramp(KAGE).glow(0).bloom(0).lit(0).soft(0);
        FxStyle[] tobi = {sumi, FxStyle.sprite("ink_splash_4").ramp(KAGE).glow(0).bloom(0).lit(0).soft(0), FxStyle.sprite("ink_splash_5").ramp(KAGE).glow(0).bloom(0).lit(0).soft(0)};
        Kagekatana ha = new Kagekatana();
        c.draw(OWARI, (d, t, age) -> {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float hi = me.isAlive() ? hi(age) : 0, kieru = CoreCurve.smooth((age - AKI - 5) / 9);
            if (kieru >= 1) return;
            FxCapture jutsusha = age >= DERU && hi > 0.02F ? Kage.utsushi(me, d.partial()) : null;
            FxCapture[] teki = new FxCapture[hi > 0.02F ? Math.min(3, naka.size()) : 0];
            for (int i = 0; i < teki.length; i++) teki[i] = Kage.utsushi(naka.get(i), d.partial());
            Vector3f[] ten = jutsusha == null ? null : ha.ten(me, d.partial());
            for (int w = 0; w < 4; w++) {
                Vec3 n = w == 0 ? r : w == 1 ? f.scale(-1) : w == 2 ? r.scale(-1) : f, o = at.add(n.scale(han));
                float su = shimari(age, w), tatsu = CoreCurve.back(CoreCurve.clamp((age - 0.4F * w) / 3.5F)), deru = CoreCurve.clamp((age - TOJI - SHIME * JUN[w] + 2.5F) / 2.5F);
                d.at(o).face(n).scale(hx, taka * Math.max(0.02F, tatsu), 1);
                waku.draw(d, 1, wk.erode(kieru));
                boolean soto = cam.subtract(o).dot(n) > 0;
                if (deru > 0) for (int s = -1; s <= 1; s += 2) {
                    double x = s * (HABA / 2 + HABA * 0.985 * (1 - su));
                    d.at(o).face(n).scale(hx * 0.988F, taka, 1).move(x, 0.07, 0);
                    // 紙
                    int q = s;
                    kamiHari(d, kami.erode(Math.max(1 - deru, kieru)), x, -1, 0);
                    if (hi > 0.01F) kamiHari(d, akari.alpha(Math.min(1, hi)), x, hi, 0.004F);
                    if (s < 0) d.push();
                    if (q > 0) d.rotY(180);
                    panel.draw(d, 1, ki.erode(Math.max(1 - deru, kieru)));
                    if (s < 0) d.pop();
                }
                if (!soto || hi <= 0.02F) continue;
                // 映る影。敵は右手、術者は左から
                for (int i = 0; i < teki.length; i++) {
                    LivingEntity e = naka.get(i);
                    float yure = 0, kata = 0;
                    for (int k : new int[] {ICHI, NI}) if (age > k) {
                        float g = (float) Math.exp(-(age - k) * 0.32);
                        yure += (k == NI ? -1 : 1) * 0.26F * g * Mth.cos((age - k) * 1.1F);
                        kata += (k == NI ? 1 : -1) * 13 * g;
                    }
                    float se = Math.min(1.14F, 2.28F * taka / e.getBbHeight()), kake = CoreCurve.smooth((age - SAN - 0.5F) / 5F);
                    utsuru(d, o, n, teki[i], e, (0.70F + 0.62F * i + yure) * hx, ITA * taka, -1, se * (1 - 0.12F * i), kake, kata, d.partial());
                }
                if (jutsusha != null) {
                    float[] y = yaku(age);
                    float th = kaku(me, y[2], d.partial()), se = 1.09F * Math.min(taka, 1.2F);
                    utsuru(d, o, n, jutsusha, me, y[0] * hx, ITA * taka + y[1] * taka, y[2], se, y[3], 0, d.partial());
                    if (ten != null) katana(d, o, n, katana.erode(y[3]), ten, y[0] * hx, ITA * taka + y[1] * taka, th, se, han, taka);
                }
                // 影が弾け、紙に墨が散る
                if (age > SAN) for (int i = 0; i < 3; i++) {
                    float u = (age - SAN - i * 0.8F) / 5F;
                    if (u <= 0) continue;
                    d.at(o).face(n).move((0.70 + (i - 1) * 0.52) * hx, (1.55 + 0.42 * ((i * 2) % 3 - 1)) * taka, 0.034 + 0.001 * i).rotZ(70 * i + 15);
                    d.quad(tobi[i].frameAt(Math.min(0.62F, u * 0.62F)).alpha(Math.min(1, hi * 1.4F)), (1.25F - 0.18F * i) * hx, (1.25F - 0.18F * i) * hx);
                }
                // 太刀筋: 紙が裂け、灯が漏れる
                for (int i = 0; i < 3; i++) {
                    float u = (age - new int[] {ICHI, NI, SAN}[i] + 0.4F) / 1.6F;
                    if (u <= 0) continue;
                    float g = CoreCurve.out(u), L = new float[] {1.75F, 1.65F, 1.15F}[i] * hx;
                    d.at(o).face(n).move(new float[] {0.35F, 0.20F, 0.62F}[i] * hx, new float[] {1.72F, 1.62F, 1.78F}[i] * taka, 0.066).rotZ(new float[] {-24, 31, -80}[i]).move(-L * (1 - g), 0, 0);
                    d.quad(kire.frame(i).heat(0.9F + 0.6F * (float) Math.exp(-u * 1.2F)).alpha(Math.min(1, 0.25F + hi)), L * g, 0.17F * (0.8F + 0.7F * (float) Math.exp(-u * 0.9F)));
                }
            }
            if (hi > 0.01F) {
                d.light(at.add(0, 1.3, 0), 6 + han * 2, 0xFFB264, 1.9F * hi);
                FxStyle g = FxStyle.glow().ramp(AKARI).glow(0.9F).bloom(0.6F);
                d.billboard(g.alpha(0.34F * hi), at.add(0, 3.3 * taka, 0), 2.4F * hx, 0);
                d.decal(FxStyle.glow().ramp(AKARI).glow(0.8F).alpha(0.42F * hi), at, han + 3.4F, 0, 1.2F);
            }
            tomoshibi(d, at, age, hi);
        });
        // 抜き身を納める: 影の刀は納刀の音とともに解ける
        c.draw(AKI, CHIN - AKI + 7, (d, t, age) -> {
            if (me.isAlive()) ha.te(d, me, Kagekatana.kieru(age, CHIN - AKI + 1, 5));
        });
        oto(c, at, han, taka);
        shimai(c, me, at, f, han, naka);
        if (c.mine()) Stage.quiet(OWARI - 6);
        cuts(c, me, at, f, r, han, taka);
    }

    /** 障子紙 1枚。灯に近い所ほど明るい */
    private static void kamiHari(FxDraw d, FxStyle s, double cx, float hi, float z) {
        double w = HABA / 2 - 2.0 / 16;
        d.push().move(0, 0, z);
        d.cloth(s, 6, 6, (u, v, n) -> {
            double x = (u * 2 - 1) * w, y = ITA + (UE - ITA) * (1 - v);
            n.set((float) x, (float) y, 0);
            if (hi < 0) n.heat = 1.0F;
            else n.heat = (float) Mth.clamp((1.95 - 0.50 * Math.hypot((x + cx) * 0.9, y - 1.25)) * (0.75 + 0.25 * hi), 0.35, 2.1);
        });
        d.pop();
    }

    private static float kaku(LivingEntity e, float muki, float partial) {
        return 76 * muki + Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
    }

    /** 人の姿を紙の上へ押し倒す */
    private static void utsuru(FxDraw d, Vec3 o, Vec3 n, FxCapture p, LivingEntity e, float x, float y, float muki, float se, float kake, float kata, float partial) {
        if (p.isEmpty() || kake >= 1) return;
        FxStyle s = FxStyle.ghost(p.texture).ramp(KAGE).glow(0).bloom(0).lit(0).soft(0).erode(kake);
        d.at(o).face(n).move(x, y, 0.024).rotZ(kata).scale(se, se, 0.0025F).rotY(kaku(e, muki, partial));
        d.captured(s, p);
    }

    /** 影絵の刀。骨の場所から、紙の面に反りのある細い帯を引く */
    private static void katana(FxDraw d, Vec3 o, Vec3 n, FxStyle s, Vector3f[] ten, float x, float y, float th, float se, float han, float taka) {
        double cs = Math.cos(Math.toRadians(th)), sn = Math.sin(Math.toRadians(th));
        double[][] p = new double[3][];
        for (int i = 0; i < 3; i++) p[i] = new double[] {x + se * (cs * ten[i].x + sn * ten[i].z), y + se * ten[i].y};
        double dx = p[2][0] - p[0][0], dy = p[2][1] - p[0][1], len = Math.hypot(dx, dy);
        if (len < 0.05) return;
        double px = -dy / len, py = dx / len, sori = (py < 0 ? -1 : 1) * 0.055;
        d.at(o).face(n).move(0, 0, 0.028);
        d.cloth(s, 1, 14, (u, v, q) -> {
            double w = (v < 0.16 ? 0.036 : v < 0.20 ? 0.095 : v > 0.88 ? 0.040 * (1 - v) / 0.12 : 0.040), k = sori * v * v * 1.6 + (u - 0.5) * 2 * w;
            q.set((float) Mth.clamp(p[0][0] + dx * v + px * k, -han * 0.97, han * 0.97), (float) Mth.clamp(p[0][1] + dy * v + py * k, ITA * taka, UE * taka), 0);
        });
    }

    /** 座敷の真ん中の燭台。灯が消えると、芯から煙が昇る */
    private static void tomoshibi(FxDraw d, Vec3 at, float age, float hi) {
        float in = CoreCurve.back((age - 3) / 5), out = CoreCurve.smooth((age - AKI - 4) / 9);
        if (in <= 0 || out >= 1) return;
        FxStyle s = FxStyle.tile("noise").uvA(2, 2).calm(0.7F).ramp(Kage.HA).heat(0.55F).glow(0).bloom(0).lit(0.6F).soft(0).solid(true).erode(out);
        d.at(at).scale(1, in, 1);
        d.lathe(s, 10, 12, (u, v, o) -> {
            float y = v * 0.96F;
            o.set(v < 0.06F ? 0.20F - v * 0.8F : v < 0.80F ? 0.030F + 0.018F * Mth.sin(v * 21) : v < 0.88F ? 0.16F * (v - 0.80F) / 0.08F + 0.03F : v < 0.90F ? 0.055F : 0.050F, y, 1, 1);
        });
        if (hi > 0.02F) d.billboard(FxStyle.glow().ramp(AKARI).glow(1).bloom(1).alpha(hi), at.add(0, 1.08, 0), 0.30F, 0);
    }

    // ------------------------------------------------------------ 音と始末

    private static void oto(FxContext c, Vec3 at, float han, float taka) {
        FxRamp dust = c.dustRamp(at);
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x);
        c.emit("dust_kick").ramp(dust).matte().at(at).ring(han * 1.25F, 0.4F).outward().lift(0.03F).speed(0.05F, 0.14F).drag(0.88F).life(9, 16).size(0.4F, 0.9F).alpha(Curve.HOLD_FADE).playSpeed().burst(18);
        for (int w = 0; w < 4; w++) {
            Vec3 p = at.add((w == 0 ? r : w == 1 ? f.scale(-1) : w == 2 ? r.scale(-1) : f).scale(han)).add(0, 1.2, 0);
            int s = TOJI + SHIME * JUN[w], k = JUN[w];
            c.after(s - 1, () -> NkSounds.play(c.level, p, "eiton.shoujikage.suberu", 1.1F, 0.94F + 0.05F * k));
            c.after(s + SHIME - 1, () -> {
                NkSounds.play(c.level, p, "eiton.shoujikage.tan", 1.6F, 0.94F + 0.045F * k);
                FxScreen.shake(0.10F + 0.03F * k, 3, p, 18);
                // 合わせ目から、紙の埃
                c.emit("smoke_poof_small").ramp(KAMI).matte().at(p).box(0.1F, 1.1F * taka, 0.1F).speed(0.01F, 0.05F).drag(0.9F).life(10, 18).size(0.10F, 0.26F).alpha(0.7F, Curve.HOLD_FADE).burst(7);
            });
        }
        c.after(HI - 1, () -> NkSounds.play(c.level, at.add(0, 1, 0), "eiton.shoujikage.tomoru", 2.0F, 1F));
        int[] k = {ICHI, NI, SAN};
        for (int i = 0; i < 3; i++) {
            int n = i;
            c.after(k[i] - 1, () -> NkSounds.play(c.level, at.add(0, 1.4, 0), "eiton.shoujikage.kiru", n == 2 ? 2.4F : 1.8F, n == 2 ? 0.86F : 1.0F + 0.05F * n));
            c.after(k[i], () -> {
                FxScreen.shake(n == 2 ? 0.34F : 0.18F, n == 2 ? 7 : 4, at, 26);
                // 裂けた紙の切れ端が、灯を受けて外へ舞う
                for (int w = 0; w < 4; w++) {
                    Vec3 m = w == 0 ? r : w == 1 ? f.scale(-1) : w == 2 ? r.scale(-1) : f;
                    c.emit("item_scrap").ramp(AKARI).glow(0).lit(0.6F).at(at.add(m.scale(han + 0.1)).add(0, 1.7 * taka, 0)).box(0.7F, 0.5F, 0.7F).dir(m.add(0, 0.35, 0), 50).speed(0.05F, 0.16F).gravity(0.007F).drag(0.93F).life(22, 44).size(0.04F, 0.11F).tumble().pickFrame().burst(n == 2 ? 9 : 5);
                }
            });
        }
        c.after(SAN, () -> NkSounds.play(c.level, at.add(0, 1.4, 0), "eiton.shoujikage.hajikeru", 2.2F, 1F));
        c.after(KESHI, () -> {
            NkSounds.play(c.level, at.add(0, 1, 0), "eiton.shoujikage.kesu", 1.6F, 1F);
            c.emit("smoke_trail").ramp(KAMI).matte().at(at.add(0, 1.1, 0)).sphere(0.04F).upward(10).speed(0.03F, 0.07F).turbulence(0.006F, 0.8F).drag(0.98F).life(24, 40).size(0.12F, 0.42F).sizeCurve(Curve.POP).alpha(0.8F, Curve.HOLD_FADE).rate(1, 12);
        });
        c.after(AKI, () -> {
            NkSounds.play(c.level, at.add(0, 1.2, 0), "eiton.shoujikage.aku", 2.4F, 1F);
            FxScreen.shake(0.30F, 6, at, 26);
            c.emit("dust_kick").ramp(dust).matte().at(at).ring(han, 0.3F).outward().lift(0.03F).speed(0.10F, 0.24F).drag(0.88F).life(9, 16).size(0.5F, 1.1F).alpha(Curve.HOLD_FADE).playSpeed().burst(16);
        });
    }

    /** 納刀の音が鳴り、遅れて三筋の線が走って、敵が崩れる */
    private static void shimai(FxContext c, LivingEntity me, Vec3 at, Vec3 f, float han, List<LivingEntity> naka) {
        c.after(CHIN - 3, () -> {
            if (me.isAlive()) NkSounds.play(c.level, me.position().add(0, 1, 0), "eiton.shoujikage.chin", 1.8F, 1F);
        });
        c.after(CHIN, () -> {
            if (!me.isAlive()) return;
            c.emit(FxStyle.flare()).ramp(SEN).glow(1).bloom(1).at(c.with(me.position(), f, 1).bone("hand_l")).speed(0, 0).life(4, 5).size(0.45F, 0.5F).alpha(Curve.BELL).burst(1);
        });
        c.after(CHIN + 1, () -> {
            for (LivingEntity e : naka) {
                if (!e.isAlive() || e.position().distanceTo(at) > han * 2 + 4) continue;
                Vec3 p = e.position().add(0, e.getBbHeight() * 0.55, 0);
                float s = Math.max(1, e.getBbHeight() / 1.9F);
                FxStyle sen = FxStyle.strip().ramp(SEN).heat(1.6F).glow(0.9F).bloom(0.9F).soft(0);
                Vec3 r = new Vec3(-f.z, 0, f.x);
                c.draw(9, (d, t, age) -> {
                    for (int i = 0; i < 3; i++) {
                        float u = CoreCurve.clamp((age - i * 0.7F) / 1.2F), v = CoreCurve.smooth((age - i * 0.7F - 1.5F) / 4F);
                        if (u <= 0 || v >= 1) continue;
                        double a = Math.toRadians(new int[] {-24, 31, -80}[i]);
                        Vec3 k = r.scale(Math.cos(a)).add(0, Math.sin(a), 0).scale(1.5 * s);
                        d.beam(sen, p.subtract(k).lerp(p.add(k), v), p.subtract(k).lerp(p.add(k), u), 0.055F * s * (1 - v));
                    }
                });
                Kage.shizuku(c, p, new Vec3(0, 1, 0), 80, 0.30F, 16);
                c.emit("dust_kick").ramp(c.dustRamp(e.position())).matte().at(e.position()).ring(0.5F, 0.4F).outward().lift(0.04F).speed(0.06F, 0.16F).drag(0.88F).life(10, 18).size(0.4F, 0.9F).alpha(Curve.HOLD_FADE).playSpeed().after(4).burst(8);
            }
            FxScreen.shake(0.26F, 6, at, 24);
        });
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(FxContext c, LivingEntity e, Vec3 at, Vec3 f, Vec3 r, float han, float taka) {
        CutList l = CutList.of(e, JutsuRank.B);
        double z = han - 2.65;
        int s = l.side(at, han + 6.5, 2.2, 0);
        // 一: 術者の肩越し。手の動きに合わせて、一面ずつ閉まる
        l.cut(HI - 1).from(l.me(-s * 1.5, 1.75, -2.5)).to(l.me(-s * 1.1, 1.6, -1.6)).look(CutList.at(at.add(0, 1.3 * taka, 0))).fov(0.04F, -0.04F);
        // 二: 真横の引き。灯がともり、影芝居
        l.cut(SAN - 9 - HI + 1).from(l.aim(at, s * (han + 6.6 + z), 1.75 * taka, 0.4)).to(l.aim(at, s * (han + 5.0 + z), 1.65 * taka, -0.1)).look(CutList.at(at.add(0, 1.62 * taka, 0))).fov(0.0F, -0.04F).free().wipe(Sakuga.Wipe.SUMI, 7, 0x0B0C1E);
        // 三: 踏み込んで、跳ぶ影と受ける影
        l.cut(AKI - SAN + 9).from(l.aim(at, s * (han + 3.9 + z), 1.05 * taka, 1.0)).to(l.aim(at, s * (han + 3.3 + z), 1.0 * taka, 0.3)).look(CutList.at(at.add(0, 1.75 * taka, 0))).roll(s * 4, s * 1).fov(0.06F, 0.0F).free();
        // 四: 開いた座敷を背に、刀を納める術者。その肩の向こうで崩れる
        Vec3 deguchi = at.add(f.scale(han + 1.3));
        l.cut(OWARI - AKI - 4).from(CutList.at(deguchi.add(f.scale(3.0)).add(r.scale(s * 1.5)).add(0, 1.0, 0))).to(CutList.at(deguchi.add(f.scale(3.5)).add(r.scale(s * 1.9)).add(0, 1.15, 0))).look(CutList.at(deguchi.subtract(f.scale(0.8)).add(r.scale(-s * 0.25)).add(0, 1.25, 0))).fov(0.0F, 0.05F).free();
        l.out(8);
        l.gaze(5, 6, () -> at.add(0, 1.35 * taka, 0), 0.85F).gaze(SAN, 4, () -> at.add(0, 1.6 * taka, 0), 0.9F, 2, 0).gaze(AKI - 1, 4, null, 0).gaze(CHIN + 2, 7, () -> at.add(0, 0.9, 0), 0.8F).gaze(OWARI - 5, 7, null, 0);
        l.play();
        // 出た所から、改めて守ってもらう
        c.after(AKI + 2, () -> {
            if (e == Minecraft.getInstance().player && CameraCinematic.cutting()) PacketDistributor.sendToServer(new CutGuard.CutPayload(true));
        });
    }
}
