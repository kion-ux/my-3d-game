package dev.kiso.ninkai.client.yasha.daishou;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import dev.kiso.ninkai.entity.yasha.daishou.Hyoushi;
import dev.kiso.ninkai.entity.yasha.daishou.Jidaiko;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 地太鼓の絵。境内に張られた一枚の皮、木の胴、拍を先に見せる鋲の輪、最後に破れる穴 */
final class JidaiFx {
    private static final float R = (float) Jidaiko.HIRO, TAKASA = 0.13F;
    /** 皮: 焦げた縁から、撥で磨かれた真ん中へ */
    private static final FxRamp KAWA = FxRamp.stops(0F, 0x3E2614, 0.14F, 0x7A5430, 0.35F, 0x9C713F, 0.60F, 0xB28850, 0.85F, 0xC69E66, 1F, 0xDCBB88), KI = FxRamp.stops(0F, 0x140A06, 0.35F, 0x341C10, 0.65F, 0x5C3420, 0.9F, 0x8A5632, 1F, 0xB98450);
    private static final FxStyle HADA = FxStyle.tile("noise", "noise").ramp(KAWA).glow(0).bloom(0).lit(0.3F).uvA(13, 5).uvB(22, 9).soft(0).solid(true), SUMI = FxStyle.tile("fude", "noise").ramp(FxRamp.stops(0F, 0x0C0604, 0.6F, 0x24120A, 1F, 0x4A2A18)).glow(0).bloom(0).lit(0.4F).uvA(3, 1).uvB(4, 1).edge(0, 0.10F).soft(0);
    private static final FxStyle DOU = FxStyle.tile("fude", "noise").ramp(KI).glow(0.08F).bloom(0).lit(0.75F).uvA(9, 2).uvB(30, 1).soft(0).solid(true), BYOU = FxStyle.tile("noise").ramp(DaiButai.TETSU).glow(0).bloom(0).lit(1).solid(true), AKARI = FxStyle.tile("noise").ramp(DaiButai.HIKU).heat(1.4F).glow(0.9F).bloom(0.7F).solid(true);
    private static final FxStyle ANA = FxStyle.tile("noise").ramp(DaiButai.YAMI).glow(0).bloom(0).edge(0, 0.22F).soft(0), MEKURE = FxStyle.tile("flow", "noise").ramp(KAWA).glow(0.10F).bloom(0).lit(0.6F).uvA(1, 1.5F).uvB(2, 2).soft(0).solid(true);

    private record Uchi(Vec3 at, float born, float power) {}

    /** 一枚の皮。打たれた所から、うねりが縁まで走る */
    private static final class Kawa {
        final Vec3 home;
        final List<Uchi> uchi = new ArrayList<>();
        float time, torn = -1, let = -1;
        Vec3 ana = Vec3.ZERO;

        Kawa(Vec3 home) {
            this.home = home;
        }

        float lift(double x, double z) {
            float y = 0;
            for (Uchi u : uchi) {
                float a = time - u.born, d = (float) Math.hypot(x - u.at.x, z - u.at.z), e = (d - a * 1.7F) / 1.9F, tail = (d - a * 1.7F + 4.4F) / 1.6F;
                y += u.power * Math.exp(-a / 11F) * (Math.exp(-e * e) + 0.4F * Math.exp(-tail * tail)) * Mth.clamp((R - 0.4F - (float) Math.hypot(x - home.x, z - home.z)) / 2, 0, 1);
            }
            return y;
        }
    }

    private static Kawa now;

    private JidaiFx() {}

    static void register() {
        FxRegistry.register("yasha/dai/jidai_don", JidaiFx::don);
        FxRegistry.register("yasha/dai/jidai_noru", c -> {
            NkSounds.play(c.level, c.pos, "yasha.dai.jidai_noru", 1, 1);
            FxGround g = c.ground(3);
            FxStyle s = FxStyle.tile("fude", "noise").ramp(DaiButai.TAKA).glow(0.6F).bloom(0.5F).uvA(5, 1).uvB(6, 1).edge(0, 0.3F).soft(0);
            c.draw(12, (d, t, a) -> d.groundRing(s.erode(0.1F + 0.8F * t).alpha(1 - t), c.pos, 0.4F + 1.9F * CoreCurve.out(t), 0.62F + 2.1F * CoreCurve.out(t), 0.25F, g));
            c.emit(FxStyle.spark().ramp(DaiButai.TAKA)).glow(0.7F).bloom(0.4F).at(c.pos.add(0, 0.2, 0)).ring(0.5F, 0.2F).upward(20).speed(0.25F, 0.6F).drag(0.9F).life(8, 16).size(0.02F, 0.04F).streak(2.4F).burst(26);
            if (c.targetEntity() == Minecraft.getInstance().player) FxScreen.shake(0.2F, 5);
        });
        FxRegistry.register("yasha/dai/jidai_ochi", c -> c.after(9, () -> {
            NkSounds.play(c.level, c.pos, "yasha.dai.shiko", 1.3F, 0.9F);
            DaiButai.ochiru(c, 2.0F);
        }));
        YashaOugi.register("daishoubou.jidai", (butai, l, ticks) -> {
            DaiButai b = (DaiButai) butai;
            Vec3 h = b.who.position(), o = b.who.home(), f = b.toward(), r = new Vec3(-f.z, 0, f.x);
            l.gaze(1, 8, () -> b.at(0, 1.6, 0.4), 0.9F, 0, 0.1F).gaze(20, 8, () -> h.add(f.scale(3)).add(0, 0.1, 0), 0.75F, -3, 0.12F).gaze(Jidaiko.TOBU, 6, () -> b.at(0, 1.5, 0), 0.95F, 0, -0.1F).gaze(ticks - 6, 8, null, 0);
            Stage.shine(KomaganeFx.oku(h, f, r, 2.4, 2.6, 6.0), 14, 0xFFD2A0, 0.6F, 2, ticks - 6, 10).shade(0);
            // 四股の構えから、両の掌が合わさる
            l.cut(18).from(KomaganeFx.oku(h, f, r, -1.6, 0.35, 4.4)).to(KomaganeFx.oku(h, f, r, -1.2, 0.45, 3.9)).look(KomaganeFx.oku(h, f, r, 0, 1.5, 0)).fov(0.06F, 0).roll(4, 0).free();
            // 真上。掌の下から皮が走り、縁の木がせり上がり、鋲が一周する
            l.cut(20).from(KomaganeFx.oku(o, f, r, 3.0, 9.5, -7.0)).to(KomaganeFx.oku(o, f, r, 1.5, 15.5, -13.0)).look(KomaganeFx.oku(o, f, r, 0, 0, 0)).lookTo(KomaganeFx.oku(o, f, r, 0, 0, -1.2)).fov(0.10F, 0.20F).roll(-7, 4).wipe(Sakuga.Wipe.SUMI, 5, 0x24120A).free();
            // 皮すれすれから仰ぐ。山が、日の中へ跳んでいく
            l.cut(ticks - 38).from(KomaganeFx.oku(h, f, r, 2.6, 0.45, 6.4)).to(KomaganeFx.oku(h, f, r, 3.0, 0.4, 7.4)).look(() -> b.at(0, 1.4, 0)).fov(0.10F, 0.20F).roll(-3, 2).free();
            l.out(6);
        });
    }

    static void begin(DaiButai b, int late) {
        Vec3 o = b.who.home();
        FxContext c = b.fx(o, DaiButai.UE);
        long first = Jidaiko.first(b.who), born = b.who.moveAt();
        int h = Hyoushi.period(b.who) / 2, haru = 22;
        int[] fu = Jidaiko.fu(b.who);
        int n = fu[fu.length - 1] * 4;
        Kawa k = now = new Kawa(o);
        Vec3 te = b.who.position().add(b.toward().scale(0.9));
        c.after(Math.max(1, haru - late), () -> {
            b.sound("yasha.dai.jidai_haru", 1.1F, 1);
            Ishidatami.beat(te, 3);
            FxScreen.shake(0.8F, 14, te, 40);
            c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(te.add(0, 0.2, 0)).ring(1.0F, 0.4F).outward().speed(0.3F, 0.8F).drag(0.90F).life(14, 30).size(0.3F, 0.9F).burst(50);
        });
        for (int i = 0; i < 8; i++) {
            int q = i;
            c.after(Math.max(1, haru + 6 + 2 * i - late), () -> {
                double an = Math.PI * 2 * q / 8;
                NkSounds.play(c.level, o.add(Math.sin(an) * 5, 0.5, Math.cos(an) * 5), "yasha.dai.jidai_byou", 0.8F, 0.86F + 0.05F * q);
                for (int j = 0; j < 4; j++) {
                    double bn = an + Math.PI / 16 * j;
                    c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(o.add(Math.sin(bn) * (R + 0.4), 0.2, Math.cos(bn) * (R + 0.4))).upward(40).speed(0.06F, 0.22F).drag(0.9F).life(14, 30).size(0.3F, 0.9F).burst(3);
                }
            });
        }
        c.after(Math.max(1, Jidaiko.TOBU - late), () -> {
            k.uchi.add(new Uchi(b.who.position(), k.time, 0.45F));
            b.sound("yasha.dai.jidai_don", 0.7F, 1.25F);
            b.kick(c, b.who.position(), 1.4F);
        });
        float[] end = {-1};
        c.draw(-1, (d, t, a) -> {
            k.time = b.who.level().getGameTime() - born + d.partial();
            if (end[0] < 0 && (b.now() != DaiShibai.JIDAI || now != k || b.who.isRemoved())) end[0] = k.time;
            if (k.torn >= 0 && k.let < 0 && k.time > k.torn + 46) {
                k.let = k.time;
                NkSounds.play(c.level, k.ana, "yasha.dai.jidai_yabure", 1, 0.8F);
            }
            if (end[0] >= 0 && k.let < 0) k.let = k.time;
            float let = k.let < 0 ? 0 : CoreCurve.in((k.time - k.let) / 14F), gone = k.let < 0 ? 0 : CoreCurve.smooth((k.time - k.let - 14) / 24F);
            if (gone >= 1) {
                if (now == k) {
                    now = null;
                    Ishidatami.kawa(0);
                }
                return;
            }
            kawa(d, k, te, CoreCurve.out((k.time - haru) / 13F), let, gone);
            fuchi(d, k, first - born, n, h, fu, CoreCurve.back(CoreCurve.clamp((k.time - haru - 7) / 9F)) * (1 - gone));
            if (k.torn >= 0 && let < 1) ana(d, k, k.time - k.torn, let);
        });
        Ishidatami.kawa(1);
    }

    /** 皮の面 */
    private static void kawa(FxDraw d, Kawa k, Vec3 te, float haru, float let, float gone) {
        if (haru <= 0 || let >= 1) return;
        Vec3 o = k.home;
        // 掌の下から縁へ。破れると、縁へ巻き戻る
        float r0 = R * 0.985F * let, r1 = R * haru, mx = (float) (te.x - o.x) * (1 - haru), mz = (float) (te.z - o.z) * (1 - haru);
        d.at(o).lathe(HADA, 72, 22, (u, v, p) -> {
            float r = Mth.lerp(v, r0, r1), an = u * Mth.TWO_PI, x = Mth.sin(an) * r + mx, z = Mth.cos(an) * r + mz, y = k.lift(o.x + x, o.z + z), s = k.lift(o.x + x * 0.94F, o.z + z * 0.94F);
            float maku = let > 0 ? 0.9F * let * (1 - v) * (1 - v) : 0, edge = CoreCurve.clamp((r - R + 2.2F) / 2.2F);
            p.dx = mx;
            p.dz = mz;
            p.set(r, TAKASA + y + maku + 0.03F * v, 1, 0.80F - 0.12F * v - 0.34F * edge * edge + Mth.clamp((y - s) * 1.3F, -0.35F, 0.35F));
        });
        if (haru < 0.98F || let > 0) return;
        // 七曜の紋。墨で、皮に直に
        for (int i = 0; i < 7; i++) {
            double an = Math.PI * 2 * i / 6, q = i == 6 ? 0 : 3.1;
            float cx = (float) (Math.sin(an) * q), cz = (float) (Math.cos(an) * q), w = 1.30F;
            d.at(o.add(cx, 0, cz)).lathe(SUMI, 28, 3, (u, v, p) -> {
                float r = w * v, bn = u * Mth.TWO_PI;
                p.set(r, TAKASA + 0.035F + k.lift(o.x + cx + Mth.sin(bn) * r, o.z + cz + Mth.cos(bn) * r), 0.92F, 0.6F);
            });
        }
        for (float q : new float[] {6.6F, 7.1F}) d.at(o).lathe(SUMI, 64, 2, (u, v, p) -> {
            float r = q + (q < 7 ? 0.26F : 0.10F) * v, bn = u * Mth.TWO_PI;
            p.set(r, TAKASA + 0.035F + k.lift(o.x + Mth.sin(bn) * r, o.z + Mth.cos(bn) * r), 0.85F, 0.6F);
        });
    }

    /** 木の胴と、鋲の輪。大きい鋲が、打たれる拍。灯が一周する間に、最後の「どん」が来る */
    private static void fuchi(FxDraw d, Kawa k, float first, int n, int h, int[] fu, float up) {
        if (up <= 0.01F) return;
        Vec3 o = k.home;
        float[][] w = {{-0.10F, 0.10F}, {0.05F, 0.44F}, {0.30F, 0.62F}, {0.95F, 0.60F}, {1.25F, 0.36F}, {1.34F, -0.2F}, {1.34F, -1.2F}};
        d.at(o).lathe(DOU, 72, 6, (u, v, p) -> {
            float[] q = w[Math.round(v * 6)];
            float bow = 0.03F * Mth.sin(u * 50);
            p.set(R + q[0], (q[1] + 1.2F) * up - 1.2F + bow, 1, 0.42F + 0.40F * Math.max(0, q[1]) + 0.10F * Mth.sin(u * 200));
        });
        float beat = (k.time - first) / h * 4;
        for (int i = 0; i < n; i++) {
            boolean oo = i == 0;
            for (int f : fu) oo |= f * 4 == i || f * 4 == n && i == 0;
            double an = Math.PI * 2 * i / n;
            boolean on = beat >= i && k.torn < 0 || i == 0 && beat >= n - 0.5F;
            float s = (oo ? 0.46F : 0.18F) * up, pop = on ? 1 + 0.8F * CoreCurve.clamp(1 - (beat - i) / 2) : 1;
            d.at(o.x + Math.sin(an) * (R - 0.75), o.y + TAKASA - 0.02 + k.lift(o.x + Math.sin(an) * (R - 0.75), o.z + Math.cos(an) * (R - 0.75)), o.z + Math.cos(an) * (R - 0.75));
            d.lathe(on ? AKARI : BYOU, oo ? 12 : 8, 3, (u, v, p) -> p.set(s * pop * Mth.cos(v * 1.5F), s * pop * 0.9F * Mth.sin(v * 1.5F), 1, 0.4F + 0.5F * v));
            if (on && oo) d.light(o.add(Math.sin(an) * (R - 1), 0.6, Math.cos(an) * (R - 1)), 3.5F, 0xFFA850, 1.0F);
        }
    }

    /** 破れた穴と、めくれた皮 */
    private static void ana(FxDraw d, Kawa k, float a, float let) {
        float in = CoreCurve.back(CoreCurve.clamp(a / 6F));
        d.at(k.ana).lathe(ANA, 26, 3, (u, v, p) -> p.set(1.75F * in * v * (0.86F + 0.14F * Mth.sin(u * 56.5F)), TAKASA + 0.05F, 1 - let, 0.5F));
        for (int i = 0; i < 9; i++) {
            float an = i * Mth.TWO_PI / 9 + 0.3F * Mth.sin(i * 4.1F), len = 1.25F + 0.5F * Mth.sin(i * 2.3F), up = (62 + 16 * Mth.sin(i * 5F) + 7 * Mth.sin(a * 0.7F + i) * (float) Math.exp(-a / 14F)) * in * Mth.DEG_TO_RAD;
            d.at(k.ana.add(0, TAKASA + 0.05, 0)).rotY(an * Mth.RAD_TO_DEG).cloth(MEKURE.alpha(1 - let), 4, 5, (u, v, p) -> {
                float w = 0.62F * (1 - v) * (u - 0.5F) * 2, bend = up * (0.6F + 0.9F * v);
                p.set(w, len * v * Mth.sin(bend), 1.6F + len * v * Mth.cos(bend));
                p.heat = 0.55F + 0.35F * v;
            });
        }
    }

    private static void don(FxContext c) {
        boolean oo = c.param(0, 0) > 0.5F;
        int n = Math.round(c.param(1, 0));
        Vec3 at = c.pos;
        Kawa k = now;
        NkSounds.play(c.level, at.add(0, 0.5, 0), "yasha.dai.jidai_don", oo ? 1.5F : 1.2F, oo ? 0.82F : 1 + 0.03F * n, 0);
        if (k != null) k.uchi.add(new Uchi(at, k.time, oo ? 1.15F : 0.60F));
        Ishidatami.beat(at, oo ? 6 : 4);
        FxScreen.shake(oo ? 1.2F : 0.65F, oo ? 14 : 8, at, 30);
        c.light(9, 0xFFC080, oo ? 2.2F : 1.3F, 9);
        // 皮の上の砂が、立ち上がる
        c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(at.add(0, 0.2, 0)).ring(1.2F, 0.4F).outward().lift(0.05F).speed(0.14F, oo ? 0.6F : 0.36F).drag(0.89F).life(14, 32).size(0.28F, oo ? 1.1F : 0.7F).burst(oo ? 46 : 22);
        for (int i = 1; i <= 7; i++) {
            float r = 1.7F * i;
            c.after(i, () -> c.emit(FxStyle.spark().ramp(DaiButai.TSUCHI)).matte().at(at.add(0, 0.3, 0)).ring(r, 0.5F).upward(16).speed(0.14F, oo ? 0.55F : 0.36F).gravity(0.028F).drag(0.96F).life(12, 24).size(0.03F, 0.08F).burst(oo ? 40 : 22));
        }
        DaiButai.hoop(c, at.add(0, 0.8, 0), DaiButai.HIKU, 0.8F, oo ? 7 : 4, oo ? 14 : 10);
        if (!oo) return;
        if (k != null) {
            k.torn = k.time;
            k.ana = at;
        }
        NkSounds.play(c.level, at, "yasha.dai.jidai_yabure", 1.3F, 1);
        DaiButai b = DaiButai.of(c);
        if (b == null || !b.mine()) return;
        Sakuga.arm(6);
        Sakuga.hold(3, 0.05F);
        c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 3, 0x1A0A06, 0xF4D6A0));
    }

    /** 皮の上のものは、皮の高さに乗る */
    static float takasa(double x, double z) {
        Kawa k = now;
        return k == null || k.let >= 0 ? 0 : TAKASA + k.lift(x, z);
    }

    static void clear() {
        now = null;
    }
}
