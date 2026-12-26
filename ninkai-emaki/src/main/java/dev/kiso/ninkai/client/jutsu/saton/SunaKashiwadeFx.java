package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.SunaKashiwade.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 砂遁・砂柏手の見た目 */
final class SunaKashiwadeFx {
    private static final FxRamp SUNA = SunaNami.SUNA;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final float OOKISA = 1.3F;
    /** 術者ごとの、いま立っている両手 */
    private static final Map<Entity, Ryoute> IMA = new WeakHashMap<>();

    private SunaKashiwadeFx() {}

    static void register() {
        FxRegistry.register("saton/sunakashiwade/te", SunaKashiwadeFx::te);
        FxRegistry.register("saton/sunakashiwade/nido", SunaKashiwadeFx::nido);
        FxRegistry.register("saton/sunakashiwade/tegata", SunaKashiwadeFx::tegata);
    }

    private static final class Ryoute {
        final FxModel m = new FxModel("jutsu/suna_te");
        final FxStyle hada = m.plain().lit(1).glow(0).bloom(0);
        /** 二度目を打ち始めた時刻（te の age）。まだなら -1 */
        float nido = -1;
    }

    // ------------------------------------------------------------ 両手

    private static void te(FxContext c) {
        Vec3 at = c.target, f = c.dir, r = new Vec3(-f.z, 0, f.x);
        FxGround g = FxGround.around(c.level, at, 6);
        Ryoute q = new Ryoute();
        if (c.entity() != null) IMA.put(c.entity(), q);
        int[] now = {0};
        // 打った手は、砂に戻りながら沈む。二度目を打てば、そのぶん長く残る
        c.draw(HAERU, NOKORU + 60, (d, t, age) -> {
            now[0] = (int) age;
            float end = q.nido >= 0 ? q.nido + NIDO + 26 : NOKORU, gone = CoreCurve.in((age - end) / 20F);
            if (gone >= 1) return;
            q.m.draw(d.at(at.add(0, -3.4 * gone, 0)).face(f), OOKISA, q.hada);
        });
        c.after(HAERU, () -> q.m.play("suna_te/utsu"));
        NkSounds.play(c.level, at, "saton.kashiwade.haeru", 2.4F, 1);
        // 生える所: 砂が輪になって盛り上がり、腕を伝って流れ落ちる
        FxStyle mori = FxStyle.tile("noise", "flow").uvA(5, 1).calm(0.6F).ramp(SUNA).glow(0).bloom(0).lit(0.8F).soft(0).solid(true).edgeSoft(0.3F);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 p = at.add(r.scale(2.95 * s)), foot = new Vec3(p.x, g.height(p.x, p.z), p.z);
            c.draw(NOKORU + 50, (d, t, age) -> {
                float up = CoreCurve.back(age / 7F), gone = CoreCurve.smooth((age - NOKORU - 22) / 26F);
                d.at(foot.add(0, -0.06, 0)).lathe(mori.erode(gone), 28, 9, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, z = 1.5F * (1 - v) * (0.35F + 0.65F * up) * (1 + 0.10F * Mth.sin(a * 3 + 2) + 0.06F * Mth.sin(a * 7));
                    o.set(Math.max(0.01F, z), 0.62F * up * (1 - gone) * (float) Math.pow(Mth.sin(Math.min(1, v * 1.25F) * Mth.HALF_PI), 1.3) + 0.03F * Mth.sin(v * 22 - age * 0.3F), 1, 0.80F + 0.35F * v + 0.1F * Mth.sin(a - 0.8F));
                });
            });
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(foot.add(0, 0.2, 0)).ring(0.7F, 0.25F).upward(24).speed(0.12F, 0.32F).gravity(0.035F).life(12, 24).size(0.04F, 0.10F).pickFrame().rate(12, 9);
            c.emit("smoke_sand").ramp(SUNA).matte().at(foot.add(0, 0.2, 0)).ring(0.9F, 0.2F).outward().speed(0.04F, 0.12F).drag(0.9F).life(12, 24).size(0.4F, 0.9F).alpha(0.6F, Curve.HOLD_FADE).rate(1.6F, 9);
            // 開いている間、指から細く落ち続ける砂
            Vec3 yubi = foot.add(r.scale(0.35 * s));
            c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(yubi.add(0, 2.4, 0)).box(0.25F, 0.9F, 0.8F).upward(180).speed(0, 0.02F).gravity(0.022F).life(14, 24).size(0.03F, 0.07F).streak(1.3F).pickFrame().after(8).rate(5, 9);
        }
        c.after(UTSU, () -> pan(c, at, f, r, g, 1));
        c.every(NOKORU + 90, t -> {
            float end = HAERU + (q.nido >= 0 ? q.nido + NIDO + 26 : NOKORU);
            if (t < end || t > end + 20) return;
            if (t == Math.round(end)) NkSounds.play(c.level, at, "saton.kashiwade.kuzure", 2.0F, 1);
            for (int s = -1; s <= 1; s += 2) c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(at.add(r.scale(0.55 * s)).add(0, 1.7 * (1 - (t - end) / 22F), 0)).box(0.35F, 1.4F * (1 - (t - end) / 24F), 0.7F).upward(180).speed(0, 0.05F).gravity(0.03F).life(12, 22).size(0.04F, 0.11F).streak(1.2F).pickFrame().burst(9);
        });
        if (c.mine()) {
            c.after(UTSU - 5, () -> Stage.hush(5));
        }
    }

    private static void nido(FxContext c) {
        Vec3 at = c.target, f = c.dir, r = new Vec3(-f.z, 0, f.x);
        Ryoute q = c.entity() == null ? null : IMA.get(c.entity());
        if (q != null && q.nido < 0) {
            // 前の動きの続きから開く
            q.nido = UTSU + 4;
            q.m.play("suna_te/nido");
        }
        if (c.mine()) c.after(NIDO - 3, () -> Stage.hush(3));
        c.after(NIDO, () -> pan(c, at, f, r, FxGround.around(c.level, at, 7), 1.28F));
    }

    // ------------------------------------------------------------ パン

    private static void pan(FxContext c, Vec3 at, Vec3 f, Vec3 r, FxGround g, float k) {
        Vec3 te = at.add(0, 2.3, 0);
        NkSounds.play(c.level, te, "saton.kashiwade.pan", 4F, k > 1.1F ? 0.92F : 1);
        FxScreen.shake(0.55F * k, 7, at, 26);
        if (FxScreen.near(at, 16) > 0.3F) FxScreen.radialBlur(0.16F, 4);
        // 手の間から、押し出された砂が一枚の円い幕になって立つ（両手の合わせ目の面）
        FxStyle maku = FxStyle.tile("noise", "noise").uvA(6, 2.4F).uvB(13, 5).calm(0.62F).ramp(SUNA).glow(0).bloom(0).lit(0.95F).soft(0).solid(true).edgeSoft(0.12F);
        for (int s = -1; s <= 1; s += 2) {
            int muki = s;
            // 幕は二枚。先へゆくほど左右へ反って、どこから見ても花のように開く
            c.draw(15, (d, t, age) -> {
                float run = CoreCurve.out((age + 0.8F) / 6F);
                d.at(te).standOn(r).lathe(maku, 44, 8, (u, v, o) -> {
                    float a = u * Mth.TWO_PI, hi = 0.80F + 0.16F * Mth.sin(a * 5 + muki) + 0.12F * Mth.sin(a * 11 + 2 * muki), q = k * (0.6F + (0.7F + 2.3F * v) * run * hi);
                    o.set(q, muki * (0.10F + (0.25F + 1.15F * run) * v * v * k) + 0.07F * Mth.sin(a * 9 + v * 6) * v, 1, 1.02F - 0.22F * v + 0.16F * Mth.sin(v * 17 - age * 0.9F + 0.8F * Mth.sin(a * 3)));
                    o.erode = Mth.clamp(CoreCurve.smooth((age - 2.5F - 2 * (1 - v)) / 9F) + 0.50F * CoreCurve.smooth((v - 0.6F) / 0.4F) + 0.12F, 0, 1);
                });
            });
        }
        // 地をなめる輪。内の輪は濃く、外の輪は薄く速い
        FxStyle wa = FxStyle.tile("noise", "flow").uvA(14, 1).calm(0.5F).ramp(SUNA).heat(1.05F).glow(0).bloom(0).lit(0.9F).soft(0.3F).edge(0, 0.35F);
        for (int i = 0; i < 2; i++) {
            int n = i;
            c.draw(i * 2, 15, (d, t, age) -> {
                float q = k * Mth.lerp(CoreCurve.out(t), 0.6F, 4.6F - 1.5F * n);
                d.groundRing(wa.alpha(0.95F - 0.25F * n).erode(t * t), at, q, q + 0.8F * k, (0.75F - 0.25F * n) * k * (1 - t), g);
            });
        }
        c.draw(9, (d, t, age) -> d.warpRing(te, (1 + 5.5F * CoreCurve.out(t)) * k, 0.6F, 0.14F, 0.8F * (1 - t)));
        // 音の形: 前後へ抜ける、尖った砂の舌
        FxStyle shita = FxStyle.tile("noise", "flow").uvA(1, 2.4F).calm(0.65F).ramp(SUNA).glow(0).bloom(0).lit(0.9F).soft(0).solid(true);
        c.draw(9, (d, t, age) -> {
            float open = CoreCurve.out((age + 0.7F) / 2.4F), er = CoreCurve.smooth((age - 2) / 6.5F);
            d.at(te).standOn(r);
            for (int i = 0; i < 10; i++) {
                float l = k * (1.9F + 1.1F * SunaNami.hash(i + 3)) * open;
                d.push().rotY(36 * i + 14 * SunaNami.hash(i)).move(0, 0, 0.5F).petal(shita.heat(1.15F - 0.3F * t), l, l * 0.11F, 4, -6, 0.2F, 0.3F, er).pop();
            }
        });
        for (int s = -1; s <= 1; s += 2) c.emit("sand_grain").ramp(SUNA).matte().heat(1.5F).at(te).sphere(0.7F).dir(f.scale(s).add(0, 0.35, 0), 46).speed(0.16F, 0.46F).drag(0.95F).gravity(0.026F).life(14, 28).size(0.04F, 0.11F).streak(1.4F).pickFrame().burst(Math.round(32 * k));
        c.emit("smoke_sand").ramp(SUNA).matte().at(at.add(0, 0.3, 0)).ring(1.0F, 0.4F).outward().speed(0.10F, 0.26F).drag(0.88F).life(16, 30).size(0.7F, 1.35F).sizeCurve(Curve.POP).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).burst(14);
    }

    // ------------------------------------------------------------ 手形

    /** 体の左右に残った砂の手形。歩くたびに砂をこぼし、下から崩れて消える */
    private static void tegata(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        FxStyle kata = FxStyle.sprite("suna_tegata").ramp(SUNA).heat(1.1F).glow(0).bloom(0).lit(1).soft(0);
        float yaw0 = e.getVisualRotationYInDegrees();
        Vec3 r = new Vec3(-c.dir.z, 0, c.dir.x);
        c.draw(TEGATA, (d, t, age) -> {
            if (!e.isAlive()) return;
            // 体の向きが変われば、付いた所も一緒に回る
            float turn = -(e.getVisualRotationYInDegrees() - yaw0) * Mth.DEG_TO_RAD, h = e.getBbHeight(), w = e.getBbWidth();
            Vec3 o = r.yRot(turn), p = e.getPosition(d.partial());
            float born = 0.7F + 0.3F * CoreCurve.back(age / 4F), gone = CoreCurve.smooth((age - TEGATA + 24) / 24F), z = Math.max(0.42F, Math.min(1.6F, h * 0.30F)) * born;
            for (int s = -1; s <= 1; s += 2) d.at(p.add(o.scale(s * (w * 0.5 + 0.06))).add(0, h * 0.60, 0)).face(o.scale(s)).quad(kata.erode(gone), s * z, z);
        });
        c.every(TEGATA - 10, t -> {
            if (!e.isAlive() || t % 3 != 0) return;
            double go = e.position().subtract(e.xOld, e.yOld, e.zOld).horizontalDistance();
            for (int s = -1; s <= 1; s += 2) c.emit("sand_grain").ramp(SUNA).matte().heat(1.4F).at(e.position().add(r.scale(s * e.getBbWidth() * 0.55)).add(0, e.getBbHeight() * 0.5, 0)).sphere(0.16F).upward(180).speed(0, 0.02F).gravity(0.022F).life(12, 20).size(0.03F, 0.07F).pickFrame().burst(go > 0.02 ? 4 : 2);
        });
    }
}
