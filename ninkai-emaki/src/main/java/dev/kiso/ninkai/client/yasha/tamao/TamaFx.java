package dev.kiso.ninkai.client.yasha.tamao;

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
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.jutsu.katon.Hanabi;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.entity.yasha.tamao.Tama;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoShibai;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 玉緒の投げる玉と、その割れ方。凧と糸の傷み、返し（爆竹・煙玉・手筒）、遠間（鼠花火・龍勢）、手筒「宵花火」 */
final class TamaFx {
    private static final Vec3 UP = Hi.UP;
    private static final FxModel[] TAMA = {new FxModel("yasha/tama_kiku"), new FxModel("yasha/tama_botan"), new FxModel("yasha/tama_yanagi"), new FxModel("yasha/tama_hachi"), new FxModel("yasha/ryuusei"), new FxModel("yasha/nezumi"), new FxModel("yasha/shakudama"), new FxModel("yasha/yonshakudama")};

    private TamaFx() {}

    static void register() {
        FxRegistry.register("yasha/tama/shirushi", TamaFx::shirushi);
        FxRegistry.register("yasha/tama/hana", TamaFx::hana);
        FxRegistry.register("yasha/tama/naka", TamaFx::naka);
        FxRegistry.register("yasha/tama/kaesu", TamaFx::kaesu);
        FxRegistry.register("yasha/tama/nezumi_shi", TamaFx::nezumiShi);
        FxRegistry.register("yasha/tama/shikeru", TamaFx::shikeru);
        FxRegistry.register("yasha/tama/ito", TamaFx::ito);
        FxRegistry.register("yasha/tama/yabure", TamaFx::yabure);
        FxRegistry.register("yasha/tama/ochiru", TamaFx::ochiru);
        FxRegistry.register("yasha/tama/shirimochi", TamaFx::shirimochi);
        FxRegistry.register("yasha/tama/baku", TamaFx::baku);
        FxRegistry.register("yasha/tama/kemuri", TamaFx::kemuri);
        FxRegistry.register("yasha/tama/otoshi", TamaFx::otoshi);
        FxRegistry.register("yasha/tama/otosu", TamaFx::otosu);
        FxRegistry.register("yasha/tama/tezutsu_mae", TamaFx::tezutsuMae);
        FxRegistry.register("yasha/tama/tezutsu", TamaFx::tezutsu);
        FxRegistry.register("yasha/tama/ryuusei", TamaFx::ryuusei);
        FxRegistry.register("yasha/tama/tedu_tame", TamaFx::teduTame);
        FxRegistry.register("yasha/tama/tedu", TamaFx::tedu);
        FxRegistry.register("yasha/tama/tedu_hane", TamaFx::teduHane);
        FxRegistry.register("yasha/tama/tedu_shime", c -> { });
    }

    static FxContext of(Entity e, Vec3 at, Vec3 dir) {
        return new FxContext(new FxPayload(NkId.of("yasha"), at, dir, at, 1, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }

    static Vec3 cam() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** 地をなめる輪 */
    static void wa(FxDraw d, FxGround g, Vec3 at, float r, float w, FxStyle s) {
        d.groundRing(s, at, Math.max(0, r - w), r + w, 0.05F, g);
    }

    static FxStyle hikari(FxRamp r, float alpha) {
        return FxStyle.strip().ramp(r).glow(0.9F).bloom(0.5F).edge(0, 0.45F).alpha(alpha).soft(0);
    }

    // ------------------------------------------------------------ 動きの合図

    /** 動きに付けた合図（{@code tama:…}） */
    static void event(@Nullable Entity e, Vec3 pos, String arg) {
        if (e == null) return;
        Vec3 f = Vec3.directionFromRotation(0, e instanceof LivingEntity l ? l.yBodyRot : e.getYRot());
        FxContext c = of(e, e.position(), f);
        switch (arg) {
            case "hibana" -> {
                Vec3 k = Tsutsuguchi.kuchi(e, 1);
                Hi.ko(c, Hi.KIN, k, Tsutsuguchi.muki(e, 1), 40, 0.08F, 0.34F).burst(26);
                c.draw(7, (d, t, a) -> d.billboard(Hi.sen(Hi.KIN).frameAt(t), Tsutsuguchi.kuchi(e, d.partial()), 0.7F, 20));
                c.light(FxAnchor.at(k), 5, 0xFFB050, 1.2F, 6);
            }
            case "fuku", "fuku_oo" -> {
                boolean oo = arg.length() > 5;
                int n = oo ? 12 : 7;
                int seed = c.random.nextInt(999);
                c.draw(n + 5, (d, t, a) -> Hi.hashira(d, Tsutsuguchi.kuchi(e, d.partial()), Tsutsuguchi.muki(e, d.partial()), oo ? 4.6F : 2.6F, oo ? 1.1F : 0.5F, CoreCurve.clamp(a / 1.5F) * CoreCurve.clamp((n + 5 - a) / 6F), a, seed));
                Hi.ko(c, Hi.KIN, Tsutsuguchi.kuchi(e, 1), Tsutsuguchi.muki(e, 1), 24, 0.2F, oo ? 0.9F : 0.6F).burst(oo ? 60 : 30);
                if (oo) Hi.sound(c, e.position(), "tedu_ko", 1, 1);
            }
            case "utsu" -> {
                Vec3 k = Tsutsuguchi.kuchi(e, 1), m = Tsutsuguchi.muki(e, 1);
                c.draw(6, (d, t, a) -> {
                    d.billboard(Hi.ten(Hi.KIN).heat(1.6F).alpha(1 - t), k, 1.5F * (0.6F + 0.6F * t), 0);
                    d.billboard(Hi.ya(Hi.KIN, 9).turn(0.3F).alpha(1 - t), k, 2.2F, 0);
                });
                Hi.ko(c, Hi.KIN, k, m, 22, 0.2F, 0.8F).burst(34);
                Hi.kemuri(c, k.add(m.scale(0.4)), 0.2F, 0.4F, 0.9F).inherit(m.scale(0.10)).burst(8);
                c.light(FxAnchor.at(k), 9, 0xFFB860, 2, 6);
            }
            case "fu" -> Hi.kemuri(c, Tsutsuguchi.kuchi(e, 1), 0.1F, 0.18F, 0.4F).inherit(f.scale(0.05)).burst(6);
            case "kaze" -> {
                Vec3 at = e.position();
                c.emit(FxStyle.strip()).ramp(FxRamp.WIND).glow(0.5F).at(at).ring(1.8F, 0.8F).outward().speed(0.20F, 0.45F).drag(0.9F).life(7, 13).size(0.012F, 0.024F).streak(14).alpha(0.5F, Curve.BELL).burst(20);
                c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.1, 0)).ring(1.6F, 0.5F).outward().speed(0.08F, 0.2F).drag(0.88F).life(10, 20).size(0.3F, 0.6F).alpha(Curve.HOLD_FADE).playSpeed().burst(12);
            }
            case "haru" -> c.emit(FxStyle.tile("nuno", "noise")).ramp(FxRamp.WHITE).glow(0.1F).lit(0.6F).at(e.position().add(f.scale(0.8))).ring(1.2F, 0.6F).upward(70).speed(0.03F, 0.10F).gravity(0.004F).drag(0.93F).tumble().spin(-12, 12).life(14, 30).size(0.03F, 0.07F).burst(12);
            case "wa" -> {
                float from = c.rand(0, 360);
                c.draw(14, (d, t, a) -> {
                    float run = CoreCurve.out(CoreCurve.clamp(a / 6F));
                    d.at(e.getPosition(d.partial()).add(0, 1.0, 0)).rotY(from).slash(FxStyle.tile("flame", "noise").ramp(Hi.KIN).heat(1.2F).glow(1).bloom(1).uvA(3, 1).uvB(2, 1).scrollA(-0.12F, 0).edge(0.03F, 0.35F).erode(0.05F + 0.95F * CoreCurve.clamp((a - 5) / 9F)).soft(0), 1.1F, 2.5F + 0.4F * t, 0, 350 * run);
                });
                c.every(1, n -> {
                    if (n < 7) Hi.ko(c, Hi.KIN, Tsutsuguchi.kuchi(e, 1), UP, 90, 0.04F, 0.2F).burst(7);
                });
            }
            case "tedama", "motsu" -> {
                boolean oo = arg.equals("motsu");
                int n = oo ? 28 : 7;
                FxModel m = TAMA[oo ? Sora.SHAKU : c.random.nextInt(4)];
                c.draw(n, (d, t, a) -> {
                    Vec3 p = oo ? Tsutsuguchi.hone(e, "hand_l", d.partial()).add(f.x * 0.2, 0.62, f.z * 0.2) : Tsutsuguchi.hone(e, "hand_l", d.partial()).add(0, 0.12, 0);
                    d.at(p).rotY(a * 6).scale(CoreCurve.back(CoreCurve.clamp(a / 4F)));
                    m.draw(d, 1, m.plain().lit(0.6F).glow(0.12F).solid(true));
                    Hi.jiri(d, p.add(0, oo ? 0.75 : 0.42, 0), Hi.KIN, a, 1, oo ? 0.9F : 0.5F);
                });
            }
            case "hanasu" -> Hi.ko(c, Hi.KIN, Tsutsuguchi.hone(e, "hand_l", 1), f, 40, 0.06F, 0.22F).burst(12);
            default -> { }
        }
    }

    // ------------------------------------------------------------ 玉そのもの

    /** 舞台が持つ一枚の絵の中で、いま飛んでいる玉をすべて描く */
    static void tamaDraw(TamaButai b, FxDraw d, float time) {
        for (Tama t : Tama.of(b.who)) {
            float pt = d.partial(), a = t.age(pt), u = Mth.clamp(a / t.dur(), 0, 1);
            int k = t.shu(), m = t.mode();
            Vec3 p = t.michi(pt);
            if (p == null) p = t.getPosition(pt);
            FxModel f = TAMA[k];
            FxRamp iro = Hi.iro(k);
            Vec3 q = t.michi(pt - 1.5F), go = q == null ? new Vec3(0, 0, 1) : p.subtract(q);
            if (go.lengthSqr() < 1.0E-6) go = new Vec3(0, 1, 0);
            if (k == Sora.YA) {
                // 龍勢: 竹の尾を引く火矢
                o(d, t, pt, 16, 0.20F, Hi.KIN, 1.3F);
                d.at(p).litFrom(p).face(go.scale(-1)).rotZ(time * 14);
                f.draw(d, 1.1F, f.plain().lit(0.5F).glow(0.3F).solid(true));
                Hi.jiri(d, p.subtract(go.normalize().scale(0.45)), Hi.KIN, time, 0.3F, 1.1F);
                continue;
            }
            if (k == Sora.NEZUMI) {
                Vec3 v = t.getPosition(pt).subtract(t.getPosition(pt - 1));
                d.at(p.add(0, 0.16, 0)).litFrom(p.add(0, 0.6, 0)).rotY(time * 41);
                f.draw(d, 1.35F, f.plain().lit(0.6F).glow(0.25F).solid(true));
                for (int i = 0; i < 3; i++) {
                    float g = time * 0.72F + i * 2.1F;
                    d.billboard(Hi.sen(i == 0 ? Hi.KIN : iro).frameAt(0.2F + 0.4F * Mth.frac(time * 0.6F + i * 0.3F)).heat(1.3F), p.add(0.34 * Mth.cos(g), 0.18, 0.34 * Mth.sin(g)), 0.55F, g * 50);
                }
                d.billboard(Hi.ten(iro).heat(1.2F).alpha(0.5F), p.add(0, 0.15, 0), 0.95F, 0);
                d.light(p.add(0, 0.4, 0), 4.5F, 0x70FFB0, 1.1F);
                if (v.lengthSqr() > 1.0E-4) d.beam(Hi.o(iro).frame((time * 0.8F) % 6).heat(1.1F), p.subtract(v.scale(8)).add(0, 0.1, 0), p.add(0, 0.14, 0), 0.24F);
                continue;
            }
            float s = (float) t.futosa(), kuru = m == Tama.KAESU ? 46 : m == Tama.JIRI ? 0 : k >= Sora.SHAKU ? 7 : 17;
            float netsu = m == Tama.JIRI ? CoreCurve.in(u) : 0, mya = m == Tama.JIRI ? 0.5F + 0.5F * Mth.sin(a * (0.5F + 1.7F * u)) : 0;
            if (m == Tama.KAESU || m == Tama.TOBU && k < Sora.SHAKU) o(d, t, pt, m == Tama.KAESU ? 11 : 7, s * (m == Tama.KAESU ? 0.9F : 0.5F), iro, m == Tama.KAESU ? 1.4F : 0.8F);
            if (k >= Sora.SHAKU && (m == Tama.TOBU || m == Tama.OCHIRU || m == Tama.KAESU)) o(d, t, pt, 12, s * 0.85F, Hi.KIN, 1.2F);
            float puku = 1 + 0.10F * netsu * mya;
            d.at(p).litFrom(p.add(0, 0.5, 0)).face(new Vec3(go.x, 0, go.z).lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : new Vec3(go.x, 0, go.z)).rotX(a * kuru).rotY(t.tane() * 40).scale(puku);
            f.draw(d, 1, f.plain().lit(0.62F).glow(0.10F + 0.55F * netsu * (0.4F + 0.6F * mya)).solid(true));
            Vec3 hi = f.at("hi");
            if (hi == null) hi = p.add(0, s, 0);
            // 導火線。残りが短いほど、火花が荒くなる
            Hi.jiri(d, hi, iro, time + t.getId() * 3, m == Tama.JIRI || m == Tama.MATSU ? 1 - u : 1, k == Sora.YONSHAKU ? 2.4F : k == Sora.SHAKU ? 1.6F : 1);
            if (m == Tama.JIRI) d.billboard(Hi.ten(iro).heat(1.1F).alpha(0.25F + 0.45F * netsu * mya), p, s * 3.6F, 0);
            else if (k >= Sora.SHAKU) d.billboard(Hi.ten(Hi.KIN).heat(0.9F).alpha(0.30F), p, s * 2.6F, 0);
        }
    }

    /** 通った跡の火の尾 */
    private static void o(FxDraw d, Tama t, float pt, int len, float w, FxRamp r, float heat) {
        FxPath p = new FxPath();
        for (int j = 0; j <= 9; j++) {
            Vec3 v = t.michi(pt - len * (1 - j / 9F));
            if (v != null) p.add(v, w * (0.15F + 0.85F * j / 9F));
        }
        if (p.size() > 2) d.ribbon(Hi.o(r).frame((d.time() * 0.8F + t.getId()) % 6).heat(heat), p);
    }

    /** 投げられた玉が、どこで、どんな形に割れるか */
    private static void shirushi(FxContext c) {
        int k = Math.round(c.param(0, 0)), n = Math.round(c.param(1, 50));
        float r = (float) Sora.HIRO[k];
        FxRamp iro = Hi.iro(k);
        Vec3 at = c.pos;
        FxGround g = c.ground(r + 1.5F);
        float turn = c.rand(0, 360);
        c.draw(n, (d, t, a) -> {
            float in = CoreCurve.out(CoreCurve.clamp(a / 6F)), iki = 0.75F + 0.25F * Mth.sin(a * (0.3F + 1.1F * t)), semaru = t * t;
            wa(d, g, at, r * in, 0.07F, hikari(iro, 0.85F * iki));
            // 時の輪が、縁へ満ちてゆく
            float r0 = k == Sora.BOTAN ? (float) Sora.BOTAN_NAKA : 0;
            wa(d, g, at, Mth.lerp(t, r0, r), 0.05F, hikari(iro, 0.55F));
            d.groundRing(FxStyle.tile("noise").ramp(iro).glow(0.5F).alpha(0.05F + 0.20F * semaru).uvA(5, 1).edge(0, 0.05F).soft(0), at, r0, Mth.lerp(t, r0, r), 0.04F, g);
            switch (k) {
                case Sora.KIKU -> {
                    for (int i = 0; i < 12; i++) suji(d, g, at, turn + i * 30, 0.5F, r * 0.94F * in, 0.05F, hikari(iro, 0.45F * iki));
                }
                case Sora.BOTAN -> {
                    // 真ん中は安全。白い輪が、静かに息をする
                    wa(d, g, at, r0 * in, 0.09F, hikari(Hi.GIN, 0.95F));
                    d.at(at.add(0, 0.05, 0)).ring(FxStyle.strip().ramp(Hi.GIN).glow(0.6F).edge(0, 0.6F).alpha(0.10F + 0.10F * iki).soft(0.2F), 0, r0);
                    for (int i = 0; i < 8; i++) suji(d, g, at, turn + i * 45 + a * 1.4F, r0 + 0.3F, r * 0.92F, 0.10F, hikari(iro, 0.5F * iki));
                }
                case Sora.YANAGI -> {
                    for (int i = 0; i < 22; i++) {
                        float h = Hi.hash(i * 7), q = (turn + i * 16.4F) * Mth.DEG_TO_RAD, x = Mth.sin(q) * r * in, z = Mth.cos(q) * r * in;
                        Vec3 p = new Vec3(at.x + x, g.height(at.x + x, at.z + z) + 0.05, at.z + z);
                        d.beam(hikari(iro, 0.35F + 0.4F * semaru), p, p.add(0, 0.5 + 0.9 * h * (0.4 + 0.6 * iki), 0), 0.03F);
                    }
                }
                case Sora.HACHI -> {
                    for (int i = 0; i < Sora.HACHI_KAZU; i++) {
                        float q = turn + i * 360F / Sora.HACHI_KAZU;
                        FxPath p = new FxPath();
                        for (int j = 0; j <= 14; j++) {
                            float s = 0.4F + (r - 0.4F) * in * j / 14F, w = (q + 9 * Mth.sin(j * 1.35F + a * 0.35F)) * Mth.DEG_TO_RAD, x = Mth.sin(w) * s, z = Mth.cos(w) * s;
                            p.add(at.x + x, g.height(at.x + x, at.z + z) + 0.07, at.z + z, 0.05F, 1);
                        }
                        d.ribbon(hikari(iro, 0.55F * iki), p);
                    }
                }
                default -> { }
            }
        });
    }

    private static void suji(FxDraw d, FxGround g, Vec3 at, float deg, float r0, float r1, float w, FxStyle s) {
        float x = Mth.sin(deg * Mth.DEG_TO_RAD), z = Mth.cos(deg * Mth.DEG_TO_RAD);
        FxPath p = new FxPath();
        for (int j = 0; j <= 6; j++) {
            float q = Mth.lerp(j / 6F, r0, r1);
            p.add(at.x + x * q, g.height(at.x + x * q, at.z + z * q) + 0.07, at.z + z * q, w, 1);
        }
        d.ribbon(s, p);
    }

    // ------------------------------------------------------------ 割れる

    private static void hana(FxContext c) {
        int k = Math.round(c.param(0, 0)), seed = Math.round(c.param(1, 0));
        boolean kite = c.param(2, 0) > 0.5F;
        float r = (float) Sora.HIRO[k];
        FxRamp iro = Hi.iro(k);
        Vec3 at = c.pos, o = at.add(0, kite ? 0 : 0.5, 0);
        boolean oo = k == Sora.SHAKU;
        Hi.sound(c, at, k == Sora.NEZUMI || k == Sora.YA ? "wareru_ko" : oo ? "wareru_oo" : "wareru", oo ? 1.4F : 1, k == Sora.BOTAN ? 0.92F : k == Sora.HACHI ? 1.12F : 1);
        // 芯の閃き
        FxStyle ten = Hi.ten(iro), ray = Hi.ya(iro, 13), sen = Hi.sen(iro);
        float e = k == Sora.NEZUMI ? 1.1F : k == Sora.YA ? 1.5F : oo ? 4.2F : 2.6F;
        c.draw(8, (d, t, a) -> {
            Hanabi.shin(d, o, ten, ray, e, a, seed);
            if (a < 3) d.billboard(Hi.ten(Hi.GIN).heat(1.7F).alpha(1 - a / 3), o, e * 0.6F, 0);
            d.warpRing(o, r * 1.3F, t, 0.14F, 1.1F * (1 - t));
        });
        c.light(FxAnchor.at(o.add(0, 1, 0)), r * 2.6F, Hi.akari(iro), oo ? 4 : 2.6F, oo ? 20 : 13);
        Stage.shine(() -> o, r * 5, Hi.akari(iro), oo ? 1.8F : 1.0F, 1, 2, 18).shade(0.1F);
        FxScreen.shake(k == Sora.NEZUMI ? 0.15F : oo ? 0.9F : 0.4F, oo ? 14 : 8, at, oo ? 46 : 24);
        if (!kite) {
            FxGround g = c.ground(r + 2);
            c.draw(12, (d, t, a) -> {
                float q = CoreCurve.out(t);
                wa(d, g, at, r * (0.25F + 0.85F * q), 0.28F * (1 - t) + 0.03F, hikari(iro, 0.9F * (1 - t)));
            });
            if (k != Sora.NEZUMI) c.decal(FxStyle.sprite("ink_blot").ramp(FxRamp.DARK_SMOKE).heat(0.2F).glow(0).bloom(0).lit(0.5F).frameAt(0.85F).alpha(0.7F), at, r * 0.42F, c.rand(0, 360), 130);
            c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.12, 0)).ring(r * 0.3F, 0.5F).outward().lift(0.02F).speed(0.12F, 0.34F).drag(0.86F).life(12, 26).size(0.4F, 0.9F).alpha(Curve.HOLD_FADE).playSpeed().burst(k == Sora.NEZUMI ? 4 : 11);
        }
        Hi.kemuri(c, o, r * 0.22F, r * 0.16F, r * 0.34F).burst(k == Sora.NEZUMI ? 3 : 10);
        if (kite) {
            TamaButai b = TamaButai.of(c);
            if (b != null) {
                b.tako.yabureru(c, o, 12);
                b.tako.moeru = 26;
                b.tako.furue = 14;
            }
        }
        switch (k) {
            case Sora.BOTAN -> botan(c, at, o, r, iro, seed, kite);
            case Sora.YANAGI -> {
                if (kite) kiku(c, o, r, iro, seed, true);
                else yanagi(c, at, r, iro, seed);
            }
            case Sora.HACHI -> {
                if (kite) kiku(c, o, r * 0.7F, iro, seed, true);
                else hachi(c, at, iro, seed);
            }
            case Sora.NEZUMI, Sora.YA -> {
                Hanabi h = Hanabi.tama(o, 34, r, 0.3F, seed).air(0.30F, 0.05F);
                c.draw(15, (d, t, a) -> {
                    for (int i = 0; i < h.n; i++) h.tail(d, Hi.o(iro).heat(1.3F - 0.6F * t).erode(CoreCurve.clamp((a - 6) / 9F)), i, a, 5, 0.05F, 4);
                });
            }
            default -> kiku(c, o, r, iro, seed, kite);
        }
        if (oo) c.after(3, () -> Hi.ko(c, Hi.KIN, o, UP, 85, 0.3F, 1.1F).burst(90));
    }

    /** 菊: 金の尾を引いて、丸く。途中で先の色が変わる */
    private static void kiku(FxContext c, Vec3 o, float r, FxRamp iro, int seed, boolean maru) {
        boolean oo = r > 5.5F;
        Hanabi h = Hanabi.tama(o, oo ? 210 : 150, r * 1.04F, 0.10F, seed).air(0.27F, 0.022F * r / 4);
        if (!maru) for (int i = 0; i < h.n; i++) h.y[i] = Math.abs(h.y[i]) * 0.92F;
        FxStyle o1 = Hi.o(iro == Hi.GIN || iro == Hi.RURI ? iro : Hi.KIN), t1 = Hi.ten(oo ? Hi.MOMO : iro == Hi.KIN ? Hi.BENI : iro);
        float k = r / 4.2F;
        c.draw(oo ? 34 : 27, (d, t, a) -> {
            float gone = CoreCurve.smooth((a - (oo ? 16 : 11)) / 14F);
            for (int i = 0; i < h.n; i++) {
                float own = CoreCurve.clamp(gone * 1.35F - 0.35F * Hi.hash(i * 5 + seed));
                if (own >= 1) continue;
                h.tail(d, o1.heat(1.45F - 0.7F * t).erode(0.02F + 0.98F * own), i, a, 9, 0.075F * k, 5);
                if (a > 5) d.billboard(t1.heat(1.25F).alpha((1 - own) * CoreCurve.clamp((a - 5) / 3)), h.at(i, a), 0.24F * k, 0);
            }
        });
        Hi.ko(c, iro == Hi.KIN ? Hi.KIN : iro, o, UP, maru ? 180 : 88, 0.15F, 0.6F).burst(40);
    }

    /** 牡丹: 真ん中を空けて、紅の輪が花びらの形に跳ね、輪の上だけに降る */
    private static void botan(FxContext c, Vec3 at, Vec3 o, float r, FxRamp iro, int seed, boolean kite) {
        if (kite) {
            kiku(c, o, r * 0.8F, iro, seed, true);
            return;
        }
        float r0 = (float) Sora.BOTAN_NAKA;
        int n = 150;
        FxPath p = new FxPath();
        FxStyle ito = Hi.o(iro), ten = Hi.ten(iro), kin = Hi.ten(Hi.KIN);
        c.draw(30, (d, t, a) -> {
            float gone = CoreCurve.smooth((a - 15) / 14F), run = 1 - (float) Math.exp(-0.26F * a);
            for (int i = 0; i < n; i++) {
                float h = Hi.hash(i * 3 + seed), q = i * 2.39996F, hana = 0.82F + 0.18F * Math.abs(Mth.cos(q * 2.5F)), reach = Mth.lerp(h, r0 + 0.25F, r) * hana, own = CoreCurve.clamp(gone * 1.3F - 0.3F * h), high = 1.5F + 2.0F * Hi.hash(i * 11 + seed);
                if (own >= 1) continue;
                p.clear();
                for (int j = 0; j <= 5; j++) {
                    float b = Math.max(0, a - 6 * (1 - j / 5F)), u = 1 - (float) Math.exp(-0.26F * b);
                    p.add(at.x + Mth.sin(q) * Math.max(0.05F, reach * u), at.y + 0.15 + high * 4 * u * (1 - u * 0.86F) * 0.9F, at.z + Mth.cos(q) * Math.max(0.05F, reach * u), 0.085F * (0.3F + 0.7F * j / 5F), 1);
                }
                d.ribbon(ito.frame((a + i) % 6).heat(1.4F - 0.5F * t).erode(0.02F + 0.98F * own), p);
                if (a > 3) d.billboard((i % 4 == 0 ? kin : ten).heat(1.2F).alpha(1 - own), p.point(5), 0.26F, 0);
            }
            // 空いた真ん中を囲む、花の壁
            d.at(at.add(0, 0.05, 0)).cylinder(FxStyle.tile("flame", "noise").ramp(iro).heat(0.9F).glow(1).bloom(0.7F).uvA(6, 1).uvB(4, 1).scrollA(0, 0.06F).edge(0, 0.4F).erode(0.25F + 0.75F * CoreCurve.clamp((a - 3) / 10F)).alpha(0.55F * (1 - CoreCurve.clamp((a - 5) / 8F))).soft(0.3F), r0 + 0.1F + 0.5F * run, r0 + 0.5F + 1.6F * run, 2.0F * run);
        });
    }

    /** 柳: 銀の枝が頭の上から垂れて、しばらく残る */
    private static void yanagi(FxContext c, Vec3 at, float r, FxRamp iro, int seed) {
        int life = Sora.YANAGI_NAGA;
        FxPath p = new FxPath();
        FxStyle ito = Hi.o(iro), ten = Hi.ten(iro), sen = Hi.sen(iro);
        c.draw(life + 14, (d, t, a) -> {
            float gone = CoreCurve.clamp((a - life + 10) / 22F);
            for (int i = 0; i < 74; i++) {
                float h = Hi.hash(i * 5 + seed), q = i * 2.39996F, reach = r * Mth.sqrt((i + 0.6F) / 74), run = CoreCurve.clamp((a - 2 * h) / 15F), own = CoreCurve.clamp(gone * 1.4F - 0.4F * h);
                if (own >= 1) continue;
                float yure = 0.10F * Mth.sin(a * 0.09F + i);
                p.clear();
                for (int j = 0; j <= 9; j++) {
                    float s = j / 9F * run, x = 1 - (1 - s) * (1 - s);
                    p.add(at.x + Mth.sin(q) * (reach * x + yure * s), at.y + 0.6 + 4.4 * Mth.sin(Math.min(1, s * 2.4F) * Mth.HALF_PI) - 4.9 * s * s, at.z + Mth.cos(q) * (reach * x + yure * s), 0.050F * (0.5F + 0.5F * h) * (j == 0 ? 0.2F : 1), 1);
                }
                d.ribbon(ito.frame((a * 0.9F + i) % 6).heat(1.15F - 0.45F * CoreCurve.clamp(a / 60)).erode(0.05F + 0.95F * own), p);
                // 枝を伝って落ちる火の粒
                float s = Mth.frac(a * 0.03F + h);
                if (run >= 1) d.billboard(ten.heat(1.2F).alpha(0.8F * (1 - own)), p.at(s), 0.16F, 0);
                if ((int) (a * 0.4F + i * 7) % 11 == 0 && run >= 1) d.billboard(sen.frameAt(Mth.frac(a * 0.25F)).alpha(1 - own), p.point(9), 0.34F, i * 40);
            }
            d.light(at.add(0, 2, 0), r * 2.4F, Hi.akari(iro), 1.2F * (1 - gone));
        });
        c.every(2, n -> {
            if (n * 2 < life) c.emit(FxStyle.spark()).ramp(iro).glow(1).bloom(0.8F).at(at.add(0, 3.6, 0)).ring(r * 0.55F, r * 0.9F).dir(new Vec3(0, -1, 0), 10).speed(0.04F, 0.12F).gravity(0.004F).life(22, 40).size(0.018F, 0.04F).streak(1.4F).dieOnHit().burst(3);
        });
    }

    /** 蜂: 九匹が、唸りながらでたらめに走る。道は {@link Sora#hachi} と同じ */
    private static void hachi(FxContext c, Vec3 at, FxRamp iro, int seed) {
        int n = Sora.HACHI_NAGA;
        Hi.sound(c, at, "hachi", 1, 1);
        FxStyle ito = Hi.o(iro), ten = Hi.ten(iro);
        c.draw(n + 8, (d, t, a) -> {
            float b = Math.min(a, n), own = CoreCurve.clamp((a - n) / 8F);
            for (int i = 0; i < Sora.HACHI_KAZU; i++) {
                FxPath p = new FxPath();
                for (int j = 0; j <= 9; j++) p.add(at.add(Sora.hachi(seed, i, Math.max(0, b - 8 * (1 - j / 9F)))), 0.15F * (0.15F + 0.85F * j / 9F));
                d.ribbon(ito.frame((a + i) % 6).heat(1.35F).erode(0.02F + 0.98F * own), p);
                Vec3 h = p.point(9);
                if (own < 1) {
                    d.billboard(ten.heat(1.4F).alpha(1 - own), h, 0.42F, 0);
                    d.billboard(Hi.sen(Hi.GIN).frameAt(0.2F + 0.5F * Mth.frac(a * 0.7F + i * 0.3F)), h, 0.55F, a * 60 + i * 40);
                    if (i % 3 == 0) d.light(h, 4, Hi.akari(iro), 1.2F * (1 - own));
                }
            }
        });
        for (int i = 0; i < Sora.HACHI_KAZU; i++) {
            int k = i;
            c.after(n - 2, () -> {
                Vec3 p = at.add(Sora.hachi(seed, k, n));
                Hi.ko(c, iro, p, UP, 90, 0.05F, 0.2F).burst(9);
                if (k % 3 == 0) Hi.sound(c, p, "wareru_ko", 0.6F, 1.3F);
            });
        }
    }

    /** 牡丹の空いた真ん中で、無事だった */
    private static void naka(FxContext c) {
        Entity e = c.targetEntity();
        Vec3 at = e == null ? c.pos : e.position();
        Hi.sound(c, at, "kuguri", 0.9F, 1.2F);
        c.draw(14, (d, t, a) -> d.at(at.add(0, 0.1 + 1.5 * t, 0)).ring(hikari(Hi.GIN, 0.8F * (1 - t)), 0.8F + 0.5F * t, 0.95F + 0.6F * t));
    }

    // ------------------------------------------------------------ 打ち返す

    private static void kaesu(FxContext c) {
        int k = Math.round(c.param(0, 0));
        FxRamp iro = Hi.iro(k);
        boolean oo = k == Sora.SHAKU;
        Vec3 at = c.pos;
        Hi.sound(c, at, oo ? "kaesu_oo" : "kaesu", 1.2F, c.rand(0.94F, 1.06F));
        Vec3 v = c.entity() == null ? UP : at.subtract(c.entity().getEyePosition()).normalize();
        c.draw(9, (d, t, a) -> {
            d.billboard(Hi.ten(Hi.GIN).heat(1.7F).alpha(1 - t), at, (oo ? 2.2F : 1.2F) * (0.7F + 0.6F * t), 0);
            d.billboard(oo ? Hi.ya(iro, 9).heat(1.4F).alpha(1 - t) : Hi.sen(iro).frameAt(t).heat(1.4F), at, oo ? 4.2F : 1.8F, 25);
            d.at(at).face(v).rotX(90).ring(hikari(iro, 1 - t), (0.4F + 2.2F * CoreCurve.out(t)) * (oo ? 1.6F : 1), (0.6F + 2.4F * CoreCurve.out(t)) * (oo ? 1.6F : 1));
            d.warpRing(at, oo ? 4 : 2.4F, t, 0.2F, 1.4F * (1 - t));
        });
        Hi.ko(c, Hi.KIN, at, v, 46, 0.2F, 0.75F).burst(oo ? 60 : 34);
        c.light(FxAnchor.at(at), oo ? 11 : 7, Hi.akari(iro), 2.4F, 9);
        FxScreen.shake(oo ? 0.7F : 0.35F, 7, at, 20);
        if (c.entity() == Minecraft.getInstance().player) {
            Sakuga.hold(oo ? 3 : 2, 0.03F);
            FxScreen.speedLines(oo ? 0.7F : 0.4F, 6, 0xFFE8B0);
        }
    }

    private static void nezumiShi(FxContext c) {
        Hi.kemuri(c, c.pos.add(0, 0.2, 0), 0.1F, 0.25F, 0.5F).burst(4);
        Hi.ko(c, Hi.TAKE, c.pos.add(0, 0.2, 0), UP, 80, 0.05F, 0.2F).burst(12);
        Hi.sound(c, c.pos, "shikeru", 0.7F, 1.4F);
    }

    /** 水を浴びて、湿気る */
    private static void shikeru(FxContext c) {
        Hi.sound(c, c.pos, "shikeru", 1, 1);
        c.emit("smoke_steam").ramp(FxRamp.WHITE).glow(0.05F).lit(0.8F).at(c.pos.add(0, 0.4, 0)).sphere(0.25F).upward(30).speed(0.03F, 0.09F).drag(0.95F).life(20, 40).size(0.3F, 0.7F).alpha(0.6F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(9);
        c.emit("water_droplet").ramp(FxRamp.WATER).lit(0.5F).at(c.pos.add(0, 0.4, 0)).upward(60).speed(0.06F, 0.2F).gravity(0.03F).life(10, 20).size(0.04F, 0.10F).pickFrame().dieOnHit().burst(14);
    }

    // ------------------------------------------------------------ 凧と糸

    private static void ito(FxContext c) {
        Vec3 at = c.pos.add(0, 0.7, 0);
        int kizu = Math.round(c.param(0, 34));
        Hi.sound(c, at, "ito", 1.1F, 0.9F + 0.003F * kizu);
        TamaButai b = TamaButai.of(c);
        if (b != null) {
            b.tako.furue = 14;
            b.tako.hane = 12;
        }
        c.draw(8, (d, t, a) -> {
            d.billboard(Hi.sen(Hi.GIN).frameAt(t).heat(1.4F), at, 1.5F, 15);
            d.at(at).rotX(70).rotZ(30).ring(hikari(Hi.GIN, 1 - t), 0.3F + 1.6F * t, 0.36F + 1.7F * t);
        });
        c.emit(FxStyle.tile("nuno", "noise")).ramp(FxRamp.WHITE).glow(0.1F).lit(0.6F).at(at).sphere(0.3F).upward(80).speed(0.05F, 0.2F).gravity(0.008F).drag(0.93F).tumble().spin(-14, 14).life(20, 40).size(0.03F, 0.08F).burst(12);
        FxScreen.shake(0.25F, 5, at, 14);
    }

    private static void yabure(FxContext c) {
        int kizu = Math.round(c.param(0, 34));
        TamaButai b = TamaButai.of(c);
        Vec3 at = c.entity() == null ? c.pos : c.entity().position();
        Hi.sound(c, at, "yabure", 1.2F, 1.1F - 0.002F * kizu);
        if (b != null) {
            b.tako.yabureru(c, at, 6 + kizu / 10);
            b.tako.moeru = Math.max(b.tako.moeru, 12);
        }
    }

    /** きりもみで墜ちる。煙が渦を巻く */
    private static void ochiru(FxContext c) {
        int n = Math.round(c.param(0, 20));
        Vec3 at = c.pos;
        FxGround g = c.ground(5);
        Hi.sound(c, at, "ochiru", 1.2F, 1);
        c.draw(n, (d, t, a) -> wa(d, g, at, 3.4F - 1.6F * t, 0.12F, hikari(Hi.GIN, 0.4F + 0.5F * t)));
        Entity e = c.entity();
        c.every(1, i -> {
            if (i >= n || e == null) return;
            Vec3 p = e.position();
            Hi.kemuri(c, p, 0.5F, 0.4F, 0.9F).burst(3);
            Hi.ko(c, Hi.KIN, p, UP, 90, 0.03F, 0.14F).burst(4);
        });
    }

    /** 尻もち。頭のまわりを、星が回る */
    private static void shirimochi(FxContext c) {
        Vec3 at = c.pos;
        Hi.sound(c, at, "shirimochi", 1.2F, 1);
        FxScreen.shake(0.5F, 8, at, 20);
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.12, 0)).ring(0.8F, 0.5F).outward().lift(0.02F).speed(0.10F, 0.32F).drag(0.86F).life(14, 28).size(0.4F, 0.9F).alpha(Curve.HOLD_FADE).playSpeed().burst(24);
        TamaButai b = TamaButai.of(c);
        if (b != null) b.tako.yabureru(c, at.add(0, 0.6, 0), 18);
        Entity e = c.entity();
        if (e == null) return;
        c.draw(6, 74, (d, t, a) -> {
            Vec3 o = Tsutsuguchi.hone(e, "atama", d.partial()).add(0, 0.16, 0);
            float out = CoreCurve.clamp((a - 62) / 12F);
            for (int i = 0; i < 5; i++) {
                float q = a * 0.19F + i * Mth.TWO_PI / 5;
                Vec3 p = o.add(0.52 * Mth.cos(q), 0.07 * Mth.sin(q * 2), 0.52 * Mth.sin(q));
                FxRamp r = Hi.NANAIRO[(i * 2) % 7];
                d.billboard(FxStyle.sprite("light_sparkle").ramp(r).glow(1).bloom(0.7F).frameAt(0.35F).alpha(1 - out).soft(0), p, 0.15F, a * 6);
                d.billboard(Hi.ten(r).heat(1).alpha(0.35F * (1 - out)), p, 0.18F, 0);
            }
        });
    }

    // ------------------------------------------------------------ 返し

    /** 爆竹の束。赤い筒の列が、端から順にはぜる */
    private static void baku(FxContext c) {
        int naru = Math.round(c.param(0, 10)), yamu = Math.round(c.param(1, 34));
        Vec3 at = c.pos;
        float r = (float) dev.kiso.ninkai.entity.yasha.tamao.TamaoWaza.BAKU_HIRO;
        FxGround g = c.ground(r + 1);
        FxStyle aka = FxStyle.tile("noise").ramp(FxRamp.VERMILION).heat(0.55F).glow(0.12F).lit(0.6F).solid(true).edge(0, 0).soft(0);
        c.draw(yamu, (d, t, a) -> {
            float iki = 0.6F + 0.4F * Mth.sin(a * 0.9F);
            wa(d, g, at, r, 0.07F, hikari(Hi.BENI, 0.8F * iki));
            d.groundRing(FxStyle.tile("noise").ramp(Hi.BENI).glow(0.5F).alpha(0.10F + 0.08F * iki).uvA(5, 1).edge(0, 0.05F).soft(0), at, 0, r, 0.04F, g);
            // 束。火が進んだ所から無くなる
            float hajike = CoreCurve.clamp((a - naru) / (yamu - naru));
            for (int i = 0; i < 26; i++) {
                float u = i / 25F, q = u * 9.4F, s = 0.30F + 0.95F * u;
                if (u < hajike) continue;
                Vec3 p = at.add(Mth.cos(q) * s, 0.10, Mth.sin(q) * s);
                d.at(p).litFrom(at.add(0, 1, 0)).rotY(-q * 57.3F + (i % 2 == 0 ? 64 : -64)).rotX(90).cylinder(aka, 0.07F, 0.07F, 0.36F);
            }
            float q = hajike * 9.4F, s = 0.30F + 0.95F * hajike;
            Hi.jiri(d, at.add(Mth.cos(q) * s, 0.14, Mth.sin(q) * s), Hi.KIN, a, 1 - t, 0.9F);
        });
        Hi.sound(c, at, "jiri", 0.8F, 1.4F);
        c.after(naru, () -> Hi.sound(c, at, "bakuchiku", 1.2F, 1));
        c.every(1, n -> {
            if (n < naru || n >= yamu) return;
            for (int i = 0; i < 4; i++) {
                float q = c.rand(0, Mth.TWO_PI), s = r * Mth.sqrt(c.rand(0, 1));
                Vec3 p = at.add(Mth.cos(q) * s, 0.15 + c.rand(0, 1.3F), Mth.sin(q) * s);
                float big = c.rand(0.8F, 1.7F), rot = c.rand(0, 360);
                c.draw(5, (d, t, a) -> {
                    d.billboard(Hi.ten(Hi.KIN).heat(1.6F).alpha(1 - t), p, 0.55F * big, 0);
                    d.billboard(Hi.sen(Hi.KIN).frameAt(t), p, 1.0F * big, rot);
                });
                Hi.ko(c, Hi.KIN, p, UP, 90, 0.06F, 0.3F).burst(5);
            }
            c.emit(FxStyle.tile("nuno")).ramp(FxRamp.VERMILION).glow(0.05F).lit(0.7F).at(at.add(0, 0.2, 0)).ring(r * 0.5F, r * 0.8F).upward(50).speed(0.08F, 0.26F).gravity(0.012F).drag(0.94F).tumble().spin(-20, 20).life(24, 50).size(0.02F, 0.05F).stick().burst(5);
            if (n % 4 == 0) Hi.kemuri(c, at.add(0, 0.4, 0), r * 0.5F, 0.5F, 1.1F).burst(2);
            if (n % 2 == 0) c.light(FxAnchor.at(at.add(c.rand(-1, 1), 0.9, c.rand(-1, 1))), 10, 0xFFB050, c.rand(1.4F, 3), 3);
        });
    }

    /** 煙玉。桃と白の煙が、ぼんと膨らむ */
    private static void kemuri(FxContext c) {
        Vec3 at = c.pos.add(0, 0.8, 0);
        Hi.sound(c, at, "kemuri", 1.2F, 1);
        FxRamp momo = FxRamp.stops(0F, 0x4A3048, 0.4F, 0xA87890, 0.75F, 0xF0C8D0, 1F, 0xFFF6F2);
        for (int i = 0; i < 2; i++) c.emit("smoke_billow").ramp(i == 0 ? momo : FxRamp.SMOKE).glow(0.10F).lit(0.7F).soft(1).at(at).sphere(0.6F).outward().speed(0.10F, 0.26F).lift(0.01F).drag(0.84F).life(26, 52).size(0.8F, 1.7F).sizeCurve(Curve.of(0, 0.3F, 0.2F, 0.9F, 1, 1.2F)).alpha(0.9F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.15F, 1, 1)).rotation(-60, 60).spin(-1, 1).burst(16);
        Hi.ko(c, Hi.MOMO, at, UP, 90, 0.08F, 0.36F).burst(22);
        c.draw(6, (d, t, a) -> d.billboard(Hi.ten(Hi.MOMO).heat(1.5F).alpha(1 - t), at, 2.6F, 0));
        c.light(FxAnchor.at(at), 8, 0xFFB0C8, 1.8F, 8);
    }

    /** 真上に出た凧の影が、足元を追い、止まる */
    private static void otoshi(FxContext c) {
        Entity foe = c.targetEntity();
        int tome = Math.round(c.param(0, 12)), tsuku = Math.round(c.param(1, 22));
        float r = c.param(2, 2.7F);
        Vec3[] at = {foe == null ? c.pos : foe.position()};
        FxGround[] g = {c.with(at[0], UP, 1).ground(r + 6)};
        Hi.sound(c, at[0], "unari", 1, 1.3F);
        c.draw(tsuku + 1, (d, t, a) -> {
            if (a < tome && foe != null) at[0] = foe.getPosition(d.partial());
            float semaru = CoreCurve.clamp((a - tome) / (tsuku - tome)), iki = a < tome ? 0.5F + 0.3F * Mth.sin(a * 0.8F) : 1;
            // 四角い影
            d.at(at[0].add(0, 0.05, 0)).rotY(c.dir.x == 0 ? 20 : 45).floor(FxStyle.tile("noise").ramp(FxRamp.INK).glow(0).lit(0).alpha(0.32F + 0.3F * semaru).edge(0.08F, 0.08F).edgeSoft(0.3F).soft(0.4F), r * (1.15F - 0.3F * semaru), r * (1.35F - 0.3F * semaru));
            wa(d, g[0], at[0], r, 0.08F, hikari(Hi.BENI, iki));
            wa(d, g[0], at[0], r * (1.8F - 0.8F * Math.max(semaru, 0.25F * t)), 0.06F, hikari(Hi.KIN, 0.4F + 0.6F * semaru));
        });
    }

    private static void otosu(FxContext c) {
        Vec3 at = c.pos;
        float r = c.param(0, 2.7F);
        FxGround g = c.ground(r + 3);
        Hi.sound(c, at, "otosu", 1.4F, 1);
        FxScreen.shake(0.8F, 10, at, 24);
        c.draw(14, (d, t, a) -> {
            float q = CoreCurve.out(t);
            wa(d, g, at, r * (0.4F + 1.0F * q), 0.4F * (1 - t) + 0.04F, hikari(Hi.KIN, 1 - t));
            d.at(at.add(0, 0.05, 0)).wave(FxStyle.tile("smoke", "noise").ramp(c.dustRamp(at)).glow(0).lit(1).uvA(6, 1).uvB(4, 1).erode(0.15F + 0.85F * t).edge(0, 0.3F).soft(0.4F), r * (0.6F + 0.9F * q), 0.9F, 1.6F * q);
            d.warpRing(at.add(0, 0.6, 0), r * 1.8F, t, 0.16F, 1.3F * (1 - t));
        });
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.12, 0)).ring(r * 0.7F, 0.6F).outward().lift(0.03F).speed(0.16F, 0.42F).drag(0.86F).life(14, 30).size(0.5F, 1.1F).alpha(Curve.HOLD_FADE).playSpeed().burst(30);
        c.debris(at.add(0, 0.2, 0), UP, 60, 0.4F, 14, 0.24F);
        Hi.ko(c, Hi.KIN, at.add(0, 0.3, 0), UP, 80, 0.1F, 0.4F).burst(24);
    }

    // ------------------------------------------------------------ 手筒と、遠間

    /** 火を噴く前。向いている方に、細い扇の道 */
    private static void tezutsuMae(FxContext c) {
        Entity e = c.entity();
        int n = Math.round(c.param(0, 16));
        if (e == null) return;
        Hi.sound(c, e.position(), "jiri", 1, 1.1F);
        c.draw(n + 2, (d, t, a) -> {
            Vec3 k = Tsutsuguchi.kuchi(e, d.partial()), f = Vec3.directionFromRotation(0, Mth.rotLerp(d.partial(), e.yRotO, e.getYRot()));
            Hi.jiri(d, k, Hi.KIN, a, 1 - t, 1.3F);
            for (int g = -1; g <= 1; g += 2) d.beam(hikari(Hi.BENI, 0.25F + 0.6F * t).edge(0.35F, 0.45F), k, k.add(f.yRot(0.36F * g * (1.4F - 0.4F * t)).scale(8.2 * CoreCurve.out(t))), 0.05F);
        });
    }

    private static void tezutsu(FxContext c) {
        Entity e = c.entity();
        int n = Math.round(c.param(0, 28));
        if (e == null) return;
        int seed = c.random.nextInt(999);
        Hi.sound(c, e.position(), "tedu", 1.2F, 0.95F);
        c.draw(n + 6, (d, t, a) -> {
            Vec3 k = Tsutsuguchi.kuchi(e, d.partial()), m = Tsutsuguchi.muki(e, d.partial());
            Hi.hashira(d, k, new Vec3(m.x, m.y * 0.5, m.z).normalize(), 8.6F, 1.5F, CoreCurve.clamp(a / 2.5F) * CoreCurve.clamp((n + 6 - a) / 8F), a, seed);
        });
        ko(c, e, n, 8.6F);
        FxScreen.shake(0.35F, n, e.position(), 18);
    }

    /** 柱からこぼれる火の粉と、地を這う煙 */
    private static void ko(FxContext c, Entity e, int n, float len) {
        c.every(1, i -> {
            if (i >= n) return;
            Vec3 k = Tsutsuguchi.kuchi(e, 1), m = Tsutsuguchi.muki(e, 1);
            Hi.ko(c, Hi.KIN, k.add(m.scale(0.3)), m, 14, len * 0.05F, len * 0.13F).burst(7);
            if (i % 3 == 0) Hi.kemuri(c, k.add(m.scale(len * 0.5)), 0.5F, 0.5F, 1.2F).inherit(m.scale(0.05)).burst(2);
        });
    }

    private static void ryuusei(FxContext c) {
        int n = Math.round(c.param(0, 16));
        Vec3 at = c.pos, v = c.dir;
        Hi.sound(c, at, "ryuu", 1.1F, c.rand(0.95F, 1.1F));
        Hi.kemuri(c, at, 0.2F, 0.4F, 0.9F).inherit(v.scale(-0.08)).burst(8);
        Hi.ko(c, Hi.KIN, at, v.scale(-1), 36, 0.1F, 0.4F).burst(24);
        c.draw(6, (d, t, a) -> d.billboard(Hi.ten(Hi.KIN).heat(1.5F).alpha(1 - t), at, 1.6F, 0));
        // 行く先に、小さな輪
        Entity foe = c.targetEntity();
        if (foe == null) return;
        Vec3 to = at.add(v.scale(0.95 * n));
        c.draw(n, (d, t, a) -> d.billboard(FxStyle.ring(0.8F, 0.06F).ramp(Hi.BENI).glow(1).bloom(0.6F).soft(0).alpha(0.3F + 0.6F * t), to, 1.8F - 0.9F * t, a * 6));
    }

    // ------------------------------------------------------------ 得物「宵花火」

    private static void teduTame(FxContext c) {
        Entity e = c.entity();
        int dan = Math.round(c.param(0, 0));
        if (e == null) return;
        FxRamp r = dan == 2 ? Hi.GIN : dan == 1 ? Hi.KIN : Hi.BENI;
        c.draw(9, (d, t, a) -> {
            Vec3 k = Tsutsuguchi.kuchi(e, d.partial());
            d.billboard(FxStyle.ring(0.85F, 0.10F * (1 - t)).ramp(r).glow(1).bloom(0.8F).soft(0).alpha(1 - t), k, (0.25F + 0.8F * CoreCurve.out(t)) * (1 + 0.3F * dan), 0);
            d.billboard(Hi.sen(r).frameAt(t), k, 0.6F + 0.3F * dan, 30);
        });
        int n = dan == 2 ? 120 : dan == 1 ? 16 : 13;
        c.draw(n, (d, t, a) -> {
            if (!(e instanceof LivingEntity l) || !tameteru(l)) return;
            Hi.jiri(d, Tsutsuguchi.kuchi(e, d.partial()), r, a, 0.8F - 0.3F * dan, 0.55F + 0.35F * dan);
        });
        Hi.ko(c, r, Tsutsuguchi.kuchi(e, 1), Tsutsuguchi.muki(e, 1), 50, 0.03F, 0.14F).burst(8 + 7 * dan);
    }

    private static boolean tameteru(LivingEntity l) {
        var a = dev.kiso.ninkai.client.anim.human.HumanAnimator.peek(l);
        return a != null && a.playing("tedutsu_tame_hold");
    }

    private static void tedu(FxContext c) {
        Entity e = c.entity();
        int dan = Mth.clamp(Math.round(c.param(0, 0)), 0, 2), n = Math.round(c.param(1, 24));
        if (e == null) return;
        float len = dev.kiso.ninkai.entity.yasha.tamao.Tedutsu.NAGASA[dan], w = 0.6F + 0.45F * dan;
        int seed = c.random.nextInt(999);
        c.draw(n + 5, (d, t, a) -> {
            // 当たりは視線に沿う。口から、視線の先へ
            Vec3 k = Tsutsuguchi.kuchi(e, d.partial()), aim = e.getEyePosition(d.partial()).add(e.getViewVector(d.partial()).scale(len));
            Hi.hashira(d, k, aim.subtract(k).normalize(), len, w, CoreCurve.clamp(a / 2) * CoreCurve.clamp((n + 5 - a) / 7F), a, seed);
        });
        ko(c, e, n, len);
        if (e == Minecraft.getInstance().player) {
            Asobi.osu(dan, n);
            FxScreen.shake(0.16F + 0.08F * dan, n);
        }
    }

    private static void teduHane(FxContext c) {
        Vec3 at = c.pos;
        float r = c.param(0, 3.4F);
        Hi.sound(c, at, "tedu_hane", 1.3F, 1);
        Hanabi h = Hanabi.tama(at, 130, r, 0.15F, 5).air(0.30F, 0.03F);
        c.draw(22, (d, t, a) -> {
            Hanabi.shin(d, at, Hi.ten(Hi.KIN), Hi.ya(Hi.KIN, 11), 2.4F, a, 3);
            for (int i = 0; i < h.n; i++) h.tail(d, Hi.o(i % 3 == 0 ? Hi.BENI : Hi.KIN).heat(1.4F - 0.6F * t).erode(CoreCurve.clamp((a - 8) / 13F)), i, a, 7, 0.06F, 4);
            d.warpRing(at, r * 1.4F, t, 0.15F, 1.2F * (1 - t));
        });
        c.light(FxAnchor.at(at), 11, 0xFFB860, 3, 12);
        Hi.kemuri(c, at, 0.6F, 0.6F, 1.3F).burst(8);
        FxScreen.shake(0.6F, 9, at, 20);
        if (c.entity() == Minecraft.getInstance().player) Asobi.haneru();
    }
}
