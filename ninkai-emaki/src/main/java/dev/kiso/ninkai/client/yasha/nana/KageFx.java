package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.entity.yasha.nana.NanaWaza;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 影写し。水に映った六人の夜叉が、一人ずつ、一手だけ貸す。
 * 見た目はどれも、あの時の技を水と星で写した物。答えも、あの時のまま。
 */
final class KageFx {
    private static final Vec3 UP = Mizu.UP;
    /** 六人の色 */
    private static final int[] RGB = {0xB8D4F0, 0xFFD08A, 0xFF7C94, 0xE8E2D4, 0xFFB45C, 0xB8D8C4};
    private static final FxRamp[] IRO = new FxRamp[6];

    static {
        for (int i = 0; i < 6; i++) IRO[i] = Mizu.iro(RGB[i]);
    }

    /** 今、手を貸している一人 */
    @Nullable private static Hitokage ima;

    private KageFx() {}

    static void register() {
        FxRegistry.register("yasha/nana/kage", KageFx::kage);
        FxRegistry.register("yasha/nana/kage_ito", KageFx::ito);
        FxRegistry.register("yasha/nana/kage_ji", KageFx::ji);
        FxRegistry.register("yasha/nana/kage_tama", KageFx::tama);
    }

    static void owaru() {
        if (ima != null) ima.kieru(6);
        ima = null;
    }

    private static boolean yame(FxContext c) {
        return NanaWazaFx.yame(c, NanaWaza.KAGE);
    }

    /** u tick 目（芸の始まりから）に、まだ続いていれば */
    private static void toki(FxContext c, int u, Runnable r) {
        c.after(Math.max(1, u - NanaWaza.KAGE_CUT), () -> {
            if (!yame(c)) r.run();
        });
    }

    /** 水から、一人が引き起こされる */
    private static void kage(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        owaru();
        int k = Mth.clamp(Math.round(c.param(0, 0)), 0, 5), owari = NanaWaza.KAGE_OWARI - NanaWaza.KAGE_CUT;
        Vec3 f = c.dir, p = c.pos.add(f.scale(1.35)), g = Mizu.men(p);
        String[] tatsu = {"shino_iai", "dai_kamae", "kuri_kamae", "ken_kamae", "tamao_kamae", "tetsu_kamae_te"};
        Suikyou.kakusu(e, true);
        c.after(owari + 4, () -> Suikyou.kakusu(e, false));
        Hitokage h = ima = Hitokage.tateru(k, p, Hitokage.muki(f), true, true).tatsu(tatsu[k]).iro(FxRamp.mix(0xFFFFFF, RGB[k], 0.45F), 0.8F).koi(0.84F, 0.07F).owari(owari);
        // 手から昇る水の衣
        c.draw(26, (d, t, a) -> {
            float up = Mizu.out(a / 10), gone = Mizu.u((a - 8) / 18);
            for (int i = 0; i < 2; i++) d.at(g).rotY(a * (9 - 15 * i)).tornado(Mizu.maku(i == 0 ? Mizu.HOSHI : IRO[k], 0.22F + 0.76F * gone, 0.85F * (1 - gone)).uvA(3, 1.5F).scrollA(0, -0.08F), 0.95F - 0.2F * i, 0.5F, 2.7F * up, 0.12F, 0.7F);
            Mizu.wa(d, g, 0.4F + 2.4F * Mizu.out(t), 0.07F * (1 - t) + 0.02F, Mizu.obi(IRO[k], 1 - t));
        });
        Mizu.shibuki(c, p, 1.3F);
        Mizu.shizuku(c, g, 0.6F, UP, 22, 0.10F, 0.34F).burst(26);
        // 立っている間、足元に色の輪が灯る
        c.draw(owari, (d, t, a) -> {
            if (yame(c)) return;
            float al = Mizu.u(a / 10) * Mizu.u((owari - a) / 8);
            Mizu.wa(d, g, 1.05F, 0.05F, Mizu.obi(IRO[k], 0.85F * al));
            d.at(g).rotY(a * 1.5F).ring(FxStyle.tile("fude", "noise").ramp(IRO[k]).glow(0.9F).bloom(0.3F).uvA(5, 1).edge(0, 0.3F).erode(0.42F).alpha(0.7F * al).soft(0), 1.15F, 1.45F);
        });
        switch (k) {
            case 0 -> shino(c, h, p, f);
            case 1 -> dai(c, h, p);
            case 2 -> {
                for (int t : NanaWaza.K_KURI) {
                    toki(c, t - 26, () -> h.odoru("kuri_te_utsu", 0.7F));
                    toki(c, t - 14, () -> h.odoru("kuri_hiku", 1));
                }
            }
            case 3 -> {
                for (int t : NanaWaza.K_KEN) toki(c, t, () -> h.odoru("ken_kaku", 1.6F));
            }
            case 4 -> {
                for (int t : NanaWaza.K_TAMA) toki(c, t - 9, () -> h.odoru("tamao_nageru", 1.15F));
            }
            default -> tetsu(c, h, p);
        }
    }

    /** 目で追って向き直る */
    private static void ou(FxContext c, Hitokage h, Vec3 p, java.util.function.IntPredicate itsu) {
        Entity to = c.targetEntity(), e = c.entity();
        h.ugoki(a -> {
            if (to != null && e != null && itsu.test(a + NanaWaza.KAGE_CUT)) h.oku(p, Mth.rotLerp(0.25F, h.yaw, Hitokage.muki(p, to.position())));
        });
    }

    // ------------------------------------------------------------ 篠突「音断ち」: 動いた者だけが斬られる

    private static void shino(FxContext c, Hitokage h, Vec3 p, Vec3 f0) {
        int utsu = NanaWaza.K_SHINO - NanaWaza.KAGE_CUT, tomaru = utsu - 26;
        Entity e = c.entity();
        ou(c, h, p, t -> t < NanaWaza.K_SHINO - 6);
        toki(c, NanaWaza.K_SHINO - 3, () -> h.odoru("shino_ittou", 1));
        Vec3 g = Mizu.men(c.pos);
        // 銀の雨。鯉口が鳴ると、宙で止まる
        var r = c.random;
        int n = 150;
        float[][] ame = new float[n][];
        for (int i = 0; i < n; i++) ame[i] = new float[] {(r.nextFloat() - 0.5F) * 30, r.nextFloat() * 9, (r.nextFloat() - 0.5F) * 30, 0.34F + 0.5F * r.nextFloat(), 0.7F + 0.6F * r.nextFloat()};
        c.draw(utsu + 14, (d, t, a) -> {
            if (yame(c) && a < utsu) return;
            float in = Mizu.u(a / 8), al = in * Mizu.u((utsu + 14 - a) / 10);
            // 落ちた道のり。止まる所で、ゆっくり零になる
            float q = a < tomaru ? a : tomaru + 3 * Mizu.out((a - tomaru) / 6), o = a < utsu ? 0 : (a - utsu) * 1.3F, naga = a < tomaru ? 1 : Math.max(0.10F, 1 - (a - tomaru) / 5);
            FxStyle s = Mizu.obi(IRO[0], 0.85F * al).edge(0.2F, 0.4F);
            for (float[] m : ame) {
                float y = 9 - Mth.positiveModulo(9 - m[1] + q * m[4] * 0.55F + o, 9);
                Vec3 v = g.add(m[0], y, m[2]);
                d.beam(s, v, v.add(0, m[3] * naga + 0.03, 0), 0.016F);
            }
            if (a > tomaru && a < utsu && e != null) {
                // 静けさの扇。動けば、ここが斬られる
                float k = (a - tomaru) / 26F;
                ougi(d, g, Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), 0.6F, 14, 78, FxStyle.tile("noise").ramp(IRO[0]).calm(0.8F).glow(0.8F).bloom(0.1F).uvA(8, 3).alpha(0.08F + 0.14F * k).edge(0.02F, 0.10F).soft(0));
                for (int i = 0; i < 3; i++) Mizu.wa(d, g, 14 * (1 - Mth.frac(k + i / 3F)), 0.03F, Mizu.obi(IRO[0], 0.8F * Mth.frac(k + i / 3F)));
            }
        });
        toki(c, NanaWaza.K_SHINO, () -> {
            Vec3 f = e == null ? f0 : Vec3.directionFromRotation(0, e.getYRot()), o = c.pos.add(0, 1.15, 0), m = Mizu.migi(f);
            c.draw(16, (d, t, a) -> {
                float go = Mizu.out(a / 3), gone = Mizu.u((a - 4) / 12);
                for (int i = 0; i < 3; i++) Mizu.mikazuki(d, Mizu.ha(IRO[0]).uvA(5, 1).heat(1.25F - 0.2F * i).alpha((0.9F - 0.25F * i) * (1 - gone)).erode(0.12F + 0.10F * i + 0.85F * gone), o.add(0, 0.05 * i, 0), f, m, (13.6F - 1.0F * i) * (0.45F + 0.55F * go), 0.62F, 80 - 160 * go, 84);
                Mizu.mikazuki(d, Mizu.obi(Mizu.HOSHI, 1 - gone).heat(1.7F), o, f, m, 14 * (0.45F + 0.55F * go), 0.16F, 80 - 160 * go, 84);
            });
            float yaw = (float) (Mth.atan2(f.z, f.x) * Mth.RAD_TO_DEG);
            Hikari.oku(12, (q, a, t) -> q.yumi(o, 13.6F * (0.45F + 0.55F * Mizu.out(a / 3)), 1.2F, yaw - 80, yaw + 80, RGB[0], 1 - t));
            NkSounds.play(c.level, p, "yasha.shino.gin", 1, 1);
            Suikyou.wa(p, 2.0F, 0.8F, 30);
            NanaWazaFx.yure(c, 0.5F, 7, p);
        });
    }

    /** 水に寝かせた扇。f を芯に、左右 kaku 度 */
    static void ougi(FxDraw d, Vec3 g, Vec3 f, float uchi, float soto, float kaku, FxStyle s) {
        Vec3 m = Mizu.migi(f);
        d.at(g).cloth(s, 24, 3, (u, v, w) -> {
            float a = Mth.lerp(u, -kaku, kaku) * Mth.DEG_TO_RAD, r = Mth.lerp(v, uchi, soto), x = Mth.cos(a) * r, y = Mth.sin(a) * r;
            w.set((float) (f.x * x + m.x * y), 0, (float) (f.z * x + m.z * y));
        });
    }

    // ------------------------------------------------------------ 大鐘坊「渾ね鐘」: 三つの音の輪

    private static void dai(FxContext c, Hitokage h, Vec3 p) {
        int[] ts = NanaWaza.K_DAI;
        Vec3 g = Mizu.men(c.pos), kane = p.add(c.dir.scale(1.5)).add(0, 0.55, 0);
        int naga = ts[2] - NanaWaza.KAGE_CUT + 16;
        // 水でできた鐘が、影の前に吊り下がる
        float[] uta = {-99};
        c.draw(naga, (d, t, a) -> {
            if (yame(c)) return;
            float in = Mizu.out((a - 6) / 10), al = Math.min(in, Mizu.u((naga - a) / 8)), furu = uta[0] < 0 ? 0 : Mth.sin((a - uta[0]) * 1.9F) * 7 * (float) Math.exp(-(a - uta[0]) * 0.16F);
            if (al <= 0) return;
            for (int s = 0; s < 2; s++) {
                int z = s;
                d.at(kane.add(0, 2.1, 0)).face(c.dir).rotX(furu).move(0, -2.1 * in, 0).lathe(s == 0 ? Mizu.maku(IRO[1], 0.10F, 0.80F * al).uvA(4, 2).glow(0.5F) : Mizu.obi(IRO[1], 0.8F * al), 28, 10, (u, v, o) -> {
                    float y = v * 1.75F, w = 0.62F - 0.10F * v - 0.42F * (float) Math.pow(v, 7) + 0.07F * (float) Math.pow(1 - v, 6);
                    o.set(z == 0 ? w : w + 0.015F, z == 0 ? y : 0.16F + 0.06F * v + (v > 0.5F ? 0.85F : 0), 1, 1);
                });
            }
            d.beam(Mizu.obi(IRO[1], 0.7F * al), kane.add(0, 1.8, 0), kane.add(0, 7, 0), 0.05F);
        });
        for (int i = 0; i < ts.length; i++) {
            int k = i;
            toki(c, ts[i] - 9, () -> h.odoru("dai_tsuku", 1));
            toki(c, ts[i], () -> {
                uta[0] = ts[k] - NanaWaza.KAGE_CUT;
                NkSounds.play(c.level, kane, "yasha.dai.tsuku", 1, 1 + 0.06F * k);
                NanaWazaFx.namiWa(c, c.pos, 1, (float) NanaWaza.K_DAI_HAYASA, 20, 0.70F, IRO[1]);
                c.draw(16, (d, t, a) -> {
                    for (int q = 0; q < 3; q++) d.billboard(FxStyle.ring(0.90F, 0.05F).ramp(IRO[1]).glow(1).bloom(0.6F).alpha((1 - t) * (0.9F - 0.25F * q)).soft(0), kane.add(0, 0.9, 0), (0.8F + 4.2F * Mizu.out(t)) * (1 - 0.22F * q), 0);
                });
                NanaWazaFx.yure(c, 0.4F, 7, g);
            });
        }
    }

    // ------------------------------------------------------------ 繰音「綾取り」: 糸と糸の間に立つ

    private static void ito(FxContext c) {
        int n = Math.round(c.param(0, 26));
        float haba = c.param(1, (float) NanaWaza.K_KURI_HABA);
        Vec3 g = Mizu.men(c.pos), f = c.dir, m = Mizu.migi(f);
        float ta = 2.4F, sue = 13;
        for (int i = -4; i <= 4; i++) {
            Vec3 o = g.add(m.scale(i * haba)), a0 = o.subtract(f.scale(sue)), b0 = o.add(f.scale(sue));
            float okure = Math.abs(i) * 0.9F, fuse = c.rand(0, 6.28F);
            c.draw(n + 16, (d, t, a) -> {
                if (a < n && yame(c)) return;
                float go = Mizu.out((a - okure) / 9), k = Mizu.u(a / n), hit = a - n;
                if (hit < 0) {
                    // 水の上に張られてゆく紅い糸。近づくほど、高く朱く
                    Mizu.kawa(d, a0, a0.lerp(b0, go), 0.55F, Mizu.obi(Mizu.SHU, (0.10F + 0.22F * k) * go));
                    for (int s = 0; s < 3; s++) {
                        Vec3 y = new Vec3(0, 0.12 + ta * k * s / 3F, 0);
                        d.beam(Mizu.obi(IRO[2], 0.95F * go).edge(0.25F, 0.42F), a0.add(y), a0.lerp(b0, go).add(y), 0.028F);
                    }
                } else {
                    float gone = hit / 16, yu = Mth.sin(hit * 2.2F + fuse) * 0.10F * (1 - gone);
                    for (int s = 0; s < 5; s++) {
                        Vec3 y = new Vec3(0, 0.12 + ta * s / 4F, 0).add(m.scale(yu * (s % 2 == 0 ? 1 : -1)));
                        d.beam(Mizu.obi(IRO[2], (1 - gone) * (1 - gone)).heat(1.3F).edge(0.2F, 0.44F), a0.add(y), b0.add(y), 0.036F * (1 - gone) + 0.008F);
                    }
                    d.at(o.add(0, ta / 2, 0)).face(m).quad(Mizu.itomaku(IRO[2], sue * 2, 0.35F + 0.6F * gone, 0.62F * (1 - gone)), sue, ta / 2);
                }
            });
        }
        c.after(n, () -> {
            if (yame(c)) return;
            NkSounds.play(c.level, c.pos, "yasha.kuri.itohari", 1, 1.05F);
            for (int i = -4; i <= 4; i++) Suikyou.wa(g.add(m.scale(i * haba)), 0.5F);
            c.emit(FxStyle.spark().ramp(IRO[2])).glow(1).bloom(0.7F).at(g.add(0, 1, 0)).box(9, 1, 9).dir(UP, 60).speed(0.02F, 0.08F).life(12, 26).size(0.014F, 0.036F).burst(46);
            NanaWazaFx.yure(c, 0.3F, 5, c.pos);
        });
    }

    // ------------------------------------------------------------ 硯海「止」: 書き上がる前に、紙から出る

    private static void ji(FxContext c) {
        int n = Math.round(c.param(0, NanaWaza.K_KEN_KAKU));
        float r = c.param(1, (float) NanaWaza.K_KEN_HIRO);
        Entity e = c.entity();
        Vec3 g = Mizu.men(c.pos), ue = e == null ? new Vec3(0, 0, 1) : c.pos.subtract(e.position()).multiply(1, 0, 1).normalize();
        FxRamp sumi = FxRamp.stops(0F, 0x1A1C26, 0.4F, 0x6C7080, 0.75F, 0xE8E2D4, 1F, 0xFFFFFF);
        NkSounds.play(c.level, c.pos, "yasha.ken.kaku_haya", 0.9F, 1);
        c.draw(n + 34, (d, t, a) -> {
            if (a < n && yame(c)) return;
            float kaki = Mizu.u(a / (n - 5)), hit = a - n, gone = Mizu.u((hit - 10) / 24), al = Mizu.u(a / 5) * (1 - gone);
            NanaWazaFx.maru(d, g, r, hit < 0 ? a / n : 1, hit < 0 ? 1 : 1 - Mizu.u(hit / 6));
            // 水の上の紙と、書き進む「止」
            d.at(g.add(0, 0.01, 0)).floor(FxStyle.disc().ramp(Mizu.KURO).glow(0.05F).lit(0).alpha(0.55F * al).soft(0), r * 0.97F, r * 0.97F);
            d.at(g.add(0, 0.03, 0)).face(ue).rotX(-90).quad(FxStyle.sprite("kotodama").frame(2).ramp(hit < 0 ? sumi : Mizu.SHU).glow(0.9F).bloom(hit < 0 ? 0.25F : 0.8F).erode(1 - kaki + gone).alpha(al).soft(0), r * 0.80F, r * 0.80F);
            if (hit >= 0 && hit < 16) {
                // 字が起き上がって、縛る
                float q = hit / 16;
                for (int i = 0; i < 6; i++) {
                    float w = i * Mth.TWO_PI / 6 + 0.3F;
                    Vec3 b = g.add(Mth.cos(w) * r * 0.9, 0, Mth.sin(w) * r * 0.9);
                    FxPath s = new FxPath();
                    for (int z = 0; z <= 8; z++) {
                        float v = z / 8F * Mizu.out(q * 4);
                        s.add(Mth.lerp(v, b.x, g.x), g.y + 2.4 * Mth.sin(v * 2.2F), Mth.lerp(v, b.z, g.z), 0.16F * (1 - 0.5F * v), 1 - q);
                    }
                    d.ribbon(FxStyle.tile("fude", "noise").ramp(sumi).glow(0.6F).bloom(0.2F).uvA(2, 1).edge(0.05F, 0.3F).erode(0.1F + 0.85F * q).soft(0), s);
                }
            }
        });
        c.after(n, () -> {
            if (yame(c)) return;
            Mizu.shibuki(c, c.pos, 1.5F);
            NkSounds.play(c.level, c.pos, "yasha.ken.shimiru", 0.9F, 1);
            NanaWazaFx.yure(c, 0.35F, 6, c.pos);
        });
    }

    // ------------------------------------------------------------ 玉緒「百連星」: 印の外へ、走り続ける

    private static void tama(FxContext c) {
        int n = Math.round(c.param(0, NanaWaza.K_TAMA_TOBU)), i = Math.round(c.param(2, 0));
        float r = c.param(1, (float) NanaWaza.K_TAMA_HIRO);
        Vec3 g = Mizu.men(c.pos), o = ima == null ? c.entity() == null ? g.add(0, 2, 0) : c.entity().position().add(0, 2, 0) : ima.at.add(0, 2, 0);
        FxRamp q = Mizu.narai(new int[] {1, 2, 5, 3, 0}[i % 5]);
        int rgb = Mizu.rgb(new int[] {1, 2, 5, 3, 0}[i % 5]);
        double ta = 5.5;
        c.draw(n, (d, t, a) -> {
            if (yame(c)) return;
            NanaWazaFx.maru(d, g, r, t, 1);
            FxPath s = new FxPath();
            for (int k = 0; k <= 9; k++) {
                float v = Math.max(0, t - 0.20F * (1 - k / 9F));
                Vec3 p = o.lerp(g, v).add(0, ta * 4 * v * (1 - v), 0);
                s.add(p.x, p.y, p.z, 0.03F + 0.16F * k / 9F, k / 9F);
            }
            d.ribbon(Mizu.obi(q, 1).heat(1.2F), s);
            Vec3 p = o.lerp(g, t).add(0, ta * 4 * t * (1 - t), 0);
            d.at(p).rotY(a * 20).rotX(a * 14).sphere(FxStyle.tile("noise").ramp(q).heat(1.15F).glow(0.9F).bloom(0.3F).uvA(3, 2).soft(0).solid(true), 0.26F);
            d.billboard(Mizu.hoshi(q, 0.9F), p, 0.9F + 0.2F * Mth.sin(a * 2), 0);
        });
        Hikari.oku(n, (h, a, t) -> h.ten(o.lerp(g, t).add(0, ta * 4 * t * (1 - t), 0), 0.7F, rgb, 1));
        c.after(n, () -> {
            if (yame(c)) return;
            Vec3 m = g.add(0, 1.1, 0);
            // 菊に開く
            for (int s = 0; s < 2; s++) {
                float v = s == 0 ? 0.42F : 0.26F;
                c.emit(FxStyle.spark().ramp(s == 0 ? q : Mizu.HOSHI)).glow(1).bloom(0.9F).at(m).sphere(0.05F).outward().speed(v * 0.9F, v).drag(0.86F).gravity(0.006F).life(16, 26).size(0.026F, 0.050F).streak(3.2F).alpha(Curve.HOLD_FADE).burst(s == 0 ? 70 : 34);
            }
            c.draw(12, (d, t, a) -> {
                d.billboard(Mizu.hoshi(q, 1 - t), m, 3.4F * (1 - 0.4F * t), i * 20);
                for (int k = 0; k < 3; k++) d.at(m).rotX(60 * k).rotZ(35 * k).ring(Mizu.obi(k == 1 ? Mizu.HOSHI : q, 0.8F * (1 - t)), r * 0.92F * Mizu.out(t), r * 0.92F * Mizu.out(t) + 0.10F * (1 - t));
                Mizu.wa(d, g, r * Mizu.out(t * 1.6F), 0.12F * (1 - t) + 0.02F, Mizu.obi(q, 1 - t));
            });
            Hikari.oku(14, (h, a, t) -> {
                for (int k = 0; k < 14; k++) {
                    float w = k * Mth.TWO_PI / 14 + i, z = r * Mizu.out(t);
                    Vec3 b = m.add(Mth.cos(w) * z, Mth.sin(k * 2.4F) * z * 0.6, Mth.sin(w) * z);
                    h.suji(m.lerp(b, 0.7), b, 0.10F, rgb, 1 - t);
                }
            });
            NkSounds.play(c.level, c.pos, "yasha.tama.don", 0.7F, 0.95F + 0.05F * i);
            Mizu.shibuki(c, c.pos, 1.1F);
            c.light(r * 4, rgb, 1.4F, 12);
            NanaWazaFx.yure(c, 0.3F, 5, c.pos);
        });
    }

    // ------------------------------------------------------------ 鉄心「掌」: 懐へ入る

    private static void tetsu(FxContext c, Hitokage h, Vec3 p) {
        Entity e = c.entity();
        Vec3 g = Mizu.men(c.pos);
        float uchi = (float) NanaWaza.K_TETSU_FUTOKORO, soto = (float) NanaWaza.K_TETSU_SAKI;
        for (int i = 0; i < NanaWaza.K_TETSU.length; i++) {
            int t0 = NanaWaza.K_TETSU[i];
            toki(c, t0 - 15, () -> h.odoru("tetsu_te_tataku", 1));
            int n = 22;
            toki(c, t0 - n, () -> c.draw(n, (d, t, a) -> {
                if (yame(c)) return;
                float in = Mizu.u(a / 4);
                d.at(g).ring(Mizu.shuji((0.08F + 0.24F * t) * in), uchi, soto);
                Mizu.wa(d, g, soto, 0.06F, Mizu.obi(Mizu.SHU, in));
                Mizu.wa(d, g.add(0, 0.01, 0), uchi, 0.07F, Mizu.obi(Mizu.HOSHI, in));
                d.at(g).floor(Mizu.ten(Mizu.HOSHI, 0.28F * in), uchi * 1.1F, uchi * 1.1F);
                Mizu.wa(d, g, Mth.lerp(t, uchi, soto), 0.05F, Mizu.obi(Mizu.HOSHI, 0.8F * in));
            }));
            toki(c, t0, () -> {
                // 掌の下から、水が輪になって起き上がる
                float from = c.rand(0, 360);
                c.draw(22, (d, t, a) -> {
                    for (int k = 0; k < 3; k++) {
                        float q = a / 9 - k * 0.22F;
                        if (q <= 0) continue;
                        float w = Mth.lerp(Mizu.out(q), uchi + 0.2F, soto - 1.6F * k), al = Mizu.u((22 - a) / 14), h1 = (2.0F - 0.45F * k) * Mth.sin(Mizu.u(q * 0.7F) * Mth.PI * 0.9F);
                        d.at(g).rotY(from + 40 * k).wave(Mizu.maku(k == 1 ? IRO[5] : Mizu.HOSHI, 0.12F + 0.85F * Mizu.u((a - 8) / 14), al).uvA(14, 1.2F).glow(0.7F), w, 1.2F, h1);
                    }
                    Mizu.wa(d, g, Mth.lerp(Mizu.out(t * 2.2F), uchi, soto), 0.35F * (1 - t), Mizu.obi(IRO[5], 1 - t).heat(1.4F));
                });
                for (int k = 0; k < 16; k++) {
                    float w = (from + k * 22.5F) * Mth.DEG_TO_RAD, l = c.rand(uchi + 1.2F, soto * 0.85F);
                    Vec3 b = g.add(Mth.cos(w) * l, 0, Mth.sin(w) * l);
                    int okure = 1 + Math.round(l * 0.5F);
                    float ta = c.rand(1.3F, 2.6F);
                    c.after(okure, () -> c.draw(18, (d, t, a) -> d.at(b).spike(Mizu.maku(Mizu.HOSHI, 0.10F + 0.86F * t * t, 1 - t * t).uvA(2, 2), 0.42F, ta * Mth.sin(Mizu.u(t * 1.3F) * Mth.PI * 0.8F), 6, Mth.cos(w) * 0.5F, Mth.sin(w) * 0.5F)));
                }
                Mizu.shizuku(c, g, uchi + 1, UP, 50, 0.2F, 0.5F).burst(60);
                NkSounds.play(c.level, c.pos, "yasha.tetsu.te", 1, 1);
                Suikyou.wa(p, 3.0F, 0.7F, 46);
                NanaWazaFx.yure(c, 0.8F, 10, p);
            });
        }
        ou(c, h, p, t -> t < NanaWaza.K_TETSU[0] - 8 || t > NanaWaza.K_TETSU[0] + 4 && t < NanaWaza.K_TETSU[1] - 8);
        if (e != null) Suikyou.wa(e.position(), 0.8F);
    }
}
