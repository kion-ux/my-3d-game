package dev.kiso.ninkai.client.jutsu.yoton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.yoton.Jigokugama;
import dev.kiso.ninkai.jutsu.pack.yoton.YouganKyojin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 飯を炊くように、敵を煮る。
 * 流れ: 地が沈み(2)、大釜が土を割って上がる(8〜17) → 三つの鬼が目を剥いて笑う(18〜) → 縁から鬼の手(24・29・34・39・44)
 *   → 大蓋が宙に回り、叩き閉まる(56) → がた、がたた、と跳ねて、隙間から噴く(63〜81) → 蓋ごと爆ぜる(84) → 三つの口が熔岩を吐き、落ちた蓋が鐘のように回って倒れる(116) → 土へ帰る(130〜)。
 * 見せ場: 目の前で開く鬼の目。真上から覗く、煮える釜と五本の腕。蓋が飛ぶ前の、一瞬の静けさ。
 */
final class JigokugamaFx {
    private static final int AGARU = Jigokugama.AGARU, TATU = Jigokugama.TATU, ME = Jigokugama.ME, FUTA = Jigokugama.FUTA, BAKU = Jigokugama.BAKU, OTIRU = Jigokugama.OTIRU, KAERU = Jigokugama.KAERU, OWARI = Jigokugama.OWARI, NOBIRU = Jigokugama.NOBIRU, HIKU = Jigokugama.HIKU;
    private static final int[] GATA = Jigokugama.GATA;
    private static final float KUTI = Jigokugama.KUTI, TUBA = Jigokugama.TUBA, FUTI = Jigokugama.FUTI, MEN = Jigokugama.MEN, SIZE = Jigokugama.SIZE;
    /** 蓋が宙に現れる時 */
    private static final int TYUU = 43;
    /** 鋳鉄。青みの黒から鉛色、灼けた所は朱から黄 */
    private static final FxRamp TETU = FxRamp.stops(0F, 0x07080C, 0.14F, 0x16181F, 0.28F, 0x33363F, 0.42F, 0x747782, 0.50F, 0x5A2018, 0.60F, 0xA01C08, 0.72F, 0xE04C10, 0.85F, 0xFFA83C, 1F, 0xFFF2C8);
    private static final FxRamp KI = FxRamp.stops(0F, 0x0B0706, 0.14F, 0x21140E, 0.28F, 0x4E3322, 0.42F, 0x9A7450, 0.50F, 0x5A2018, 0.60F, 0xA01C08, 0.72F, 0xE04C10, 0.85F, 0xFFA83C, 1F, 0xFFF2C8);
    private static final SkyTone YUU = SkyTone.of(0x2A1A1E, 0x74301F, 0xC8602C).cloud(0.5F, 0x2A1A1C, 0xD06A34).glow(0xFF7434, 0.45F).land(0xD07848, 0.46F, 0.20F).dim(0.26F).haze(0.12F);

    private JigokugamaFx() {}

    static void register() {
        FxRegistry.registerEntity("yoton/jigokugama/kama", (JutsuZone e) -> new Kama(e));
        FxRegistry.register("yoton/jigokugama/te", JigokugamaFx::te);
        FxRegistry.register("yoton/jigokugama/bakuha", JigokugamaFx::bakuha);
    }

    private static FxStyle iki() {
        return Yougan.nagare(1.4F, 1, -0.12F).calm(0.2F).lit(0).edge(0.06F, 0.20F).edgeSoft(0.10F);
    }

    private static FxStyle himo() {
        return FxStyle.tile("you_nagare", "noise").uvA(0.7F, 1).uvB(1, 1).warp(0.1F).calm(0.2F).ramp(Yougan.MITSU).glow(0.35F).bloom(0.75F).lit(0).soft(0).edge(0.10F, 0.10F).edgeSoft(0.04F);
    }

    private static FxStyle hikari() {
        return FxStyle.glow().ramp(Yougan.HINOKO).glow(0.9F).bloom(0.6F).soft(0);
    }

    private static FxStyle tetu(FxModel m) {
        return m.skin(TETU).glow(0.42F).bloom(0.55F).lit(0.92F).soft(0);
    }

    private static FxStyle ita(FxModel m) {
        return m.skin(KI).glow(0.40F).bloom(0.5F).lit(0.92F).soft(0);
    }

    private static float ease(float t, float a, float b) {
        return CoreCurve.smooth((t - a) / (b - a));
    }

    // ------------------------------------------------------------ 釜

    private static final class Kama extends BodyFx<JutsuZone> {
        private final FxModel kama = new FxModel("jutsu/jigokugama"), futa = new FxModel("jutsu/jigokugama_futa");
        private final FxStyle hada = tetu(kama), ki = ita(futa), men = FxStyle.tile("you_nagare", "noise").warp(0.12F).calm(0.05F).ramp(Yougan.MITSU).glow(0.38F).bloom(0.65F).lit(0.05F).soft(0).solid(true), awa = Yougan.nagare(1.3F, 1.3F, 0.004F).heat(1.15F).solid(true), himo = himo(), halo = hikari();
        private final FxStyle maku = FxStyle.tile("flame", "noise").uvA(9, 1).uvB(5, 1).scrollA(0.010F, 0.05F).scrollB(-0.006F, 0.07F).warp(0.25F).ramp(Yougan.HARA).glow(0.7F).bloom(0.8F).lit(0).edge(0, 0.40F).edgeSoft(0.20F).soft(0.2F);
        private Vec3 at, f, w;
        private float s, yaw;
        private String clip = "";
        private FxGround ground;

        Kama(JutsuZone e) {
            super(e);
        }

        private void begin() {
            at = e.position();
            s = e.fxScale();
            yaw = e.fxParam();
            f = YouganKyojin.way(yaw);
            w = new Vec3(f.z, 0, -f.x);
            ground = FxGround.around(c.level, at, 11);
            Stage.sky(at, 64, YUU, 8, 104, 34);
            LoopSound.follow(e, "yoton.jigokugama.guttu", 1.5F, () -> e.isAlive() && age > ME && age < KAERU).fade(16, 24);
            FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(Yougan.KARA).heat(1.05F).glow(0.45F).bloom(0.6F).lit(0.4F);
            c.decal(crack, at, 9.0F * s, c.rand(0, 360), 190);
            Yougan.doen(c, at, 3.4F * s, -0.10F, 12, c.dustRamp(at));
            FxScreen.shake(0.30F, 10, at, 34);
            LivingEntity who = e.owner();
            if (who == null) return;
            if (c.mine()) Stage.quiet(104);
            cuts(who);
        }

        private void cuts(LivingEntity who) {
            CutList l = CutList.of(who, JutsuRank.A);
            Vec3 hi = at.add(0, 5 * s, 0), a = at.add(f.scale(9 * s));
            Vec3 g = w.scale(Yougan.open(c.level, hi, a.add(w.scale(6 * s)).add(0, 1.5, 0)) >= Yougan.open(c.level, hi, a.add(w.scale(-6 * s)).add(0, 1.5, 0)) ? 1 : -1);
            // 一: 地べた。土を割って上がる釜の、怒の鬼が目を剥く
            l.cut(24).from(CutList.at(at.add(f.scale(10.4 * s)).add(g.scale(4.2 * s)).add(0, 0.8, 0))).to(CutList.at(at.add(f.scale(7.9 * s)).add(g.scale(1.6 * s)).add(0, 1.5, 0))).look(CutList.at(at.add(0, 2.4 * s, 0))).lookTo(CutList.at(at.add(0, 2.7 * s, 0))).fov(0.02F, -0.10F).roll(-3, 2).free();
            // 二: 真上近く。煮える釜と、縁から伸びる腕
            l.cut(27).from(CutList.at(at.add(f.scale(5.0 * s)).add(g.scale(7.6 * s)).add(0, 11.4 * s, 0))).to(CutList.at(at.add(f.scale(6.8 * s)).add(g.scale(3.6 * s)).add(0, 12.6 * s, 0))).look(CutList.at(at.add(0, 2.6 * s, 0))).lookTo(CutList.at(at.add(f.scale(0.8 * s)).add(0, 2.4 * s, 0))).fov(0.04F, 0.06F).roll(7, -4).wipe(Sakuga.Wipe.YABURE, 5, 0x2A0E0A).free();
            // 三: 術者の背から。両手と一緒に、大蓋が落ちる
            l.cut(11).from(l.me(1.5, 0.45, -2.4)).to(l.me(1.8, 0.55, -3.1)).look(CutList.at(at.add(0, 8.0 * s, 0))).lookTo(CutList.at(at.add(0, 3.8 * s, 0))).fov(0.02F, 0.10F).roll(4, 0).free();
            // 四: 正面。跳ねる蓋へ、じりじり寄る
            l.cut(22).from(CutList.at(at.add(f.scale(12.0 * s)).add(g.scale(-3.6 * s)).add(0, 2.4 * s, 0))).to(CutList.at(at.add(f.scale(8.8 * s)).add(g.scale(-2.2 * s)).add(0, 3.0 * s, 0))).look(CutList.at(at.add(0, 3.3 * s, 0))).lookTo(CutList.at(at.add(0, 3.9 * s, 0))).fov(0, -0.10F).roll(0, -3).free();
            // 五: 引き。火の柱と、宙で回る蓋
            l.cut(20).from(CutList.at(at.add(f.scale(15.5 * s)).add(g.scale(8.5 * s)).add(0, 2.6, 0))).to(CutList.at(at.add(f.scale(19.0 * s)).add(g.scale(11.5 * s)).add(0, 3.6, 0))).look(CutList.at(at.add(0, 7.0 * s, 0))).lookTo(CutList.at(at.add(0, 6.4 * s, 0))).fov(0.08F, 0.02F).roll(-4, 0).free();
            l.out(9);
            l.gaze(2, 7, () -> at.add(0, 1.5, 0), 0.7F).gaze(20, 8, () -> at.add(0, 2.8 * s, 0), 0.75F, 2, 0.3F).gaze(48, 6, () -> at.add(0, 7.5 * s, 0), 0.75F, -3, 0).gaze(55, 3, () -> at.add(0, 4 * s, 0), 0.85F, 2, 0).gaze(BAKU, 4, () -> at.add(0, 7 * s, 0), 0.75F, -2, 0.5F).gaze(106, 12, null, 0);
            l.play();
        }

        // -------------------------------------------------------- 毎 tick

        /** 蓋の跳ね。x=高さ y=傾き */
        private static float[] hane(float t) {
            for (int i = GATA.length - 1; i >= 0; i--) {
                if (t < GATA[i]) continue;
                float span = (i + 1 < GATA.length ? GATA[i + 1] : BAKU) - GATA[i], x = (t - GATA[i]) / Math.min(5, span), up = 0.30F + 0.17F * i;
                return x > 1 ? new float[] {0, 0, i} : new float[] {up * 4 * x * (1 - x), (i % 2 == 0 ? 1 : -1) * (5 + 2.2F * i) * Mth.sin(x * Mth.PI), i};
            }
            return new float[] {0, 0, 0};
        }

        private void play(String n) {
            if (n.equals(clip)) return;
            clip = n;
            kama.play("jigokugama/" + n);
        }

        @Override
        protected void update() {
            if (at == null) begin();
            int t = e.age();
            play(t < 30 + AGARU / 2 ? "deru" : t < FUTA ? "niru" : t < BAKU ? "fusa" : "haku");
            Vec3 top = at.add(0, FUTI * s, 0);
            if (t >= AGARU && t < TATU) {
                // 土を押しのけて上がる
                if (t == AGARU) {
                    Yougan.tuti(c, at, 4.2F * s, 0.62F, 26, 0.40F);
                    FxScreen.shake(0.75F, 16, at, 42);
                }
                Yougan.doen(c, at, 5.2F * s, 0.26F, 6, c.dustRamp(at));
                Yougan.tuti(c, at, 5.0F * s, 0.34F, 5, 0.26F);
                Yougan.hinoko(c, at.add(0, 0.6, 0), 3.6F * s, 0.7F, 8);
            }
            if (t == TATU) {
                FxScreen.shake(0.55F, 9, at, 36);
                Yougan.doen(c, at, 6.0F * s, 0.42F, 16, c.dustRamp(at));
                Yougan.kanmuri(c, at.add(0, MEN * s, 0), 2.6F * s, 3.4F * s, 12, 26);
            }
            if (t == ME + 1) {
                FxScreen.shake(0.35F, 8, at, 30);
                Stage.shine(() -> at.add(0, 3 * s, 0), 22, 0xFF7A34, 0.7F, 2, 8, 22);
            }
            if (t > TATU && t < FUTA && t % 2 == 0) {
                float a = c.rand(0, 6.28F), q = c.rand(0.3F, 3.6F) * s;
                Vec3 p = at.add(Mth.cos(a) * q, MEN * s + 0.1, Mth.sin(a) * q);
                Yougan.hinoko(c, p, 0.3F, 0.5F, 3);
                if (t % 4 == 0) c.emit("smoke_billow").ramp(Yougan.HARA).glow(0.08F).bloom(0.2F).lit(0.2F).soft(0.6F).at(p.add(0, 0.5, 0)).sphere(0.8F * s).upward(16).speed(0.05F, 0.11F).drag(0.97F).life(30, 46).size(0.5F * s, 1.0F * s).sizeCurve(Curve.of(0, 0.5F, 1, 1.9F)).heat(Curve.of(0, 0.9F, 1, 0.25F)).alpha(0.55F, Curve.BELL).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).rotation(-40, 40).burst(1);
            }
            if (t == FUTA) tojiru(top);
            if (t > FUTA + 3 && t < BAKU) fuku(top, t);
            for (int g = 0; g < GATA.length; g++) if (t == GATA[g]) {
                FxScreen.shake(0.22F + 0.09F * g, 6, at, 30);
                Yougan.hinoko(c, top, KUTI * s, 0.6F + 0.1F * g, 14 + 5 * g);
                for (int i = 0; i < 2 + g; i++) {
                    float a = c.rand(0, 6.28F);
                    Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
                    c.emit("lava_blob").ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).at(top.add(o.scale(KUTI * s))).dir(o.add(0, 0.7, 0), 22).speed(0.20F, 0.42F).gravity(0.05F).life(14, 26).size(0.14F, 0.34F).sizeCurve(Curve.SHRINK).playSpeed().randomStart().burst(3);
                }
            }
            // 爆ぜる直前だけ、音も揺れも止む
            if (t == BAKU - 2 && c.mine()) Sakuga.hold(2, 0.05F);
            if (t >= BAKU && t < BAKU + 34 && t % 2 == 0) for (String k : new String[] {"kuti_a", "kuti_b", "kuti_c"}) {
                Vec3 p = kama.at(k);
                if (p != null) Yougan.hinoko(c, p, 0.4F * s, 0.5F, 3);
            }
            if (t >= KAERU && t < OWARI - 4) {
                if (t % 3 == 0) Yougan.doen(c, at, 5.0F * s, 0.10F, 5, c.dustRamp(at));
                if (t % 5 == 0) FxScreen.shake(0.18F, 6, at, 26);
                if (t == KAERU) c.emit("smoke_steam").ramp(Yougan.YUGE).matte().soft(0.8F).at(top).ring(3 * s, 1).upward(20).speed(0.08F, 0.18F).drag(0.96F).life(34, 56).size(0.7F * s, 1.4F * s).sizeCurve(Curve.of(0, 0.5F, 1, 1.8F)).alpha(0.7F, Curve.BELL).burst(12);
            }
        }

        private void tojiru(Vec3 top) {
            FxScreen.shake(1.0F, 16, at, 42);
            if (c.mine()) FxScreen.speedLines(0.4F, 5, 0xFFC090);
            Yougan.doen(c, top.add(0, -0.6, 0), 4.6F * s, 0.46F, 18, Yougan.KEMURI);
            Yougan.hinoko(c, top, 4.0F * s, 1.0F, 46);
            FxStyle ring = FxStyle.tile("wind", "noise").uvA(7, 1).uvB(4, 2).scrollA(0.012F, 0.02F).scrollB(-0.004F, 0.03F).warp(0.2F).ramp(c.dustRamp(at)).matte().edge(0, 0.45F).edgeSoft(0.25F).soft(0.4F);
            c.draw(14, (d, u, age) -> {
                float q = (TUBA + 7.0F * CoreCurve.out(u)) * s;
                d.groundRing(ring.erode(0.1F + 0.9F * u), at, q - 1.8F, q, 1.2F * (1 - u), ground);
            });
        }

        /** 蓋の隙間から、細く鋭い湯気と火が噴く。だんだん勢いが増す */
        private void fuku(Vec3 top, int t) {
            float k = (t - FUTA) / (float) (BAKU - FUTA);
            for (int i = 0; i < 3; i++) {
                float a = (i * 120 + yaw + 40 + 9 * Mth.sin(t * 0.3F + i)) * Mth.DEG_TO_RAD;
                Vec3 o = new Vec3(Mth.sin(a), 0, Mth.cos(a)), p = top.add(o.scale((KUTI + 0.3) * s));
                c.emit("smoke_steam").ramp(Yougan.YUGE).matte().soft(0.4F).at(p).dir(o.add(0, 0.35, 0), 7).speed(0.30F + 0.25F * k, 0.45F + 0.40F * k).drag(0.86F).life(12, 20).size(0.20F * s, 0.42F * s).sizeCurve(Curve.of(0, 0.35F, 1, 2.2F)).alpha(0.75F, Curve.HOLD_FADE).rotation(0, 360).burst(k > 0.5F ? 2 : 1);
                if (t % 3 == i) c.emit(Yougan.spark()).at(p).dir(o.add(0, 0.3, 0), 14).speed(0.3F, 0.6F).gravity(0.02F).drag(0.95F).life(10, 18).size(0.03F, 0.07F).streak(1.6F).burst(3);
            }
        }

        // -------------------------------------------------------- 描く

        @Override
        public void render(FxDraw d, float partial) {
            if (at == null) return;
            float t = e.age(partial), rise = CoreCurve.back(CoreCurve.clamp((t - AGARU) / (TATU - AGARU))), sink = CoreCurve.in(CoreCurve.clamp((t - KAERU) / (OWARI - 6F - KAERU)));
            if (t < AGARU) {
                // 沈んだ所の底が、内から灼ける
                float k = CoreCurve.smooth(t / AGARU);
                d.light(at.add(0, 0.4, 0), 8 * s, Yougan.GLOW, 1.3F * k);
                return;
            }
            if (t > OWARI - 5) return;
            float y = (-6.0F + 6.0F * rise - 6.6F * sink) * s, shut = t < FUTA ? 0 : t < BAKU ? 1 : 0, buru = shut * 0.035F * (0.4F + (t - FUTA) / 28F) + (t < TATU ? 0.05F : 0) + (sink > 0 && sink < 1 ? 0.03F : 0);
            Vec3 o = at.add(buru * Mth.sin(t * 5.3F) * s, y, buru * Mth.cos(t * 6.1F) * s);
            // 出たばかりは灼けていて、冷えて黒くなる。閉じ込めている間に、また赤らむ
            float hot = 1 + 0.35F * (1 - ease(t, TATU, TATU + 16)) + 0.16F * shut * ease(t, FUTA, BAKU) + (t < BAKU ? 0 : 0.18F * (1 - ease(t, BAKU, BAKU + 30))) - 0.22F * ease(t, KAERU - 10, KAERU + 10);
            kama.draw(d.at(o).litFrom(at.add(f.scale(6.4 * s)).add(0, 3.2 * s, 0)).rotY(yaw), SIZE * s, hada.heat(hot));
            float fill = ease(t, AGARU + 3, AGARU + 14), low = ease(t, BAKU + 2, BAKU + 26);
            if (shut == 0 && sink < 0.9F) nimono(d, o, t, Mth.lerp(fill, -0.6F, MEN) * s - 1.5F * low * s, 1.25F - 0.35F * low - 0.4F * sink);
            me(d, t, sink);
            if (t > TYUU && t < BAKU) futa(d, o, t);
            float power = t < BAKU ? 1 - 0.55F * shut : 1 - 0.7F * low;
            d.light(at.add(0, (shut > 0 ? 5 : 3.4F) * s, 0), 12 * s, Yougan.GLOW, 2.1F * rise * power * (1 - sink));
            if (t > BAKU && t < BAKU + 42) haku(d, t - BAKU);
        }

        /** 煮え立つ面。真ん中へゆっくり渦を巻き、大きな泡が膨れては割れる */
        private void nimono(FxDraw d, Vec3 o, float t, float h, float heat) {
            float r = (h > 1.2F * s ? KUTI : KUTI - 0.25F) * s;
            Vec3 m = o.add(0, h, 0);
            d.at(m).litFrom(m.add(0, 1.4, 0)).rotY(-t * 1.1F).cloth(men.uvA(1.5F, 1.5F).uvB(2.2F, 2.2F).scrollA(0.002F, 0.004F).heat(heat), 16, 16, (u, v, q) -> {
                float x = u * 2 - 1, z = v * 2 - 1, xx = x * Mth.sqrt(1 - z * z * 0.5F), zz = z * Mth.sqrt(1 - x * x * 0.5F), rr = Mth.sqrt(xx * xx + zz * zz), a = (float) Mth.atan2(zz, xx);
                float nami = 0.10F * Mth.sin(rr * 9 - t * 0.32F + a * 2) * (1 - rr * 0.6F) + 0.07F * Mth.sin(xx * 7 + t * 0.41F) * Mth.cos(zz * 6 - t * 0.37F);
                q.set(xx * r, nami * s, zz * r);
                q.heat = 0.86F + 0.55F * (1 - rr) + 0.30F * Mth.sin(a * 3 + rr * 6 - t * 0.12F) - 0.38F * CoreCurve.smooth((rr - 0.80F) / 0.2F);
            });
            for (int i = 0; i < 9; i++) {
                float span = 13 + 9 * Yougan.hash(i * 7), x = (t + i * 5.3F) / span, q = Mth.frac(x);
                int n = (int) x;
                float a = Yougan.hash(i * 13 + n * 31) * Mth.TWO_PI, b = Mth.sqrt(Yougan.hash(i * 17 + n * 11)) * 0.80F * r, size = (0.30F + 0.55F * Yougan.hash(i * 5 + n * 3)) * s * (q < 0.86F ? CoreCurve.out(q / 0.86F) : 1 + (q - 0.86F) * 2.2F);
                d.at(m.add(Mth.cos(a) * b, -size * 0.35F, Mth.sin(a) * b)).litFrom(m.add(0, 1.4, 0)).scale(1, 0.9F, 1).sphere(awa.heat(1.0F + 0.5F * q).erode(q < 0.86F ? 0 : (q - 0.86F) / 0.14F), size);
            }
        }

        /** 目が開いた瞬間の光と、息をする口の灯り */
        private void me(FxDraw d, float t, float sink) {
            for (int i = 0; i < 3; i++) {
                String k = i == 0 ? "a" : i == 1 ? "b" : "c";
                Vec3 e1 = kama.at("me_" + k), m = kama.at("kuti_" + k);
                if (e1 == null || m == null) continue;
                float open = t - ME - 1.5F * i, kira = open < 0 ? 0 : (float) Math.exp(-open * 0.18F), taku = t > FUTA && t < BAKU ? 0.5F + 0.5F * Mth.sin(t * 1.7F) : 0;
                if (kira > 0.02F) d.billboard(halo.heat(0.7F).alpha(0.9F * kira), e1, 3.0F * s * (0.6F + 0.4F * kira), 0);
                if (open > 5 && sink < 0.5F) d.billboard(halo.heat(0.55F).alpha(0.22F + 0.12F * Mth.sin(t * 0.52F + i * 2) + 0.20F * taku), m, 2.0F * s, 0);
            }
        }

        /** 大蓋。釜の後ろの土から浮いて裏を見せて返り、真上で止まり、落ちる。閉じてからは跳ねる */
        private void futa(FxDraw d, Vec3 o, float t) {
            Vec3 rim = o.add(0, FUTI * s, 0);
            float h, tilt, side = 0, spin = 0;
            if (t < FUTA) {
                float k = CoreCurve.out((t - TYUU) / 9F), drop = CoreCurve.in(CoreCurve.clamp((t - FUTA + 3) / 3F));
                h = Mth.lerp(drop, Mth.lerp(k, -7.5F, 6.2F) * s, 0);
                side = (1 - CoreCurve.smooth((t - TYUU) / 8F)) * 9.5F * s;
                tilt = Mth.lerp(drop, Mth.lerp(k, 170, 13), 0);
                spin = (1 - k) * 150;
            } else {
                float[] q = hane(t);
                h = q[0] * s;
                tilt = q[1];
                spin = 40 * q[2];
            }
            Vec3 p = rim.add(f.scale(-side)).add(0, h, 0);
            d.at(p).litFrom(p.add(0, 1.5, 0)).rotY(yaw + spin).rotX(tilt).rotY(-spin);
            futa.draw(d, SIZE * s, ki.heat(t < FUTA ? 1 : 1 + 0.2F * ease(t, FUTA, BAKU)));
            if (t < FUTA) return;
            // 縁の隙間から覗く火の帯。跳ねるほど広く見える
            float open = 0.16F * s + h, k = 0.45F + 0.55F * ease(t, FUTA, BAKU) + 0.5F * CoreCurve.clamp(h / s);
            d.at(rim.add(0, -0.05 * s, 0)).lathe(maku.erode(CoreCurve.clamp(0.55F - 0.45F * k)).heat(0.8F + 0.5F * k), 48, 3, (u, v, q) -> q.set((KUTI + 0.42F + 0.75F * v) * s, (0.05F + v) * (open + 0.35F * s * k), 1 - v * v, 1.25F - 0.6F * v));
        }

        /** 三つの口が、溜めた熔岩を吐く */
        private void haku(FxDraw d, float t) {
            float power = CoreCurve.back(t / 4) * (1 - ease(t, 18, 40));
            if (power <= 0.03F) return;
            for (int i = 0; i < 3; i++) {
                Vec3 p = kama.at("kuti_" + (i == 0 ? "a" : i == 1 ? "b" : "c"));
                if (p == null) continue;
                Vec3 g = YouganKyojin.way(yaw + i * 120).add(0, 0.18, 0).normalize();
                Yougan.funsui(d, himo, p, g, t, power, 11, 0.42F * s, 0.72F * s, 13 * i + 3);
                d.billboard(halo.heat(0.6F).alpha(0.6F * power), p.add(g.scale(0.6 * s)), 2.6F * s * power, 0);
            }
        }
    }

    // ------------------------------------------------------------ 鬼の手

    /** 釜の中から縁を越えて伸びる腕。掴めば釜へ運び、外せば爪で地を掻いて帰る */
    private static void te(FxContext c) {
        Vec3 at = c.pos;
        float s = c.scale;
        boolean hit = c.param(0, 0) > 0, hold = c.param(1, 0) > 0;
        Entity e = hit ? c.targetEntity() : null;
        Vec3 aim = e == null ? c.target : e.position();
        float high = e == null ? 0.25F : e.getBbHeight() * 0.55F;
        Vec3 way = aim.subtract(at).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : way.normalize();
        Vec3 dir = way, ne = at.add(dir.scale((KUTI - 1.3) * s)).add(0, (MEN - 0.5) * s, 0);
        FxModel hand = new FxModel("jutsu/oni_te");
        hand.play("oni_te/hiraku", 1.5F);
        FxStyle skin = tetu(hand).ramp(Yougan.KARA), ude = Yougan.hada().uvA(1.0F, 1.0F), himo = himo();
        FxPath p = new FxPath(), q = new FxPath();
        Vec3[] now = {aim.add(0, high, 0)}, from = {aim};
        boolean[] nigi = {false};
        int kaeri = hold ? NOBIRU + HIKU : NOBIRU + (hit ? 7 : 11), life = kaeri + 10;
        Yougan.kanmuri(c, ne.add(0, 0.5 * s, 0), 0.9F * s, 1.8F * s, 7, 20);
        c.draw(life, (d, u, age) -> {
            if (e != null && !e.isRemoved() && age < NOBIRU) {
                now[0] = e.getPosition(d.partial()).add(0, high, 0);
                from[0] = e.getPosition(d.partial());
            }
            if (!nigi[0] && age >= NOBIRU - 1) {
                nigi[0] = true;
                hand.play(hit ? "oni_te/nigiru" : "oni_te/osu", hit ? 2.4F : 1);
            }
            Vec3 goal = now[0], tip;
            float reach = CoreCurve.smooth(age / NOBIRU) * 0.35F + 0.65F * CoreCurve.in(CoreCurve.clamp(age / NOBIRU)), back = CoreCurve.smooth((age - kaeri) / 9F);
            if (hold && age >= NOBIRU) {
                goal = Jigokugama.hakobu(from[0], at, s, CoreCurve.clamp((age - NOBIRU) / HIKU)).add(0, high, 0);
                if (e != null && !e.isRemoved() && age < kaeri) goal = goal.lerp(e.getPosition(d.partial()).add(0, high, 0), 0.6);
            } else if (!hit && age > NOBIRU) goal = goal.subtract(dir.scale(2.4 * s * CoreCurve.smooth((age - NOBIRU) / 11F)));
            // 腕は、縁を越える山なり
            Vec3 yama = at.add(dir.scale((KUTI + 0.9) * s)).add(0, Math.max((FUTI + 2.4) * s, goal.y - at.y + 1.0), 0);
            if (hold) yama = yama.lerp(at.add(dir.scale(2.0 * s)).add(0, (FUTI + 2.2) * s, 0), CoreCurve.clamp((age - NOBIRU) / HIKU));
            float len = hold ? 1 - back : Math.min(reach, 1 - back);
            if (len <= 0.03F) return;
            p.clear();
            q.clear();
            int n = 14;
            Vec3 prev = ne, ahead = dir;
            tip = ne;
            for (int i = 0; i <= n; i++) {
                float v = i / (float) n * len;
                Vec3 a = ne.lerp(yama, v), b = yama.lerp(goal, v), m = a.lerp(b, v);
                if (i > 0) ahead = m.subtract(prev);
                prev = tip = m;
                float fushi = 1 + 0.10F * Mth.sin(v * 21) + 0.22F * (float) Math.exp(-(v - 0.52F) * (v - 0.52F) * 130), r = Mth.lerp(v, 0.80F, 0.46F) * s * fushi;
                p.add(m.x, m.y, m.z, r, 1);
                q.add(m.x, m.y, m.z, r * 1.06F, 1);
            }
            Vec3 lamp = at.add(0, 5 * s, 0);
            float hot = 1.35F - 0.45F * CoreCurve.clamp(age / 12F) + 0.5F * back;
            d.at(0, 0, 0).litFrom(lamp).tube(ude.heat(hot), p, 9);
            // 肘から垂れて千切れる熔岩
            for (int i = 0; i < 5; i++) {
                float k = (age - 3 - i * 1.7F) / 13F;
                if (k <= 0 || k >= 1) continue;
                float v = (0.25F + 0.14F * i) * len;
                Vec3 a = ne.lerp(yama, v).lerp(yama.lerp(goal, v), v).add(0, -0.3 * s, 0);
                Yougan.ito(d, himo.heat(1.5F - 0.6F * k).erode(0), q, a, a.add(0, -2.6 * s * k, 0), 0.20F * s, k, 0.1F);
            }
            Vec3 g = ahead.lengthSqr() < 1e-6 ? dir : ahead.normalize();
            // 掌を下へ。掴みに行く時は、手首から先だけが獲物へ折れる
            hand.draw(d.at(tip).litFrom(lamp).face(g).rotX(hit ? 0 : -18 * CoreCurve.clamp(age / NOBIRU)), 2.1F * s, skin.heat(hot * 0.98F));
            d.light(tip, 5 * s, Yougan.GLOW, 1.2F * len);
        });
        c.after(NOBIRU, () -> {
            Vec3 h = e == null ? c.target : e.position().add(0, high, 0);
            Yougan.hinoko(c, h, 0.6F * s, 0.7F, 18);
            FxScreen.shake(hit ? 0.30F : 0.40F, 7, h, 22);
            if (hit) return;
            Vec3 g = new Vec3(h.x, h.y, h.z);
            Yougan.tuti(c, g, 1.2F * s, 0.42F, 9, 0.26F);
            Yougan.doen(c, g, 1.5F * s, 0.22F, 8, c.dustRamp(g));
            Vec3 yoko = new Vec3(dir.z, 0, -dir.x);
            c.every(11, i -> {
                // 四本の爪が引いた跡
                Vec3 k = g.subtract(dir.scale(2.4 * s * CoreCurve.smooth(i / 11F)));
                if (i % 2 == 0) for (int j = -1; j <= 1; j += 2) c.emit("rock_pebble").ramp(c.dustRamp(g)).matte().at(k.add(yoko.scale(0.5 * j * s)).add(0, 0.1, 0)).dir(dir.add(0, 0.8, 0), 30).speed(0.08F, 0.22F).gravity(0.04F).life(12, 22).size(0.05F, 0.12F).playSpeed().randomStart().burst(2);
            });
        });
        if (hold) c.after(NOBIRU + HIKU, () -> Yougan.kanmuri(c, at.add(0, (MEN + 0.2) * s, 0), 1.7F * s, 3.0F * s, 11, 26));
    }

    // ------------------------------------------------------------ 爆ぜる

    private static void bakuha(FxContext c) {
        Vec3 at = c.pos, land = c.target, top = at.add(0, FUTI * c.scale, 0), up = new Vec3(0, 1, 0);
        float s = c.scale, yaw = c.param(0, 0);
        int fly = OTIRU - BAKU, end = OWARI - BAKU + 26;
        FxGround ground = FxGround.around(c.level, at, 14);
        FxModel futa = new FxModel("jutsu/jigokugama_futa");
        FxStyle ki = ita(futa), himo = himo(), iki = iki(), halo = hikari();
        Vec3 go = land.subtract(at).multiply(1, 0, 1).normalize(), yoko = new Vec3(go.z, 0, -go.x);
        float muki = (float) (Mth.atan2(go.x, go.z) * Mth.RAD_TO_DEG);
        // 蓋: 宙で裏表に返りながら飛び、縁で立って、鐘のようにわんわんと回って倒れ、火が回って灰になる
        c.draw(end, (d, u, age) -> {
            Vec3 p;
            float tilt, spin, burn = ease(age, KAERU - BAKU, end - 2);
            if (age < fly) {
                float k = age / fly;
                p = top.lerp(land, k).add(0, 11.5 * s * 4 * k * (1 - k) * (1 - 0.25 * k), 0);
                tilt = 360 * 2.0F * k + 26 * k;
                spin = age * 7;
            } else {
                float k = CoreCurve.clamp((age - fly) / 24F), r = 1 - k;
                tilt = 26 * r * r;
                spin = 40 * (age - fly) * (0.4F + 1.3F * k);
                p = land.add(0, 0.05 + Mth.sin(tilt * Mth.DEG_TO_RAD) * 4.6 * s, 0);
            }
            float a = age < fly ? muki : muki + spin;
            d.at(p).litFrom(p.add(0, 2, 0)).rotY(a).rotX(tilt).rotY(age < fly ? spin : -spin);
            futa.draw(d, SIZE * s, ki.heat(1.18F - 0.25F * CoreCurve.clamp(age / 40F) + 0.6F * burn).erode(burn));
        });
        c.after(fly, () -> {
            FxScreen.shake(0.75F, 14, land, 30);
            Yougan.doen(c, land, 4.2F * s, 0.40F, 18, c.dustRamp(land));
            Yougan.tuti(c, land, 3.6F * s, 0.46F, 16, 0.30F);
            Yougan.hinoko(c, land.add(0, 0.4, 0), 4 * s, 0.6F, 26);
        });
        // 火の柱と、弧を描いて降る熔岩
        c.draw(44, (d, u, age) -> {
            float power = CoreCurve.back(age / 4F) * (1 - ease(age, 12, 40));
            if (power <= 0.02F) return;
            Yougan.hibashira(d, iki, top.add(0, -1.6 * s, 0), up, 14.5F * s * power, 2.7F * s, age);
            Yougan.funsui(d, himo, top, up, age, power, 26, 0.95F * s, 1.15F * s, 71);
            d.billboard(halo.heat(0.65F).alpha(0.7F * power), top.add(0, 2.6 * s, 0), 9.0F * s * power, 0);
            d.warpHeat(top.add(0, 6 * s, 0), 7 * s, 0.35F * power);
            d.light(top.add(0, 3 * s, 0), 20 * s, Yougan.GLOW, 3.0F * power);
        });
        FxScreen.shake(1.3F, 26, at, 60);
        FxScreen.flash(0xFFD9A0, 0.35F, 5);
        Stage.bloom(c, () -> top.add(0, 2, 0), 46, 0xFF9A48, 0.7F, 1, 5, 18);
        Yougan.kanmuri(c, top, 5.6F * s, 6.6F * s, 24, 40);
        Yougan.hinoko(c, top.add(0, 1, 0), 3.6F * s, 1.6F, 90);
        Yougan.doen(c, at, 6.6F * s, 0.62F, 22, c.dustRamp(at));
        FxStyle ring = FxStyle.tile("wind", "noise").uvA(9, 1).uvB(5, 2).scrollA(0.012F, 0.02F).scrollB(-0.004F, 0.03F).warp(0.2F).ramp(Yougan.HARA).glow(0.2F).bloom(0.3F).lit(0.4F).edge(0, 0.45F).edgeSoft(0.25F).soft(0.4F);
        c.draw(18, (d, u, age) -> {
            float q = (TUBA + 9.5F * CoreCurve.out(u)) * s;
            d.groundRing(ring.erode(0.08F + 0.92F * u).heat(1.1F - 0.7F * u), at, q - 2.4F * s, q, 1.9F * (1 - u) * s, ground);
        });
        // 煙は柱にも笠にもせず、風下へ千切れて流す
        Vec3 kaze = yoko.scale(0.55).add(go.scale(-0.25)).add(0, 0.55, 0);
        c.every(20, i -> {
            if (i % 2 == 0) c.emit("smoke_billow").ramp(Yougan.HARA).glow(0.10F).bloom(0.3F).lit(0.1F).soft(0.6F).at(top.add(kaze.scale(2 + 0.35 * i)).add(0, 1.5 * s, 0)).sphere(2.2F * s).dir(kaze, 24).speed(0.16F, 0.40F).drag(0.965F).life(34, 60).size(1.1F * s, 2.3F * s).sizeCurve(Curve.of(0, 0.5F, 1, 1.8F)).heat(Curve.of(0, 1.0F, 0.35F, 0.55F, 1, 0.12F)).alpha(0.85F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.45F, 0.22F, 1, 1)).rotation(-60, 60).burst(2);
        });
        c.after(10, () -> Yougan.hai(c, at.add(0, 9 * s, 0), 11 * s, 3 * s, 46));
        // 噴きこぼれ。当たりと同じ式で流す
        NagareFx flow = new NagareFx(c, Jigokugama.kobore(c.level, at), at.y, 46);
        int last = OWARI - BAKU + 20;
        c.every(last, i -> {
            Jigokugama.nagasu(flow.f, at, yaw, s, i);
            if (i > 40) flow.busy = 0;
            flow.tick();
        });
        c.draw(last, (d, u, age) -> {
            flow.gone = ease(age, last - 22, last - 1);
            flow.draw(d, d.partial());
            if (age < 50) flow.light(d, at, 11 * s, 1.4F * (1 - age / 50F));
        });
    }
}
