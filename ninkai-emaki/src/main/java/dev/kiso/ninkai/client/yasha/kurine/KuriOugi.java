package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.kurine.Aya;
import dev.kiso.ninkai.entity.yasha.kurine.Butaiita;
import dev.kiso.ninkai.entity.yasha.kurine.Kugutsu;
import dev.kiso.ninkai.entity.yasha.kurine.KuriWaza;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 繰音のA級、綾取り・早替わり・奈落の絵。時刻は {@link KuriWaza} と分け合う */
final class KuriOugi {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 綾取り: 藤色の夜に、張った糸の筋 */
    private static final SkyTone AYA = SkyTone.of(0x05040E, 0x120E24, 0x32204A).cloud(0.16F, 0x090714, 0x4A3A6A).stars(0.55F).streak(0xB898E8, 0.10F).glow(0xE8D0FF, 0.16F).land(0xBCA8E0, 0.50F, 0.86F).haze(0.26F);
    /** 早替わり: 灯を落とした小屋 */
    private static final SkyTone HAYA = SkyTone.of(0x040308, 0x0E0A16, 0x3A2030).cloud(0.45F, 0x080610, 0x4A3048).glow(0xFFD8A8, 0.35F).land(0x9A86A8, 0.66F, 0.76F).haze(0.34F);
    /** 奈落: 地の底からの赤 */
    private static final SkyTone NARAKU = SkyTone.of(0x050203, 0x120408, 0x6A170C).cloud(0.30F, 0x090203, 0x58140E).streak(0xFF7A3A, 0.05F).glow(0xFF6A34, 0.22F).land(0xE09A80, 0.54F, 0.84F).haze(0.44F);
    /** 糸の跳ね上がる面。上の端が明るい */
    private static final FxStyle OMOTE = FxStyle.tile("noise", "noise").ramp(KuriButai.SHU).heat(0.95F).glow(0.95F).bloom(0.30F).uvA(26, 0.12F).uvB(41, 0.2F).scrollA(0, 0.03F).edge(0, 0.30F).edgeSoft(0.6F).soft(0);
    private static final FxStyle OBI = FxStyle.tile("fude", "noise").ramp(KuriButai.SHU).glow(0.55F).bloom(0.15F).uvA(6, 1).uvB(9, 1).edge(0, 0.40F).soft(0);
    /** 上から差す灯 */
    static final FxStyle SASHI = FxStyle.tile("noise", "noise").ramp(FxRamp.stops(0F, 0xB07A40, 0.5F, 0xE8B878, 1F, 0xFFF0D0)).glow(1).bloom(0.10F).uvA(9, 0.10F).uvB(5, 0.16F).scrollA(0.0012F, 0).scrollB(-0.0009F, 0).calm(0.45F).edge(0, 0.60F).edgeSoft(0.8F).soft(0.6F);

    private KuriOugi() {}

    static void register() {
        FxRegistry.register("yasha/kuri/aya", KuriOugi::aya);
        FxRegistry.register("yasha/kuri/naraku", KuriOugi::naraku);
        YashaOugi.register("kurine.ayatori", KuriOugi::ayaCuts);
        YashaOugi.register("kurine.hayagawari", KuriOugi::hayaCuts);
        YashaOugi.register("kurine.naraku", KuriOugi::naraCuts);
    }

    static void at(KuriButai b, FxContext c, int m, int t, int late, Runnable r) {
        if (late > t) return;
        c.after(Math.max(1, t - late), () -> {
            if (b.now() == m && b.alive()) r.run();
        });
    }

    static void move(KuriButai b, int m, int late) {
        FxContext c = b.fx(b.who.position(), UP);
        switch (m) {
            case KuriWaza.AYATORI -> {
                b.karisora(AYA, 16, 0.44F, 0.40F, 0.62F);
                tenohira(b, c, late);
                at(b, c, m, 8, late, () -> b.sound("yasha.kuri.haru", 0.9F, 1.2F));
                at(b, c, m, 23, late, () -> {
                    hirogaru(b, c);
                    b.sound("yasha.kuri.hajiku", 1.1F, 1.2F);
                    if (b.mine()) FxScreen.flash(0xE0C8FF, 0.16F, 6);
                });
            }
            case KuriWaza.HAYA -> {
                b.karisora(HAYA, 14, 0.20F, 0.17F, 0.24F);
                at(b, c, m, 6, late, () -> Hinoki.lamps(6));
                sashi(b, c, late);
            }
            case KuriWaza.NARAKU -> {
                b.karisora(NARAKU, 16, 0.50F, 0.26F, 0.20F);
                at(b, c, m, 10, late, () -> Hinoki.lamps(8));
                at(b, c, m, 22, late, () -> {
                    // 見得を切る前に、床下で何かが動く
                    b.sound("yasha.kuri.naraku_naru", 1.1F, 1);
                    for (int i = 0; i < 5; i++) Hinoki.bata(Hinoki.at(c.rand(-9, 9), 0, c.rand(-9, 9)), 0.5F);
                });
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------ 綾取り

    /** 両の手の間に、小さな綾取りの形が四つ、次々に組み替わる */
    private static void tenohira(KuriButai b, FxContext c, int late) {
        int life = KuriWaza.AYA_CUT + 10 - late;
        if (life <= 0) return;
        c.draw(life, (d, t, a) -> {
            if (b.now() != KuriWaza.AYATORI) return;
            float q = a + late, in = CoreCurve.clamp((q - 5) / 5F), out = CoreCurve.clamp((q - KuriWaza.AYA_CUT + 2) / 10F);
            if (in <= 0) return;
            Vec3 r = Ito.hone(b.who, "hand_r", d.partial()), l = Ito.hone(b.who, "hand_l", d.partial()), o = r.add(l).scale(0.5).add(b.forward().scale(0.16)), x = r.subtract(l), up = new Vec3(0, 1, 0);
            double w = Math.max(0.45, x.length()) / (Aya.HIRO * 2);
            x = x.normalize();
            int k = (int) (Math.max(0, q - 5) / 7F) % 4;
            float set = CoreCurve.out(CoreCurve.clamp(((q - 5) % 7F) / 3F));
            for (Aya.Ito i : Aya.draw(k == 3 ? Aya.HOSHI : k, Vec3.ZERO, 90)) {
                Vec3 p = o.add(x.scale(i.a().x * w)).add(up.scale(i.a().z * w * 0.8 * set)), z = o.add(x.scale(i.b().x * w)).add(up.scale(i.b().z * w * 0.8 * set));
                Ito.haru(d, Ito.NIJIMI.alpha(0.5F * in * (1 - out)), p, z, 0, 0, 0.018F);
                Ito.haru(d, Ito.TERU.alpha(in * (1 - out)), p, z, 0, 0, 0.0055F);
            }
        });
    }

    /** 手の中の形が、そのまま舞台いっぱいに広がって消える */
    private static void hirogaru(KuriButai b, FxContext c) {
        Vec3 o = b.feet(), f = b.toward();
        for (int n = 0; n < 2; n++) {
            int k = n == 0 ? Aya.HOSHI : Aya.KAWA;
            float turn = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG) + 90 * n;
            c.draw(1 + 5 * n, 30, (d, t, a) -> {
                float u = CoreCurve.out(CoreCurve.clamp(a / 11F)), gone = CoreCurve.clamp((a - 13) / 17F);
                Vec3 mid = o.add(f.scale(0.4 + 3.0 * u)).add(0, 1.3 * (1 - u) + 0.14, 0);
                for (Aya.Ito i : Aya.draw(k, Vec3.ZERO, turn + 40 * (1 - u))) {
                    Vec3 p = mid.add(i.a().scale(0.05 + 1.15 * u)), z = mid.add(i.b().scale(0.05 + 1.15 * u));
                    Ito.haru(d, Ito.NIJIMI.copy().ramp(Ito.KINU).alpha(0.9F * (1 - gone)), p, z, 0, 0.03 * (1 - gone), 0.10F);
                    Ito.haru(d, Ito.HOSO.copy().heat(1.6F).glow(1).bloom(0.6F).alpha(1 - gone), p, z, 0, 0.03 * (1 - gone), 0.028F);
                }
            });
        }
    }

    /** 床に描かれ、張り、跳ね上がる */
    private static void aya(FxContext c) {
        int kata = Math.round(c.param(0, 0)), hiku = Math.round(c.param(2, 14));
        List<Aya.Ito> l = Aya.draw(kata, c.pos, c.param(1, 0));
        float t0 = 6;
        NkSounds.play(c.level, c.pos, "yasha.kuri.haru", 1, 0.86F + 0.08F * kata);
        c.draw(hiku + 13, (d, t, a) -> {
            float hot = CoreCurve.clamp((a - hiku + 5) / 5F), up = a < hiku ? 0 : CoreCurve.out(CoreCurve.clamp((a - hiku) / 2F)), gone = CoreCurve.clamp((a - hiku - 4) / 8F);
            int n = 0;
            for (Aya.Ito i : l) {
                float run = CoreCurve.out(CoreCurve.clamp((a - 0.45F * n++) / t0));
                if (run <= 0) continue;
                Vec3 p = i.a().add(0, 0.10, 0), z = p.lerp(i.b().add(0, 0.10, 0), run), w = z.subtract(p);
                double len = w.length();
                if (len < 0.05) continue;
                Vec3 u = w.scale(1 / len), mid = p.lerp(z, 0.5);
                // 触れてはいけない幅を、床の上に薄く
                if (gone < 1) d.at(mid).face(u).floor(OBI.erode(0.10F + 0.35F * (1 - hot) + 0.55F * gone).alpha((0.40F + 0.45F * hot) * (1 - gone)), (float) Aya.WIDE, (float) len / 2);
                if (up > 0) {
                    float h = (float) Aya.TAKASA * up * (1 - 0.35F * gone);
                    d.at(mid.add(0, h / 2, 0)).face(new Vec3(-u.z, 0, u.x)).quad(OMOTE.erode(0.30F + 0.70F * gone).alpha(0.65F * (1 - gone)), (float) len / 2, h / 2);
                    Vec3 y = new Vec3(0, h, 0);
                    Ito.haru(d, Ito.NIJIMI.alpha(1 - gone), p.add(y), z.add(y), 0, 0.10 * (1 - gone), 0.09F);
                    Ito.haru(d, Ito.TERU.alpha(1 - gone), p.add(y), z.add(y), 0, 0.10 * (1 - gone), 0.026F);
                } else {
                    Ito.haru(d, Ito.NIJIMI.alpha(0.35F + 0.65F * hot), p, z, 0, 0.02 * hot, 0.06F + 0.03F * hot);
                    Ito.haru(d, Ito.TERU.alpha(0.75F + 0.25F * hot), p, z, 0, 0.02 * hot, 0.018F);
                }
            }
        });
        // 角ごとに、糸を留める小さな光
        for (Aya.Ito i : l) for (Vec3 p : new Vec3[] {i.a(), i.b()}) c.draw(hiku + 4, (d, t, a) -> d.billboard(FxStyle.flare().ramp(KuriButai.KIN).glow(1).bloom(0.8F).soft(0).alpha(Math.min(1, a / 3F) * (0.5F + 0.4F * Mth.sin(a * 0.8F))), p.add(0, 0.16, 0), 0.34F, 45));
        c.after(hiku, () -> {
            for (Aya.Ito i : l) {
                Vec3 w = i.b().subtract(i.a());
                c.emit("fire_spark").ramp(KuriButai.SHU).glow(1).bloom(0.8F).at(i.a().add(0, 0.3, 0)).line(i.b().add(0, 0.3, 0), 0.1F).upward(34).speed(0.06F, 0.22F).gravity(0.012F).drag(0.93F).life(7, 16).size(0.018F, 0.04F).streak(1.6F).burst(Math.round((float) w.length() * 1.6F));
                Hinoki.bata(i.a().add(w.scale(0.5)), 0.7F);
            }
            FxScreen.shake(0.45F, 6, c.pos, 22);
        });
    }

    private static void ayaCuts(Butai b0, CutList l, int n) {
        KuriButai b = (KuriButai) b0;
        // 両の手の間で、形が組み替わる
        l.cut(24).from(() -> b.at(0.75, 1.55, 2.15)).to(() -> b.at(-0.35, 1.50, 1.75)).look(() -> b.at(0, 1.48, 0.1)).fov(-0.12F, -0.20F).roll(4, -2).free();
        // 真上から。広げた形が、そのまま舞台になる
        l.cut(n - 24).from(() -> b.at(1.4, 6.8, 2.2)).to(() -> b.at(0.6, 9.4, 3.0)).look(() -> b.at(0, 0.4, 2.6)).fov(0.10F, 0.20F).roll(-7, -2).wipe(Sakuga.Wipe.HIKARI, 6, 0xF0E0FF).free();
        l.gaze(2, 10, () -> b.at(0, 1.4, 0), 0.8F).gaze(n - 8, 8, null, 0).out(8);
    }

    // ------------------------------------------------------------ 早替わり

    /** 五人の頭の上から、ひと筋ずつ灯が差す。誰の灯も同じに見える */
    private static void sashi(KuriButai b, FxContext c, int late) {
        c.draw(-1, (d, t, a) -> {
            if (b.now() != KuriWaza.HAYA || !b.alive()) return;
            float in = CoreCurve.clamp((a + late - KuriWaza.HAYA_CUT + 16) / 8F);
            if (in <= 0) return;
            hitosuji(d, b.who.getPosition(d.partial()), in);
            for (Kugutsu k : b.za()) if (k.mode() != Kugutsu.KAKURE && k.mode() != Kugutsu.NOBORU) hitosuji(d, k.getPosition(d.partial()), in);
        });
        for (int i : KuriWaza.HAYA_KAWARU) at(b, c, KuriWaza.HAYA, i, late, () -> {
            KuriButai.uchi(c, Hinoki.at(0, 3.4, 8), 1.4F);
            if (b.mine()) FxScreen.shake(0.25F, 5);
        });
        at(b, c, KuriWaza.HAYA, KuriWaza.HAYA_MIRU, late, () -> b.sound("yasha.kuri.ki_oo", 0.8F, 1.2F));
    }

    private static void hitosuji(FxDraw d, Vec3 p, float in) {
        double y = Hinoki.standing() ? Math.max(0, p.y - Hinoki.at(0, 0, 0).y) : 0;
        Vec3 at = p.add(0, -y + 0.09, 0);
        // 灯の柱は下ほど広い。上へ行くほど細く、闇へ消える
        d.at(at).cylinder(SASHI.erode(0.18F).alpha(0.17F * in), 1.15F, 0.42F, 9);
        d.at(at).ring(SASHI.copy().uvA(1, 1).edge(0, 0.6F).erode(0.05F).alpha(0.75F * in), 0, 1.2F);
    }

    private static void hayaCuts(Butai b0, CutList l, int n) {
        KuriButai b = (KuriButai) b0;
        Vec3 o = b.who.foe() == null ? b.who.position() : b.who.foe().position();
        // 袖を翻す。煙が立つ
        l.cut(27).from(() -> b.at(-1.6, 1.0, 2.6)).to(() -> b.at(-1.2, 1.1, 2.1)).look(() -> b.at(0, 1.3, 0)).fov(0.0F, -0.10F).roll(-4, 1).free();
        // 真上から。五つの灯の輪に、五人
        l.cut(n - 27).from(CutList.at(o.add(1.2, 10.5, 3.2))).to(CutList.at(o.add(-0.8, 8.8, 4.0))).look(CutList.at(o.add(0, 0.6, 0))).fov(0.16F, 0.08F).roll(10, 0).wipe(Sakuga.Wipe.KIRI, 6, 0xEDE6F0).free();
        l.gaze(2, 10, () -> b.at(0, 1.4, 0), 0.8F).gaze(24, 8, null, 0).out(8);
    }

    // ------------------------------------------------------------ 奈落

    /** 板が震え、赤い光が隙間から立ち、落ちる */
    private static void naraku(FxContext c) {
        int mask = Butaiita.join(c.param(0, 0), c.param(1, 0)), wait = Math.round(c.param(2, 20)), aku = Math.round(c.param(3, 10));
        boolean last = c.param(4, 0) > 0.5F;
        Hinoki.naraku(c.pos, mask, wait, aku);
        NkSounds.play(c.level, c.pos, "yasha.kuri.furue", 0.9F, last ? 0.8F : 1);
        c.after(wait, () -> {
            NkSounds.play(c.level, c.pos, "yasha.kuri.naraku", 1.2F, last ? 0.84F : c.rand(0.96F, 1.06F));
            FxScreen.shake(last ? 0.9F : 0.5F, last ? 12 : 7, c.pos, 24);
            for (int i = 0; i < Butaiita.N * Butaiita.N; i++) if (Butaiita.open(mask, i)) {
                Vec3 p = Butaiita.middle(c.pos, i);
                c.emit("dust_kick").ramp(KuriButai.HOKORI).matte().at(p.add(0, 0.2, 0)).box(1.3F, 0.1F, 1.3F).upward(24).speed(0.08F, 0.26F).drag(0.88F).life(10, 22).size(0.3F, 0.7F).playSpeed().burst(3);
                c.emit("fire_ember").ramp(KuriButai.SHU).glow(1).bloom(0.7F).at(p.add(0, -0.8, 0)).box(1.2F, 0.3F, 1.2F).upward(16).speed(0.10F, 0.34F).gravity(-0.001F).drag(0.96F).turbulence(0.01F, 0.6F).life(16, 38).size(0.02F, 0.05F).playSpeed().burst(last ? 9 : 5);
                if (i % 3 == 0) KuriButai.chiru(c, p, 1.2F, 0.8F, 6);
            }
            if (last) FxScreen.flash(0xFF5A2A, 0.22F, 7);
        });
        c.after(wait + aku, () -> NkSounds.play(c.level, c.pos, "yasha.kuri.ita_modori", 0.8F, 1));
    }

    private static void naraCuts(Butai b0, CutList l, int n) {
        KuriButai b = (KuriButai) b0;
        l.cut(22).from(() -> b.at(1.5, 1.3, 2.4)).to(() -> b.at(1.1, 1.4, 1.9)).look(() -> b.at(0, 1.5, 0)).fov(-0.02F, -0.14F).roll(5, 1).free();
        // 床すれすれ。板の隙間から赤い光が漏れる
        l.cut(n - 22).from(() -> b.at(-2.4, 0.22, 3.4)).to(() -> b.at(-1.9, 0.30, 2.7)).look(() -> b.at(0, 0.5, 0)).lookTo(() -> b.at(0, 0.9, 0)).fov(0.16F, 0.06F).roll(-9, -3).wipe(Sakuga.Wipe.SUMI, 6, 0x1C0406).free();
        l.gaze(2, 10, () -> b.at(0, 1.4, 0), 0.8F).gaze(22, 8, () -> b.at(0, 0, 1), 0.7F).gaze(n - 8, 8, null, 0).out(8);
    }
}
