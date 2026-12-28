package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.kenkai.KenWaza;
import dev.kiso.ninkai.entity.yasha.kenkai.Moji;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 硯海の小さな手の絵。返し（墨はね・留守・朱入れ）、遠間（走り書き・墨つぶて）、穂先の墨の帯、足跡と動きの合図 */
final class KenFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 筆を手放しているか（天地書きの間） */
    private static final Map<Entity, Boolean> KARA = new WeakHashMap<>();

    private KenFx() {}

    static void register() {
        FxRegistry.register("yasha/ken/hane", KenFx::hane);
        FxRegistry.register("yasha/ken/rusu", KenFx::rusu);
        FxRegistry.register("yasha/ken/deru", KenFx::deru);
        FxRegistry.register("yasha/ken/shuire", KenFx::shuire);
        FxRegistry.register("yasha/ken/shu_toji", KenFx::shuToji);
        FxRegistry.register("yasha/ken/hashiri", KenFx::hashiri);
        FxRegistry.register("yasha/ken/tsubute", KenFx::tsubute);
        FxRegistry.register("yasha/ken/kaesareta", KenFx::kaesareta);
        FxRegistry.register("yasha/ken/hosaki", KenFx::hosaki);
    }

    static boolean kara(Entity e) {
        return KARA.getOrDefault(e, false);
    }

    static void kara(Entity e, boolean v) {
        KARA.put(e, v);
    }

    static FxContext of(Entity e, Vec3 at, Vec3 dir) {
        return new FxContext(new FxPayload(NkId.of("yasha"), at, dir, at, 1, -1, e.getId(), -1, e.getRandom().nextInt(), new float[0]));
    }

    private static Vec3 hone(Entity e, String bone) {
        FxPose p = new FxPose();
        return FxAnchor.bone(e, bone).resolve(1, p) && !p.view ? p.pos() : e.position();
    }

    // ------------------------------------------------------------ 動きの合図

    /** 動きに付けた合図（{@code ken:…}） */
    static void event(@Nullable Entity e, Vec3 pos, String arg) {
        if (e == null) return;
        Vec3 f = Vec3.directionFromRotation(0, e instanceof net.minecraft.world.entity.LivingEntity l ? l.yBodyRot : e.getYRot());
        switch (arg) {
            case "ashiato_r", "ashiato_l" -> {
                boolean r = arg.endsWith("r");
                if (Kami.standing()) Kami.ashi(hone(e, r ? "foot_r" : "foot_l").add(f.scale(0.08)), -e.getYRot(), r, 260);
            }
            case "hanasu" -> kara(e, true);
            case "toru" -> {
                kara(e, false);
                FxContext c = of(e, e.position(), f);
                Vec3 te = hone(e, "hand_r");
                Sumi.tsubu(c, te, 0.2F, UP, 80, 0.08F, 0.24F, 0.05F, 0.12F).burst(26);
                c.light(5, 0xFFF4E0, 0.9F, 8);
            }
            case "tsukeru", "tateru" -> {
                FxContext c = of(e, e.position(), f);
                Vec3 t = Fudesaki.tip(e, 1);
                Sumi.uchi(c, t, arg.equals("tateru") ? 1.4F : 0.7F);
            }
            case "hane" -> Sumi.tsubu(of(e, e.position(), f), Fudesaki.tip(e, 1), 0.15F, f.add(0, 1.2, 0), 26, 0.14F, 0.40F, 0.05F, 0.13F).burst(18);
            case "ensou" -> ensou(of(e, e.position(), f), e);
            case "shizuku" -> {
                FxContext c = of(e, e.position(), f);
                Vec3 t = Fudesaki.tip(e, 1);
                c.emit("water_droplet").ramp(Ji.KOI).glow(0).lit(0.4F).at(t).dir(new Vec3(0, -1, 0), 2).speed(0.02F, 0.04F).gravity(0.05F).life(16, 20).size(0.16F, 0.20F).pickFrame().dieOnHit().burst(1);
            }
            default -> { }
        }
    }

    /** 回りながら引いた円相。一筆の輪が、腰の高さに残る */
    private static void ensou(FxContext c, Entity e) {
        Vec3 at = e.position().add(0, 0.95, 0);
        float from = c.rand(0, 360);
        c.draw(20, (d, t, a) -> {
            float run = CoreCurve.out(CoreCurve.clamp(a / 5F)), gone = CoreCurve.clamp((a - 7) / 13F);
            d.at(at.add(0, -0.25 * t, 0)).rotY(from).slash(Sumi.obi(Ji.ima(), 0.8F * Ji.teri()).uvA(2.4F, 1).erode(0.03F + 0.97F * gone), 1.75F + 0.3F * t, 2.75F + 0.4F * t, 0, 336 * run);
            d.at(at.add(0, -0.25 * t, 0)).rotY(from + 8).slash(Sumi.obi(Kami.kami() == Kami.SHIRO ? Ji.USU : Ji.ima(), 0).uvA(3, 1).erode(0.30F + 0.7F * gone).alpha(0.45F), 2.6F, 3.15F + 0.3F * t, 0, 320 * run);
        });
    }

    // ------------------------------------------------------------ 穂先の帯

    /** 夜叉の振りの跡。穂が速く走っている間だけ、墨を引く */
    static FxNode fude(KenButai b, FxContext c) {
        BrushTrail obi = Fudesaki.obi(8);
        Vec3[] was = {null};
        float[] at = {0}, on = {0};
        int[] kami = {-1};
        return c.draw(-1, (d, t, a) -> {
            if (kami[0] != Kami.kami()) {
                kami[0] = Kami.kami();
                Fudesaki.some(obi);
            }
            Vec3 tip = kara(b.who) ? null : Fudesaki.spot(b.who, "tip", d.partial()), neck = Fudesaki.spot(b.who, "kubi", d.partial());
            if (tip != null && neck != null) {
                float dt = d.time() - at[0];
                if (was[0] != null && dt > 0.02F) {
                    double v = tip.distanceTo(was[0]) / dt;
                    on[0] = v > 0.42 && v < 4 ? 2 : on[0] - dt;
                    if (on[0] > 0 && b.fude()) obi.add(d.time(), neck.lerp(tip, 0.62), tip.subtract(neck), 0.40F);
                    else obi.lift();
                }
                if (was[0] == null || dt > 0.02F) {
                    was[0] = tip;
                    at[0] = d.time();
                }
            } else was[0] = null;
            obi.draw(d);
        });
    }

    // ------------------------------------------------------------ 返し

    /** 墨はね: 扇に開く墨の波 */
    private static void hane(FxContext c) {
        Vec3 f = c.dir, at = new Vec3(c.pos.x, Kami.top(c.pos), c.pos.z);
        float g = Ji.teri();
        NkSounds.play(c.level, at, "yasha.ken.hane", 1.1F, 1);
        FxStyle ink = Sumi.obi(Ji.ima(), 0.8F * g).uvA(1, 1).edge(0.03F, 0.05F), usu = Sumi.obi(Kami.kami() == Kami.SHIRO ? Ji.USU : Ji.ima(), 0).alpha(0.5F).edge(0.02F, 0.1F);
        int seed = c.random.nextInt(99);
        c.draw(15, (d, t, a) -> {
            float gone = CoreCurve.clamp((a - 4) / 11F);
            for (int i = 0; i < 23; i++) {
                float h = Mth.frac(Mth.sin(seed + i * 12.99F) * 437.5F), q = (i / 22F - 0.5F) * 122, run = CoreCurve.out(CoreCurve.clamp((a - 0.07F * Math.abs(i - 11)) / 5F));
                float len = (1.0F + 1.9F * h * h) * run, r = 0.9F + 2.3F * run * (0.7F + 0.5F * h);
                Vec3 v = f.yRot(-q * Mth.DEG_TO_RAD);
                d.at(at.add(v.scale(r)).add(0, 0.05, 0)).face(v).petal((i % 3 == 1 ? usu : ink).erode(gone), len, 0.55F + 0.35F * h, 58 - 22 * h - 34 * t, -44 - 22 * t, 0.55F, 0, gone);
            }
        });
        Sumi.tsubu(c, at.add(f.scale(1.2)).add(0, 0.4, 0), 0.3F, f.add(0, 0.55, 0), 52, 0.18F, 0.60F, 0.05F, 0.17F).burst(54);
        Sumi.kiri(c, at.add(f.scale(1.6)).add(0, 0.5, 0), 0.6F, 0.6F, 1.3F, 0.5F).inherit(f.scale(0.12)).burst(9);
        for (int i = 0; i < 6; i++) {
            Vec3 v = f.yRot(c.rand(-0.9F, 0.9F)).scale(c.rand(1.6F, 5));
            c.after(4 + i, () -> Sumi.shimi(c, at.add(v), c.rand(0.4F, 0.9F), 110));
        }
        FxScreen.shake(0.35F, 6, at, 14);
    }

    /** 「留守」。居た所に、二字だけが残る */
    private static void rusu(FxContext c) {
        Vec3 at = c.pos, f = c.dir;
        NkSounds.play(c.level, at, "yasha.ken.kieru", 1, 1.1F);
        char[] ji = {'留', '守'};
        for (int i = 0; i < 2; i++) {
            int k = i;
            c.draw(1 + 3 * i, 44, (d, t, a) -> {
                float gone = CoreCurve.clamp((a - 26) / 18F), y = 1.80F - 1.05F * k;
                Vec3 p = at.add(0, y + 0.05F * Mth.sin(a * 0.14F + k), 0);
                Ji.tate(d, p.add(f.scale(-0.04)), f, 0.60F, Ji.sumi(ji[k]).ramp(Ji.USU).alpha(0.4F).erode(Math.max(Ji.kaki(a / 7F), gone)));
                Ji.tate(d, p, f, 0.55F, Ji.ima(ji[k]).erode(Math.max(Ji.kaki(a / 7F), gone)));
            });
        }
        Sumi.kiri(c, at.add(0, 1.0, 0), 0.6F, 0.6F, 1.4F, 0.65F).burst(14);
        Sumi.tsubu(c, at.add(0, 1.0, 0), 0.5F, UP, 90, 0.04F, 0.20F, 0.05F, 0.14F).burst(36);
        Sumi.shimi(c, at, 1.2F, 80);
    }

    /** 背の地に墨が湧き、そこから立つ */
    private static void deru(FxContext c) {
        Vec3 at = c.pos;
        NkSounds.play(c.level, at, "yasha.ken.shizuku", 1.1F, 0.7F);
        c.draw(34, (d, t, a) -> {
            float r = 1.7F * CoreCurve.out(CoreCurve.clamp(a / 5F)), gone = CoreCurve.clamp((a - 18) / 16F);
            Ji.chi(d, at, new Vec3(0, 0, 1), r, Sumi.e("ink_blot").frameAt(0.8F).erode(gone), 0.014F);
            Ji.wa(d, at, r * (0.8F + 0.5F * t), 0.16F, 0, 360, Sumi.obi(Ji.ima(), Ji.teri()).alpha(0.7F * (1 - t)), 0.018F);
        });
        Sumi.uchi(c, at, 1.2F);
        Sumi.kiri(c, at.add(0, 0.9, 0), 0.4F, 0.6F, 1.2F, 0.6F).upward(20).burst(10);
    }

    /** 朱入れ: 足元に、朱の輪が一筆で引かれる */
    private static void shuire(FxContext c) {
        Entity foe = c.targetEntity();
        int tome = Math.round(c.param(0, 15)), toji = Math.round(c.param(1, 32));
        float r = c.param(2, 2.7F);
        Vec3[] at = {c.pos};
        float from = c.rand(0, 360);
        NkSounds.play(c.level, c.pos, "yasha.ken.shu", 0.9F, 0.8F);
        c.draw(toji + 1, (d, t, a) -> {
            if (a < tome && foe != null) at[0] = foe.getPosition(d.partial());
            float run = CoreCurve.clamp((a - 2) / (toji - 3F)), sw = 360 * run * (2 - run) * 0.985F + 5 * run, iki = 0.8F + 0.2F * Mth.sin(a * 0.9F);
            Ji.wa(d, at[0], r, 0.40F, from, sw, Sumi.obi(Ji.SHU, 0.75F).uvA(4, 1).erode(0.02F), 0.024F);
            Ji.wa(d, at[0], r - 0.02F, 0.14F, from, sw, Sumi.obi(Ji.SHU, 1).uvA(5, 1).heat(1.6F).erode(0.05F).alpha(iki), 0.030F);
            Ji.men(d, at[0], r, FxStyle.tile("noise").ramp(Ji.SHU).glow(0.3F).alpha(0.05F + 0.16F * run * run).uvA(3, 2).soft(0), 0.012F);
            // 見えない筆の先
            float h = (from + sw) * Mth.DEG_TO_RAD;
            Vec3 p = at[0].add(Mth.sin(h) * r, 0.16, Mth.cos(h) * r);
            d.billboard(FxStyle.flare().ramp(Ji.SHU).glow(1).bloom(1).soft(0), p, 0.42F, a * 19);
        });
        c.every(1, n -> {
            if (n >= toji - 1) return;
            float run = CoreCurve.clamp((n - 2) / (toji - 3F)), h = (from + 360 * run * (2 - run)) * Mth.DEG_TO_RAD;
            c.emit("water_droplet").ramp(Ji.SHU).glow(0.7F).bloom(0.4F).at(at[0].add(Mth.sin(h) * r, 0.12, Mth.cos(h) * r)).upward(50).speed(0.04F, 0.13F).gravity(0.02F).life(8, 16).size(0.04F, 0.09F).pickFrame().streak(0.7F).dieOnHit().burst(2);
        });
    }

    /** 輪が閉じ、中が朱で消される。校正の、太い二本線 */
    private static void shuToji(FxContext c) {
        float r = c.param(0, 2.7F);
        Vec3 at = c.pos, g = new Vec3(at.x, Kami.top(at) + 0.03, at.z), f = Vec3.directionFromRotation(0, c.rand(0, 360)), s = new Vec3(-f.z, 0, f.x);
        NkSounds.play(c.level, at, "yasha.ken.shu", 1.2F, 1.2F);
        for (int i = 0; i < 2; i++) {
            Vec3 o = s.scale(i == 0 ? -0.55 : 0.55), a0 = f.scale(-r * 1.15).add(o), b0 = f.scale(r * 1.15).add(o);
            Fude.Kata k = i == 0 ? Fude.suji(a0, b0, 0, UP, 0, 0.18F, 0.2F, 0.34F, 0.8F, 0.28F, 1, 0.03F) : Fude.suji(b0, a0, 0, UP, 0, 0.18F, 0.2F, 0.34F, 0.8F, 0.28F, 1, 0.03F);
            c.draw(i, 34, (d, t, a) -> Fude.hiku(d, g, k, 11, true, CoreCurve.clamp(a / 3F), CoreCurve.clamp((a - 14) / 20F), Ji.SHU, 0.8F, 14));
        }
        c.draw(30, (d, t, a) -> {
            float gone = CoreCurve.clamp((a - 10) / 20F), k = CoreCurve.out(CoreCurve.clamp(a / 9F));
            Ji.wa(d, at, r, 0.46F, 0, 360, Sumi.obi(Ji.SHU, 1).uvA(5, 1).erode(gone), 0.026F);
            Ji.wa(d, at, r * (1 + 0.5F * k), 0.35F, 0, 360, Sumi.obi(Ji.SHU, 1).uvA(6, 1).erode(0.2F + 0.8F * k).alpha(1 - k), 0.030F);
            d.at(g).cylinder(FxStyle.tile("fude", "noise").ramp(Ji.SHU).glow(1).bloom(0.8F).uvA(8, 1).uvB(5, 1).scrollA(0, 0.10F).edge(0, 0.45F).erode(0.15F + 0.85F * CoreCurve.clamp(a / 13F)).soft(0), r, r * 0.94F, 3.4F * k);
        });
        c.emit("water_droplet").ramp(Ji.SHU).glow(0.8F).bloom(0.5F).at(g.add(0, 0.1, 0)).ring(r * 0.8F, 0.5F).upward(28).speed(0.12F, 0.40F).gravity(0.035F).drag(0.95F).life(12, 26).size(0.06F, 0.15F).pickFrame().streak(0.8F).dieOnHit().burst(46);
        c.light(r + 5, 0xFF5A3A, 1.6F, 10);
        FxScreen.shake(0.5F, 7, at, 18);
    }

    // ------------------------------------------------------------ 遠間

    /** 走り書き: 地を這う草書の一筋。うねりは {@link KenWaza#uneri} と同じ */
    private static void hashiri(FxContext c) {
        int n = Math.round(c.param(0, 0)) >= 2 ? 3 : Math.round(c.param(0, 0)) == 1 ? 2 : 1;
        float saki = (float) KenWaza.HASHI_SAKI, haya = (float) KenWaza.HASHI_HAYASA;
        NkSounds.play(c.level, c.pos, "yasha.ken.hashiru", 1.2F, 1);
        float teri = Ji.teri();
        FxRamp ink = Ji.ima();
        for (int i = 0; i < n; i++) {
            Vec3 v = KenWaza.suji(c.dir, i, n), r = new Vec3(-v.z, 0, v.x), o = c.pos;
            Fude.Kata k = (t, q) -> {
                double al = t * saki, u = KenWaza.uneri(al), x = v.x * al + r.x * u, z = v.z * al + r.z * u;
                q[0] = (float) x;
                q[1] = (float) (Kami.top(o.add(x, 0, z)) - o.y) + 0.05F;
                q[2] = (float) z;
                q[3] = 0;
                q[4] = 1;
                q[5] = 0;
                // 折り返しで太り、流しで細る
                q[6] = 0.20F + 0.24F * (float) Math.abs(Math.sin(al * Math.PI * 2 / KenWaza.HASHI_NAMI)) * (1 - 0.35F * t);
            };
            int seed = 3 + 11 * i, run = Math.round(saki / haya);
            c.draw(run + 40, (d, t, a) -> {
                float p = CoreCurve.clamp(a / run), gone = CoreCurve.clamp((a - run - 12) / 28F);
                Fude.hiku(d, o, k, seed, true, p, gone, ink, teri, 72);
                if (p >= 1) return;
                // 先頭は、立ち上がる墨の波
                Vec3 h = Fude.at(o, k, p), w = Fude.at(o, k, Math.min(1, p + 0.02F)).subtract(h).multiply(1, 0, 1);
                w = w.lengthSqr() < 1.0E-6 ? v : w.normalize();
                FxStyle s = Sumi.obi(ink, 0.8F * teri).uvA(1, 1).edge(0.03F, 0.05F);
                for (int j = 0; j < 7; j++) {
                    float q = j - 3, hh = 0.5F + 0.5F * Mth.sin(a * 1.7F + j * 2.3F);
                    d.at(h.add(w.z * -0.18 * q, 0, w.x * 0.18 * q)).face(w.yRot(-0.28F * q)).petal(s, 0.75F + 0.55F * hh - 0.08F * q * q, 0.30F, 66 - 12 * hh, -70, 0.4F, 0, 0);
                }
            });
            c.every(1, m -> {
                if (m >= run) return;
                Vec3 h = Fude.at(o, k, m / (float) run);
                Sumi.tsubu(c, h.add(0, 0.25, 0), 0.25F, v.add(0, 0.9, 0), 40, 0.08F, 0.26F, 0.05F, 0.12F).burst(3);
            });
        }
    }

    /** 墨つぶて: 狙った所に薄い輪、飛んでくる墨の珠、墨だまり */
    private static void tsubute(FxContext c) {
        int tobu = Math.round(c.param(0, 13)), nokoru = Math.round(c.param(2, 90));
        float r = c.param(1, 1.7F), teri = Ji.teri();
        Vec3 a0 = c.pos, b0 = c.target;
        FxRamp ink = Ji.ima();
        NkSounds.play(c.level, a0, "yasha.ken.nageru", 1, 1);
        c.draw(tobu, (d, t, a) -> {
            Vec3 p = a0.lerp(b0, t).add(0, 1.6 * 4 * t * (1 - t) * 0.5, 0);
            Ji.wa(d, b0, r, 0.12F, a * 8, 360, Sumi.obi(ink, teri).uvA(6, 1).alpha(0.7F), 0.02F);
            Ji.wa(d, b0, r * (1.7F - 0.7F * t), 0.20F, -a * 6, 340, Sumi.obi(ink, teri).uvA(4, 1).alpha(0.8F * t), 0.02F);
            Vec3 v = b0.subtract(a0).add(0, 1.6 * 4 * (1 - 2 * t) * 0.5, 0);
            // 尾を引く、いびつな珠
            for (int i = 0; i < 6; i++) {
                double u = Math.max(0, t - 0.035 * i);
                Vec3 q = a0.lerp(b0, u).add(0, 1.6 * 4 * u * (1 - u) * 0.5, 0);
                float s = 0.34F * (1 - 0.14F * i);
                d.at(q).face(v).rotZ(a * 30 + 50 * i).scale(1, 1 + 0.15F * Mth.sin(a * 2 + i), 1.35F).sphere(FxStyle.tile("fude", "noise").ramp(ink).heat(0.55F).glow(0.6F * teri).bloom(0.5F * teri).lit(0.4F * (1 - teri)).fresnel(0.18F, 3F).uvA(2, 1).edge(0, 0).soft(0), s);
            }
        });
        c.every(1, n -> {
            if (n >= tobu) return;
            double u = n / (double) tobu;
            Sumi.tsubu(c, a0.lerp(b0, u).add(0, 1.6 * 4 * u * (1 - u) * 0.5, 0), 0.15F, a0.subtract(b0), 30, 0.03F, 0.10F, 0.04F, 0.09F).burst(2);
        });
        c.after(tobu, () -> {
            NkSounds.play(c.level, b0, "yasha.ken.shizuku", 1.1F, 0.8F);
            Sumi.uchi(c, b0, 1.5F);
            FxScreen.shake(0.25F, 5, b0, 12);
            float yaw = c.rand(0, 360);
            Vec3 up = Vec3.directionFromRotation(0, yaw);
            c.draw(nokoru, (d, t, a) -> {
                float in = CoreCurve.out(CoreCurve.clamp(a / 5F)), gone = CoreCurve.clamp((a - nokoru + 18) / 18F);
                Ji.chi(d, b0, up, r * 1.12F * in, Sumi.e("ink_blot").frameAt(0.85F).erode(gone), 0.016F);
                Ji.wa(d, b0, r * in, 0.10F, a, 360, Sumi.obi(ink, teri).uvA(6, 1).alpha(0.5F * (1 - gone)), 0.020F);
            });
        });
    }

    /** 弾き返された墨の珠。本人の顔へ */
    private static void kaesareta(FxContext c) {
        Entity e = c.targetEntity();
        if (e == null) return;
        Vec3 a0 = c.pos;
        float teri = Ji.teri();
        c.draw(7, (d, t, a) -> {
            Vec3 b0 = e.getPosition(d.partial()).add(0, e.getBbHeight() * 0.86, 0);
            for (int i = 0; i < 5; i++) {
                double u = Math.max(0, t - 0.06 * i);
                d.at(a0.lerp(b0, u)).face(b0.subtract(a0)).scale(1, 1, 1.6F).sphere(FxStyle.tile("fude", "noise").ramp(Ji.ima()).heat(0.55F).glow(0.6F * teri).lit(0.4F).fresnel(0.18F, 3F).uvA(2, 1).edge(0, 0).soft(0), 0.28F * (1 - 0.15F * i));
            }
        });
        c.after(7, () -> {
            Vec3 b0 = e.position().add(0, e.getBbHeight() * 0.86, 0);
            NkSounds.play(c.level, b0, "yasha.ken.hane", 1, 1.3F);
            Sumi.tsubu(c, b0, 0.15F, b0.subtract(a0).add(0, 0.5, 0), 70, 0.08F, 0.30F, 0.05F, 0.14F).burst(40);
            Sumi.kiri(c, b0, 0.3F, 0.5F, 1.0F, 0.6F).burst(7);
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            c.draw(12, (d, t, a) -> d.billboard(Sumi.e("ink_splash_2").frameAt(0.6F).erode(t * t), b0.add(cam.subtract(b0).normalize().scale(0.35)), 0.55F + 0.35F * CoreCurve.out(t), 40));
        });
    }

    // ------------------------------------------------------------ 持った者の筆

    /** 溜めている穂先に、次に書ける字が浮かぶ */
    private static void hosaki(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Moji m = Moji.at(Math.round(c.param(0, 0)));
        int n = Math.round(c.param(1, 20));
        c.draw(n + 4, (d, t, a) -> {
            Vec3 p = Fudesaki.tip(e, d.partial()).add(0, 0.45, 0), cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float in = CoreCurve.back(CoreCurve.clamp(a / 5F)), gone = CoreCurve.clamp((a - n + 2) / 6F);
            Ji.tate(d, p, cam.subtract(p), 0.30F * in, Ji.sumi(m.ji).erode(Math.max(Ji.kaki(a / 6F), gone)));
            Ji.tate(d, p, cam.subtract(p), 0.32F * in, Ji.hikaru(m.ji, Ji.iro(m)).alpha(0.8F).erode(Math.max(Ji.kaki(a / 6F), gone)));
        });
        c.emit(FxStyle.spark().ramp(Ji.iro(m))).glow(1).bloom(0.6F).at(Fudesaki.tip(e, 1)).sphere(0.15F).outward().speed(0.02F, 0.07F).drag(0.9F).life(8, 16).size(0.012F, 0.03F).burst(8);
    }
}
