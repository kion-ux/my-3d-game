package dev.kiso.ninkai.client.jutsu.yoton;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.yoton.Nagare;
import dev.kiso.ninkai.jutsu.pack.yoton.YouganKyojin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 寝起きの悪い大入道。熔岩の池で寝ていた岩の坊主が、片目を開け、体を引き抜き、火の欠伸をして、起こした奴を睨む。
 * 流れ: 池が湧く(0) → 禿げ頭がぬっと出る(9) → 片目が開く(21) → 縁に手を突いて体を引き抜く(31) → 天へ火の欠伸(46〜63) → 睨む(67) → 拳・吐く・頭から噴く → 欠伸して沈む。
 * 見せ場: 目の前で開く片目、空を焦がす欠伸、俯いて禿げ頭の火口から撃つ火山弾、敵が居ないと膨らむ熔岩の鼻提灯。
 */
final class KyojinFx {
    private static final SkyTone ASA = SkyTone.of(0x2E2226, 0x7A4632, 0xD07A40).cloud(0.45F, 0x32242A, 0xD88A50).glow(0xFF8A44, 0.40F).land(0xD89468, 0.48F, 0.20F).dim(0.22F).haze(0.10F);
    private static final String[] CLIP = {"okiru", "mati", "kobushi_r", "kobushi_l", "haku", "funka", "nemuru"};

    private KyojinFx() {}

    static void register() {
        FxRegistry.registerEntity("yoton/yougan_kyojin/nyudou", (JutsuZone e) -> new Nyudou(e));
        FxRegistry.register("yoton/yougan_kyojin/dan", DanFx::dan);
    }

    private static final class Nyudou extends BodyFx<JutsuZone> {
        private final FxModel body = new FxModel("jutsu/yougan_nyudou");
        private final FxStyle skin = body.skin(Yougan.KARA).glow(0.42F).bloom(0.55F).lit(0.95F).soft(0), wet = body.skin(Yougan.MITSU).glow(0.35F).bloom(0.75F).lit(0.15F).soft(0);
        private final FxStyle himo = FxStyle.tile("you_nagare", "noise").uvA(0.7F, 1).uvB(1, 1).warp(0.1F).calm(0.2F).ramp(Yougan.MITSU).glow(0.35F).bloom(0.75F).lit(0).soft(0).edge(0.10F, 0.10F).edgeSoft(0.04F);
        private final FxStyle iki = Yougan.nagare(1.4F, 1, -0.12F).calm(0.2F).lit(0).edge(0.06F, 0.20F).edgeSoft(0.10F), awa = Yougan.nagare(1.5F, 1.5F, 0.004F).heat(1.15F), halo = FxStyle.glow().ramp(Yougan.HINOKO).glow(0.9F).bloom(0.6F).soft(0);
        private Vec3 at;
        private float s, yaw, yawO, wantYaw, shift, shiftO;
        private int act = -1, serial = -1, start;
        private NagareFx pool;
        private FxGround ground;
        private Sky sky;

        Nyudou(JutsuZone e) {
            super(e);
        }

        private Vec3 way(float partial) {
            return YouganKyojin.way(Mth.rotLerp(partial, yawO, yaw));
        }

        private int read() {
            float v = e.fxParam();
            int k = (int) (v / 360);
            wantYaw = v - k * 360F;
            int now = k % 8, n = k / 8;
            if (n != serial) {
                boolean first = serial < 0;
                serial = n;
                act = Math.min(now, CLIP.length - 1);
                start = age;
                body.play("yougan_nyudou/" + CLIP[act]);
                if (first) yaw = yawO = wantYaw;
            }
            return age - start;
        }

        private void begin() {
            at = e.position();
            s = e.fxScale();
            ground = FxGround.around(c.level, at, 12);
            pool = new NagareFx(c, YouganKyojin.pool(c.level, at), at.y, 34);
            sky = Stage.sky(at, 70, ASA, 8, 64, 26);
            LoopSound.follow(e, "yoton.yougan_kyojin.numa", 1.4F, () -> e.isAlive() && !e.ending() && act != YouganKyojin.NEMURU).fade(14, 40);
            Yougan.tuti(c, at, 2.4F * s, 0.42F, 14, 0.3F);
            Yougan.doen(c, at, 3.2F * s, 0.22F, 12, c.dustRamp(at));
            FxScreen.shake(0.35F, 14, at, 34);
            LivingEntity who = e.owner();
            if (who == null) return;
            if (c.mine()) Stage.quiet(76);
            cuts(who);
        }

        private void cuts(LivingEntity who) {
            Vec3 f = YouganKyojin.way(yaw), r = new Vec3(f.z, 0, -f.x);
            CutList l = CutList.of(who, JutsuRank.A);
            Vec3 a = at.add(f.scale(7.2 * s)), hi = at.add(0, 5 * s, 0);
            // 広く空いている側から撮る
            int side = Yougan.open(c.level, hi, a.add(r.scale(4.5 * s)).add(0, 1.5, 0)) >= Yougan.open(c.level, hi, a.add(r.scale(-4.5 * s)).add(0, 1.5, 0)) ? 1 : -1;
            Vec3 w = r.scale(side);
            // 一: 池の縁、地面すれすれ。禿げ頭が浮き、片目だけが開く
            l.cut(29).from(CutList.at(at.add(f.scale(5.6 * s)).add(w.scale(2.6 * s)).add(0, 1.15, 0))).to(CutList.at(at.add(f.scale(4.9 * s)).add(w.scale(1.5 * s)).add(0, 1.0, 0))).look(CutList.at(at.add(0, 0.8 * s, 0))).lookTo(CutList.at(at.add(0, 1.0 * s, 0))).fov(-0.04F, -0.16F).roll(5, 1);
            // 二: 術者の足元から。山が立ち上がる
            l.cut(17).from(l.me(1.3, 0.35, -2.2)).to(l.me(1.7, 0.45, -3.0)).look(() -> at.add(0, 2.5 * s, 0)).lookTo(() -> at.add(0, 5.5 * s, 0)).fov(0.02F, 0.12F).roll(-5, -1).wipe(Sakuga.Wipe.YABURE, 5, 0xC2481C);
            // 三: 顔の高さ。火の欠伸から、睨みまで
            l.cut(25).from(CutList.at(at.add(f.scale(8.5 * s)).add(w.scale(7.5 * s)).add(0, 4.2 * s, 0))).to(CutList.at(at.add(f.scale(9.8 * s)).add(w.scale(3.0 * s)).add(0, 4.6 * s, 0))).look(CutList.at(at.add(0, 7.6 * s, 0))).lookTo(CutList.at(at.add(f.scale(3.6 * s)).add(0, 4.7 * s, 0))).fov(0.10F, -0.02F).roll(-4, 2);
            l.out(9);
            l.gaze(1, 6, () -> at.add(0, 0.8, 0), 0.7F).gaze(28, 8, () -> at.add(0, 4.8 * s, 0), 0.75F, 2, 0.4F).gaze(45, 8, () -> at.add(0, 7.0 * s, 0), 0.75F, -2, 0).gaze(62, 6, () -> at.add(0, 4.6 * s, 0), 0.7F, 0, 0.5F).gaze(78, 12, null, 0);
            l.play();
        }

        // -------------------------------------------------------- 毎 tick

        @Override
        protected void update() {
            if (at == null) {
                read();
                begin();
            }
            int t = read();
            yawO = yaw;
            yaw += Mth.wrapDegrees(wantYaw - yaw) * 0.38F;
            shiftO = shift;
            boolean fist = act == YouganKyojin.KOBUSHI_R || act == YouganKyojin.KOBUSHI_L;
            float want = fist && t > 6 && t < 24 ? Mth.clamp(e.fxColor() / 100F - YouganKyojin.REACH, -3.5F, 1) * s : 0;
            shift += (want - shift) * (t < 13 ? 0.45F : 0.2F);
            Vec3 f = way(1), r = new Vec3(f.z, 0, -f.x);
            pour();
            if (e.ending()) return;
            switch (act) {
                case YouganKyojin.OKIRU -> okiru(t, f, r);
                case YouganKyojin.MATI -> mati(t, f);
                case YouganKyojin.KOBUSHI_R, YouganKyojin.KOBUSHI_L -> {
                    if (t == YouganKyojin.HIT) slam(YouganKyojin.fist(at, yaw, e.fxColor() / 100F, s), f, 1);
                }
                case YouganKyojin.HAKU -> {
                    if (t == YouganKyojin.SPIT) {
                        Vec3 p = YouganKyojin.mouth(at, yaw, s);
                        Yougan.hinoko(c, p, 0.5F, 0.8F, 20);
                        c.emit("lava_blob").ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).at(p).dir(f.add(0, 0.25, 0), 24).speed(0.35F, 0.8F).gravity(0.05F).life(14, 26).size(0.16F, 0.42F).sizeCurve(Curve.SHRINK).playSpeed().randomStart().burst(14);
                    }
                }
                case YouganKyojin.FUNKA -> funka(t, f, r);
                default -> {
                    if (t == 66) {
                        // 最後のひと息が、煙の輪になって出る
                        c.emit("smoke_billow").ramp(Yougan.KEMURI).matte().soft(0.6F).at(at.add(0, 0.8, 0)).ring(0.5F, 0.1F).outward().lift(0.09F).speed(0.05F, 0.06F).drag(0.95F).life(34, 44).size(0.6F, 0.9F).erode(Curve.of(0, 0, 0.5F, 0.2F, 1, 1)).burst(14);
                        Yougan.kanmuri(c, at.add(0, 0.3, 0), 1.0F * s, 1.0F, 6, 18);
                    }
                }
            }
            // 頭の火口はいつも燻っている。腹を立てるほど濃い
            Vec3 top = body.at("crater");
            if (top != null && top.y > at.y + 0.6 && t % (act == YouganKyojin.FUNKA ? 1 : 4) == 0) c.emit("smoke_billow").ramp(Yougan.KEMURI).matte().soft(0.5F).at(top).dir(new Vec3(0.12, 1, 0.05), 12).speed(0.05F, 0.10F).drag(0.98F).life(30, 48).size(0.35F, 0.7F).sizeCurve(Curve.of(0, 0.5F, 1, 2.4F)).erode(Curve.of(0, 0.05F, 0.4F, 0.2F, 1, 1)).rotation(-20, 20).burst(1);
        }

        private void pour() {
            Nagare n = pool.f;
            if (age < 34) for (int i = 0; i < 13; i++) {
                float a = i * 2.39996F, q = 0.62F * Mth.sqrt(i) * s;
                n.pour(at.x + Mth.cos(a) * q, at.y, at.z + Mth.sin(a) * q, 0.062F * s * s, Mth.cos(a) * 0.05, Mth.sin(a) * 0.05);
            } else if (act != YouganKyojin.NEMURU && age % 3 == 0) {
                float a = c.rand(0, 6.28F), q = c.rand(0, 2.6F) * s;
                n.pour(at.x + Mth.cos(a) * q, at.y, at.z + Mth.sin(a) * q, 0.03F, 0, 0);
                for (int k = 0; k < n.heat.length; k++) if (n.depth[k] > 0.12F) n.heat[k] = Math.min(1, n.heat[k] + 0.012F);
            }
            if (act == YouganKyojin.NEMURU && age - start > 40) {
                n.cooling = 3.2F;
                pool.busy = 0;
            }
            n.step();
            pool.tick();
        }

        private void okiru(int t, Vec3 f, Vec3 r) {
            if (t == 3) Yougan.kanmuri(c, at.add(0, 0.3, 0), 2.0F * s, 1.8F * s, 11, 24);
            if (t == 28) {
                Yougan.kanmuri(c, at.add(0, 0.4, 0), 3.9F * s, 4.2F * s, 20, 34);
                Yougan.hinoko(c, at.add(0, 1.5, 0), 2.4F * s, 1.0F, 46);
                Yougan.doen(c, at, 4.6F * s, 0.34F, 14, Yougan.KEMURI);
                FxScreen.shake(0.75F, 16, at, 40);
                Stage.shine(() -> at.add(0, 1, 0), 26, 0xFF7A34, 0.8F, 2, 10, 26);
            }
            if (t == 36) {
                // 両手を縁に突く
                for (int g = -1; g <= 1; g += 2) {
                    Vec3 p = at.add(f.scale(3.4 * s)).add(r.scale(5.6 * g * s));
                    Yougan.tuti(c, p, 0.9F, 0.4F, 8, 0.26F);
                    Yougan.doen(c, p, 1.2F, 0.16F, 7, c.dustRamp(p));
                }
                FxScreen.shake(0.45F, 9, at, 30);
            }
            if (t >= YouganKyojin.YAWN && t < YouganKyojin.SHUT) {
                Vec3 p = body.at("mouth");
                if (p != null) {
                    Vec3 up = f.scale(0.35).add(0, 1, 0).normalize();
                    if (t % 2 == 0) Yougan.hinoko(c, p.add(up), 0.8F, 0.9F, 5);
                    c.emit("smoke_billow").ramp(Yougan.HARA).glow(0.12F).bloom(0.35F).lit(0).soft(0.5F).at(p.add(up.scale(5.5 * s))).dir(up, 26).speed(0.10F, 0.26F).drag(0.95F).life(26, 40).size(0.9F, 1.8F).sizeCurve(Curve.of(0, 0.5F, 1, 1.9F)).heat(Curve.of(0, 0.95F, 0.4F, 0.4F, 1, 0.15F)).erode(Curve.of(0, 0.05F, 0.4F, 0.25F, 1, 1)).rotation(-20, 20).burst(2);
                }
                if (t % 4 == 0) FxScreen.shake(0.22F, 6, at, 30);
            }
            if (t == 65 && c.mine()) Sakuga.hold(3, 0.05F);
            if (t == 66) {
                FxScreen.shake(0.4F, 8, at, 30);
                if (c.mine()) FxScreen.speedLines(0.35F, 7, 0xFFB070);
            }
        }

        private void mati(int t, Vec3 f) {
            int k = t % 90;
            Vec3 nose = body.at("mouth");
            if (nose == null) return;
            if (k == 57) c.emit("smoke_steam").ramp(Yougan.KEMURI).matte().at(nose).dir(f.add(0, -0.3, 0), 14).speed(0.08F, 0.16F).drag(0.93F).life(18, 28).size(0.4F, 0.8F).alpha(0.8F, Curve.BELL).burst(6);
            if (k == 68) {
                Vec3 p = nose.add(f.scale(0.5 * s)).add(0, 0.7 * s, 0);
                Yougan.hinoko(c, p, 0.6F, 0.5F, 18);
                c.emit("lava_blob").ramp(Yougan.MITSU).glow(0.35F).bloom(0.7F).at(p).sphere(0.7F).outward().speed(0.14F, 0.3F).gravity(0.045F).life(14, 24).size(0.10F, 0.24F).sizeCurve(Curve.SHRINK).playSpeed().randomStart().burst(12);
            }
        }

        /** 岩の拳が着く */
        private void slam(Vec3 p0, Vec3 f, float k) {
            Vec3 p = new Vec3(p0.x, ground.height(p0.x, p0.z) + 0.05, p0.z);
            FxScreen.shake(0.8F * k, 14, p, 34);
            if (p.distanceToSqr(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < 400) FxScreen.speedLines(0.25F, 4, 0xFFC090);
            Yougan.kanmuri(c, p, 2.9F * s, 2.4F * s, 13, 26);
            Yougan.tuti(c, p, 1.8F * s, 0.62F, 18, 0.36F);
            Yougan.doen(c, p, 2.6F * s, 0.42F, 14, c.dustRamp(p));
            Yougan.hinoko(c, p.add(0, 0.5, 0), 1.2F, 0.7F, 26);
            FxStyle crack = FxStyle.sprite("rock_crack_" + (1 + c.random.nextInt(3))).ramp(Yougan.KARA).heat(1.05F).glow(0.45F).bloom(0.6F).lit(0.4F);
            c.decal(crack, p, 6.5F * s, c.rand(0, 360), 200);
            FxStyle ring = FxStyle.tile("wind", "noise").uvA(7, 1).uvB(4, 2).scrollA(0.012F, 0.02F).scrollB(-0.004F, 0.03F).warp(0.2F).ramp(c.dustRamp(p)).matte().edge(0, 0.45F).edgeSoft(0.25F).soft(0.4F);
            c.draw(13, (d, t, age) -> {
                float q = (2 + 7.5F * CoreCurve.out(t)) * s;
                d.groundRing(ring.erode(0.1F + 0.9F * t).alpha(1), p, q - 1.6F, q, 1.1F * (1 - t), ground);
            });
            c.draw(16, (d, t, age) -> d.light(p.add(0, 1.2, 0), 9 * s, Yougan.GLOW, 2.2F * (1 - t)));
        }

        private void funka(int t, Vec3 f, Vec3 r) {
            if (t == 9 || t == 16) {
                for (int g = -1; g <= 1; g += 2) {
                    Vec3 p = at.add(f.scale(6.6 * s)).add(r.scale(4.5 * g * s)), q = new Vec3(p.x, ground.height(p.x, p.z), p.z);
                    Yougan.tuti(c, q, 1.2F * s, 0.5F, 10, 0.3F);
                    Yougan.doen(c, q, 1.7F * s, 0.30F, 9, c.dustRamp(q));
                }
                FxScreen.shake(0.6F, 10, at, 34);
            }
            if (t == YouganKyojin.BLOW) {
                Vec3 p = YouganKyojin.crown(at, yaw, s);
                FxScreen.shake(0.85F, 18, at, 40);
                Stage.bloom(c, () -> p, 40, 0xFF9A48, 0.5F, 1, 4, 14);
                Yougan.doen(c, at.add(f.scale(6 * s)), 3 * s, 0.4F, 12, Yougan.KEMURI);
            }
            if (t >= YouganKyojin.BLOW && t < YouganKyojin.BLOW + 24) {
                Vec3 p = body.at("crater");
                if (p != null) {
                    Vec3 out = f.scale(0.55).add(0, 1, 0).normalize();
                    Yougan.hinoko(c, p, 0.6F * s, 1.1F, 5);
                    c.emit("smoke_billow").ramp(Yougan.HARA).glow(0.10F).bloom(0.3F).lit(0).soft(0.5F).at(p.add(out.scale(2.5 * s))).dir(out, 18).speed(0.25F, 0.5F).drag(0.93F).life(28, 46).size(0.8F, 1.6F).sizeCurve(Curve.of(0, 0.5F, 1, 2.2F)).heat(Curve.of(0, 0.9F, 0.35F, 0.35F, 1, 0.12F)).erode(Curve.of(0, 0.05F, 0.4F, 0.2F, 1, 1)).rotation(-20, 20).burst(2);
                }
                if (t % GAP == 2) FxScreen.shake(0.35F, 6, at, 30);
            }
        }

        private static final int GAP = YouganKyojin.GAP;

        // -------------------------------------------------------- 描く

        @Override
        public void render(FxDraw d, float partial) {
            if (at == null) return;
            float t = age - 1 + partial - start;
            float fade = e.fade(partial);
            pool.gone = CoreCurve.smooth((fade - 0.35F) / 0.65F);
            pool.draw(d, partial);
            if (fade <= 0.02F) nyudou(d, t, partial);
            if (fade < 0.3F) d.light(at.add(0, 1.6, 0), 11 * s, Yougan.GLOW, 1.5F * CoreCurve.clamp(age / 12F) * (act == YouganKyojin.NEMURU ? 1 - CoreCurve.smooth(t / 80) : 1));
        }

        private void nyudou(FxDraw d, float t, float partial) {
            Vec3 f = way(partial), o = at.add(f.scale(Mth.lerp(partial, shiftO, shift))).add(0, 0.25, 0);
            float turn = (float) Math.toDegrees(Math.atan2(f.x, f.z)), hot = 1;
            if (act == YouganKyojin.FUNKA) hot += 0.05F * CoreCurve.smooth(t / 20) * (1 - CoreCurve.smooth((t - 50) / 10));
            float quake = act == YouganKyojin.FUNKA && t > 17 && t < 50 ? 0.05F * s : 0;
            if (quake > 0) o = o.add(quake * Mth.sin(t * 5.1F), 0, quake * Mth.cos(t * 6.3F));
            // 池から上がった体には、まだ溶けた熔岩が被っていて、上から冷えて黒くなる
            float melt = act == YouganKyojin.OKIRU ? 0.10F + 0.90F * CoreCurve.smooth((t - 3) / 14) * (t < 24 ? 1 : 0) + (t < 24 ? 0 : 0.90F * CoreCurve.smooth((t - 30) / 26)) : 1;
            FxDraw at2 = d.at(o).litFrom(o.add(f.scale(3)).add(0, 3, 0)).rotY(turn);
            if (melt < 1) body.draw(at2, YouganKyojin.SIZE * s, skin.heat(hot), wet.heat(1.25F).erode(melt));
            else body.draw(at2, YouganKyojin.SIZE * s, skin.heat(hot));
            Vec3 mouth = body.at("mouth"), top = body.at("crater"), hr = body.at("tip_r"), hl = body.at("tip_l");
            if (mouth == null || top == null || hr == null || hl == null) return;
            if (act == YouganKyojin.OKIRU) {
                if (t > 27 && t < 60) sizuku(d, t - 27, new Vec3[] {hr, hl, mouth, body.at("ear_r"), body.at("ear_l"), body.at("fore_r"), body.at("fore_l"), body.at("arm_r"), body.at("arm_l")});
                if (t > YouganKyojin.YAWN - 1 && t < YouganKyojin.SHUT + 6) akubi(d, mouth, f, t - YouganKyojin.YAWN + 1);
            } else sizuku2(d, new Vec3[] {hr, hl, mouth}, partial);
            if (act == YouganKyojin.MATI) hanachouchin(d, mouth, f, t % 90);
            if (act == YouganKyojin.FUNKA && t >= YouganKyojin.BLOW - 1 && t < YouganKyojin.BLOW + 34) {
                Vec3 out = f.scale(0.62).add(0, 1, 0).normalize();
                float power = CoreCurve.back((t - YouganKyojin.BLOW + 1) / 4) * (1 - CoreCurve.smooth((t - YouganKyojin.BLOW - 18) / 16));
                Yougan.funsui(d, himo, top, out, t - YouganKyojin.BLOW + 1, power, 15, 0.62F * s, s * 0.62F, 7);
                d.billboard(halo.heat(0.6F).alpha(0.6F * power), top.add(out.scale(1.4 * s)), 3.4F * s * power, 0);
            }
            if (act == YouganKyojin.HAKU && t >= YouganKyojin.SPIT - 1 && t < YouganKyojin.SPIT + 9) Yougan.funsui(d, himo, mouth, f.add(0, 0.12, 0).normalize(), t - YouganKyojin.SPIT + 1, 1 - CoreCurve.smooth((t - YouganKyojin.SPIT - 2) / 7), 9, 0.7F * s, s * 0.5F, 31);
        }

        /** 体から池へ、餅のように伸びて千切れる糸 */
        private void sizuku(FxDraw d, float t, Vec3[] from) {
            FxPath p = new FxPath();
            for (int i = 0; i < from.length * 2; i++) {
                Vec3 a = from[i % from.length];
                if (a == null) continue;
                float h = Yougan.hash(i * 7 + 3), k = (t - 5 * h) / (12 + 12 * Yougan.hash(i * 3));
                if (k <= 0 || k >= 1) continue;
                Vec3 q = a.add(0.9 * s * (h - 0.5), -0.2, 0.9 * s * (Yougan.hash(i * 5) - 0.5)), b = new Vec3(Mth.lerp(0.35, q.x, at.x), at.y + 0.4, Mth.lerp(0.35, q.z, at.z));
                if (q.y < b.y + 0.4) continue;
                Yougan.ito(d, himo.heat(1.45F - 0.5F * k).erode(0), p, q, b, (0.30F + 0.30F * h) * s, k, 0.2F);
            }
        }

        /** いつも手や顎から垂れている雫 */
        private void sizuku2(FxDraw d, Vec3[] from, float partial) {
            FxPath p = new FxPath();
            float now = age - 1 + partial;
            for (int i = 0; i < from.length * 2; i++) {
                float span = 26 + 20 * Yougan.hash(i * 7), x = (now + i * 17) / span, q = Mth.frac(x);
                Vec3 a = from[i % from.length].add(0.8 * s * (Yougan.hash(i * 5 + (int) x) - 0.5), 0.2, 0.8 * s * (Yougan.hash(i * 9 + (int) x) - 0.5));
                float hang = Math.min(1, q * 2.2F), fall = Math.max(0, q - 0.45F) * span;
                Vec3 tip = a.add(0, -0.45 * hang * s - 0.03 * fall * fall, 0);
                if (tip.y < at.y + 0.3 || a.y < at.y + 0.6) continue;
                p.clear();
                Vec3 up = fall > 0 ? tip.add(0, 0.35 * s, 0) : a;
                for (int k = 0; k <= 4; k++) {
                    Vec3 v = up.lerp(tip, k / 4F);
                    p.add(v.x, v.y, v.z, 0.10F * s * (0.35F + 0.9F * k / 4F), 1);
                }
                d.ribbon(himo.heat(1.35F).erode(0), p);
            }
        }

        /** 火の欠伸。腹の底から、重い炎が喉いっぱいに噴き上がる */
        private void akubi(FxDraw d, Vec3 mouth, Vec3 f, float t) {
            float len = YouganKyojin.SHUT - YouganKyojin.YAWN, power = CoreCurve.back(t / 6) * (1 - CoreCurve.smooth((t - len) / 6));
            if (power <= 0.02F) return;
            Vec3 dir = f.scale(0.30).add(0, 1, 0).normalize();
            Yougan.hibashira(d, iki, mouth.subtract(dir.scale(0.8 * s)), dir, 7.2F * s * power, 1.05F * s, t);
            Yougan.funsui(d, himo, mouth, dir, t, power, 16, 0.55F * s, 0.6F * s, 51);
            d.billboard(halo.heat(0.6F).alpha(0.6F * power), mouth.add(dir.scale(2 * s)), 4.6F * s * power, 0);
            d.warpHeat(mouth.add(dir.scale(4 * s)), 4.5F * s, 0.3F * power);
            d.light(mouth.add(dir.scale(2 * s)), 13 * s, Yougan.GLOW, 2.2F * power);
        }

        /** 熔岩の鼻提灯。寝息で膨らみ、びくりと起きた拍子に割れる */
        private void hanachouchin(FxDraw d, Vec3 mouth, Vec3 f, float k) {
            if (k < 42 || k > 68.5F) return;
            float q = (k - 42) / 26, r = (0.16F + 0.95F * CoreCurve.smooth(q) + 0.16F * Mth.sin(k * 0.55F) * q) * s;
            Vec3 p = mouth.add(f.scale(0.35 * s + r * 0.8)).add(0, 0.65 * s, 0);
            d.at(p).litFrom(p).rotY(k * 2).scale(1, 1 + 0.08F * Mth.sin(k * 0.8F), 1).sphere(awa, r);
        }
    }
}
