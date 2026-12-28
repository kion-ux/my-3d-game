package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.kenkai.KenWaza;
import dev.kiso.ninkai.entity.yasha.kenkai.Unpitsu;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 硯海の S級の技。
 * <ul>
 * <li>天地書き: 投げ上げた大筆が天ほどに育ち、升の中へ字を書く。一画ごとに、筆が地を走る
 * <li>紺紙金泥: 宙の金の字が命じるとおりに、刃が来る。不と付けば、その裏
 * </ul>
 */
final class KenDaigi {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 天地書きの空。墨の渦の真ん中が明るい */
    private static final SkyTone TENCHI = SkyTone.of(0xBDB4A2, 0x4A4852, 0x24232C).cloud(0.55F, 0x141318, 0x9A9488).swirl(1).glow(0xFFF6E0, 0.42F).land(0xC8C4BC, 0.60F, 0.80F).haze(0.36F);
    /** 紺紙金泥の空 */
    private static final SkyTone KONDEI = SkyTone.of(0x01041A, 0x081040, 0x3A3470).cloud(0.10F, 0x030820, 0x4A4684).stars(1).streak(0xFFD070, 0.12F).swirl(0.4F).glow(0xFFC858, 0.55F).land(0xC0B8E0, 0.56F, 0.78F).haze(0.30F);
    /** 天の大筆の大きさ */
    private static final float OOKISA = 9;
    /** 穂先の長さ（模型の 16px を 1 として） */
    private static final float HO = 33 / 16F;

    @Nullable private static Taihitsu fude;

    private KenDaigi() {}

    static void register() {
        FxRegistry.register("yasha/ken/tenchi", KenDaigi::tenchi);
        FxRegistry.register("yasha/ken/tenchi_owari", KenDaigi::tenchiOwari);
        FxRegistry.register("yasha/ken/kondei", KenDaigi::kondei);
        FxRegistry.register("yasha/ken/kondei_owari", KenDaigi::kondeiOwari);
        YashaOugi.register("kenkai.tenchi", KenDaigi::tenchiCuts);
        YashaOugi.register("kenkai.tenchi.ato", KenDaigi::tenchiAto);
        YashaOugi.register("kenkai.kondei", KenDaigi::kondeiCuts);
    }

    /** 芸の変わり目に、舞台から呼ばれる */
    static void move(KenButai b, int m, int late) {
        if (fude != null && m != KenWaza.TENCHI) {
            fude.owaru();
            fude = null;
        }
        FxContext c = b.fx(b.who.position(), UP);
        if (m == KenWaza.TENCHI) {
            c.after(Math.max(1, 20 - late), () -> {
                if (b.now() == m) b.kari(TENCHI, 30, -1, 0, b.who.position(), true);
            });
            if (fude != null) fude.owaru();
            fude = new Taihitsu(b, c, late);
        } else if (m == KenWaza.KONDEI) {
            b.kari(KONDEI, 24, Kami.KON, Kami.NIJIMU, b.who.position(), true);
            Kami.kyou(true);
        }
    }

    // ------------------------------------------------------------ 天地書き

    /** 天の大筆。投げ上げられて育ち、字の画ごとに下りてきて、地を走る */
    private static final class Taihitsu {
        private record Ji1(char ji, Vec3 o, Vec3 up, long due, List<Unpitsu.Kaku> kaku) {}

        final KenButai b;
        final FxModel m = new FxModel("item/kenkai").wind(0.1F);
        final FxNode node;
        final long since;
        private final List<Ji1> ji = new ArrayList<>();
        /** 穂のしなり */
        private float shinari, magaru;
        private long owari = -1;
        private Vec3 saki = Vec3.ZERO;

        Taihitsu(KenButai b, FxContext c, int late) {
            this.b = b;
            since = b.who.level().getGameTime() - late;
            m.body.animator.add((x, motion, time, dt) -> {
                for (int i = 1; i <= 3; i++) x.rotate(x.bone("root_ho" + i), shinari * (0.5F + 0.35F * i), magaru * (0.5F + 0.35F * i), 0);
            });
            node = c.draw(-1, (d, t, a) -> draw(d, b.who.level().getGameTime() + d.partial()));
        }

        void owaru() {
            if (owari < 0) owari = b.who.level().getGameTime();
        }

        private Vec3 ten(Ji1 j, int k, float u) {
            float[] p = j.kaku.get(k).at(u);
            Vec3 q = Unpitsu.on(j.o, j.up, KenWaza.TEN_ICHIJI, p[0], p[1]);
            return new Vec3(q.x, Kami.top(q), q.z);
        }

        /** 穂先のあるべき所。out[0]=地からの高さ */
        private Vec3 michi(double now, float[] out) {
            Vec3 h = b.who.home();
            out[0] = 13;
            Vec3 at = new Vec3(h.x, Kami.top(h), h.z);
            for (Ji1 j : ji) {
                double t = now - j.due;
                int n = j.kaku.size();
                if (t < -KenWaza.TEN_MISERU) break;
                if (t < 0) {
                    // 字が見えている間に、一画目の頭の上へ
                    float k = CoreCurve.smooth((float) ((t + KenWaza.TEN_MISERU) / (KenWaza.TEN_MISERU - 6)));
                    at = at.lerp(ten(j, 0, 0), k);
                    out[0] = Mth.lerp(k, out[0], 6.5F) * (float) Mth.clamp(-t / 5, 0, 1);
                    break;
                }
                int k = (int) Math.min(n - 1, t / KenWaza.TEN_KAKU);
                double u = t - k * KenWaza.TEN_KAKU;
                if (u <= KenWaza.TEN_HIKU) {
                    at = ten(j, k, (float) (u / KenWaza.TEN_HIKU));
                    out[0] = 0;
                } else if (k < n - 1) {
                    float q = (float) ((u - KenWaza.TEN_HIKU) / (KenWaza.TEN_KAKU - KenWaza.TEN_HIKU));
                    at = ten(j, k, 1).lerp(ten(j, k + 1, 0), CoreCurve.smooth(q));
                    out[0] = 3.4F * Mth.sin(q * Mth.PI);
                } else {
                    float q = CoreCurve.out((float) ((u - KenWaza.TEN_HIKU) / 16));
                    at = ten(j, k, 1);
                    out[0] = 12 * q;
                }
            }
            return at;
        }

        void draw(FxDraw d, float gt) {
            if (!b.alive()) {
                node.kill();
                return;
            }
            float t = gt - since;
            if (t < 17) return;
            Entity who = b.who;
            FxStyle s = m.plain().lit(0.8F).glow(0.05F).solid(true);
            // 手を離れて、回りながら天へ
            if (t < 33) {
                float k = (t - 17) / 16F;
                Vec3 p = who.getPosition(d.partial()).add(0, 2.0 + 62 * k * k + 6 * k, 0);
                d.at(p).rotX(-90 + 900 * k);
                m.draw(d, 1 + 1.2F * k, s);
                return;
            }
            float owaru = owari < 0 ? 0 : CoreCurve.clamp((gt - owari) / 16F);
            if (owaru >= 1) {
                node.kill();
                return;
            }
            float[] h = {0};
            Vec3 p = michi(gt, h), was = saki == Vec3.ZERO ? p : saki;
            // 天から下りてくる
            float in = CoreCurve.out(CoreCurve.clamp((t - 38) / 34F)), y = h[0] + 90 * (1 - in) + 70 * owaru * owaru;
            Vec3 v = p.subtract(was).multiply(1, 0, 1);
            saki = p;
            double sp = Math.min(1.6, v.length() * 3);
            Vec3 w = v.lengthSqr() < 1.0E-6 ? Vec3.ZERO : v.normalize();
            // 進む向きへ軸を倒し、穂は後ろへしなる
            katamuki = katamuki.lerp(w.scale(0.30 * sp), 0.12);
            Vec3 jiku = new Vec3(-katamuki.x + 0.06, -1, -katamuki.z - 0.05).normalize();
            boolean fureru = h[0] < 0.6F && in > 0.95F;
            shinari = Mth.lerp(0.25F, shinari, fureru ? 15 : 0);
            Vec3 tip = p.add(0, y + (fureru ? -0.5 : 0), 0);
            float big = OOKISA * (1 - 0.5F * owaru);
            d.at(tip.subtract(jiku.scale(HO * big))).face(jiku).rotZ(12 * Mth.sin(gt * 0.03F));
            m.draw(d, big, s);
            // 地に落ちる影
            float kage = Mth.clamp(1 - y / 30, 0, 1);
            Ji.men(d, new Vec3(p.x, p.y, p.z), 1.2F + 0.10F * y, FxStyle.tile("noise").ramp(Ji.KOI).glow(0).lit(0).uvA(2, 1).alpha(0.5F * kage).edge(0, 0.4F).soft(0), 0.018F);
        }

        private Vec3 katamuki = Vec3.ZERO;
    }

    /** 一字ぶん。升と、薄く透けた字が先に見え、筆が画を引いていく */
    private static void tenchi(FxContext c) {
        char ji = (char) Math.round(c.param(0, '十'));
        int miseru = Math.round(c.param(1, 30)), i = Math.round(c.param(2, 0));
        Vec3 o = c.pos, up = c.dir;
        List<Unpitsu.Kaku> kaku = Unpitsu.of(ji);
        float size = (float) KenWaza.TEN_ICHIJI;
        int n = kaku.size(), owari = miseru + KenWaza.TEN_KAKU * n + 4, life = owari + 30;
        if (fude != null) fude.ji.add(new Taihitsu.Ji1(ji, o, up, c.level.getGameTime() + miseru, kaku));
        NkSounds.play(c.level, o, "yasha.ken.egaku", 1.1F, 0.9F + 0.06F * i);
        Vec3 g = new Vec3(o.x, Kami.top(o), o.z), r = new Vec3(-up.z, 0, up.x), to = up.scale(-1);
        FxRamp shu = Kami.kami() == Kami.SHIRO ? Ji.SHU : FxRamp.stops(0F, 0x5A0E0A, 0.5F, 0xD84A34, 1F, 0xFFD0B0);
        // 手習いの升。朱の罫
        FxStyle kei = Sumi.obi(shu, 0.35F).uvA(3, 1).edge(0.02F, 0.3F);
        c.draw(life, (d, t, a) -> {
            float in = CoreCurve.smooth(a / 10F), gone = CoreCurve.clamp((a - owari) / 22F), h = size * 0.56F;
            FxStyle s = kei.erode(gone).alpha(0.75F);
            for (int k = 0; k < 4; k++) {
                Vec3 p = k < 2 ? up.scale(k == 0 ? h : -h) : r.scale(k == 2 ? h : -h), q = k < 2 ? r : up;
                sen(d, g, p.subtract(q.scale(h)), p.subtract(q.scale(h)).add(q.scale(2 * h * in)), 0.13F, s);
            }
            FxStyle ten = kei.erode(Math.max(0.30F, gone)).alpha(0.40F);
            sen(d, g, up.scale(-h * in), up.scale(h * in), 0.06F, ten);
            sen(d, g, r.scale(-h * in), r.scale(h * in), 0.06F, ten);
        });
        for (int k = 0; k < n; k++) {
            Unpitsu.Kaku q = kaku.get(k);
            Fude.Kata chi = Fude.chi(q, Vec3.ZERO, up, size, 0.05F);
            int due = miseru + KenWaza.TEN_KAKU * k, seed = 5 + 9 * k + 31 * i, kk = k;
            // 薄く透けた手本
            c.draw(life, (d, t, a) -> {
                float in = CoreCurve.clamp((a - 2 * kk) / 12F), gone = CoreCurve.clamp((a - due - 4) / 8F);
                if (gone >= 1) return;
                usu(d, g, chi, in, gone);
            });
            c.draw(due, life - due + 10, (d, t, a) -> Fude.hiku(d, g, chi, seed, Fude.harau(q.kind()), CoreCurve.clamp(a / KenWaza.TEN_HIKU), CoreCurve.clamp((a + due - owari) / 28F), Ji.ima(), Ji.teri(), 40));
            c.after(due, () -> {
                Vec3 p = Unpitsu.on(o, up, size, q.x()[0], q.y()[0]);
                NkSounds.play(c.level, p, "yasha.ken.tateru", 1.4F, 0.85F + 0.05F * kk);
                Sumi.uchi(c, p, 2.0F);
                FxScreen.shake(0.55F, 7, p, 26);
            });
            c.every(1, m -> {
                int u = m - due;
                if (u < 0 || u >= KenWaza.TEN_HIKU) return;
                float[] a = q.at(u / (float) KenWaza.TEN_HIKU), z = q.at((u + 1) / (float) KenWaza.TEN_HIKU);
                Vec3 p = Unpitsu.on(o, up, size, a[0], a[1]), v = Unpitsu.on(o, up, size, z[0], z[1]).subtract(p);
                Sumi.tsubu(c, new Vec3(p.x, Kami.top(p) + 0.3, p.z), 1.1F, v.normalize().add(0, 0.7, 0), 50, 0.12F, 0.46F, 0.06F, 0.18F).burst(9);
                if (u % 3 == 0) Sumi.kiri(c, new Vec3(p.x, Kami.top(p) + 0.4, p.z), 1.0F, 0.7F, 1.5F, 0.4F).burst(2);
            });
            if (k % 2 == 0) c.after(due + 1, () -> NkSounds.play(c.level, o, "yasha.ken.taihitsu", 1.3F, 0.9F + 0.04F * kk));
        }
        // 硯海の頭の上に、立てた手本。次の画の起筆に、朱の点がともる
        Vec3 tate = g.add(up.scale(size * 0.66)).add(0, 7.2, 0);
        c.draw(owari + 10, (d, t, a) -> {
            float in = CoreCurve.back(CoreCurve.clamp(a / 9F)), gone = CoreCurve.clamp((a - owari) / 10F), h = 7.4F * in;
            for (int k = 0; k < n; k++) {
                Fude.Kata q = Fude.tate(kaku.get(k), to, h);
                float done = CoreCurve.clamp((a - miseru - KenWaza.TEN_KAKU * k) / KenWaza.TEN_HIKU);
                usu(d, tate, q, 1, Math.max(gone, done * 0.6F));
                if (done > 0) Fude.hiku(d, tate, q, 3 + k, Fude.harau(kaku.get(k).kind()), done, gone, Ji.ima(), Ji.teri(), 14);
            }
            int next = a < miseru ? 0 : (int) ((a - miseru) / KenWaza.TEN_KAKU) + ((a - miseru) % KenWaza.TEN_KAKU > KenWaza.TEN_HIKU - 2 ? 1 : 0);
            if (next < n && a > 10) {
                Vec3 p = Fude.at(tate, Fude.tate(kaku.get(next), to, h), 0.02F).add(to.scale(0.12));
                float beat = 0.7F + 0.3F * Mth.sin(a * 0.9F);
                d.billboard(FxStyle.flare().ramp(Ji.SHU).glow(1).bloom(1).soft(0), p, 0.9F * beat, a * 11);
                Vec3 q = Unpitsu.on(o, up, size, kaku.get(next).x()[0], kaku.get(next).y()[0]);
                Ji.wa(d, q, 0.9F + 0.5F * beat, 0.22F, a * 9, 340, Sumi.obi(shu, 0.8F).uvA(3, 1).alpha(0.9F), 0.05F);
            }
        });
    }

    /** 地の上の、まっすぐな罫 */
    private static void sen(FxDraw d, Vec3 g, Vec3 a, Vec3 z, float w, FxStyle s) {
        Vec3 v = z.subtract(a);
        if (v.lengthSqr() < 1.0E-4) return;
        Vec3 n = v.normalize(), r = new Vec3(-n.z * w, 0, n.x * w);
        d.at(g).cloth(s, 12, 1, (u, q, c) -> {
            double x = a.x + v.x * u + r.x * (q * 2 - 1), y = a.z + v.z * u + r.z * (q * 2 - 1);
            c.set((float) x, (float) (Kami.top(g.add(x, 0, y)) - g.y) + 0.016F, (float) y);
        });
    }

    /** 透けた手本の一画 */
    private static void usu(FxDraw d, Vec3 at, Fude.Kata k, float in, float gone) {
        Fude.usu(d, at, k, in, gone, Kami.kami() == Kami.SHIRO ? Ji.USU : Ji.KAMI, 0.42F, 14);
    }

    private static void tenchiOwari(FxContext c) {
        if (fude != null) fude.owaru();
        fude = null;
        NkSounds.play(c.level, c.pos, "yasha.ken.nuku", 1.3F, 0.7F);
    }

    private static void tenchiCuts(Butai b, CutList l, int n) {
        Vec3 h = b.who.home();
        l.gaze(2, 12, () -> b.at(0, 1.6, 0), 0.8F).gaze(26, 14, () -> b.at(0, 24, 4), 0.85F).gaze(n - 14, 12, null, 0);
        // 身を沈めて、投げ上げる
        l.cut(20).from(() -> b.at(1.4, 0.5, 2.8)).to(() -> b.at(1.1, 0.4, 2.4)).look(() -> b.at(0, 1.3, 0)).lookTo(() -> b.at(0, 2.6, 0)).fov(0.04F, 0.10F).roll(-4, 0).free();
        // 筆を追って、天へ
        l.cut(16).from(() -> b.at(0.7, 0.3, 1.4)).to(() -> b.at(0.6, 0.3, 1.2)).look(() -> b.at(0, 8, 0.4)).lookTo(() -> b.at(0, 40, 2)).fov(0.10F, 0.20F).roll(0, 14).free();
        // 真下から。渦の真ん中が割れて、巨きな穂が下りてくる
        l.cut(30).from(() -> h.add(2.6, 0.6, 3.4)).to(() -> h.add(2.2, 0.8, 3.0)).look(() -> h.add(0, 34, 0)).lookTo(() -> h.add(0, 14, 0)).fov(0.22F, 0.30F).roll(6, 0).free();
        // 引き。天に突き立つ大筆と、豆粒のふたり
        l.cut(n - 72).from(l.me(5.0, 1.0, -9.5)).to(l.me(5.6, 2.0, -12.5)).look(() -> h.add(0, 9, 0)).lookTo(() -> h.add(0, 11, 0)).fov(0.24F, 0.32F).roll(-2, 0).free();
        l.out(6);
    }

    private static void tenchiAto(Butai b, CutList l, int n) {
        l.gaze(1, 8, () -> b.at(0, 1.2, 0), 0.5F);
    }

    // ------------------------------------------------------------ 紺紙金泥

    /** 命じる字。書かれ、灯り、そのとおりに断たれる */
    private static void kondei(FxContext c) {
        int k = Math.round(c.param(0, 0)), kaku = Math.round(c.param(1, 9)), machi = Math.round(c.param(2, 30)), i = Math.round(c.param(3, 0));
        boolean fu = (k & KenWaza.FU) != 0;
        int at = KenWaza.ura(k);
        char ji = KenWaza.KON_JI.charAt(k & 3);
        Vec3 o = c.pos, f = c.dir, to = f, r = new Vec3(f.z, 0, -f.x);
        // 硯海の頭上、輪宝の前。相手の方を向けて立てる
        Vec3 p = o.subtract(f.scale(6.6)).add(0, fu ? 3.3 : 4.3, 0), q = p.add(0, 3.7, 0);
        NkSounds.play(c.level, p, "yasha.ken.kin", 1.1F, 0.94F + 0.02F * i);
        if (fu) NkSounds.play(c.level, p, "yasha.ken.shu", 0.9F, 1.3F);
        c.draw(machi + 5, (d, t, a) -> {
            float ka = CoreCurve.clamp(a / kaku), gone = CoreCurve.clamp((a - machi) / 5F), hot = a < machi ? CoreCurve.clamp((a - machi + 9) / 9F) : 1 - gone, big = 1 + 0.35F * CoreCurve.out(gone);
            kin(d, p, to, 2.1F * big, ji, ka, gone, hot, Ji.KIN);
            if (fu) kin(d, q, to, 1.7F * big, '不', CoreCurve.clamp((a - 1) / (kaku - 2F)), gone, hot, Ji.SHU);
            // 残りの間を、光の輪が閉じて知らせる
            float rr = 3.4F * (1 - CoreCurve.clamp((a - kaku) / (machi - kaku))) + (fu ? 4.2F : 2.6F);
            d.at(fu ? p.add(0, 1.75, 0) : p).face(to).rotX(90).ring(Sumi.obi(Ji.KIN, 1).uvA(9, 1).erode(0.10F + 0.9F * gone).alpha(0.8F), rr - 0.10F, rr + 0.10F);
        });
        c.after(kaku, () -> c.emit(FxStyle.spark().ramp(Ji.KIN)).glow(1).bloom(0.6F).at(p).sphere(1.6F).outward().speed(0.02F, 0.12F).drag(0.92F).gravity(0.002F).life(14, 34).size(0.02F, 0.05F).burst(26));
        c.after(machi, () -> tatsu(c, o, f, r, at));
    }

    /** 金泥の一字。芯は光り、縁に箔のにじみ */
    private static void kin(FxDraw d, Vec3 at, Vec3 to, float h, char ji, float kaku, float gone, float hot, FxRamp iro) {
        float e = Math.max(Ji.kaki(kaku), gone);
        Ji.tate(d, at.add(to.scale(-0.10)), to, h * 1.06F, Ji.hikaru(ji, iro).glow(0.5F).bloom(0.2F).alpha(0.35F).erode(e));
        Ji.tate(d, at, to, h, Ji.hikaru(ji, iro).glow(0.85F + 0.15F * hot).bloom(0.45F + 0.9F * hot).erode(e));
    }

    /** 命じられた所が断たれる。at=左右上下 */
    private static void tatsu(FxContext c, Vec3 o, Vec3 f, Vec3 r, int at) {
        Vec3 g = new Vec3(o.x, Kami.top(o), o.z);
        float hiro = (float) KenWaza.KON_HIRO;
        FxStyle ha = FxStyle.tile("slash", "noise").ramp(Ji.KIN).glow(1).bloom(1).uvA(1, 1).uvB(3, 1).edge(0.05F, 0.25F).soft(0);
        NkSounds.play(c.level, o, "yasha.ken.kin_tatsu", 1.4F, at >= KenWaza.UE ? 1.1F : 0.95F);
        FxScreen.flash(0xFFE0A0, 0.16F, 4);
        FxScreen.shake(0.55F, 7, o, 26);
        if (at == KenWaza.HIDARI || at == KenWaza.MIGI) {
            float s = at == KenWaza.MIGI ? 1 : -1;
            // 半分の面が金に灼け、縦の刃が奥から手前へ抜ける
            c.draw(12, (d, t, a) -> {
                float gone = CoreCurve.clamp((a - 2) / 10F);
                d.at(g).cloth(FxStyle.tile("fude", "noise").ramp(Ji.KIN).glow(0.9F).bloom(0.5F).uvA(3, 3).uvB(5, 2).edge(0.02F, 0.04F).erode(0.15F + 0.85F * gone).alpha(0.85F).soft(0), 10, 14, (u, v, n) -> {
                    double x = s * (0.12 + u * hiro), z = (v * 2 - 1) * hiro, wx = r.x * x + f.x * z, wz = r.z * x + f.z * z;
                    n.set((float) wx, (float) (Kami.top(g.add(wx, 0, wz)) - g.y) + 0.05F, (float) wz);
                });
            });
            for (int i = 0; i < 6; i++) {
                double x = s * (1.0 + 2.3 * i);
                int k = i;
                c.draw(i / 2, 12, (d, t, a) -> {
                    float run = CoreCurve.out(CoreCurve.clamp(a / 4F)), gone = CoreCurve.clamp((a - 3) / 9F);
                    Vec3 z0 = g.add(r.scale(x)).add(f.scale(-hiro)), z1 = z0.add(f.scale(2 * hiro * run));
                    double y = 5.5 - 0.5 * k;
                    d.at(z0).cloth(ha.erode(0.04F + 0.96F * gone), 20, 4, (u, v, n) -> {
                        Vec3 p = z0.lerp(z1, u);
                        float up = (float) (v * y * Math.sin(Math.PI * Math.min(1, 0.12 + u * 0.9)));
                        n.set((float) (p.x - z0.x), up + 0.05F, (float) (p.z - z0.z));
                    });
                });
            }
            for (int i = 0; i < 3; i++) c.emit(FxStyle.spark().ramp(Ji.KIN)).glow(1).bloom(0.7F).at(g.add(r.scale(s * hiro * 0.5)).add(0, 0.2, 0)).box(hiro * 0.4F, 0.1F, hiro * 0.4F).upward(20).speed(0.08F, 0.34F).drag(0.93F).life(12, 30).size(0.02F, 0.06F).burst(26);
        } else {
            float y = at == KenWaza.UE ? (float) KenWaza.KON_TAKASA + 0.25F : 0.20F;
            // 低くか、高くか、丸い刃が一度に払う
            for (int i = 0; i < 3; i++) {
                int k = i;
                float yy = at == KenWaza.UE ? y + 0.75F * i : y - 0.05F * i;
                c.draw(i, 13, (d, t, a) -> {
                    float run = CoreCurve.out(CoreCurve.clamp(a / 5F)), gone = CoreCurve.clamp((a - 3) / 10F), turn = (float) (Mth.atan2(f.x, f.z) * Mth.RAD_TO_DEG);
                    d.at(g.add(f.scale(-2)).add(0, yy, 0)).rotY(turn + (k % 2 == 0 ? 0 : 180)).slash(ha.erode(0.03F + 0.97F * gone).uvA(3, 1), 1.5F, hiro - 2.5F * k, k % 2 == 0 ? -170 : 170, (k % 2 == 0 ? -170 : 170) + (k % 2 == 0 ? 340 : -340) * run);
                });
            }
            if (at == KenWaza.SHITA) c.draw(16, (d, t, a) -> {
                float run = hiro * CoreCurve.out(CoreCurve.clamp(a / 9F)), gone = CoreCurve.clamp((a - 5) / 11F);
                Ji.wa(d, g, run, 1.6F, 0, 360, Sumi.obi(Ji.KIN, 1).uvA(12, 1).erode(0.05F + 0.95F * gone), 0.10F);
                Ji.men(d, g, run, FxStyle.tile("fude", "noise").ramp(Ji.KIN).glow(0.8F).bloom(0.3F).uvA(6, 2).uvB(4, 1).erode(0.35F + 0.65F * gone).alpha(0.7F).soft(0), 0.06F);
            });
            c.emit(FxStyle.spark().ramp(Ji.KIN)).glow(1).bloom(0.7F).at(g.add(0, y, 0)).ring(hiro * 0.5F, 0.9F).tangent().speed(0.12F, 0.40F).drag(0.92F).life(10, 26).size(0.02F, 0.06F).burst(60);
        }
        c.light(14, 0xFFD070, 1.6F, 9);
    }

    /** 命じる字が尽きた。金の行がほどけて、粉になって降る */
    private static void kondeiOwari(FxContext c) {
        Vec3 o = c.pos;
        NkSounds.play(c.level, o, "yasha.ken.kin_chiru", 1.2F, 1);
        for (int i = 0; i < 4; i++) c.emit(FxStyle.spark().ramp(Ji.KIN)).glow(1).bloom(0.5F).at(o.add(0, 6, 0)).ring(8, 1).dir(new Vec3(0, -1, 0), 30).speed(0.02F, 0.06F).turbulence(0.008F, 0.5F).drag(0.97F).life(60, 120).size(0.012F, 0.035F).dieOnHit().burst(50);
        c.emit("kinpaku").ramp(Ji.KIN).glow(0.8F).bloom(0.4F).at(o.add(0, 6, 0)).ring(6, 1).dir(new Vec3(0, -1, 0), 40).speed(0.02F, 0.05F).turbulence(0.010F, 0.5F).life(70, 130).size(0.06F, 0.13F).pickFrame().tumble().spin(-9, 9).dieOnHit().burst(40);
    }

    private static void kondeiCuts(Butai b, CutList l, int n) {
        l.gaze(2, 12, () -> b.at(0, 1.6, 0), 0.85F).gaze(n - 12, 12, null, 0);
        // 下からの金の照り返しを受けた顔
        l.cut(24).from(() -> b.at(-0.8, 1.35, 1.45)).to(() -> b.at(-0.6, 1.42, 1.15)).look(() -> b.at(0, 1.58, 0)).fov(-0.16F, -0.26F).roll(-3, 0).free();
        // 背から。金の輪の前に、両手を広げた老人
        l.cut(28).from(() -> b.at(-2.0, 0.5, 4.4)).to(() -> b.at(-1.6, 0.7, 5.4)).look(() -> b.at(0, 2.2, 0)).lookTo(() -> b.at(0, 4.4, -4)).fov(0.10F, 0.22F).roll(3, 0).free();
        // 見上げる。経の行が、輪になって巡る
        l.cut(22).from(() -> b.at(2.0, 0.6, 2.0)).to(() -> b.at(1.6, 0.6, 1.6)).look(() -> b.at(0, 9, -14)).lookTo(() -> b.at(-3, 12, -12)).fov(0.20F, 0.26F).roll(-8, 6).free();
        l.cut(n - 80).from(l.me(1.0, 0.9, -3.0)).to(l.me(0.7, 1.5, -4.6)).look(() -> b.at(0, 3.2, 0)).fov(0.14F, 0.24F).free();
        l.out(6);
    }
}
