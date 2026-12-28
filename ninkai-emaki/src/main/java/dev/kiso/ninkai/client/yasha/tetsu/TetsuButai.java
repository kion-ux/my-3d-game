package dev.kiso.ninkai.client.yasha.tetsu;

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
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.yasha.Butai;
import dev.kiso.ninkai.client.yasha.Hokuto;
import dev.kiso.ninkai.client.yasha.Kyoku;
import dev.kiso.ninkai.client.yasha.YashaClient;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.tetsu.Dougu;
import dev.kiso.ninkai.entity.yasha.tetsu.Hashi;
import dev.kiso.ninkai.entity.yasha.tetsu.TetsuShibai;
import dev.kiso.ninkai.entity.yasha.tetsu.TetsuWaza;
import dev.kiso.ninkai.jutsu.JutsuRank;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 鉄心の舞台。月の川に、誰もいないのに橋が組み上がる。
 * 一の段は低い大きな月、二の段は月が高く昇って川に灯籠が流れ、三の段は灯が絶えて、空いっぱいの月と、立てられた七つの道具だけになる。
 */
public final class TetsuButai extends Butai {
    /** 一の段: 月の出 */
    static final SkyTone TSUKIYO = SkyTone.of(0x050A1E, 0x0E1A3E, 0x34487C).cloud(0.22F, 0x0A1230, 0x5C74B0).stars(0.62F).streak(0x9FB6F0, 0.05F).glow(0xD8E4FF, 0.36F).land(0xA8BCEC, 0.58F, 0.96F).haze(0.18F);
    /** 二の段: 灯籠の川 */
    static final SkyTone KAWA = SkyTone.of(0x040718, 0x0A1232, 0x2A3464).cloud(0.12F, 0x080D26, 0x44548C).stars(0.92F).glow(0xE0EAFF, 0.22F).land(0xC4C4DC, 0.52F, 0.94F).haze(0.20F);
    /** 三の段: 黒と、月の白 */
    static final SkyTone KURO = SkyTone.of(0x010206, 0x04060F, 0x161D34).stars(0.30F).glow(0xF2F6FF, 0.50F).streak(0xE6EEFF, 0.06F).land(0xD4DEF6, 0.70F, 0.98F).haze(0.26F);
    /** 月の無い間 */
    static final SkyTone YAMI = SkyTone.of(0x010106, 0x02030A, 0x080C1C).stars(1).glow(0x9FB0E0, 0.06F).land(0x5C6C9C, 0.66F, 0.62F).haze(0.42F);
    /** 別れ: 月の沈む前の、薄い明るみ */
    static final SkyTone ARIAKE = SkyTone.of(0x141E44, 0x44507E, 0xC8A294).cloud(0.30F, 0x2A3460, 0xF0C4A8).stars(0.22F).streak(0xFFE2C4, 0.08F).glow(0xFFEBD0, 0.46F).land(0xE8D4CC, 0.46F, 0.96F).haze(0.30F);
    static final Sakuga.Iro IRO = new Sakuga.Iro(0xB8402C, 0xE8F0FF, 0x0A1230);

    final Kazari kazari = new Kazari(this);
    @Nullable private Sky sky;
    @Nullable private Glow face;
    @Nullable private FxNode node, chiri;
    @Nullable private Vec3 michi;
    private boolean yami, jimen = true;
    private float kasa, kasaO;

    TetsuButai(Yasha who) {
        super(who);
    }

    static void register() {
        Ohashi.init();
        TetsuFx.register();
        TetsuWazaFx.register();
        TetsuOugi.register();
    }

    @Nullable
    static TetsuButai of(FxContext c) {
        return YashaClient.stage(c.entity()) instanceof TetsuButai b ? b : null;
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

    Dougu.Te te() {
        return Dougu.te(who);
    }

    /** 橋を踏み切る。砂ではなく、板の埃が立ち、板が沈む */
    @Override
    protected void kick(FxContext c, Vec3 at, float k) {
        fumu(c, at, 0.55F * k);
        Akari.sound(c, at, "geta", 0.7F * k, 0.9F);
    }

    static void fumu(FxContext c, Vec3 at, float k) {
        Vec3 p = new Vec3(at.x, Ohashi.men(at), at.z);
        Ohashi.nami(p, k);
        Akari.hokori(c, p, 0.25F, 0.03F, 0.05F + 0.14F * k, 0.4F + 0.5F * k).burst(Math.round(4 + 7 * k));
    }

    // ------------------------------------------------------------ 場面

    @Override
    protected void scene(Scene s, int late) {
        if (node == null && s != Scene.LEAVE) {
            boolean arr = s == Scene.ARRIVAL || s == Scene.BURN;
            Dougu.Te t = te();
            Vec3 j = arr || t == Dougu.Te.KARA ? Hashi.jiku(who.getYRot()) : Hashi.jiku(t.muki() * 90F);
            Ohashi.kakeru(who.home(), j, s == Scene.ARRIVAL && late < 4 ? who.fullArrival() ? 96 : 24 : s == Scene.BURN ? 60 : 10);
            tsuki(0);
            iro(20);
            face = Stage.shine(() -> feet().add(Tsuki.hou().scale(1.4)).add(forward().scale(2.6)).add(0, 3.4, 0), 8.5F, 0xC4D6FF, 0.70F, 20, -1, 30).shade(0.06F);
            node = fx(who.home(), UP).draw(-1, (d, t0, a) -> {
                Tsuki.kasa(d, Mth.lerp(d.partial(), kasaO, kasa));
                kazari.draw(d);
                TetsuFx.te(this, d);
            });
        }
        FxContext c = fx(who.home(), UP);
        switch (s) {
            case BURN -> {
                if (late <= 6 && who.foe() instanceof net.minecraft.world.entity.player.Player by) burnLetter(by);
            }
            case ARRIVAL -> {
                if (late < 4) arrive(c);
            }
            case BOW, FIGHT -> {
                kyoku(s == Scene.BOW ? 50 : 20);
                mau();
            }
            case SHIFT -> shift(c, who.phase(), late);
            case FAREWELL -> farewell(c, late);
            case LEAVE -> {
                Kyoku.stop(30);
                c.after(Math.max(1, 34 - late), () -> {
                    Ohashi.tojiru(60);
                    sound("yasha.tetsu.kuzureru", 0.9F, 1);
                    kazari.owaru();
                });
            }
        }
    }

    @Override
    protected void phase(int n) {
        if (scene == null || scene == Scene.SHIFT || scene == Scene.BURN || scene == Scene.ARRIVAL) return;
        tsuki(60);
        iro(40);
    }

    /** 段の月。低く大きい・高い・空いっぱい */
    private void tsuki(int ticks) {
        float[] v = phase >= 3 ? new float[] {0.36F, -0.93F, 17.5F, 16.5F} : phase == 2 ? new float[] {0.62F, -0.78F, 40, 5.6F} : new float[] {0.74F, -0.67F, 18, 8.2F};
        if (ticks <= 0) Tsuki.oku(v[0], v[1], v[2], v[3]);
        else Tsuki.ugoku(v[0], v[1], v[2], v[3], ticks);
        Tsuki.iro(phase >= 3 ? 0xF4F8FF : 0xFFFDF2);
    }

    /** 段の、空と橋の色 */
    void iro(int in) {
        yami = false;
        sora(phase >= 3 ? KURO : phase == 2 ? KAWA : TSUKIYO, in);
        if (phase >= 3) {
            Ohashi.iro(0xD0DCF4, 0x04060F, 0x2A3658);
            Ohashi.tomosu(0, 0);
        } else if (phase == 2) {
            Ohashi.iro(0x94A6D4, 0x080F28, 0x303C6C);
            Ohashi.tomosu(0.9F, 1);
        } else {
            Ohashi.iro(0xA6B8E2, 0x0A1430, 0x3A4C80);
            Ohashi.tomosu(0.62F, 0);
        }
    }

    void sora(SkyTone t, int in) {
        if (sky != null) sky.end();
        Vec3 h = who.home();
        sky = Stage.sky(h.add(0, 8, 0), 150, t, in, -1, 60).glowAt(() -> h.add(Tsuki.muki(1).scale(90)));
    }

    /** 月が消えて、戻る */
    void yami(boolean on, int in) {
        if (on == yami) return;
        if (on) {
            sora(YAMI, in);
            Ohashi.iro(0x3C4A74, 0x02040C, 0x0E1630);
            Ohashi.tomosu(0.30F, 0.75F);
            Tsuki.yami(1);
            yami = true;
        } else {
            Tsuki.yami(0);
            Tsuki.ware(0);
            iro(in);
        }
    }

    @Override
    protected void close() {
        Kyoku.breath(() -> 1);
        if (face != null) face.end();
        if (sky != null) sky.end();
        if (node != null) node.kill();
        if (chiri != null) chiri.kill();
        kazari.owaru();
        Ohashi.tojiru(50);
        TetsuFx.owaru();
    }

    @Override
    protected void tick() {
        Tsuki.tick();
        Ohashi.tsuki(Tsuki.muki(1), 1 - Tsuki.kurasa(1));
        kasaO = kasa;
        boolean on = Ohashi.standing() && scene != Scene.LEAVE;
        kasa += Mth.clamp((on ? 1 : 0) - kasa, -0.03F, 0.03F);
        kazari.tick(te().nashi());
        TetsuFx.tick(this);
        // 自分の足でも、板は沈む
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !mine() || !Ohashi.standing()) return;
        boolean g = p.onGround();
        if (g && !jimen && Math.abs(Ohashi.s(p.position())) < Hashi.HABA) Ohashi.nami(p.position(), 0.35F);
        jimen = g;
    }

    // ------------------------------------------------------------ 音と、舞う物

    void kyoku(int in) {
        if (!mine()) return;
        Kyoku.breath(() -> move == TetsuShibai.TATSU ? 0 : move == TetsuShibai.ORERU ? 0.45 : move == TetsuWaza.TSUKI && yami ? 0.55 : 1);
        Kyoku.play("yasha.tetsu.kyoku." + (phase >= 3 ? "san" : phase == 2 ? "ni" : "ichi"), 0.50F, in, 40, () -> alive() && mine() && scene != Scene.FAREWELL && scene != Scene.LEAVE);
    }

    /** 一の段は芒の綿毛、二の段は灯籠の火の粉、三の段は月の光の粒が、下から昇る */
    private void mau() {
        if (chiri != null && chiri.alive()) return;
        FxContext c = fx(who.home(), UP);
        chiri = c.every(3, n -> {
            if (!alive() || !mine() || scene == Scene.LEAVE || scene == Scene.FAREWELL || move == TetsuShibai.TATSU) return;
            var r = who.getRandom();
            Vec3 at = who.home().add(r.nextGaussian() * 9, 0, r.nextGaussian() * 9);
            if (phase >= 3) c.emit(FxStyle.spark().ramp(Akari.TSUKI)).glow(1).bloom(0.7F).at(at.add(0, 0.2, 0)).upward(20).speed(0.010F, 0.035F).turbulence(0.004F, 0.4F).gravity(-0.0003F).life(90, 150).size(0.010F, 0.028F).alpha(Curve.BELL).burst(3);
            else {
                c.emit(FxStyle.glow().ramp(Akari.SHIRO)).glow(0.45F).bloom(0.1F).lit(0.3F).at(at.add(0, 0.8 + 3.4 * r.nextDouble(), 0)).dir(new Vec3(-0.7, 0.06, 0.7), 24).speed(0.02F, 0.05F).turbulence(0.006F, 0.45F).life(110, 170).size(0.020F, 0.045F).alpha(0.8F, Curve.BELL).burst(phase == 2 ? 1 : 2);
                if (phase == 2) c.emit(FxStyle.spark().ramp(dev.kiso.ninkai.client.fx.FxRamp.SPARK)).glow(1).bloom(0.6F).at(at.add(0, 0.2 + r.nextDouble(), 0)).upward(30).speed(0.012F, 0.035F).turbulence(0.006F, 0.5F).gravity(-0.0004F).life(70, 120).size(0.010F, 0.024F).alpha(Curve.BELL).burst(1);
            }
        });
    }

    // ------------------------------------------------------------ 登場

    private void arrive(FxContext c) {
        boolean full = who.fullArrival();
        int kumu = full ? 96 : 24, tatsu = full ? 158 : 26;
        c.after(1, () -> sound("yasha.tetsu.kumu", 1.1F, full ? 1 : 1.3F));
        // 名札が、風もないのに鳴る
        if (full) c.after(kumu + 14, () -> sound("yasha.tetsu.fuda", 0.9F, 1));
        c.after(tatsu + 22, () -> {
            sound("yasha.tetsu.tatsu", 1.1F, 1);
            Ohashi.nami(who.position(), 1.3F);
        });
        c.after(tatsu + 30, () -> {
            if (mine()) Daiji.show(who.role().title().getString(), I18n.get("yasha.ninkai." + who.role().id + ".yomi"), IRO, null);
        });
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(1, 12, () -> at(0, 1.7, 0), 0.85F).gaze(who.role().arrivalTicks(full) - 8, 10, null, 0);
        if (full) {
            // 川の上。月の前で、木が一本ずつ寄ってくる
            l.cut(50).from(() -> Ohashi.at(-25, 2.2, 21)).to(() -> Ohashi.at(-22, 2.9, 19)).look(() -> Ohashi.at(2, 3.4, -3)).fov(-0.06F, -0.14F).ease(CutList::linear).free();
            // 橋板の上を、組み上がるそばから進む
            l.cut(48).from(() -> Ohashi.at(-4.2, 0.75, 17)).to(() -> Ohashi.at(-3.0, 0.95, 8.6)).look(() -> Ohashi.at(0.6, 2.2, -4)).fov(0.10F, 0.02F).roll(-3, 0).ease(CutList::linear).free();
            // 背の笈。七つの道具と、七枚の名札
            l.cut(34).from(() -> at(-1.9, 1.5, -2.9)).to(() -> at(1.2, 1.9, -2.7)).look(() -> at(0, 1.8, -0.4)).fov(-0.10F, -0.14F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 7, 0x0A1230).free();
            // 伏せた顔
            l.cut(tatsu - 132).from(() -> at(0.9, 0.95, 2.6)).to(() -> at(0.6, 1.0, 2.1)).look(() -> at(0, 1.35, 0.2)).fov(-0.14F, -0.20F).ease(CutList::linear).free();
            // 立つ。月を背に、欄干よりも高く
            l.cut(who.role().arrivalTicks(true) - tatsu - 12).from(() -> at(-1.6, 0.30, 3.3)).to(() -> at(-1.3, 0.28, 4.1)).look(() -> at(0.1, 1.5, 0)).lookTo(() -> at(0.5, 2.75, 0)).fov(0.06F, 0.12F).roll(3, 0).free();
        } else l.cut(62).from(() -> at(-1.6, 0.32, 3.4)).to(() -> at(-1.3, 0.28, 4.2)).look(() -> at(0.1, 1.5, 0)).lookTo(() -> at(0.5, 2.75, 0)).fov(0.06F, 0.12F).free();
        l.out(12).play();
    }

    // ------------------------------------------------------------ 段の変わり目

    private void shift(FxContext c, int to, int late) {
        Vec3 h = who.home();
        mau();
        c.after(Math.max(1, (to == 2 ? 46 : 58) - late), () -> kyoku(24));
        c.after(Math.max(1, (to == 2 ? 30 : 40) - late), () -> {
            tsuki(to == 2 ? 70 : 60);
            iro(to == 2 ? 40 : 26);
            if (to == 2) sound("yasha.tetsu.tomoru", 0.9F, 1);
        });
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 10, () -> at(0, 1.6, 0), 0.8F).gaze(who.role().shiftTicks(to) - 14, 10, null, 0);
        if (to == 2) {
            // 三つを橋に立てる手
            l.cut(44).from(() -> at(1.7, 0.75, 4.6)).to(() -> at(1.2, 0.7, 4.1)).look(() -> at(-0.1, 1.45, 0.4)).fov(0.0F, -0.08F).roll(3, 0).free();
            // 川上から、灯籠が来る
            l.cut(34).from(() -> Ohashi.at(-17, 3.6, 9)).to(() -> Ohashi.at(-20, 5.2, 11)).look(() -> Ohashi.at(0, 0.6, -1)).fov(0.10F, 0.18F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 7, 0x0A1230).free();
            // 弓
            l.cut(24).from(() -> at(-0.9, 1.0, 4.0)).to(() -> at(-0.6, 1.1, 3.4)).look(() -> at(0.1, 1.85, 0)).fov(-0.02F, -0.08F).roll(-3, 0).free();
        } else {
            // 肩の縄を解く
            l.cut(38).from(() -> at(1.5, 2.1, 2.2)).to(() -> at(1.2, 2.2, 1.9)).look(() -> at(0, 1.9, 0)).fov(-0.08F, -0.14F).roll(2, 0).free();
            // 笈が下りる。板が波打つ
            l.cut(28).from(() -> at(-3.4, 0.5, -3.6)).to(() -> at(-3.7, 0.7, -4.2)).look(() -> at(0, 1.0, -1.0)).fov(0.04F, 0.12F).roll(-3, 0).free();
            // 何も持たない大男と、空いっぱいの月
            l.cut(who.role().shiftTicks(3) - 76).from(() -> at(-1.7, 0.45, 4.0)).to(() -> at(-1.9, 0.30, 5.6)).look(() -> at(0.2, 1.9, 0)).lookTo(() -> at(0.6, 3.2, 0)).fov(0.10F, 0.20F).free();
        }
        l.out(10).play();
    }

    // ------------------------------------------------------------ 芸

    @Override
    protected void move(int m, int late) {
        if (yami && m != TetsuWaza.TSUKI) yami(false, 30);
        if (scene == Scene.FIGHT && m != TetsuWaza.SHICHININ) kazari.hito(0);
        if (m == TetsuWaza.TSUKI) TetsuWazaFx.otosu(this, fx(who.position(), UP), late);
        if (m == TetsuShibai.TATSU) {
            Ohashi.tomosu(0, 0);
            FxContext c = fx(who.position(), UP);
            c.after(3, () -> sound("yasha.tetsu.kane", 0.5F, 0.6F));
        }
    }

    void michi(Vec3 dir) {
        michi = dir;
    }

    // ------------------------------------------------------------ 別れ

    private void farewell(FxContext c, int late) {
        Kyoku.stop(20);
        if (michi == null) {
            Vec3 j = Ohashi.jiku();
            michi = who.foe() != null && Hashi.saki(who.foe().position(), who.position(), j) > 0 ? j : j.scale(-1);
        }
        Vec3 w = michi;
        c.after(Math.max(1, 30 - late), () -> {
            // 月は、渡ってゆく先に
            float d = w.dot(Ohashi.jiku()) > 0 ? 1 : -1;
            Tsuki.ugoku(0.30F, 0.95F * d, 9.5F, 11F, d > 0 ? 40 : 70);
            Tsuki.iro(0xFFF4DE);
            sora(ARIAKE, 80);
            Ohashi.iro(0xE6D0CC, 0x2C365C, 0xB4928C);
            Ohashi.tomosu(0, 0);
        });
        c.after(Math.max(1, 46 - late), () -> {
            if (mine()) Kyoku.once("yasha.tetsu.kyoku.wakare", 0.46F);
        });
        // 笈は、座った膝の横に
        c.after(Math.max(1, 85 - late), () -> kazari.orosu(who.position().add(gawa(w).scale(1.35)).add(w.scale(0.15)), who.yBodyRot + 180));
        // 七人が先に、鉄心がその後を
        c.after(Math.max(1, 84 - late), () -> kazari.wataru(w));
        int end = who.role().farewellTicks();
        c.after(Math.max(1, end - 40 - late), () -> {
            if (!mine()) return;
            Hokuto.kindle(who.star());
            c.after(14, () -> Sakuga.sound("yasha.hoshi", 1));
        });
        if (late < 4) c.after(24, () -> wakare(w));
    }

    /** 渡った者のいる側（橋の幅の向き）。笈はそちらへ、目は反対から */
    private Vec3 gawa(Vec3 w) {
        Vec3 y = new Vec3(-w.z, 0, w.x);
        return who.foe() != null && who.foe().position().subtract(who.home()).dot(y) < 0 ? y.scale(-1) : y;
    }

    private void wakare(Vec3 w) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!alive() || !mine() || p == null) return;
        Vec3 h = who.home(), r = gawa(w);
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 14, () -> at(0, 1.7, 0), 0.7F).gaze(who.role().farewellTicks() - 60, 14, null, 0);
        // 笑ったところを、誰も見たことがない
        l.cut(62).from(() -> at(0.9, 1.7, 2.7)).to(() -> at(0.7, 1.75, 2.3)).look(() -> at(0, 1.95, 0)).fov(-0.10F, -0.16F).free();
        // 橋の向こうから、七人
        l.cut(86).from(() -> h.add(w.scale(7.0)).add(r.scale(-3.6)).add(0, 1.1, 0)).to(() -> h.add(w.scale(9.5)).add(r.scale(-3.0)).add(0, 1.3, 0)).look(() -> h.add(w.scale(-3)).add(0, 1.4, 0)).fov(0.02F, 0.08F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 8, 0x44507E).free();
        // 後を追って歩き出す背と、有明の月
        l.cut(who.role().farewellTicks() - 24 - 62 - 86 - 20).from(() -> at(-1.3, 0.8, -5.0)).to(() -> h.add(w.scale(-3.5)).add(r.scale(-1.3)).add(0, 1.5, 0)).look(() -> at(0, 1.9, 4)).fov(0.04F, 0.14F).ease(CutList::linear).free();
        l.out(16).play();
    }

    /** 画面の揺れ。自分の場だけ */
    void yure(float k, int ticks, Vec3 at) {
        if (mine()) FxScreen.shake(k, ticks, at, 30);
    }

    static float sm(float u) {
        return CoreCurve.smooth(CoreCurve.clamp(u));
    }
}
