package dev.kiso.ninkai.client.yasha.daishou;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.BrushTrail;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.daishou.Hyoushi;
import dev.kiso.ninkai.entity.yasha.daishou.Komagane;
import dev.kiso.ninkai.entity.yasha.daishou.Tsurigane;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 独楽鐘の絵。鎖の紐、唸る独楽、石を焼く溝、狙いの線、弾けた火花、倒れる皿 */
final class KomaganeFx {
    /** 逆さの鐘の輪郭（芯からの高さ → 半径） */
    private static final float[][] KATACHI = {{0, 0.05F}, {0.30F, 0.26F}, {0.52F, 0.30F}, {0.66F, 0.62F}, {0.95F, 0.86F}, {1.8F, 0.93F}, {2.7F, 1.00F}, {3.12F, 1.10F}};
    private static final FxStyle SUJI = FxStyle.tile("fude", "noise").ramp(FxRamp.stops(0F, 0x0C120E, 0.30F, 0x26443A, 0.48F, 0x5A5A34, 0.64F, 0x9A7434, 0.82F, 0xF0C468, 1F, 0xFFF6D0)).glow(0.16F).bloom(0.20F).uvA(1, 3).uvB(1, 7).scrollA(-0.31F, 0).scrollB(-0.23F, 0).edge(0, 0.04F).soft(0), HANE = FxStyle.tile("fude", "noise").ramp(DaiButai.HIKU).glow(0.55F).bloom(0.5F).uvA(3, 1).uvB(4, 1).scrollA(-0.36F, 0).edge(0, 0.3F).soft(0),
        KAZE = FxStyle.tile("flow", "noise").ramp(DaiButai.TSUCHI).glow(0.08F).bloom(0).lit(0.6F).uvA(2, 1).uvB(5, 2).scrollA(-0.22F, 0.01F).edge(0, 0.45F).soft(0);
    private static final FxStyle SEN = FxStyle.tile("fude", "noise").ramp(DaiButai.HIKU).glow(0.45F).bloom(0.35F).uvA(5, 1).uvB(7, 2).scrollA(-0.10F, 0).edge(0.04F, 0.05F).soft(0), FUCHI = FxStyle.tile("fude").ramp(DaiButai.HIKU).glow(0.7F).bloom(0.6F).uvA(7, 1).edge(0.02F, 0.2F).soft(0);
    private static final FxStyle KUSARI = FxStyle.tile("noise").ramp(DaiButai.TETSU).glow(0).bloom(0).lit(1).solid(true);

    private KomaganeFx() {}

    static void register() {
        FxRegistry.register("yasha/dai/koma_sen", KomaganeFx::sen);
        FxRegistry.register("yasha/dai/koma_hajiku", KomaganeFx::hajiku);
        FxRegistry.register("yasha/dai/koma_taore", KomaganeFx::taore);
        YashaOugi.register("daishoubou.koma", (butai, l, ticks) -> {
            DaiButai b = (DaiButai) butai;
            Vec3 h = b.who.position(), f = b.toward(), r = new Vec3(-f.z, 0, f.x);
            l.gaze(1, 8, () -> b.at(0, 2.0, 0.8), 0.9F, 0, 0.1F).gaze(26, 6, CutList.at(h.add(f.scale(3.4)).add(0, 1.4, 0)), 0.9F, -4, 0).gaze(39, 9, CutList.at(h.add(f.scale(3.4)).add(0, 4.6, 0)), 0.9F, 0, 0.25F).gaze(ticks - 8, 8, null, 0);
            // 夕日を背にした山を、手前から照らす
            Stage.shine(oku(h, f, r, 2.6, 2.4, 7.5), 16, 0xFFD8A8, 0.95F, 2, ticks - 6, 10).shade(0);
            // 石畳すれすれ。鐘の胴へ、鎖が巻かれていく
            l.cut(24).from(oku(h, f, r, 2.7, 0.45, 4.4)).to(oku(h, f, r, 2.2, 0.75, 3.9)).look(oku(h, f, r, 0, 1.75, 0.7)).fov(0.06F, -0.04F).roll(4, 1).free();
            // 真横。放って、紐をちぎる
            l.cut(15).from(oku(h, f, r, -4.6, 0.7, 1.2)).to(oku(h, f, r, -5.0, 0.8, 1.7)).look(oku(h, f, r, 0, 1.9, 1.2)).lookTo(oku(h, f, r, 0, 1.4, 2.5)).fov(0.10F, 0.04F).roll(-3, 0).wipe(Sakuga.Wipe.HARAI, 6, 0x3A1E10).free();
            // 仰ぐ。唸る独楽の縁へ、山が降ってくる
            l.cut(ticks - 39 - 4).from(oku(h, f, r, 2.3, 0.30, 7.6)).to(oku(h, f, r, 2.6, 0.45, 8.4)).look(oku(h, f, r, 0, 3.9, 2.6)).lookTo(oku(h, f, r, 0, 3.5, 3.4)).fov(0.14F, 0.20F).roll(-5, -2).free();
            l.out(8);
        });
    }

    private static CutList.Spot oku(Vec3 h, Vec3 f, Vec3 r, double right, double up, double fwd) {
        return CutList.at(h.add(f.scale(fwd)).add(r.scale(right)).add(0, up, 0));
    }

    static void begin(DaiButai b, int late) {
        Tsurigane k = b.kane();
        if (k == null) return;
        FxContext c = b.fx(b.who.position(), DaiButai.UE);
        if (late < Komagane.SASARU) himo(b, c, k, late);
        c.after(Math.max(1, Komagane.HANATSU - late), () -> b.sound("yasha.dai.nageru", 0.8F, 0.8F));
        c.after(Math.max(1, Komagane.SASARU - 1 - late), () -> {
            Vec3 p = k.shin(0);
            if (b.mine()) {
                Sakuga.arm(6);
                Sakuga.hold(2, 0.04F);
                FxScreen.shake(0.7F, 9, p, 30);
            }
            c.emit(FxStyle.spark().ramp(DaiButai.HIKU)).glow(0.9F).bloom(0.6F).at(p.add(0, 1.6, 0)).ring(0.95F, 0.1F).tangent().speed(0.25F, 0.75F).drag(0.92F).gravity(0.012F).life(8, 18).size(0.02F, 0.05F).streak(2.2F).burst(80);
            c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(p.add(0, 0.15, 0)).ring(0.5F, 0.3F).tangent().lift(0.03F).speed(0.10F, 0.30F).drag(0.90F).life(16, 34).size(0.30F, 0.75F).burst(26);
            mawaru(b, k);
        });
        c.after(Math.max(1, Komagane.NORU - late), () -> {
            if (b.now() != dev.kiso.ninkai.entity.yasha.daishou.DaiShibai.KOMA) return;
            b.sound("yasha.dai.shiko", 0.9F, 1.1F);
            Ishidatami.beat(k.shin(0), 2.4F);
            FxScreen.shake(0.6F, 8, k.shin(0), 28);
            c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(k.shin(0).add(0, 0.2, 0)).ring(0.6F, 0.3F).outward().lift(0.02F).speed(0.18F, 0.40F).drag(0.88F).life(14, 30).size(0.30F, 0.8F).burst(24);
        });
    }

    private static float hankei(float y) {
        for (int i = 1; i < KATACHI.length; i++) if (y <= KATACHI[i][0]) return Mth.lerp((y - KATACHI[i - 1][0]) / (KATACHI[i][0] - KATACHI[i - 1][0]), KATACHI[i - 1][1], KATACHI[i][1]);
        return KATACHI[KATACHI.length - 1][1];
    }

    /** 鐘の胴に巻かれる鎖。巻くほど増え、引かれて一息にほどける */
    private static void himo(DaiButai b, FxContext c, Tsurigane k, int late) {
        FxAnchor hand = FxAnchor.bone(b.who, "hand_r");
        FxPath p = new FxPath();
        FxPose te = new FxPose();
        c.draw(Komagane.SASARU + 2 - late, (d, t, a) -> {
            a += late;
            float maki = a < 24 ? 3.6F * CoreCurve.clamp((a - 6) / 18F) : 3.6F * (1 - CoreCurve.clamp((a - 34.4F) / 2.4F));
            if (maki < 0.05F) return;
            Tsurigane.Sugata s = k.sugata(d.partial());
            Vec3 u = s.up(), x = Math.abs(u.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(u).normalize(), z = u.cross(x);
            Vec3 h = hand.resolve(d.partial(), te) && !te.view ? te.pos() : b.at(0.8, 1.8, 0.6);
            p.clear();
            int n = Math.max(3, Math.round(maki * 14));
            for (int i = 0; i <= n; i++) {
                double an = maki * Math.PI * 2 * i / n - a * 0.05, y = 0.55 + 0.34 * maki * i / n, w = 1.07 - 0.07 * y;
                p.add(s.at().add(u.scale(y)).add(x.scale(Math.cos(an) * w)).add(z.scale(Math.sin(an) * w)), 0.10F);
            }
            Vec3 e = p.point(p.size() - 1);
            for (int i = 1; i <= 6; i++) {
                double q = i / 6.0;
                p.add(e.lerp(h, q).add(0, -0.5 * q * (1 - q) * (a > 33 ? 0.1 : 1), 0), 0.10F);
            }
            d.at(Vec3.ZERO).chain(KUSARI, p, 0.30F);
        });
    }

    /** 回っている間ずっと。胴に流れる筋、口の縁の光、裾の風、石を焼く溝 */
    private static void mawaru(DaiButai b, Tsurigane k) {
        if (k.mode() != Tsurigane.KOMA && k.mode() != Tsurigane.SAKASA) return;
        FxContext c = b.fx(k.shin(0), DaiButai.UE);
        tsumuji(b, c, k);
        LoopSound.follow(k, "yasha.dai.koma_unari", 1.1F, () -> !k.isRemoved() && (k.mode() == Tsurigane.KOMA || k.mode() == Tsurigane.SAKASA)).pitch(() -> k.hashiru() ? 1.16 : 0.96 - 0.08 * k.yure()).swell(() -> k.hashiru() ? 1 : 0.72).fade(5, 8);
        BrushTrail mizo = new BrushTrail(DaiButai.HIKU, 46);
        Vec3[] was = {k.shin(0)};
        FxStyle ha = FxStyle.texture(NkId.of("textures/yasha/keidai.png")).window(0, 0.5F, 0.25F, 0.75F).glow(0).bloom(0).lit(0.6F);
        c.draw(-1, (d, t, a) -> {
            if (k.mode() != Tsurigane.KOMA) {
                mizo.draw(d);
                return;
            }
            Tsurigane.Sugata s = k.sugata(d.partial());
            Vec3 top = s.up().scale(-1), p = k.shin(d.partial());
            boolean go = k.hashiru();
            Vec3 way = p.subtract(was[0]).multiply(1, 0, 1);
            if (way.length() > 0.02) {
                Vec3 q = way.normalize();
                mizo.add(d.time(), p.add(0, 0.05, 0), new Vec3(-q.z, 0, q.x), 0.24F);
                was[0] = p;
            }
            mizo.draw(d);
            float on = Math.min(1, a / 4F);
            d.at(p).standOn(top).push();
            d.lathe(SUJI.heat(go ? 1.25F : 1.05F).alpha(0.92F * on), 40, 14, (u, v, o) -> {
                float y = 0.5F + 2.62F * v;
                o.set(hankei(y) + 0.05F, y, 1, 0.45F + 0.4F * v);
            });
            for (int i = 0; i < 3; i++) {
                float y = i == 0 ? 3.05F : i == 1 ? 1.95F : 0.98F, w = i == 0 ? 0.16F : 0.08F, r = hankei(y) + 0.10F;
                d.lathe(HANE.alpha((i == 0 ? 0.95F : 0.55F) * on), 40, 1, (u, v, o) -> o.set(r + 0.03F * v, y - w * 0.5F + w * v, 1, 0.65F + 0.35F * v));
            }
            d.pop();
            // 裾を巻く風
            d.at(p);
            for (int i = 0; i < 2; i++) {
                float r0 = 0.7F + 0.5F * i, r1 = 2.0F + 0.7F * i, h = 0.9F + 0.6F * i;
                d.lathe(KAZE.alpha((go ? 0.55F : 0.40F) * on * (1 - 0.35F * i)).erode(0.18F + 0.15F * i), 44, 4, (u, v, o) -> o.set(Mth.lerp(v * v, r0, r1) + 0.12F * Mth.sin(u * 12.57F + a * 0.7F), 0.05F + h * v, 1, 0.75F - 0.35F * v));
            }
            d.light(p.add(0, 0.3, 0), go ? 6 : 4, 0xFFA850, go ? 1.6F : 1.0F);
        });
        c.every(400, n -> {
            if (k.mode() != Tsurigane.KOMA) return;
            boolean go = k.hashiru();
            Vec3 p = k.shin(0);
            c.emit(FxStyle.spark().ramp(DaiButai.HIKU)).glow(0.95F).bloom(0.7F).at(p.add(0, 0.08, 0)).ring(0.10F, 0.06F).tangent().lift(0.05F).speed(0.14F, go ? 0.55F : 0.34F).gravity(0.016F).drag(0.95F).life(6, 15).size(0.014F, 0.032F).streak(2.4F).burst(go ? 12 : 5);
            if (n % 2 == 0) c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(p.add(0, 0.15, 0)).ring(0.7F, 0.3F).tangent().lift(0.02F).speed(0.08F, 0.22F).drag(0.92F).life(12, 26).size(0.20F, go ? 0.65F : 0.42F).burst(go ? 5 : 2);
            if (n % 5 == 0) c.emit(ha).at(p.add(0, 0.3, 0)).ring(1.5F, 0.6F).tangent().lift(0.10F).speed(0.16F, 0.30F).orbit(7).drag(0.98F).gravity(0.004F).life(24, 46).size(0.16F, 0.26F).tumble().spin(-9, 9).burst(2);
        });
    }

    /** 回り始めに、葉と砂が独楽を芯にして天まで巻き上がる */
    private static void tsumuji(DaiButai b, FxContext c, Tsurigane k) {
        FxStyle ha = FxStyle.texture(NkId.of("textures/yasha/keidai.png")).window(0, 0.5F, 0.25F, 0.75F).glow(0).bloom(0).lit(0.7F);
        FxStyle s = FxStyle.tile("flow", "noise").ramp(DaiButai.TSUCHI).glow(0.10F).bloom(0).lit(0.55F).uvA(3, 1).uvB(4, 2).scrollA(-0.10F, 0.04F).scrollB(-0.16F, 0.02F).edge(0, 0.30F).soft(0);
        c.draw(66, (d, t, a) -> {
            Vec3 p = k.mode() == Tsurigane.KOMA ? k.shin(d.partial()) : c.pos;
            float up = CoreCurve.out(a / 16F), gone = CoreCurve.smooth((a - 38) / 28F);
            d.at(p);
            for (int i = 0; i < 2; i++) {
                float w = 1 + 0.55F * i;
                d.tornado(s.erode(0.24F + 0.14F * i + 0.7F * gone).alpha(0.55F * (1 - gone)), 1.3F * w, 4.6F * w * up, 12.5F * up, 0.55F, 1.6F + i);
            }
        });
        for (int i = 0; i < 12; i++) {
            int n = i;
            c.after(1 + 2 * i, () -> c.emit(ha).at(k.shin(0).add(0, 0.3 + 0.2 * n, 0)).ring(1.5F + 0.12F * n, 0.8F).tangent().lift(0.24F).speed(0.10F, 0.26F).orbit(9).drag(0.985F).life(40, 70).size(0.16F, 0.30F).tumble().spin(-9, 9).burst(9));
        }
    }

    /** 狙いの線。伸び切って、縁が締まり、独楽が通り過ぎると冷める */
    private static void sen(FxContext c) {
        Vec3 a0 = c.pos, d0 = c.target.subtract(a0).multiply(1, 0, 1), f = d0.normalize(), r = new Vec3(-f.z, 0, f.x);
        float len = (float) d0.length() + 0.6F, wait = c.param(0, 8), run = c.param(1, 14);
        FxGround g = c.ground(20);
        NkSounds.play(c.level, a0.add(0, 1, 0), "yasha.dai.fuchi", 1, 0.72F);
        c.after(Math.round(wait), () -> {
            NkSounds.play(c.level, a0.add(0, 1.2, 0), "yasha.dai.furu", 1.1F, 1.15F);
            FxScreen.shake(0.35F, 7, a0, 18);
        });
        c.draw(Math.round(wait + run) + 6, (d, t, a) -> {
            float in = CoreCurve.out(a / 5F), gone = CoreCurve.clamp((a - wait - run + 2) / 7F), past = CoreCurve.clamp((a - wait) / run), end = len * in, set = a >= 5 ? 1 : 0.7F;
            d.at(a0);
            obi(d, SEN.erode(0.30F + 0.6F * gone).alpha((0.34F + 0.16F * Mth.sin(a * 1.6F)) * (1 - gone)), a0, f, r, 0, end, -1.25F, 1.25F, g, past);
            for (int i = -1; i <= 1; i += 2) obi(d, FUCHI.erode(0.04F + 0.8F * gone).alpha(set * (1 - gone)), a0, f, r, 0, end, i * 1.25F - 0.07F, i * 1.25F + 0.07F, g, past);
            // 先の矢じり
            obi(d, FUCHI.erode(0.04F + 0.8F * gone).alpha(set * (1 - gone)), a0, f, r, Math.max(0, end - 0.14F), end, -1.32F, 1.32F, g, 0);
        });
    }

    private static void obi(dev.kiso.ninkai.client.fx.FxDraw d, FxStyle s, Vec3 o, Vec3 f, Vec3 r, float a, float b, float l0, float l1, FxGround g, float past) {
        int n = Math.max(2, Math.round((b - a) * 1.4F));
        d.cloth(s, n, 2, (u, v, p) -> {
            double m = Mth.lerp(u, a, b), q = Mth.lerp(v, l0, l1), x = o.x + f.x * m + r.x * q, z = o.z + f.z * m + r.z * q;
            p.set((float) (x - o.x), (float) (Math.max(g.height(x, z), o.y) - o.y) + 0.07F, (float) (z - o.z));
            p.heat = 0.9F;
            p.alpha = u < past - 0.05F ? 0.25F : 1;
        });
    }

    /** 弾いた。鐘が鳴り、火花が線になって散る */
    private static void hajiku(FxContext c) {
        Vec3 at = c.pos.subtract(c.dir.scale(1.0));
        int good = Math.round(c.param(0, 1));
        NkSounds.play(c.level, at, "yasha.dai.koma_hajiku", 1.2F, 0.94F + 0.10F * good);
        c.emit(FxStyle.spark().ramp(DaiButai.HIKU)).glow(1).bloom(0.8F).at(at).dir(c.dir.scale(-1), 70).speed(0.2F, 0.9F).gravity(0.016F).drag(0.92F).life(9, 24).size(0.02F, 0.055F).streak(2.4F).burst(110);
        c.light(9, 0xFFC878, 2.2F, 9);
        DaiButai.hoop(c, at, DaiButai.HIKU, 0.4F, 4.2F, 12);
        DaiButai.hoop(c, at, DaiButai.TAKA, 0.2F, 2.4F, 9);
        Ishidatami.beat(c.pos, 2.6F);
        FxScreen.shake(0.5F, 7, at, 16);
        if (c.targetEntity() != Minecraft.getInstance().player) return;
        Sakuga.arm(6);
        Sakuga.hold(3, 0.05F);
        FxScreen.flash(0xFFE0A0, 0.30F, 5);
        c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 2, 3, 0x1A0E08, 0xFFDCA0));
    }

    /** 皿のように回りながら倒れる。間の詰まっていく唸りの終わりに、どん、と寝る */
    private static void taore(FxContext c) {
        int n = Math.round(c.param(0, 40));
        Vec3 at = c.pos;
        FxGround g = c.ground(5);
        NkSounds.play(c.level, at.add(0, 1, 0), "yasha.dai.koma_taoreru", 1.2F, 1);
        FxStyle s = FxStyle.tile("fude", "noise").ramp(DaiButai.TSUCHI).glow(0.05F).bloom(0).lit(0.7F).uvA(5, 1).uvB(6, 1).edge(0, 0.35F).soft(0);
        for (int i = 0; i < 6; i++) {
            int w = Math.round(n * (1 - (float) Math.pow(0.62, i + 1)));
            c.after(w, () -> {
                Ishidatami.beat(at, 1.2F);
                c.draw(9, (d, t, a) -> d.groundRing(s.erode(0.15F + 0.8F * t).alpha(1 - t), at, 1.0F + 1.8F * CoreCurve.out(t), 1.5F + 2.2F * CoreCurve.out(t), 0.10F, g));
                c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(at.add(0, 0.15, 0)).ring(1.4F, 0.3F).outward().speed(0.06F, 0.18F).drag(0.90F).life(10, 22).size(0.20F, 0.5F).burst(9);
            });
        }
        c.after(n, () -> DaiButai.ochiru(c, 1.3F));
    }
}
