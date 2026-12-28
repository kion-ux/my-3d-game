package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 橋に残る物: 立てられた七つの道具・下ろした笈・その持ち主たちの影 */
final class Kazari {
    /** 鉄心の寸法 */
    static final float OOKISA = 1.52F;
    /** 握りから石突きまで（模型の px）。弓は下の弭 */
    private static final float[] ISHI = {20, 20, 20, 11.4F, 20, 20, 18.7F};

    /** 橋に立っている一本 */
    private static final class Tate {
        Vec3 from, at;
        float yaw, tilt, kata;
        int since, tobu;
        boolean ore, chaku;
    }

    private final TetsuButai b;
    private final Tate[] tate = new Tate[Dougu.KAZU];
    /** 折れた事のある道具 */
    private final boolean[] ore = new boolean[Dougu.KAZU];
    @Nullable private Vec3 oi;
    private float oiYaw;
    private int oiSince, age;
    /** 持ち主の影の濃さ（今・前・行き先）。八人目は居ない */
    private final float[] hito = new float[Dougu.KAZU], hitoO = new float[Dougu.KAZU], hitoTo = new float[Dougu.KAZU];
    private int wataru = -1;
    private Vec3 michi = Vec3.ZERO;

    Kazari(TetsuButai b) {
        this.b = b;
    }

    /** 休む所: 橋の奥に、月を背にして一列 */
    static Vec3 yasumu(int i) {
        double q = i - 3;
        return Ohashi.at(q * 2.35, 0.10, -16.8 + 0.16 * q * q);
    }

    void oreta(Dougu d) {
        if (d.ordinal() < Dougu.KAZU) ore[d.ordinal()] = true;
    }

    /** その場に、折れた柄を立てる */
    void tateru(int i, Vec3 at, float yaw) {
        ore[i] = true;
        oku(i, new Vec3(at.x, Ohashi.men(at), at.z), null, 0, yaw);
        chaku(tate[i], i);
    }

    private void oku(int i, Vec3 at, @Nullable Vec3 from, int tobu, float yaw) {
        Tate t = tate[i] == null ? tate[i] = new Tate() : tate[i];
        t.from = from;
        t.at = at;
        t.yaw = yaw;
        t.tilt = 7 * (Akari.hash(i * 7 + 2) - 0.5F);
        t.kata = 9 * (Akari.hash(i * 5 + 1) - 0.5F);
        t.since = age;
        t.tobu = tobu;
        t.ore = ore[i];
        t.chaku = tobu == 0;
    }

    /** mask の道具を、休む所へ。順に飛んで、突き立つ */
    void yasumeru(int mask) {
        int n = 0;
        for (int i = 0; i < Dougu.KAZU; i++) if ((mask & 1 << i) != 0) {
            int k = i;
            Vec3 from = tate[i] != null ? tate[i].at.add(0, 0.8, 0) : b.at(0.5 * (i % 3 - 1), 2.7, -0.7);
            b.fx(from, Akari.UP).after(1 + 5 * n++, () -> {
                if (!b.alive()) return;
                oku(k, yasumu(k), from, 17, jikuYaw() + 180 + 30 * (Akari.hash(k) - 0.5F));
                b.sound("yasha.tetsu.furu_ko", 0.7F, 1 + 0.06F * k);
            });
        }
    }

    private static float jikuYaw() {
        Vec3 j = Ohashi.jiku();
        return (float) (Mth.atan2(-j.x, j.z) * Mth.RAD_TO_DEG);
    }

    void orosu(Vec3 at, float yaw) {
        oi = new Vec3(at.x, Ohashi.men(at), at.z);
        oiYaw = yaw;
        oiSince = age;
    }

    boolean oroshita() {
        return oi != null;
    }

    /** 影が立つ。mask=立つ者 */
    void hito(int mask) {
        for (int i = 0; i < Dougu.KAZU; i++) hitoTo[i] = (mask & 1 << i) != 0 ? 1 : 0;
    }

    void hitori(int i, boolean on) {
        hitoTo[i] = on ? 1 : 0;
    }

    /** 七人が、鉄心の横を抜けて渡ってゆく */
    void wataru(Vec3 dir) {
        wataru = age;
        michi = dir;
    }

    private void chaku(Tate t, int i) {
        FxContext c = b.fx(t.at, Akari.UP);
        t.chaku = true;
        Akari.koppa(c, t.at.add(0, 0.1, 0), 0.12F, Akari.UP, 0.6F, 14);
        Akari.hokori(c, t.at, 0.3F, 0.04F, 0.12F, 0.7F).burst(7);
        Ohashi.nami(t.at, 0.5F);
        if (t.tobu > 0) Akari.sound(c, t.at, "tateru_ko", 0.9F, 0.88F + 0.05F * i);
    }

    void tick(int nashi) {
        age++;
        for (int i = 0; i < Dougu.KAZU; i++) {
            hitoO[i] = hito[i];
            hito[i] += Mth.clamp(hitoTo[i] - hito[i], -0.06F, 0.045F);
            // 後から来た人にも、休んでいる道具が見える
            if (tate[i] == null && (nashi & 1 << i) != 0 && b.who.sceneAge() > 60 && (b.scene() == Scene.FIGHT || b.scene() == Scene.FAREWELL)) oku(i, yasumu(i), null, 0, jikuYaw() + 180);
            Tate t = tate[i];
            if (t != null && !t.chaku && age - t.since >= t.tobu) chaku(t, i);
        }
        if (wataru < 0 || age - wataru > 260) return;
        // 渡る影の足音は、板だけが覚えている
        for (int i = 0; i < Dougu.KAZU; i++) if ((age + i * 3) % 13 == 0 && arukiU(i, 0) > 0.05F && arukiU(i, 0) < 0.95F) {
            Vec3 p = aruki(i, 0);
            Ohashi.nami(p, 0.10F);
            if ((age + i) % 2 == 0) Akari.sound(b.fx(p, Akari.UP), p, "geta", 0.22F, 1.05F + 0.07F * i);
        }
    }

    private static final int DERU = 13, WATARU = 150;

    private float arukiU(int i, float p) {
        return (age + p - wataru - i * DERU) / WATARU;
    }

    private Vec3 aruki(int i, float p) {
        float u = Mth.clamp(arukiU(i, p), 0, 1);
        Vec3 h = b.who.home(), r = new Vec3(-michi.z, 0, michi.x);
        double s = (i % 2 == 0 ? 1 : -1) * (1.7 + 0.55 * (i % 3));
        Vec3 a = h.add(michi.scale(-11 + 33 * u)).add(r.scale(s));
        return new Vec3(a.x, Ohashi.men(a), a.z);
    }

    void draw(FxDraw d) {
        float p = d.partial();
        for (int i = 0; i < Dougu.KAZU; i++) {
            Tate t = tate[i];
            if (t == null) continue;
            float u = t.tobu == 0 ? 1 : CoreCurve.clamp((age + p - t.since) / t.tobu), q = age + p - t.since - t.tobu, furu = q > 0 && q < 16 ? 7 * Mth.sin(q * 1.5F) * (1 - q / 16) : 0;
            Vec3 at = u < 1 ? t.from.lerp(t.at, u).add(0, 9 * u * (1 - u), 0) : t.at;
            float h = ISHI[i] / 16 * OOKISA - 0.16F;
            d.at(at).rotY(-t.yaw).rotZ(t.kata * u + furu * 0.4F).move(0, h, 0).rotX(-90 + t.tilt * u + furu + 720 * (1 - u) * (1 - u));
            Akari.dougu(d, i, OOKISA, !t.ore, t.ore);
            if (t.ore) {
                // 折れた先も、足元に
                d.at(TetsuFx.waki(t.at, t.yaw).add(0, u < 1 ? 9 * u * (1 - u) : 0, 0)).rotY(-t.yaw + 20);
                if (u >= 1) TetsuFx.sakiTatsu(d, Dougu.at(i), 0);
            }
            // 折れた先のあった所は、月の光だけが覚えている
            float iki = 0.20F + 0.06F * Mth.sin(age * 0.05F + i);
            if (t.ore && u >= 1 && yasumeruAto(t, i)) {
                d.at(at).rotY(-t.yaw).rotZ(t.kata).move(0, h, 0).rotX(-90 + t.tilt);
                Akari.tsugi(d, i, OOKISA, iki * CoreCurve.clamp(q / 30F) * (1 - Tsuki.kurasa(p)), 0);
            }
        }
        if (oi != null) {
            float q = age + p - oiSince, yure = q < 14 ? 3.5F * Mth.sin(q * 1.3F) * (1 - q / 14) : 0;
            FxModel m = Akari.OI;
            m.body.springsEnabled = false;
            for (int i = 0; i < Dougu.KAZU; i++) m.body.visible("oi_" + i, false);
            // 笈の足は、模型の中では背の高さにある
            float k = OOKISA / 0.66F, oriru = q < 5 ? (1 - q / 5) * (1 - q / 5) * 1.1F : 0;
            d.at(oi).rotY(-oiYaw).rotX(yure).move(0, oriru - 9.6F / 16 * k, -4 / 16F * k);
            m.draw(d, OOKISA / 0.66F, m.plain().lit(0.9F).glow(0.05F).solid(true));
        }
        hitobito(d, p);
    }

    private boolean yasumeruAto(Tate t, int i) {
        return t.at.distanceToSqr(yasumu(i)) < 0.5;
    }

    private void hitobito(FxDraw d, float p) {
        for (int i = 0; i < Dougu.KAZU; i++) {
            float a = Mth.lerp(p, hitoO[i], hito[i]);
            if (a > 0.01F) {
                Vec3 at = yasumu(i).add(Ohashi.jiku().scale(0.9)).add(0, 0.02, 0);
                Akari.hito(d, i, Akari.TATSU, at, i < 3 ? new Vec3(Ohashi.jiku().z, 0, -Ohashi.jiku().x) : new Vec3(-Ohashi.jiku().z, 0, Ohashi.jiku().x), SE[i], 0.62F * a, 1 - a);
            }
            float u = wataru < 0 ? -1 : arukiU(i, p);
            if (u <= 0 || u >= 1) continue;
            float w = Math.min(1, u * 7) * Math.min(1, (1 - u) * 5), koma = (age + p + i * 5) * 0.115F;
            Vec3 at = aruki(i, p).add(0, 0.03 * Math.abs(Mth.sin(koma * Mth.PI)), 0);
            Akari.hito(d, i, Akari.ARUKU + (Mth.floor(koma) & 1), at, michi, SE[i], 0.72F * w, 1 - w);
        }
    }

    /** 七人の背丈 */
    static final float[] SE = {1.06F, 1.14F, 0.98F, 1.02F, 1.0F, 1.16F, 0.94F};

    void owaru() {
        Arrays.fill(tate, null);
        oi = null;
        wataru = -1;
    }

    /** 笈の置いてある所 */
    @Nullable
    Vec3 oi() {
        return oi;
    }

    /** その道具の、いま立っている所 */
    @Nullable
    Vec3 tatte(int i) {
        return tate[i] == null ? null : tate[i].at;
    }
}
