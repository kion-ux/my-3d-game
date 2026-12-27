package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.hyoton.Rikka;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 六花・天蓋。
 * 題: 群青の冬空を覆う、たった一ひらの雪。
 * 流れ: 指先に雪がとまる → 放り上げる → 空で 枝・横枝・羽 が鈴の音とともに育つ → 放つと膜が張って日が虹に割れる(0〜8)
 *   → 音もなく下りてくる(4〜56)。通り過ぎた高さの物から凍る → 腰の高さで止まる → 一息(73) → ひび(75〜87) → 鈴ひとつ(87)、七十二片がほどけて光の粉になる → 最後の一ひらが指先へ帰る。
 * 見せ場: 三人称は真上から見た結晶と、その枝の間に凍った敵。一人称は、目の下いっぱいに広がる氷の野。
 */
final class RikkaFx {
    private static final int TOMARU = Rikka.TOMARU, FUKU = Rikka.FUKU, HIBI = Rikka.HIBI, RIN = Rikka.RIN, KAERU = RIN + 24, TSUKU = RIN + 48, KIERU = RIN + 330;
    static final SkyTone FUYU = SkyTone.of(0x08154A, 0x1F4FA8, 0xBFE0F7).glow(0xFFF7E6, 0.85F).streak(0xDDEEFF, 0.05F).cloud(0, 0x5E86C0, 0xF2FAFF).stars(0.10F).land(0xCFE2FF, 0.42F, 0.24F).dim(0.05F).haze(0.10F);
    private static final Map<Integer, Tengai> NOW = new HashMap<>();
    private static boolean shots;

    private RikkaFx() {}

    static void register() {
        ChargeFx.register("hyoton/rikka", RikkaFx::charge);
        FxRegistry.register("hyoton/rikka/call", RikkaFx::call);
        FxRegistry.register("hyoton/rikka/fureru", RikkaFx::fureru);
        FxRegistry.register("hyoton/rikka/chiru", RikkaFx::chiru);
    }

    private static void charge(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Tengai w = new Tengai(c, who, Rikka.tane(who), level);
        NOW.put(who.getId(), w);
        w.hold = c.draw(-1, (d, t, age) -> w.yubi(d, age));
        nodes.add(w.hold);
        w.sodateru();
    }

    private static void call(FxContext c) {
        if (!(c.entity() instanceof LivingEntity who)) return;
        Tengai w = NOW.get(who.getId());
        int tane = (int) c.param(0, 0);
        if (w == null || w.dead || w.t0 >= 0 || w.tane != tane) {
            if (w != null) w.dead = true;
            w = new Tengai(c, who, tane, null);
            NOW.put(who.getId(), w);
        }
        w.hanatsu(c);
    }

    private static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    private static float ease(float t, float a, float b) {
        return CoreCurve.smooth((t - a) / (b - a));
    }

    /** ひとつの詠唱の、結晶と空 */
    private static final class Tengai implements KooriGl.Scene {
        final FxContext c;
        final LivingEntity who;
        final int tane;
        final long born = FxEngine.ticks();
        final RikkaKumi kumi;
        final Vec3 f, right, hi;
        @Nullable final ChargeFx.Level level;
        @Nullable FxNode hold;
        Vec3 at, foe = Vec3.ZERO;
        float r = 20, top = 22, muki, muki0, full;
        long t0 = -1, gone = -1;
        boolean dead;
        final boolean one;
        Sky sky;
        // 直近の眺め（カメラとほかの演出が読む）
        Vec3 shin;
        float size = 0.1F, t;

        Tengai(FxContext c, LivingEntity who, int tane, @Nullable ChargeFx.Level level) {
            this.c = c;
            this.who = who;
            this.tane = tane;
            this.level = level;
            Vec3 d = c.dir.multiply(1, 0, 1);
            f = d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
            right = new Vec3(-f.z, 0, f.x);
            muki = (float) Math.toDegrees(Math.atan2(f.z, f.x));
            at = HakuginSekaiFx.ground(c, who.position(), 0.6, 8);
            // 日は斜め前。結晶ごしに光が差し、影は術者の足もとへ落ちる
            hi = f.scale(0.34).add(right.scale(0.22)).add(0, 0.91, 0).normalize();
            one = c.mine() && FxAnchor.firstPerson(who);
            shin = at.add(0, 2, 0);
            kumi = new RikkaKumi(tane);
            sky = Stage.sky(at, 170, FUYU, 26, -1, 60).glowAt(() -> at.add(hi.scale(400)));
            KooriGl.add(this);
        }

        /** 溜めの tick（小数つき） */
        float tame(float partial) {
            return FxEngine.ticks() - born + partial;
        }

        /** 放ってからの tick。まだなら負 */
        float now(float partial) {
            return t0 < 0 ? -1 : FxEngine.ticks() - t0 + partial;
        }

        // -------------------------------------------------------- 溜め

        void sodateru() {
            NkSounds.play(c.level, at.add(0, 2, 0), "hyoton.rikka.tomaru", 1.2F, 1F);
            for (int k = 0; k < 3; k++) {
                int i = k;
                c.after(new int[]{20, 35, 48}[k], () -> {
                    if (hold == null || !hold.alive()) return;
                    NkSounds.play(c.level, shin.subtract(0, 6, 0), "hyoton.rikka.noboru", 3.2F, new float[]{0.84F, 1.0F, 1.26F}[i]);
                    if (c.mine() && i == 2) FxScreen.shake(0.10F, 8);
                });
            }
            c.after(15, () -> {
                if (hold != null && hold.alive()) NkSounds.play(c.level, at.add(0, 2, 0), "hyoton.rikka.hanasu", 2.2F, 1F);
            });
            if (!c.mine()) return;
            if (one) {
                CutList.of(who, JutsuRank.S).gaze(0, 6, this::yubisaki, 0.55F).gaze(15, 14, () -> shin, 0.72F, 2, -0.1F).gaze(34, 30, () -> shin.add(f.scale(size * 0.35)), 0.82F, -2, 0.1F).gaze(200, 10, null, 0).play();
            } else {
                if (!shots) CameraCinematic.register("hyoton_rikka", new CameraCinematic.Shot(400, 5, 6, new CameraCinematic.Key(0, 1.9, 148, 2, 0.42, -0.16), new CameraCinematic.Key(13, 1.6, 138, -6, 0.52, -0.24),
                    new CameraCinematic.Key(22, 2.5, 160, -34, 0.1, 0.02), new CameraCinematic.Key(34, 3.4, 172, -56, -0.7, 0.20), new CameraCinematic.Key(60, 4.0, 194, -60, -0.8, 0.26), new CameraCinematic.Key(400, 4.0, 210, -60, -0.8, 0.26)));
                shots = true;
                CameraCinematic.play("hyoton_rikka");
            }
        }

        Vec3 yubisaki() {
            FxPose o = new FxPose();
            float p = partial();
            if (!c.bone("hand_r").resolve(p, o) || o.view) return at.add(f.scale(0.55)).add(right.scale(0.22)).add(0, 1.78, 0);
            return o.pos().add(0, 0.26, 0);
        }

        /** 溜めの間、指先にとまった一ひらのまわりの粉 */
        void yubi(FxDraw d, float age) {
            if (age < 16 && c.random.nextInt(3) == 0) c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(0.8F).bloom(0.6F).at(yubisaki()).sphere(0.22F).speed(0.002F, 0.01F).gravity(0.001F).life(10, 20).size(0.02F, 0.05F).alpha(Curve.BELL).burst(1);
        }

        // -------------------------------------------------------- 放つ

        void hanatsu(FxContext k) {
            t0 = FxEngine.ticks();
            at = k.pos;
            foe = k.target;
            r = k.param(1, 24);
            top = k.param(2, 22);
            full = k.param(3, muki);
            muki0 = mukiAt(0);
            // 六方の対称なので、いちばん近い六十度へ寄せる
            full = muki0 + Mth.positiveModulo(full - muki0 + 30, 60) - 30;
            sky.hold(Rikka.OWARI + 6);
            Vec3 sora = at.add(0, top, 0);
            NkSounds.play(c.level, sora.lerp(at, 0.5), "hyoton.rikka.sora", 4F, 1F);
            c.after(8, () -> NkSounds.play(c.level, at.add(0, 5, 0), "hyoton.rikka.oriru", 3.6F, 1F));
            c.after(TOMARU, () -> NkSounds.play(c.level, at.add(0, 1, 0), "hyoton.rikka.shizuka", 3.4F, 1F));
            c.after(FUKU - 1, () -> NkSounds.play(who, "hyoton.rikka.iki", 1.8F, 1F));
            c.after(HIBI, () -> NkSounds.play(c.level, at.add(0, 1, 0), "hyoton.rikka.hibi", 3.4F, 1F));
            c.after(RIN, () -> NkSounds.play(c.level, at.add(0, 1.2, 0), "hyoton.rikka.rin", 4F, 1F));
            Stage.shine(() -> at.add(hi.scale(60)), 120, 0xFFF4DC, 0.50F, 10, RIN - 10, 50);
            Stage.bloom(c, () -> at.add(0, 1.2, 0).add(hi.scale(20)), 120, 0xE6F4FF, 0.42F, 3, 5, 12);
            c.after(RIN, () -> Stage.bloom(c, () -> at.add(0, 2, 0), 130, 0xF0FAFF, 0.95F, 1, 7, 40));
            c.after(RIN, () -> FxScreen.shake(0.35F, 9, at, 60));
            // 下りる間、ダイヤモンドダストが先に落ちてくる
            c.every(TOMARU + 6, i -> {
                double y = Rikka.takasa(i, top);
                c.emit(FxStyle.flare()).ramp(Koori.NIJI).heat(1.2F).glow(0.9F).bloom(0.8F).at(at.add(0, y - 0.4, 0)).box(r * 0.6F, 0.2F, r * 0.6F).speed(0.01F, 0.04F).gravity(0.004F).drag(0.96F).life(24, 46).size(0.03F, 0.09F).alpha(Curve.BELL).burst(5);
            });
            // 止まった板のふちから、冷気がゆっくりこぼれる
            c.after(TOMARU - 3, () -> c.every(RIN - TOMARU, i -> c.emit("mist_loop").ramp(Koori.KEMURI).matte().glow(0).soft(0.8F).at(at.add(0, 0.8, 0)).ring(r * (0.25F + 0.7F * c.random.nextFloat()), 1.5F).speed(0.01F, 0.03F).gravity(0.0015F).drag(0.95F).life(26, 44).size(0.7F, 1.6F).alpha(Curve.BELL).tint(0xDDEBF7).burst(2)));
            iki();
            if (c.mine()) {
                Stage.quiet(Rikka.OWARI - 6);
                Shijima.fall(c, TOMARU - 10, RIN - 1, 0.12F, () -> dead);
                c.after(20, () -> FxScreen.frost(one ? 0.45F : 0.18F, RIN - 26, 34));
                cuts();
            }
        }

        /** 一息。白い息が板の上を這い、触れた所から六方へひびが走る */
        void iki() {
            c.after(FUKU, () -> c.every(9, i -> {
                FxPose o = new FxPose();
                Vec3 m = c.bone("mouth").resolve(1, o) && !o.view ? o.pos() : who.getEyePosition().add(f.scale(0.35)).add(0, -0.2, 0);
                Vec3 d = f.add(0, -0.42, 0).normalize();
                c.emit("mist_loop").ramp(Koori.KEMURI).matte().glow(0.05F).soft(0.3F).at(m.add(d.scale(0.12))).dir(d, 9).speed(0.10F, 0.20F).drag(0.90F).life(16, 28).size(0.12F, 0.26F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1.2F, 1, 2.2F)).alpha(Curve.BELL).tint(0xEAF4FC).burst(3);
                c.emit(FxStyle.flare()).ramp(Koori.NIJI).glow(1).bloom(1).at(m.add(d.scale(0.2))).dir(d, 14).speed(0.10F, 0.26F).drag(0.91F).life(12, 26).size(0.02F, 0.06F).alpha(Curve.BELL).burst(4);
            }));
        }

        // -------------------------------------------------------- カット

        void cuts() {
            CutList l = CutList.of(who, JutsuRank.S);
            Vec3 foeAt = HakuginSekaiFx.ground(c, foe, 1.5, 4), bright = at.add(hi.scale(30));
            double h = top, wide = r;
            // 一: 術者の足もとから。結晶が日を割る
            l.cut(13).from(l.me(0.9, 0.35, -2.3)).to(l.me(0.7, 0.30, -2.7)).look(CutList.at(at.add(f.scale(5)).add(0, h * 0.9, 0))).lookTo(CutList.at(at.add(f.scale(6.5)).add(0, h * 0.8, 0))).fov(0.22F, 0.14F).roll(-5, -2);
            // 二: 空の高さ。結晶のふちを滑る
            l.cut(15).from(() -> shin.add(f.scale(-wide * 0.62)).add(right.scale(wide * 0.86)).add(0, 1.5, 0)).to(() -> shin.add(f.scale(-wide * 0.10)).add(right.scale(wide * 0.98)).add(0, 0.9, 0))
                .look(() -> shin.add(f.scale(wide * 0.30)).add(0, -1.0, 0)).lookTo(() -> shin.add(f.scale(wide * 0.45)).add(0, -1.6, 0)).ease(CutList::linear).fov(0.10F, 0.16F).roll(6, 2).free().wipe(Sakuga.Wipe.HIKARI, 6, 0xEAF6FF);
            // 三: 敵の肩越し。空が下りてくる
            l.cut(17).from(l.aim(foeAt, 1.1, 0.70, -2.6)).to(l.aim(foeAt, 0.8, 0.95, -3.1)).look(CutList.at(at.lerp(foeAt, 0.35).add(0, 6.0, 0))).lookTo(CutList.at(at.lerp(foeAt, 0.35).add(0, 3.4, 0))).fov(0.18F, 0.10F).roll(-3, 1).free().wipe(Sakuga.Wipe.KIRI, 6, 0x1C3F86);
            // 四: 真上から。枝の間に凍った者たち
            l.cut(19).from(CutList.at(at.add(0, 1.2 + wide * 1.02, 0).add(f.scale(-0.8)))).to(CutList.at(at.add(0, 1.2 + wide * 1.16, 0).add(f.scale(-0.8)))).look(CutList.at(at.add(0, 0.5, 0))).ease(CutList::linear).fov(0.06F, 0.02F).roll(-14, 4).free().wipe(Sakuga.Wipe.SUMI, 7, 0xE8F4FC);
            // 五: 掌と唇。ひと息
            l.cut(13).from(l.me(1.02, 1.30, 1.35)).to(l.me(0.86, 1.34, 1.22)).look(l.me(-0.04, 1.42, 0.22)).lookTo(l.me(0.02, 1.38, 0.34)).fov(-0.22F, -0.30F).roll(3, 0);
            // 六: 板すれすれ。ひびが、こちらへ走ってくる
            l.cut(12).from(l.me(1.5, 2.95, 7.6)).to(l.me(1.9, 3.15, 9.6)).look(l.me(0, 1.15, 1.6)).lookTo(l.me(0, 1.10, 2.4)).ease(CutList::linear).fov(0.02F, 0.10F).roll(-3, 3).free();
            // 七: 鈴ひとつ。足もとから、ほどけて浮く氷を見上げる
            l.cut(23).from(l.me(-2.2, 0.55, -3.4)).to(l.me(-2.7, 0.75, -4.6)).look(CutList.at(at.add(f.scale(4)).add(0, 3.2, 0))).lookTo(CutList.at(at.add(f.scale(4)).add(0, 4.4, 0))).fov(0.20F, 0.12F).roll(4, 0).free().wipe(Sakuga.Wipe.HIKARI, 5, 0xFFFFFF);
            // 八: 帰ってきた一ひら
            l.cut(20).from(l.me(1.35, 1.55, 1.75)).to(l.me(1.05, 1.62, 1.50)).look(l.me(0.18, 1.72, 0.36)).lookTo(l.me(0.20, 1.72, 0.42)).fov(-0.12F, -0.20F).roll(-2, 0).wipe(Sakuga.Wipe.SUMI, 8, 0xDCEBF7);
            // 九: 引き。漂う光の粉と、日
            l.cut(24).from(l.me(-1.6, 0.9, -5.2)).to(l.me(-1.9, 1.3, -7.0)).look(CutList.at(at.add(f.scale(6)).add(0, 3.4, 0))).lookTo(CutList.at(at.add(f.scale(6)).add(0, 4.2, 0))).fov(0.08F, 0.12F);
            l.out(8);
            // 一人称: 空 → 迫る天蓋 → 凍る敵 → 目の下に広がる氷の野 → 自分の掌 → 走るひび → ほどける氷 → 帰る一ひら
            l.gaze(0, 5, () -> shin.add(f.scale(r * 0.42)), 0.86F, -2, 0.1F).gaze(26, 14, () -> foeAt.add(0, 2.6, 0), 0.80F, 1, -0.1F).gaze(44, 8, () -> foeAt.add(0, 1.4, 0), 0.82F, 0, -0.15F)
                .gaze(TOMARU + 2, 8, () -> at.add(f.scale(6.5)).add(right.scale(-1)).add(0, 0.95, 0), 0.80F, 2, 0.1F).gaze(FUKU - 5, 6, () -> at.add(f.scale(2.4)).add(0, 1.15, 0), 0.72F, 0, -0.2F).gaze(HIBI + 3, 7, () -> at.add(f.scale(9)).add(0, 1.1, 0), 0.84F, -2, 0)
                .gaze(RIN, 6, () -> at.add(f.scale(8)).add(0, 4.4, 0), 0.82F, 3, 0.45F).gaze(RIN + 26, 14, this::kaeriMi, 0.70F, 0, 0).gaze(TSUKU + 10, 12, null, 0);
            l.play();
            c.after(RIN - 6, () -> {
                if (!dead) Stage.hush(6);
            });
            c.after(RIN - 3, () -> {
                if (!dead) Sakuga.hold(3, 0.05F);
            });
            c.after(RIN + 1, () -> {
                if (!dead) FxScreen.flash(0xF4FBFF, 0.35F, 5);
            });
        }

        /** 帰る一ひらのいる所 */
        Vec3 kaeriMi() {
            return kaeri(now(partial()));
        }

        Vec3 kaeri(float t) {
            float k = CoreCurve.clamp((t - KAERU) / (TSUKU - KAERU)), s = (1 - k) * (1 - k);
            Vec3 y = yubisaki();
            return y.add(f.scale(1.2 * s)).add(right.scale(Math.sin(t * 0.17) * 0.55 * s + 0.5 * s)).add(0, 3.6 * (1 - k) * (1 - 0.3 * k), 0);
        }

        // -------------------------------------------------------- 描く

        float mukiAt(float t) {
            return muki + 0.35F * (t0 < 0 ? tame(t) : t0 - born);
        }

        @Override
        public boolean draw(KooriGl.Frame m) {
            float p = m.partial, tame = tame(p);
            t = now(p);
            if (t0 < 0 && (dead || hold == null || !hold.alive())) {
                // 溜めが崩れた。放つ知らせを少し待ってから、ほどけて消える
                if (gone < 0) gone = m.tick;
                if (m.tick - gone > 5 && sky != null && m.tick - gone < 8) {
                    sky.end();
                    if (c.mine() && CameraCinematic.playing()) CameraCinematic.stop();
                }
                if (m.tick - gone > 26) return false;
            }
            if (dead && t0 >= 0 || t > KIERU) {
                sky.end();
                NOW.remove(who.getId(), this);
                return false;
            }
            float lv = level == null ? 0.3F : Math.max(full0(level.at(p)), 0), T, spin, tilt, y;
            Vec3 yubi = yubisaki();
            float up = CoreCurve.clamp((tame - 14) / 22F), rise = up * up * (3 - 2 * up);
            float big = Rikka.hankei(lv) * (0.80F + 0.20F * ease(tame, 34, 58));
            size = (float) Math.exp(Mth.lerp(ease(tame, 14, 40), Math.log(one ? 0.10 : 0.15), Math.log(big)));
            T = 0.30F * ease(tame, 1, 11) + 0.12F * ease(tame, 15, 32) + 0.24F * ease(tame, 34, 45) + 0.20F * ease(tame, 47, 58);
            float sora = Rikka.sora(lv);
            shin = yubi.lerp(at.add(0, sora, 0), rise);
            tilt = 1 - ease(tame, 14, 32);
            spin = mukiAt(p) + 420 * (1 - CoreCurve.out(CoreCurve.clamp((tame - 14) / 30F))) * (tame < 14 ? 0 : 1);
            float ware = 0, kona = 0, saki = 1, hodoke = 0;
            if (t >= 0) {
                float in = ease(t, 0, 9);
                size = Mth.lerp(in, size, r);
                shin = new Vec3(at.x, at.y, at.z).add(0, Mth.lerp(in, Math.max(0, shin.y - at.y), Rikka.takasa(t, top)), 0);
                T = Mth.lerp(ease(t, 0, 11), T, 1.02F);
                tilt = Mth.lerp(in, tilt, 0);
                spin = Mth.lerp(ease(t, 0, TOMARU), muki0, full);
                saki = 1 - ease(t, 10, 18);
                ware = t < HIBI ? 0 : 1.12F * (float) Math.pow(CoreCurve.clamp((t - HIBI) / (RIN - HIBI - 1F)), 1.5);
                hodoke = Math.max(0, t - RIN);
                kona = CoreCurve.clamp((t - RIN - 2) / 26F);
            }
            float kuzure = gone < 0 || t0 >= 0 ? 0 : (m.tick - gone + p) / 24F;
            if (!kumi.ready()) return true;
            // 傾き: 指先では顔の方へ立ち、空では水平
            Vec3 up3 = new Vec3(0, 1, 0).add(f.scale(-0.9 * tilt)).add(right.scale(0.55 * tilt)).normalize();
            double a = Math.toRadians(spin);
            Vec3 x0 = f.scale(Math.cos(a) * f.x + Math.sin(a) * f.z).add(right.scale(Math.cos(a) * right.x + Math.sin(a) * right.z));
            Vec3 jx = x0.subtract(up3.scale(x0.dot(up3))).normalize(), jz = jx.cross(up3);
            boolean aru = t < RIN + 28 && kuzure < 1;
            float akari = 0.94F;
            KooriGl.copy(true);
            yuka(m, T, a, tilt, kuzure);
            if (aru) {
                KooriGl.copy(false);
                katachi(m, shin, jx, up3, jz, a, size, T, new float[]{ware, Math.max(kona, kuzure), t < 0 ? 0 : 0.95F * ease(t, 40, TOMARU), akari}, new float[]{1, saki, 0, tame}, hodoke);
            }
            if (t >= RIN + 1) konaDraw(m, t - RIN - 1);
            if (t > KAERU && t < TSUKU + 26) kaeru(m);
            KooriGl.plain();
            return true;
        }

        private float full0(float l) {
            full = Math.max(full, l);
            return t0 >= 0 ? Math.max(full, (r - 12) / 18F) : full;
        }

        FxShader common(KooriGl.Frame m, FxShader s, Vec3 shin, double a, float size, float T) {
            return m.at(m.use(s), "Shin", shin).set("Hi", (float) hi.x, (float) hi.y, (float) hi.z).set("Mawari", (float) Math.cos(a), (float) Math.sin(a), size, T).set("Kata", 0).set("Scene", 1).set("Depth", 2);
        }

        void katachi(KooriGl.Frame m, Vec3 shin, Vec3 jx, Vec3 jy, Vec3 jz, double a, float size, float T, float[] ware, float[] hikari, float hodoke) {
            FxShader hone = KooriGl.shader("hyoton_rikka_hone", "hyoton_rikka_hone"), ita = KooriGl.shader("hyoton_rikka_ita", "hyoton_rikka_ita");
            KooriGl.bind(0, kumi.tex());
            KooriGl.bindCopy(1, -1);
            KooriGl.plain();
            if (hone != null && hodoke < 16) {
                jiku(common(m, hone, shin, a, size, T), jx, jy, jz).set("Ware", ware[0], ware[1], ware[2], ware[3]).set("Hikari", hikari[0], hikari[1], hikari[2], hikari[3]).set("Hone", 1, t < 0 ? 1.35F : 1.35F - 0.60F * ease(t, 34, TOMARU), hodoke, 0);
                kumi.hone.draw(12);
            }
            if (ita != null) {
                KooriGl.over(false);
                jiku(common(m, ita, shin, a, size, T), jx, jy, jz).set("Ware", ware[0], ware[1], ware[2], ware[3]).set("Hikari", hikari[0], hikari[1], hikari[2], hikari[3]).set("Hodoke", hodoke);
                kumi.ita.draw(1);
            }
        }

        static FxShader jiku(FxShader s, Vec3 x, Vec3 y, Vec3 z) {
            return s.set("Jx", (float) x.x, (float) x.y, (float) x.z).set("Jy", (float) y.x, (float) y.y, (float) y.z).set("Jz", (float) z.x, (float) z.y, (float) z.z);
        }

        /** 地と生き物に落ちる光・影・霜 */
        void yuka(KooriGl.Frame m, float T, double a, float tilt, float kuzure) {
            FxShader s = KooriGl.shader("fx_screen", "hyoton_rikka_yuka");
            if (s == null) return;
            float shadow = (1 - tilt) * (1 - CoreCurve.clamp(kuzure * 2)) * (t < RIN ? 1 : 1 - ease(t, RIN, RIN + 14)), toke = t < 0 ? 0 : ease(t, RIN + 34, RIN + 250);
            float shimo = t < 0 ? 0 : 1;
            if (shadow <= 0 && shimo <= 0 || toke >= 1) return;
            // 鳴った後は、通り過ぎた高さを覚えたまま霜だけが残る
            KooriGl.bind(0, kumi.tex());
            KooriGl.bindCopy(1, 2);
            KooriGl.gamen();
            Vec3 foot = who.getPosition(m.partial);
            m.at(common(m, s, shin, a, size, T), "Yoke", foot).set("Kage", shadow, 0.95F * shadow, 0.012F, tame(m.partial))
                .set("Shimo", shimo, 0.05F + 1.9F * ease(t, RIN, RIN + 10), 0, toke).set("Noboru", t < 0 ? 0 : (float) (at.y + top - shin.y));
            KooriGl.screen();
            KooriGl.plain();
        }

        /** 形のまま生まれ、いつまでも漂う光の粉 */
        void konaDraw(KooriGl.Frame m, float age) {
            FxShader s = KooriGl.shader("hyoton_rikka_kona", "hyoton_rikka_kona");
            if (s == null) return;
            KooriGl.over(true);
            var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            var l = cam.getLeftVector();
            var u = cam.getUpVector();
            double a = Math.toRadians(full);
            float tall = Minecraft.getInstance().getMainRenderTarget().height * 0.5F * 1.4F;
            common(m, s, shin, a, r, 1).set("Migi", -l.x(), -l.y(), -l.z()).set("Ue", u.x(), u.y(), u.z()).set("Kona", age, tall, 1 - ease(t, KIERU - 80, KIERU), -1.05F);
            kumi.kona.draw(1);
            KooriGl.plain();
        }

        /** 最後の一ひら。ひらひらと落ちて、指先にとまり、とける */
        void kaeru(KooriGl.Frame m) {
            Vec3 p = kaeri(t);
            float s = (one ? 0.10F : 0.14F) * CoreCurve.out((t - KAERU) / 5), land = ease(t, TSUKU - 8, TSUKU), w = t * 0.12F * (1 - land);
            Vec3 up3 = new Vec3(0, 1, 0).add(f.scale(-0.9 + 0.5 * Math.sin(w) * (1 - land))).add(right.scale(0.55 + 0.7 * Math.cos(w * 1.3) * (1 - land))).normalize(), jx = f.subtract(up3.scale(f.dot(up3))).normalize();
            double a = Math.toRadians(t * 5 * (1 - land * 0.8));
            Vec3 jz = jx.cross(up3), x = jx.scale(Math.cos(a)).add(jz.scale(Math.sin(a)));
            KooriGl.copy(false);
            katachi(m, p, x, up3, x.cross(up3), a, s, 0.62F, new float[]{0, ease(t, TSUKU + 12, TSUKU + 26), 0, 1}, new float[]{1, 0, 0, t}, 0);
        }

        @Override
        public void close() {
            kumi.close();
            if (sky != null) sky.end();
            NOW.remove(who.getId(), this);
        }
    }

    // ------------------------------------------------------------ 触れた者

    /** 触れた高さで時が止まる。頭と肩に小さな六花が咲く */
    private static void fureru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int life = Math.max(6, (int) c.param(0, 30));
        float w = e.getBbWidth(), h = e.getBbHeight();
        int n = 6;
        float[] q = new float[n * 5];
        for (int i = 0; i < n; i++) {
            q[i * 5] = i * 360F / n + c.rand(-18, 18);
            q[i * 5 + 1] = i == 0 ? 1.02F : c.rand(0.45F, 0.94F);
            q[i * 5 + 2] = c.rand(0.13F, 0.24F) * Math.min(1.6F, 0.6F + w * 0.6F);
            q[i * 5 + 3] = c.rand(-40, 40);
            q[i * 5 + 4] = i * 1.6F;
        }
        FxStyle[] hana = {Koori.rikka(1), Koori.rikka(3), Koori.rikka(4)};
        c.draw(life, (d, t, age) -> {
            Vec3 b = e.getPosition(d.partial());
            for (int i = 0; i < n; i++) {
                float k = CoreCurve.back((age - q[i * 5 + 4]) / 6);
                if (k <= 0) continue;
                float yaw = q[i * 5];
                double a = Math.toRadians(yaw), rr = i == 0 ? 0 : w * 0.56;
                d.at(b.x + Math.sin(a) * rr, b.y + h * q[i * 5 + 1], b.z + Math.cos(a) * rr).rotY(yaw).rotX(i == 0 ? -78 : -18).rotZ(q[i * 5 + 3]).quad(hana[i % 3], q[i * 5 + 2] * k, q[i * 5 + 2] * k);
            }
        });
        Vec3 head = e.position().add(0, h * 0.9, 0);
        c.emit("ice_shard").ramp(Koori.USUI).glow(0.3F).at(head).sphere(w * 0.5F).outward().speed(0.02F, 0.07F).gravity(0.02F).life(12, 22).size(0.03F, 0.07F).spin(-20, 20).burst(8);
        c.emit(FxStyle.flare()).ramp(Koori.NIJI).glow(1).bloom(1).at(head).sphere(w * 0.7F).speed(0.005F, 0.03F).life(10, 22).size(0.04F, 0.10F).alpha(Curve.BELL).burst(8);
    }

    /** 鈴と同時に、体の氷がほどける */
    private static void chiru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float w = e.getBbWidth(), h = e.getBbHeight();
        Vec3 mid = e.position().add(0, h * 0.55, 0);
        c.emit("ice_shard").ramp(Koori.USUI).glow(0.35F).bloom(0.3F).at(mid).sphere(h * 0.42F).outward().speed(0.08F, 0.24F).lift(0.004F).gravity(0.018F).drag(0.93F).life(20, 40).size(0.07F, 0.20F).spin(-24, 24).burst(26);
        c.emit(FxStyle.flare()).ramp(Koori.NIJI).glow(1).bloom(1).at(mid).sphere(h * 0.5F).outward().speed(0.03F, 0.12F).drag(0.92F).life(16, 40).size(0.05F, 0.13F).alpha(Curve.BELL).burst(18);
        FxStyle ring = FxStyle.ring(0.90F, 0.05F).ramp(Koori.SHIMO).glow(0.7F).bloom(0.6F).soft(0.2F);
        c.draw(9, (d, t, age) -> d.billboard(ring.alpha(1 - t), mid, 0.4F + (h + w) * 0.9F * CoreCurve.out(t), 0));
    }
}
