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
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.client.yasha.YashaOugi;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import dev.kiso.ninkai.entity.yasha.daishou.Hyoushi;
import dev.kiso.ninkai.entity.yasha.daishou.Kodamanomi;
import dev.kiso.ninkai.entity.yasha.daishou.Tsurigane;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 木霊呑みの絵。口へ流れ込む風と葉、鐘の形をした音、家ほどの最後の一つ */
final class KodamaFx {
    /** 音の体: 焦げ茶から、燭の色、白 */
    static final FxRamp KOE = FxRamp.stops(0F, 0x3A2008, 0.30F, 0xA06820, 0.58F, 0xF0C46C, 0.82F, 0xFFF0C0, 1F, 0xFFFFFF);
    private static final FxStyle KARADA = FxStyle.tile("flow", "noise").ramp(KOE).glow(0.55F).bloom(0.45F).uvA(3, 2).uvB(5, 2).scrollA(0, -0.12F).fresnel(0.75F, 0.45F).edge(0, 0.06F).soft(0), OBI = FxStyle.tile("fude", "noise").ramp(KOE).glow(0.7F).bloom(0.6F).uvA(4, 1).uvB(6, 1).edge(0, 0.25F).soft(0);
    private static final FxStyle SUI = FxStyle.tile("flow", "noise").ramp(DaiButai.TSUCHI).glow(0.12F).bloom(0).lit(0.5F).uvA(5, 1).uvB(7, 1.5F).scrollA(0.03F, 0.11F).scrollB(-0.02F, 0.16F).edge(0, 0.40F).soft(0), WA = FxStyle.tile("fude", "noise").ramp(KOE).glow(0.35F).bloom(0.25F).uvA(4, 1).uvB(5, 1).edge(0, 0.35F).soft(0);
    private static final FxStyle SEN = FxStyle.tile("flow", "noise").ramp(KOE).glow(0.45F).bloom(0.3F).uvA(4, 1).uvB(6, 2).scrollA(-0.14F, 0).edge(0.04F, 0.08F).soft(0), FUCHI = FxStyle.tile("fude").ramp(KOE).glow(0.7F).bloom(0.6F).uvA(7, 1).edge(0.02F, 0.2F).soft(0);

    private KodamaFx() {}

    static void register() {
        FxRegistry.register("yasha/dai/kodama", KodamaFx::haku);
        FxRegistry.register("yasha/dai/kodama_sen", KodamaFx::sen);
        FxRegistry.register("yasha/dai/kodama_nomu", KodamaFx::nomu);
        YashaOugi.register("daishoubou.kodama", (butai, l, ticks) -> {
            DaiButai b = (DaiButai) butai;
            Vec3 h = b.who.position(), f = b.toward(), r = new Vec3(-f.z, 0, f.x);
            l.gaze(1, 8, () -> b.at(0, 2.0, 0.8), 0.9F, 0, 0.1F).gaze(15, 8, () -> kuchi(b), 0.95F, 3, -0.15F).gaze(ticks - 8, 8, null, 0);
            Stage.shine(KomaganeFx.oku(h, f, r, 2.6, 2.4, 7.0), 16, 0xFFDCB0, 0.55F, 2, ticks - 6, 10).shade(0);
            // 背から回ってきた鐘の口が、目の前で止まる
            l.cut(17).from(KomaganeFx.oku(h, f, r, 2.0, 0.55, 5.6)).to(KomaganeFx.oku(h, f, r, 1.1, 1.0, 5.0)).look(KomaganeFx.oku(h, f, r, 0, 1.9, 1.0)).fov(0.10F, 0.02F).roll(-4, 0).free();
            // 鐘の腹の中から。丸い口の向こうに、挑む者が立っている
            l.cut(17).from(() -> naka(b, 2.15)).to(() -> naka(b, 1.55)).look(() -> b.who.foe() == null ? kuchi(b).add(f) : b.who.foe().position().add(0, 1.1, 0)).fov(0.10F, 0.22F).roll(0, 5).wipe(Sakuga.Wipe.SUMI, 6, 0x0C0806).free();
            // 真横。葉も砂も、口へ流れていく
            l.cut(ticks - 34).from(KomaganeFx.oku(h, f, r, -7.4, 1.0, 5.4)).to(KomaganeFx.oku(h, f, r, -7.8, 1.3, 6.2)).look(KomaganeFx.oku(h, f, r, 0, 1.9, 3.4)).lookTo(KomaganeFx.oku(h, f, r, 0, 2.0, 4.2)).fov(0.12F, 0.18F).roll(2, 0).free();
            l.out(8);
        });
    }

    private static Vec3 naka(DaiButai b, double deep) {
        Tsurigane k = b.kane();
        if (k == null) return b.at(0, 2, 0);
        Tsurigane.Sugata s = k.sugata(DaiButai.koma());
        return s.at().add(s.up().scale(deep));
    }

    private static Vec3 kuchi(DaiButai b) {
        return naka(b, -0.1);
    }

    static void begin(DaiButai b, int late) {
        Tsurigane k = b.kane();
        if (k == null) return;
        FxContext c = b.fx(b.who.position(), DaiButai.UE);
        long now = b.who.level().getGameTime();
        int p = Hyoushi.period(b.who), end = (int) Math.max(1, b.who.moveAt() + Math.round(b.who.moveArg()) + 2L * p - now), start = Math.max(0, 16 - late);
        if (late > 60 || end < 6) return;
        FxStyle ha = FxStyle.texture(NkId.of("textures/yasha/keidai.png")).window(0, 0.5F, 0.25F, 0.75F).glow(0).bloom(0).lit(0.6F);
        java.util.function.BooleanSupplier on = () -> !b.who.isRemoved() && b.now() == DaiShibai.KODAMA && b.who.level().getGameTime() < now + end;
        c.after(Math.max(1, start), () -> LoopSound.follow(b.who, "yasha.dai.kodama_sui", 1.2F, on).fade(12, 4).pitch(() -> 0.92 + 0.16 * CoreCurve.clamp((b.who.level().getGameTime() - now) / (float) end)));
        c.draw(start, end - start, (d, t, a) -> {
            if (!on.getAsBoolean()) return;
            Tsurigane.Sugata s = k.sugata(d.partial());
            Vec3 f = s.up().scale(-1), m = s.at();
            float in = CoreCurve.smooth(a / 26F), gone = CoreCurve.clamp((t - 0.96F) / 0.04F);
            d.at(m).face(f);
            d.cone(SUI.erode(0.20F + 0.8F * gone).alpha(0.42F * in), 1.0F, 6.2F, 11.5F);
            d.cone(SUI.erode(0.34F + 0.6F * gone).alpha(0.34F * in), 0.8F, 3.4F, 8.0F);
            // 縮みながら吸い込まれていく輪
            for (int i = 0; i < 4; i++) {
                float q = Mth.frac(a / 30F + i / 4F), far = 9.5F * (1 - q) * (1 - 0.35F * q), r = 1.0F + 0.42F * far;
                d.at(m.add(f.scale(far))).face(f).rotX(90).ring(WA.erode(0.30F + 0.5F * (1 - q)).alpha(0.75F * in * Math.min(1, q * 5) * (1 - gone)), r * 0.93F, r);
            }
            d.light(m.add(f.scale(0.6)), 5, 0xFFD080, 0.8F * in);
        });
        c.every(end, n -> {
            if (n < start || !on.getAsBoolean()) return;
            Tsurigane.Sugata s = k.sugata(0);
            Vec3 f = s.up().scale(-1), m = s.at(), far = m.add(f.scale(8.5));
            boolean full = n > start + 24;
            c.emit(FxStyle.spark().ramp(DaiButai.TSUCHI)).matte().at(far).box(5, 2.6F, 5).dir(f.scale(-1), 10).speed(0.1F, 0.2F).attract(() -> k.sugata(0).at(), full ? 0.10F : 0.05F, 0.8F).life(18, 30).size(0.03F, 0.07F).streak(2.6F).burst(full ? 12 : 5);
            if (n % 2 == 0) c.emit(ha).at(far.add(0, -1.6, 0)).box(5.5F, 0.6F, 5.5F).dir(f.scale(-1).add(0, 0.4, 0), 25).speed(0.05F, 0.16F).attract(() -> k.sugata(0).at(), full ? 0.075F : 0.04F, 0.9F).life(24, 40).size(0.16F, 0.28F).tumble().spin(-10, 10).burst(full ? 4 : 2);
            LocalPlayer q = Minecraft.getInstance().player;
            if (q == null || n % 6 != 0 || !b.mine() || !full) return;
            Vec3 e = q.position().subtract(b.who.position()).multiply(1, 0, 1);
            if (e.length() < Kodamanomi.SUI && e.normalize().dot(f.multiply(1, 0, 1).normalize()) > 0.55) {
                FxScreen.vignette(0x140C06, 0.34F, 6, 8);
                FxScreen.shake(0.12F, 7);
            }
        });
    }

    /** 刃か術が、音ごと呑まれた */
    private static void nomu(FxContext c) {
        int n = Math.round(c.param(0, 1));
        NkSounds.play(c.level, c.pos, "yasha.dai.kodama_nomu", 1.1F, 0.86F + 0.07F * n);
        c.draw(9, (d, t, a) -> {
            float r = Mth.lerp(CoreCurve.in(t), 2.0F, 0.5F);
            d.at(c.pos.add(c.dir.scale(1.2 * (1 - t)))).face(c.dir).rotX(90).ring(OBI.erode(0.1F + 0.4F * t).alpha(1 - 0.4F * t), r * 0.78F, r);
        });
        c.light(6, 0xFFD890, 1.6F, 8);
        // 腹の中で、呑んだ数だけ灯る
        DaiButai b = DaiButai.of(c);
        if (b != null) c.emit(FxStyle.spark().ramp(KOE)).glow(0.9F).bloom(0.6F).at(b.at(0, 1.4, 0.4)).sphere(0.5F).outward().speed(0.04F, 0.12F).drag(0.9F).life(8, 16).size(0.03F, 0.05F).burst(6 + 4 * n);
    }

    /** 吐く線。伸び切ったら、もう動かない */
    private static void sen(FxContext c) {
        Vec3 o = c.pos, f = c.dir, r = new Vec3(-f.z, 0, f.x);
        float wait = c.param(0, 11), len = c.param(1, 17), wide = c.param(2, 1.05F);
        FxGround g = c.ground(24);
        boolean oo = wide > 2;
        NkSounds.play(c.level, o.add(0, 1, 0), "yasha.dai.fuchi", 1, oo ? 0.62F : 1.0F);
        c.draw(Math.round(wait) + 5, (d, t, a) -> {
            float in = CoreCurve.out(a / 4F), gone = CoreCurve.clamp((a - wait) / 5F), end = len * in;
            d.at(o);
            KomaganeFx.obi(d, SEN.erode(0.34F + 0.6F * gone).alpha((oo ? 0.55F : 0.40F) * (1 - gone)), o, f, r, 0, end, -wide, wide, g, 0);
            for (int i = -1; i <= 1; i += 2) KomaganeFx.obi(d, FUCHI.erode(0.04F + 0.8F * gone).alpha(1 - gone), o, f, r, 0, end, i * wide - 0.06F, i * wide + 0.06F, g, 0);
        });
    }

    /** 鐘の形をした音が飛ぶ。大きい一つは、石畳を割りながら進む */
    private static void haku(FxContext c) {
        boolean oo = c.param(0, 0) > 0.5F;
        int n = Math.round(c.param(1, 1));
        float v = (float) (oo ? Kodamanomi.OO_HAYASA : Kodamanomi.HAYASA), reach = (float) (oo ? Kodamanomi.OO_TODOKU : Kodamanomi.TODOKU), big = oo ? 2.5F : 0.62F, high = oo ? 2.3F : 0.45F;
        Vec3 f = c.dir, o = c.pos;
        NkSounds.play(c.level, o, oo ? "yasha.dai.kodama_oo" : "yasha.dai.kodama_haku", oo ? 1.4F : 1.1F, oo ? 1 : 0.84F + 0.09F * Math.min(8, n), 0);
        DaiButai.hoop(c, o.add(0, 0.4, 0), KOE, 0.6F, oo ? 7 : 2.6F, oo ? 14 : 8);
        c.light(oo ? 14 : 7, 0xFFD890, oo ? 2.6F : 1.4F, 8);
        c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(o).dir(f, 50).speed(0.12F, oo ? 0.7F : 0.32F).drag(0.88F).life(12, 26).size(0.25F, oo ? 1.1F : 0.5F).burst(oo ? 36 : 9);
        FxScreen.shake(oo ? 1.1F : 0.3F, oo ? 14 : 5, o, 26);
        int life = Math.round(reach / v);
        float born = oo ? 5 : 2;
        c.draw(life + 3, (d, t, a) -> {
            float q = Math.min(a * v, reach), in = CoreCurve.back(Math.min(1, (a + 1) / born)), gone = CoreCurve.clamp((a - life + 3) / 5F), s = big * in;
            Vec3 p = o.add(f.scale(q)).add(0, high, 0);
            for (int i = 0; i < 3; i++) {
                float k = 1 - 0.13F * i;
                Vec3 e = p.subtract(f.scale(i * 0.9 * big));
                if (e.subtract(o).dot(f) < -0.2) break;
                kane(d, e, f, s * k, KARADA.erode(0.02F + 0.20F * i + 0.7F * gone).alpha((1 - 0.34F * i) * (1 - gone)), a);
            }
            // 口の縁の太い輪
            d.at(p.add(f.scale(1.56 * s))).face(f).rotX(90).ring(OBI.erode(0.04F + 0.8F * gone).alpha(1 - gone), 1.02F * s, 1.24F * s);
            d.light(p, oo ? 9 : 4, 0xFFD890, oo ? 2.0F : 1.0F);
        });
        c.every(life, a -> {
            Vec3 p = o.add(f.scale(a * v)), r = new Vec3(-f.z, 0, f.x);
            if (oo) {
                Ishidatami.beat(p, 1.5F);
                for (int i = -1; i <= 1; i += 2) c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(p.add(r.scale(2.4 * i)).add(0, -0.9, 0)).dir(r.scale(i).add(0, 0.8, 0), 25).speed(0.10F, 0.30F).drag(0.90F).life(14, 30).size(0.35F, 1.0F).burst(4);
            } else if (a % 2 == 0) c.emit("smoke_billow").ramp(DaiButai.TSUCHI).matte().at(p.add(0, -1.0, 0)).upward(40).speed(0.03F, 0.10F).drag(0.9F).life(8, 18).size(0.12F, 0.32F).burst(2);
        });
    }

    private static void kane(FxDraw d, Vec3 at, Vec3 f, float s, FxStyle style, float a) {
        d.at(at).standOn(f).scale(s).lathe(style, 32, 12, (u, w, o) -> {
            float y = 3.12F * w, wob = 1 + 0.05F * Mth.sin(a * 1.7F - w * 7);
            o.set(KomaganeFx.hankei(y) * wob, y - 1.56F, 1, 0.42F + 0.5F * w);
        });
    }
}
