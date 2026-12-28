package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.kenkai.Jiba;
import dev.kiso.ninkai.entity.yasha.kenkai.Moji;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 地に書かれた一字の場の絵。書かれている間はただの墨で、乾いた瞬間に色が差し、字の言うとおりの事が起こる。
 * 足を取る方は {@link KenAshi} が、同じ {@link #live} を見て行う。
 */
final class KenMoji {
    /** 一字。owari=消え始めた時（-1 なら生きている） how=消え方 */
    static final class Ji1 {
        final Jiba j;
        /** 字の上の向き（読む者から見て奥） */
        final Vec3 up;
        long owari = -1;
        int how;
        /** 擦れた向き */
        Vec3 kosure = Vec3.ZERO;

        Ji1(Jiba j, Vec3 up) {
            this.j = j;
            this.up = up;
        }
    }

    static final Map<Integer, Ji1> LIVE = new HashMap<>();
    @Nullable private static ClientLevel level;
    private static final FxRamp KAGERI = FxRamp.stops(0F, 0x0A0818, 0.5F, 0x2A2050, 1F, 0x8C7CD8);

    private KenMoji() {}

    static void register() {
        FxRegistry.register("yasha/ken/ji", KenMoji::ji);
        FxRegistry.register("yasha/ken/kie", KenMoji::kie);
        FxRegistry.register("yasha/ken/moeru", KenMoji::moeru);
        FxRegistry.register("yasha/ken/nemuke", KenMoji::nemuke);
        FxRegistry.register("yasha/ken/jibun", KenMoji::jibun);
    }

    /** 今、本当になっている敵の字のうち、その足元の物 */
    @Nullable
    static Moji at(Vec3 feet) {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null || l != level) return null;
        for (Ji1 x : LIVE.values()) if (x.j.id() > 0 && x.owari < 0 && x.j.makoto(l.getGameTime()) && x.j.holds(feet)) return x.j.moji();
        return null;
    }

    @Nullable
    static Jiba jiba(Vec3 feet) {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null || l != level) return null;
        for (Ji1 x : LIVE.values()) if (x.j.id() > 0 && x.owari < 0 && x.j.makoto(l.getGameTime()) && x.j.holds(feet)) return x.j;
        return null;
    }

    // ------------------------------------------------------------ 書く

    private static void ji(FxContext c) {
        if (level != c.level) {
            LIVE.clear();
            level = c.level;
        }
        int id = Math.round(c.param(0, 1));
        Moji m = Moji.at(Math.round(c.param(1, 0)));
        float r = c.param(2, 3);
        Vec3 up = c.dir.scale(-1);
        Jiba j = new Jiba(id, m, c.pos, r, 0, c.level.getGameTime());
        Ji1 x = new Ji1(j, up);
        LIVE.put(id, x);
        int life = Jiba.KAWAKU + m.life;
        NkSounds.play(c.level, c.pos, "yasha.ken.kaku", 0.9F, 0.94F + c.rand(0, 0.12F));
        c.draw(life + 60, (d, t, a) -> {
            float gone = x.owari < 0 ? CoreCurve.clamp((a - life - 6) / 14F) : CoreCurve.clamp((c.level.getGameTime() - x.owari + d.partial()) / nagasa(x.how));
            if (gone < 1) egaku(d, x, a, gone);
        });
        // 筆の運びにつれて、墨が跳ねる
        c.every(2, n -> {
            if (n >= Jiba.KAKU / 2 || x.owari >= 0) return;
            float a = c.rand(0, 360) * Mth.DEG_TO_RAD, q = r * 0.6F * c.rand(0.2F, 1);
            Sumi.tsubu(c, j.at().add(Mth.sin(a) * q, 0.12, Mth.cos(a) * q), 0.1F, UP, 50, 0.05F, 0.16F, 0.04F, 0.09F).burst(3);
        });
        c.after(Jiba.KAWAKU, () -> {
            if (x.owari < 0) kawaku(c, x);
        });
        c.every(2, n -> {
            int b = n * 2 - Jiba.KAWAKU;
            if (b >= 0 && b < m.life && x.owari < 0) kiku(c, x, b);
        });
    }

    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static float nagasa(int how) {
        return how == 4 ? 10 : how == 2 ? 26 : how == 3 ? 34 : 18;
    }

    /** 消えた字を片付ける */
    private static void kie(FxContext c) {
        Ji1 x = LIVE.remove(Math.round(c.param(0, 0)));
        if (x == null || x.owari >= 0) return;
        x.how = Math.round(c.param(1, 0));
        x.owari = c.level.getGameTime();
        Vec3 at = x.j.at(), g = new Vec3(at.x, Kami.top(at), at.z);
        float r = x.j.r();
        switch (x.how) {
            case 1 -> {
                Sumi.tsubu(c, g.add(0, 0.15, 0), 0.6F * r, UP, 70, 0.06F, 0.22F, 0.05F, 0.12F).burst(22);
                Sumi.shimi(c, at, r * 0.7F, 80);
            }
            case 2 -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.player.position().distanceToSqr(at) < 36) {
                    Vec3 v = mc.player.getDeltaMovement().multiply(1, 0, 1);
                    x.kosure = v.lengthSqr() < 1.0E-3 ? Vec3.directionFromRotation(0, mc.player.getYRot()) : v.normalize();
                } else x.kosure = x.up;
                NkSounds.play(c.level, at, "yasha.ken.harau", 0.9F, 1.2F);
                Vec3 k = x.kosure;
                Sumi.tsubu(c, g.add(0, 0.12, 0), 0.5F * r, k.add(0, 0.35, 0), 24, 0.12F, 0.34F, 0.05F, 0.13F).burst(30);
                Sumi.kiri(c, g.add(0, 0.25, 0), 0.5F * r, 0.4F, 1.0F, 0.6F).inherit(k.scale(0.10)).burst(8);
            }
            case 3 -> {
                NkSounds.play(c.level, at, "yasha.ken.shizuku", 0.9F, 0.8F);
                c.emit("water_droplet").ramp(FxRamp.WATER).glow(0.2F).at(g.add(0, 0.1, 0)).ring(r * 0.6F, 0.6F).upward(50).speed(0.06F, 0.18F).gravity(0.03F).life(10, 22).size(0.05F, 0.11F).streak(0.8F).pickFrame().burst(20);
            }
            case 4 -> {
                FxRamp iro = Ji.iro(x.j.moji());
                c.emit(FxStyle.spark().ramp(iro)).glow(1).bloom(0.7F).at(g.add(0, 0.1, 0)).ring(r * 0.7F, 0.6F).upward(20).speed(0.05F, 0.18F).drag(0.93F).life(10, 24).size(0.02F, 0.05F).burst(24);
            }
            default -> c.emit("smoke_ash").ramp(Ji.ima()).matte().at(g.add(0, 0.06, 0)).ring(r * 0.5F, 0.9F).upward(40).speed(0.01F, 0.05F).turbulence(0.006F, 0.6F).gravity(-0.0008F).drag(0.95F).life(20, 44).size(0.03F, 0.08F).pickFrame().tumble().spin(-6, 6).burst(18);
        }
    }

    // ------------------------------------------------------------ 字そのもの

    /** 字と、範囲の輪と、字ごとの景色。a=書き始めてから gone=消え 0..1 */
    private static void egaku(FxDraw d, Ji1 x, float a, float gone) {
        Jiba j = x.j;
        Moji m = j.moji();
        Vec3 at = j.at();
        float r = j.r(), kaki = CoreCurve.clamp(a / Jiba.KAKU), b = a - Jiba.KAWAKU, q = CoreCurve.clamp(b / 5F) * (1 - gone), hot = b < 0 ? 0 : (float) Math.exp(-b * 0.13F), h = r * 0.80F;
        FxRamp sumi = Ji.ima(), iro = Ji.iro(m);
        float teri = Ji.teri();
        // 範囲の輪。一筆で引かれる
        FxStyle wa = Sumi.obi(b < 0 ? sumi : iro, b < 0 ? teri : 0.75F);
        Ji.wa(d, at, r - 0.06F, 0.26F, 200, 350 * CoreCurve.smooth(a / 13F), wa.erode(0.05F + 0.95F * gone).alpha(b < 0 ? 0.75F : 0.95F), 0.014F);
        if (b < 0) Ji.wa(d, at, r - 0.22F, 0.05F, 190, 360 * CoreCurve.smooth((a - 6) / 14F), Sumi.obi(sumi, teri).alpha(0.45F), 0.014F);
        keshiki(d, x, b, q, hot);
        // 字。乾くと色が差す
        char c = m.ji;
        Vec3 up = x.up;
        float e = Ji.kaki(kaki * 1.02F), w = h;
        Vec3 p = at;
        if (x.how == 2 && gone > 0) {
            // 擦れて、滑った向きへ伸びて薄れる
            p = at.add(x.kosure.scale(1.6 * CoreCurve.out(gone)));
            e = Math.max(e, 0.15F + 0.85F * gone);
            for (int i = 1; i < 4; i++) Ji.chi(d, at.add(x.kosure.scale(0.5 * i * CoreCurve.out(gone))), up, h, Ji.ima(c).alpha(0.30F * (1 - gone)).erode(0.30F + 0.6F * gone), 0.010F + 0.002F * i);
        } else if (x.how == 3 && gone > 0) {
            p = at.add(0, 0, 0).subtract(up.scale(1.4 * gone));
            w = h * (1 + 0.5F * gone);
            e = Math.max(e, gone);
        } else if (gone > 0) e = Math.max(e, gone);
        if (m == Moji.SAKASA && b > 0) up = up.yRot(Mth.PI * CoreCurve.back(CoreCurve.clamp(b / 9F)));
        float al = 1 - 0.4F * gone;
        if (m != Moji.NASHI || b < 0) {
            Ji.chi(d, p, up, w * 1.06F, h * 1.06F, Ji.sumi(c).ramp(Kami.kami() == Kami.SHIRO ? Ji.USU : KAGERI).erode(e).alpha(0.35F * al), 0.010F);
            Ji.chi(d, p, up, w, h, Ji.ima(c).erode(e).alpha(al), 0.022F);
        }
        if (b > 0) {
            // 色は字の芯から差し、ひと呼吸ごとに明るむ
            float iki = 0.72F + 0.28F * Mth.sin(b * 0.16F);
            Ji.chi(d, p, up, w, h, Ji.hikaru(c, iro).glow(0.55F + 0.4F * hot).bloom(0.35F + 0.8F * hot).erode(Math.max(e, 0.45F * (1 - CoreCurve.clamp(b / 6F)))).alpha(al * (m == Moji.NASHI ? 0.35F : iki)), 0.030F);
            // 本当になる一瞬、字が地から抜けて立ちのぼる
            if (hot > 0.03F) {
                float k = CoreCurve.out(CoreCurve.clamp(b / 12F));
                Ji.tate(d, at.add(0, 0.6 + 1.5 * k, 0), x.up.scale(-1), r * (0.42F + 0.16F * k), Ji.hikaru(c, iro).glow(1).bloom(1).alpha(hot).erode(0.55F * k * k));
            }
        }
    }

    // ------------------------------------------------------------ 字の言うとおりの景色

    /** b=乾いてから q=強さ 0..1 hot=乾いた一瞬の熱 */
    private static void keshiki(FxDraw d, Ji1 x, float b, float q, float hot) {
        if (b < 0 || q <= 0) return;
        Jiba j = x.j;
        Vec3 at = j.at(), g = new Vec3(at.x, Kami.top(at), at.z);
        float r = j.r();
        FxRamp iro = Ji.iro(j.moji());
        switch (j.moji()) {
            case OMOI -> {
                Ji.men(d, at, r, FxStyle.tile("noise").ramp(KAGERI).glow(0).lit(0).alpha(0.62F * q).uvA(3, 2).soft(0), 0.006F);
                // 天から輪が降りて、地に押し付く
                for (int i = 0; i < 4; i++) {
                    float f = Mth.frac(b * 0.055F + i * 0.25F), y = 3.4F * (1 - f * f);
                    d.at(g.add(0, 0.05 + y, 0)).ring(Sumi.obi(iro, 0.7F).uvA(6, 1).erode(0.25F).alpha(0.75F * q * Mth.sin(f * Mth.PI)), r * 0.84F, r * 0.98F);
                }
                d.at(g).cylinder(FxStyle.tile("fude", "noise").ramp(iro).glow(0.5F).bloom(0.2F).uvA(9, 1).uvB(7, 1).scrollA(0, -0.10F).scrollB(0, -0.06F).edge(0, 0.45F).alpha(0.26F * q).soft(0), r, r, 3.4F);
            }
            case SUBERU -> {
                Ji.men(d, at, r * 1.02F, FxStyle.tile("koori", "noise").ramp(iro).glow(0.25F).bloom(0.1F).uvA(5, 2).uvB(3, 1).alpha(0.62F * q).soft(0), 0.008F);
                // 光の筋が、面の上を渡る
                for (int i = 0; i < 3; i++) {
                    float f = Mth.frac(b * 0.018F + i * 0.33F), s = (f * 2 - 1) * r, half = Mth.sqrt(Math.max(0, r * r - s * s)) * 0.92F;
                    Vec3 k = x.up.yRot(0.9F), n = new Vec3(-k.z, 0, k.x), p = g.add(k.scale(s)).add(0, 0.034, 0);
                    d.beam(FxStyle.strip().ramp(FxRamp.WHITE).glow(0.9F).bloom(0.3F).edge(0.3F, 0.4F).alpha(0.55F * q * Mth.sin(f * Mth.PI)).soft(0), p.add(n.scale(half)), p.subtract(n.scale(half)), 0.10F + 0.08F * i);
                }
            }
            case TOMARU -> {
                // 朱の札が六枚、釘で打ったように立つ
                for (int i = 0; i < 6; i++) {
                    float an = (i * 60 + 30) * Mth.DEG_TO_RAD, in = CoreCurve.back(CoreCurve.clamp((b - i * 0.8F) / 6F));
                    Vec3 o = new Vec3(Mth.sin(an), 0, Mth.cos(an)), p = at.add(o.scale(r * 0.96));
                    p = new Vec3(p.x, Kami.top(p) + 0.62 * in, p.z);
                    d.at(p).face(o.scale(-1)).rotZ(3 * Mth.sin(b * 0.09F + i)).quad(FxStyle.sprite("talisman").glow(0.35F).bloom(0.1F).lit(0.5F).alpha(q).soft(0), 0.30F, 0.62F * in);
                }
                for (int i = 0; i < 2; i++) d.at(g.add(0, 0.45 + 0.42 * i, 0)).rotY(b * (i == 0 ? 0.6F : -0.8F)).cylinder(FxStyle.sprite("seal_line").ramp(iro).glow(0.8F).bloom(0.4F).alpha(0.8F * q).soft(0), r * 0.94F, r * 0.94F, 0.16F);
                d.at(g.add(0, 0.02, 0)).rotY(-b * 0.4F).floor(FxStyle.sprite("seal_ring").ramp(iro).glow(0.7F).bloom(0.3F).alpha(0.7F * q).soft(0), r * 0.97F, r * 0.97F);
            }
            case SAKASA -> {
                Ji.men(d, at, r, FxStyle.tile("noise").ramp(FxRamp.stops(0F, 0x06281A, 1F, 0x2A9468)).glow(0.2F).alpha(0.42F * q).uvA(3, 2).soft(0), 0.006F);
                for (int i = 0; i < 4; i++) {
                    float f = Mth.frac(b * 0.040F + i * 0.25F), y = (float) (Jiba.TAKASA - 0.6) * f;
                    d.at(g.add(0, 0.05 + y, 0)).rotY(b * 5 + 90 * i).ring(Sumi.obi(iro, 0.8F).uvA(5, 1).erode(0.25F + 0.4F * f).alpha(0.8F * q * Mth.sin(f * Mth.PI)), r * (0.80F - 0.18F * f), r * (0.98F - 0.18F * f));
                }
                d.at(g).cylinder(FxStyle.tile("fude", "noise").ramp(iro).glow(0.6F).bloom(0.3F).uvA(7, 1).uvB(5, 1).scrollA(0.004F, 0.10F).scrollB(0, 0.06F).edge(0, 0.45F).alpha(0.34F * q).soft(0), r, r * 0.8F, (float) Jiba.TAKASA);
            }
            case MOERU -> {
                float f = CoreCurve.clamp(b / Moji.MOERU.life), n = r * (1 - f);
                Ji.men(d, at, r, FxStyle.tile("noise").ramp(FxRamp.stops(0F, 0x140804, 0.6F, 0x4A1C08, 1F, 0x8A3A10)).glow(0.3F * f).alpha((0.35F + 0.35F * f) * q).uvA(3, 2).soft(0), 0.006F);
                // 火の輪が縮まっていく。芯に届いた時に燃え上がる
                Ji.wa(d, at, Math.max(0.1F, n), 0.34F, b * 7, 360, FxStyle.tile("flame", "noise").ramp(FxRamp.FIRE).glow(1).bloom(0.7F).uvA(6, 1).uvB(4, 1).scrollA(0.02F, 0).edge(0, 0.35F).erode(0.12F).alpha(q).soft(0), 0.030F);
                Ji.wa(d, at, r, 0.30F, -b * 4, 360, FxStyle.tile("flame", "noise").ramp(FxRamp.FIRE).glow(0.9F).bloom(0.5F).uvA(8, 1).uvB(5, 1).edge(0, 0.35F).erode(0.35F - 0.25F * f).alpha(q).soft(0), 0.026F);
            }
            case NEMURU -> {
                Ji.men(d, at, r, FxStyle.tile("noise").ramp(FxRamp.stops(0F, 0x080C2A, 1F, 0x34489C)).glow(0.12F).alpha(0.55F * q).uvA(3, 2).soft(0), 0.006F);
                // 地に映った、欠けた月
                d.at(g.add(0, 0.026, 0)).rotY(b * 0.25F).floor(FxStyle.sprite("tsuki").ramp(iro).glow(0.7F).bloom(0.4F).alpha(0.40F * q).soft(0), r * 0.9F, r * 0.9F);
                for (int i = 0; i < 3; i++) d.at(g.add(0, 0.35 + 0.42 * i + 0.1 * Mth.sin(b * 0.05F + i), 0)).rotY(b * (0.7F - 0.4F * i)).discFlat(FxStyle.tile("smoke", "noise").ramp(iro).glow(0.25F).uvA(1.4F, 1.4F).uvB(1, 1).scrollA(0.004F, 0.002F).erode(0.34F).alpha(0.24F * q).soft(0.3F), r * (1.0F - 0.12F * i));
            }
            case NASHI -> {
                // 何も無い。紙さえも白く抜ける
                Ji.men(d, at, r, FxStyle.tile("noise").ramp(FxRamp.WHITE).heat(1.6F).glow(0.8F).bloom(0.05F).alpha(0.97F * q).uvA(2, 1).edge(0, 0).edgeSoft(0.5F).soft(0), 0.012F);
                d.at(g).cylinder(FxStyle.strip().ramp(FxRamp.WHITE).glow(0.8F).bloom(0.15F).edge(0, 0.5F).alpha(0.30F * q).soft(0), r, r, 2.8F);
            }
        }
        if (hot > 0.05F) {
            float k = CoreCurve.out(CoreCurve.clamp(b / 10F));
            Ji.wa(d, at, r * (0.9F + 0.6F * k), 0.5F, 0, 360, Sumi.obi(iro, 1).uvA(6, 1).erode(0.1F + 0.9F * k).alpha(hot), 0.034F);
        }
    }

    /** 乾いた瞬間 */
    private static void kawaku(FxContext c, Ji1 x) {
        Moji m = x.j.moji();
        Vec3 at = x.j.at(), g = new Vec3(at.x, Kami.top(at), at.z);
        float r = x.j.r();
        c.light(r + 3, Ji.akari(m), 1.3F, 14);
        c.emit(FxStyle.spark().ramp(Ji.iro(m))).glow(1).bloom(0.7F).at(g.add(0, 0.08, 0)).ring(r * 0.8F, 0.4F).upward(m == Moji.OMOI ? 80 : 24).speed(0.05F, 0.20F).drag(0.92F).gravity(m == Moji.SAKASA ? -0.01F : 0.008F).life(10, 24).size(0.02F, 0.05F).burst(26);
        if (m == Moji.OMOI) {
            FxScreen.shake(0.55F, 8, at, 16);
            c.emit("dust_kick").ramp(FxRamp.GREY).matte().at(g.add(0, 0.1, 0)).ring(r, 0.3F).outward().speed(0.10F, 0.24F).drag(0.84F).life(10, 22).size(0.2F, 0.5F).playSpeed().alpha(0.6F, Curve.HOLD_FADE).burst(18);
        }
    }

    /** 本当になっている間、二 tick ごとに */
    private static void kiku(FxContext c, Ji1 x, int b) {
        Vec3 at = x.j.at(), g = new Vec3(at.x, Kami.top(at), at.z);
        float r = x.j.r();
        FxRamp iro = Ji.iro(x.j.moji());
        switch (x.j.moji()) {
            case OMOI -> c.emit(FxStyle.spark().ramp(iro)).glow(0.7F).bloom(0.3F).at(g.add(0, 3.2, 0)).ring(r * 0.5F, 0.9F).dir(new Vec3(0, -1, 0), 2).speed(0.30F, 0.46F).life(7, 10).size(0.025F, 0.05F).streak(3.2F).dieOnHit().burst(2);
            case SUBERU -> {
                if (b % 6 == 0) c.emit("light_sparkle").ramp(FxRamp.WHITE).glow(1).bloom(0.5F).at(g.add(0, 0.08, 0)).ring(r * 0.5F, 0.9F).speed(0, 0).life(8, 16).size(0.08F, 0.20F).playSpeed().burst(2);
            }
            case TOMARU -> {
                if (b % 8 == 0) c.emit(FxStyle.spark().ramp(iro)).glow(1).bloom(0.5F).at(g.add(0, 0.3, 0)).ring(r * 0.94F, 0.05F).upward(20).speed(0.01F, 0.04F).life(12, 24).size(0.015F, 0.035F).burst(2);
            }
            case SAKASA -> {
                Sumi.tsubu(c, g.add(0, 0.05, 0), r * 0.75F, UP, 6, 0.06F, 0.18F, 0.04F, 0.11F).gravity(-0.010F).life(20, 34).burst(2);
                if (b % 6 == 0) c.emit("leaf_2").ramp(iro).glow(0.5F).at(g.add(0, 0.2, 0)).ring(r * 0.6F, 0.6F).upward(10).speed(0.05F, 0.12F).gravity(-0.004F).orbit(5).life(26, 40).size(0.06F, 0.12F).tumble().spin(-12, 12).burst(1);
            }
            case MOERU -> {
                float f = b / (float) Moji.MOERU.life;
                c.emit("fire_ember").ramp(FxRamp.FIRE).glow(1).bloom(0.6F).at(g.add(0, 0.08, 0)).ring(r * 0.55F, 0.9F).upward(24).speed(0.02F, 0.06F + 0.08F * f).turbulence(0.012F, 0.8F).gravity(-0.002F).drag(0.96F).life(14, 32).size(0.02F, 0.05F).playSpeed().burst(2 + Math.round(4 * f));
                if (b % 6 == 0) c.emit("smoke_loop").ramp(FxRamp.DARK_SMOKE).matte().soft(0.5F).at(g.add(0, 0.2, 0)).ring(r * 0.5F, 0.8F).upward(12).speed(0.03F, 0.06F).drag(0.97F).life(26, 44).size(0.35F, 0.8F).alpha(0.30F + 0.25F * f, Curve.HOLD_FADE).playSpeed().burst(1);
            }
            case NEMURU -> {
                if (b % 10 == 0) c.emit("butterfly").ramp(iro).glow(0.8F).bloom(0.4F).at(g.add(0, 0.4, 0)).ring(r * 0.7F, 0.4F).tangent().lift(0.012F).speed(0.02F, 0.045F).orbit(1.6F).turbulence(0.006F, 0.4F).life(50, 84).size(0.12F, 0.20F).playSpeed().randomStart().burst(1);
                if (b % 4 == 0) c.emit(FxStyle.spark().ramp(iro)).glow(0.9F).bloom(0.5F).at(g.add(0, 0.1, 0)).ring(r * 0.6F, 0.9F).upward(10).speed(0.006F, 0.02F).turbulence(0.004F, 0.4F).life(36, 60).size(0.012F, 0.03F).burst(1);
            }
            case NASHI -> { }
        }
    }

    // ------------------------------------------------------------ 燃え上がる

    private static void moeru(FxContext c) {
        Ji1 x = LIVE.remove(Math.round(c.param(0, 0)));
        if (x != null) {
            x.how = 4;
            x.owari = c.level.getGameTime();
        }
        float r = c.param(1, 3);
        Vec3 at = c.pos, g = new Vec3(at.x, Kami.top(at), at.z), up = x == null ? new Vec3(0, 0, -1) : x.up;
        NkSounds.play(c.level, at, "yasha.ken.moeagaru", 1.3F, 1);
        // 字の形のまま燃え立つ炎
        c.draw(22, (d, t, a) -> {
            float in = CoreCurve.out(CoreCurve.clamp(a / 4F)), gone = CoreCurve.clamp((a - 7) / 15F);
            Ji.chi(d, at, up, r * 0.86F, Ji.hikaru('燃', FxRamp.FIRE).glow(1).bloom(1).erode(gone), 0.03F);
            for (int i = 1; i <= 7; i++) {
                int k = i;
                float y = 0.34F * i * in;
                Vec3 p = g.add(0, y, 0);
                float e = Math.min(1, 0.10F * i + gone);
                if (i < 6) d.at(p).cloth(Ji.hikaru('燃', FxRamp.FIRE).glow(1).bloom(0.8F).erode(e).alpha(1 - 0.12F * i), 6, 6, (u, v, n) -> {
                    float w = r * 0.86F, px = (u * 2 - 1) * w, py = (1 - v * 2) * w, j = 0.06F * k;
                    n.set((float) (-up.z * px + up.x * py) + j * Mth.sin(a * 0.9F + v * 7 + k), j * Mth.sin(a * 0.7F + u * 8), (float) (up.x * px + up.z * py) + j * Mth.cos(a * 0.8F + u * 6 + k));
                });
if (i < 5) d.at(g).rotY(37 * i + a * (i % 2 == 0 ? 7 : -5)).cylinder(FxStyle.tile("flame", "noise").ramp(FxRamp.FIRE).glow(1).bloom(0.7F).uvA(4, 0.8F).uvB(3, 1).scrollA(0, 0.10F).scrollB(0, 0.05F).edge(0, 0.48F).erode(0.14F + 0.07F * i + 0.8F * gone).soft(0), r * (0.98F - 0.12F * i), r * (0.62F - 0.12F * i), (1.6F + 0.75F * i) * in);
            }
        });
        c.emit("fire_pillar").ramp(FxRamp.FIRE).glow(1).bloom(0.8F).at(g.add(0, 1.2, 0)).ring(r * 0.35F, 0.9F).upward(8).speed(0.05F, 0.14F).drag(0.92F).life(14, 22).size(1.0F, 1.9F).playSpeed().burst(5);
        c.emit("fire_tongue").ramp(FxRamp.FIRE).glow(1).bloom(0.8F).at(g.add(0, 0.5, 0)).ring(r * 0.75F, 0.3F).upward(16).speed(0.06F, 0.17F).drag(0.90F).life(10, 20).size(0.5F, 1.1F).playSpeed().burst(12);
        c.emit("fire_ember").ramp(FxRamp.FIRE).glow(1).bloom(0.7F).at(g.add(0, 0.3, 0)).ring(r * 0.6F, 0.8F).upward(34).speed(0.10F, 0.42F).turbulence(0.018F, 0.9F).drag(0.94F).life(18, 44).size(0.03F, 0.07F).playSpeed().burst(46);
        c.emit("smoke_billow").ramp(FxRamp.DARK_SMOKE).matte().soft(0.6F).at(g.add(0, 1.4, 0)).ring(r * 0.4F, 0.7F).upward(18).speed(0.05F, 0.12F).drag(0.95F).life(26, 50).size(0.8F, 1.6F).alpha(0.6F, Curve.HOLD_FADE).playSpeed().after(5).burst(7);
        c.light(r + 7, 0xFF8A3A, 2.0F, 20);
        FxScreen.shake(0.7F, 9, at, 20);
        // 焼け跡。紙が丸く焦げる
        c.draw(120, (d, t, a) -> Ji.men(d, at, r * 0.95F, FxStyle.tile("noise", "smoke").ramp(FxRamp.stops(0F, 0x080504, 0.7F, 0x2A1408, 1F, 0x7A3210)).glow(0).lit(0.3F).uvA(3, 2).uvB(2, 1).erode(0.15F + 0.85F * CoreCurve.clamp((a - 60) / 60F)).alpha(0.72F * CoreCurve.clamp(a / 6F)).soft(0), 0.010F));
    }

    // ------------------------------------------------------------ 体に効いた印

    /** 眠気。まぶたが下り、蝶が横切る */
    private static void nemuke(FxContext c) {
        Entity e = c.targetEntity();
        if (e == null) return;
        c.emit("butterfly").ramp(Ji.iro(Moji.NEMURU)).glow(0.9F).bloom(0.5F).at(over(e)).ring(0.6F, 0.4F).tangent().speed(0.02F, 0.05F).orbit(4).life(30, 50).size(0.12F, 0.18F).playSpeed().randomStart().burst(3);
        NkSounds.play(c.level, e.position(), "yasha.ken.neiki", 0.7F, 1);
    }

    /** 自分の字に掛かった。字が、本人の体に貼り付く */
    private static void jibun(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Moji m = Moji.at(Math.round(c.param(0, 0)));
        FxRamp iro = Ji.iro(m);
        c.draw(34, (d, t, a) -> {
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), p = e.getPosition(d.partial());
            float in = CoreCurve.back(CoreCurve.clamp(a / 6F)), gone = CoreCurve.clamp((a - 20) / 14F);
            Ji.tate(d, p.add(0, e.getBbHeight() + 0.75 + 0.3 * t, 0), cam.subtract(p), 0.62F * in, Ji.hikaru(m.ji, iro).glow(1).bloom(0.8F).erode(gone));
            Ji.tate(d, p.add(0, e.getBbHeight() + 0.75 + 0.3 * t, 0), cam.subtract(p), 0.80F * in + 0.7F * t, Ji.hikaru(m.ji, iro).glow(0.8F).bloom(0.4F).alpha(0.35F * (1 - t)).erode(0.4F + 0.6F * t));
        });
        c.emit(FxStyle.spark().ramp(iro)).glow(1).bloom(0.7F).body(e).upward(60).speed(0.05F, 0.16F).drag(0.92F).life(10, 24).size(0.02F, 0.05F).burst(26);
        NkSounds.play(c.level, e.position(), "yasha.ken.shu", 0.8F, 1.25F);
        if (m == Moji.MOERU) c.emit("fire_ember").ramp(FxRamp.FIRE).glow(1).bloom(0.6F).body(e).upward(30).speed(0.02F, 0.10F).turbulence(0.012F, 0.8F).gravity(-0.003F).drag(0.95F).life(14, 30).size(0.03F, 0.07F).playSpeed().rate(4, 50);
        if (m == Moji.NEMURU) c.every(18, n -> {
            if (n < 5) c.emit("butterfly").ramp(iro).glow(0.9F).bloom(0.5F).at(over(e)).ring(0.5F, 0.4F).tangent().lift(0.01F).speed(0.015F, 0.04F).orbit(3).life(40, 60).size(0.12F, 0.18F).playSpeed().randomStart().burst(1);
        });
    }

    /** 頭の少し上 */
    static FxAnchor over(Entity e) {
        return FxAnchor.at(e.position().add(0, e.getBbHeight() + 0.25, 0));
    }
}
