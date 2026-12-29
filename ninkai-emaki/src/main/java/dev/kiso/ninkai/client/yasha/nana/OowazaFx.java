package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import dev.kiso.ninkai.entity.yasha.nana.NanaWaza;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 名無の大技の絵: 星消し・天回り・夜の袖・星汲み・北斗七つ断ち */
final class OowazaFx {
    private static final Vec3 UP = Mizu.UP;

    private OowazaFx() {}

    static void register() {
        FxRegistry.register("yasha/nana/ashi", OowazaFx::ashi);
        FxRegistry.register("yasha/nana/yami_uchi", OowazaFx::yamiUchi);
        FxRegistry.register("yasha/nana/hoshi_modoru", OowazaFx::hoshiModoru);
        FxRegistry.register("yasha/nana/ama", OowazaFx::ama);
        FxRegistry.register("yasha/nana/ama_kaesu", OowazaFx::amaKaesu);
        FxRegistry.register("yasha/nana/ama_sode_mae", OowazaFx::amaSodeMae);
        FxRegistry.register("yasha/nana/ama_sode", OowazaFx::amaSode);
        FxRegistry.register("yasha/nana/yoru_mae", OowazaFx::yoruMae);
        FxRegistry.register("yasha/nana/yoru_ochi", OowazaFx::yoruOchi);
        FxRegistry.register("yasha/nana/yoru", OowazaFx::yoru);
        FxRegistry.register("yasha/nana/kumi", OowazaFx::kumi);
        FxRegistry.register("yasha/nana/kumi_taki", OowazaFx::kumiTaki);
        FxRegistry.register("yasha/nana/ooboshi", OowazaFx::ooboshi);
        FxRegistry.register("yasha/nana/tachi_mae", OowazaFx::tachiMae);
        FxRegistry.register("yasha/nana/tachi", OowazaFx::tachi);
        FxRegistry.register("yasha/nana/mita", OowazaFx::mita);
        FxRegistry.register("yasha/nana/tachi_owari", OowazaFx::tachiOwari);
    }

    // ------------------------------------------------------------ 星消し

    /** 指を一本折るたび、北斗が一つ、まわりの星を連れて消える。握り切ると、闇 */
    static void kesu(NanaButai b, FxContext c, int late) {
        Entity e = b.who;
        for (int i = 0; i < 7; i++) {
            int k = i, t = 22 + 8 * i - late;
            if (t < 1) continue;
            c.after(t, () -> {
                Hoshizora.kesu = k + 1;
                Hoshizora.nokoriTo = 1 - (k + 1) / 7.6F;
                Mizu.sound(c, e.position().add(0, 2, 0), "kieru", 0.8F, 1.10F - 0.05F * k);
                FxContext x = Mizu.of(e, e.position(), UP);
                x.draw(12, (d, u, a) -> {
                    Vec3 h = Mizu.hone(e, "hand_l", d.partial()).add(0, 0.25, 0);
                    d.billboard(Mizu.hoshi(Mizu.narai(k), 1 - u), h, 1.5F * (1 - u) * (1 - u) + 0.1F, k * 25);
                    d.billboard(FxStyle.ring(0.86F, 0.03F).ramp(Mizu.narai(k)).glow(1).bloom(0.5F).alpha(0.8F * (1 - u)).soft(0), h, 1.3F * (1 - u), 0);
                });
                Mizu.tsubu(x, Mizu.narai(k), Mizu.hone(e, "hand_l", 1), 0.2F, 0.01F, 0.05F).gravity(0.004F).burst(7);
                Suikyou.wa(e.position(), 0.3F);
            });
        }
        c.after(Math.max(1, 80 - late), () -> {
            if (b.now() == NanaWaza.HOSHIKESHI) b.yami(true, 12);
        });
    }

    /** 闇の足音。水に、履物の形の光と輪が残る */
    private static void ashi(FxContext c) {
        int k = Math.round(c.param(0, 0)), n = Math.round(c.param(1, 20));
        Entity e = c.entity();
        Vec3 g = Mizu.men(c.pos), f = e == null ? c.dir : Vec3.directionFromRotation(0, e.getYRot()), m = Mizu.migi(f);
        float s = k % 2 == 0 ? 0.16F : -0.16F, chikai = k / 4F;
        FxRamp r = k >= 4 ? Mizu.SHU : Mizu.HOSHI;
        Suikyou.wa(g, 1.1F + 0.5F * chikai, 0.24F, 34);
        c.draw(34, (d, t, a) -> {
            float al = Mizu.u(a / 2) * (1 - Mizu.u((a - 14) / 20));
            Vec3 o = g.add(m.scale(s)).add(0, 0.02, 0);
            d.at(o).face(f).floor(FxStyle.glow().ramp(r).heat(1.3F).glow(1).bloom(0.8F).alpha(al).soft(0), 0.17F, 0.36F);
            d.at(o.add(f.scale(-0.30))).face(f).floor(FxStyle.glow().ramp(r).heat(1.2F).glow(1).bloom(0.6F).alpha(0.8F * al).soft(0), 0.13F, 0.17F);
            for (int i = 0; i < 3; i++) {
                float q = (a - i * 4) / 26;
                if (q > 0 && q < 1) Mizu.wa(d, g, 0.2F + (2.4F + chikai) * Mizu.out(q), 0.05F * (1 - q) + 0.012F, Mizu.obi(r, (1 - q) * (0.95F - 0.2F * i)));
            }
        });
        Mizu.shizuku(c, g, 0.12F, UP, 30, 0.05F, 0.14F).burst(4);
        Hikari.oku(16, (h, a, t) -> h.ten(g, 0.7F, 0xDCE8FF, 1 - t));
        // 最後の足が踏んだら、すぐ来る。踏み切った所から相手へ、一筋
        if (k >= 4 && e != null) c.draw(n + 1, (d, t, a) -> d.at(g.add(f.scale(2.7))).face(f).floor(Mizu.ten(Mizu.SHU, 0.75F + 0.25F * t), 0.62F, 3.3F * Mizu.out(a / 2)));
    }

    /** 闇を裂く一太刀。その一瞬だけ、星空が戻って見える */
    private static void yamiUchi(FxContext c) {
        int i = Math.floorMod(Math.round(c.param(0, 0)), 7);
        Vec3 o = c.pos, f = c.dir, a0 = o.subtract(f), b0 = o.add(f.scale(4.6)), h = o.add(0, 1.25, 0), m = Mizu.migi(f);
        Mizu.suji(c, Mizu.HOSHI, 0xFFFFFF, a0, b0, 1.2F, 0.62F, 15);
        float kata = i % 2 == 0 ? 0.34F : -0.34F;
        Vec3 yoko = m.add(0, kata, 0).normalize();
        c.draw(13, (d, t, a) -> {
            Mizu.mikazuki(d, Mizu.ha(Mizu.HOSHI).heat(1.4F).alpha(1 - t).erode(0.04F + 0.9F * t * t), h, f, yoko, 3.1F + 0.5F * t, 0.75F, -92, 92);
            Mizu.mikazuki(d, Mizu.obi(Mizu.narai(i), 1 - t).heat(1.6F), h, f, yoko, 3.35F + 0.5F * t, 0.14F, -88, 88);
            d.billboard(Mizu.hoshi(Mizu.HOSHI, 1 - t), h.add(f.scale(1.6)), 3.4F * (1 - 0.5F * t), 12);
        });
        c.light(16, 0xCFDCFF, 1.6F, 9);
        // 稲光のように、空が一度だけ目をあける
        Hoshizora.nokori = Hoshizora.nokoriO = 0.85F;
        Mizu.shibuki(c, b0, 1.2F);
        if (c.param(1, 0) > 0) Mizu.hibana(c, Mizu.HOSHI, h.add(f.scale(2)), UP, 1.3F, 30);
        NanaWazaFx.yure(c, 0.45F, 6, o);
    }

    /** 星が戻る。水の底から、光が輪になって昇る */
    private static void hoshiModoru(FxContext c) {
        NanaButai b = NanaButai.of(c);
        if (b != null) b.yami(false, 46);
        Vec3 g = Mizu.men(c.pos);
        for (int i = 0; i < 3; i++) {
            int k = i;
            c.after(1 + 5 * i, () -> Suikyou.wa(g, 2.4F - 0.5F * k, 0.8F, 60));
        }
        c.draw(46, (d, t, a) -> {
            for (int i = 0; i < 3; i++) {
                float q = Mizu.u((a - i * 6) / 34);
                if (q > 0) Mizu.wa(d, g, 30 * Mizu.out(q), 0.5F * (1 - q) + 0.03F, Mizu.obi(Mizu.HOSHI, 0.9F * (1 - q)));
            }
            for (int i = 0; i < 7; i++) {
                float q = Mizu.u((a - 4 - i * 3) / 22), al = 1 - Mizu.u((a - 18 - i * 3) / 14);
                if (q <= 0 || al <= 0) continue;
                Vec3 s = Nana.hoshi(g, c.dir, 0.8, i), z = c.pos.add(Hoshizora.hoshi(i, d.partial()).scale(120));
                float go = q * q;
                d.beam(Mizu.obi(Mizu.narai(i), al).heat(1.3F), s.lerp(z, go * 0.55), s.lerp(z, go), 0.06F + 0.8F * go);
                d.billboard(Mizu.hoshi(Mizu.narai(i), al), s.lerp(z, go), 0.6F + 7 * go, 0);
            }
        });
        c.emit(FxStyle.spark().ramp(Mizu.HOSHI)).glow(1).bloom(0.7F).at(g).sphere(9).upward(10).speed(0.03F, 0.13F).life(30, 60).size(0.016F, 0.044F).alpha(Curve.BELL).burst(110);
    }

    // ------------------------------------------------------------ 天回り

    /** u tick 目の、星の輻の向き */
    private static double kaku(float kakudo, double t) {
        return kakudo + NanaWaza.mawari(t);
    }

    /** 空が回り、その星の筋が、四つの輻になって水の上まで降りてくる */
    private static void ama(FxContext c) {
        float kakudo = c.param(0, 0), uchi = (float) NanaWaza.AMA_UCHI, soto = (float) NanaWaza.AMA_SOTO;
        Vec3 g = Mizu.men(c.pos);
        int n = NanaWaza.AMA_OWARI + 16, ya = NanaWaza.AMA_YA;
        float[][] tsubu = new float[ya][13];
        for (float[] x : tsubu) for (int i = 0; i < x.length; i++) x[i] = c.rand(-0.4F, 0.4F);
        c.draw(n, (d, t, a) -> {
            boolean y = NanaWazaFx.yame(c, NanaWaza.AMAMAWARI);
            float in = Mizu.sm((a - NanaWaza.AMA_CUT + 14) / 20), al = y ? 0 : in * Mizu.u((n - a) / 16);
            if (al <= 0) return;
            float kae = Mizu.u((a - NanaWaza.AMA_KAESU + 16) / 4) * (1 - Mizu.u((a - NanaWaza.AMA_KAESU) / 8));
            double ima = kaku(kakudo, a);
            float hayasa = (float) (NanaWaza.mawari(a) - NanaWaza.mawari(a - 1));
            // 芯の側は、静か
            Mizu.wa(d, g, uchi, 0.07F, Mizu.obi(Mizu.HOSHI, 0.95F * al));
            d.at(g).floor(Mizu.ten(Mizu.HOSHI, 0.22F * al), uchi * 1.1F, uchi * 1.1F);
            for (int s = 0; s < ya; s++) {
                double w = ima + s * Mth.TWO_PI / ya;
                Vec3 f = new Vec3(Math.cos(w), 0, Math.sin(w)), a0 = g.add(f.scale(uchi)), b0 = g.add(f.scale(uchi + (soto - uchi) * in));
                float l = (float) a0.distanceTo(b0);
                // 当たる帯と、光の垣
                Mizu.kawa(d, a0, b0, 0.60F, Mizu.obi(Mizu.SHU, (0.34F + 0.5F * kae) * al));
                d.at(a0.lerp(b0, 0.5).add(0, 0.52, 0)).face(Mizu.migi(f)).quad(Mizu.itomaku(kae > 0.5F ? Mizu.SHU : Mizu.HOSHI, l, 0, 0.95F * al), l / 2, 0.54F);
                d.beam(Mizu.obi(Mizu.HOSHI, al).heat(1.5F), a0.add(0, 0.98, 0), b0.add(0, 0.98, 0), 0.055F);
                for (int i = 0; i < tsubu[s].length; i++) {
                    float r = uchi + 0.7F + i * 1.42F + tsubu[s][i];
                    if (r > uchi + l) break;
                    int iro = (i + s * 2) % 7;
                    Vec3 p = g.add(f.scale(r)).add(0, 0.98, 0);
                    d.billboard(Mizu.hoshi(Mizu.narai(iro), al), p, 0.52F + 0.24F * Mizu.hash(i + s * 17), 0);
                    // 星の尾。回った分だけ、弧になって残る
                    if (i % 2 == 0) {
                        double w1 = kaku(kakudo, a - 11) + s * Mth.TWO_PI / ya;
                        FxPath q = new FxPath();
                        for (int z = 0; z <= 9; z++) {
                            double v = Mth.lerp(z / 9.0, w1, w);
                            q.add(g.x + Math.cos(v) * r, p.y - 0.02, g.z + Math.sin(v) * r, 0.03F + 0.07F * z / 9F, z / 9F);
                        }
                        if (Math.abs(w - w1) > 0.01) d.ribbon(Mizu.obi(Mizu.narai(iro), 0.85F * al), q);
                    }
                }
                // 回る先を、矢の羽で示す
                float muki = Math.abs(hayasa) < 1e-4F ? 1 : Math.signum(hayasa);
                for (int i = 0; i < 3; i++) {
                    float r = 6 + 5 * i, u = Mth.frac(a / 14F + i * 0.3F);
                    double v = w + muki * (0.9 + 2.0 * u) / r;
                    Mizu.wa(d, g.add(Math.cos(v) * r, 0, Math.sin(v) * r), 0.16F, 0.05F, Mizu.obi(Mizu.HOSHI, 0.75F * Mth.sin(u * Mth.PI) * al));
                }
            }
        });
        Hikari.oku(n, (h, a, t) -> {
            float al = Mizu.sm((a - NanaWaza.AMA_CUT + 14) / 20) * Mizu.u((n - a) / 16);
            if (al <= 0 || NanaWazaFx.yame(c, NanaWaza.AMAMAWARI)) return;
            float w = (float) kaku(kakudo, a) * Mth.RAD_TO_DEG, w1 = (float) kaku(kakudo, a - 12) * Mth.RAD_TO_DEG;
            for (int s = 0; s < ya; s++) {
                float v = (w + s * 360F / ya) * Mth.DEG_TO_RAD;
                Vec3 f = new Vec3(Mth.cos(v), 0, Mth.sin(v));
                h.suji(g.add(f.scale(uchi)).add(0, 0.9, 0), g.add(f.scale(soto)).add(0, 0.9, 0), 0.26F, 0xCFDCFF, al);
                if (Math.abs(w - w1) > 1) for (int i = 0; i < 5; i++) h.yumi(g.add(0, 0.95, 0), uchi + 1.4F + 3.4F * i, 0.14F, w1 + s * 360F / ya, w + s * 360F / ya, Mizu.rgb((i * 2 + s) % 7), al);
            }
        });
        c.every(n, i -> {
            if (i < NanaWaza.AMA_CUT || i % 5 != 0 || NanaWazaFx.yame(c, NanaWaza.AMAMAWARI)) return;
            double w = kaku(kakudo, i) + (i / 5 % ya) * Mth.TWO_PI / ya;
            float r = c.rand(4, 17);
            Suikyou.wa(g.add(Math.cos(w) * r, 0, Math.sin(w) * r), 0.45F);
        });
    }

    /** 空が止まり、逆へ */
    private static void amaKaesu(FxContext c) {
        Vec3 g = Mizu.men(c.pos);
        c.draw(18, (d, t, a) -> {
            for (int i = 0; i < 3; i++) {
                float q = Mizu.u(t * 1.4F - i * 0.16F);
                if (q > 0) Mizu.wa(d, g, 21 * (1 - Mizu.out(q)) + 2.6F, 0.10F, Mizu.obi(i == 1 ? Mizu.HOSHI : Mizu.SHU, q * (1 - q) * 4));
            }
        });
        c.after(16, () -> {
            Suikyou.wa(g, 2.4F, 0.9F, 34);
            c.draw(14, (d, t, a) -> d.at(g).wave(Mizu.maku(Mizu.HOSHI, 0.20F + 0.78F * t, 1 - t).uvA(12, 1), 2.6F + 18 * Mizu.out(t), 0.8F, 0.8F * (1 - t)));
            NanaWazaFx.yure(c, 0.4F, 8, g);
        });
    }

    private static void amaSodeMae(FxContext c) {
        int n = Math.round(c.param(0, 18));
        float r = c.param(1, (float) NanaWaza.AMA_SODE_HIRO);
        Vec3 g = Mizu.men(c.pos);
        c.draw(n, (d, t, a) -> {
            if (!NanaWazaFx.yame(c, NanaWaza.AMAMAWARI)) NanaWazaFx.maru(d, g, r, t, 1);
        });
    }

    /** 夜の袖が、芯のまわりを低く払う */
    private static void amaSode(FxContext c) {
        float r = c.param(0, (float) NanaWaza.AMA_SODE_HIRO), from = c.rand(0, 360);
        Vec3 g = Mizu.men(c.pos);
        c.draw(16, (d, t, a) -> {
            float go = Mizu.out(a / 7), gone = Mizu.u((a - 5) / 11);
            sode(d, g.add(0, 0.30, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), r, from, from + 330 * go, 0.75F, gone);
            Mizu.wa(d, g, r * Mizu.out(t * 1.8F), 0.12F * (1 - t) + 0.02F, Mizu.obi(Mizu.HOSHI, 1 - t));
        });
        for (int i = 0; i < 5; i++) {
            float w = (from + i * 66) * Mth.DEG_TO_RAD;
            c.after(1 + i, () -> Mizu.shibuki(c, g.add(Mth.cos(w) * r * 0.8, 0, Mth.sin(w) * r * 0.8), 0.8F));
        }
        NanaWazaFx.yure(c, 0.35F, 6, g);
    }

    // ------------------------------------------------------------ 夜の袖

    /** 夜の布が弧を描いて走る。裏地は星空、縁は白い光 */
    private static void sode(FxDraw d, Vec3 o, Vec3 right, Vec3 up, float r, float from, float to, float haba, float gone) {
        if (Math.abs(to - from) < 2 || gone >= 1) return;
        Vec3 n = right.cross(up).normalize();
        for (int i = 0; i < 3; i++) {
            int k = i;
            int cols = Math.max(10, Math.round(Math.abs(to - from) / 8));
            FxStyle s = Mizu.yozora(Math.max(1, r * Math.abs(to - from) * 0.0052F), 0.9F, 0.96F * gone, (0.97F - 0.22F * k) * (1 - gone * gone));
            d.at(o).cloth(s, cols, 3, (u, v, w) -> {
                float a = Mth.lerp(u, from, to) * Mth.DEG_TO_RAD, q = Mth.sin(Math.min(1, u * 1.05F) * Mth.PI), rr = r - (haba + 1.9F * q) * v - 0.35F * k, h = (0.30F * Mth.sin(u * 14 + k * 2) * v + 0.25F * k) * q;
                Vec3 p = right.scale(Mth.cos(a) * rr).add(up.scale(Mth.sin(a) * rr)).add(n.scale(h));
                w.set((float) p.x, (float) p.y, (float) p.z);
                w.alpha = Math.min(1, u * 5) * Math.min(1, (1 - u) * 12);
            });
        }
        Mizu.mikazuki(d, Mizu.obi(Mizu.HOSHI, 1 - gone).heat(1.5F), o, right, up, r, 0.10F, from, to);
        int kazu = Math.max(4, Math.round(Math.abs(to - from) / 13));
        for (int i = 0; i < kazu; i++) {
            float u = (i + 0.5F) / kazu, a = Mth.lerp(u, from, to) * Mth.DEG_TO_RAD, rr = r - 0.4F - 1.6F * Mizu.hash(i * 3) * Mth.sin(u * Mth.PI);
            d.billboard(Mizu.hoshi(i % 3 == 0 ? Mizu.narai(i % 7) : Mizu.HOSHI, 1 - gone), o.add(right.scale(Mth.cos(a) * rr)).add(up.scale(Mth.sin(a) * rr)), 0.24F + 0.32F * Mizu.hash(i), 0);
        }
    }

    /** 薙ぎは首の高さの帯（伏せる）、返しは水すれすれの帯（跳ぶ）、落としは円（離れる） */
    private static void yoruMae(FxContext c) {
        Entity e = c.entity(), to = c.targetEntity();
        if (e == null) return;
        int i = Math.round(c.param(0, 0)), n = Math.round(c.param(1, 22));
        float r = c.param(2, (float) NanaWaza.YORU_SAKI);
        c.draw(n, (d, t, a) -> {
            if (NanaWazaFx.yame(c, NanaWaza.YORU)) return;
            Vec3 g = Mizu.men(e.getPosition(d.partial())), f = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), m = Mizu.migi(f);
            float in = Mizu.u(a / 5);
            if (i < 2) {
                float h = i == 0 ? 1.55F : 0.22F;
                KageFx.ougi(d, g, f, 0.8F, r, 94, Mizu.shuji((0.05F + 0.18F * t) * in));
                // 帯の高さが、避け方を教える
                for (int s = 0; s < 3; s++) Mizu.mikazuki(d, Mizu.obi(s == 1 ? Mizu.HOSHI : Mizu.SHU, 0.95F * in), g.add(0, h + (s - 1) * 0.10, 0), f, m, r * (0.62F + 0.36F * t), s == 1 ? 0.05F : 0.035F, -94, 94);
                float w = Mth.lerp(Mizu.sm(t), i == 0 ? 96 : -96, i == 0 ? 70 : -70);
                d.billboard(Mizu.hoshi(Mizu.HOSHI, in), g.add(f.scale(Mth.cos(w * Mth.DEG_TO_RAD) * r * 0.9)).add(m.scale(Mth.sin(w * Mth.DEG_TO_RAD) * r * 0.9)).add(0, h, 0), 0.7F + 0.9F * t, a * 6);
            } else if (to != null && a < n - 14) NanaWazaFx.maru(d, Mizu.men(to.getPosition(d.partial())), r, 0, 0.7F * in);
        });
    }

    private static void yoruOchi(FxContext c) {
        int n = Math.round(c.param(0, 14));
        float r = c.param(1, (float) NanaWaza.YORU_OCHI);
        Vec3 g = Mizu.men(c.pos);
        c.draw(n, (d, t, a) -> {
            if (NanaWazaFx.yame(c, NanaWaza.YORU)) return;
            NanaWazaFx.maru(d, g, r, t, 1);
            // 上から、夜が降りてくる
            d.at(g.add(0, 9 - 5.5 * t * t, 0)).rotY(a * 7).ring(Mizu.yozora(5, 1.2F, 0.4F - 0.3F * t, 0.9F * Mizu.u(t * 3)), 0.3F, r * (1.1F - 0.2F * t));
        });
    }

    private static void yoru(FxContext c) {
        int i = Math.round(c.param(0, 0));
        Vec3 g = Mizu.men(c.pos), f = c.dir, m = Mizu.migi(f);
        float r = (float) NanaWaza.YORU_SAKI;
        if (i < 2) {
            float s = i == 0 ? 1 : -1, h = i == 0 ? 1.65F : 0.45F;
            Vec3 o = g.add(0, h, 0), up = m.add(0, 0.06 * s, 0).normalize();
            c.draw(20, (d, t, a) -> {
                float go = Mizu.out((a + 1) / 5), gone = Mizu.u((a - 5) / 15);
                sode(d, o, f, up, r, 104 * s - 208 * s * Math.max(0, go * 1.4F - 0.4F) * 0.5F, 104 * s - 208 * s * go, 1.5F, gone);
            });
            // 払った風で、水が扇なりに立つ
            for (int k = 0; k < 9; k++) {
                float w = (96 - 24 * k) * s * Mth.DEG_TO_RAD, l = r * (0.62F + 0.30F * Mizu.hash(k));
                Vec3 p = g.add(f.scale(Mth.cos(w) * l)).add(m.scale(Mth.sin(w) * l));
                c.after(1 + k / 2, () -> Mizu.shibuki(c, p, i == 0 ? 0.6F : 1.1F));
            }
            Suikyou.wa(g, 1.8F, 0.9F, 24);
            NanaWazaFx.yure(c, 0.45F, 7, g);
            return;
        }
        // 落とし: 夜がひと塊、落ちて、星がこぼれる
        float q = (float) NanaWaza.YORU_OCHI, from = c.rand(0, 360);
        c.draw(26, (d, t, a) -> {
            float go = Mizu.out(a / 6), gone = Mizu.u((a - 6) / 20);
            for (int k = 0; k < 2; k++) d.at(g).rotY(from + 40 * k + a * (k * 2 - 1) * 2).lathe(Mizu.yozora(7, 1.1F, 0.01F + 0.96F * gone, (0.98F - 0.2F * k) * (1 - gone * gone)), 72, 8, (u, v, o1) -> {
                float hida = Mth.sin(u * Mth.TWO_PI * 9) * 0.16F * v + Mth.sin(u * Mth.TWO_PI * 5 + 1) * 0.12F * v, r1 = q * (0.35F + 0.85F * go);
                o1.set(r1 * (0.12F + 0.98F * v) * (1 + hida * 0.5F), (2.7F * (1 - go) + 0.35F) * (1 - v * v) + 0.9F * Mth.sin(v * Mth.PI) * (1 - 0.6F * go) + 0.35F * hida + 0.04F, 1, 1);
            });
            Mizu.wa(d, g, q * 1.15F * go, 0.35F * (1 - t) + 0.02F, Mizu.obi(Mizu.HOSHI, 1 - t));
            d.billboard(Mizu.hoshi(Mizu.HOSHI, 1 - Mizu.u(a / 10)), g.add(0, 0.6, 0), 4.2F * (1 - 0.5F * t), 0);
        });
        for (int k = 0; k < 7; k++) Mizu.tsubu(c, Mizu.narai(k), g.add(0, 0.4, 0), 0.8F, 0.12F, 0.42F).gravity(0.014F).dir(UP, 70).burst(11);
        Mizu.shibuki(c, c.pos, 2.4F);
        Mizu.shizuku(c, g, 1.6F, UP, 50, 0.16F, 0.50F).burst(70);
        Suikyou.wa(g, 3.0F, 0.8F, 40);
        c.light(18, 0xB8C8FF, 1.5F, 14);
        NanaWazaFx.yure(c, 1.0F, 12, g);
    }

    // ------------------------------------------------------------ 星汲み

    /** 柄杓の様子: 時・根元の高さ・傾き（度。0 で横に寝て、口は上） */
    private static final float[][] SHAKU = {{0, 6.6F, 24}, {16, 7.0F, 12}, {40, 6.4F, -36}, {52, 6.2F, -30}, {84, 5.2F, 96}, {122, 5.0F, 92}, {146, 5.2F, 128}, {210, 5.2F, 141}, {276, 5.2F, 136}, {287, 5.6F, 74}, {295, 4.6F, 22}, {330, 4.6F, 10}};
    private static final float SHAKU_K = 0.86F;
    /** 滝の落ちる所と、その前 */
    @Nullable private static Vec3 taki, takiO;
    private static long takiT;
    private static final Vec3[] SORA = new Vec3[7];

    private static float kagi(float t, int j) {
        for (int i = 1; i < SHAKU.length; i++) if (t < SHAKU[i][0]) {
            float u = Mizu.sm((t - SHAKU[i - 1][0]) / (SHAKU[i][0] - SHAKU[i - 1][0]));
            return Mth.lerp(u, SHAKU[i - 1][j], SHAKU[i][j]);
        }
        return SHAKU[SHAKU.length - 1][j];
    }

    /** 柄杓の星。o=名無の足元、x=柄杓の張る面の横 */
    private static Vec3 shaku(Vec3 o, Vec3 x, float t, double hx, double hy) {
        double u = (hx - Nana.HOKUTO[6][0]) * SHAKU_K, v = (hy - Nana.HOKUTO[6][1]) * SHAKU_K;
        float w = kagi(t, 2) * Mth.DEG_TO_RAD;
        double p = u * Mth.cos(w) - v * Mth.sin(w), q = u * Mth.sin(w) + v * Mth.cos(w);
        return o.add(x.scale(p)).add(0, kagi(t, 1) + q, 0);
    }

    private static void kumi(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        taki = takiO = null;
        int n = NanaWaza.KUMI_HOSHI + 6 * NanaWaza.KUMI_AIDA + 6, owari = NanaWaza.KUMI_OWARI, hajime = NanaWaza.KUMI_HAJIME;
        double[] nm = new double[4];
        for (int i = 0; i < 4; i++) {
            nm[0] += Nana.HOKUTO[i][0] / 4;
            nm[1] += Nana.HOKUTO[i][1] / 4;
        }
        c.draw(n, (d, t, a) -> {
            if (NanaWazaFx.yame(c, NanaWaza.HOSHIKUMI)) return;
            float in = Mizu.u((a - 4) / 14), mitasu = Mizu.u((a - 86) / 34) * (1 - 0.55F * Mizu.u((a - hajime) / (owari - hajime))) * (1 - Mizu.u((a - owari) / 10)), chiru = Mizu.u((a - NanaWaza.KUMI_HOSHI) / 10);
            Vec3 f = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), x = Mizu.migi(f), o = e.getPosition(d.partial()).subtract(f.scale(2.6));
            Vec3[] h = new Vec3[7];
            for (int i = 0; i < 7; i++) SORA[i] = h[i] = shaku(o, x, a, Nana.HOKUTO[i][0], Nana.HOKUTO[i][1]);
            float sen = in * (1 - chiru);
            // 星をつなぐ、柄と器の骨
            for (int i = 0; i < 6; i++) d.beam(Mizu.obi(Mizu.HOSHI, sen).heat(1.25F), h[i], h[i + 1], i < 3 ? 0.10F : 0.13F);
            d.beam(Mizu.obi(Mizu.HOSHI, sen).heat(1.25F), h[3], h[0], 0.10F);
            for (int i = 0; i < 7; i++) if (a < NanaWaza.KUMI_HOSHI + i * NanaWaza.KUMI_AIDA) d.billboard(Mizu.hoshi(Mizu.narai(i), in), h[i], 1.35F + 0.12F * Mth.sin(a * 0.4F + i), 0);
            // 器は、水の膜。汲んだ星が透ける
            for (int s = -1; s <= 1; s += 2) {
                int z = s;
                Vec3 m = h[0].add(h[1]).add(h[2]).add(h[3]).scale(0.25);
                d.at(m).cloth(Mizu.maku(Mizu.MIZU, 0.10F, 0.62F * sen).uvA(2, 2).glow(0.45F + 0.4F * mitasu), 12, 8, (u, v, w) -> {
                    Vec3 p = h[0].lerp(h[3], u).lerp(h[1].lerp(h[2], u), v).subtract(m).add(f.scale(z * 1.25 * Math.sqrt(Math.max(0, 1 - (2 * u - 1) * (2 * u - 1))) * Math.sqrt(Math.max(0, 1 - v * v * v))));
                    w.set((float) p.x, (float) p.y, (float) p.z);
                });
            }
            if (mitasu > 0.02F) {
                Vec3 m = shaku(o, x, a, nm[0], nm[1]);
                d.billboard(Mizu.ten(Mizu.HOSHI, 0.8F * mitasu * sen), m, 2.4F, 0);
                for (int i = 0; i < 26; i++) {
                    if (i / 26F > mitasu) break;
                    Vec3 p = shaku(o, x, a, nm[0] + (Mizu.hash(i) - 0.5) * 3.0, nm[1] + (Mizu.hash(i + 40) - 0.55) * 1.7).add(f.scale((Mizu.hash(i + 80) - 0.5) * 1.6));
                    d.billboard(Mizu.hoshi(Mizu.narai(i % 7), sen * (0.7F + 0.3F * Mth.sin(a * 0.5F + i))), p, 0.36F + 0.3F * Mizu.hash(i + 9), 0);
                }
            }
            // 天の星が、器へ流れ込む
            if (a > 80 && a < 124) for (int i = 0; i < 18; i++) {
                float u = Mth.frac((a - 80) / 17F + Mizu.hash(i)), al = Mth.sin(u * Mth.PI) * Mizu.u((a - 80) / 8) * Mizu.u((124 - a) / 8);
                Vec3 ku = h[0].lerp(h[3], 0.5), s = ku.add(x.scale((Mizu.hash(i + 5) - 0.7) * 34)).add(f.scale((Mizu.hash(i + 6) - 0.6) * 26)).add(0, 15 + 12 * Mizu.hash(i + 7), 0);
                float q = u * u, q0 = Math.max(0, u - 0.16F);
                d.beam(Mizu.obi(Mizu.narai(i % 7), al), s.lerp(ku, q0 * q0), s.lerp(ku, q), 0.10F);
            }
            // 滝
            float ta = Mizu.u((a - hajime + 8) / 12) * Mizu.u((owari + 6 - a) / 10);
            if (ta > 0 && taki != null && takiO != null) takiKaku(d, h[3].lerp(h[0], 0.18), Mizu.men(takiO.lerp(taki, Mizu.u((c.level.getGameTime() - takiT + d.partial()) / 4))), a, ta);
        });
        // 汲む時の水
        c.after(38, () -> {
            Vec3 b = Mizu.men(kuchi(e, 40));
            Mizu.shibuki(c, b, 2.6F);
            Suikyou.wa(b, 2.6F, 0.5F, 46);
        });
        for (int i = 0; i < 5; i++) {
            int k = i;
            c.after(48 + 5 * i, () -> Mizu.shizuku(c, kuchi(e, 48 + 5 * k), 1.2F, UP.scale(-1), 30, 0.01F, 0.08F).burst(12));
        }
        c.every(owari, i -> {
            if (i < hajime || taki == null || NanaWazaFx.yame(c, NanaWaza.HOSHIKUMI)) return;
            Vec3 g = Mizu.men(taki);
            c.emit(FxStyle.spark().ramp(Mizu.narai(i % 7))).glow(1).bloom(0.8F).at(g.add(0, 7, 0)).sphere(1.4F).dir(UP.scale(-1), 5).speed(0.5F, 0.8F).life(9, 13).size(0.03F, 0.06F).streak(3).burst(3);
            c.emit(FxStyle.spark().ramp(Mizu.narai(i * 3 % 7))).glow(1).bloom(0.7F).at(g).ring(1.6F, 0.4F).dir(UP, 55).speed(0.08F, 0.26F).gravity(0.018F).drag(0.95F).life(12, 26).size(0.016F, 0.042F).burst(4);
            if (i % 4 == 0) Mizu.shizuku(c, g, 1.4F, UP, 45, 0.10F, 0.30F).burst(6);
            if (i % 6 == 0) Suikyou.wa(g, 1.1F, 0.35F, 24);
        });
        Hikari.oku(n, (h, a, t) -> {
            if (SORA[0] == null || a < 6 || NanaWazaFx.yame(c, NanaWaza.HOSHIKUMI)) return;
            float al = 1 - Mizu.u((a - NanaWaza.KUMI_HOSHI) / 10);
            for (int i = 0; i < 7; i++) {
                if (a < NanaWaza.KUMI_HOSHI + i * NanaWaza.KUMI_AIDA) h.hoshi(SORA[i], 1.3F, Mizu.rgb(i), 0.9F);
                if (i < 6) h.suji(SORA[i], SORA[i + 1], 0.16F, 0xCFDCFF, 0.7F * al);
            }
            h.suji(SORA[3], SORA[0], 0.16F, 0xCFDCFF, 0.7F * al);
            if (taki != null && a > hajime && a < owari) h.suji(SORA[3], Mizu.men(taki), 0.9F, 0xCFDCFF, 0.6F);
        });
    }

    /** t tick 目の、器の底 */
    private static Vec3 kuchi(Entity e, float t) {
        Vec3 f = Vec3.directionFromRotation(0, e.getYRot());
        return shaku(e.position().subtract(f.scale(2.6)), Mizu.migi(f), t, 0.3, -1.2);
    }

    /** 器の口から、足元へ落ちる星の滝 */
    private static void takiKaku(FxDraw d, Vec3 s, Vec3 g, float a, float al) {
        float r = (float) NanaWaza.KUMI_HIRO;
        NanaWazaFx.maru(d, g, r, Mth.frac(a / 12), al);
        FxPath p = new FxPath(), q = new FxPath();
        Vec3 h = new Vec3(g.x, Math.max(s.y, g.y + 9) + 0.8, g.z);
        for (int i = 0; i <= 14; i++) {
            float u = i / 14F, v = 1 - u;
            Vec3 x = s.scale(v * v).add(h.scale(2 * u * v)).add(g.scale(u * u));
            float w = Mth.lerp(u, 0.55F, r * 0.62F) * Mizu.u(al * 3 - u * 1.4F);
            p.add(x.x, x.y, x.z, w, al);
            q.add(x.x, x.y, x.z, w * 0.5F, al);
        }
        d.tube(FxStyle.tile("water", "noise").ramp(Mizu.HOSHI).heat(0.9F).glow(0.75F).bloom(0.3F).uvA(2, 5).uvB(3, 3).scrollA(0.004F, 0.11F).edge(0.02F, 0.3F).erode(0.34F).alpha(0.62F).soft(0.1F), p, 12);
        d.ribbon(FxStyle.tile("flame", "noise").ramp(Mizu.HOSHI).heat(1.25F).glow(1).bloom(0.7F).uvA(5, 1).uvB(3, 1).scrollA(-0.14F, 0).edge(0.03F, 0.28F).erode(0.30F).soft(0), q);
        for (int i = 0; i < 22; i++) {
            float u = Mth.frac(a / 15 + Mizu.hash(i)), v = 1 - u, w = (float) Math.pow(u, 1.4) * r * 0.7F, z = i * 2.4F + a * 0.12F;
            Vec3 x = s.scale(v * v).add(h.scale(2 * u * v)).add(g.scale(u * u)).add(Mth.cos(z) * w, 0, Mth.sin(z) * w);
            d.billboard(Mizu.hoshi(Mizu.narai(i % 7), al), x, 0.40F + 0.35F * Mizu.hash(i + 3), 0);
        }
        d.at(g).rotY(a * 11).wave(Mizu.maku(Mizu.HOSHI, 0.26F, 0.9F * al).uvA(8, 1), r * 1.05F, 0.7F, 1.0F);
        d.at(g).floor(Mizu.ten(Mizu.HOSHI, 0.6F * al), r * 1.2F, r * 1.2F);
    }

    private static void kumiTaki(FxContext c) {
        takiO = taki == null ? c.pos : taki;
        taki = c.pos;
        takiT = c.level.getGameTime();
    }

    /** 柄杓の星が一つずつ外れて、落ちる */
    private static void ooboshi(FxContext c) {
        int n = Math.round(c.param(0, NanaWaza.KUMI_OCHI)), i = Mth.clamp(Math.round(c.param(2, 0)), 0, 6);
        float r = c.param(1, (float) NanaWaza.KUMI_HOSHI_HIRO);
        Vec3 g = Mizu.men(c.pos), s = SORA[i] == null ? g.add(0, 14, 0) : SORA[i], h = s.lerp(g, 0.45).add(0, 13, 0);
        FxRamp q = Mizu.narai(i);
        int rgb = Mizu.rgb(i);
        java.util.function.Function<Float, Vec3> michi = u -> s.scale((1 - u) * (1 - u)).add(h.scale(2 * u * (1 - u))).add(g.scale(u * u));
        c.draw(n + 1, (d, t, a) -> {
            if (NanaWazaFx.yame(c, NanaWaza.HOSHIKUMI)) return;
            NanaWazaFx.maru(d, g, r, Math.min(1, a / n), 1);
            float u = Math.min(1, a / n);
            Vec3 p = michi.apply(u);
            FxPath z = new FxPath();
            for (int k = 0; k <= 10; k++) {
                Vec3 v = michi.apply(Math.max(0, u - 0.26F * (1 - k / 10F)));
                z.add(v.x, v.y, v.z, 0.06F + 0.55F * k / 10F, k / 10F);
            }
            d.ribbon(Mizu.ha(q).uvA(3, 1).heat(1.2F).erode(0.12F), z);
            d.ribbon(Mizu.obi(Mizu.HOSHI, 0.8F).edge(0.32F, 0.46F).heat(1.4F), z);
            d.billboard(Mizu.hoshi(q, 1), p, 2.4F + 0.3F * Mth.sin(a * 2), 0);
            d.billboard(Mizu.ten(Mizu.HOSHI, 0.9F), p, 1.1F, 0);
        });
        Hikari.oku(n, (l, a, t) -> {
            l.hoshi(michi.apply(t), 2.4F, rgb, 1);
            l.suji(michi.apply(Math.max(0, t - 0.2F)), michi.apply(t), 0.5F, rgb, 0.9F);
        });
        c.after(n, () -> {
            if (NanaWazaFx.yame(c, NanaWaza.HOSHIKUMI)) return;
            float from = c.rand(0, 360);
            // 星形に、水と光が割れる
            for (int k = 0; k < 7; k++) {
                float w = (from + k * 360F / 7) * Mth.DEG_TO_RAD;
                Vec3 f = new Vec3(Mth.cos(w), 0.34, Mth.sin(w)).normalize();
                c.draw(15, (d, t, a) -> d.at(g).face(f).rotX(90).spike(Mizu.ha(q).uvA(2, 2).heat(1.2F).alpha(1 - t).erode(0.06F + 0.9F * t * t), 0.34F * (1 - 0.6F * t), r * 1.7F * Mizu.out(a / 3), 5, 0, 0));
            }
            c.draw(18, (d, t, a) -> {
                d.billboard(Mizu.hoshi(q, 1 - t), g.add(0, 0.5, 0), 5.0F * (1 - 0.45F * t), from);
                Mizu.wa(d, g, r * 1.35F * Mizu.out(t * 1.5F), 0.30F * (1 - t) + 0.02F, Mizu.obi(q, 1 - t));
                d.at(g).rotY(from).wave(Mizu.maku(q, 0.16F + 0.82F * t, 1 - t).uvA(9, 1), r * (0.3F + 0.9F * Mizu.out(t)), 0.7F, 1.7F * Mth.sin(Mizu.u(t * 1.2F + 0.1F) * Mth.PI * 0.85F));
            });
            Mizu.tsubu(c, q, g.add(0, 0.4, 0), 0.4F, 0.10F, 0.42F).gravity(0.012F).burst(46);
            Mizu.shibuki(c, c.pos, 1.7F);
            Suikyou.wa(g, 2.4F, 0.5F, 40);
            Mizu.sound(c, c.pos, "furu", 1, 0.90F + 0.05F * i);
            c.light(r * 6, rgb, 1.8F, 14);
            NanaWazaFx.yure(c, i == 6 ? 0.9F : 0.45F, 8, g);
        });
    }

    // ------------------------------------------------------------ 北斗七つ断ち

    /** 斬った線が、一本ずつ残って、北斗になる */
    private static final Vec3[][] SEN = new Vec3[7][];
    private static int kakari;

    private static void tachiMae(FxContext c) {
        int n = Math.round(c.param(0, NanaWaza.TACHI_MAE)), i = Mth.clamp(Math.round(c.param(1, 0)), 0, 6), mae = Math.round(c.param(2, -1));
        Entity to = c.targetEntity();
        if (i == 0) {
            java.util.Arrays.fill(SEN, null);
            kakari++;
        }
        Vec3 a0 = Mizu.men(c.pos), b0 = Mizu.men(c.target), f = b0.subtract(a0).normalize(), m = Mizu.migi(f);
        c.draw(n, (d, t, a) -> {
            if (NanaWazaFx.yame(c, NanaWaza.NANATACHI)) return;
            float go = Mizu.out(a / 5);
            Mizu.kawa(d, a0, a0.lerp(b0, go), 1.10F, Mizu.shuji(0.10F + 0.28F * t));
            for (int s = -1; s <= 1; s += 2) Mizu.kawa(d, a0.add(m.scale(1.1 * s)), a0.lerp(b0, go).add(m.scale(1.1 * s)), 0.035F, Mizu.obi(Mizu.SHU, 0.95F));
            Mizu.kawa(d, a0, a0.lerp(b0, t), 0.09F, Mizu.obi(Mizu.narai(i), 1));
            d.at(a0).floor(Mizu.hoshi(Mizu.narai(i), go), 1.1F, 1.1F);
            d.at(b0).floor(Mizu.hoshi(Mizu.narai((i + 1) % 7), t), 1.1F, 1.1F);
        });
        // 前の応えは、もう通じない。頭の上に、斜線を引いて示す
        if (mae >= 0 && mae < 7 && to != null) {
            c.draw(n + 3, (d, t, a) -> {
                Vec3 p = new Vec3(to.getX(), to.getY(), to.getZ()).lerp(to.getPosition(d.partial()), 1).add(0, 2.75, 0);
                float al = Mizu.u(a / 3) * Mizu.u((n + 3 - a) / 3);
                d.billboard(NanaFx.ji(mae, 0.55F * al), p, 0.40F, 0);
                d.billboard(FxStyle.ring(0.84F, 0.05F).ramp(Mizu.SHU).glow(1).bloom(0.4F).alpha(al).soft(0), p, 0.62F, 0);
                d.at(p).faceCamera().rotZ(-42).quad(Mizu.obi(Mizu.SHU, al), 0.60F * Mizu.out(a / 5), 0.05F);
            });
        }
    }

    private static void tachi(FxContext c) {
        int i = Mth.clamp(Math.round(c.param(0, 0)), 0, 6), k = Math.round(c.param(2, -1)), id = kakari;
        boolean ok = c.param(1, 0) > 0, tome = i == 6;
        Vec3 a0 = c.pos, b0 = c.target, f = b0.subtract(a0).normalize(), o = a0.lerp(b0, 0.55).add(0, 1.2, 0), m = Mizu.migi(f);
        SEN[i] = new Vec3[] {Mizu.men(a0), Mizu.men(b0)};
        Mizu.suji(c, Mizu.narai(i), Mizu.rgb(i), a0, b0, 1.25F, tome ? 0.95F : 0.55F, tome ? 22 : 15);
        Mizu.suji(c, Mizu.HOSHI, 0xFFFFFF, a0, b0, 1.0F, 0.22F, 12);
        if (tome) {
            c.draw(22, (d, t, a) -> {
                float gone = Mizu.u((a - 4) / 18);
                // 縦一文字。空と水を、まとめて割る
                for (int s = -1; s <= 1; s += 2) d.beam(Mizu.obi(Mizu.HOSHI, 1 - gone).heat(1.6F), o.subtract(0, 1.2, 0).add(m.scale(0.35 * s * gone)), o.add(m.scale(1.6 * s * gone)).add(0, 26 * Mizu.out(a / 5), 0), 0.5F * (1 - gone) + 0.02F);
                Mizu.mikazuki(d, Mizu.ha(Mizu.HOSHI).heat(1.4F).alpha(1 - gone).erode(0.04F + 0.92F * gone), o, f, UP, 4.6F + 1.2F * t, 1.3F, 124, -70);
                d.billboard(Mizu.hoshi(Mizu.HOSHI, 1 - gone), o, 6.5F * (1 - 0.5F * t), 0);
            });
            for (int s = 0; s < 5; s++) {
                Vec3 p = a0.lerp(b0, s / 4.0);
                c.after(1 + s, () -> Mizu.shibuki(c, p, 1.5F));
            }
            c.light(24, 0xDCE8FF, 2, 14);
        }
        // 線は消えずに残る
        c.draw(170, (d, t, a) -> {
            if (id != kakari || SEN[i] == null) return;
            float al = Mizu.u(a / 6) * Mizu.u((170 - a) / 30);
            Mizu.kawa(d, SEN[i][0], SEN[i][1], 0.05F, Mizu.obi(ok ? Mizu.narai(i) : Mizu.SHU, 0.75F * al));
            d.at(SEN[i][0].lerp(SEN[i][1], 0.5)).floor(Mizu.hoshi(ok ? Mizu.narai(i) : Mizu.SHU, al), 0.9F, 0.9F);
        });
        if (ok && k >= 0) Mizu.tsubu(c, Mizu.narai(k), o, 0.5F, 0.04F, 0.2F).burst(14);
        NanaWazaFx.yure(c, tome ? 1.0F : 0.3F, tome ? 12 : 5, o);
    }

    /** 同じ応えを見切られた。字が朱に変わって、斜めに割れる */
    private static void mita(FxContext c) {
        Entity to = c.targetEntity();
        int k = Mth.clamp(Math.round(c.param(0, 0)), 0, 6);
        if (to == null) return;
        c.draw(26, (d, t, a) -> {
            Vec3 p = to.getPosition(d.partial()).add(0, 2.75, 0);
            float in = Mizu.out(a / 3), gone = Mizu.u((a - 9) / 17), s = 0.75F + 0.5F * (1 - in);
            for (int h = -1; h <= 1; h += 2) {
                // 上と下に、斜めにずれてゆく
                FxStyle j = FxStyle.texture(Hoshizora.E).window(k * 64 / 512F, (h > 0 ? 64 : 96) / 256F, (k + 1) * 64 / 512F, (h > 0 ? 96 : 128) / 256F).tint(0xFF6A48).glow(1).bloom(0.7F).lit(0).soft(0).alpha(1 - gone);
                d.at(p).faceCamera().rotZ(-18).move(0.55 * h * gone, 0.5 * s * h * (1 + 0.4 * gone), 0).quad(j, s, s * 0.5F);
            }
            d.at(p).faceCamera().rotZ(-18).quad(Mizu.obi(Mizu.HOSHI, 1 - gone).heat(1.6F), 2.2F * in, 0.06F * (1 - gone));
        });
        Mizu.tsubu(c, Mizu.SHU, to.position().add(0, 2.6, 0), 0.4F, 0.05F, 0.22F).burst(22);
        if (NanaWazaFx.jibun(c)) FxScreen.vignette(0x5A1010, 0.45F, 3, 14);
    }

    /** 終わり。残った線が北斗に組み上がり、応えた数だけ、星が空へ帰る */
    private static void tachiOwari(FxContext c) {
        int kazu = Mth.clamp(Math.round(c.param(0, 0)), 0, 7);
        Entity e = c.entity();
        Vec3 g = Mizu.men(c.pos), f = e == null ? c.dir : Vec3.directionFromRotation(0, e.getYRot());
        Vec3[][] moto = new Vec3[7][];
        System.arraycopy(SEN, 0, moto, 0, 7);
        kakari++;
        c.draw(66, (d, t, a) -> {
            float u = Mizu.sm(a / 16), al = Mizu.u((66 - a) / 14);
            for (int i = 0; i < 7; i++) {
                Vec3 h = Nana.hoshi(g, f, Nana.HABA, i).add(0, 0.02, 0), h1 = Nana.hoshi(g, f, Nana.HABA, i == 3 ? 0 : Math.min(6, i + 1)).add(0, 0.02, 0);
                Vec3 p = moto[i] == null ? h : moto[i][0].lerp(h, u), q = moto[i] == null ? h1 : moto[i][1].lerp(h1, u);
                if (i < 6) Mizu.kawa(d, p, q, 0.06F, Mizu.obi(Mizu.HOSHI, 0.9F * al));
                if (i == 3) Mizu.kawa(d, h, Nana.hoshi(g, f, Nana.HABA, 4).add(0, 0.02, 0), 0.06F, Mizu.obi(Mizu.HOSHI, 0.9F * al * u));
                boolean kaeru = i < kazu;
                float go = (float) Math.pow(Mizu.u((a - 20 - i * 3) / 26), 2.2);
                Vec3 z = c.pos.add(Hoshizora.hoshi(i, d.partial()).scale(120));
                if (!kaeru) d.at(h).floor(Mizu.hoshi(Mizu.SHU, 0.7F * al), 0.7F, 0.7F);
                else {
                    d.billboard(Mizu.hoshi(Mizu.narai(i), al), p.lerp(z, go), 0.9F + 7 * go, 0);
                    if (go > 0) d.beam(Mizu.obi(Mizu.narai(i), al), p.lerp(z, go * 0.6), p.lerp(z, go), 0.08F + 0.8F * go);
                }
            }
        });
        Suikyou.wa(g, 2.0F, 0.5F, 50);
    }
}
