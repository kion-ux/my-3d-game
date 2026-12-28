package dev.kiso.ninkai.client.yasha.tamao;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Glow;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.hud.Daiji;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Hokuto;
import dev.kiso.ninkai.client.yasha.Kyoku;
import dev.kiso.ninkai.client.yasha.YashaClient;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.tamao.Sora;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoShibai;
import dev.kiso.ninkai.entity.yasha.tamao.TamaoWaza;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;

/**
 * 玉緒の舞台。茜の空を大凧がひとまわりし、通ったあとから屋台と提灯に灯が入る。
 * 二の段で夜が落ちて、空いっぱいに花火が上がりつづけ、三の段は金の冠と煙が空を覆い、凧の縁が燃える。
 */
public final class TamaButai extends Butai {
    /** 一の段: 宵の口。茜と藍 */
    private static final SkyTone YOI = SkyTone.of(0x17184A, 0x6E3C78, 0xFF9450).cloud(0.34F, 0x3E2850, 0xFFB47A).streak(0xFFC88A, 0.10F).stars(0.16F).glow(0xFFB468, 0.60F).land(0xFFD4B4, 0.50F, 0.96F).haze(0.24F);
    /** 二の段: 花盛りの夜 */
    static final SkyTone YORU = SkyTone.of(0x03051A, 0x0A113C, 0x2E2E66).cloud(0.16F, 0x070A24, 0x3C3C74).stars(0.80F).glow(0xFFCF90, 0.14F).land(0xBCBCEC, 0.50F, 0.90F).haze(0.24F);
    /** 三の段: 煙と金 */
    private static final SkyTone OOZUME = SkyTone.of(0x0E0812, 0x2C1822, 0x8A4A22).cloud(0.46F, 0x1A1018, 0xC87C40).stars(0.12F).glow(0xFFAA50, 0.50F).land(0xFFCCA0, 0.52F, 0.92F).haze(0.32F);
    /** 逆さ花火の、雲の上 */
    static final SkyTone UE = SkyTone.of(0x02030F, 0x070C2C, 0x1C2458).stars(1).streak(0xBFD0FF, 0.05F).glow(0xD8E4FF, 0.22F).land(0xB4BCEC, 0.60F, 0.90F).dim(0.55F).haze(0.30F);
    /** 別れ: 静かな星月夜 */
    private static final SkyTone SHIZUKA = SkyTone.of(0x02030C, 0x060A20, 0x161E3C).stars(1).glow(0xC8D4FF, 0.16F).land(0x98A0CC, 0.52F, 0.64F).haze(0.20F);
    static final Sakuga.Iro IRO = new Sakuga.Iro(0xF0641E, 0xFFE9B0, 0x14103A);

    final Matsuri matsuri = new Matsuri(this);
    final Tako tako = new Tako(this);
    @Nullable private Sky sky;
    @Nullable private Glow face;
    @Nullable private FxNode node, chiri;
    private boolean kari;

    TamaButai(Yasha who) {
        super(who);
    }

    static void register() {
        TamaFx.register();
        TamaWazaFx.register();
        TamaOugi.register();
        Senkou.register();
        Asobi.register();
    }

    @Nullable
    static TamaButai of(FxContext c) {
        return YashaClient.stage(c.entity()) instanceof TamaButai b ? b : null;
    }

    @Override
    protected Sakuga.Iro iro() {
        return IRO;
    }

    Scene scene() {
        return scene;
    }

    int dan() {
        return Math.max(1, phase);
    }

    /** 高く飛んでいるか */
    boolean takai() {
        double g = Targets.groundY(who.level(), who.getX(), who.getY(), who.getZ(), 1, 9);
        return Double.isNaN(g) || who.getY() - g > 1.7;
    }

    /** 遠くの花火を上げてよい時か */
    boolean hanabi() {
        return (scene == Scene.FIGHT || scene == Scene.BOW || scene == Scene.SHIFT) && move != TamaoShibai.SAIGO && move != TamaoWaza.SAKASA;
    }

    /** 凧から踏み切る。砂ではなく、火薬の粉が散る */
    @Override
    protected void kick(FxContext c, Vec3 at, float k) {
        Hi.ko(c, Hi.KIN, at.add(0, 0.2, 0), UP, 70, 0.04F, 0.16F * k).burst(Math.round(9 * k));
        c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.12, 0)).ring(0.25F, 0.3F).outward().lift(0.02F).speed(0.04F, 0.14F * k).drag(0.86F).life(8, 18).size(0.18F, 0.42F).alpha(Curve.HOLD_FADE).playSpeed().burst(Math.round(6 * k));
        NkSounds.play(who.level(), at, "yasha.tama.haneru", 0.6F * k, 1.2F);
    }

    // ------------------------------------------------------------ 場面

    @Override
    protected void scene(Scene s, int late) {
        if (node == null && s != Scene.LEAVE) {
            sora(usual(), s == Scene.BURN || s == Scene.ARRIVAL ? 50 : 30);
            face = Stage.shine(() -> feet().add(forward().scale(3.0)).add(1.4, 2.8, 0), 8.0F, 0xFFD8A8, 0.55F, 20, -1, 30).shade(0.05F);
            node = fx(who.home(), UP).draw(-1, (d, t, a) -> {
                tako.draw(d, a);
                TamaFx.tamaDraw(this, d, a);
            });
        }
        FxContext c = fx(who.home(), UP);
        switch (s) {
            case BURN -> {
                if (late <= 6 && who.foe() instanceof net.minecraft.world.entity.player.Player by) burnLetter(by);
            }
            case ARRIVAL -> {
                matsuri.tateru(0);
                if (late < 4) arrive(c);
                else matsuri.tomosu(1, 20);
            }
            case BOW, FIGHT -> {
                matsuri.tateru(1);
                matsuri.tomosu(1, 20);
                matsuri.tooihanabi();
                kyoku(s == Scene.BOW ? 50 : 20);
                mau();
            }
            case SHIFT -> shift(c, who.phase(), late);
            case FAREWELL -> farewell(c, late);
            case LEAVE -> {
                Kyoku.stop(30);
                matsuri.tomosu(0, 60);
                sora(SHIZUKA, 40);
                c.after(Math.max(1, 80 - late), matsuri::tatamu);
            }
        }
    }

    private SkyTone usual() {
        return phase >= 3 ? OOZUME : phase == 2 ? YORU : YOI;
    }

    @Override
    protected void phase(int n) {
        if (scene == Scene.SHIFT || scene == null || scene == Scene.BURN || scene == Scene.ARRIVAL) return;
        sora(usual(), 40);
    }

    void sora(SkyTone t, int in) {
        if (sky != null) sky.end();
        Vec3 h = who.home(), b = new Vec3(-1, 0, 0.3).normalize();
        sky = Stage.sky(h.add(0, 8, 0), 150, t, in, -1, 60).glowAt(() -> h.add(b.scale(90)).add(0, t == YOI ? 3 : t == OOZUME ? 16 : 52, 0));
    }

    /** 技の間だけ、空を借りる */
    void kari(SkyTone t, int in) {
        sora(t, in);
        kari = true;
    }

    @Override
    protected void close() {
        Kyoku.breath(() -> 1);
        if (face != null) face.end();
        if (sky != null) sky.end();
        if (node != null) node.kill();
        if (chiri != null) chiri.kill();
        matsuri.tatamu();
        Asobi.owaru();
    }

    @Override
    protected void tick() {
        matsuri.tick();
        tako.tick();
    }

    // ------------------------------------------------------------ 音と、舞う物

    void kyoku(int in) {
        if (!mine()) return;
        Kyoku.breath(() -> move == TamaoShibai.SAIGO ? 0 : move == TamaoShibai.OCHIRU ? 0.45 : move == TamaoWaza.SAKASA && Asobi.ochiteru() ? 0.6 : 1);
        Kyoku.play("yasha.tama.kyoku." + (phase >= 3 ? "san" : phase == 2 ? "ni" : "ichi"), 0.46F, in, 40, () -> alive() && mine() && scene != Scene.FAREWELL && scene != Scene.LEAVE);
    }

    /** 宵は火の粉と虫、夜は火の粉、大詰めは金の雨と煙 */
    private void mau() {
        if (chiri != null && chiri.alive()) return;
        FxContext c = fx(who.home(), UP);
        chiri = c.every(3, n -> {
            if (!alive() || !mine() || scene == Scene.LEAVE || scene == Scene.FAREWELL || move == TamaoShibai.SAIGO) return;
            var r = who.getRandom();
            Vec3 at = who.home().add(r.nextGaussian() * 9, 0, r.nextGaussian() * 9);
            if (phase >= 3) {
                c.emit(FxStyle.spark().ramp(Hi.KIN)).glow(1).bloom(0.7F).at(at.add(0, 7 + 4 * r.nextDouble(), 0)).dir(new Vec3(0.1, -1, 0), 14).speed(0.03F, 0.07F).turbulence(0.006F, 0.4F).life(80, 140).size(0.014F, 0.040F).streak(1.2F).alpha(Curve.HOLD_FADE).dieOnHit().burst(4);
                if (n % 7 == 0) Hi.kemuri(c, at.add(0, 1.2 + 3 * r.nextDouble(), 0), 1.2F, 1.1F, 2.2F).alpha(0.22F, Curve.BELL).life(90, 150).burst(1);
            } else {
                c.emit(FxStyle.spark().ramp(Hi.KIN)).glow(1).bloom(0.6F).at(at.add(0, 0.3 + 2 * r.nextDouble(), 0)).upward(40).speed(0.008F, 0.03F).turbulence(0.006F, 0.5F).gravity(-0.0004F).life(70, 130).size(0.010F, 0.026F).alpha(Curve.BELL).burst(phase == 2 ? 2 : 1);
                // 空で開いた花の、燃え残りの紙
                if (phase == 2 && n % 4 == 0) c.emit(FxStyle.tile("nuno", "noise")).ramp(Hi.NANAIRO[r.nextInt(7)]).glow(0.25F).lit(0.5F).at(at.add(0, 7, 0)).dir(new Vec3(0.2, -1, 0), 25).speed(0.012F, 0.03F).turbulence(0.006F, 0.5F).life(110, 170).size(0.03F, 0.06F).tumble().spin(-9, 9).dieOnHit().burst(1);
            }
        });
    }

    // ------------------------------------------------------------ 登場

    private void arrive(FxContext c) {
        boolean full = who.fullArrival();
        int kuru = full ? TamaoShibai.KURU : 44;
        // 凧の下を、灯が追いかける
        c.after(full ? 40 : 6, () -> {
            matsuri.tomosu(1, full ? 84 : 34);
            sound("yasha.tama.tomoru", 1, 1);
        });
        c.after(1, () -> sound("yasha.tama.unari", 1.2F, 1));
        for (int i = 0; i < (full ? 5 : 1); i++) {
            int k = i;
            c.after(8 + 24 * i, () -> sound("yasha.tama.unari", 1.0F, 0.9F + 0.06F * k));
        }
        c.after(kuru + 14, () -> {
            if (mine()) Daiji.show(who.role().title().getString(), I18n.get("yasha.ninkai." + who.role().id + ".yomi"), IRO, null);
        });
        // 名乗りの三発
        for (int i = -1; i <= 1; i++) {
            int k = i;
            c.after(Math.max(1, kuru - 14 + 5 * Math.abs(i)), () -> {
                Vec3 f = forward(), r = new Vec3(-f.z, 0, f.x), g = who.home().subtract(f.scale(46)).add(r.scale(k * 27));
                Hi.noboru(c, g, g.add(0, 30 - 7 * Math.abs(k), 0), 22, 1.4F, Hi.KIN);
                sound("yasha.tama.noboru", 0.8F, 1 + 0.1F * k);
                c.after(22, () -> {
                    Hi.sora(c, g.add(0, 30 - 7 * Math.abs(k), 0), k == 0 ? Hi.Hana.KIKU : Hi.Hana.BOTAN, k == 0 ? 33 : 21, k == 0 ? Hi.KIN : k < 0 ? Hi.MOMO : Hi.RURI, k == 0 ? Hi.BENI : Hi.KIN, 40 + k);
                    c.after(2, () -> sound(k == 0 ? "yasha.tama.don_oo" : "yasha.tama.don", 1.2F, 1));
                });
            });
        }
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(1, 12, () -> at(0, 1.4, 0), 0.85F).gaze(who.role().arrivalTicks(full) - 8, 10, null, 0);
        if (full) {
            Vec3 h = who.home(), f0 = Vec3.directionFromRotation(0, who.getYRot()), r0 = new Vec3(-f0.z, 0, f0.x);
            // 茜の空。遠くを、小さな四角い影がよぎる
            l.cut(38).from(() -> h.add(3, 0.9, 3)).to(() -> h.add(2.4, 1.1, 2.4)).look(() -> at(0, 0.6, 0)).fov(-0.06F, -0.18F).ease(CutList::linear).free();
            // 肩の後ろ。足の下を、祭りの灯が流れる
            l.cut(38).from(() -> at(1.5, 2.6, -3.6)).to(() -> at(1.1, 2.3, -3.0)).look(() -> at(0, 0.9, 3.2)).fov(0.24F, 0.32F).roll(-7, 4).ease(CutList::linear).free();
            // 横顔。髪が火の色になびく
            l.cut(24).from(() -> at(-1.9, 1.75, 1.1)).to(() -> at(-1.6, 1.70, 1.35)).look(() -> at(0, 1.6, 0)).fov(-0.12F, -0.18F).roll(3, -2).ease(CutList::linear).free();
            // 低く。提灯の下をくぐって、頭の上を越える
            l.cut(TamaoShibai.KURU - 100 + 2).from(() -> h.add(f0.scale(4.6)).add(r0.scale(-1.9)).add(0, 0.45, 0)).to(() -> h.add(f0.scale(5.4)).add(r0.scale(-1.2)).add(0, 0.35, 0)).look(() -> at(0, 0.9, 0)).fov(0.14F, 0.26F).roll(-6, 0).free();
            // 止まって、見得。背で三発が開く
            l.cut(who.role().arrivalTicks(true) - TamaoShibai.KURU - 14).from(() -> at(1.5, -0.8, 3.7)).to(() -> at(1.0, -0.9, 5.2)).look(() -> at(0, 1.5, 0)).lookTo(() -> at(0, 3.0, -6)).fov(0.14F, 0.24F).roll(3, 0).free();
        } else l.cut(62).from(() -> at(1.6, -0.6, 3.9)).to(() -> at(1.1, -0.6, 5.2)).look(() -> at(0, 1.4, 0)).lookTo(() -> at(0, 3.0, -6)).fov(0.12F, 0.24F).free();
        l.out(12).play();
    }

    // ------------------------------------------------------------ 段の変わり目

    private void shift(FxContext c, int to, int late) {
        Vec3 h = who.home();
        mau();
        matsuri.tateru(1);
        matsuri.tooihanabi();
        c.after(Math.max(1, 22 - late), () -> {
            sora(usual(), to == 2 ? 26 : 40);
            kyoku(to == 2 ? 30 : 24);
        });
        if (to == 2) {
            // 夜が落ちて、場の縁から、早打ち
            for (int i = 0; i < 13; i++) {
                int k = i;
                c.after(Math.max(1, 34 + 4 * i - late), () -> {
                    double a = Math.toRadians(-100 + 200 * k / 12.0) + Math.toRadians(who.yBodyRot);
                    Vec3 g = h.add(Math.sin(-a) * -26, 0, Math.cos(a) * -26);
                    Hi.noboru(c, g, g.add(0, 19 + 5 * Hi.hash(k), 0), 12, 0.9F, Hi.NANAIRO[k % 7]);
                    sound("yasha.tama.noboru", 0.5F, 1.1F + 0.03F * k);
                    c.after(12, () -> {
                        Hi.sora(c, g.add(0, 19 + 5 * Hi.hash(k), 0), k % 3 == 2 ? Hi.Hana.WA : k % 3 == 1 ? Hi.Hana.BOTAN : Hi.Hana.KIKU, 8.5F, Hi.NANAIRO[k % 7], Hi.NANAIRO[(k + 3) % 7], k * 7);
                        sound("yasha.tama.don", 0.7F, 1.2F);
                    });
                });
            }
            c.after(Math.max(1, 74 - late), () -> {
                Vec3 g = h.subtract(forward().scale(50));
                Matsuri.ageru(c, g, g.add(0, 34, 0), Hi.Hana.SENRIN, 27, Hi.KIN, Hi.MOMO, 1.3F);
            });
        } else {
            // 金の冠が、空いっぱいに
            for (int i = 0; i < 5; i++) {
                int k = i;
                c.after(Math.max(1, 30 + 7 * i - late), () -> {
                    Vec3 g = h.add(Vec3.directionFromRotation(0, who.yBodyRot + 180 - 70 + 35 * k).scale(48));
                    Matsuri.ageru(c, g, g.add(0, 31 + 6 * Hi.hash(k + 3), 0), Hi.Hana.KAMURO, 25, Hi.KIN, Hi.GIN, 1.1F);
                });
            }
            c.after(Math.max(1, 56 - late), () -> {
                tako.moeru = 60;
                sound("yasha.tama.moeru", 1.1F, 1);
                Vec3 at = at(0, 0, -1.6);
                for (int i = 0; i < 2; i++) c.emit("fire_tongue").ramp(dev.kiso.ninkai.client.fx.FxRamp.FIRE).glow(1).bloom(1).at(at).box(1.4F, 0.1F, 0.3F).upward(24).speed(0.06F, 0.16F).life(10, 20).size(0.4F, 0.9F).playSpeed().after(i * 4).burst(16);
                if (mine()) FxScreen.shake(0.3F, 10, at, 30);
            });
        }
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 10, () -> at(0, 1.5, 0), 0.8F).gaze(who.role().shiftTicks(to) - 14, 10, null, 0);
        if (to == 2) {
            l.cut(34).from(() -> at(-1.3, 1.4, 2.6)).to(() -> at(-1.0, 1.5, 2.1)).look(() -> at(0, 1.7, 0)).fov(-0.02F, -0.12F).roll(-3, 0).free();
            l.cut(64).from(() -> h.add(forward().scale(8)).add(-forward().z * -3.0, 0.7, forward().x * -3.0)).to(() -> h.add(forward().scale(10.5)).add(-forward().z * -3.4, 1.1, forward().x * -3.4)).look(() -> at(0, 5, -4)).lookTo(() -> at(0, 12, -14)).fov(0.26F, 0.36F).free();
        } else {
            l.cut(30).from(() -> at(1.2, 1.5, 2.2)).to(() -> at(1.0, 1.6, 1.8)).look(() -> at(0, 1.6, 0)).fov(-0.06F, -0.16F).roll(2, -2).free();
            l.cut(26).from(() -> at(-2.6, 0.2, -3.8)).to(() -> at(-2.2, 0.5, -4.4)).look(() -> at(0, 0.8, 0)).fov(0.06F, 0.14F).roll(-4, 0).free();
            l.cut(34).from(() -> at(1.6, -1.2, 6.4)).to(() -> at(1.2, -1.0, 8.4)).look(() -> at(0, 4, -6)).lookTo(() -> at(0, 9, -14)).fov(0.26F, 0.36F).free();
        }
        l.out(10).play();
    }

    // ------------------------------------------------------------ 芸

    @Override
    protected void move(int m, int late) {
        if (kari && scene == Scene.FIGHT && m != TamaoShibai.SAIGO) {
            kari = false;
            sora(usual(), 40);
        }
        if (m != TamaoWaza.SAKASA && m != TamaoWaza.NOBORI) Asobi.owaru();
        if (m == TamaoShibai.SAIGO) {
            // 祭りの音が止む。空には、開かない一発だけ
            kari(SHIZUKA, 40);
            matsuri.tomosu(0.45F, 60);
        } else if (scene == Scene.FIGHT) matsuri.tomosu(1, 30);
        if (m == TamaoShibai.OCHIRU && late < 3) tako.yabureru(fx(who.position(), UP), feet(), 16);
    }

    // ------------------------------------------------------------ 別れ

    private void farewell(FxContext c, int late) {
        Kyoku.stop(20);
        if (sky == null) sora(SHIZUKA, 10);
        c.after(Math.max(1, 46 - late), () -> {
            sora(SHIZUKA, 40);
            // 提灯が、ひとつずつ消えていく
            matsuri.tomosu(0, 190);
        });
        c.after(Math.max(1, 66 - late), () -> {
            if (mine()) Kyoku.once("yasha.tama.kyoku.wakare", 0.42F);
        });
        c.after(Math.max(1, Sora.SENKOU_OWARI + 10 - late), matsuri::tatamu);
        c.after(Math.max(1, Sora.SENKOU_OWARI + 22 - late), () -> {
            if (!mine()) return;
            Hokuto.kindle(who.star());
            c.after(14, () -> Sakuga.sound("yasha.hoshi", 1));
        });
        if (late < 4) c.after(50, this::wakare);
    }

    /** 線香花火の、火の玉のそば（右・上・前） */
    private Vec3 hi(double r, double u, double f) {
        Vec3 w = forward();
        return Tsutsuguchi.hone(who, "hand_l", 1).add(w.scale(0.10 + f)).add(-w.z * r, u - 0.34, w.x * r);
    }

    private void wakare() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!alive() || !mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 14, () -> at(0, 0.7, 0.5), 0.7F).gaze(Sora.SENKOU_OWARI - 38, 14, null, 0);
        // 凧から降りて、しゃがむ
        l.cut(40).from(() -> at(-2.4, 0.9, 2.9)).to(() -> at(-2.0, 0.8, 2.5)).look(() -> at(0, 0.9, 0)).fov(0.02F, -0.04F).free();
        // 手元の蕾。後ろに、しゃがんだ膝
        l.cut(34).from(() -> hi(-0.55, 0.16, 0.95)).to(() -> hi(-0.40, 0.12, 0.78)).look(() -> hi(0, 0.10, 0)).fov(-0.12F, -0.20F).free();
        // 火に照らされた顔
        l.cut(46).from(() -> at(0.5, 0.60, 1.75)).to(() -> at(0.4, 0.62, 1.55)).look(() -> at(0, 0.80, 0.1)).fov(-0.14F, -0.20F).roll(1.5F, 0).free();
        // 二人と、松葉
        l.cut(56).from(() -> at(-3.0, 0.7, 1.5)).to(() -> at(-3.4, 0.9, 1.6)).look(() -> at(0, 0.6, 1.4)).fov(-0.04F, 0.04F).free();
        // もう一度、火だけ。落ちるまで見ている
        l.cut(72).from(() -> hi(0.50, 0.20, 0.85)).to(() -> hi(0.36, 0.14, 0.72)).look(() -> hi(0, 0.10, 0)).fov(-0.14F, -0.24F).free();
        l.out(16).play();
    }
}
