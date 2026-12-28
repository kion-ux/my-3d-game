package dev.kiso.ninkai.client.yasha.shino;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Ame;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Mizukagami;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.shino.ShinoWaza;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 篠突のA級の技と、返し・遠間の絵。時刻は {@link ShinoWaza} と分け合う */
final class ShinoOugi {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final FxStyle MIZUHADA = FxStyle.tile("flow", "water").ramp(ShinoButai.MIZU).glow(0.10F).bloom(0.12F).uvA(1.6F, 1.2F).uvB(1.4F, 1.6F).scrollA(0.05F, 0.02F).scrollB(0.03F, 0.05F).edge(0.06F, 0).edgeSoft(0.12F).soft(0);
    private static final FxStyle FUDE = FxStyle.tile("fude", "flow").ramp(ShinoButai.MIZU).glow(0.22F).bloom(0.2F).uvA(1.4F, 1).uvB(2.2F, 1).edge(0.12F, 0.20F).edgeSoft(0.10F).soft(0);
    private static final Map<Integer, FxNode> TORI = new HashMap<>();
    /** 写し絵を採っている間は、本人も消えない */
    private static boolean bare;

    private ShinoOugi() {}

    static void register() {
        FxRegistry.register("yasha/shino/noki", ShinoOugi::noki);
        FxRegistry.register("yasha/shino/hashiri", ShinoOugi::hashiri);
        FxRegistry.register("yasha/shino/tsubame", ShinoOugi::tsubame);
        FxRegistry.register("yasha/shino/tsubame_chiru", c -> {
            FxNode n = TORI.remove(Math.round(c.param(0, 0)));
            if (n != null) n.kill();
            chiru(c, c.pos, 1);
        });
        FxRegistry.register("yasha/shino/yae", ShinoOugi::yae);
        FxRegistry.register("yasha/shino/yae_yabure", c -> {
            NkSounds.play(c.level, c.pos, "yasha.shino.modoru", 1.1F, 1.1F);
            Ame.flash(1);
            FxScreen.shake(0.3F, 6, c.pos, 14);
            chiru(c, c.pos.add(0, 1, 0), 1.6F);
        });
        FxRegistry.register("yasha/shino/oto_ayumi", ShinoOugi::ayumi);
        FxRegistry.register("yasha/shino/oto", ShinoOugi::oto);
        YashaOugi.register("shinotsuki.tsubame", ShinoOugi::tsubameCuts);
        YashaOugi.register("shinotsuki.yae", ShinoOugi::yaeCuts);
        YashaOugi.register("shinotsuki.yae.ato", (b, l, n) -> ato(b, l, n, 2.3, 1.25));
        YashaOugi.register("shinotsuki.oto", ShinoOugi::otoCuts);
        YashaOugi.register("shinotsuki.oto.ato", (b, l, n) -> ato(b, l, n, 2.0, 1.45));
    }

    // ------------------------------------------------------------ 芸の変わり目

    static void move(ShinoButai b, int m, int late, float normal) {
        FxContext c = b.fx(b.who.position(), UP);
        switch (m) {
            case ShinoWaza.TSUBAME -> {
                boolean big = b.who.moveArg() >= 1;
                if (big && late < 6) {
                    Ame.rate(0, 6);
                    c.after(ShinoWaza.TSUBAME_CUT - 2, () -> Ame.rate(normal, 8));
                    c.after(12, () -> NkSounds.play(c.level, c.pos, "yasha.shino.tsubame", 1.1F, 0.85F));
                    c.after(20, () -> NkSounds.play(c.level, c.pos, "yasha.shino.tsubame", 1.0F, 1.1F));
                }
                mure(b, c, big ? 9 : 3, big ? ShinoWaza.TSUBAME_CUT : 12, big ? ShinoWaza.TSUBAME_AIDA : 7, m);
            }
            case ShinoWaza.YAE -> {
                Ame.rate(normal * 0.45F, 20);
                c.after(Math.max(1, ShinoWaza.YAE_HA + 2 - late), () -> {
                    if (b.now() == m) Ame.rate(normal * 1.6F, 3);
                });
            }
            case ShinoWaza.OTO -> {
                c.after(Math.max(1, ShinoWaza.OTO_KIE - 4 - late), () -> {
                    if (b.now() != m) return;
                    Ame.rate(0, 3);
                    Ame.flash(0.5F);
                    b.sound("yasha.shino.tomaru", 0.9F, 1);
                });
            }
            case ShinoWaza.OTOSHI, ShinoWaza.SODESURI, ShinoWaza.SENARI -> {
                if (late > 4) return;
                Mizukagami.ripple(b.who.position(), 0.4F);
                int n = m == ShinoWaza.OTOSHI ? 17 : 12;
                for (int t = 2; t < n; t += 3) c.after(t, () -> {
                    if (b.now() == m && b.alive()) c.ghost(b.who, FxContext.ghostStyle(ShinoButai.MIZU, 0.12F).alpha(0.55F), 8);
                });
                b.sound("taijutsu.whoosh_heavy", 0.7F, 1.1F);
            }
            default -> { }
        }
    }

    /** 雨に溶けて見えない間 0..1 */
    static float hidden(Yasha y, float partial) {
        if (bare || Mizukagami.mirroring()) return 0;
        float t = y.moveAge() + partial;
        // 八重時雨の間は、本物も写し絵の一枚として描く。水に映るのは本物だけ
        if (y.move() == ShinoWaza.YAE) return t > ShinoWaza.YAE_CHIRU && t < ShinoWaza.YAE_HA + 1 ? 1 : 0;
        if (y.move() == ShinoWaza.OTO) return t > ShinoWaza.OTO_KIE - 0.5F && t < ShinoWaza.OTO_KIE + 3.5F ? 1 : 0;
        return y.move() == ShinoWaza.KUMOI ? ShinoDaigi.mist(t) : 0;
    }

    private static void splash(FxContext c, Vec3 at, float k) {
        ShinoButai.fumi(c, at, k);
        Mizukagami.ripple(at, 0.35F * k);
    }

    // ------------------------------------------------------------ 返し

    /** 軒落ち: 逆さまに落ちてきた一太刀が、水を縦に割る */
    private static void noki(FxContext c) {
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize();
        FxGround g = c.ground(5);
        splash(c, at.add(f.scale(1.2)), 1.7F);
        NkSounds.play(c.level, at, "yasha.shino.fumi", 1.2F, 0.85F);
        FxScreen.shake(0.30F, 5, at, 12);
        // 太刀筋の先へ、水が二枚に裂けて立つ
        c.draw(18, (d, t, a) -> {
            float run = CoreCurve.out(a / 6F), gone = CoreCurve.clamp((a - 4) / 14F);
            for (int s = -1; s <= 1; s += 2) {
                int k = s;
                d.at(at).face(f).cloth(MIZUHADA.alpha(0.96F), 12, 6, (u, v, q) -> {
                    float z = 0.7F + 3.4F * u * run, h = 1.7F * v * run * (float) Math.sin(Math.PI * Math.min(1, 0.15 + u * 0.85)) * (1 - 0.3F * gone);
                    q.set(k * (0.05F + (0.5F + 0.6F * gone) * v * v), h, z);
                    q.erode = Mth.clamp(gone * 1.6F - v * 0.5F + 0.10F * Mth.sin(u * 17), 0, 1);
                    q.heat = 0.35F + 0.65F * v;
                });
            }
            d.groundRing(ShinoButai.NAMI.erode(0.1F + 0.9F * t).alpha(1), at.add(f), 3.2F * CoreCurve.out(t), 3.2F * CoreCurve.out(t) + 0.5F, 0.2F * (1 - t), g);
        });
    }

    // ------------------------------------------------------------ 水走り

    /** 背びれのような一枚の水が、両脇へ波を開きながら走る */
    private static void hashiri(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), o = c.pos;
        float v = c.param(0, 0.95F), far = c.param(1, 24);
        int run = (int) (far / v);
        FxGround g = FxGround.around(c.level, o.add(f.scale(far / 2)), far / 2 + 4);
        FxPath seam = new FxPath();
        c.draw(run + 9, (d, t, a) -> {
            float z0 = Math.min(a, run) * v, gone = CoreCurve.smooth((a - run) / 9F), up = CoreCurve.out(a / 5F) * (1 - gone);
            Vec3 p = o.add(f.scale(z0));
            Vec3 at = new Vec3(p.x, g.height(p.x, p.z), p.z);
            d.at(at).face(f).cloth(MIZUHADA.alpha(0.97F), 14, 9, (u, w, q) -> {
                float rise = (float) Math.pow(u, 1.25) * (0.86F + 0.14F * Mth.sin(a * 0.9F + u * 8)), lean = w * w;
                q.set(0.13F * Mth.sin(u * 7 - a * 1.1F) * (1 - w) + 0.10F * lean, 2.35F * up * w * rise, (u - 1) * 3.6F + 0.75F * lean * u);
                q.erode = Mth.clamp((1 - u) * 0.7F - 0.45F + 0.35F * w * (1 - u) + gone, 0, 1);
                q.heat = 0.42F + 0.60F * w + (u > 0.86F ? 0.35F : 0);
            });
            for (int s = -1; s <= 1; s += 2) {
                int k = s;
                d.at(at).face(f).cloth(MIZUHADA.alpha(0.95F), 10, 5, (u, w, q) -> {
                    float side = 0.10F + 1.05F * (float) Math.pow(u, 0.75);
                    q.set(k * (side + 0.30F * w * w), 0.95F * up * w * (1 - u) * (0.9F + 0.1F * Mth.sin(a + u * 9)) + 0.02F, 0.45F - 3.3F * u);
                    q.erode = Mth.clamp(u * 0.9F - 0.25F + 0.2F * w, 0, 1);
                    q.heat = 0.28F + 0.75F * w;
                });
            }
            // 通った跡が、一本の白い筋になって残る
            seam.clear();
            for (int i = 0; i <= 12; i++) {
                Vec3 q = o.add(f.scale(Math.max(0, z0 - 9 + 9 * i / 12F)));
                seam.add(q.x, g.height(q.x, q.z) + 0.05, q.z, 0.10F * i / 12F, 1);
            }
            d.ribbon(ShinoButai.SEN.alpha(0.8F * (1 - gone)), seam);
        });
        c.every(run, i -> {
            Vec3 p = o.add(f.scale(i * v)), at = new Vec3(p.x, g.height(p.x, p.z) + 0.1, p.z);
            c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.3F).bloom(0.15F).at(at).box(0.6F, 0.1F, 0.6F).upward(50).inherit(f.scale(0.25)).speed(0.06F, 0.24F).gravity(0.03F).drag(0.95F).life(8, 18).size(0.02F, 0.05F).streak(1.5F).burst(7);
            if (i % 5 == 0) Mizukagami.ripple(at, 0.35F);
        });
    }

    // ------------------------------------------------------------ 雨燕

    private static FxStyle hane(FxModel bird) {
        return bird.skin(ShinoButai.MIZU).flow("water", 0.45F).uvB(1.3F, 1.3F).scrollB(0.02F, -0.05F).glow(0.10F).bloom(0.18F);
    }

    private static final FxStyle OBI = FxStyle.tile("flow", "water").ramp(ShinoButai.MIZU).glow(0.30F).bloom(0.2F).uvA(1.5F, 1).uvB(2, 1).scrollA(-0.06F, 0).edge(0.05F, 0.3F).soft(0);

    /** 雨粒の集まった燕が、弧を描いて一度だけ過ぎる */
    private static void tsubame(FxContext c) {
        int id = Math.round(c.param(0, 0));
        boolean boss = c.param(1, 0) >= 1;
        Vec3 from = c.pos, at = c.target;
        float size = boss ? 1.75F : 0.66F, side = c.random.nextBoolean() ? 1 : -1;
        FxModel bird = new FxModel("jutsu/tsubame");
        bird.play("flap", boss ? 0.9F : 1.5F);
        FxStyle skin = hane(bird);
        FxPath p = new FxPath();
        int kuru = ShinoWaza.TSUBAME_KURU, saru = ShinoWaza.TSUBAME_SARU;
        TORI.put(id, c.draw(saru, (d, t, a) -> {
            float u = a / kuru, in = CoreCurve.back(a / 5F), gone = CoreCurve.clamp((a - saru + 7) / 7F), s = size * in;
            Vec3 q = ShinoWaza.path(from, at, u), n = ShinoWaza.path(from, at, u + 0.02F).subtract(q).normalize();
            float bank = side * 38 * Mth.cos(u * 2.4F);
            Vec3 r = new Vec3(-n.z, 0, n.x).normalize();
            for (int k = -1; k <= 1; k += 2) {
                p.clear();
                for (int i = 14; i >= 0; i--) {
                    float w = i / 14F, back = u - w * (boss ? 0.55F : 0.42F);
                    if (back < 0) continue;
                    p.add(ShinoWaza.path(from, at, back).add(r.scale(k * 0.9 * s * (1 - 0.7 * w))).add(0, k * bank * 0.006 * s * (1 - w), 0), 0.10F * s * (1 - w));
                }
                if (p.size() > 2) d.ribbon(OBI.alpha(0.9F).erode(gone), p);
            }
            bird.draw(d.at(q).face(n).rotZ(bank), 0.92F * s, skin.erode(gone * 0.95F));
        }));
        c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.4F).bloom(0.2F).at(from).sphere(0.9F * size).inward().speed(0.05F, 0.14F).life(5, 9).size(0.02F, 0.04F).streak(1.6F).burst(boss ? 40 : 16);
        c.after(saru, () -> {
            if (TORI.remove(id) != null) chiru(c, ShinoWaza.path(from, at, (float) saru / kuru), 0.8F);
        });
    }

    /** 水に戻って散る */
    private static void chiru(FxContext c, Vec3 at, float k) {
        c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.35F).bloom(0.25F).at(at).sphere(0.35F * k).speed(0.06F * k, 0.26F * k).lift(0.05F).gravity(0.026F).drag(0.93F).life(10, 22).size(0.022F, 0.055F).streak(1.3F).dieOnHit().burst((int) (40 * k));
        c.emit("smoke_poof_small").ramp(ShinoButai.MIZU).glow(0.10F).bloom(0.05F).at(at).sphere(0.25F * k).speed(0.02F, 0.08F).drag(0.88F).life(7, 13).size(0.22F * k, 0.42F * k).alpha(0.55F, Curve.HOLD_FADE).rotation(0, 360).burst(5);
        NkSounds.play(c.level, at, "yasha.shino.fumi", 0.7F, 1.4F);
    }

    /** 笠の上に集まり、出番を待って輪を描く群れ。一羽放つたびに減る */
    private static void mure(ShinoButai b, FxContext c, int n, int first, int gap, int m) {
        FxModel[] birds = {new FxModel("jutsu/tsubame"), new FxModel("jutsu/tsubame"), new FxModel("jutsu/tsubame")};
        FxStyle[] skins = new FxStyle[3];
        for (int i = 0; i < 3; i++) {
            birds[i].play("flap", 1.1F + 0.25F * i);
            skins[i] = hane(birds[i]);
        }
        int born = n > 3 ? 14 : 2, last = first + (n - 1) * gap;
        if (n > 3) c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.35F).bloom(0.2F).at(b.who.position().add(0, 1.6, 0)).sphere(5, 0.4F).speed(0, 0.02F).attract(() -> b.feet().add(0, 3.1, 0), 0.030F, 0.5F).drag(0.96F).life(14, 26).size(0.03F, 0.06F).streak(1.8F).rate(16, 16);
        FxPath p = new FxPath();
        c.draw(last + 4, (d, t, a) -> {
            if (b.now() != m) return;
            Vec3 o = b.feet();
            for (int i = 0; i < n; i++) {
                float in = CoreCurve.back((a - born - i * 0.9F) / 8F), out = CoreCurve.clamp((a - first - i * gap + 5) / 5F);
                if (in <= 0 || out >= 1) continue;
                float size = (i == n - 1 && n > 3 ? 0.95F : 0.46F) * in * (1 - out);
                Vec3 q = mureAt(o, i, a, n), w = mureAt(o, i, a + 0.6F, n).subtract(q).normalize();
                p.clear();
                for (int k = 9; k >= 0; k--) p.add(mureAt(o, i, a - k * 0.8F, n), 0.06F * size * (1 - k / 9F) + 0.002F);
                d.ribbon(OBI.alpha(0.8F), p);
                birds[i % 3].draw(d.at(q).face(w).rotZ(i % 2 == 0 ? 42 : -42), 0.92F * size, skins[i % 3]);
            }
        });
    }

    private static Vec3 mureAt(Vec3 o, int i, float a, int n) {
        int way = i % 2 == 0 ? 1 : -1;
        float r = n > 3 ? 1.5F + 0.35F * (i % 4) + 0.25F * Mth.sin(a * 0.07F + i) : 1.1F, p = way * a * (0.19F - 0.018F * (i % 4)) + i * 2.4F;
        return o.add(Mth.cos(p) * r, 2.75 + 0.34 * (i % 5) + 0.22 * Mth.sin(a * 0.16F + i * 1.7F), Mth.sin(p) * r);
    }

    private static void tsubameCuts(Butai b, CutList l, int n) {
        LocalPlayer p = Minecraft.getInstance().player;
        // 帯の目元が開く間は、袖の下から。粒が笠へ吸われていく
        l.cut(17).from(() -> b.at(-1.5, 0.55, 2.3)).to(() -> b.at(-1.1, 0.75, 2.6)).look(() -> b.at(0.1, 1.75, 0)).lookTo(() -> b.at(0, 2.2, 0)).fov(0.02F, 0.08F).roll(-5, -2).free();
        // 粒が羽になり、輪を描いて昇る
        l.cut(16).from(() -> b.at(2.9, 3.5, 2.6)).to(() -> b.at(2.2, 3.9, 3.1)).look(() -> b.at(0, 2.9, 0)).lookTo(() -> b.at(0, 3.2, 0)).fov(-0.04F, 0.06F).roll(4, 0).wipe(Sakuga.Wipe.KIRI, 6, 0xCDE8F2).free();
        // 群れの背から、挑む者を見下ろす
        l.cut(n - 33).from(() -> b.at(0.9, 4.6, -3.0)).to(() -> b.at(0.5, 4.1, -2.1)).look(() -> p.getPosition(1).add(0, 1, 0)).fov(0.02F, -0.10F).roll(-3, 0).ease(CutList::in).free();
        l.gaze(2, 10, () -> b.at(0, 2.4, 0), 0.8F).gaze(n - 8, 8, null, 0).out(7);
    }

    // ------------------------------------------------------------ 八重時雨

    /** 八人が水から立つ。本物は index だけが波紋を引く */
    private static void yae(FxContext c) {
        if (!(c.entity() instanceof Yasha y)) return;
        Vec3 center = c.pos;
        float turn = c.param(0, 0);
        int real = Math.round(c.param(1, 0)), ha = Math.round(c.param(2, 114));
        FxGround g = c.ground(9);
        NkSounds.play(c.level, center, "yasha.shino.amaashi", 1.2F, 0.9F);
        FxStyle skin = FxContext.ghostStyle(ShinoButai.MIZU, 0.05F).flow("water", 0.25F).scrollB(0, -0.02F);
        for (int i = 0; i < 8; i++) {
            Vec3 at = ShinoWaza.ring(center, turn, i);
            c.after(1 + i / 3, () -> ShinoButai.fumi(c, new Vec3(at.x, g.height(at.x, at.z), at.z), 1.1F));
        }
        // 本物の足元だけ、雨の輪とは違う、ゆっくり大きい波紋が続く
        c.every(ha - 4, i -> {
            if (i < 14 || (i - 14) % 15 != 0 || y.move() != ShinoWaza.YAE) return;
            Vec3 at = y.position();
            Mizukagami.ripple(at, 0.20F);
            c.draw(20, (d, t, a) -> {
                for (int k = 0; k < 2; k++) {
                    float w = CoreCurve.clamp(t * 1.25F - 0.25F * k), q = 0.3F + 1.3F * CoreCurve.out(w);
                    if (w > 0) d.groundRing(ShinoButai.WA.erode(0.15F + 0.85F * w * w).alpha(0.75F - 0.25F * k), at, q, q + 0.16F, 0.02F, g);
                }
            });
        });
        Vec3 home = ShinoWaza.ring(center, turn, real);
        c.draw(ha + 12, (d, t, a) -> {
            if (y.isRemoved() || y.move() != ShinoWaza.YAE) return;
            float pt = d.partial(), up = CoreCurve.out(a / 11F), gone = CoreCurve.clamp((a - ha - 1) / 10F);
            bare = true;
            FxCapture shot;
            try {
                shot = FxCapture.entity(y, pt);
            } finally {
                bare = false;
            }
            if (shot.isEmpty()) return;
            // 本物が動いた分だけ、七つの影も中心へ動く
            Vec3 now = a < 5 ? home : y.getPosition(pt), off = now.subtract(center);
            for (int i = 0; i < 8; i++) {
                if (i == real && a > ha + 1) continue;
                float turned = (i - real) * 45;
                Vec3 q = center.add(off.yRot(turned * Mth.DEG_TO_RAD));
                skin.paper(shot.texture);
                float sink = 2.2F * (1 - up);
                d.at(q.x, now.y - sink, q.z).rotY(turned).captured(skin.alpha(1).erode(i == real ? 0 : gone), shot);
            }
        });
        c.after(ha + 1, () -> {
            for (int i = 0; i < 8; i++) if (i != real) {
                Vec3 at = center.add(y.position().subtract(center).yRot((i - real) * 45 * Mth.DEG_TO_RAD));
                chiruSoft(c, at.add(0, 1, 0));
            }
            // 八筋が一点で交わる
            suji8(c, center, turn, real);
            Ame.flash(1);
            FxScreen.shake(0.35F, 6, center, 16);
            Mizukagami.ripple(center, 1.1F);
        });
    }

    private static void chiruSoft(FxContext c, Vec3 at) {
        c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.3F).bloom(0.2F).at(at).box(0.3F, 0.8F, 0.3F).speed(0.02F, 0.10F).gravity(0.03F).drag(0.95F).life(10, 20).size(0.02F, 0.05F).streak(1.4F).dieOnHit().burst(26);
    }

    private static void suji8(FxContext c, Vec3 center, float turn, int real) {
        FxPath p = new FxPath();
        c.draw(20, (d, t, a) -> {
            float run = CoreCurve.clamp((a + 1) / 2.5F), gone = CoreCurve.smooth((a - 6) / 14F);
            for (int i = 0; i < 8; i++) {
                Vec3 f = ShinoWaza.ring(center, turn, i).subtract(center).normalize();
                p.clear();
                for (int k = 0; k <= 8; k++) {
                    double z = 7.4 - 14.8 * k / 8 * run;
                    p.add(center.add(f.scale(z)).add(0, 1.15 + 0.10 * Math.sin(i * 2.1), 0), (i == real ? 0.075F : 0.04F) * (float) Math.sin(Math.PI * Math.min(1, 0.08 + k / 8F * 0.92)));
                }
                d.ribbon(ShinoButai.SEN.alpha((i == real ? 1 : 0.55F) * (1 - gone)), p);
            }
        });
    }

    private static void yaeCuts(Butai b, CutList l, int n) {
        LocalPlayer p = Minecraft.getInstance().player;
        Vec3 was = p.position();
        l.cut(14).from(() -> b.at(1.4, 1.35, 2.0)).to(() -> b.at(1.0, 1.55, 1.7)).look(() -> b.at(0, 1.55, 0)).fov(-0.10F, -0.16F).roll(4, 1).free();
        // 真上から。蓑が開いて回り、水に沈んで、八つに散る
        Vec3 mid = was.add(b.feet()).scale(0.5);
        l.cut(18).from(CutList.at(mid.add(0.6, 6.4, 0.8))).to(CutList.at(was.add(0.8, 10.6, 1.0))).look(() -> b.moved(ShinoWaza.YAE_CHIRU) ? was : b.feet().add(was).scale(0.5)).fov(0.04F, 0.20F).roll(-16, 10).ease(CutList::inOut).wipe(Sakuga.Wipe.SUMI, 7).free();
        // 囲まれた者の肩の高さで、八人をひとめぐり
        Vec3 f = b.at(0, 0, 0).subtract(was).multiply(1, 0, 1).normalize();
        l.cut(n - 32).from(CutList.at(was.add(f.scale(-1.5)).add(0.4, 2.0, 0.4))).look(CutList.at(was.add(f.yRot(0.9F).scale(6)).add(0, 1.0, 0))).lookTo(CutList.at(was.add(f.yRot(-0.5F).scale(6)).add(0, 1.0, 0))).fov(0.10F, 0.06F).ease(CutList::inOut).wipe(Sakuga.Wipe.HARAI, 6, 0xA8D4E2).free();
        l.gaze(2, 10, () -> b.at(0, 1.6, 0), 0.7F).gaze(n - 8, 8, null, 0).out(7);
    }

    // ------------------------------------------------------------ 音置き

    /** 見えない一歩の跡。腰の高さに、ひと筆だけが残っている */
    private static void ayumi(FxContext c) {
        Vec3 a0 = c.pos.add(0, 1.05, 0), a1 = c.target.add(0, 0.80, 0), way = a1.subtract(a0);
        FxPath p = new FxPath();
        c.draw(34, (d, t, a) -> {
            float gone = CoreCurve.clamp((a - 8) / 26F);
            p.clear();
            for (int i = 0; i <= 18; i++) {
                float u = i / 18F;
                p.add(a0.add(way.scale(u)).add(0, 0.10 * Math.sin(u * 9) * (1 - u), 0), 0.17F * (float) Math.pow(Math.sin(Math.PI * Math.min(0.98, 0.06 + u * 0.94)), 0.6));
            }
            d.ribbon(FUDE.alpha(1).erode(0.10F + 0.9F * gone), p);
        });
        splash(c, c.pos, 0.9F);
        c.after(3, () -> splash(c, c.target, 0.7F));
    }

    /**
     * 音の無い太刀筋。止まった雨が、その高さだけ、すでに斬られて途切れている。三日月の刃が這うように寄り、終いに一気に抜けて、着いた時に音がする。
     * 高い筋は月白、低い筋は藍で、水に裂け目を引く
     */
    private static void oto(FxContext c) {
        int wait = Math.round(c.param(0, 24));
        boolean high = c.param(1, 0) >= 1, last = c.param(2, 0) >= 1;
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize();
        float r = 4.6F;
        Ame.gap(at.y, wait);
        FxStyle hada = FxStyle.tile("slash", "water").ramp(ShinoButai.MIZU).glow(high ? 0.30F : 0.14F).bloom(0.25F).uvA(2.2F, 1).uvB(3, 1).scrollB(0.02F, 0).heat(high ? 1.25F : 0.85F).soft(0), ha = ShinoButai.SEN.copy().tint(high ? 0xF6FCFF : 0x8CC4E8), mizo = ShinoButai.NAMI.copy().heat(1.1F);
        double floor = at.y - (high ? ShinoWaza.TAKAI : ShinoWaza.HIKUI);
        c.draw(wait + 11, (d, t, a) -> {
            float in = CoreCurve.out(a / 6F), k = Mth.clamp(a / wait, 0, 1), cut = a - wait, gone = CoreCurve.smooth((cut - 1) / 9F);
            // 刃先が相手に届くのが、ちょうど wait
            float z = cut > 0 ? cut * 1.9F : -7.2F * (1 - 0.34F * k - 0.66F * (float) Math.pow(k, 5));
            Vec3 o = at.add(f.scale(z - r));
            // 月の形の刃。先は細く、腹は厚い。横から見ても刃の厚みがある
            d.at(o).face(f).cloth(hada.alpha(0.95F * (1 - gone)).erode(0.10F + 0.35F * (1 - in) + 0.8F * gone), 30, 6, (u, v, q) -> {
                float p = (u - 0.5F) * 2.5F * in, w = (float) Math.pow(Math.max(0, Mth.cos((u - 0.5F) * Mth.PI)), 0.8), back = Math.abs(v - 0.5F) * 2, e = r - 1.35F * w * back;
                q.set(Mth.sin(p) * e, (v - 0.5F) * 0.42F * w * back, Mth.cos(p) * e);
                q.heat = 1.25F - 0.75F * back;
            });
            d.at(o).face(f).cloth(ha.alpha(1 - gone), 30, 2, (u, v, q) -> {
                float p = (u - 0.5F) * 2.5F * in, w = (float) Math.pow(Math.max(0, Mth.cos((u - 0.5F) * Mth.PI)), 0.8);
                q.set(Mth.sin(p) * (r + 0.02F), (v - 0.5F) * (0.10F + 0.06F * k) * w, Mth.cos(p) * (r + 0.02F));
            });
            // 低い刃は水を裂いて来る
            if (!high) for (int s = -1; s <= 1; s += 2) {
                int side = s;
                d.at(new Vec3(o.x, floor + 0.03, o.z)).face(f).cloth(mizo.alpha(0.95F * (1 - gone)), 16, 3, (u, v, q) -> {
                    float p = side * u * 1.15F * in, e = r - 0.15F - 0.5F * v;
                    q.set(Mth.sin(p) * e, 0.30F * Mth.sin(Mth.PI * v) * (1 - u * u), Mth.cos(p) * e);
                });
            }
        });
        c.after(wait, () -> {
            Ame.flash(0.9F);
            c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.6F).bloom(0.4F).at(at).box(3.6F, 0.05F, 3.6F).dir(f, 24).speed(0.02F, 0.20F).gravity(0.012F).drag(0.92F).life(12, 24).size(0.02F, 0.045F).streak(1.3F).burst(70);
            FxScreen.shake(last ? 0.45F : 0.25F, last ? 7 : 4, at, 14);
            if (last) c.after(8, () -> {
                Ame.rate(c.entity() instanceof Yasha y && y.phase() >= 3 ? -1.4F : 1.7F, 3);
                NkSounds.play(c.level, at, "yasha.shino.modoru", 1.2F, 0.94F);
            });
        });
    }

    private static void otoCuts(Butai b, CutList l, int n) {
        LocalPlayer p = Minecraft.getInstance().player;
        Vec3 was = p.position(), f = was.subtract(b.feet()).multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        // 鍔に掛かる親指。雨の音が細くなる
        l.cut(13).from(() -> b.at(-0.95, 0.95, 1.25)).to(() -> b.at(-0.80, 1.05, 1.05)).look(() -> b.at(-0.10, 1.10, 0.15)).fov(-0.24F, -0.32F).roll(3, 0).free();
        // 挑む者の肩ごし。雨が止まり、いなくなる
        l.cut(16).from(CutList.at(was.add(f.scale(3.0)).add(r.scale(0.9)).add(0, 1.9, 0))).look(() -> b.moved(ShinoWaza.OTO_KIE - 1) ? was.add(f.scale(-3)).add(0, 1.1, 0) : b.at(0, 1.1, 0)).fov(-0.18F, -0.24F).ease(CutList::linear).free();
        // もう、斬り終えて背中の向こうにいる
        l.cut(n - 29).from(CutList.at(was.add(f.scale(7.6)).add(r.scale(-1.2)).add(0, 0.55, 0))).to(CutList.at(was.add(f.scale(7.3)).add(r.scale(-1.0)).add(0, 0.62, 0))).look(CutList.at(was.add(f.scale(5)).add(0, 1.05, 0))).fov(-0.06F, -0.12F).roll(-3, -1).wipe(Sakuga.Wipe.KIRI, 5, 0xF4FCFF).free();
        l.gaze(2, 10, () -> b.at(0, 1.2, 0), 0.8F).gaze(n - 8, 8, null, 0).out(6);
    }

    // ------------------------------------------------------------ 余韻

    /** 納刀を、横からひとつ */
    private static void ato(Butai b, CutList l, int n, double far, double high) {
        l.cut(n).from(() -> b.at(-1.3, high, far)).to(() -> b.at(-1.0, high - 0.15, far - 0.3)).look(() -> b.at(0, 1.15, 0)).fov(-0.10F, -0.16F).roll(3, 0).wipe(Sakuga.Wipe.SUMI, 7).free();
        l.gaze(1, 8, () -> b.at(0, 1.4, 0), 0.6F).gaze(n - 8, 8, null, 0).out(8);
    }
}
