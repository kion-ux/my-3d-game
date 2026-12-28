package dev.kiso.ninkai.client.yasha.shino;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Ame;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Mizukagami;
import dev.kiso.ninkai.client.yasha.YashaClient;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.shino.ShinoWaza;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 篠突のS級、銀竹林と雲居断ちの絵。時刻は {@link ShinoWaza} と分け合う */
final class ShinoDaigi {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 雲: 腹は墨、縁は月に焼けて白い */
    private static final FxRamp KUMOIRO = FxRamp.stops(0F, 0x1A2636, 0.28F, 0x364A62, 0.52F, 0x68849C, 0.76F, 0xB6CCDA, 1F, 0xFCFEFF);
    private static final FxStyle KUMO = FxStyle.tile("smoke", "noise").ramp(KUMOIRO).glow(0.03F).bloom(0.05F).uvA(7, 3.6F).uvB(5, 3).scrollA(0.0006F, 0.0010F).scrollB(-0.0008F, 0.0006F).calm(0.52F).edge(0.02F, 0).edgeSoft(0.5F).soft(1.4F);
    /** 雲の外側にまとわる、ちぎれた薄い層 */
    private static final FxStyle USUGUMO = FxStyle.tile("smoke", "flow").ramp(KUMOIRO).glow(0.03F).bloom(0.05F).uvA(9, 4).uvB(6, 2).scrollA(0.0012F, 0.0016F).scrollB(-0.0010F, 0.0004F).edge(0.02F, 0.10F).edgeSoft(0.9F).soft(1.6F);
    /** 霧のひと塊。縁は無く、いつもこちらを向く */
    private static final FxStyle KIRI = FxStyle.tile("smoke", "noise").ramp(FxRamp.stops(0F, 0x4A5E72, 0.5F, 0x8CA4B6, 1F, 0xDCE8F0)).glow(0.02F).bloom(0).uvA(0.55F, 0.45F).uvB(0.7F, 0.6F).scrollA(0.0012F, 0.0004F).calm(0.45F).edge(0.5F, 0.5F).edgeSoft(0.22F).soft(1.2F);
    /** 霧の地。四角の端を見せない、ただのやわらかな濃さ */
    private static final FxStyle MOYA = FxStyle.glow().ramp(FxRamp.stops(0F, 0x6E8598, 0.5F, 0x94AABB, 1F, 0xC6D6E0)).glow(0).bloom(0).soft(1.4F);
    /** 銀竹林の空: 雲の切れ間の月。青竹の鈍い緑が差す */
    private static final SkyTone GEKKA = SkyTone.of(0x070F18, 0x18323C, 0x7FA8A8).cloud(0.42F, 0x0A141C, 0xB4D4D4).stars(0.45F).glow(0xF0FBF6, 0.95F).land(0xB0D8D0, 0.52F, 0.90F).haze(0.24F);
    /** 雲の落ちた後。地平まで霧、天だけが晴れている */
    private static final SkyTone KIRIZORA = SkyTone.of(0x101A34, 0x4A6078, 0x9DB2C2).cloud(0.10F, 0x5A7088, 0xB8CAD8).stars(0.7F).glow(0xDCE8F2, 0.35F).land(0xB4C6D8, 0.55F, 0.82F).haze(1F);

    private ShinoDaigi() {}

    static void register() {
        FxRegistry.register("yasha/shino/ginchiku", ShinoDaigi::nami);
        FxRegistry.register("yasha/shino/gin_ittou", ShinoDaigi::ginIttou);
        FxRegistry.register("yasha/shino/kumoi", ShinoDaigi::kumo);
        FxRegistry.register("yasha/shino/kumo_koi", ShinoDaigi::kumoKoi);
        FxRegistry.register("yasha/shino/kumo_ha", ShinoDaigi::kumoHa);
        YashaOugi.register("shinotsuki.ginchiku", ShinoDaigi::ginCuts);
        YashaOugi.register("shinotsuki.ginchiku.ato", ShinoDaigi::ginAto);
        YashaOugi.register("shinotsuki.kumoi", ShinoDaigi::kumoCuts);
        YashaOugi.register("shinotsuki.kumoi.ato", ShinoDaigi::kumoAto);
    }

    static void move(ShinoButai b, int m, int late, float normal) {
        FxContext c = b.fx(b.who.position(), UP);
        if (m == ShinoWaza.GINCHIKU) ginchiku(b, c, late, normal);
        else kumoi(b, c, late, normal);
    }

    /** 技が終わった、または途中で断たれた。空も水も雨も、いつもの夜へ */
    static void leave(ShinoButai b, int was) {
        if (was != ShinoWaza.GINCHIKU && was != ShinoWaza.KUMOI) return;
        Ginchiku.I.clear();
        Ame.rain(1);
        Mizukagami.still(false);
        b.usual(40);
    }

    private static void at(ShinoButai b, FxContext c, int m, int t, int late, Runnable r) {
        if (late > t) return;
        c.after(Math.max(1, t - late), () -> {
            if (b.now() == m && b.alive()) r.run();
        });
    }

    private static LocalPlayer me() {
        return Minecraft.getInstance().player;
    }

    // ------------------------------------------------------------ 銀竹林

    private static void ginchiku(ShinoButai b, FxContext c, int late, float normal) {
        int m = ShinoWaza.GINCHIKU;
        Vec3 home = b.who.home();
        long seed = b.who.getId() * 31L + b.who.tickCount;
        at(b, c, m, 4, late, () -> Ame.rate(0, 8));
        at(b, c, m, 8, late, () -> b.sound("yasha.shino.tomaru", 1, 0.9F));
        at(b, c, m, 14, late, () -> {
            b.sora(GEKKA, 26);
            Mizukagami.sky(0x86B0AC, 0x14283A, 0.4F);
        });
        // 止まった雨が伸びて、刃になる。二人の頭の上だけは空いている
        at(b, c, m, 20, late, () -> {
            b.sound("yasha.shino.gin", 1.2F, 1);
            LocalPlayer p = me();
            Vec3 a = b.who.position().subtract(home), q = p == null ? a : p.position().subtract(home);
            Ginchiku.I.rain(home, seed, 44, 12.5F, new float[] {(float) a.x, (float) a.z, (float) q.x, (float) q.z}, 2.1F);
            Ame.rain(0.35F);
        });
        at(b, c, m, 59, late, () -> b.sound("yasha.shino.gin_furu", 1.3F, 0.95F));
        at(b, c, m, 62, late, () -> {
            if (b.mine()) Sakuga.arm(8);
        });
        c.after(Math.max(1, 64 - late), () -> {
            if (b.now() != m) return;
            Vec3 at = b.who.position();
            Ginchiku.I.grow(home, at, seed + 5);
            Mizukagami.ripple(at, 1.5F);
            ShinoButai.fumi(c, b.at(0.1, 0, 0.7), 2.0F);
            FxScreen.shake(0.6F, 10, at, 30);
            Ame.flash(1.2F);
            if (b.mine()) {
                Sakuga.hold(2, 0.04F);
                c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 5, 0x07121A, 0xD6F0EA));
            }
        });
        at(b, c, m, 67, late, () -> b.sound("yasha.shino.gin", 1, 1.15F));
        at(b, c, m, ShinoWaza.GIN_KOI, late, b::glint);
        at(b, c, m, ShinoWaza.GIN_ATO + 24, late, () -> {
            // 斬られた竹は雨に戻り、一度に降る
            Ame.rain(1);
            Ame.rate(normal * 1.8F, 2);
            Ame.flash(0.8F);
            b.sound("yasha.shino.modoru", 1.4F, 0.9F);
        });
        at(b, c, m, ShinoWaza.GIN_ATO + 44, late, () -> Ame.rate(normal, 16));
    }

    /** ひとつの波。乾いた円が灯り、そこを残して銀の竹が降る */
    private static void nami(FxContext c) {
        int wave = Math.round(c.param(0, 0)), wait = Math.round(c.param(1, 32));
        float[] raw = c.raw.params(), dry = new float[Math.max(0, raw.length - 3)];
        System.arraycopy(raw, Math.min(3, raw.length), dry, 0, dry.length);
        float r = (float) ShinoWaza.KAWAKI;
        Ginchiku.I.rain(c.pos, (long) c.param(2, 0) * 77 + wave, wait, 12.6F, dry, r + 0.30F);
        NkSounds.play(c.level, c.pos.add(0, 4, 0), "yasha.shino.gin", 0.9F, 1.1F + 0.12F * wave);
        FxGround g = c.ground(14);
        FxStyle fuchi = FxStyle.tile("fude", "noise").ramp(ShinoButai.MIZU).glow(0.55F).bloom(0.5F).uvA(3, 1).uvB(5, 1).edge(0, 0.30F).heat(1.25F).soft(0);
        FxStyle akari = FxStyle.tile("flow", "noise").ramp(ShinoButai.MIZU).glow(0.7F).bloom(0.2F).uvA(5, 0.6F).uvB(4, 1).scrollA(0.004F, 0.010F).edge(0, 0.5F).soft(0);
        for (int i = 0; i + 1 < dry.length; i += 2) {
            Vec3 at = c.pos.add(dry[i], 0, dry[i + 1]);
            c.draw(wait + 14, (d, t, a) -> {
                float in = CoreCurve.back(a / 7F), gone = CoreCurve.smooth((a - wait - 2) / 12F), beat = 0.85F + 0.15F * Mth.sin(a * 0.45F);
                d.groundRing(fuchi.erode(0.06F + 0.94F * gone).alpha(beat), at, r * in - 0.16F, r * in + 0.10F, 0.04F, g);
                // 中に立っている者の目はふさがない
                if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(at).horizontalDistance() > r + 1.2F) d.at(at).cylinder(akari.alpha(0.24F * (1 - gone) * CoreCurve.clamp(a / 8F)), r * in, r * in * 0.94F, 3.2F);
            });
        }
        c.after(Math.max(1, wait - 5), () -> NkSounds.play(c.level, c.pos, "yasha.shino.gin_furu", 1.2F, 1 + 0.05F * wave));
        c.after(wait, () -> {
            FxScreen.shake(0.40F, 6, c.pos, 26);
            Mizukagami.ripple(c.pos, 0.9F);
            Ame.flash(0.6F);
            c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.35F).bloom(0.2F).at(c.pos.add(0, 0.08, 0)).ring(6.3F, 12.6F).upward(24).speed(0.08F, 0.30F).gravity(0.028F).drag(0.95F).life(10, 20).size(0.022F, 0.05F).streak(1.5F).burst(150);
        });
    }

    private static void ginIttou(FxContext c) {
        if (!(c.entity() instanceof Yasha y) || !(YashaClient.stage(y) instanceof ShinoButai b)) return;
        b.slash(17, 1.3F, 5);
        Vec3 f = c.dir.multiply(1, 0, 1).normalize();
        Ginchiku.I.sever(new Vec3(-f.z, 0, f.x), 1.35F);
        Mizukagami.ripple(y.position(), 1.4F);
        Ame.flash(1);
        // 切り口の高さに、場をひと回りする一本の線
        FxContext q = c.with(c.pos, f, 1);
        Vec3 home = y.home().add(0, 1.35, 0);
        q.draw(16, (d, t, a) -> {
            float run = CoreCurve.clamp((a + 0.6F) / 3F), gone = CoreCurve.smooth((a - 6) / 10F);
            d.at(home).face(f).slash(ShinoButai.SEN.alpha(1 - gone).erode(gone * 0.7F), 10.0F, 10.16F, -180, -180 + 360 * run);
            d.at(home).face(f).slash(ShinoButai.HADA.alpha(0.30F * (1 - gone)).erode(0.4F + 0.6F * gone), 8.2F, 10.0F, -180, -180 + 360 * run);
        });
    }

    private static void ginCuts(Butai b, CutList l, int n) {
        LocalPlayer p = me();
        Vec3 home = b.who.home(), was = p.position(), f = b.feet().subtract(was).multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        // 目元の下敷き: 笠の下で、刃を天へ立てる
        l.cut(22).from(() -> b.at(-1.0, 0.9, 1.9)).to(() -> b.at(-0.8, 1.1, 1.7)).look(() -> b.at(0, 1.6, 0)).fov(-0.05F, -0.12F).roll(-4, -1).free();
        // 仰ぐ。止まった雨が伸びて、切っ先を揃える
        l.cut(20).from(() -> b.at(0.9, 0.35, 2.4)).to(() -> b.at(0.7, 0.45, 2.1)).look(() -> b.at(0, 4.2, -0.6)).lookTo(() -> b.at(0, 4.8, -0.9)).fov(0.14F, 0.22F).roll(6, 2).wipe(Sakuga.Wipe.SUMI, 8).free();
        // 空の側から。刃の腹ごしに、小さな二人
        l.cut(18).from(CutList.at(home.add(r.scale(5.5)).add(0, 9.6, 0).add(f.scale(-4)))).to(CutList.at(home.add(r.scale(4.6)).add(0, 8.4, 0).add(f.scale(-3.4)))).look(() -> b.at(0, 0.8, 0)).fov(0.04F, -0.04F).roll(-7, -3).wipe(Sakuga.Wipe.KIRI, 5, 0xF4FCFF).free();
        // 切っ先が水へ入る
        l.cut(9).from(() -> b.at(0.95, 0.28, 1.75)).look(() -> b.at(0.15, 0.55, 0.35)).fov(-0.16F, -0.22F).roll(5, 5).free();
        // 林が足元から岸へ駆け上がる
        l.cut(n - 69).from(CutList.at(was.add(f.scale(-2.6)).add(r.scale(1.0)).add(0, 0.7, 0))).to(CutList.at(was.add(f.scale(-4.4)).add(r.scale(1.5)).add(0, 3.6, 0))).look(CutList.at(was.add(f.scale(6)).add(0, 1.8, 0))).lookTo(CutList.at(was.add(f.scale(6)).add(0, 3.0, 0))).fov(0.10F, 0.18F).roll(-2, 0).wipe(Sakuga.Wipe.HIKARI, 6, 0xE8FBF6).free();
        l.gaze(2, 12, () -> b.at(0, 1.8, 0), 0.8F).gaze(24, 14, () -> b.at(0, 9, 0), 0.7F).gaze(58, 6, () -> b.at(0, 0.6, 0), 0.8F).gaze(n - 9, 9, null, 0).out(8);
    }

    private static void ginAto(Butai b, CutList l, int n) {
        Vec3 home = b.who.home(), f = b.forward(), r = new Vec3(-f.z, 0, f.x);
        // 納刀。背で、まだ何も落ちない
        l.cut(14).from(() -> b.at(-1.15, 1.2, 1.9)).to(() -> b.at(-0.95, 1.15, 1.7)).look(() -> b.at(0, 1.2, 0)).fov(-0.10F, -0.16F).roll(3, 1).free();
        // 林が、一つの切り口で滑り落ちて、雨になる
        l.cut(n - 14).from(CutList.at(home.add(r.scale(-9.5)).add(f.scale(-7)).add(0, 1.6, 0))).to(CutList.at(home.add(r.scale(-10.4)).add(f.scale(-7.6)).add(0, 3.4, 0))).look(CutList.at(home.add(f.scale(3)).add(0, 2.8, 0))).fov(0.16F, 0.22F).ease(CutList::linear).wipe(Sakuga.Wipe.KIRI, 6, 0xF4FCFF).free();
        l.gaze(1, 8, () -> b.at(0, 1.4, 0), 0.6F).gaze(n - 8, 8, null, 0).out(9);
    }

    // ------------------------------------------------------------ 雲居断ち

    private static void kumoi(ShinoButai b, FxContext c, int late, float normal) {
        int m = ShinoWaza.KUMOI;
        at(b, c, m, 6, late, () -> Ame.rate(0, 14));
        at(b, c, m, 31, late, () -> {
            if (b.mine()) Sakuga.arm(8);
            Ame.flash(1);
        });
        at(b, c, m, 33, late, () -> {
            b.sound("yasha.shino.kumokiri", 1.5F, 1);
            b.sound("yasha.shino.nuku", 1.2F, 0.8F);
            noboru(b, c);
            Mizukagami.ripple(b.who.position(), 1.2F);
            Mizukagami.still(true);
            Mizukagami.sky(0x33506E, 0x070C1E, 1);
            b.sora(ShinoButai.SEIJAKU, 10);
            FxScreen.shake(0.4F, 8, c.pos, 30);
            if (b.mine()) {
                Sakuga.hold(2, 0.03F);
                c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 4, 5, 0x060A16, 0xE8F4FA));
            }
        });
        at(b, c, m, 44, late, () -> Ame.rain(0.25F));
        at(b, c, m, ShinoWaza.KUMO_OCHI - 38, late, () -> b.sound("yasha.shino.kumoochi", 1.5F, 1));
        at(b, c, m, ShinoWaza.KUMO_OCHI, late, () -> {
            Mizukagami.still(false);
            Mizukagami.ripple(b.who.home(), 1.6F);
            FxScreen.shake(1.0F, 14, b.who.home(), 40);
            b.sora(KIRIZORA, 5);
            kiri(b, c, m);
        });
        at(b, c, m, ShinoWaza.KUMO_ATO, late, () -> {
            b.sora(ShinoButai.SEIJAKU, 22);
            Mizukagami.still(true);
            Mizukagami.sky(0x33506E, 0x070C1E, 1);
        });
        at(b, c, m, ShinoWaza.KUMO_OWARI - 14, late, () -> {
            Ame.rain(1);
            Ame.rate(normal * 1.3F, 4);
            Mizukagami.still(false);
            b.sound("yasha.shino.noboru", 1, 1.1F);
        });
    }

    /** 霧に隠れている量。鯉口が切れた時だけ、姿が濃くなる */
    static float mist(float t) {
        if (t < ShinoWaza.KUMO_OCHI || t > ShinoWaza.KUMO_ATO) return 0;
        float d = 0.86F * CoreCurve.clamp((t - ShinoWaza.KUMO_OCHI) / 3F);
        for (int k : ShinoWaza.KUMO_KOI) {
            if (t >= k) d = 0.86F * (1 - CoreCurve.clamp((t - k) / 6F));
            if (t >= k + 20 && k != ShinoWaza.KUMO_KOI[ShinoWaza.KUMO_KOI.length - 1]) d = 0.86F * CoreCurve.clamp((t - k - 20) / 3F);
        }
        return d;
    }

    /** 天へ昇っていく一太刀 */
    private static void noboru(ShinoButai b, FxContext c) {
        Vec3 at = b.feet(), f = b.forward();
        c.draw(26, (d, t, a) -> {
            float run = CoreCurve.in(Math.min(1, a / 22F)) * 60 + a * 0.5F, big = 1 + run * 0.16F, gone = CoreCurve.smooth((a - 14) / 12F), open = CoreCurve.out((a + 1) / 4F);
            // 空へ立つ三日月。刃先が上
            d.at(at.add(f.scale(1.2)).add(0, 1.2 + run, 0)).face(f).cloth(ShinoButai.HADA.alpha(1 - gone).erode(0.12F + 0.8F * gone), 26, 4, (u, v, q) -> {
                float p = (u - 0.5F) * 2.7F * open, w = Mth.cos((u - 0.5F) * Mth.PI), r = 3.0F * big;
                q.set(Mth.sin(p) * r, (Mth.cos(p) - 1) * r - v * 1.5F * big * w, 0);
                q.heat = 1.15F - 0.7F * v;
            });
            d.at(at.add(f.scale(1.2)).add(0, 1.2 + run, 0)).face(f).cloth(ShinoButai.SEN.alpha(1 - gone), 26, 2, (u, v, q) -> {
                float p = (u - 0.5F) * 2.7F * open, w = Mth.cos((u - 0.5F) * Mth.PI), r = 3.0F * big;
                q.set(Mth.sin(p) * (r + 0.02F), (Mth.cos(p) - 1) * r + (v - 0.5F) * 0.14F * big * w, 0.02F);
            });
        });
        // 足元の水が、刃に付いて巻き上がる
        c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.4F).bloom(0.3F).at(at.add(f)).ring(0.6F, 0.5F).upward(10).speed(0.3F, 1.0F).drag(0.95F).life(14, 30).size(0.025F, 0.06F).streak(1.4F).burst(70);
    }

    /**
     * 真っ二つになった雲。二枚の岸のように向かい合い、縁を月に焼かれながら落ちてくる。間の帯だけが星明かり。
     * pos=帯の上の一点 dir=帯の向き params: 落ちるまで・帯の半分の幅
     */
    private static void kumo(FxContext c) {
        int fall = Math.round(c.param(0, 146));
        float suki = c.param(1, 1.9F);
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), s = new Vec3(-f.z, 0, f.x), at = c.pos;
        int start = 25;
        float seed = c.random.nextFloat() * 9;
        c.draw(start, fall - start + 24, (d, t, a) -> {
            float u = CoreCurve.clamp(a / (fall - start)), gone = CoreCurve.smooth((a - fall + start) / 22F);
            // はじめはゆるやかに、近づくほど重く
            float h = 44 * (1 - 0.30F * u - 0.70F * u * u * u) - 1.2F * gone, gap = suki + 0.24F * h * CoreCurve.out(a / 16F);
            for (int k = -1; k <= 1; k += 2) for (int lay = 0; lay < 2; lay++) {
                int side = k;
                // 二枚目は、同じ形のすぐ内側に浮く、ちぎれた薄い層
                float in = lay == 0 ? 0 : 0.35F + 0.45F * Math.min(1, h / 12), show = (1 - gone) * CoreCurve.clamp(a / 6F + 0.3F);
                d.at(at).face(f).cloth(lay == 0 ? KUMO.alpha(0.98F * show).erode(gone * 0.9F) : USUGUMO.alpha(0.55F * show).erode(0.36F + 0.6F * gone), 44, 18, (x, v, q) -> {
                    float z = (x - 0.5F) * 150, out = 62 * (float) Math.pow(v, 1.7), far = gap + out;
                    float bump = Mth.sin(z * 0.16F + seed + side) * 0.5F + Mth.sin(z * 0.37F + far * 0.23F + seed * 2) * 0.32F + Mth.sin(far * 0.31F - z * 0.09F) * 0.4F;
                    float cliff = Math.max(0, 1 - v * 4.2F);
                    q.set(side * (far - in * Math.min(1, cliff * 2) + 0.9F * bump * (1 - 0.6F * cliff) * Math.min(1, h / 6 + 0.25F)), h - in + 1.9F * bump * Math.min(1, h / 8 + 0.30F) * (1 - cliff) + (5.5F + 0.05F * h) * cliff * cliff, z);
                    // 縁は白く、腹は暗い
                    q.heat = 0.42F + 0.24F * bump + 0.85F * cliff * cliff + (in > 0 ? 0.16F : 0);
                });
            }
        });
        // 星明かりの帯。水の上に、天の切れ目がそのまま落ちている
        FxStyle obi = FxStyle.tile("flow", "noise").ramp(ShinoButai.MIZU).glow(0.60F).bloom(0.25F).uvA(7, 1.2F).uvB(9, 1).scrollA(0.004F, 0).edge(0.04F, 0.22F).edgeSoft(0.5F).soft(0), fuchi = FxStyle.tile("fude", "noise").ramp(ShinoButai.MIZU).glow(0.5F).bloom(0.4F).uvA(6, 1).uvB(5, 1).edge(0.02F, 0.3F).heat(1.2F).soft(0);
        c.draw(start + 36, fall - start - 36 + 16, (d, t, a) -> {
            float in = CoreCurve.out(a / 14F), gone = CoreCurve.smooth((a - (fall - start - 36)) / 16F), near = CoreCurve.clamp(a / (fall - start - 36));
            d.at(at.add(0, 0.05, 0)).face(f);
            d.cloth(obi.alpha((0.35F + 0.35F * near) * in * (1 - gone)), 20, 2, (x, v, q) -> q.set((v - 0.5F) * 2 * suki * in, 0, (x - 0.5F) * 30));
            for (int k = -1; k <= 1; k += 2) {
                int side = k;
                d.cloth(fuchi.alpha(in).erode(0.05F + 0.95F * gone), 20, 2, (x, v, q) -> q.set(side * suki * in + (v - 0.5F) * 0.30F, 0.01F, (x - 0.5F) * 30));
            }
        });
        c.emit(FxStyle.flare().ramp(ShinoButai.MIZU)).glow(1).bloom(0.6F).at(at.add(f.scale(-13)).add(0, 0.3, 0)).line(at.add(f.scale(13)).add(0, 0.3, 0), 1.4F).speed(0, 0.01F).lift(0.012F).life(20, 40).size(0.04F, 0.12F).sizeCurve(Curve.SHRINK).after(start + 40).rate(2.2F, fall - start - 44);
        c.after(fall, () -> {
            c.emit(FxStyle.spark().ramp(ShinoButai.MIZU)).glow(0.35F).bloom(0.2F).at(c.pos).ring(9, 12).upward(30).speed(0.1F, 0.42F).gravity(0.026F).drag(0.95F).life(14, 26).size(0.025F, 0.06F).streak(1.5F).burst(160);
        });
    }

    /** 霧の中。塊がいくつも、ゆっくり巡って塞ぐ */
    private static void kiri(ShinoButai b, FxContext c, int m) {
        Vec3 home = b.who.home();
        int life = ShinoWaza.KUMO_ATO - ShinoWaza.KUMO_OCHI + 26, n = 46;
        float[] r = new float[n], p = new float[n], y = new float[n], s = new float[n];
        for (int i = 0; i < n; i++) {
            r[i] = 1.5F + 12.5F * Mth.sqrt((i + 0.5F) / n);
            p[i] = i * 2.4F + c.random.nextFloat() * 0.6F;
            y[i] = 0.7F + 2.4F * c.random.nextFloat() * c.random.nextFloat();
            s[i] = 2.4F + 2.0F * c.random.nextFloat();
        }
        c.draw(life, (d, t, a) -> {
            float gone = b.now() == m ? CoreCurve.smooth((a - life + 26) / 26F) : 1;
            if (gone >= 1) return;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            for (int i = 0; i < n; i++) {
                float in = CoreCurve.smooth((a - r[i] * 0.4F) / 7F), q = p[i] + a * 0.010F * (i % 2 == 0 ? 1 : -1), big = s[i] * (0.7F + 0.3F * in + 0.5F * gone);
                Vec3 at = home.add(Mth.cos(q) * r[i], y[i] + 1.5 * gone, Mth.sin(q) * r[i]);
                float near = CoreCurve.clamp(((float) at.distanceTo(cam) - 1.6F) / 2.4F), al = 0.50F * in * near * (1 - gone);
                if (al > 0.01F) d.at(at).faceCamera().rotZ(i * 37 + a * 0.12F).quad(i % 3 == 0 ? KIRI.alpha(al * 0.7F).erode(0.10F + 0.6F * gone) : MOYA.alpha(Math.min(1, al * 1.7F)), i % 3 == 0 ? big : big * 1.5F, i % 3 == 0 ? big * 0.72F : big * 1.05F);
            }
        });
    }

    private static void kumoKoi(FxContext c) {
        if (!(c.entity() instanceof Yasha y) || !(YashaClient.stage(y) instanceof ShinoButai b)) return;
        b.glint();
        // 音のした所から、霧がひと息に退く
        c.draw(16, (d, t, a) -> {
            for (int i = 0; i < 9; i++) {
                float p = i * 0.7F, r = 0.8F + 3.2F * CoreCurve.out(t);
                d.at(c.pos.add(Mth.cos(p) * r, 0.8, Mth.sin(p) * r)).faceCamera().rotZ(i * 40).quad(MOYA.alpha(0.8F * (1 - t)), 1.9F + t, 1.3F + 0.6F * t);
            }
        });
    }

    /** 霧ごと斬る。斬った道だけ、向こうが見える */
    private static void kumoHa(FxContext c) {
        Vec3 o = c.pos, way = c.target.subtract(o), f = way.multiply(1, 0, 1).normalize();
        float len = (float) way.horizontalDistance() + 4;
        FxPath p = new FxPath();
        c.draw(22, (d, t, a) -> {
            float run = CoreCurve.clamp((a + 0.8F) / 3F), gone = CoreCurve.smooth((a - 5) / 17F);
            for (int k = -1; k <= 1; k += 2) {
                int side = k;
                d.at(o).face(f).cloth(USUGUMO.alpha(0.80F * (1 - gone)).erode(0.12F + 0.8F * gone), 16, 6, (u, v, q) -> {
                    float w = Mth.sin(Mth.PI * Mth.clamp(u * 0.9F + 0.05F, 0, 1));
                    q.set(side * (0.12F + (0.5F + 2.6F * gone) * w * (0.4F + 0.6F * v)), v * 2.9F * w, u * len * run);
                    q.heat = 0.5F + 0.6F * v;
                });
            }
            p.clear();
            for (int i = 0; i <= 10; i++) p.add(o.add(f.scale(len * run * i / 10)).add(0, 1.15, 0), 0.10F * (float) Math.sin(Math.PI * Math.min(0.99, 0.05 + i / 10F * 0.95)));
            d.ribbon(ShinoButai.SEN.alpha(1 - gone), p);
        });
        FxScreen.shake(0.3F, 5, c.target, 12);
        Mizukagami.ripple(c.target, 0.7F);
    }

    private static void kumoCuts(Butai b, CutList l, int n) {
        LocalPlayer p = me();
        Vec3 home = b.who.home(), was = p.position(), f = b.feet().subtract(was).multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        l.cut(20).from(() -> b.at(0.9, 1.30, 1.8)).to(() -> b.at(0.7, 1.45, 1.6)).look(() -> b.at(0, 1.65, 0)).fov(-0.10F, -0.16F).roll(3, 0).free();
        // 足元から天へ。三日月が昇っていく
        l.cut(20).from(() -> b.at(-1.3, 0.25, 2.2)).to(() -> b.at(-1.2, 0.30, 2.4)).look(() -> b.at(0, 1.3, 0)).lookTo(() -> b.at(0, 4.6, 0.4)).fov(0.10F, 0.22F).roll(-6, 0).ease(CutList::in).wipe(Sakuga.Wipe.KIRI, 5, 0xF4FCFF).free();
        // 天。雲の海に筋が入り、向こうに星
        l.cut(20).from(CutList.at(home.add(0, 7, 0).add(f.scale(-3)))).to(CutList.at(home.add(0, 11, 0).add(f.scale(-3)))).look(CutList.at(home.add(0, 46, 0).add(f.scale(4)))).fov(0.12F, 0.02F).roll(-10, 6).wipe(Sakuga.Wipe.HIKARI, 6, 0xE8F4FA).free();
        // 雲の上から。裂け目の底に、水鏡と二人
        l.cut(24).from(CutList.at(home.add(r.scale(4)).add(0, 66, 0).add(f.scale(-10)))).to(CutList.at(home.add(r.scale(2)).add(0, 56, 0).add(f.scale(-6)))).look(CutList.at(home)).fov(0.02F, -0.06F).roll(8, 2).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 8).free();
        // 肩ごし。空が降りてくる。水には星明かりの帯
        l.cut(n - 84).from(CutList.at(was.add(f.scale(-3.4)).add(r.scale(0.9)).add(0, 0.6, 0))).to(CutList.at(was.add(f.scale(-3.1)).add(r.scale(0.8)).add(0, 0.8, 0))).look(CutList.at(was.add(f.scale(5)).add(0, 4.2, 0))).lookTo(CutList.at(was.add(f.scale(5)).add(0, 2.4, 0))).fov(0.20F, 0.12F).roll(-2, 0).wipe(Sakuga.Wipe.YABURE, 7).free();
        l.gaze(2, 12, () -> b.at(0, 1.6, 0), 0.8F).gaze(33, 10, () -> b.at(0, 14, 1), 0.8F).gaze(n - 12, 12, null, 0).out(8);
    }

    private static void kumoAto(Butai b, CutList l, int n) {
        Vec3 f = b.forward(), r = new Vec3(-f.z, 0, f.x);
        l.cut(18).from(() -> b.at(-1.2, 1.0, 2.0)).to(() -> b.at(-1.0, 1.1, 1.8)).look(() -> b.at(0, 1.3, 0)).fov(-0.08F, -0.14F).roll(-3, 0).free();
        // 霧が引き、星の海の上に二人だけ
        Vec3 mid = b.feet();
        l.cut(n - 18).from(CutList.at(mid.add(r.scale(-5.2)).add(f.scale(3.6)).add(0, 0.35, 0))).to(CutList.at(mid.add(r.scale(-6.4)).add(f.scale(4.6)).add(0, 1.0, 0))).look(CutList.at(mid.add(f.scale(-0.8)).add(0, 1.2, 0))).lookTo(CutList.at(mid.add(f.scale(-0.8)).add(0, 3.6, 0))).fov(0.08F, 0.22F).ease(CutList::inOut).wipe(Sakuga.Wipe.SUMI, 9).free();
        l.gaze(1, 8, () -> b.at(0, 1.4, 0), 0.6F).gaze(n - 8, 8, null, 0).out(9);
    }
}
