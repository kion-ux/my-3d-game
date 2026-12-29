package dev.kiso.ninkai.client.yasha.nana;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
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
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import dev.kiso.ninkai.entity.yasha.nana.NanaShibai;
import dev.kiso.ninkai.entity.yasha.nana.NanaWaza;
import dev.kiso.ninkai.jutsu.JutsuRank;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 名無の舞台。山も岸も無い、星空の水鏡。
 * 一の段は静かな星月夜、二の段は紫の底、三の段は空ごと回る北辰の夜。別れに、水平線だけが明ける。
 */
public final class NanaButai extends Butai {
    static final SkyTone HOSHIZUKIYO = SkyTone.of(0x020414, 0x08123A, 0x20356E).glow(0xC8D8FF, 0.10F).land(0x8FA6E4, 0.62F, 0.92F).haze(0.10F);
    static final SkyTone MURASAKI = SkyTone.of(0x05020F, 0x140B38, 0x402A72).glow(0xD8C8FF, 0.12F).land(0xA898E0, 0.62F, 0.92F).haze(0.10F);
    static final SkyTone HOKUSHIN = SkyTone.of(0x010410, 0x061A40, 0x2E629C).glow(0xE0F0FF, 0.24F).land(0xA0C4F0, 0.62F, 0.96F).haze(0.10F);
    /** 星の消えた間 */
    static final SkyTone YAMI = SkyTone.of(0x000002, 0x010207, 0x03050E).glow(0x8090C0, 0.02F).land(0x46527C, 0.75F, 0.52F).haze(0.30F);
    /** 別れ: 水平線だけが明ける */
    static final SkyTone AKATSUKI = SkyTone.of(0x101C48, 0x4A5492, 0xF0B498).glow(0xFFE0C8, 0.22F).land(0xE6CCD0, 0.44F, 0.96F).haze(0.10F);
    static final Sakuga.Iro IRO = new Sakuga.Iro(0x4C6CC8, 0xEAF0FF, 0x060B22);

    @Nullable private Sky sky;
    @Nullable private Glow kao;
    @Nullable private FxNode chiri;
    private boolean yami, jimen = true;
    /** 映った姿が先に動いている間の、写し身 */
    @Nullable private Hitokage saki;
    private int sakiMade;

    NanaButai(Yasha who) {
        super(who);
    }

    static void register() {
        Suikyou.init();
        NanaFx.register();
        NanaWazaFx.register();
        NanaOugi.register();
    }

    @Nullable
    static NanaButai of(FxContext c) {
        return YashaClient.stage(c.entity()) instanceof NanaButai b ? b : null;
    }

    @Override
    protected Sakuga.Iro iro() {
        return IRO;
    }

    Scene ima() {
        return scene;
    }

    int dan() {
        return Math.max(1, phase);
    }

    Nana.Sugata sugata() {
        return Nana.sugata(who);
    }

    /** 体が見えているか。登場の間は、水に映った姿だけが歩いてくる */
    static boolean karada(Yasha y) {
        if (Utsushie.egaku()) return true;
        return y.scene() != Scene.ARRIVAL || y.sceneAge() >= (y.fullArrival() ? 156 : 36);
    }

    /** 踏み切りと着地。土ではなく、輪と雫 */
    @Override
    protected void kick(FxContext c, Vec3 at, float k) {
        Mizu.shibuki(c, at, 0.55F * k);
        Mizu.sound(c, at, "ashi_ko", 0.6F * k, 1);
    }

    // ------------------------------------------------------------ 場面

    @Override
    protected void scene(Scene s, int late) {
        if (s != Scene.LEAVE && Suikyou.home == null) {
            Vec3 foe = who.foe() == null ? null : who.home().subtract(who.foe().position()).multiply(1, 0, 1);
            Hoshizora.kita(foe != null && foe.lengthSqr() > 1 ? foe : forward().scale(-1));
            Suikyou.michiru(who.home(), s == Scene.BURN ? 70 : s == Scene.ARRIVAL && late < 4 ? who.fullArrival() ? 40 : 22 : 14);
            iro(s == Scene.BURN || s == Scene.ARRIVAL ? 40 : 12, true);
            kao = Stage.shine(() -> feet().add(Hoshizora.SHIN.scale(1.5)).add(forward().scale(2.4)).add(0, 1.6, 0), 7.5F, 0xBCD0FF, 0.62F, 20, -1, 30).shade(0.06F);
        }
        Suikyou.narai(s == Scene.FIGHT || s == Scene.BOW ? 1 : 0);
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
                c.after(Math.max(1, 60 - late), () -> Suikyou.hiku(60));
            }
        }
    }

    @Override
    protected void phase(int n) {
        if (scene == null || scene == Scene.SHIFT || scene == Scene.BURN || scene == Scene.ARRIVAL) return;
        iro(40, false);
    }

    /** 段の、空と水の色 */
    void iro(int in, boolean ima) {
        yami = false;
        Suikyou.yami(0);
        Suikyou.nagi(1);
        Hoshizora.nokoriTo = 1;
        Hoshizora.kesu = 0;
        if (phase >= 3) {
            sora(HOKUSHIN, in);
            Suikyou.iro(0x010410, 0x061A40, 0x2E629C, 0x020A1E, 0xCFE6FF, 0.62F, ima);
            Hoshizora.oTo = 0.30F;
            Hoshizora.hayasaTo = 0.0016F;
            Hoshizora.shinTo = 1.25F;
        } else if (phase == 2) {
            sora(MURASAKI, in);
            Suikyou.iro(0x05020F, 0x140B38, 0x402A72, 0x070418, 0xD8CCFF, 0.55F, ima);
            Hoshizora.oTo = 0;
            Hoshizora.hayasaTo = 0.0005F;
            Hoshizora.shinTo = 0.75F;
        } else {
            sora(HOSHIZUKIYO, in);
            Suikyou.iro(0x020414, 0x08123A, 0x20356E, 0x030818, 0xC4D6FF, 0.50F, ima);
            Hoshizora.oTo = 0;
            Hoshizora.hayasaTo = 0.00022F;
            Hoshizora.shinTo = 0.55F;
        }
    }

    void sora(SkyTone t, int in) {
        if (sky != null) sky.end();
        Vec3 h = who.home();
        sky = Stage.sky(h.add(0, 8, 0), 150, t, in, -1, 60).glowAt(() -> h.add(Hoshizora.SHIN.scale(90)));
    }

    /** 星が消えて、戻る。闇の中では、水の輪だけが光る */
    void yami(boolean on, int in) {
        if (on == yami) return;
        if (!on) {
            iro(in, false);
            return;
        }
        sora(YAMI, in);
        Suikyou.iro(0x000002, 0x010207, 0x03050E, 0x000004, 0xCADAFF, 1.35F, false);
        Suikyou.yami(1);
        Suikyou.nagi(0.25F);
        Hoshizora.nokoriTo = 0;
        Hoshizora.kesu = 7;
        Hoshizora.shinTo = 0;
        yami = true;
    }

    boolean yami() {
        return yami;
    }

    @Override
    protected void close() {
        Kyoku.breath(() -> 1);
        if (kao != null) kao.end();
        if (sky != null) sky.end();
        if (chiri != null) chiri.kill();
        Suikyou.hiku(40);
    }

    @Override
    protected void tick() {
        if (scene != Scene.LEAVE) Suikyou.sugata = sugata();
        // 白い面が起き上がる時に、北斗が一つずつ灯る
        Suikyou.okiru = scene != Scene.BURN && scene != Scene.LEAVE && (scene != Scene.ARRIVAL || who.sceneAge() > (who.fullArrival() ? 214 : 50));
        if (saki != null && --sakiMade <= 0) sakiOwari();
        // 天回り: 空の角が、輻の角とそろって回る
        if (move == NanaWaza.AMAMAWARI && who.moveAge() >= NanaWaza.AMA_HAJIME - 8 && who.moveAge() < NanaWaza.AMA_OWARI + 6) Hoshizora.kimeru(amaMoto + (float) NanaWaza.mawari(who.moveAge()));
        else {
            Hoshizora.kimeru(Float.NaN);
            amaMoto = Hoshizora.kaku;
        }
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !mine() || !Suikyou.aru()) return;
        boolean g = p.onGround();
        if (g && !jimen) Mizu.sound(fx(p.position(), UP), p.position(), "ashi_ko", 0.4F, 0.9F);
        jimen = g;
    }

    private float amaMoto;

    // ------------------------------------------------------------ 先に動く影

    /** 水に映った姿が、体より hayai tick 早く、同じ動きを終える。人は水を見れば、次の太刀が分かる */
    void sakidatsu(String clip, int atari, int hayai) {
        if (yami || !Suikyou.aru()) return;
        if (saki == null) {
            saki = Hitokage.tateru(Hitokage.NANASHI, who.position(), who.yBodyRot, false, true).tatsu("nana_kamae").ima(1);
            Hitokage h = saki;
            h.ugoki(a -> h.oku(who.position(), who.yBodyRot));
            Suikyou.kakusu(who, true);
        }
        saki.odoru(clip, atari / (float) Math.max(2, atari - hayai));
        sakiMade = atari + 7;
    }

    private void sakiOwari() {
        if (saki != null) saki.owari(0).ima(0);
        saki = null;
        Suikyou.kakusu(who, false);
    }

    // ------------------------------------------------------------ 音と、舞う物

    void kyoku(int in) {
        if (!mine()) return;
        Kyoku.breath(() -> move == NanaShibai.KAGAMINI ? 0 : move == NanaShibai.SHIRANU ? 0.40 : yami ? 0.30 : 1);
        Kyoku.play("yasha.nana.kyoku." + (phase >= 3 ? "san" : phase == 2 ? "ni" : "ichi"), 0.50F, in, 40, () -> alive() && mine() && scene != Scene.FAREWELL && scene != Scene.LEAVE);
    }

    /** 水から、星の粒がゆっくり昇ってゆく */
    private void mau() {
        if (chiri != null && chiri.alive()) return;
        FxContext c = fx(who.home(), UP);
        chiri = c.every(4, n -> {
            if (!alive() || !mine() || yami || scene == Scene.LEAVE || scene == Scene.FAREWELL) return;
            var r = who.getRandom();
            Vec3 at = Mizu.men(who.home().add(r.nextGaussian() * 9, 0, r.nextGaussian() * 9));
            c.emit(FxStyle.spark().ramp(Mizu.HOSHI)).glow(1).bloom(0.6F).at(at).upward(16).speed(0.006F, 0.026F).turbulence(0.003F, 0.4F).gravity(-0.0002F).life(90, 160).size(0.010F, 0.026F).alpha(0.85F, Curve.BELL).burst(phase >= 3 ? 3 : 1);
        });
    }

    // ------------------------------------------------------------ 登場

    /** 誰もいない水に、逆さの旅人だけが歩いてくる */
    private void arrive(FxContext c) {
        boolean full = who.fullArrival();
        int tatsu = full ? 156 : 36;
        c.after(1, () -> sound("yasha.nana.tokeru", 0.8F, full ? 0.8F : 1));
        c.after(tatsu, this::arawareru);
        c.after(tatsu + (full ? 74 : 24), () -> {
            if (mine()) Daiji.show(who.role().title().getString(), I18n.get("yasha.ninkai." + who.role().id + ".yomi"), IRO, null);
        });
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(1, 12, () -> at(0, 0.2, 0), 0.85F).gaze(who.role().arrivalTicks(full) - 8, 10, null, 0);
        Vec3 h = who.home();
        if (full) {
            Vec3 f = forward(), r = Mizu.migi(f);
            // 水が満ちて、空が映る。人はいない
            l.cut(44).from(() -> h.add(f.scale(9)).add(r.scale(1.6)).add(0, 0.55, 0)).to(() -> h.add(f.scale(7.4)).add(r.scale(1.2)).add(0, 0.75, 0)).look(() -> h.add(f.scale(-14)).add(0, 3.6, 0)).lookTo(() -> h.add(f.scale(-10)).add(0, 0.4, 0)).fov(0.10F, 0.04F).ease(CutList::linear).free();
            // 覗きこむ水の中に、歩いてくる足
            l.cut(56).from(() -> at(1.9, 1.9, 4.4)).to(() -> at(1.3, 1.6, 3.5)).look(() -> at(0, -1.05, 0)).fov(-0.02F, -0.08F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 8, 0x060B22).free();
            // 水すれすれ。上には誰もいない
            l.cut(tatsu - 100).from(() -> at(-2.9, 0.34, 4.6)).to(() -> at(-2.3, 0.30, 4.0)).look(() -> at(0, -0.10, 0)).fov(0.02F, -0.02F).roll(-3, 0).ease(CutList::linear).free();
            // 影の上に、体が在る
            l.cut(52).from(() -> at(-1.7, 0.45, 3.5)).to(() -> at(-1.35, 0.8, 3.2)).look(() -> at(0, 0.5, 0)).lookTo(() -> at(0, 1.15, 0)).fov(0.02F, -0.04F).free();
            // 白い面と、頭の上の北斗
            l.cut(who.role().arrivalTicks(true) - tatsu - 52 - 12).from(() -> at(0.7, 1.15, 2.6)).to(() -> at(0.55, 0.65, 3.5)).look(() -> at(0, 1.65, 0)).lookTo(() -> at(0.1, 2.7, 0)).fov(-0.10F, 0.10F).roll(3, 0).free();
        } else l.cut(70).from(() -> at(-1.7, 0.45, 3.6)).to(() -> at(-1.3, 0.6, 3.9)).look(() -> at(0, 0.2, 0)).lookTo(() -> at(0, 1.7, 0)).fov(0.04F, 0.08F).free();
        l.out(12).play();
    }

    /** 映った姿の上に、水が立って、体になる */
    private void arawareru() {
        Vec3 at = who.position();
        FxContext c = fx(at, UP);
        sound("yasha.nana.men", 0.9F, 0.8F);
        Suikyou.wa(at, 1.5F);
        c.draw(26, (d, t, a) -> {
            float k = Mizu.out(a / 9), gone = Mizu.u((a - 7) / 18);
            for (int i = 0; i < 2; i++) d.at(Mizu.men(at)).rotY(a * (i == 0 ? 5 : -4)).cylinder(Mizu.maku(Mizu.HOSHI, 0.24F + 0.74F * gone, 0.85F * (1 - gone)).uvA(3, 1.6F), 0.62F - 0.10F * i + 0.25F * gone, 0.42F - 0.08F * i + 0.40F * gone, 2.15F * k * (1 - 0.5F * gone));
        });
        Mizu.shizuku(c, at.add(0, 1.1, 0), 0.5F, UP, 80, 0.02F, 0.10F).burst(34);
        Mizu.tsubu(c, Mizu.HOSHI, at.add(0, 1.0, 0), 0.5F, 0.02F, 0.09F).burst(26);
    }

    // ------------------------------------------------------------ 段の変わり目

    private void shift(FxContext c, int to, int late) {
        mau();
        int kawaru = to == 2 ? 44 : 50;
        c.after(Math.max(1, kawaru - late), () -> {
            iro(30, false);
            kyoku(24);
            Suikyou.wa(who.position(), 2.2F, 0.55F, 60);
            Suikyou.wa(who.position(), 1.6F, 0.42F, 60);
        });
        if (late < 6) {
            // 一度、星がみな息を止める
            c.after(to == 2 ? 24 : 18, () -> {
                Hoshizora.nokoriTo = 0.12F;
                Suikyou.nagi(0.1F);
            });
            if (to == 3) c.after(52, () -> sound("yasha.nana.hiraku", 1, 1));
        }
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, to == 2 ? JutsuRank.A : JutsuRank.S);
        l.gaze(2, 10, () -> at(0, 1.6, 0), 0.8F).gaze(who.role().shiftTicks(to) - 14, 10, null, 0);
        Vec3 h = who.home();
        if (to == 2) {
            // 空へ伸びる手
            l.cut(38).from(() -> at(1.5, 0.45, 2.5)).to(() -> at(1.2, 0.35, 2.2)).look(() -> at(0, 1.7, 0)).lookTo(() -> at(0.1, 2.4, 0)).fov(0.04F, 0.0F).roll(3, 0).free();
            // 紫の底
            l.cut(who.role().shiftTicks(2) - 48).from(() -> at(-3.4, 0.5, 6.4)).to(() -> at(-3.9, 0.9, 7.8)).look(() -> at(0, 1.8, 0)).lookTo(() -> at(0.4, 3.4, 0)).fov(0.08F, 0.18F).wipe(Sakuga.Wipe.SUMI, 7, 0x120A34).free();
        } else {
            // 水に屈んだ面に、罅が入る（44）
            l.cut(56).from(() -> at(0.85, 0.80, 2.3)).to(() -> at(0.42, 0.52, 1.75)).look(() -> at(0.05, 1.30, 0.05)).lookTo(() -> at(0.05, 0.92, 0.25)).fov(-0.10F, -0.20F).free();
            // 水が割れて、夜の衣が立つ
            l.cut(40).from(() -> at(-5.0, 0.4, 13.0)).to(() -> at(-4.4, 0.6, 16.0)).look(() -> at(0, 2.0, -1)).lookTo(() -> at(0, 6.6, -2)).fov(0.02F, 0.16F).ease(CutList::linear).wipe(Sakuga.Wipe.KIRI, 5, 0xEAF0FF).free();
            // 柄杓の上から、回る空
            l.cut(who.role().shiftTicks(3) - 106).from(() -> at(3.6, 0.35, 5.2)).to(() -> at(3.2, 0.30, 6.6)).look(() -> at(0, 5.0, -1)).lookTo(() -> at(0, 8.4, -2)).fov(0.18F, 0.26F).roll(-3, 0).free();
        }
        l.out(10).play();
    }

    // ------------------------------------------------------------ 芸

    @Override
    protected void move(int m, int late) {
        if (yami && m != NanaWaza.HOSHIKESHI) yami(false, 24);
        if (saki != null && m != 0) sakiOwari();
        if (m == NanaWaza.HOSHIKESHI) NanaWazaFx.kesu(this, fx(who.position(), UP), late);
        if (m == NanaWaza.AMAMAWARI) Hoshizora.oTo = 0.85F;
        else if (m == 0 && !yami) Hoshizora.oTo = phase >= 3 ? 0.30F : 0;
        if (m == NanaShibai.KAGAMINI) kagami(late);
        else Suikyou.narai(scene == Scene.FIGHT ? 1 : 0);
    }

    /** 鏡になる。風も曲も、水の星も消えて、向かい合う二人だけが残る */
    private void kagami(int late) {
        FxContext c = fx(who.position(), UP);
        c.after(Math.max(1, 30 - late), () -> {
            Suikyou.narai(0);
            Suikyou.nagi(0);
            Hoshizora.oTo = 0;
            Hoshizora.hayasaTo = 0;
        });
    }

    // ------------------------------------------------------------ 別れ

    /** 面を外し、水に落とす。その下の顔は、挑んだ者の顔 */
    private void farewell(FxContext c, int late) {
        Kyoku.stop(20);
        Suikyou.narai(0);
        Suikyou.nagi(0.4F);
        c.after(Math.max(1, 40 - late), () -> {
            sora(AKATSUKI, 110);
            Suikyou.iro(0x101C48, 0x4A5492, 0xF0B498, 0x141C44, 0xFFEFE2, 0.50F, false);
            Hoshizora.akarusaTo = 0.62F;
            Hoshizora.oTo = 0;
            Hoshizora.hayasaTo = 0.0004F;
            Hoshizora.shinTo = 0.9F;
        });
        c.after(Math.max(1, 64 - late), () -> {
            if (mine()) Kyoku.once("yasha.nana.kyoku.wakare", 0.46F);
        });
        // 水の中に、六人が立つ
        for (int i = 0; i < 6; i++) {
            int k = i;
            c.after(Math.max(1, 150 + 13 * i - late), () -> rokunin(k, 372 + 6 * k - 150 - 13 * k));
        }
        int end = who.role().farewellTicks();
        c.after(Math.max(1, 372 - late), () -> noboru(c));
        c.after(Math.max(1, end - 62 - late), () -> {
            if (mine()) Hokuto.kindle(who.star());
        });
        c.after(Math.max(1, end - 48 - late), () -> {
            if (mine()) Sakuga.sound("yasha.hoshi", 1);
        });
        c.after(Math.max(1, end - 30 - late), () -> Suikyou.hiku(90));
        if (late < 4) c.after(8, this::wakare);
    }

    /** 名無の後ろに弧を描いて並ぶ、六人の場所 */
    private Vec3 narabi(int i) {
        double a = (i - 2.5) * 0.42;
        Vec3 b = forward().scale(-1), r = Mizu.migi(forward());
        return who.home().add(b.scale(4.2 * Math.cos(a))).add(r.scale(6.0 * Math.sin(a)));
    }

    private void rokunin(int i, int nagasa) {
        Vec3 p = narabi(i);
        String[] tatsu = {"shino_tatsu", "dai_tatsu", "kuri_tatsu", "ken_tatsu", "tamao_tatsu", "tetsu_tatsu"}, rei = {"shino_rei", "dai_rei", "kuri_rei", "ken_rei", "tamao_rei", "tetsu_rei"};
        Hitokage h = Hitokage.tateru(i, p, Hitokage.muki(p, who.home().add(forward().scale(6))), false, true).tatsu(tatsu[i]).iro(0xFFFFFF, 0.55F).koi(1, 0.05F).owari(nagasa);
        FxContext c = fx(p, UP);
        c.after(112 - 13 * i, () -> h.odoru(rei[i], 1));
        Suikyou.wa(p, 0.8F);
        c.draw(nagasa, (d, t, a) -> {
            float k = Mizu.u(a / 12) * Mizu.u((nagasa - a) / 12);
            Mizu.wa(d, Mizu.men(p), 0.62F, 0.05F, Mizu.obi(Mizu.narai(i), 0.75F * k));
            d.at(Mizu.men(p)).floor(Mizu.ten(Mizu.narai(i), 0.30F * k), 0.9F, 0.9F);
        });
    }

    /** 七つの光が、水から空へ帰る */
    private void noboru(FxContext c0) {
        sound("yasha.nana.noboru", 1, 1);
        for (int i = 0; i < 7; i++) {
            int k = i;
            Vec3 p = Mizu.men(i < 6 ? narabi(i) : who.position());
            FxContext c = fx(p, UP);
            c.after(1 + i * 5, () -> {
                Suikyou.wa(p, 1.1F);
                c.draw(54, (d, t, a) -> {
                    Vec3 e = c0.pos.add(Hoshizora.hoshi(k, d.partial()).scale(140));
                    float go = (float) Math.pow(Mizu.u(a / 34), 2.2), si = (float) Math.pow(Mizu.u((a - 16) / 36), 2.0), al = Mizu.u((54 - a) / 14);
                    d.beam(Mizu.obi(Mizu.narai(k), 0.9F * al).heat(1.3F), p.lerp(e, si), p.lerp(e, go), 0.10F + 1.1F * go);
                    d.billboard(Mizu.hoshi(Mizu.narai(k), al), p.lerp(e, go), 0.7F + 9 * go, 0);
                });
                Mizu.tsubu(c, Mizu.narai(k), p, 0.3F, 0.02F, 0.12F).burst(16);
            });
        }
    }

    private void wakare() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!alive() || !mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 14, () -> at(0, 1.6, 0), 0.7F).gaze(who.role().farewellTicks() - 60, 14, null, 0);
        Vec3 h = who.home();
        // 紐をほどく手と、落ちてゆく面
        l.cut(56).from(() -> at(1.2, 1.5, 2.2)).to(() -> at(0.9, 1.45, 1.8)).look(() -> at(0, 1.6, 0)).fov(-0.06F, -0.14F).free();
        // 水に浮かぶ面
        l.cut(28).from(() -> at(0.5, 0.95, 1.7)).to(() -> at(0.4, 0.75, 1.5)).look(() -> at(0.05, 0.0, 0.75)).fov(-0.10F, -0.16F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 7, 0x4A5492).free();
        // その下の顔
        l.cut(66).from(() -> at(-0.35, 1.62, 1.75)).to(() -> at(-0.2, 1.66, 1.45)).look(() -> at(0, 1.66, 0)).fov(-0.14F, -0.20F).free();
        // 水に映る、六人と一人。挑んだ者の肩は、画面の端に置く
        Vec3 m = Mizu.migi(forward());
        l.cut(122).from(() -> h.add(forward().scale(6.0)).add(m.scale(3.6)).add(0, 2.5, 0)).to(() -> h.add(forward().scale(5.2)).add(m.scale(3.2)).add(0, 2.1, 0)).look(() -> h.add(forward().scale(-1.6)).add(0, -1.1, 0)).lookTo(() -> h.add(forward().scale(-1.8)).add(0, -0.7, 0)).fov(0.06F, 0.0F).ease(CutList::linear).wipe(Sakuga.Wipe.SUMI, 8, 0x4A5492).free();
        // 星へ
        l.cut(who.role().farewellTicks() - 8 - 272 - 34).from(() -> h.add(forward().scale(6.8)).add(m.scale(2.4)).add(0, 0.45, 0)).to(() -> h.add(forward().scale(8.6)).add(m.scale(3.0)).add(0, 0.35, 0)).look(() -> at(0, 1.4, 0)).lookTo(() -> h.add(forward().scale(-20)).add(0, 12, 0)).fov(0.06F, 0.18F).free();
        l.out(16).play();
    }

    /** 画面の揺れ。自分の場だけ */
    void yure(float k, int ticks, Vec3 at) {
        if (mine()) FxScreen.shake(k, ticks, at, 30);
    }

    /** 水の上を走る、細い光の道 */
    static FxPath michi(Vec3 a, Vec3 b, float w) {
        FxPath p = new FxPath();
        for (int i = 0; i <= 10; i++) p.add(a.lerp(b, i / 10.0), w);
        return p;
    }
}
