package dev.kiso.ninkai.client.yasha.tetsu;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import dev.kiso.ninkai.entity.yasha.tetsu.Hashi;
import dev.kiso.ninkai.entity.yasha.tetsu.TetsuWaza;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 鉄心の大技の絵。当たる場所と時は、みなサーバーと同じ式から解く。
 * 色の約束: 月の白=伏せる・外へ逃げる・見るだけ 朱=跳ぶ・退く・いま当たる。
 */
final class TetsuWazaFx {
    private static final Vec3 UP = Akari.UP;

    private TetsuWazaFx() {}

    static void register() {
        FxRegistry.register("yasha/tetsu/gachi_mae", TetsuWazaFx::gachiMae);
        FxRegistry.register("yasha/tetsu/gachirin", TetsuWazaFx::gachirin);
        FxRegistry.register("yasha/tetsu/wari_kage", TetsuWazaFx::wariKage);
        FxRegistry.register("yasha/tetsu/hashiwari", TetsuWazaFx::hashiwari);
        FxRegistry.register("yasha/tetsu/hoshi", TetsuWazaFx::hoshi);
        FxRegistry.register("yasha/tetsu/ja_mae", TetsuWazaFx::jaMae);
        FxRegistry.register("yasha/tetsu/ja", TetsuWazaFx::ja);
        FxRegistry.register("yasha/tetsu/karami", TetsuWazaFx::karami);
        FxRegistry.register("yasha/tetsu/seki_mae", TetsuWazaFx::sekiMae);
        FxRegistry.register("yasha/tetsu/sekidome", TetsuWazaFx::sekidome);
        FxRegistry.register("yasha/tetsu/seki_tomaru", TetsuWazaFx::sekiTomaru);
        FxRegistry.register("yasha/tetsu/nari_mae", TetsuWazaFx::nariMae);
        FxRegistry.register("yasha/tetsu/hashinari", TetsuWazaFx::hashinari);
        FxRegistry.register("yasha/tetsu/nerai", TetsuWazaFx::nerai);
        FxRegistry.register("yasha/tetsu/nerai_tome", TetsuWazaFx::neraiTome);
        FxRegistry.register("yasha/tetsu/ya", TetsuWazaFx::ya);
        FxRegistry.register("yasha/tetsu/ya_sasaru", TetsuWazaFx::yaSasaru);
        FxRegistry.register("yasha/tetsu/tsuki_modoru", TetsuWazaFx::tsukiModoru);
        FxRegistry.register("yasha/tetsu/shichinin", TetsuWazaFx::shichinin);
        FxRegistry.register("yasha/tetsu/shichinin_owari", TetsuWazaFx::shichininOwari);
        FxRegistry.register("yasha/tetsu/kaeri", TetsuWazaFx::kaeri);
        FxRegistry.register("yasha/tetsu/kudakeru", TetsuWazaFx::kudakeru);
        FxRegistry.register("yasha/tetsu/sen_tame", TetsuWazaFx::senTame);
        FxRegistry.register("yasha/tetsu/sengan", TetsuWazaFx::sengan);
        FxRegistry.register("yasha/tetsu/awaseru", TetsuWazaFx::awaseru);
        FxRegistry.register("yasha/tetsu/keta", TetsuWazaFx::keta);
        FxRegistry.register("yasha/tetsu/keta_utsu", TetsuWazaFx::ketaUtsu);
        FxRegistry.register("yasha/tetsu/keta_mae", TetsuWazaFx::ketaMae);
        FxRegistry.register("yasha/tetsu/keta_korogaru", TetsuWazaFx::ketaKorogaru);
    }

    /** その芸の間だけ。芸が変わっていれば true */
    private static boolean yame(FxContext c, int... waza) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return false;
        for (int w : waza) if (b.now() == w) return false;
        return true;
    }

    private static void yure(FxContext c, float k, int ticks, Vec3 at) {
        TetsuButai b = TetsuButai.of(c);
        if (b != null) b.yure(k, ticks, at);
    }

    /** 川の水しぶき。橋の欄干の外から上がる */
    static void shibuki(FxContext c, Vec3 at, float k) {
        c.emit("water_spray").ramp(Akari.TSUKI).glow(0.35F).lit(0.6F).at(at).ring(0.7F * k, 0.6F).upward(14).speed(0.10F * k, 0.34F * k).gravity(0.026F).drag(0.96F).life(18, 34).size(0.5F * k, 1.3F * k).alpha(0.8F, Curve.HOLD_FADE).playSpeed().burst(Math.round(8 * k));
        c.emit("water_droplet").ramp(Akari.TSUKI).glow(0.5F).at(at).ring(0.6F * k, 0.6F).upward(24).speed(0.14F * k, 0.46F * k).gravity(0.034F).drag(0.98F).life(22, 44).size(0.03F, 0.10F).streak(1.2F).pickFrame().burst(Math.round(16 * k));
    }

    // ------------------------------------------------------------ 月輪薙ぎ

    private static final double TAKAI = 1.62, HIKUI = 0.30;

    /** 前触れ: 輪の来る高さに、細い輪。低ければ朱で足元に、高ければ白で頭の高さに */
    private static void gachiMae(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean hi = c.param(0, 0) > 0;
        int n = Math.round(c.param(1, 15));
        FxRamp r = hi ? Akari.TSUKI : Akari.SHU;
        Akari.sound(c, e.position(), hi ? "gachi_taka" : "gachi_hiku", 0.9F, 1);
        c.draw(n, (d, t, a) -> {
            Vec3 o = TetsuFx.yuka(e.getPosition(d.partial()));
            double y = hi ? TAKAI : HIKUI;
            for (int i = 0; i < 3; i++) {
                float u = Mth.frac(t * 1.6F + i / 3F);
                TetsuFx.wa(d, o.add(0, y, 0), 2.0F + 5.0F * u, 0.035F + 0.02F * u, Akari.obi(r, Mth.sin(u * Mth.PI) * CoreCurve.clamp(t * 3)));
            }
            // 薙刀の先に、光が満ちる
            Vec3 s = Emono.saki(e, d.partial());
            d.billboard(FxStyle.glow().ramp(r).heat(1.2F).glow(1).bloom(0.7F).alpha(0.8F * t).soft(0), s, 0.3F + 0.7F * t, 0);
            d.billboard(FxStyle.flare().ramp(r).heat(1.3F).glow(1).bloom(0.7F).alpha(t).soft(0), s, 0.9F * t, a * 5);
        });
    }

    /** 広がる月の輪。半径は 1.4 + 速さ * 経過 */
    private static void gachirin(FxContext c) {
        boolean hi = c.param(0, 0) > 0;
        float v = c.param(1, 0.92F), saki = c.param(2, 15);
        Vec3 g = TetsuFx.yuka(c.pos), o = g.add(0, hi ? TAKAI : HIKUI, 0);
        FxRamp r = hi ? Akari.TSUKI : Akari.SHU;
        int n = Mth.ceil((saki - 1.4F) / v);
        float from = c.rand(0, 360);
        if (!hi) Ohashi.wa(g, 1.2F, v, saki, 0.34F);
        Ohashi.nami(g, 0.7F);
        c.draw(n + 6, (d, t, a) -> {
            float q = 1.4F + Math.min(n, a) * v, gone = CoreCurve.clamp((a - n + 3) / 9F), in = CoreCurve.clamp(a / 2F);
            // 刃: 外の縁が鋭く、内へ尾を引く
            d.at(o).rotY(from + a * 9).ring(Akari.ha(r).uvA(Math.max(3, Math.round(q * 1.1F)), 1).heat(1.05F).edge(0.0F, 0.18F).alpha(0.85F * in * (1 - gone)).erode(0.12F + 0.8F * gone), Math.max(0.2F, q - 1.5F * in), q);
            d.at(o).ring(Akari.obi(r, in * (1 - gone)).heat(1.5F), q - 0.12F, q + 0.05F);
            d.at(o.add(0, -0.05, 0)).ring(Akari.obi(r, 0.5F * in * (1 - gone)), q - 0.05F, q + 0.20F);
            // 三日月が三つ、輪の上を追いかける
            for (int i = 0; i < 3; i++) {
                float k = (from + i * 120 + a * 13) * Mth.DEG_TO_RAD;
                Akari.mikazuki(d, FxStyle.strip().ramp(r).heat(1.5F).glow(1).bloom(1).edge(0.1F, 0.42F).alpha(in * (1 - gone)).soft(0), o.add(0, 0.02, 0), new Vec3(Mth.cos(k), 0, Mth.sin(k)), q - 0.10F, 0.16F + 0.012F * q, 62, 0);
            }
            // 影が、橋の面で届く先を教える
            if (hi) TetsuFx.wa(d, g.add(0, 0.02, 0), q, 0.22F, FxStyle.tile("noise").ramp(Akari.KURO).glow(0).lit(0).alpha(0.5F * (1 - gone)).edge(0, 0.45F).uvA(6, 1).soft(0));
        });
        c.every(n, i -> {
            float q = 1.4F + i * v;
            c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.7F).at(o).ring(q, 0.03F).outward().speed(0.04F, 0.16F).drag(0.9F).gravity(0.004F).life(7, 16).size(0.012F, 0.032F).streak(1.8F).burst(5 + Math.round(q * 1.2F));
        });
        yure(c, 0.22F, 6, g);
    }

    // ------------------------------------------------------------ 橋割り

    /** 割れる筋。細い影の裂け目が、先まで走ってから開く */
    private static void wariKage(FxContext c) {
        int n = Math.round(c.param(0, 11));
        float saki = c.param(1, 24), haba = c.param(2, 1.5F);
        Vec3 g = TetsuFx.yuka(c.pos), f = c.dir;
        c.draw(n, (d, t, a) -> {
            float run = CoreCurve.out(CoreCurve.clamp(t * 1.8F)) * saki;
            d.at(g.add(f.scale(run / 2))).face(f).floor(FxStyle.tile("noise").ramp(Akari.SHU).glow(0.5F).alpha(0.20F + 0.22F * t).uvA(8, 1).edge(0.02F, 0.10F).soft(0), haba, run / 2 + 0.01F);
            for (int q = -1; q <= 1; q += 2) {
                Vec3 s = g.add(-f.z * haba * q, 0.02, f.x * haba * q);
                kawa(d, s, s.add(f.scale(run)), 0.05F, Akari.obi(Akari.SHU, 0.95F));
            }
            kawa(d, g.add(0, 0.02, 0), g.add(f.scale(run)).add(0, 0.02, 0), 0.10F * t, Akari.obi(Akari.TSUKI, t));
        });
    }

    /** 面に寝かせた、まっすぐな帯 */
    static void kawa(FxDraw d, Vec3 a, Vec3 b, float w, FxStyle s) {
        Vec3 f = b.subtract(a);
        double l = f.length();
        if (l < 0.05) return;
        d.at(a.add(f.scale(0.5))).face(f.scale(1 / l)).floor(s, w, (float) l / 2);
    }

    /** 橋が、筋になって跳ね上がる */
    private static void hashiwari(FxContext c) {
        float v = c.param(0, 1.35F), saki = c.param(1, 24), haba = c.param(2, 1.5F);
        Vec3 g = TetsuFx.yuka(c.pos), f = c.dir, r = Hashi.migi(f);
        Ohashi.suji(g, f, v, saki, haba);
        Ohashi.pika(g, 0xC8DAFF, 2.2F, 14);
        TetsuFx.shougeki(c, g, 2.8F, 1.6F);
        int n = Mth.ceil(saki / v);
        // 裂け目から、下の川の月明かりが噴く
        c.draw(n + 26, (d, t, a) -> {
            float run = Math.min(saki, a * v), gone = CoreCurve.clamp((a - n - 2) / 22F);
            kawa(d, g.add(0, 0.05, 0), g.add(f.scale(run)).add(0, 0.05, 0), 0.34F * (1 - gone), FxStyle.tile("fude", "noise").ramp(Akari.TSUKI).heat(1.35F).glow(1).bloom(0.9F).uvA(run * 0.2F, 1).uvB(3, 1).edge(0.02F, 0.35F).erode(0.1F + 0.9F * gone).soft(0));
            // 波頭の、光の幕
            for (int i = 0; i < 7; i++) {
                float s = run - i * 1.25F;
                if (s < 0.2F || a > n + 3) continue;
                float h = (2.6F - 0.32F * i) * CoreCurve.clamp(a / 3F), k = (1 - i / 7F) * CoreCurve.clamp((n + 3 - a) / 4F);
                d.at(g.add(f.scale(s))).face(f).move(0, h / 2, 0).quad(FxStyle.tile("flame", "noise").ramp(Akari.TSUKI).glow(0.9F).bloom(0.4F).uvA(1.4F, 1).uvB(1, 1).scrollA(0, -0.10F).edge(0.18F, 0.30F).erode(0.32F + 0.05F * i).alpha(0.75F * k).soft(0.3F), haba, h / 2);
            }
        });
        c.every(n, i -> {
            Vec3 p = g.add(f.scale(i * v));
            Akari.koppa(c, p, 0.7F, UP, 1.25F, 9);
            Akari.hokori(c, p, 0.8F, 0.04F, 0.14F, 0.9F).burst(4);
            if (i % 2 == 0) shibuki(c, p.add(r.scale((i % 4 == 0 ? 1 : -1) * 0.4)), 0.7F);
            if (i % 4 == 0) yure(c, 0.30F, 5, p);
            Ohashi.pika(p, 0xBFD2FF, 1.0F, 10);
        });
        yure(c, 0.8F, 10, g);
    }

    // ------------------------------------------------------------ 星縫い

    private static final class Hokuto7 {
        final Vec3[] at = new Vec3[7];
        final boolean[] kie = new boolean[7];
        final float[] kieAt = new float[7];
        FxNode node;
        int n;
    }

    @Nullable private static Hokuto7 hokuto;

    /** 突いた先に、星が一つ点る。弾けば、その星だけがほどける。七つ目で北斗になる */
    private static void hoshi(FxContext c) {
        int i = Math.round(c.param(0, 0));
        boolean haji = c.param(1, 0) > 0;
        Vec3 p = Hashi.hoshi(i, c.pos, c.dir);
        Entity e = c.entity();
        Vec3 h = e == null ? p.subtract(c.dir.scale(3)) : Emono.saki(e, 1);
        boolean hitori = yame(c, TetsuWaza.HOSHINUI);
        // 穂先から星まで、一本の針
        c.draw(6, (d, t, a) -> {
            d.beam(FxStyle.strip().ramp(Akari.TSUKI).heat(1.5F).glow(1).bloom(1).edge(0.35F, 0.42F).alpha(1 - t).soft(0), h.subtract(c.dir.scale(1.6)), p, 0.16F * (1 - t));
            d.billboard(FxStyle.flare().ramp(Akari.TSUKI).heat(1.4F).glow(1).bloom(1).alpha(1 - t).soft(0), p, 1.5F * (1 - 0.5F * t), 0);
        });
        c.emit(FxStyle.spark().ramp(Akari.TSUKI)).glow(1).bloom(0.8F).at(p).sphere(0.1F).dir(c.dir, 40).speed(0.1F, 0.4F).drag(0.88F).life(7, 15).size(0.012F, 0.03F).streak(2.4F).burst(haji ? 26 : 12);
        if (haji) Akari.hibana(c, p, UP, 1.1F, 18);
        if (hitori) return;
        if (i == 0 || hokuto == null || hokuto.node != null && !hokuto.node.alive()) {
            hokuto = new Hokuto7();
            Hokuto7 k = hokuto;
            k.node = c.draw(-1, (d, t, a) -> kaku(k, d, a));
            c.after(TetsuWaza.NUI[6] - TetsuWaza.NUI[Math.min(i, 6)] + 44, () -> k.node.kill());
        }
        hokuto.at[i] = p;
        hokuto.kie[i] = haji;
        hokuto.kieAt[i] = hokuto.node.age;
        hokuto.n = Math.max(hokuto.n, i + 1);
        Akari.sound(c, p, haji ? "hoshi_kie" : "hoshi", 0.8F, (float) Math.pow(2, new int[] {0, 2, 4, 7, 9, 12, 16}[i] / 12.0));
        if (i != 6) return;
        // 縫い終わり
        c.after(3, () -> {
            for (int k = 0; k < 7; k++) if (hokuto.at[k] != null && !hokuto.kie[k]) Akari.tsubu(c, Akari.TSUKI, hokuto.at[k], 0.1F, 0.03F, 0.12F).burst(12);
            yure(c, 0.3F, 6, p);
        });
    }

    private static void kaku(Hokuto7 k, FxDraw d, float a) {
        float ato = k.n >= 7 ? a - k.kieAt[6] : 0, all = k.n < 7 ? 1 : ato < 14 ? 1.5F - 0.5F * ato / 14 : CoreCurve.clamp((40 - ato) / 26F);
        for (int i = 0; i < k.n; i++) {
            if (k.at[i] == null) continue;
            float age = a - k.kieAt[i], on = k.kie[i] ? CoreCurve.clamp(1 - age / 7F) : 1, iki = 0.85F + 0.15F * Mth.sin(a * 0.3F + i * 1.7F);
            if (on > 0) {
                d.billboard(FxStyle.glow().ramp(Akari.TSUKI).heat(1.2F).glow(1).bloom(0.6F).alpha(0.7F * on * Math.min(1, all)).soft(0), k.at[i], 0.42F * iki, 0);
                d.billboard(FxStyle.flare().ramp(Akari.TSUKI).heat(1.5F).glow(1).bloom(1).alpha(on * Math.min(1, all)).soft(0), k.at[i], (0.42F + (i == 6 ? 0.12F : 0)) * iki * all, 0);
            }
            if (i == 0 || k.at[i - 1] == null) continue;
            boolean tsunagu = !k.kie[i] && !k.kie[i - 1];
            float in = CoreCurve.out(CoreCurve.clamp(age / 4F)), al = (tsunagu ? 0.95F : 0.25F * CoreCurve.clamp(1 - age / 9F)) * Math.min(1, all);
            if (al > 0.01F) d.beam(FxStyle.strip().ramp(Akari.TSUKI).heat(1.1F).glow(1).bloom(0.5F).edge(0.06F, 0.42F).alpha(al).soft(0), k.at[i - 1], k.at[i - 1].lerp(k.at[i], in), 0.035F * all);
        }
    }

    // ------------------------------------------------------------ 蛇絡み

    /** 頭の上で回る分銅と、床を這う細い筋。筋の先が、いまの狙い */
    private static void jaMae(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Entity to = c.targetEntity();
        int n = Math.round(c.param(0, 17));
        TetsuFx.te(e).tobasu(n);
        FxRamp r = Akari.NANA[3];
        c.draw(n, (d, t, a) -> {
            float p = d.partial(), s = e.getBbHeight() / 1.8F, q = a * 1.35F, w = (1.2F + 0.7F * t) * s;
            Vec3 h = Emono.hone(e, "hand_l", p), k = h.add(0, 0.3 * s, 0), m = k.add(Mth.cos(q) * w, 0.1 * Mth.sin(q * 2), Mth.sin(q) * w);
            Akari.kusari(d, h, m, 0.03F, 0.13F * s, Akari.tetsu());
            d.at(m).face(m.subtract(h));
            Akari.FUNDOU.draw(d, s, Akari.FUNDOU.plain().lit(0.9F).glow(0.05F).solid(true));
            d.at(k).ring(Akari.obi(r, 0.35F + 0.3F * t), w - 0.10F * s, w + 0.06F * s);
            if (to == null) return;
            Vec3 g = TetsuFx.yuka(e.getPosition(p)), f = to.getPosition(p).subtract(e.getPosition(p)).multiply(1, 0, 1).normalize();
            hebi(d, g.add(f.scale(1.2)), f, (float) (TetsuWaza.JA_SAKI - 1.2) * CoreCurve.out(t), 0.34F, a * 0.5F, 0.07F, Akari.obi(Akari.SHU, 0.95F), 0);
        });
    }

    /** うねる線。床の筋にも、宙の鎖の蛇にも */
    private static void hebi(FxDraw d, Vec3 a, Vec3 f, float len, float amp, float phase, float w, FxStyle s, float sag) {
        if (len < 0.2F) return;
        d.ribbon(s, hebi(a, f, len, amp, phase, w, sag));
    }

    private static FxPath hebi(Vec3 a, Vec3 f, float len, float amp, float phase, float w, float sag) {
        FxPath p = new FxPath();
        Vec3 r = Hashi.migi(f);
        int n = Math.max(8, Math.round(len * 3));
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, k = Math.min(1, u * 5) * Math.min(1, (1 - u) * 4), z = Mth.sin(u * len * 0.95F - phase) * amp * k;
            p.add(a.x + f.x * len * u + r.x * z, a.y - sag * 4 * u * (1 - u) + 0.35F * amp * Mth.cos(u * len * 0.8F - phase) * k * (sag == 0 ? 0 : 1), a.z + f.z * len * u + r.z * z, w, 1);
        }
        return p;
    }

    /** 放たれた分銅が蛇になって走る。三 tick で届き、手繰られて戻る */
    private static void ja(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        float saki = c.param(0, 15);
        Vec3 f = c.dir, o = c.pos;
        FxRamp r = Akari.NANA[3];
        TetsuFx.te(e).tobasu(18);
        c.draw(18, (d, t, a) -> {
            float p = d.partial(), s = e.getBbHeight() / 1.8F, go = CoreCurve.clamp(a / 2.4F), back = CoreCurve.smooth(CoreCurve.clamp((a - 5) / 12F)), len = saki * go * (1 - back);
            Vec3 h = Emono.hone(e, "hand_l", p), a0 = h.lerp(o.add(f.scale(0.6)), 0.5);
            if (len < 0.4F) return;
            float al = CoreCurve.clamp((9 - a) / 6F);
            FxPath k = hebi(a0, f, len, 0.62F + 0.2F * back, a * 1.4F, 0.05F, 0.35F * back);
            d.chain(Akari.tetsu(), k, 0.13F * s);
            // 鎖に重なる、光の蛇
            for (int i = 0; i < k.size(); i++) {
                float u = i / (float) (k.size() - 1);
                k.weight(i, 0.25F * Mth.sin(Math.min(1, u * 1.6F) * Mth.HALF_PI) * (u > 0.93F ? 0.75F : 1), 0.95F * al);
            }
            d.ribbon(FxStyle.tile("scales", "noise").ramp(r).heat(0.9F).glow(0.8F).bloom(0.4F).uvA(len * 0.8F, 1).uvB(2, 1).scrollA(-0.05F, 0).edge(0.04F, 0.22F).erode(0.16F + 0.4F * (1 - al)).soft(0), k);
            Vec3 m = k.point(k.size() - 1);
            d.at(m).face(f);
            Akari.FUNDOU.draw(d, 1.15F * s, Akari.FUNDOU.plain().lit(0.9F).glow(0.1F).solid(true));
            // 開いた口: 上顎と下顎、牙
            Vec3 yoko = new Vec3(-f.z, 0, f.x), ne = m.subtract(f.scale(0.75));
            for (int q = -1; q <= 1; q += 2) {
                float hiraku = 0.34F * go * (1 - back);
                Vec3 naka = m.add(f.scale(0.05)).add(0, q * (0.16 + 0.3 * hiraku), 0), saki2 = m.add(f.scale(0.75)).add(0, q * (0.10 + hiraku), 0);
                FxPath ago = new FxPath();
                ago.add(ne.x, ne.y, ne.z, 0.20F, 0.9F * al).add(naka.x, naka.y, naka.z, 0.30F, al).add(saki2.x, saki2.y, saki2.z, 0.03F, al);
                d.ribbon(FxStyle.tile("scales", "noise").ramp(r).heat(1.1F).glow(0.9F).bloom(0.5F).uvA(1.2F, 1).uvB(1, 1).edge(0.02F, 0.18F).soft(0), ago);
                for (int z = -1; z <= 1; z += 2) {
                    Vec3 g0 = saki2.subtract(f.scale(0.16)).add(yoko.scale(0.08 * z));
                    FxPath kiba = new FxPath();
                    kiba.add(g0.x, g0.y, g0.z, 0.035F, al).add(g0.x, g0.y - q * 0.22, g0.z, 0.002F, al);
                    d.ribbon(Akari.obi(Akari.SHIRO, al), kiba);
                }
            }
            // 蛇の目
            for (int q = -1; q <= 1; q += 2) d.billboard(FxStyle.glow().ramp(r).heat(1.5F).glow(1).bloom(0.8F).alpha(al).soft(0), m.add(-f.z * 0.16 * q, 0.12, f.x * 0.16 * q), 0.12F, 0);
        });
        c.after(3, () -> {
            Vec3 m = o.add(f.scale(saki));
            Akari.tsubu(c, r, m, 0.2F, 0.03F, 0.12F).burst(16);
        });
        yure(c, 0.18F, 5, o);
    }

    /** 絡んだ鎖。体に三巻き、手元まで張る */
    private static void karami(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Entity v = c.targetEntity();
        if (v == null) return;
        int n = Math.round(c.param(0, 16));
        TetsuFx.te(e).tobasu(n + 4);
        Akari.sound(c, v.position(), "kusari_karamu", 1, 1);
        c.draw(n + 4, (d, t, a) -> {
            float p = d.partial(), gone = CoreCurve.clamp((a - n) / 4F), shimeru = 0.62F - 0.16F * CoreCurve.clamp(a / 4F);
            Vec3 o = v.getPosition(p), h = Emono.hone(e, "hand_l", p);
            FxPath q = new FxPath();
            for (int i = 0; i <= 44; i++) {
                float u = i / 44F, k = u * Mth.TWO_PI * 3 + 0.6F, w = v.getBbWidth() * shimeru + 0.10F + 0.5F * gone;
                q.add(o.x + Mth.cos(k) * w, o.y + v.getBbHeight() * (0.28 + 0.42 * u) - 0.8 * gone, o.z + Mth.sin(k) * w, 0.05F, 1);
            }
            d.chain(Akari.tetsu(), q, 0.15F);
            Akari.kusari(d, q.point(44), h, 0.10F + 0.6F * gone, 0.17F, Akari.tetsu());
        });
        Akari.hibana(c, v.position().add(0, 1.1, 0), UP, 0.9F, 18);
    }

    // ------------------------------------------------------------ 関止め

    /** 立ちはだかる関。胸から上を塞ぐ光の竹矢来で、足元だけが空いている */
    private static void seki(FxDraw d, Vec3 o, Vec3 f, float haba, float on, float a, float shiro) {
        Vec3 r = Hashi.migi(f);
        FxRamp q = Akari.NANA[4];
        double y0 = 1.02, y1 = 2.55, saki = 0.42;
        FxStyle ko = FxStyle.strip().ramp(q).heat(1.0F).glow(1).bloom(0.5F).edge(0.02F, 0.40F).alpha(on).soft(0);
        // 斜めに組んだ竹。先は尖って、上へ抜ける
        int n = Math.max(1, Math.round(haba * 0.92F));
        double w = haba / (double) n, kata = w * 1.55;
        for (int i = -n; i <= n; i++) for (int k = -1; k <= 1; k += 2) {
            double x0 = w * i - k * kata / 2, x1 = w * i + k * kata / 2, dx = (x1 - x0) / (y1 - y0);
            if (Math.max(Math.abs(x0), Math.abs(x1)) > haba + 0.35) continue;
            Vec3 z = f.scale(0.05 * k);
            FxPath p = new FxPath();
            Vec3 p0 = o.add(r.scale(x0 - dx * 0.10)).add(z).add(0, y0 - 0.10, 0), p1 = o.add(r.scale(x1 + dx * saki * 0.7)).add(z).add(0, y1 + saki * 0.7, 0), p2 = o.add(r.scale(x1 + dx * saki)).add(z).add(0, y1 + saki, 0);
            p.add(p0.x, p0.y, p0.z, 0.055F, 1).add(p1.x, p1.y, p1.z, 0.055F, 1).add(p2.x, p2.y, p2.z, 0.004F, 1);
            d.ribbon(ko, p);
        }
        // 横木二本と、結び目
        for (double y : new double[] {y0 + 0.22, y1 - 0.18}) {
            d.beam(ko, o.add(r.scale(-haba)).add(0, y, 0), o.add(r.scale(haba)).add(0, y, 0), 0.085F);
            for (int i = -n; i < n; i++) d.billboard(FxStyle.glow().ramp(q).heat(1.4F).glow(1).bloom(0.4F).alpha(on).soft(0), o.add(r.scale(w * (i + 0.5))).add(0, y, 0), 0.14F, 0);
        }
        d.at(o.add(0, (y0 + y1) / 2, 0)).face(f).quad(FxStyle.tile("noise").ramp(q).glow(0.7F).bloom(0.2F).uvA(haba * 0.6F, 1).uvB(3, 1).scrollB(0.02F, 0.05F).edge(0.02F, 0.12F).alpha(0.16F * on + 0.22F * shiro).soft(0), haba, (float) (y1 - y0) / 2);
        // 床に落ちる、関の影。下は空いている
        kawa(d, o.add(r.scale(-haba)), o.add(r.scale(haba)), 0.10F, Akari.obi(Akari.TSUKI, 0.45F * on));
    }

    private static void sekiMae(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 14));
        float len = c.param(1, 28);
        Vec3 f = c.dir, r = Hashi.migi(f), g = TetsuFx.yuka(c.pos);
        Akari.sound(c, c.pos, "seki", 1, 1);
        c.draw(n, (d, t, a) -> {
            float in = CoreCurve.out(CoreCurve.clamp(t * 1.4F));
            seki(d, g.add(f.scale(2.0)), f, (float) Hashi.HABA * in, 0.8F, a, 0);
            // 床の矢羽: 押してくる向き。低く滑る線
            for (int i = 0; i < 7; i++) {
                float h = Mth.frac(t * 0.8F + i / 7F), al = Mth.sin(h * Mth.PI) * in;
                Vec3 p = g.add(f.scale(3 + (len - 4) * h));
                for (int q = -2; q <= 2; q++) {
                    Vec3 k = p.add(r.scale(q * 4.4));
                    FxPath y = new FxPath();
                    Vec3 a0 = k.subtract(f.scale(0.7)).add(r.scale(0.8)), b0 = k.subtract(f.scale(0.7)).subtract(r.scale(0.8));
                    y.add(a0.x, a0.y, a0.z, 0.05F, al).add(k.x, k.y, k.z, 0.09F, al).add(b0.x, b0.y, b0.z, 0.05F, al);
                    d.ribbon(Akari.obi(Akari.SHU, 0.9F), y);
                }
            }
        });
    }

    /** 押してくる。板が関の下で波打つ */
    private static void sekidome(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 25));
        Vec3 f = c.dir, r = Hashi.migi(f);
        c.draw(n + 5, (d, t, a) -> {
            float gone = CoreCurve.clamp((a - n) / 5F);
            Vec3 o = TetsuFx.yuka(e.getPosition(d.partial())).add(f.scale(2.0 + 0.6 * gone));
            // 欄干から欄干まで、真ん中は橋の軸に合わせる
            Vec3 m = Ohashi.standing() ? o.subtract(r.scale(Hashi.yoko(o, Ohashi.home, f))) : o;
            seki(d, m, f, (float) Hashi.HABA * (1 + 0.1F * gone), 1 - gone, a, Mth.sin(a * 0.9F) * 0.5F + 0.5F);
        });
        c.every(n, i -> {
            Vec3 o = e.position().add(f.scale(2.0)), m = Ohashi.standing() ? o.subtract(r.scale(Hashi.yoko(o, Ohashi.home, f))) : o;
            for (int q = 0; q < 3; q++) {
                Vec3 p = m.add(r.scale(c.rand(-10.5F, 10.5F)));
                if (q == 0) Ohashi.nami(p, 0.4F);
                Akari.hokori(c, TetsuFx.yuka(p), 0.3F, 0.03F, 0.10F, 0.7F).inherit(f.scale(0.16)).burst(2);
            }
            c.emit(FxStyle.strip()).ramp(Akari.NANA[4]).glow(0.8F).bloom(0.3F).at(m.add(0, 1.8, 0)).box(Math.abs((float) r.x) * 10.5F + 0.3F, 0.9F, Math.abs((float) r.z) * 10.5F + 0.3F).dir(f.scale(-1), 6).speed(0.1F, 0.3F).life(5, 10).size(0.012F, 0.024F).streak(8).alpha(0.8F, Curve.BELL).burst(8);
            if (i % 5 == 0) yure(c, 0.16F, 5, m);
        });
    }

    private static void sekiTomaru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean last = c.param(0, 0) > 0;
        Vec3 f = c.dir, g = TetsuFx.yuka(e.position().add(f.scale(2.4)));
        TetsuFx.shougeki(c, g, last ? 3.0F : 2.0F, last ? 1.3F : 0.8F);
        if (!last) return;
        Ohashi.waru(g, 1.2F, 0.8F, 120);
        Akari.koppa(c, g.add(0, 0.4, 0), 0.5F, f.add(0, 1, 0), 1.4F, 36);
        yure(c, 0.5F, 9, g);
    }

    // ------------------------------------------------------------ 橋鳴り

    /** 落ちる所。白い輪の中だけが静か。輪へ向かって、床の線が集まる */
    private static void nariMae(FxContext c) {
        int n = Math.round(c.param(0, 21));
        float r = c.param(1, 3.4F);
        Vec3 g = TetsuFx.yuka(c.pos);
        c.draw(n + 26, (d, t, a) -> {
            float u = CoreCurve.clamp(a / n), gone = CoreCurve.clamp((a - n - 18) / 8F), on = CoreCurve.clamp(a / 5F) * (1 - gone);
            // 影と、懐
            if (a < n) d.at(g).discFlat(FxStyle.tile("noise").ramp(Akari.KURO).glow(0).lit(0).alpha(0.55F * u).edge(0, 0.4F).uvA(2, 1).soft(0), r * (0.2F + 0.5F * u));
            d.at(g.add(0, 0.02, 0)).discFlat(TetsuFx.men(Akari.TSUKI, 0.16F * on), r);
            TetsuFx.wa(d, g.add(0, 0.03, 0), r, 0.08F, Akari.obi(Akari.TSUKI, on));
            TetsuFx.wa(d, g.add(0, 0.03, 0), r - 0.28F, 0.025F, Akari.obi(Akari.TSUKI, 0.7F * on));
            if (a >= n) return;
            for (int i = 0; i < 12; i++) {
                float k = i * Mth.TWO_PI / 12 + 0.2F, h = Mth.frac(a * 0.055F + (i % 3) / 3F), q = r + 5.5F * (1 - h);
                Vec3 p = g.add(Mth.cos(k) * q, 0.04, Mth.sin(k) * q), v = new Vec3(-Mth.cos(k), 0, -Mth.sin(k));
                kawa(d, p, p.add(v.scale(0.9)), 0.05F, Akari.obi(Akari.TSUKI, Mth.sin(h * Mth.PI) * on).edge(0.4F, 0.42F));
            }
            // 外は、これから鳴る
            TetsuFx.wa(d, g.add(0, 0.02, 0), r + 0.5F + 3.5F * u, 0.10F, Akari.obi(Akari.SHU, 0.8F * u));
        });
    }

    /** 橋がひと叩きで鳴る。板が壁になって走る */
    private static void hashinari(FxContext c) {
        float r = c.param(0, 3.4F), v = c.param(1, 1), saki = c.param(2, 19);
        Vec3 g = TetsuFx.yuka(c.pos);
        Ohashi.wa(g, r, v, saki, 2.7F);
        Ohashi.pika(g, 0xFFD8B0, 1.8F, 12);
        TetsuFx.shougeki(c, g, r * 0.8F, 1.7F);
        int n = Mth.ceil((saki - r) / v);
        c.draw(n + 4, (d, t, a) -> {
            float q = r + a * v, k = CoreCurve.clamp((n + 4 - a) / 6F);
            // 壁の頭の光と、音の輪
            d.at(g).wave(FxStyle.tile("flame", "noise").ramp(Akari.SHU).heat(0.9F).glow(0.9F).bloom(0.4F).uvA(Math.round(q * 1.2F), 1).uvB(4, 1).scrollA(0, -0.08F).edge(0, 0.45F).erode(0.42F).alpha(0.55F * k).soft(0.3F), q + 0.2F, 0.6F, 3.1F);
            TetsuFx.wa(d, g.add(0, 0.05, 0), q + 0.5F, 0.22F, Akari.obi(Akari.SHU, 0.9F * k));
            for (int i = 1; i < 4; i++) TetsuFx.wa(d, g.add(0, 0.05, 0), Math.max(r, q - 1.5F * i), 0.05F, Akari.obi(Akari.TSUKI, 0.5F * k * (1 - i / 4F)));
        });
        c.every(n, i -> {
            float q = r + i * v;
            c.emit("dust_kick").ramp(Akari.HOKORI).matte().at(g.add(0, 0.2, 0)).ring(q, 0.05F).outward().lift(0.05F).speed(0.03F, 0.10F).drag(0.88F).life(12, 24).size(0.4F, 0.9F).alpha(0.7F, Curve.HOLD_FADE).playSpeed().burst(5 + Math.round(q * 0.5F));
            for (int k = 0; k < 2; k++) {
                float w = c.rand(0, Mth.TWO_PI);
                Akari.koppa(c, g.add(Mth.cos(w) * q, 0.4, Mth.sin(w) * q), 0.3F, UP, 1.0F, 4);
            }
            if (i % 4 == 1) {
                double s = Math.sqrt(Math.max(0, q * q - Math.pow(Hashi.HABA - Math.abs(Ohashi.standing() ? Ohashi.s(g) : 0), 2)));
                if (s > 0 && Ohashi.standing()) for (int k = -1; k <= 1; k += 2) shibuki(c, Ohashi.at((Ohashi.s(g) > 0 ? 1 : -1) * (Hashi.HABA + 1.2), -0.5, Ohashi.d(g) + k * s), 1.1F);
            }
        });
        yure(c, 0.95F, 12, g);
        TetsuButai b = TetsuButai.of(c);
        if (b != null && b.mine()) FxScreen.radialBlur(0.25F, 8);
    }

    // ------------------------------------------------------------ 月落とし

    /** 天から落ちる月明かりの筋。上は細く、下は輪の広さ */
    private static void suji(FxDraw d, Vec3 g, float r, FxRamp q, float al, float a) {
        // 裾の薄れる所は、橋の下に隠す
        d.at(g.add(0, -5, 0)).cylinder(FxStyle.tile("noise").ramp(q).glow(0.9F).bloom(0.25F).uvA(3, 1).uvB(5, 1).scrollB(0.004F, 0.01F).edge(0, 0.46F).alpha(0.34F * al).soft(0.4F), r * 1.1F, r * 0.55F, 20);
        d.beam(FxStyle.strip().ramp(q).glow(1).bloom(0.3F).edge(0.35F, 0.45F).alpha(0.40F * al).soft(0), g, g.add(0, 17, 0), r * 0.5F);
    }

    /** 狙いが追っている。白い筋が足元を離れない */
    private static void nerai(FxContext c) {
        Entity v = c.targetEntity();
        if (v == null) return;
        int n = Math.round(c.param(0, 13));
        c.draw(n, (d, t, a) -> {
            Vec3 g = TetsuFx.yuka(v.getPosition(d.partial()));
            float in = CoreCurve.clamp(a / 4F);
            suji(d, g, 1.15F, Akari.TSUKI, in, a);
            for (int i = 0; i < 2; i++) TetsuFx.wa(d, g.add(0, 0.03, 0), 1.3F + 0.5F * i - 0.2F * t, 0.035F, Akari.obi(Akari.TSUKI, 0.8F * in));
            // 四つの爪が、締まってゆく
            for (int i = 0; i < 4; i++) {
                float k = i * Mth.HALF_PI + a * 0.05F, q = 2.6F - 1.0F * t;
                Vec3 p = g.add(Mth.cos(k) * q, 0.03, Mth.sin(k) * q);
                kawa(d, p, p.add(-Mth.cos(k) * 0.7, 0, -Mth.sin(k) * 0.7), 0.05F, Akari.obi(Akari.TSUKI, in).edge(0.3F, 0.42F));
            }
        });
        // 引く手元から、狙いへ細い線
        Entity e = c.entity();
        if (e != null) c.draw(n, (d, t, a) -> d.beam(FxStyle.strip().ramp(Akari.TSUKI).glow(1).bloom(0.2F).edge(0.05F, 0.45F).alpha(0.22F + 0.2F * t).soft(0), Emono.hone(e, "hand_r", d.partial()), TetsuFx.yuka(v.getPosition(d.partial())), 0.03F));
    }

    /** 狙いが止まった。筋が朱に変わり、輪が閉じきった時に刺さる */
    private static void neraiTome(FxContext c) {
        int n = Math.round(c.param(0, 14));
        float r = c.param(1, 2.1F);
        Vec3 g = TetsuFx.yuka(c.pos);
        c.draw(n, (d, t, a) -> {
            suji(d, g, r * 0.7F, Akari.SHU, 1, a);
            d.at(g.add(0, 0.02, 0)).discFlat(TetsuFx.men(Akari.SHU, 0.14F + 0.20F * t), r);
            TetsuFx.wa(d, g.add(0, 0.03, 0), r, 0.07F, Akari.obi(Akari.SHU, 0.95F));
            TetsuFx.wa(d, g.add(0, 0.04, 0), r * (2.0F - t), 0.05F, Akari.obi(Akari.TSUKI, 0.4F + 0.6F * t));
        });
    }

    private static void ya(FxContext c) {
        int n = Math.max(1, Math.round(c.param(0, 3)));
        Vec3 a0 = c.pos, to = TetsuFx.yuka(c.target), f = to.subtract(a0).normalize();
        float far = (float) a0.distanceTo(to);
        TetsuFx.ya(c, a0, f, far, far / n, 1.35F, Akari.TSUKI);
    }

    /** 刺さる。矢はしばらく橋に残る */
    private static void yaSasaru(FxContext c) {
        float r = c.param(1, 2.1F);
        int i = Math.round(c.param(0, 0));
        Vec3 g = TetsuFx.yuka(c.pos), f = c.dir.scale(0.8).add(0, -0.62, 0).normalize();
        TetsuFx.shougeki(c, g, r, 1.15F);
        Ohashi.waru(g, 0.8F, 0.5F, 110);
        Ohashi.pika(g, 0xD0E0FF, 2.4F, 16);
        Akari.koppa(c, g, 0.3F, UP, 1.2F, 20);
        Akari.sound(c, g, "sasaru", 1.1F, 0.9F);
        c.draw(130, (d, t, a) -> {
            float yure = a < 16 ? 7 * Mth.sin(a * 1.7F) * (1 - a / 16) : 0;
            d.at(g.add(f.scale(-0.75))).face(f).rotX(yure).rotZ(i * 40);
            Akari.YA.draw(d, 1.7F, Akari.YA.plain().lit(0.9F).glow(0.08F).alpha(CoreCurve.clamp((130 - a) / 16F)).solid(true));
            if (a < 26) d.beam(FxStyle.strip().ramp(Akari.TSUKI).heat(1.2F).glow(1).bloom(0.6F).edge(0.3F, 0.45F).alpha(0.8F * (1 - a / 26)).soft(0), g, g.subtract(f.scale(6)), 0.12F);
        });
        c.light(FxAnchor.at(g.add(0, 1, 0)), 8, 0xC8DAFF, 1.6F, 12);
        yure(c, 0.4F, 7, g);
    }

    /** 月へ一矢。割れて、光が川へこぼれ、闇になる。{@link TetsuButai#move} から */
    static void otosu(TetsuButai b, FxContext c, int late) {
        if (late > 60) {
            Tsuki.ware(1);
            b.yami(true, 10);
            return;
        }
        int hanatsu = 64 - late, ataru = hanatsu + 9;
        c.after(hanatsu, () -> {
            Vec3 a0 = Emono.hone(b.who, "hand_r", 1);
            c.draw(16, (d, t, a) -> {
                Vec3 m = Tsuki.soko(96);
                float u = CoreCurve.clamp(a / 9F), q = CoreCurve.clamp((a - 9) / 7F);
                Vec3 h = a0.lerp(m, u * u * (3 - 2 * u) * 0.4 + u * 0.6), k = a0.lerp(m, Math.max(0, u - 0.28));
                d.beam(FxStyle.strip().ramp(Akari.TSUKI).heat(1.5F).glow(1).bloom(1).edge(0.35F, 0.42F).alpha(1 - q).soft(0), k, h, 0.12F + 1.1F * u);
                d.billboard(FxStyle.glow().ramp(Akari.TSUKI).heat(1.4F).glow(1).bloom(1).alpha(1 - q).soft(0), h, 0.4F + 3.0F * u, 0);
            });
        });
        c.after(ataru, () -> {
            if (b.mine()) {
                Stage.hush(5);
                FxScreen.flash(0xE8F0FF, 0.35F, 6);
            }
            Tsuki.ware(1);
            b.sound("yasha.tetsu.tsuki_ware", 1.2F, 1);
            double r = Tsuki.soko(1, 96);
            c.draw(14, (d, t, a) -> {
                Vec3 m = Tsuki.soko(96);
                d.billboard(FxStyle.spokes(13, 0.12F, 0.8F).ramp(Akari.TSUKI).heat(1.4F).glow(1).bloom(1).turn(0.3F).alpha(1 - t).soft(0), m, (float) r * (1.4F + 1.2F * CoreCurve.out(t)), 0);
                d.billboard(FxStyle.ring(0.9F, 0.05F).ramp(Akari.TSUKI).glow(1).bloom(0.6F).alpha(1 - t).soft(0), m, (float) r * (1 + 2.0F * CoreCurve.out(t)), 0);
            });
        });
        // 欠けた光が、滝になって川へ
        c.after(ataru + 5, () -> {
            Vec3 f = Tsuki.hou(), x = new Vec3(-f.z, 0, f.x);
            double r = Tsuki.soko(1, 96);
            b.sound("yasha.tetsu.tsuki_ochiru", 1.1F, 1);
            for (int i = 0; i < 34; i++) {
                double a = Akari.hash(i) * Math.PI * 2, q = Math.sqrt(Akari.hash(i + 40)) * r * 0.9;
                Vec3 p = x.scale(Math.cos(a) * q).add(0, Math.sin(a) * q, 0);
                int de = Math.round(16 * Akari.hash(i + 80));
                float sz = 0.5F + 1.5F * Akari.hash(i + 120), sp = Akari.hash(i + 160) * 60 - 30;
                c.draw(de, 58, (d, t, u) -> {
                    Vec3 o = Tsuki.soko(96).add(p).add(0, -0.030 * u * u * 0.5, 0);
                    if (o.y < b.who.getY() - 8) return;
                    d.billboard(FxStyle.sprite("hari_kakera").ramp(Akari.TSUKI).heat(1.2F).glow(1).bloom(0.6F).frameAt(Akari.hash((int) sp)).alpha(CoreCurve.clamp((1 - t) * 3)).soft(0), o, sz, sp + u * sp * 0.2F);
                    d.beam(FxStyle.strip().ramp(Akari.TSUKI).glow(1).bloom(0.4F).edge(0.4F, 0.45F).alpha(0.6F * (1 - t)).soft(0), o, o.add(0, 1.5 + 0.10 * u, 0), 0.10F * sz);
                });
            }
            b.yami(true, 24);
        });
    }

    private static void tsukiModoru(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return;
        b.sound("yasha.tetsu.tsuki_modoru", 1, 1);
        b.yami(false, 30);
    }

    // ------------------------------------------------------------ 七人懸かり

    /** 折れた七つに、月の光が継がれる。その傍らに、持ち主が一人ずつ立つ */
    private static void shichinin(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return;
        // 並んだ順に灯る
        int[] jun = {3, 2, 4, 1, 5, 0, 6};
        for (int i = 0; i < 7; i++) {
            int k = jun[i], at = 22 + 9 * i;
            c.after(at, () -> {
                if (yame(c, TetsuWaza.SHICHININ)) return;
                b.kazari.hitori(k, true);
                Vec3 p = Kazari.yasumu(k);
                FxRamp r = Akari.NANA[k];
                Akari.sound(c, p, "hito", 0.9F, (float) Math.pow(2, new int[] {0, 3, 5, 7, 10, 12, 15}[k] / 12.0));
                Ohashi.pika(p, Akari.IRO[k], 1.6F, 26);
                Ohashi.nami(p, 0.3F);
                c.draw(26, (d, t, a) -> {
                    float in = CoreCurve.out(CoreCurve.clamp(a / 6F)), gone = CoreCurve.clamp((a - 10) / 16F);
                    d.beam(FxStyle.strip().ramp(r).glow(1).bloom(0.5F).edge(0.4F, 0.45F).alpha(0.8F * (1 - gone)).soft(0), p.add(0, 0.1, 0), p.add(0, 1 + 7.5 * in, 0), 0.5F * (1 - 0.6F * gone));
                    TetsuFx.wa(d, TetsuFx.yuka(p).add(0, 0.02, 0), 0.4F + 1.3F * in, 0.05F, Akari.obi(r, 1 - gone));
                });
                c.emit(FxStyle.spark().ramp(r)).glow(1).bloom(0.7F).at(p.add(0, 0.2, 0)).ring(0.5F, 0.6F).upward(12).speed(0.03F, 0.11F).drag(0.96F).life(26, 54).size(0.014F, 0.04F).alpha(Curve.BELL).burst(20);
            });
        }
        // 七筋の光が、鉄心の掌へ
        c.draw(96, 26, (d, t, a) -> {
            Vec3 h = Emono.hone(b.who, "hand_r", d.partial()).lerp(Emono.hone(b.who, "hand_l", d.partial()), 0.5);
            float in = CoreCurve.clamp(a / 10F), gone = CoreCurve.clamp((a - 18) / 8F);
            for (int i = 0; i < 7; i++) {
                Vec3 p = Kazari.yasumu(i).add(0, 1.6, 0);
                FxPath q = new FxPath();
                for (int j = 0; j <= 18; j++) {
                    float u = j / 18F * in;
                    Vec3 o = p.lerp(h, u);
                    q.add(o.x, o.y + 4.2 * u * (1 - u) + 0.14 * Mth.sin(u * 12 - a * 0.5F + i), o.z, 0.055F * (1 - 0.5F * u), 0.95F * (1 - gone));
                }
                d.ribbon(Akari.obi(Akari.NANA[i], 1), q);
            }
            d.billboard(FxStyle.glow().ramp(Akari.TSUKI).heat(1.2F).glow(1).bloom(0.8F).alpha(in * (1 - gone)).soft(0), h, 1.2F * in, 0);
        });
    }

    private static void shichininOwari(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return;
        boolean ok = c.param(0, 0) >= 5;
        b.kazari.hito(ok ? 127 : 0);
        for (int i = 0; i < 7; i++) {
            int k = i;
            c.after(4 + 3 * i, () -> Akari.tsubu(c, Akari.NANA[k], Kazari.yasumu(k).add(0, 1, 0), 0.5F, 0.02F, 0.08F).upward(20).burst(16));
        }
        if (ok) c.after(70, () -> b.kazari.hito(0));
    }

    /** 持ち主が、鉄心の肩に重なって跳ぶ。打つ時は、一人と一人が同じ形になる */
    private static void kaeri(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (b == null) return;
        int i = Math.min(6, Math.round(c.param(0, 0))), n = Math.round(c.param(2, 27));
        boolean hi = c.param(3, 0) > 0;
        Vec3 from = Kazari.yasumu(i).add(0, 0.9, 0);
        FxRamp r = Akari.NANA[i];
        b.kazari.hitori(i, false);
        // 影が、立っていた所から一筋に走る
        c.draw(n + 14, (d, t, a) -> {
            float p = d.partial(), u = CoreCurve.smooth(CoreCurve.clamp(a / 9F)), uchi = CoreCurve.clamp((a - n + 5) / 4F), gone = CoreCurve.clamp((a - n - 5) / 9F);
            Vec3 f = b.forward(), rr = new Vec3(-f.z, 0, f.x), o = b.feet().add(rr.scale(-1.35)).add(f.scale(-0.7 + 1.1 * uchi)), at = from.subtract(0, 0.9, 0).lerp(o, u).add(0, 2.6 * u * (1 - u), 0);
            Akari.hito(d, i, a < n - 3 ? Akari.TATSU : Akari.UTSU, at, f, Kazari.SE[i] * 1.32F, 0.80F * CoreCurve.clamp(a / 3F) * (1 - gone), 0.02F + gone * 0.9F);
            if (a < 10) {
                Vec3 k = from.lerp(o.add(0, 1.1, 0), Math.max(0, u - 0.35F));
                d.beam(FxStyle.strip().ramp(r).glow(1).bloom(0.5F).edge(0.45F, 0.45F).alpha(0.8F * (1 - a / 10)).soft(0), k, at.add(0, 1.1, 0), 0.34F);
            }
        });
        Akari.tsubu(c, r, from, 0.4F, 0.03F, 0.12F).burst(20);
        Ohashi.pika(c.pos, Akari.IRO[i], 1.4F, n);
        if (i == 0) c.after(9, () -> gachiMae(b.fx(b.who.position(), UP).with(b.who.position(), UP, 1), b, hi));
    }

    private static void gachiMae(FxContext c, TetsuButai b, boolean hi) {
        FxRamp r = hi ? Akari.TSUKI : Akari.SHU;
        c.draw(18, (d, t, a) -> {
            Vec3 o = TetsuFx.yuka(b.feet()).add(0, hi ? TAKAI : HIKUI, 0);
            for (int i = 0; i < 3; i++) {
                float u = Mth.frac(t * 1.8F + i / 3F);
                TetsuFx.wa(d, o, 2.0F + 4.5F * u, 0.045F, Akari.obi(r, Mth.sin(u * Mth.PI)));
            }
        });
    }

    /** 継いだ得物が、一打で砕ける。1=正しく応えられた */
    private static void kudakeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int i = Math.min(6, Math.round(c.param(0, 0)));
        boolean ok = c.param(1, 0) > 0;
        FxRamp r = Akari.NANA[i];
        Vec3 h = Emono.hone(e, "hand_r", 1), s = Emono.saki(e, 1);
        for (int k = 0; k < 6; k++) {
            Vec3 p = h.lerp(s, k / 5.0);
            c.emit("hari_kakera").ramp(r).heat(1.2F).glow(1).bloom(0.7F).at(p).sphere(0.12F).outward().speed(0.04F, 0.18F).gravity(0.008F).drag(0.95F).life(18, 40).size(0.05F, 0.17F).tumble().spin(-18, 18).pickFrame().alpha(Curve.HOLD_FADE).burst(ok ? 7 : 4);
            Akari.tsubu(c, r, p, 0.15F, 0.02F, 0.10F).burst(ok ? 8 : 4);
        }
        c.draw(9, (d, t, a) -> d.beam(FxStyle.strip().ramp(r).heat(1.4F).glow(1).bloom(1).edge(0.15F, 0.42F).alpha(1 - t).soft(0), h, s, 0.30F * (1 - t)));
        c.light(FxAnchor.at(s), 8, Akari.IRO[i], 1.8F, 9);
        if (!ok) return;
        // 応えられた者は、頭を下げて、昇ってゆく
        Vec3 o = e.position().add(0, 0.4, 0);
        c.draw(34, (d, t, a) -> d.beam(FxStyle.strip().ramp(r).glow(1).bloom(0.4F).edge(0.45F, 0.45F).alpha(0.6F * Mth.sin(t * Mth.PI)).soft(0), o.add(0, 6 * t, 0), o.add(0, 2.5 + 9 * t, 0), 0.22F));
    }

    // ------------------------------------------------------------ 千貫

    /** 風が、拳へ吸い込まれていく。拳の輪が白く閉じる間だけ、刃を合わせられる */
    private static void senTame(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 28)), au = Math.round(c.param(1, 18));
        c.draw(n, (d, t, a) -> {
            Vec3 h = Emono.hone(e, "hand_r", d.partial());
            for (int i = 0; i < 14; i++) {
                float k = Mth.frac(a * 0.065F + Akari.hash(i)), q = Akari.hash(i + 20) * Mth.TWO_PI, y = Akari.hash(i + 40) * 2 - 1, l = 4.6F * (1 - k);
                Vec3 v = new Vec3(Mth.cos(q) * Mth.sqrt(1 - y * y), y * 0.7, Mth.sin(q) * Mth.sqrt(1 - y * y));
                d.beam(FxStyle.strip().ramp(Akari.SHIRO).glow(0.7F).bloom(0.2F).edge(0.4F, 0.45F).alpha(0.75F * Mth.sin(k * Mth.PI) * CoreCurve.clamp(t * 3)).soft(0), h.add(v.scale(l)), h.add(v.scale(l + 0.9)), 0.03F);
            }
            d.warpLens(h, 0.8F + 0.9F * t, -0.35F * t);
            float w = CoreCurve.clamp((a - au) / Math.max(1, n - au));
            if (a < au) d.billboard(FxStyle.ring(0.9F, 0.05F).ramp(Akari.SHU).glow(1).bloom(0.4F).alpha(0.8F * t).soft(0), h, 2.4F - 1.0F * a / au, 0);
            else {
                // いま
                d.billboard(FxStyle.ring(0.88F, 0.07F).ramp(Akari.TSUKI).heat(1.4F).glow(1).bloom(1).alpha(0.95F).soft(0), h, 1.45F - 0.95F * w, 0);
                d.billboard(FxStyle.flare().ramp(Akari.TSUKI).heat(1.4F).glow(1).bloom(1).alpha(0.9F).soft(0), h, 0.8F + 0.8F * w, a * 12);
            }
        });
        c.every(n, i -> {
            if (i % 5 == 0) Ohashi.nami(e.position(), 0.25F + 0.02F * i);
            c.emit("dust_kick").ramp(Akari.HOKORI).matte().at(TetsuFx.yuka(e.position()).add(0, 0.12, 0)).ring(4.6F, 0.3F).inward().speed(0.10F, 0.18F).drag(0.97F).life(14, 22).size(0.2F, 0.45F).alpha(0.6F, Curve.BELL).playSpeed().burst(2);
        });
        c.after(au, () -> Akari.sound(c, e.position(), "sengan_ima", 0.9F, 1));
    }

    /** ただの一突き。橋の端まで風が抜け、川が割れる */
    private static void sengan(FxContext c) {
        Entity e = c.entity();
        float saki = c.param(0, 24), haba = c.param(1, 2.6F);
        Vec3 f = c.dir, r = Hashi.migi(f), g = TetsuFx.yuka(c.pos), o = g.add(0, 1.7, 0);
        Akari.sound(c, o, "sengan", 1.3F, 1);
        Ohashi.suji(g.add(f.scale(1.5)), f, 4.2F, saki, haba);
        Ohashi.nami(g, 1.8F);
        c.draw(20, (d, t, a) -> {
            float run = Math.min(saki, a * 5.5F), gone = CoreCurve.clamp((a - 4) / 15F);
            for (int i = 0; i < 6; i++) {
                float q = run - i * 3.4F;
                if (q < 0.8F) continue;
                float k = 0.7F + 0.10F * q;
                d.at(o.add(f.scale(q))).face(f).rotX(90).ring(Akari.ha(Akari.SHIRO).uvA(5, 1).glow(0.7F).bloom(0.3F).alpha(0.9F * (1 - gone)).erode(0.15F + 0.75F * gone), k * 0.62F, k * (1.05F + 0.5F * t));
            }
            // 芯の、白い一本
            d.beam(FxStyle.tile("wind", "noise").ramp(Akari.SHIRO).heat(1.2F).glow(0.9F).bloom(0.4F).uvA(3, 1).uvB(2, 1).scrollA(-0.3F, 0).edge(0.05F, 0.4F).erode(0.1F + 0.85F * gone).soft(0), o, o.add(f.scale(run)), 1.1F + 0.5F * t);
            d.warpRing(o.add(f.scale(Math.min(run, 6))), 4 + 6 * t, 0.8F, 0.2F, 0.8F * (1 - t));
        });
        for (int i = 0; i < 7; i++) {
            int k = i;
            c.after(1 + i, () -> {
                Vec3 p = g.add(f.scale(2 + 3.3 * k));
                Akari.hokori(c, p, 1.0F, 0.05F, 0.2F, 1.1F).inherit(f.scale(0.35)).burst(7);
                Akari.koppa(c, p, 1.0F, f.add(0, 0.5, 0), 1.4F, 8);
                if (Ohashi.standing()) for (int q = -1; q <= 1; q += 2) shibuki(c, Ohashi.at(q * (Hashi.HABA + 1.3), -0.5, Ohashi.d(p)), 1.3F);
            });
        }
        c.emit(FxStyle.strip()).ramp(Akari.SHIRO).glow(0.7F).at(o).box(1.4F, 1.0F, 1.4F).dir(f, 5).speed(0.9F, 2.2F).drag(0.93F).life(7, 14).size(0.016F, 0.03F).streak(6).alpha(0.8F, Curve.HOLD_FADE).burst(60);
        yure(c, 1.0F, 12, g);
        TetsuButai b = TetsuButai.of(c);
        if (b != null && b.mine()) {
            FxScreen.radialBlur(0.5F, 9);
            FxScreen.impact(2, false);
        }
    }

    /** 拳と刃が噛み合った。一瞬だけ、橋じゅうの音が消える */
    private static void awaseru(FxContext c) {
        Vec3 at = c.pos, g = TetsuFx.yuka(at);
        TetsuButai b = TetsuButai.of(c);
        if (b != null && b.mine()) {
            Stage.hush(4);
            FxScreen.impact(4, true);
            FxScreen.chroma(0.7F, 9);
        }
        c.draw(18, (d, t, a) -> {
            float q = CoreCurve.out(t);
            d.billboard(FxStyle.spokes(15, 0.10F, 0.8F).ramp(Akari.TSUKI).heat(1.5F).glow(1).bloom(1).turn(0.4F).alpha(1 - t).soft(0), at, 2.2F + 3.2F * q, 0);
            d.billboard(FxStyle.glow().ramp(Akari.TSUKI).heat(1.5F).glow(1).bloom(1).alpha(1 - t).soft(0), at, 2.6F, 0);
            for (int i = 0; i < 3; i++) d.at(at).face(c.dir).rotX(90).rotZ(i * 30).ring(Akari.obi(Akari.TSUKI, 1 - t), (1.2F + 1.3F * i) * q, (1.45F + 1.35F * i) * q);
            d.warpRing(at, 7 * q, 0.85F, 0.15F, 1 - t);
        });
        Akari.hibana(c, at, UP, 1.7F, 80);
        Ohashi.wa(g, 0.6F, 1.3F, 11, 0.8F);
        Ohashi.pika(g, 0xE0EAFF, 3, 16);
        c.light(FxAnchor.at(at), 14, 0xE0EAFF, 3, 14);
        yure(c, 0.9F, 12, at);
    }

    // ------------------------------------------------------------ 橋桁

    private static final int NUKU = 30;

    /** 抱えた大木。手の骨に付いて動く */
    private static void keta(FxContext c) {
        TetsuButai b = TetsuButai.of(c);
        if (!(c.entity() instanceof LivingEntity e) || b == null) return;
        int n = Math.round(c.param(0, 152));
        Vec3 f = Vec3.directionFromRotation(0, e.yBodyRot), g = TetsuFx.yuka(e.position());
        c.every(NUKU, i -> {
            if (i % 6 == 3) Ohashi.nami(e.position().add(f.scale(1.4)), 0.3F + 0.02F * i);
            if (i > 8) Akari.koppa(c, g.add(f.scale(1.6)), 0.7F, UP, 0.5F, 3);
        });
        c.after(NUKU, () -> {
            if (yame(c, TetsuWaza.KETA)) return;
            Ohashi.nuku(g.add(f.scale(1.0)), f, (float) Hashi.KETA - 1, 190);
            TetsuFx.shougeki(c, g.add(f.scale(1.6)), 3, 1.5F);
            for (int i = 0; i < 6; i++) Akari.koppa(c, g.add(f.scale(1 + 1.5 * i)), 0.6F, UP, 1.6F, 14);
            for (int i = 0; i < 3; i++) shibuki(c, g.add(f.scale(2 + 2.6 * i)), 1.0F);
            b.yure(0.8F, 14, g);
        });
        // 振る時だけ、先の軌跡
        dev.kiso.ninkai.client.fx.stage.BrushTrail fude = new dev.kiso.ninkai.client.fx.stage.BrushTrail(Akari.TSUKI, 8);
        fude.layer(0).heat(0.35F).glow(0.3F).alpha(0.6F);
        fude.layer(1).heat(0.8F).glow(0.7F);
        fude.layer(2).glow(1);
        Vec3[] was = {null};
        float[] wasT = {0};
        c.draw(NUKU, n - NUKU, (d, t, a) -> {
            if (yame(c, TetsuWaza.KETA)) return;
            float p = d.partial(), in = CoreCurve.clamp(a / 9F);
            Vec3[] k = katagu(e, p);
            Vec3 at = k[0].add(0, -2.2 * (1 - in), 0);
            d.at(at).face(k[1]).rotZ(20);
            Akari.KETA.draw(d, 1, Akari.KETA.plain().lit(0.9F).glow(0.04F).solid(true));
            Vec3 s = at.add(k[1].scale(Hashi.KETA));
            float dt = a - wasT[0];
            if (was[0] != null && dt > 0.01F && dt < 3) {
                if (s.distanceTo(was[0]) / dt > 1.2) fude.add(d.time(), s.subtract(k[1].scale(1.3)), k[1], 1.4F);
                else fude.lift();
            }
            if (dt != 0) {
                was[0] = s;
                wasT[0] = a;
            }
            fude.draw(d);
        });
    }

    /** 握りの場所と、大木の向き */
    private static Vec3[] katagu(Entity e, float p) {
        return new Vec3[] {Emono.hone(e, "item_r", p), Emono.muki(e, p)};
    }

    /** 真っ向から打ち下ろした */
    private static void ketaUtsu(FxContext c) {
        float len = c.param(0, 9.5F);
        Vec3 f = c.dir, r = Hashi.migi(f), g = TetsuFx.yuka(c.pos);
        Akari.sound(c, g, "keta_utsu", 1.3F, 1);
        for (float q = 2; q < len; q += 1.6F) {
            Vec3 p = g.add(f.scale(q));
            Ohashi.waru(p, 0.9F, 0.55F, 130);
            Akari.koppa(c, p, 0.6F, UP, 1.5F, 12);
            Akari.hokori(c, p, 0.7F, 0.06F, 0.22F, 1.1F).burst(6);
            shibuki(c, p, 0.9F);
        }
        Ohashi.nami(g.add(f.scale(5)), 2.0F);
        Ohashi.pika(g.add(f.scale(5)), 0xD0E0FF, 2.4F, 14);
        c.draw(16, (d, t, a) -> {
            float q = CoreCurve.out(t);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 o = g.add(r.scale(s * (0.7 + 2.6 * q))).add(0, 0.05, 0);
                kawa(d, o.add(f.scale(1)), o.add(f.scale(len + 0.5)), 0.30F * (1 - t), Akari.ha(Akari.TSUKI).uvA(3, 1).alpha(1 - t).erode(0.1F + 0.8F * t));
            }
        });
        yure(c, 1.0F, 13, g);
        TetsuButai b = TetsuButai.of(c);
        if (b != null && b.mine()) FxScreen.impact(2, false);
    }

    /** 一回しの前触れ: 桁の届く輪が、朱く膝の高さに。桁の来る所から、右回りに光が走る */
    private static void ketaMae(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int n = Math.round(c.param(0, 16)), mawaru = Math.round(c.param(1, 14));
        float len = c.param(2, 9.5F);
        Vec3 f = c.dir;
        c.draw(n + mawaru, (d, t, a) -> {
            Vec3 g = TetsuFx.yuka(e.getPosition(d.partial()));
            float in = CoreCurve.clamp(a / 5F), gone = CoreCurve.clamp((a - n - mawaru + 4) / 4F), u = CoreCurve.clamp((a - n) / mawaru);
            d.at(g.add(0, 0.02, 0)).discFlat(TetsuFx.men(Akari.SHU, 0.10F * in * (1 - gone)), len);
            TetsuFx.wa(d, g.add(0, 0.4, 0), len, 0.06F, Akari.obi(Akari.SHU, 0.95F * in * (1 - gone)));
            TetsuFx.wa(d, g.add(0, 0.03, 0), len * CoreCurve.clamp(a / n), 0.05F, Akari.obi(Akari.TSUKI, 0.7F * (1 - gone)));
            Vec3 k = TetsuWaza.kakudo(f, a < n ? 0 : u);
            kawa(d, g.add(k.scale(1.4)).add(0, 0.05, 0), g.add(k.scale(len)).add(0, 0.05, 0), 0.10F, Akari.obi(Akari.SHU, in * (1 - gone)));
        });
        c.every(n + mawaru, i -> {
            if (i < n) return;
            Vec3 k = TetsuWaza.kakudo(f, (i - n + 0.5F) / mawaru), g = TetsuFx.yuka(e.position());
            for (int q = 0; q < 3; q++) Akari.hokori(c, g.add(k.scale(4 + 2.4 * q)), 0.4F, 0.05F, 0.14F, 0.9F).inherit(Hashi.migi(k).scale(0.3)).burst(2);
            Ohashi.nami(g.add(k.scale(7)), 0.6F);
        });
    }

    /** 転がってくる大木。向きと直に寝て、板を鳴らして進み、橋の先で川へ落ちる */
    private static void ketaKorogaru(FxContext c) {
        float v = c.param(0, 0.8F), saki = c.param(1, 24), len = c.param(2, 9.5F);
        Vec3 f = c.dir, r = Hashi.migi(f), g = TetsuFx.yuka(c.pos);
        int n = Mth.ceil(saki / v);
        float hw = 0.62F;
        TetsuFx.shougeki(c, g.add(f.scale(0.6)), 2.6F, 1.3F);
        Akari.sound(c, g, "keta_korogaru", 1.2F, 1);
        c.draw(n + 14, (d, t, a) -> {
            float run = a * v, u = CoreCurve.clamp((a - n) / 14F), hane = a < 8 ? 0.55F * Mth.sin(a / 8 * Mth.PI) : 0.05F * Math.abs(Mth.sin(a * 0.9F));
            Vec3 o = g.add(f.scale(run)).add(0, hw + hane - 5 * u * u, 0);
            // 模型は握りが原点。長さの半ばを、転がる線の真ん中に
            d.at(o.add(r.scale(-(len / 2 - 0.4)))).face(r).rotZ(-run / hw * Mth.RAD_TO_DEG * 0.8F);
            Akari.KETA.draw(d, 1, Akari.KETA.plain().lit(0.9F).glow(0.04F).alpha(1 - u).solid(true));
            if (a < n) {
                Vec3 k = g.add(f.scale(run + 1.6)).add(0, 0.03, 0);
                kawa(d, k.subtract(r.scale(len / 2)), k.add(r.scale(len / 2)), 0.08F, Akari.obi(Akari.SHU, 0.9F));
            }
        });
        c.every(n, i -> {
            Vec3 p = g.add(f.scale(i * v));
            for (int q = -1; q <= 1; q++) {
                if ((i + q) % 2 == 0) Ohashi.nami(p.add(r.scale(q * 3.4)), 0.45F);
                Akari.hokori(c, p.add(r.scale(q * 3.0)), 0.6F, 0.03F, 0.10F, 0.8F).burst(1);
            }
            if (i % 6 == 0) yure(c, 0.22F, 5, p);
        });
        c.after(n + 10, () -> {
            Vec3 p = g.add(f.scale(n * v + 1));
            for (int i = -2; i <= 2; i++) shibuki(c, p.add(r.scale(i * 2)).add(0, -0.6, 0), 1.4F);
        });
    }
}
