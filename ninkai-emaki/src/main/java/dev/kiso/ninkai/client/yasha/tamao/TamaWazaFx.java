package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.anim.human.HumanAnimator;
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
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.jutsu.katon.Hanabi;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoWaza;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 玉緒の大技の絵。乱れ筒・滝仕掛け・尺玉返し・昇り灯籠・逆さ花火。在りかと時刻は {@link Sora} の式から解く */
final class TamaWazaFx {
    private static final Vec3 UP = Hi.UP;
    private static final FxModel SHIRO = new FxModel("yasha/tsutsu_shiro"), AKA = new FxModel("yasha/tsutsu_aka"), TOUROU = new FxModel("yasha/tourou");
    /** 逆さ花火の、層ごとの色 */
    private static final FxRamp[] SOU = {Hi.MOMO, Hi.RURI, Hi.KIN, Hi.FUJI, Hi.TAKE, Hi.BENI};

    /** 夜の雲。花の色で、縁だけ明るむ */
    private static final FxStyle KUMO = FxStyle.tile("noise").ramp(FxRamp.stops(0F, 0x04061A, 0.35F, 0x0C1132, 0.6F, 0x20265A, 0.82F, 0x5A5890, 1F, 0xC8BCD8)).glow(0.7F).lit(0).bloom(0).edge(0.12F, 0.35F).edgeSoft(0.4F).soft(1);
    private static final ResourceLocation ORIRU = NkId.of("sora_oriru");

    private TamaWazaFx() {}

    static void register() {
        FxRegistry.register("yasha/tama/tsutsu", TamaWazaFx::tsutsu);
        FxRegistry.register("yasha/tama/agaru", TamaWazaFx::agaru);
        FxRegistry.register("yasha/tama/taki", TamaWazaFx::taki);
        FxRegistry.register("yasha/tama/uketa", TamaWazaFx::uketa);
        FxRegistry.register("yasha/tama/nobori", TamaWazaFx::nobori);
        FxRegistry.register("yasha/tama/chiyaku", TamaWazaFx::chiyaku);
        FxRegistry.register("yasha/tama/sakasa", TamaWazaFx::sakasa);
        FxRegistry.register("yasha/tama/kuguru", TamaWazaFx::kuguru);
        FxRegistry.register("yasha/tama/soko", TamaWazaFx::soko);
    }

    /** その芸の間だけ描く。芸が変われば消える */
    private static boolean yame(FxContext c, int waza) {
        TamaButai b = TamaButai.of(c);
        return b != null && b.now() != waza;
    }

    // ------------------------------------------------------------ 乱れ筒

    /** 地から筒が生え並ぶ。白い輪の筒は揚げ薬、赤い輪の筒は玉 */
    private static void tsutsu(FxContext c) {
        int seed = Math.round(c.param(0, 0)), n = Math.round(c.param(1, 0));
        Vec3 o = c.pos;
        List<Sora.Tsutsu> l = Sora.tsutsu(seed, n, o);
        FxGround g = c.ground(9);
        Vec3[] at = new Vec3[l.size()];
        for (int i = 0; i < at.length; i++) {
            Vec3 p = l.get(i).at();
            at[i] = new Vec3(p.x, g.height(p.x, p.z), p.z);
        }
        Hi.sound(c, o, "haeru", 1.1F, 1);
        int end = Sora.TSUTSU_AKA + 30;
        boolean[] yamu = {false};
        c.draw(end, (d, t, a) -> {
            if (!yamu[0] && yame(c, TamaoWaza.MIDARE)) yamu[0] = true;
            for (int i = 0; i < at.length; i++) {
                Sora.Tsutsu k = l.get(i);
                int due = k.due() - n * Sora.TSUTSU_AIDA;
                float in = CoreCurve.back(CoreCurve.clamp((a - 0.5F * i) / 7F)), out = CoreCurve.clamp((a - due - 12) / 8F), u = CoreCurve.clamp(a / due);
                if (yamu[0]) out = Math.max(out, CoreCurve.clamp((a - due + 60) / 8F));
                if (out >= 1) continue;
                float hane = a > due && a < due + 6 ? 0.18F * (1 - (a - due) / 6) : 0;
                FxModel m = k.shiro() ? SHIRO : AKA;
                d.at(at[i].add(0, -1.05 * (1 - in) - 1.05 * out - hane, 0)).litFrom(at[i].add(0, 1.2, 0)).rotY(i * 47).rotX(k.shiro() ? 0 : 5 * Mth.sin(i * 2.1F));
                m.draw(d, k.shiro() ? 1.15F : 1.0F, m.plain().lit(0.6F).glow(0.12F + (k.shiro() ? 0.15F : 0)).solid(true));
                if (a >= due || yamu[0]) continue;
                FxRamp r = k.shiro() ? Hi.GIN : Hi.BENI;
                float iki = 0.7F + 0.3F * Mth.sin(a * (0.3F + 1.2F * u)), rad = (float) (k.shiro() ? Sora.SHIRO_HIRO : Sora.AKA_HIRO);
                TamaFx.wa(d, g, at[i], rad * in, 0.06F, TamaFx.hikari(r, 0.85F * iki));
                d.groundRing(FxStyle.tile("noise").ramp(r).glow(0.6F).alpha((k.shiro() ? 0.14F : 0.06F) + 0.18F * u * u).uvA(4, 1).edge(0, 0.05F).soft(0), at[i], 0, rad * u, 0.04F, g);
                if (k.shiro()) {
                    // 乗る筒には、上向きの風が立つ
                    for (int j = 0; j < 7; j++) {
                        float q = j * 0.9F + i, h = Mth.frac(a * 0.06F + j * 0.143F);
                        Vec3 p = at[i].add(Mth.cos(q) * rad * 0.8, 0.2 + 2.6 * h, Mth.sin(q) * rad * 0.8);
                        d.beam(TamaFx.hikari(Hi.GIN, 0.75F * (1 - h) * in).edge(0.4F, 0.45F), p, p.add(0, 0.7, 0), 0.03F);
                    }
                }
                Hi.jiri(d, at[i].add(0, 1.12 * in, 0), r, a + i * 5, 1 - u, 0.7F);
            }
        });
        for (int i = 0; i < at.length; i++) {
            Sora.Tsutsu k = l.get(i);
            int due = k.due() - n * Sora.TSUTSU_AIDA, w = i;
            c.after(due, () -> {
                if (!yame(c, TamaoWaza.MIDARE)) fuku(c, at[w], k.shiro(), w);
            });
        }
    }

    /** 筒が噴く。白は風、赤は火の柱と小さな花 */
    private static void fuku(FxContext c, Vec3 at, boolean shiro, int i) {
        FxRamp r = shiro ? Hi.GIN : Hi.NANAIRO[i % 7];
        Hi.sound(c, at, shiro ? "ageru" : "tsutsu", shiro ? 1.1F : 0.8F, 0.9F + 0.03F * (i % 8));
        c.draw(14, (d, t, a) -> {
            float q = CoreCurve.out(t);
            d.at(at.add(0, 0.6, 0)).cylinder(FxStyle.tile(shiro ? "wind" : "flame", "noise").ramp(shiro ? Hi.GIN : Hi.KIN).heat(1.25F - 0.4F * t).glow(1).bloom(0.9F).uvA(3, 1).uvB(2, 1).scrollA(0, -0.22F).edge(0, 0.35F).erode(0.08F + 0.92F * CoreCurve.clamp((a - 3) / 11F)).soft(0.3F), 0.32F, shiro ? 1.1F : 0.75F, (shiro ? 7F : 3.6F) * q);
            d.billboard(Hi.ten(r).heat(1.5F).alpha(1 - t), at.add(0, 1.1, 0), 1.6F * (0.7F + 0.6F * q), 0);
        });
        if (shiro) {
            c.emit(FxStyle.strip()).ramp(FxRamp.WHITE).glow(0.7F).at(at.add(0, 0.6, 0)).ring(0.7F, 0.6F).upward(6).speed(0.4F, 0.9F).drag(0.94F).life(10, 20).size(0.014F, 0.026F).streak(12).alpha(0.7F, Curve.BELL).burst(22);
            Hi.kemuri(c, at.add(0, 0.8, 0), 0.4F, 0.4F, 0.9F).inherit(new Vec3(0, 0.12, 0)).burst(5);
            return;
        }
        Vec3 o = at.add(0, 3.3, 0);
        Hanabi h = Hanabi.tama(o, 48, 1.9F, 0.1F, i * 9).air(0.26F, 0.02F);
        FxStyle ito = Hi.o(Hi.KIN), ten = Hi.ten(r);
        c.draw(3, 20, (d, t, a) -> {
            Hanabi.shin(d, o, ten, Hi.ya(r, 9), 1.5F, a, i);
            for (int j = 0; j < h.n; j++) {
                float own = CoreCurve.clamp((a - 8 - 4 * Hi.hash(j)) / 8F);
                if (own >= 1) continue;
                h.tail(d, ito.heat(1.3F - 0.5F * t).erode(own), j, a, 6, 0.045F, 4);
                d.billboard(ten.heat(1.2F).alpha(1 - own), h.at(j, a), 0.16F, 0);
            }
        });
        Hi.ko(c, Hi.KIN, at.add(0, 1, 0), UP, 20, 0.2F, 0.7F).burst(16);
        if (i % 4 == 0) c.light(FxAnchor.at(o), 7, Hi.akari(r), 2, 10);
        FxScreen.shake(0.22F, 6, at, 16);
    }

    /** 揚げ薬に乗った者が、空へ打ち上がる */
    private static void agaru(FxContext c) {
        Entity e = c.targetEntity();
        Hi.sound(c, c.pos, "agaru", 1.2F, 1);
        if (e == null) return;
        c.every(1, n -> {
            if (n < 16) c.emit(FxStyle.strip()).ramp(FxRamp.WHITE).glow(0.7F).at(e.position().add(0, 0.6, 0)).ring(0.7F, 0.5F).dir(new Vec3(0, -1, 0), 8).speed(0.05F, 0.2F).life(8, 14).size(0.012F, 0.022F).streak(16).alpha(0.6F, Curve.BELL).burst(3);
        });
        if (e == Minecraft.getInstance().player) FxScreen.speedLines(0.5F, 14, 0xE8F0FF);
    }

    // ------------------------------------------------------------ 滝仕掛け

    /** 張った縄から、火の滝が落ちながら場を横切る */
    private static void taki(FxContext c) {
        int seed = Math.round(c.param(0, 0));
        float yaw = c.param(1, 0);
        List<Sora.Taki> l = Sora.taki(seed, yaw, TamaoWaza.TAKI_HAJIME);
        Vec3 o = c.pos;
        FxGround g = c.ground(20);
        int run = Sora.TAKI_NAGA;
        for (int k = 0; k < l.size(); k++) {
            Sora.Taki w = l.get(k);
            Vec3 f = Vec3.directionFromRotation(0, w.yaw()), r = new Vec3(-f.z, 0, f.x);
            float take = (float) w.take(), haba = (float) Sora.TAKI_HABA;
            int mae = 26, sd = seed + k * 31;
            c.after(Math.max(1, w.due() - mae), () -> {
                if (yame(c, TamaoWaza.TAKI)) return;
                Vec3 s = o.subtract(f.scale(Sora.TAKI_TOKU));
                Hi.sound(c, s, "taguru", 1, 1);
                FxStyle ito = Hi.o(Hi.KIN), ten = Hi.ten(Hi.KIN);
                c.draw(mae + run + 12, (d, t, a) -> {
                    if (yame(c, TamaoWaza.TAKI)) return;
                    float go = Math.max(0, a - mae), in = CoreCurve.clamp(a / 10F), out = CoreCurve.clamp((a - mae - run) / 12F), hi = CoreCurve.clamp((a - mae + 9) / 9F) * (1 - out);
                    Vec3 p = s.add(f.scale(Math.min(run, go) * Sora.TAKI_HAYASA));
                    Vec3 e0 = kiwa(g, p.add(r.scale(-haba))), e1 = kiwa(g, p.add(r.scale(haba)));
                    // 竿と縄
                    FxPath n = new FxPath();
                    for (int j = 0; j <= 16; j++) {
                        float u = j / 16F;
                        n.add(e0.lerp(e1, u).add(0, take * in + 0.12 - 0.30 * 4 * u * (1 - u), 0), 0.045F);
                    }
                    d.ribbon(FxStyle.tile("tsuna").ramp(FxRamp.GOLD).heat(0.6F).glow(0.15F + 0.4F * hi).lit(0.5F).uvA(40, 1).edge(0, 0.05F).solid(true).soft(0), n);
                    for (int q = 0; q < 2; q++) {
                        Vec3 b = q == 0 ? e0 : e1;
                        d.at(b).litFrom(b.add(0, 1.5, 0)).cylinder(FxStyle.tile("noise").ramp(FxRamp.stops(0F, 0x2A1C08, 0.5F, 0x9A7A34, 1F, 0xE8D090)).glow(0.05F).lit(0.7F).solid(true).edge(0, 0).soft(0), 0.06F, 0.05F, (take + 0.5F) * in);
                    }
                    // 来る道
                    if (go <= 0) {
                        float iki = 0.6F + 0.4F * Mth.sin(a * 0.7F);
                        for (int j = 0; j < 9; j++) {
                            Vec3 q = kiwa(g, s.add(r.scale(haba * (j / 4.0 - 1)))).add(0, 0.08, 0);
                            d.beam(TamaFx.hikari(Hi.BENI, 0.7F * iki * in).edge(0.05F, 0.45F), q, kiwa(g, q.add(f.scale(2.2 + 1.2 * iki))).add(0, 0.08, 0), 0.07F);
                        }
                    }
                    if (hi <= 0) return;
                    // 火の幕。奥の薄い明かりと、手前を落ちる無数の糸
                    d.at(p).face(f).cloth(FxStyle.tile("flame").ramp(Hi.KIN).heat(0.95F).glow(1).bloom(0.6F).uvA(34, 0.7F).scrollA(0, 0.16F).edge(0.01F, 0.05F).edgeSoft(0.5F).alpha(0.20F * hi).soft(0.5F), 24, 5, (u, v, z) -> {
                        z.set((u - 0.5F) * 2 * haba, take - 0.30F * 4 * u * (1 - u) - v * (take + 0.2F) * hi, 0.16F * Mth.sin(u * 40 + a * 0.6F) * v);
                        z.erode = 0.15F + 0.5F * v;
                        z.heat = 1.25F - 0.6F * v;
                    });
                    Vec3 cam = TamaFx.cam();
                    FxStyle ita = FxStyle.strip().ramp(Hi.KIN).glow(1).bloom(1).edge(0.5F, 0.42F).soft(0.1F);
                    for (int i = 0; i < 420; i++) {
                        float h = Hi.hash(i * 7 + sd), g2 = Hi.hash(i * 13 + sd), u = (i + h) / 420F, z = Mth.frac(a * (0.050F + 0.035F * g2) + h * 3), top = take - 0.30F * 4 * u * (1 - u), oku = (g2 - 0.5F) * 0.55F;
                        Vec3 b = e0.lerp(e1, u).add(f.scale(oku));
                        float z0 = Math.max(0, z - 0.20F - 0.14F * h), y1 = top * (1 - z * z), y0 = top * (1 - z0 * z0), fu = (0.016F + 0.026F * h) * (0.6F + 0.4F * hi);
                        double x1 = 0.12 * Mth.sin(i + a * 0.2F) * z, x0 = 0.12 * Mth.sin(i + a * 0.2F) * z0;
                        Vec3 q1 = b.add(r.scale(x1)).add(0, y1 + 0.03, 0);
                        d.beam((i % 3 == 0 ? ito.frame((a + i) % 6) : ita).heat(1.5F - 0.6F * z).alpha(hi * (i % 3 == 0 ? 1 : 0.9F)), b.add(r.scale(x0)).add(0, y0, 0), q1, i % 3 == 0 ? fu * 2.6F : fu);
                        if (z > 0.88F && i % 3 == 0 && cam.distanceToSqr(q1) < 900) d.billboard(Hi.sen(Hi.KIN).frameAt((z - 0.88F) / 0.12F).alpha(hi), q1, 0.30F + 0.25F * h, i * 33);
                    }
                    // 縄に並んだ火の口
                    for (int i = 0; i < 30; i++) {
                        float u = (i + 0.5F) / 30;
                        d.billboard(ten.heat(1.5F).alpha(hi * (0.75F + 0.25F * Hi.hash((int) (a * 0.9F) + i * 7))), e0.lerp(e1, u).add(0, take - 0.30F * 4 * u * (1 - u), 0), 0.34F, 0);
                    }
                    for (int i = 0; i < 9; i++) d.billboard(ten.heat(0.9F).alpha(0.13F * hi), e0.lerp(e1, (i + 0.5F) / 9).add(0, take * 0.5, 0), 2.2F, 0);
                    for (int i = 0; i < 3; i++) d.light(e0.lerp(e1, (i + 0.5F) / 3).add(0, 1.4, 0), 8, 0xFFB050, 1.8F * hi);
                });
                c.after(mae - 9, () -> Hi.sound(c, s, "taki", 1.2F, 1));
                c.every(1, n -> {
                    if (n < mae || n > mae + run || yame(c, TamaoWaza.TAKI)) return;
                    Vec3 p = s.add(f.scale((n - mae) * Sora.TAKI_HAYASA));
                    for (int j = 0; j < 3; j++) {
                        Vec3 q = kiwa(g, p.add(r.scale(c.rand(-haba, haba)))).add(0, 0.15, 0);
                        Hi.ko(c, Hi.KIN, q, UP, 60, 0.06F, 0.24F).burst(3);
                    }
                    if (n % 5 == 0) Hi.kemuri(c, kiwa(g, p.add(r.scale(c.rand(-haba, haba)))).add(0, 0.5, 0), 0.8F, 0.7F, 1.5F).burst(1);
                    // 渡った後の、くすぶり
                    if (n % 9 == 0) c.decal(FxStyle.sprite("ink_blot").ramp(FxRamp.DARK_SMOKE).heat(0.2F).glow(0).bloom(0).lit(0.5F).frameAt(0.8F).alpha(0.5F), kiwa(g, p.add(r.scale(c.rand(-haba, haba)))), 1.0F, c.rand(0, 360), 90);
                });
            });
        }
    }

    private static Vec3 kiwa(FxGround g, Vec3 p) {
        return new Vec3(p.x, g.height(p.x, p.z), p.z);
    }

    // ------------------------------------------------------------ 尺玉返し

    /** 凧の上で、足で受け止めて打ち返す */
    private static void uketa(FxContext c) {
        Vec3 at = c.pos;
        int n = Math.round(c.param(0, 1));
        Hi.sound(c, at, "kaesu_oo", 1.1F, 1.1F + 0.05F * n);
        c.draw(10, (d, t, a) -> {
            d.billboard(Hi.ten(Hi.KIN).heat(1.6F).alpha(1 - t), at, 2.0F, 0);
            d.billboard(Hi.sen(Hi.KIN).frameAt(t).heat(1.4F), at, 2.8F, 40);
            d.warpRing(at, 4, t, 0.2F, 1.2F * (1 - t));
        });
        Hi.ko(c, Hi.KIN, at, UP, 90, 0.1F, 0.5F).burst(34);
    }

    // ------------------------------------------------------------ 昇り灯籠

    private static void nobori(FxContext c) {
        int start = Math.round(c.param(0, 70)), naga = Math.round(c.param(1, 380));
        Vec3 o = c.pos;
        TamaButai b = TamaButai.of(c);
        if (b != null) b.kari(TamaButai.YORU, 40);
        Asobi.noboru(o, start);
        FxStyle kami = Hi.ten(Hi.KIN);
        // 地に、灯籠の並ぶ影。灯が入って、浮く
        c.draw(start + naga + 200, (d, t, a) -> {
            if (yame(c, TamaoWaza.NOBORI)) return;
            float u = a - start, in = CoreCurve.clamp((a - 20) / 40F);
            if (in <= 0) return;
            for (int i = 0; i < Sora.TOUROU; i++) {
                Vec3 p = Sora.tourou(o, i, Math.max(0, u));
                float h = (float) (p.y - o.y), deru = CoreCurve.clamp((h + 0.4F) / 0.8F), kie = CoreCurve.clamp((float) (Sora.TAKE - 0.4 - h) / 0.9F), on = in * Math.min(1, kie), wait = u < 0 ? CoreCurve.clamp(in * 2.4F - 1.4F * h / (float) Sora.TAKE) : 1;
                if (on * wait <= 0.01F) continue;
                float yure = 2.2F * Mth.sin(a * 0.05F + i * 1.7F);
                d.at(p).litFrom(p.add(0, 0.5, 0)).rotY(i * 53).rotZ(yure).scale(0.25F + 0.75F * Math.min(kie, wait) * (0.6F + 0.4F * deru));
                TOUROU.draw(d, 1, TOUROU.plain().lit(0.35F).glow(0.42F + 0.10F * Mth.sin(a * 0.3F + i)).solid(true));
                d.billboard(kami.heat(0.95F).alpha(0.24F * on * wait), p.add(0, -0.6, 0), 1.9F, 0);
                if (i % 5 == 0) d.light(p.add(0, -0.6, 0), 6, 0xFFB460, 0.9F * on * wait);
                // 乗れる面の縁に、淡い光
                if (u > 0) d.at(p.add(0, 0.02, 0)).rotY(i * 53).ring(FxStyle.strip().ramp(Hi.GIN).glow(0.7F).edge(0, 0.45F).alpha(0.35F * on).soft(0), 0.86F, 0.98F);
            }
            if (u < 0) return;
            // 天の玉の導火線。残りが、輪で分かる
            float k = CoreCurve.clamp(u / naga);
            if (k >= 1) return;
            Vec3 s = o.add(0, Sora.TEN, 0);
            for (int q = 0; q < 2; q++) d.at(s).rotY(a * 0.4F).slash(TamaFx.hikari(q == 0 ? Hi.KIN : Hi.BENI, q == 0 ? 0.9F : 0.25F), 1.75F, 1.95F, 0, q == 0 ? 360 * (1 - k) : 360);
            float g = (360 * (1 - k)) * Mth.DEG_TO_RAD;
            // slash は「正=右」に進む（局所 x = -sin）
            float w = a * 0.4F * Mth.DEG_TO_RAD;
            double x = Math.sin(g) * 1.85, z = Math.cos(g) * 1.85;
            Vec3 p = s.add(x * Mth.cos(w) + z * Mth.sin(w), 0, -x * Mth.sin(w) + z * Mth.cos(w));
            Hi.jiri(d, p, Hi.KIN, a, 1 - k, 1.6F);
            // 焦げる地。上へ行かねばならないと、分かるように
            float aka = CoreCurve.smooth((k - 0.45F) / 0.5F);
            if (aka > 0) d.at(o.add(0, 0.06, 0)).ring(FxStyle.tile("flame", "noise").ramp(Hi.BENI).glow(0.7F).alpha(0.22F * aka * (0.75F + 0.25F * Mth.sin(a * 0.4F))).uvA(9, 3).uvB(6, 2).scrollA(0, -0.01F).edge(0, 0.1F).soft(0.4F), 0, 17);
        });
        c.after(start, () -> Hi.sound(c, o.add(0, 3, 0), "noboru_tourou", 1.2F, 1));
        c.every(2, n -> {
            if (n * 2 < start || yame(c, TamaoWaza.NOBORI)) return;
            c.emit(FxStyle.spark()).ramp(Hi.KIN).glow(1).bloom(0.6F).at(o.add(c.rand(-8, 8), c.rand(0, 12), c.rand(-8, 8))).upward(12).speed(0.03F, 0.09F).turbulence(0.004F, 0.4F).life(50, 90).size(0.012F, 0.03F).alpha(Curve.BELL).burst(2);
        });
    }

    /** 間に合わなかった玉。地いちめんが、ひとつの花になる */
    private static void chiyaku(FxContext c) {
        Vec3 o = c.pos;
        int seed = Math.round(c.param(0, 0));
        float r = 17;
        FxGround g = c.ground(r + 2);
        Hi.sound(c, o, "yonshaku", 1.4F, 1.15F);
        FxScreen.shake(1.3F, 20, o, 50);
        FxScreen.flash(0xFFD890, 0.35F, 10);
        FxPath p = new FxPath();
        FxStyle ito = Hi.o(Hi.KIN), ten = Hi.ten(Hi.BENI);
        c.draw(46, (d, t, a) -> {
            float run = CoreCurve.out(CoreCurve.clamp(a / 13F)), gone = CoreCurve.smooth((a - 20) / 24F);
            for (int k = 0; k < 3; k++) TamaFx.wa(d, g, o, r * run * (1 - 0.26F * k), 0.7F * (1 - gone) + 0.05F, TamaFx.hikari(k == 1 ? Hi.MOMO : Hi.KIN, (1 - gone) * (0.9F - 0.2F * k)));
            for (int i = 0; i < 170; i++) {
                float h = Hi.hash(i * 5 + seed), q = i * 2.39996F, l = r * (0.55F + 0.45F * h) * run, own = CoreCurve.clamp(gone * 1.3F - 0.3F * h);
                if (own >= 1) continue;
                p.clear();
                for (int j = 0; j <= 7; j++) {
                    float s = l * Math.max(0.02F, 1 - 0.45F * (1 - j / 7F)), x = Mth.sin(q) * s, z = Mth.cos(q) * s;
                    p.add(o.x + x, g.height(o.x + x, o.z + z) + 0.10 + 0.5 * h * Mth.sin(Mth.PI * Math.min(1, s / r)), o.z + z, 0.14F * (0.25F + 0.75F * j / 7F), 1);
                }
                d.ribbon(ito.frame((a + i) % 6).heat(1.45F - 0.6F * t).erode(0.02F + 0.98F * own), p);
                d.billboard(ten.heat(1.2F).alpha(1 - own), p.point(7), 0.5F, 0);
            }
            d.at(o.add(0, 0.05, 0)).wave(FxStyle.tile("flame", "noise").ramp(Hi.KIN).heat(1.2F).glow(1).bloom(1).uvA(18, 1).uvB(12, 1).scrollA(0, -0.1F).edge(0, 0.3F).erode(0.1F + 0.9F * gone).soft(0.4F), r * run, 1.6F, 2.4F * run);
        });
        Hi.ko(c, Hi.KIN, o.add(0, 0.6, 0), UP, 85, 0.4F, 1.4F).burst(120);
        for (int i = 0; i < 4; i++) Hi.kemuri(c, o.add(0, 1, 0), 5, 1.6F, 3.4F).after(3 + 3 * i).burst(10);
        Stage.shine(() -> o.add(0, 2, 0), 60, 0xFFB860, 2.2F, 1, 6, 30).shade(0.05F);
    }

    // ------------------------------------------------------------ 逆さ花火

    /** 雲の上から、花火を見下ろして落ちる。花の空いた所が、金の輪で縁どられる */
    private static void sakasa(FxContext c) {
        int seed = Math.round(c.param(0, 0)), agaru = Math.round(c.param(1, 62)), cut = Math.round(c.param(2, 108));
        Vec3 o = c.pos;
        TamaButai b = TamaButai.of(c);
        c.after(agaru, () -> {
            if (yame(c, TamaoWaza.SAKASA)) return;
            if (b != null) b.kari(TamaButai.UE, 10);
            Asobi.ochiru(o, cut - agaru);
            Hi.sound(c, o.add(0, Sora.TAKASA, 0), "kaze", 1, 1);
        });
        int len = cut + (int) (Sora.TAKASA / Sora.OCHIRU) + 90;
        Vec3[] ana = new Vec3[Sora.SOU];
        for (int k = 0; k < Sora.SOU; k++) ana[k] = o.add(Sora.ana(seed, k)).add(0, Sora.sou(k), 0);
        float[] hiraki = new float[Sora.SOU], toji = new float[Sora.SOU];
        FxPath p = new FxPath();
        c.draw(agaru, len - agaru, (d, t, a) -> {
            if (yame(c, TamaoWaza.SAKASA)) return;
            double me = Minecraft.getInstance().player == null ? TamaFx.cam().y : Minecraft.getInstance().player.getPosition(d.partial()).y;
            for (int k = Sora.SOU - 1; k >= 0; k--) {
                double h = me - ana[k].y;
                if (h > 15.5) continue;
                if (hiraki[k] == 0) hiraki[k] = a + 0.01F;
                if (h < -0.4 && toji[k] == 0) toji[k] = a;
                float age = a - hiraki[k], in = CoreCurve.out(CoreCurve.clamp(age / 16F)), gone = toji[k] == 0 ? 0 : CoreCurve.clamp((a - toji[k]) / 14F), iki = 0.8F + 0.2F * Mth.sin(a * 0.5F + k);
                if (gone >= 1) continue;
                hana(d, p, ana[k], o, SOU[k], SOU[(k + 2) % 6], in, gone, a, seed + k * 17);
                // くぐる輪
                for (int q = 0; q < 2; q++) d.at(ana[k].add(0, 0.05 * q, 0)).rotY(a * (q == 0 ? 3 : -2)).slash(TamaFx.hikari(q == 0 ? Hi.KIN : Hi.GIN, (1 - gone) * iki * in * (q == 0 ? 1 : 0.6F)), (float) Sora.ANA + 0.02F - 0.12F * q, (float) Sora.ANA + 0.30F - 0.05F * q, 0, 352);
                for (int j = 0; j < 12; j++) {
                    float g = j * Mth.TWO_PI / 12 + a * 0.05F;
                    d.billboard(Hi.ten(Hi.KIN).heat(1.3F).alpha((1 - gone) * in), ana[k].add(Mth.cos(g) * (Sora.ANA + 0.15), 0, Mth.sin(g) * (Sora.ANA + 0.15)), 0.28F, 0);
                }
                // 次の輪へ導く、縦の細い筋
                if (h < 9 && gone == 0) for (int j = 0; j < 6; j++) {
                    float g = j * Mth.TWO_PI / 6 + a * 0.03F;
                    Vec3 q = ana[k].add(Mth.cos(g) * Sora.ANA, 0.2, Mth.sin(g) * Sora.ANA);
                    d.beam(TamaFx.hikari(Hi.KIN, 0.35F * in).edge(0.02F, 0.45F), q, q.add(0, 2.4, 0), 0.04F);
                }
            }
        });
        // 雲の海。祭りの灯は、その切れ目の底に見える
        c.draw(agaru, len - agaru, (d, t, a) -> {
            if (yame(c, TamaoWaza.SAKASA)) return;
            double me = TamaFx.cam().y - o.y;
            float on = CoreCurve.clamp(a / 12) * CoreCurve.clamp((float) (me - 9) / 9F) * CoreCurve.clamp((len - agaru - a) / 20F);
            if (on <= 0) return;
            // 三枚の薄い雲を重ねる。花の開く真ん中だけ、丸く切れている
            for (int k = 0; k < 4; k++) d.at(o.add(0, 4.5 + 2.2 * k, 0)).rotY(a * (0.03F + 0.02F * k) + k * 70).ring(KUMO.uvA(16 + 5 * k, 5.0F - 0.5F * k).scrollA(0.0006F, 0.0003F * k).heat(0.40F + 0.14F * k).alpha(on * (k == 0 ? 0.96F : 0.55F)).erode(k == 0 ? 0.04F : 0.26F + 0.06F * k), 11.0F + 1.5F * k, 120 - 12 * k);
        });
        // 足の下で、いくつも開く
        c.every(1, n -> {
            if (n < agaru + 6 || n > len - 70 || yame(c, TamaoWaza.SAKASA) || (n - agaru) % 11 != 0) return;
            float q = c.rand(0, Mth.TWO_PI), l = c.rand(24, 62);
            double me = Minecraft.getInstance().player == null ? o.y + 30 : Minecraft.getInstance().player.getY();
            Vec3 at = o.add(Mth.cos(q) * l, 0, Mth.sin(q) * l);
            Vec3 e = new Vec3(at.x, me - c.rand(4, 26), at.z);
            Hi.Hana[] all = {Hi.Hana.KIKU, Hi.Hana.BOTAN, Hi.Hana.WA, Hi.Hana.SENRIN, Hi.Hana.HACHI};
            Hi.sora(c, e, all[c.random.nextInt(all.length)], c.rand(9, 16), Hi.NANAIRO[c.random.nextInt(6)], Hi.NANAIRO[c.random.nextInt(7)], c.random.nextInt(9999));
            Hi.sound(c, e, "don", 0.6F, c.rand(0.9F, 1.2F));
        });
        // 落ちている者は皆、手足を広げる
        c.every(1, n -> {
            if (n < agaru + 2) return;
            boolean yamu = n > len - 4 || yame(c, TamaoWaza.SAKASA);
            for (Player p2 : Minecraft.getInstance().level.players()) {
                double h = p2.getY() - o.y;
                if (Math.hypot(p2.getX() - o.x, p2.getZ() - o.z) > 24 || h > Sora.TAKASA + 6) continue;
                HumanAnimator a = HumanAnimator.of(p2);
                boolean ima = a.playing("sora_oriru"), oriru = !yamu && !p2.onGround() && h > Sora.sou(Sora.SOU - 1) - 1.6;
                if (oriru && !ima && n % 4 == 0 && h > 12) a.play(p2, ORIRU, 1);
                else if (!oriru && ima) a.stop(ORIRU);
            }
        });
        // 体を打つ風と、ちぎれ雲
        c.every(1, n -> {
            Entity me = Minecraft.getInstance().player;
            if (n < cut || me == null || !Asobi.ochiteru() || yame(c, TamaoWaza.SAKASA)) return;
            Vec3 f = me.getViewVector(1).scale(3.2);
            c.emit(FxStyle.strip()).ramp(FxRamp.WHITE).glow(0.6F).at(me.position().add(f).add(0, -3, 0)).box(4, 1.5F, 4).upward(3).speed(0.5F, 0.9F).life(7, 12).size(0.010F, 0.020F).streak(22).alpha(0.5F, Curve.BELL).burst(3);
            if (n % 6 == 0) c.emit("smoke_billow").ramp(FxRamp.SMOKE).glow(0.12F).lit(0.6F).soft(1).at(me.position().add(c.rand(-9, 9), -9, c.rand(-9, 9))).upward(4).speed(0.04F, 0.09F).life(70, 110).size(1.6F, 3.4F).alpha(0.30F, Curve.BELL).rotation(-60, 60).burst(1);
        });
    }

    /** 上から見る花。ana=空いた所、o=場の真ん中。穴の縁から外へ、花びらの筋が開く */
    private static void hana(FxDraw d, FxPath p, Vec3 ana, Vec3 o, FxRamp r, FxRamp s, float in, float gone, float a, int seed) {
        FxStyle ito = Hi.o(r), ten = Hi.ten(r), ten2 = Hi.ten(s);
        float r0 = (float) Sora.ANA + 0.5F, r1 = (float) Sora.HANA;
        for (int i = 0; i < 132; i++) {
            float h = Hi.hash(i * 7 + seed), q = i * 2.39996F, l = Mth.lerp(Mth.sqrt((i + 0.5F) / 132), r0 + 0.8F, r1) * (0.94F + 0.12F * h), own = CoreCurve.clamp(gone * 1.3F - 0.3F * h), tw = Hi.hash((int) (a * 0.8F) * 13 + i) < 0.18F ? 0.35F : 1;
            if (own >= 1) continue;
            float e = r0 + (l - r0) * in, b = Math.max(r0, e - 2.6F * (0.5F + h)), y = 0.5F * h - 0.25F + 1.5F * gone;
            p.clear();
            for (int j = 0; j <= 4; j++) {
                float w = Mth.lerp(j / 4F, b, e);
                p.add(ana.x + Mth.cos(q) * w, ana.y + y - 0.10 * j / 4F, ana.z + Mth.sin(q) * w, 0.13F * (0.2F + 0.8F * j / 4F), 1);
            }
            d.ribbon(ito.frame((a * 0.8F + i) % 6).heat(1.15F).erode(0.04F + 0.96F * own), p);
            d.billboard((i % 3 == 0 ? ten2 : ten).heat(1.2F).alpha((1 - own) * tw * in), p.point(4), 0.42F, 0);
        }
    }

    /** 層を抜けた。輪をくぐれば鈴、外せば火傷 */
    private static void kuguru(FxContext c) {
        int k = Math.round(c.param(0, 0));
        boolean ok = c.param(1, 1) > 0.5F;
        Vec3 at = c.pos;
        FxRamp r = ok ? Hi.KIN : Hi.BENI;
        Hi.sound(c, at, ok ? "kuguri" : "wareru_ko", 1.1F, ok ? 0.8F + 0.12F * k : 0.9F);
        c.draw(16, (d, t, a) -> {
            float q = CoreCurve.out(t);
            d.at(at.add(0, 0.5 * t, 0)).ring(TamaFx.hikari(r, 1 - t), 1 + 4 * q, 1.3F + 4.4F * q);
            if (ok) for (int i = 0; i < 10; i++) {
                float g = i * Mth.TWO_PI / 10;
                d.billboard(FxStyle.sprite("light_sparkle").ramp(Hi.KIN).glow(1).bloom(0.8F).frameAt(t).soft(0), at.add(Mth.cos(g) * (1.2 + 3 * q), 1.4 * t, Mth.sin(g) * (1.2 + 3 * q)), 0.55F, 0);
            }
        });
        Hi.ko(c, r, at, UP, 80, 0.1F, 0.4F).burst(ok ? 24 : 40);
        if (c.targetEntity() == Minecraft.getInstance().player) {
            if (ok) FxScreen.speedLines(0.35F, 7, 0xFFE8B0);
            else FxScreen.shake(0.5F, 8);
        }
    }

    /** 空の底で待つ凧へ、真っ逆さまの一撃 */
    private static void soko(FxContext c) {
        Vec3 at = c.pos.add(0, 0.6, 0);
        Hi.sound(c, at, "wareru_oo", 1.6F, 0.85F);
        Hi.sora(c, at, Hi.Hana.KIKU, 11, Hi.KIN, Hi.MOMO, 5);
        TamaButai b = TamaButai.of(c);
        if (b != null) b.tako.yabureru(c, at, 40);
        c.draw(14, (d, t, a) -> d.warpRing(at, 12, t, 0.16F, 2 * (1 - t)));
        c.light(FxAnchor.at(at), 18, 0xFFC870, 4, 16);
        FxScreen.shake(1.2F, 14, at, 40);
        if (c.entity() == Minecraft.getInstance().player) {
            dev.kiso.ninkai.client.fx.stage.Sakuga.hold(4, 0.05F);
            FxScreen.impact(2, false);
        }
    }
}
