package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.jutsu.katon.Hanabi;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 火と花火の描き方。空に開く花と、手筒の火の粉、導火線の火花 */
final class Hi {
    static final Vec3 UP = new Vec3(0, 1, 0);
    static final FxRamp KIN = Hanabi.KIN, BENI = Hanabi.BENI, RURI = Hanabi.RURI, MOMO = Hanabi.MOMO, FUJI = Hanabi.FUJI, TAKE = Hanabi.TAKE, GIN = Hanabi.GIN;
    static final FxRamp[] NANAIRO = {BENI, RURI, MOMO, FUJI, TAKE, GIN, KIN};
    private static final int[] AKARI = {0xFF5A40, 0x5A9CFF, 0xFF64B0, 0xA868FF, 0x50E0A0, 0xD8E4FF, 0xFFB84E};

    private Hi() {}

    /** 玉の種ごとの火の色。菊=金 牡丹=紅 柳=銀 蜂=瑠璃 鼠=若竹 */
    static FxRamp iro(int shu) {
        return switch (shu) {
            case Sora.BOTAN -> BENI;
            case Sora.YANAGI -> GIN;
            case Sora.HACHI -> RURI;
            case Sora.NEZUMI -> TAKE;
            default -> KIN;
        };
    }

    static int akari(FxRamp r) {
        for (int i = 0; i < NANAIRO.length; i++) if (NANAIRO[i] == r) return AKARI[i];
        return 0xFFB84E;
    }

    static float hash(int n) {
        return Hanabi.hash(n);
    }

    static FxStyle ten(FxRamp r) {
        return Hanabi.ten(r);
    }

    static FxStyle o(FxRamp r) {
        return Hanabi.o(r);
    }

    static FxStyle sen(FxRamp r) {
        return FxStyle.sprite("hanabi_sen").ramp(r).glow(1).bloom(1).soft(0);
    }

    static FxStyle ya(FxRamp r, int n) {
        return FxStyle.spokes(n, 0.05F, 0.8F).ramp(r).glow(1).bloom(0.8F).soft(0);
    }

    static void sound(FxContext c, Vec3 at, String id, float volume, float pitch) {
        NkSounds.play(c.level, at, "yasha.tama." + id, volume, pitch);
    }

    // ------------------------------------------------------------ 火の粉

    /** 金の火の粉。尾を引いて落ち、地で一度跳ねる */
    static FxEmitter ko(FxContext c, FxRamp r, Vec3 at, Vec3 dir, float spread, float v0, float v1) {
        return c.emit(FxStyle.spark()).ramp(r).glow(1).bloom(0.9F).at(at).dir(dir, spread).speed(v0, v1).gravity(0.022F).drag(0.965F).bounce(0.35F).life(12, 30).size(0.022F, 0.055F).streak(1.5F).alpha(Curve.HOLD_FADE);
    }

    /** 火薬の煙。夜の色に、下から火が映る */
    static FxEmitter kemuri(FxContext c, Vec3 at, float r, float s0, float s1) {
        return c.emit("smoke_billow").ramp(FxRamp.stops(0F, 0x241C2C, 0.45F, 0x5C5264, 0.8F, 0x9A8E98, 1F, 0xD8CCC4)).glow(0.06F).lit(0.7F).soft(1).at(at).sphere(r).outward().speed(0.02F, 0.08F).lift(0.012F).drag(0.92F).turbulence(0.006F, 0.4F).life(34, 70).size(s0, s1).sizeCurve(Curve.of(0, 0.4F, 0.3F, 0.85F, 1, 1.25F)).alpha(0.62F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.45F, 0.15F, 1, 1)).rotation(-60, 60).spin(-0.6F, 0.6F);
    }

    /** 導火線の先の火花。k=残り（1→0）で、だんだん激しくなる */
    static void jiri(FxDraw d, Vec3 p, FxRamp r, float age, float k, float s) {
        float q = 0.7F + 0.6F * (1 - k), f = 0.85F + 0.3F * hash((int) (age * 2) * 7);
        d.billboard(ten(r).heat(1.3F).alpha(0.55F), p, 0.55F * s * q * f, 0);
        d.billboard(sen(r).frameAt(0.18F + 0.3F * Mth.frac(age * 0.9F)).heat(1.3F), p, 0.42F * s * q, hash((int) (age * 1.5F)) * 360);
        d.billboard(sen(KIN).frameAt(0.18F + 0.3F * Mth.frac(age * 0.9F + 0.5F)).heat(1.4F), p, 0.30F * s * q, hash((int) (age * 1.5F) + 9) * 360);
        d.light(p, 3.2F * s, akari(r), 0.9F * q * f);
    }

    /**
     * 手筒の火の粉の柱。中は白く太く、外へ行くほど金の糸になって、重さで垂れる。
     *
     * @param f 噴く向き  @param len 届く長さ  @param w 太さ  @param on 勢い 0..1
     */
    static void hashira(FxDraw d, Vec3 at, Vec3 f, float len, float w, float on, float age, int seed) {
        if (on <= 0.01F) return;
        Vec3 r = f.cross(Math.abs(f.y) > 0.9 ? new Vec3(1, 0, 0) : UP).normalize(), u = r.cross(f);
        FxStyle ito = o(KIN), shin = ten(KIN);
        FxPath p = new FxPath();
        int n = Math.round(46 + 22 * w);
        for (int i = 0; i < n; i++) {
            float h = hash(seed + i * 13), t = Mth.frac(age * (0.085F + 0.05F * h) + hash(seed + i * 7)), a = i * 2.39996F + seed, q = Mth.sqrt(hash(seed + i * 5));
            float reach = len * (0.55F + 0.55F * h) * on;
            p.clear();
            for (int j = 0; j <= 5; j++) {
                float s = Math.max(0, t - 0.20F * (1 - j / 5F)), x = 1 - (1 - s) * (1 - s), side = q * w * (0.10F + 0.95F * s);
                Vec3 v = at.add(f.scale(reach * x)).add(r.scale(Mth.cos(a) * side)).add(u.scale(Mth.sin(a) * side)).add(0, -1.5 * s * s * s * (0.5 + h) * Math.min(1, len / 7), 0);
                p.add(v, (0.030F + 0.055F * h) * (0.4F + 0.6F * j / 5F) * (0.8F + 0.4F * w));
            }
            d.ribbon(ito.frame((age * 0.8F + i) % 6).heat(1.5F - 0.85F * t).erode(0.03F + 0.9F * CoreCurve.clamp((t - 0.62F) / 0.38F)).alpha(on), p);
            if (i % 4 == 0 && t > 0.45F) d.billboard(sen(KIN).frameAt(Mth.frac(age * 0.3F + h)).heat(1.2F).alpha(on * (1 - t)), p.point(5), 0.24F + 0.22F * h, a * 57);
        }
        // 口元の白い芯
        for (int i = 0; i < 5; i++) {
            float x = i / 5F, g = 0.85F + 0.3F * hash((int) (age * 3) + i * 11);
            d.billboard(shin.heat(1.6F - 0.5F * x).alpha(on * (0.75F - 0.55F * x)), at.add(f.scale(len * 0.40 * x * on)), (0.42F + 0.75F * w * x + 0.30F * w) * g, 0);
        }
        d.beam(FxStyle.tile("flame", "noise").ramp(KIN).heat(1.5F).glow(1).bloom(1).uvA(1.6F, 1).uvB(1.2F, 1).scrollA(0.30F, 0).scrollB(0.22F, 0).edge(0.10F, 0.42F).edgeSoft(0.6F).soft(0.4F).alpha(0.75F * on), at, at.add(f.scale(len * 0.62 * on)), 0.20F + 0.34F * w);
        d.light(at.add(f.scale(len * 0.3)), 9 + 4 * w, 0xFFB050, 2.2F * on * (0.85F + 0.3F * hash((int) (age * 2))));
    }

    // ------------------------------------------------------------ 空の花

    enum Hana { KIKU, BOTAN, YANAGI, KAMURO, YASHI, SENRIN, WA, HACHI, SAKURA, NIKKORI }

    /** 地から昇る火の玉。揺れながら細い尾を引き、着く少し前に、ふっと消える */
    static void noboru(FxContext c, Vec3 from, Vec3 to, int ticks, float k, FxRamp r) {
        FxStyle ito = o(r), ten = ten(r);
        int seed = c.random.nextInt(999);
        FxPath p = new FxPath();
        c.draw(ticks + 8, (d, t, a) -> {
            float own = CoreCurve.clamp((a - ticks) / 8F);
            p.clear();
            for (int j = 0; j <= 10; j++) {
                float q = Mth.clamp((a - 11 * (1 - j / 10F)) / ticks, 0, 1), e = 1 - (1 - q) * (1 - q);
                p.add(from.lerp(to, e).add(0.35 * k * Mth.sin(q * 26 + seed) * q, 0, 0.35 * k * Mth.cos(q * 22 + seed) * q), 0.16F * k * (0.2F + 0.8F * j / 10F));
            }
            d.ribbon(ito.frame(a % 6).heat(1.1F).erode(0.05F + 0.95F * own), p);
            if (a < ticks - 2) {
                d.billboard(ten.heat(1.3F).alpha(0.9F), p.point(10), 0.42F * k, 0);
                // 昇り小花
                for (int i = 0; i < 4; i++) {
                    float w = a - ticks * (0.42F + 0.13F * i);
                    if (w > 0 && w < 7) {
                        float q = 0.42F + 0.13F * i, e = 1 - (1 - q) * (1 - q);
                        d.billboard(sen(KIN).frameAt(w / 7), from.lerp(to, e), 1.5F * k, i * 47 + seed);
                    }
                }
            }
        });
    }

    /** 空に花をひとつ。r=開ききった広さ。色は a が外、b が芯や変わり色 */
    static void sora(FxContext c, Vec3 o, Hana h, float r, FxRamp a, FxRamp b, int seed) {
        float k = r / 20F;
        FxStyle glow = ten(a), ray = ya(a, 13 + seed % 9);
        FxStyle ta = ten(a), tb = ten(b), oa = o(a), okin = o(KIN), sen = sen(b);
        switch (h) {
            case KIKU -> {
                Hanabi s = Hanabi.tama(o, 142, r, 0.05F, seed).air(0.145F, 0.075F * k);
                c.draw(52, (d, t, age) -> {
                    Hanabi.shin(d, o, glow, ray, 6 * k, age, seed);
                    float cool = CoreCurve.clamp(age / 40), kawari = CoreCurve.smooth((age - 15) / 6F);
                    for (int i = 0; i < s.n; i++) {
                        float own = CoreCurve.clamp(CoreCurve.smooth((age - 25) / 22F) * 1.3F - 0.3F * hash(i * 5 + seed));
                        if (own >= 1) continue;
                        s.tail(d, okin.heat(1.30F - 0.6F * cool).erode(0.02F + 0.98F * Math.max(own, CoreCurve.clamp((age - 20) / 18F))), i, age, 15, 0.26F * k, 7);
                        d.billboard((kawari < 0.5F ? ta : tb).heat(1.2F).alpha(1 - own), s.at(i, age), 0.72F * k * (0.8F + 0.3F * kawari), 0);
                    }
                });
            }
            case BOTAN -> {
                Hanabi s = Hanabi.tama(o, 126, r, 0.03F, seed).air(0.17F, 0.06F * k), m = Hanabi.tama(o, 44, r * 0.46F, 0.03F, seed + 5).air(0.18F, 0.05F * k);
                c.draw(44, (d, t, age) -> {
                    Hanabi.shin(d, o, glow, ray, 5 * k, age, seed);
                    tama(d, s, ta, oa, age, 22, 18, 0.95F * k, 0.20F * k, seed);
                    tama(d, m, tb, null, age, 18, 16, 0.85F * k, 0, seed + 3);
                });
            }
            case YANAGI, KAMURO -> {
                boolean kan = h == Hana.KAMURO;
                Hanabi s = Hanabi.tama(o, kan ? 176 : 104, r, kan ? 0.10F : 0.34F, seed).air(0.125F, (kan ? 0.26F : 0.46F) * k);
                int life = kan ? 92 : 80;
                c.draw(life, (d, t, age) -> {
                    Hanabi.shin(d, o, glow, ray, 6 * k, age, seed);
                    for (int i = 0; i < s.n; i++) {
                        float q = hash(i * 5 + seed), own = CoreCurve.clamp(CoreCurve.smooth((age - life + 46) / 44F) * 1.3F - 0.3F * q);
                        if (own >= 1) continue;
                        s.tail(d, oa.heat(1.30F - 0.62F * CoreCurve.clamp(age / 62)).erode(0.02F + 0.98F * own), i, age, 34 - 15 * CoreCurve.smooth((age - 26) / 30F), (0.22F + 0.12F * q) * k, 9);
                        if ((int) (age * 0.6F + i * 7) % (kan ? 6 : 9) == 0) d.billboard(sen(KIN).frameAt(Mth.frac(age * 0.28F + q)), s.at(i, age), (0.7F + 0.6F * q) * k, i * 40);
                    }
                });
            }
            case YASHI -> {
                Hanabi s = Hanabi.tama(o, 15, r, 0.16F, seed).air(0.105F, 0.20F * k);
                for (int i = 0; i < s.n; i++) s.y[i] = Math.abs(s.y[i]) * 0.8F + 2.5F * k;
                c.draw(64, (d, t, age) -> {
                    Hanabi.shin(d, o, glow, ray, 6 * k, age, seed);
                    float own = CoreCurve.smooth((age - 34) / 28F);
                    for (int i = 0; i < s.n; i++) {
                        for (int j = 0; j < 3; j++) s.tail(d, oa.heat(1.45F - 0.25F * j - 0.6F * CoreCurve.clamp(age / 52)).erode(0.02F + 0.98F * own), i, Math.max(0, age - 0.7F * j), 34, (1.05F - 0.34F * j) * k, 11);
                        d.billboard(ta.heat(1.4F).alpha(1 - own), s.at(i, age), 1.7F * k, 0);
                    }
                });
            }
            case SENRIN -> {
                Hanabi s = Hanabi.tama(o, 19, r * 0.78F, 0.18F, seed).air(0.15F, 0.05F * k);
                Hanabi[] ko = new Hanabi[s.n];
                FxStyle[] te = new FxStyle[NANAIRO.length];
                for (int i = 0; i < te.length; i++) te[i] = ten(NANAIRO[i]);
                c.draw(58, (d, t, age) -> {
                    if (age < 13) {
                        Hanabi.shin(d, o, glow, ray, 3 * k, age, seed);
                        for (int i = 0; i < s.n; i++) if (age < 11 + 7 * hash(i * 3 + seed)) s.tail(d, okin.heat(0.9F).erode(0.1F), i, age, 8, 0.10F * k, 5);
                    }
                    for (int i = 0; i < s.n; i++) {
                        float at = 11 + 7 * hash(i * 3 + seed), q = age - at;
                        if (q < 0) continue;
                        if (ko[i] == null) ko[i] = Hanabi.tama(s.at(i, at), 26, r * 0.27F, 0.06F, seed + i * 9).air(0.20F, 0.04F * k);
                        tama(d, ko[i], te[(i + seed) % 6], null, q, 16, 14, 0.72F * k, 0, seed + i);
                        if (q < 4) d.billboard(ten(GIN).heat(1.5F).alpha(1 - q / 4), ko[i].o, 2.6F * k, 0);
                    }
                });
                c.after(12, () -> sound(c, o, "parapara", 0.8F, 1));
            }
            case WA -> {
                Vec3 n = new Vec3(hash(seed) - 0.5, 0.9, hash(seed + 1) - 0.5).normalize(), x = n.cross(new Vec3(0, 0, 1)).normalize(), y = n.cross(x);
                Hanabi s = Hanabi.tama(o, 60, 1, 0, seed).air(0.16F, 0.06F * k), m = Hanabi.tama(o, 52, r * 0.52F, 0.03F, seed + 5).air(0.17F, 0.06F * k);
                for (int i = 0; i < s.n; i++) {
                    double g = i * Math.PI * 2 / s.n;
                    Vec3 v = x.scale(Math.cos(g) * r).add(y.scale(Math.sin(g) * r));
                    s.x[i] = (float) v.x;
                    s.y[i] = (float) v.y;
                    s.z[i] = (float) v.z;
                }
                c.draw(44, (d, t, age) -> {
                    Hanabi.shin(d, o, glow, ray, 5 * k, age, seed);
                    tama(d, s, tb, o(b), age, 24, 16, 1.0F * k, 0.26F * k, seed);
                    tama(d, m, ta, null, age, 20, 16, 0.95F * k, 0, seed + 3);
                });
            }
            case HACHI -> {
                Hanabi s = Hanabi.tama(o, 46, r * 0.8F, 0.3F, seed).air(0.13F, 0.05F * k);
                FxPath p = new FxPath();
                c.draw(56, (d, t, age) -> {
                    Hanabi.shin(d, o, glow, ray, 4 * k, age, seed);
                    for (int i = 0; i < s.n; i++) {
                        float own = CoreCurve.clamp(CoreCurve.smooth((age - 28) / 26F) * 1.3F - 0.3F * hash(i * 5 + seed)), w = 0.5F + 0.5F * hash(i * 9 + seed);
                        if (own >= 1) continue;
                        p.clear();
                        for (int j = 0; j <= 7; j++) {
                            float q = Math.max(0, age - 6 * (1 - j / 7F)), g = q * w * 1.25F + i, e = 2.2F * k * CoreCurve.clamp(q / 10);
                            p.add(s.at(i, q).add(Mth.cos(g) * e, Mth.sin(g * 1.3F) * e, Mth.sin(g) * e), 0.17F * k * (0.2F + 0.8F * j / 7F));
                        }
                        d.ribbon(oa.frame((age + i) % 6).heat(1.25F).erode(0.02F + 0.98F * own), p);
                        d.billboard(tb.heat(1.3F).alpha(1 - own), p.point(7), 0.55F * k, 0);
                    }
                });
                c.after(3, () -> sound(c, o, "hachi", 0.7F, 1.1F));
            }
            case SAKURA, NIKKORI -> kata(c, o, h, r, a, b, seed);
        }
        Stage.shine(() -> o, r * 7, akari(a), 0.85F, 1, 3, 30).shade(0.05F);
    }

    /** 尾の短い星の玉。消え際に瞬く */
    private static void tama(FxDraw d, Hanabi s, FxStyle ten, @javax.annotation.Nullable FxStyle o, float age, float kie, float naga, float size, float w, int seed) {
        float g = CoreCurve.smooth((age - kie) / naga);
        if (g >= 1) return;
        for (int i = 0; i < s.n; i++) {
            float own = CoreCurve.clamp(g * 1.3F - 0.3F * hash(i * 3 + seed));
            if (own >= 1) continue;
            float tw = age > kie - 4 && hash((int) (age * 1.4F) * 19 + i) < 0.4F ? 0.25F : 1;
            if (o != null && age < kie) s.tail(d, o.heat(1.1F).erode(0.05F + 0.9F * CoreCurve.clamp((age - 8) / (kie - 8))), i, age, 7, w, 4);
            d.billboard(ten.heat(1.15F).alpha((1 - own) * tw), s.at(i, age), size, 0);
        }
    }

    /** 型物。見ている者の方を向いて開く、桜と、にっこり */
    private static void kata(FxContext c, Vec3 o, Hana h, float r, FxRamp a, FxRamp b, int seed) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), back = eye.subtract(o).multiply(1, 0.35, 1).normalize(), x = UP.cross(back).normalize(), y = back.cross(x);
        java.util.List<float[]> l = new java.util.ArrayList<>();
        if (h == Hana.SAKURA) {
            for (int g = 0; g < 5; g++) {
                float m = g * Mth.TWO_PI / 5;
                for (int i = 0; i < 17; i++) {
                    float u = i / 16F * 2 - 1, w = 0.60F * u, e = 0.30F + 0.70F * Mth.sqrt(1 - u * u) - 0.13F * CoreCurve.clamp(1 - Math.abs(u) * 5);
                    l.add(new float[] {Mth.sin(m + w) * e, Mth.cos(m + w) * e, 0});
                }
                for (int i = 1; i < 5; i++) l.add(new float[] {Mth.sin(m) * 0.10F * i, Mth.cos(m) * 0.10F * i, 1});
            }
        } else {
            for (int i = 0; i < 48; i++) l.add(new float[] {Mth.sin(i * Mth.TWO_PI / 48), Mth.cos(i * Mth.TWO_PI / 48), 0});
            for (int g = -1; g <= 1; g += 2) for (int i = 0; i < 8; i++) l.add(new float[] {0.36F * g + 0.17F * Mth.cos(i * Mth.PI / 7), 0.18F + 0.17F * Mth.sin(i * Mth.PI / 7), 1});
            for (int i = 0; i < 17; i++) l.add(new float[] {0.56F * Mth.cos(-Mth.PI * i / 16), -0.14F + 0.50F * Mth.sin(-Mth.PI * i / 16), 1});
        }
        float k = r / 20F, turn = h == Hana.SAKURA ? 0 : 0.12F * (hash(seed) - 0.5F);
        FxStyle ta = ten(a), tb = ten(b), glow = ten(a), ray = ya(a, 15);
        c.draw(48, (d, t, age) -> {
            Hanabi.shin(d, o, glow, ray, 5 * k, age, seed);
            float open = 1 - (float) Math.exp(-0.19F * age);
            for (int i = 0; i < l.size(); i++) {
                float[] p = l.get(i);
                float own = CoreCurve.clamp(CoreCurve.smooth((age - 27) / 18F) * 1.3F - 0.3F * hash(i * 3 + seed)), tw = age > 24 && hash((int) (age * 1.4F) * 19 + i) < 0.35F ? 0.3F : 1;
                if (own >= 1) continue;
                float px = p[0] * Mth.cos(turn) - p[1] * Mth.sin(turn), py = p[0] * Mth.sin(turn) + p[1] * Mth.cos(turn);
                d.billboard((p[2] == 0 ? ta : tb).heat(1.2F).alpha((1 - own) * tw), o.add(x.scale(px * r * open)).add(y.scale(py * r * open)).add(0, -0.05 * k * age, 0), 0.95F * k, 0);
            }
        });
    }
}
