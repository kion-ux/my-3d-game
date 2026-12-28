package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Glow;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.kurine.KuriWaza;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 繰音のS級、定式幕と天の十指の絵。時刻は {@link KuriWaza} と分け合う */
final class KuriDaigi {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 定式幕: 三色の裏側の、暖かい闇 */
    private static final SkyTone MAKUZORA = SkyTone.of(0x060507, 0x141014, 0x5A2C18).cloud(0.30F, 0x0A080C, 0x6A3A24).streak(0xF0A058, 0.12F).glow(0xFFC080, 0.55F).land(0xD0AC90, 0.58F, 0.82F).haze(0.34F);
    /** 天の十指: 開いた天井の向こうだけが、白く明るい */
    static final SkyTone TENJOU = SkyTone.of(0x0A0608, 0x120A10, 0x1E1014).cloud(0.22F, 0x080508, 0x4A3428).glow(0xFFE2B4, 0.34F).land(0xD8BCA0, 0.60F, 0.80F).haze(0.30F);
    /** 天井の高さと、一間の幅 */
    private static final float TAKASA = 23, KEN = 3;
    /** 天井が割れ始める・開ききる */
    private static final int WARE = 34, HIRAKI = 58;
    /** 天井の向こうの明るさ */
    private static final FxStyle HIRU = FxStyle.glow().ramp(FxRamp.stops(0F, 0x3A2412, 0.35F, 0xC88A4A, 0.7F, 0xFFE4B0, 1F, 0xFFFFF4)).heat(1.5F).glow(1).bloom(0.45F).soft(0);
    /** 手の影 */
    private static final FxStyle KAGE = FxStyle.glow().ramp(KuriButai.YAMI).glow(0).bloom(0).lit(0).soft(0);

    private KuriDaigi() {}

    static void register() {
        FxRegistry.register("yasha/kuri/maku", KuriDaigi::maku);
        FxRegistry.register("yasha/kuri/yubi", KuriDaigi::yubi);
        FxRegistry.register("yasha/kuri/utsu", KuriDaigi::utsu);
        FxRegistry.register("yasha/kuri/akaito", KuriDaigi::akaito);
        FxRegistry.register("yasha/kuri/akaito_kizu", KuriDaigi::kizu);
        FxRegistry.register("yasha/kuri/hodoke", KuriDaigi::hodoke);
        FxRegistry.register("yasha/kuri/nigiru", KuriDaigi::nigiru);
        YashaOugi.register("kurine.joushikimaku", KuriDaigi::makuCuts);
        YashaOugi.register("kurine.joushikimaku.ato", KuriDaigi::makuAto);
        YashaOugi.register("kurine.ten_no_jusshi", KuriDaigi::tenCuts);
        YashaOugi.register("kurine.ten_no_jusshi.ato", KuriDaigi::tenAto);
    }

    static void move(KuriButai b, int m, int late) {
        FxContext c = b.fx(b.who.position(), UP);
        if (m == KuriWaza.MAKU) joushiki(b, c, late);
        else ten(b, c, late);
    }

    private static void at(KuriButai b, FxContext c, int m, int t, int late, Runnable r) {
        KuriOugi.at(b, c, m, t, late, r);
    }

    private static FxContext here(KuriButai b, Vec3 at) {
        return b.fx(at, UP);
    }

    // ------------------------------------------------------------ 定式幕

    /** 書割の幕が閉じ、灯が落ち、舞台のまわりへ三色の幕が次々に落ちてくる */
    private static void joushiki(KuriButai b, FxContext c, int late) {
        int m = KuriWaza.MAKU;
        b.karisora(MAKUZORA, 18, 0.40F, 0.33F, 0.28F);
        at(b, c, m, 28, late, () -> {
            Hinoki.maku(1, 16);
            b.sound("yasha.kuri.maku", 1.2F, 0.9F);
        });
        at(b, c, m, 40, late, () -> Hinoki.lamps(6));
        kakoi(b, c, late);
        at(b, c, m, KuriWaza.MAKU_ATO, late, () -> {
            Hinoki.lamps(16);
            Hinoki.maku(0, 22);
            b.sound("yasha.kuri.maku", 1, 1.1F);
        });
    }

    /** 舞台を囲む幕。十六枚が順に落ち、技の終わりに一斉に切って落とされる */
    private static void kakoi(KuriButai b, FxContext c, int late) {
        int n = 16, m = KuriWaza.MAKU;
        float r = 17.5F, w = (float) (2 * r * Math.tan(Math.PI / n)) + 0.3F, h = 8.4F;
        FxStyle nuno = KuriButai.e(0, 96, 96, 128).solid(true).lit(0.45F).glow(0.10F).soft(0);
        Vec3 o = b.who.home();
        for (int i = 0; i < n; i++) {
            int k = i, deru = 44 + (i * 5) % n * 2;
            at(b, c, m, deru + 7, late, () -> {
                Vec3 p = o.add(new Vec3(0, 0, r).yRot(k * Mth.TWO_PI / n));
                NkSounds.play(b.who.level(), p, "yasha.kuri.nuno", 0.8F, 0.8F + 0.02F * k);
                here(b, p).emit("dust_kick").ramp(KuriButai.HOKORI).matte().at(p.add(0, 0.15, 0)).box(w / 2, 0.1F, 0.3F).outward().speed(0.03F, 0.10F).drag(0.88F).life(12, 24).size(0.4F, 0.9F).playSpeed().burst(5);
            });
        }
        c.draw(KuriWaza.MAKU_ATO + 34 - late, (d, t, a) -> {
            float q = a + late;
            if (b.now() != m) return;
            for (int i = 0; i < n; i++) {
                float deru = 44 + (i * 5) % n * 2, in = CoreCurve.clamp((q - deru) / 7F), ochi = CoreCurve.clamp((q - KuriWaza.MAKU_ATO - (i * 3) % 7) / 18F);
                if (in <= 0 || ochi >= 1) continue;
                float y = h + 14 * (1 - in * in) - (h + 1) * ochi * ochi, an = i * Mth.TWO_PI / n, hane = (float) Math.exp(-Math.max(0, q - deru - 7) * 0.12) * (in >= 1 ? 1 : 0);
                Vec3 p = o.add(new Vec3(0, 0, r).yRot(an));
                d.at(p.x, p.y + y, p.z).rotY(180 + an * Mth.RAD_TO_DEG);
                d.cloth(nuno.erode(ochi * ochi), 12, 6, (u, v, z) -> {
                    float hida = 0.24F * Mth.sin(u * Mth.TWO_PI * 5 + 0.6F * v), kaze = 0.28F * v * Mth.sin(q * 0.07F + u * 3 + an * 2), nami = 0.9F * hane * v * Mth.sin(q * 0.8F + v * 4);
                    z.set((u - 0.5F) * w, -h * v * (1 - 0.35F * ochi), hida + kaze + nami - 0.9F * ochi * v * Mth.sin(u * 5 + i0(an)));
                });
            }
        });
    }

    private static float i0(float an) {
        return an * 7;
    }

    /** 走ってくる一枚。提灯の切れ目を、床の上の灯りの道で先に見せる */
    private static void maku(FxContext c) {
        float gap = c.param(0, 0), from = c.param(2, -14), to = c.param(3, 14);
        int wait = Math.round(c.param(1, 24));
        Vec3 at = c.pos, f = c.dir, r = new Vec3(-f.z, 0, f.x);
        Hinoki.hashiru(at, f, gap, wait, from, to);
        NkSounds.play(c.level, at.add(f.scale(from)).add(0, 3, 0), "yasha.kuri.nuno", 1.2F, 0.8F);
        c.after(wait - 2, () -> NkSounds.play(c.level, at.add(f.scale(from)).add(0, 2, 0), "yasha.kuri.maku", 1.4F, 1));
        float v = (float) KuriWaza.MAKU_HAYASA, len = to - from;
        FxStyle michi = KuriOugi.SASHI.copy().uvA(2, 5).uvB(2, 6).edge(0.35F, 0.10F).glow(1);
        c.draw(Math.round(wait + len / v), (d, t, a) -> {
            float x = from + Math.max(0, a - wait) * v, left = to - x, in = CoreCurve.clamp((a - 4) / 8F);
            if (left < 0.5F) return;
            d.at(at.add(f.scale(x + left / 2)).add(r.scale(gap)).add(0, 0.11, 0)).face(f).floor(michi.erode(0.12F).alpha(0.75F * in), (float) KuriWaza.MAKU_SUKI, left / 2);
        });
    }

    private static void makuCuts(Butai b0, CutList l, int n) {
        KuriButai b = (KuriButai) b0;
        Vec3 o = b.who.home(), was = me();
        // 目元の下敷き
        l.cut(26).from(() -> b.at(0.9, 1.35, 1.9)).to(() -> b.at(0.7, 1.45, 1.6)).look(() -> b.at(0, 1.5, 0)).fov(-0.10F, -0.18F).roll(3, 0).free();
        // 両腕を払う。背で幕が閉じる
        l.cut(22).from(() -> b.at(0, 1.1, 5.4)).to(() -> b.at(0, 1.4, 6.2)).look(() -> b.at(0, 1.9, -2)).fov(0.08F, 0.16F).wipe(Sakuga.Wipe.HARAI, 6, 0xC8502A).free();
        // 天の側から。幕が次々に落ちて、舞台が囲われていく
        l.cut(28).from(CutList.at(o.add(7, 13, 9))).to(CutList.at(o.add(-2, 11, 11))).look(CutList.at(o.add(0, 1.5, 0))).fov(0.24F, 0.30F).roll(-8, 2).free();
        // 挑む者の背から。提灯だけが残る
        l.cut(n - 76).from(l.me(0.8, 0.9, -3.0)).to(l.me(0.5, 0.7, -2.2)).look(CutList.at(was.add(0, 1.9, 0).add(b.toward().scale(-8)))).fov(0.10F, 0.02F).roll(2, 0).wipe(Sakuga.Wipe.SUMI, 6).free();
        l.gaze(2, 12, () -> b.at(0, 1.6, 0), 0.8F).gaze(44, 12, () -> o.add(0, 7, 0), 0.6F).gaze(n - 10, 10, null, 0).out(8);
    }

    private static void makuAto(Butai b0, CutList l, int n) {
        KuriButai b = (KuriButai) b0;
        l.cut(n).from(() -> b.at(-2.4, 0.7, 5.2)).to(() -> b.at(-2.0, 1.1, 6.0)).look(() -> b.at(0, 2.6, -3)).lookTo(() -> b.at(0, 1.2, 0)).fov(0.18F, 0.04F).roll(-3, 0).free();
        l.gaze(1, 8, () -> b.at(0, 1.2, 0), 0.6F).gaze(n - 8, 8, null, 0).out(9);
    }

    private static Vec3 me() {
        return Minecraft.getInstance().player.position();
    }

    // ------------------------------------------------------------ 天の十指

    private static void ten(KuriButai b, FxContext c, int late) {
        int m = KuriWaza.TEN;
        Vec3 o = b.who.home();
        b.karisora(TENJOU, 26, 0.34F, 0.27F, 0.28F);
        at(b, c, m, 8, late, () -> Hinoki.lamps(4));
        at(b, c, m, WARE - 6, late, () -> NkSounds.play(b.who.level(), o.add(0, 14, 0), "yasha.kuri.tenjou", 1.6F, 1));
        tenjou(b, c, late);
        c.after(Math.max(1, 48 - late), () -> {
            if (b.now() != m || !b.alive() || b.te != null) return;
            Te te = b.te = new Te(b, o, b.toward());
            te.oriru(late > 48 ? 14 : 42);
            te.begin(here(b, o));
            NkSounds.play(b.who.level(), o.add(0, 12, 0), "yasha.kuri.te_oriru", 1.6F, 1);
        });
        at(b, c, m, 92, late, () -> {
            // 糸が掛かり、繰音自身が吊られる
            b.sound("yasha.kuri.itohari", 1.2F, 0.7F);
            if (b.mine()) FxScreen.shake(0.4F, 8, o, 40);
        });
    }

    /** 格天井。真ん中から左右へ割れて、光が落ちてくる */
    private static void tenjou(KuriButai b, FxContext c, int late) {
        int m = KuriWaza.TEN;
        Vec3 o = b.who.home(), f = b.toward(), r = new Vec3(-f.z, 0, f.x);
        FxStyle[] ita = {KuriButai.e(384, 224, 64, 64).solid(true).lit(0.30F).glow(0.20F).soft(0), KuriButai.e(448, 224, 64, 64).solid(true).lit(0.30F).glow(0.20F).soft(0)};
        FxStyle fuchi = KuriButai.e(320, 64, 32, 32).solid(true).lit(0.3F).glow(0.35F).soft(0);
        float[] owari = {-1};
        Glow hi = Stage.shine(() -> o.add(0, 15, 0), 24, 0xFFE8C4, 0.9F, 30, -1, 30).shade(0);
        c.every(5, n -> {
            if (owari[0] < 0 && (b.now() != m || !b.alive())) {
                owari[0] = 1;
                hi.end();
            }
        });
        float[] kie = {0};
        c.draw(-1, (d, t, a) -> {
            float q = a + late, in = CoreCurve.clamp((q - 8) / 16F);
            if (b.now() != m || !b.alive()) kie[0] = kie[0] == 0 ? a : kie[0];
            float gone = kie[0] == 0 ? 0 : CoreCurve.clamp((a - kie[0]) / 24F);
            if (in <= 0 || gone >= 1) return;
            float aki = 13.5F * CoreCurve.smooth((q - WARE) / (float) (HIRAKI - WARE)), gata = q > WARE - 10 && q < WARE ? 0.05F * Mth.sin(q * 2.7F) : 0;
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 5; i++) for (int j = -4; j <= 4; j++) {
                Vec3 p = o.add(r.scale(s * (aki + KEN * (i + 0.5)))).add(f.scale(KEN * j)).add(0, TAKASA + gata * s + 0.05 * aki, 0);
                d.at(p).face(f).rotX(180).floor(ita[(i + j & 1)].erode(Math.max(1 - in, gone)), KEN / 2, KEN / 2);
            }
            // 天井の向こうの、明るい空
            float hiru = CoreCurve.clamp((q - WARE + 4) / 12F) * (1 - gone);
            if (hiru > 0) d.at(o.add(0, TAKASA + 9, 0)).face(f).rotX(180).floor(HIRU.alpha(hiru), 24, 24);
            // 割れ目の、金の縁
            for (int s = -1; s <= 1; s += 2) d.at(o.add(r.scale(s * (aki + 0.18))).add(0, TAKASA - 0.12, 0)).face(f).rotX(180).floor(fuchi.erode(Math.max(1 - in, gone)), 0.18F, KEN * 4.5F);
            // 落ちてくる光
            float hikari = CoreCurve.clamp((q - WARE) / 20F) * (1 - gone);
            if (hikari > 0) {
                float w = Math.min(12, 0.4F + aki);
                d.at(o.add(0, 0.1, 0)).cylinder(KuriOugi.SASHI.erode(0.22F).alpha(0.16F * hikari), w * 0.92F, w * 0.74F, TAKASA);
                d.at(o.add(0, 0.1, 0)).cylinder(KuriOugi.SASHI.erode(0.30F).alpha(0.14F * hikari), w * 0.55F, w * 0.46F, TAKASA);
            }
        });
        // 光の中を、金箔が降る
        c.every(3, n -> {
            if (b.now() != m || !b.mine() || n * 3 < WARE) return;
            c.emit(KuriButai.koppa(10 + c.random.nextInt(6))).at(o.add(c.rand(-8, 8), c.rand(9, 16), c.rand(-8, 8))).dir(new Vec3(0, -1, 0), 20).speed(0.03F, 0.06F).turbulence(0.004F, 0.5F).life(90, 150).size(0.05F, 0.10F).tumble().spin(-9, 9).dieOnHit().burst(2);
        });
    }

    /** 影が締まり、指が突き立つ */
    private static void yubi(FxContext c) {
        int wait = Math.round(c.param(0, 20)), i = Math.round(c.param(2, 0));
        float r = c.param(1, 1.5F);
        Vec3 at = c.pos;
        KuriButai b = KuriButai.of(c);
        boolean ato = b != null && b.moved(KuriWaza.TEN_ITO);
        if (b != null && b.te != null) b.te.tsuku(at, wait, i, ato);
        FxGround g = c.ground(5);
        c.draw(wait + 2, (d, t, a) -> {
            float u = CoreCurve.clamp(a / wait), in = Math.min(1, a / 3F);
            d.at(at.add(0, 0.10, 0)).floor(KAGE.alpha(in * (0.35F + 0.55F * u)), 1.3F * r, 1.3F * r);
            float w = Mth.lerp(u * u, 2.1F, 1);
            d.groundRing(KuriButai.WA.erode(0.05F).alpha(in), at, r * w - 0.10F, r * w + 0.10F, 0.08F, g);
            d.groundRing(KuriButai.WA.erode(0.40F).alpha(0.7F * u), at, 0, r * u, 0.05F, g);
        });
        c.after(wait, () -> {
            NkSounds.play(c.level, at, "yasha.kuri.te_sasu", 1.3F, 0.9F + 0.02F * i);
            KuriFx.uchi(c, at, 1.5F);
            KuriFx.ana(c, at, 2.1F, 60);
            KuriFx.hoop(c, at.add(0, 0.4, 0), KuriButai.KIN, 0.4F, r * 1.6F, 8);
            FxScreen.shake(0.75F, 7, at, 20);
        });
    }

    /** 頭の上で、手が打ち鳴らされる。落ちた音が床を輪に走る */
    private static void utsu(FxContext c) {
        int wait = Math.round(c.param(0, 18));
        Vec3 at = c.pos, ue = at.add(0, 11, 0);
        KuriButai b = KuriButai.of(c);
        if (b != null && b.te != null) b.te.utsu(at, wait);
        FxGround g = c.ground(5);
        c.draw(wait, (d, t, a) -> {
            d.at(at.add(0, 0.10, 0)).floor(KAGE.alpha(0.75F * t), 4.8F * (0.4F + 0.6F * t), 4.8F * (0.4F + 0.6F * t));
            float r = Mth.lerp(t * t, 5, 0.8F);
            d.groundRing(KuriButai.WA.erode(0.10F).alpha(Math.min(1, a / 4F)), at, r - 0.12F, r + 0.12F, 0.08F, g);
        });
        c.after(wait, () -> {
            NkSounds.play(c.level, ue, "yasha.kuri.te_utsu", 2, 1);
            if (b != null && b.mine()) {
                Sakuga.arm(5);
                Sakuga.hold(2, 0.04F);
                c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 2, 4, 0x140A08, 0xFFECC8));
                FxScreen.wave(0.6F, 3, 12);
            }
            FxScreen.shake(1.1F, 14, at, 40);
            KuriFx.hoop(c, ue, KuriButai.KIN, 1, 12, 14);
            KuriFx.hoop(c, ue, KuriButai.SHU, 0.5F, 8, 18);
            c.draw(9, (d, t, a) -> d.billboard(FxStyle.flare().ramp(KuriButai.KIN).glow(1).bloom(1).soft(0).alpha(1 - t), ue, 7 + 5 * t, 20));
            c.emit("smoke_billow").ramp(KuriButai.HOKORI).lit(0.6F).glow(0.05F).bloom(0).at(ue).sphere(1.2F).outward().speed(0.14F, 0.36F).drag(0.88F).life(18, 36).size(0.8F, 1.8F).alpha(Curve.HOLD_FADE).burst(24);
            for (int k = 0; k < 3; k++) c.emit(KuriButai.koppa(10 + k * 2)).at(ue).sphere(1).outward().speed(0.14F, 0.5F).gravity(0.010F).drag(0.95F).life(40, 80).size(0.06F, 0.13F).tumble().spin(-14, 14).burst(16);
            Hinoki.bata(at, 3);
            KuriFx.hashiruWa(c, at, 17, 0.62F, 0.8F, KuriButai.WA, 0.75F);
            c.light(12, 0xFFE0A0, 2, 10);
        });
    }

    /** 小指から垂れた赤い一本。結び目が脈を打つ。打てば切れる */
    private static void akaito(FxContext c) {
        Entity k = c.entity();
        int n = Math.round(c.param(0, 130));
        KuriButai b = KuriButai.of(c);
        if (k == null) return;
        // entity は糸そのもの。舞台は持ち主から
        if (b == null && k instanceof dev.kiso.ninkai.entity.yasha.kurine.Kugutsu q && dev.kiso.ninkai.client.yasha.YashaClient.stage(q.owner()) instanceof KuriButai s) b = s;
        KuriButai butai = b;
        Vec3 at = c.pos;
        if (b != null && b.te != null) b.te.tarasu(at);
        NkSounds.play(c.level, at.add(0, 2, 0), "yasha.kuri.akaito", 1.4F, 1);
        FxGround g = c.ground(5);
        Glow hi = Stage.shine(() -> at.add(0, 2, 0), 7, 0xFF5A48, 0.9F, 14, n, 10).shade(0);
        c.draw(n + 4, (d, t, a) -> {
            if (!k.isAlive()) {
                hi.end();
                return;
            }
            Vec3 ue = butai == null || butai.te == null || butai.te.koyubi() == null ? at.add(0, 9, 0) : butai.te.koyubi();
            float in = CoreCurve.out(CoreCurve.clamp((a - 8) / 10F)), left = CoreCurve.clamp(a / n), beat = (float) Math.pow(0.5 + 0.5 * Math.sin(a * (0.28 + 0.30 * left)), 4);
            if (in <= 0) return;
            Vec3 e = ue.lerp(at.add(0, 0.12, 0), in), mu = ue.lerp(at.add(0, 1.25, 0), in);
            double furue = 0.012 + 0.05 * hurt(k);
            Ito.haru(d, Ito.NIJIMI.alpha(0.55F + 0.45F * beat), ue, e, 0, furue, 0.12F + 0.08F * beat);
            Ito.haru(d, Ito.TERU, ue, e, 0, furue, 0.032F);
            Ito.nagare(d, Ito.TERU, e, ue, 0, a * 0.035F % 1.15F, 0.10F, 0.06F);
            // 結び目: 輪が三つ
            d.at(mu);
            for (int i = 0; i < 3; i++) {
                d.push().rotY(60 * i + a * 1.4F).rotX(90).ring(Ito.TERU, 0.26F + 0.05F * beat, 0.35F + 0.06F * beat).pop();
            }
            d.billboard(FxStyle.flare().ramp(KuriButai.SHU).glow(1).bloom(1).soft(0).alpha(0.55F + 0.45F * beat), mu, 1.1F + 0.7F * beat, a * 2);
            d.groundRing(KuriButai.WA.erode(0.06F), at, 0.55F, 0.72F, 0.08F, g);
            float r = Mth.lerp(left, 3.4F, 0.72F);
            d.groundRing(KuriButai.WA.erode(0.20F).alpha(0.85F), at, r - 0.05F, r + 0.05F, 0.06F, g);
        });
    }

    private static float hurt(Entity e) {
        return e instanceof net.minecraft.world.entity.LivingEntity l && l.hurtTime > 0 ? l.hurtTime / 6F : 0;
    }

    private static void kizu(FxContext c) {
        Vec3 at = c.pos.add(0, 1.25, 0);
        float n = c.param(0, 1);
        NkSounds.play(c.level, at, "yasha.kuri.hajiku", 1.3F, 0.7F + 0.16F * n);
        KuriFx.hoop(c, at, KuriButai.SHU, 0.2F, 1.4F + 0.5F * n, 9);
        c.emit("fire_spark").ramp(KuriButai.SHU).glow(1).bloom(0.8F).at(at).sphere(0.1F).outward().speed(0.10F, 0.34F).gravity(0.012F).drag(0.92F).life(8, 20).size(0.02F, 0.05F).streak(1.8F).burst(22);
        // ほつれた糸の端
        for (int i = 0; i < 5; i++) {
            Vec3 w = new Vec3(c.rand(-0.5F, 0.5F), c.rand(-0.1F, 0.5F), c.rand(-0.5F, 0.5F));
            int s = i;
            c.draw(24, (d, t, a) -> Ito.hanekaeru(d, at, at.add(w), 0.4F * t, s, Ito.TERU.alpha(1 - t), 0.010F));
        }
        FxScreen.shake(0.3F, 5, at, 14);
    }

    /** 赤い糸が切れた。十本の指から力が抜け、天井の光の中へ消えていく */
    private static void hodoke(FxContext c) {
        KuriButai b = KuriButai.of(c);
        Vec3 o = c.pos;
        NkSounds.play(c.level, o.add(0, 6, 0), "yasha.kuri.hodoke", 1.8F, 1);
        if (b == null) return;
        if (b.te != null) {
            Vec3 ue = b.te.koyubi();
            for (int h = 0; h < 2; h++) {
                Vec3 p = b.te.tokoro(h, 0, -20, 12);
                if (p == null) continue;
                String[] n = h == 0 ? new String[] {"hand_r", "atama"} : new String[] {"hand_l", "seaka"};
                for (int i = 0; i < 2; i++) {
                    Vec3 z = Ito.hone(b.who, n[i], 1);
                    int s = i;
                    c.draw(26, (d, t, a) -> Ito.hanekaeru(d, p, z, t, s * 3, Ito.TERU.alpha(1 - t * t), 0.02F));
                    c.draw(18, (d, t, a) -> Ito.hanekaeru(d, Ito.hone(b.who, n[s], d.partial()), p, 0.75F + 0.25F * t, s * 5, Ito.TERU.alpha(1 - t), 0.014F));
                }
                FxContext q = here(b, p);
                for (int i = 0; i < 3; i++) q.emit(KuriButai.koppa(10 + i * 2)).at(p.add(0, -1, 0)).sphere(2.4F).outward().speed(0.04F, 0.16F).gravity(0.006F).drag(0.97F).turbulence(0.004F, 0.5F).life(60, 130).size(0.06F, 0.14F).tumble().spin(-9, 9).burst(18);
            }
            if (ue != null) c.draw(24, (d, t, a) -> Ito.hanekaeru(d, ue, ue.add(0, -9, 0), t, 1, Ito.TERU.alpha(1 - t * t), 0.03F));
            b.te.hodokeru();
        }
        if (b.mine()) {
            Sakuga.arm(6);
            Sakuga.hold(4, 0.05F);
            c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 6, 0x160808, 0xFFF0D8));
            FxScreen.flash(0xFFF0D0, 0.3F, 8);
        }
        FxScreen.shake(0.8F, 12, o, 40);
    }

    /** 切れなかった。大きな掌が下りてきて、握り込む */
    private static void nigiru(FxContext c) {
        int wait = Math.round(c.param(0, 26));
        float r = c.param(1, 3.6F);
        Vec3 at = c.pos;
        KuriButai b = KuriButai.of(c);
        if (b != null && b.te != null) b.te.tsukamu(at, wait);
        NkSounds.play(c.level, at.add(0, 6, 0), "yasha.kuri.te_oriru", 1.4F, 1.3F);
        FxGround g = c.ground(Mth.ceil(r) + 1);
        c.draw(wait, (d, t, a) -> {
            float in = Math.min(1, a / 4F);
            d.at(at.add(0, 0.10, 0)).floor(KAGE.alpha(in * (0.4F + 0.5F * t)), r * 1.4F, r * 1.4F);
            d.groundRing(KuriButai.WA.erode(0.04F).alpha(in), at, r - 0.14F, r + 0.10F, 0.10F, g);
            d.groundRing(KuriButai.WA.erode(0.35F).alpha(0.7F), at, 0, r * t, 0.06F, g);
        });
        c.after(wait, () -> {
            NkSounds.play(c.level, at, "yasha.kuri.te_utsu", 1.6F, 0.7F);
            KuriFx.uchi(c, at, 2);
            KuriFx.hoop(c, at.add(0, 2, 0), KuriButai.SHU, 1, 6, 12);
            FxScreen.shake(1.2F, 14, at, 26);
            FxScreen.flash(0xA01018, 0.25F, 7);
        });
    }

    private static void tenCuts(Butai b0, CutList l, int n) {
        KuriButai b = (KuriButai) b0;
        Vec3 o = b.who.home(), f = b.toward(), r = new Vec3(-f.z, 0, f.x);
        // 目元の下敷き: 天を仰ぐ
        l.cut(24).from(() -> b.at(-0.7, 1.15, 1.7)).to(() -> b.at(-0.55, 1.2, 1.4)).look(() -> b.at(0, 1.62, 0)).fov(-0.12F, -0.20F).roll(-4, -1).free();
        // 真下から。格天井が割れて、光が落ちる
        l.cut(30).from(() -> b.at(0.9, 0.35, 1.7)).to(() -> b.at(0.7, 0.45, 1.3)).look(CutList.at(o.add(0, 14, 0))).lookTo(CutList.at(o.add(f.scale(1)).add(0, 20, 0))).fov(0.18F, 0.30F).roll(6, 1).wipe(Sakuga.Wipe.SUMI, 7).free();
        // 天の側から。下りていく手の背ごしに、小さな舞台
        l.cut(26).from(CutList.at(o.add(r.scale(12)).add(f.scale(-13)).add(0, 21, 0))).to(CutList.at(o.add(r.scale(10)).add(f.scale(-15)).add(0, 18, 0))).look(CutList.at(o.add(0, 9, 0))).lookTo(CutList.at(o.add(0, 5, 0))).fov(0.14F, 0.22F).roll(-6, -2).wipe(Sakuga.Wipe.HIKARI, 6, 0xFFF0D0).free();
        // 舞台の縁から仰ぐ。両の手と、その下に吊られた黒衣
        l.cut(n - 80).from(CutList.at(o.add(f.scale(12)).add(r.scale(-3.5)).add(0, 0.8, 0))).to(CutList.at(o.add(f.scale(13.5)).add(r.scale(-4.5)).add(0, 1.4, 0))).look(CutList.at(o.add(0, 7.5, 0))).fov(0.24F, 0.30F).roll(3, 0).free();
        l.gaze(2, 12, () -> b.at(0, 1.6, 0), 0.8F).gaze(26, 14, () -> o.add(0, 18, 0), 0.75F).gaze(n - 10, 10, null, 0).out(9);
    }

    private static void tenAto(Butai b0, CutList l, int n) {
        KuriButai b = (KuriButai) b0;
        Vec3 o = b.who.home(), f = b.forward(), r = new Vec3(-f.z, 0, f.x);
        l.cut(n).from(CutList.at(o.add(f.scale(10)).add(r.scale(5)).add(0, 1.0, 0))).to(CutList.at(o.add(f.scale(11)).add(r.scale(6)).add(0, 1.6, 0))).look(CutList.at(o.add(0, 9, 0))).lookTo(() -> b.at(0, 1.5, 0)).fov(0.24F, 0.06F).roll(-4, 0).free();
        l.gaze(1, 8, () -> o.add(0, 8, 0), 0.6F).gaze(n - 8, 8, null, 0).out(9);
    }
}
