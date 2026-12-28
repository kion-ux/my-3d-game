package dev.kiso.ninkai.client.yasha.kenkai;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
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
import dev.kiso.ninkai.entity.yasha.kenkai.KenShibai;
import dev.kiso.ninkai.entity.yasha.kenkai.KenWaza;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 硯海の舞台。何も描かれていない白い紙に、墨の足跡だけがついて来る。宙に名を書き終えると、山水が左から右へ描き起こされる。
 * 二の段で硯の墨が地に染みて黒白が返り、三の段で頁がめくれて紺紙金泥になる。
 */
public final class KenButai extends Butai {
    /** 何も無い、紙の白 */
    static final SkyTone HAKUSHI = SkyTone.of(0xEDE7D9, 0xF3EEE2, 0xF9F6EE).glow(0xFFFFFF, 0.05F).land(0xF4EFE2, 0.72F, 0.98F).haze(0.55F);
    /** 一の段: 水墨の空。上はうすく曇り、果ては紙に溶ける */
    private static final SkyTone SUIBOKU = SkyTone.of(0xC9C2B4, 0xDDD6C8, 0xF2EDE1).cloud(0.26F, 0xA8A196, 0xEDE7DA).glow(0xFFF6E4, 0.12F).land(0xEAE3D4, 0.60F, 0.96F).haze(0.42F);
    /** 二の段: 墨の夜 */
    private static final SkyTone SUMI = SkyTone.of(0x050508, 0x0E0E15, 0x34343F).cloud(0.40F, 0x08080C, 0x4A4A56).swirl(0.5F).glow(0xE8E4D8, 0.24F).land(0xA8AAB8, 0.62F, 0.72F).haze(0.34F);
    /** 三の段: 紺紙 */
    private static final SkyTone KON = SkyTone.of(0x030823, 0x0A1546, 0x24367C).cloud(0.12F, 0x040A28, 0x3C4C92).stars(0.85F).streak(0xFFD890, 0.05F).glow(0xFFD070, 0.34F).land(0xA8B4E8, 0.54F, 0.80F).haze(0.30F);
    /** 墨流しの水盤。曇りの白に、わずかに水の青 */
    static final SkyTone SUIBAN = SkyTone.of(0x8C98A4, 0xB8C2C8, 0xE4E8E6).cloud(0.30F, 0x7A8690, 0xDCE2E2).glow(0xFFFFFF, 0.16F).land(0xC8D0D4, 0.62F, 0.92F).haze(0.46F);
    static final Sakuga.Iro IRO = new Sakuga.Iro(0x3A3844, 0xF8F2E4, 0x0C0B10);

    @Nullable private Sky sky;
    @Nullable private Glow face;
    @Nullable private FxNode chiri, fude;
    private Vec3 front = Vec3.ZERO;
    /** 技が、紙や景色を借りている */
    private boolean kari;

    KenButai(Yasha who) {
        super(who);
    }

    static void register() {
        Kami.init();
        KenMoji.register();
        KenFx.register();
        KenOugi.register();
        KenDaigi.register();
        KenGyou.register();
    }

    @Nullable
    static KenButai of(FxContext c) {
        return YashaClient.stage(c.entity()) instanceof KenButai b ? b : null;
    }

    @Override
    protected Sakuga.Iro iro() {
        return phase >= 3 ? new Sakuga.Iro(0x1C2C78, 0xFFE09A, 0x060A24) : IRO;
    }

    Scene scene() {
        return scene;
    }

    int dan() {
        return Math.max(1, phase);
    }

    /** 穂先が墨を引いてよい時か */
    boolean fude() {
        return scene == Scene.FIGHT || scene == Scene.SHIFT || scene == Scene.ARRIVAL;
    }

    /** 紙の上を蹴る。砂ではなく、墨の粒が跳ねる */
    @Override
    protected void kick(FxContext c, Vec3 at, float k) {
        Sumi.tsubu(c, at.add(0, 0.08, 0), 0.2F, UP, 60, 0.05F, 0.18F * k, 0.04F, 0.10F).burst(Math.round(9 * k));
        Sumi.kiri(c, at.add(0, 0.15, 0), 0.2F, 0.25F, 0.6F * k, 0.4F).burst(Math.round(3 * k));
        NkSounds.play(who.level(), at, "yasha.ken.ashi", 0.7F * k, 1.1F);
    }

    /** 相手のいる向き。いなければ体の向き */
    Vec3 toward() {
        Vec3 d = who.foe() == null ? forward() : who.foe().position().subtract(who.position()).multiply(1, 0, 1);
        return d.lengthSqr() < 0.04 ? forward() : d.normalize();
    }

    // ------------------------------------------------------------ 場面

    @Override
    protected void scene(Scene s, int late) {
        if (sky == null && s != Scene.LEAVE) {
            sora(s == Scene.BURN || s == Scene.ARRIVAL ? HAKUSHI : usual(), s == Scene.ARRIVAL ? 10 : 40);
            face = Stage.shine(() -> feet().add(forward().scale(3.2)).add(1.5, 3.0, 0), 8.0F, 0xFFF4E0, 0.30F, 20, -1, 30).shade(0);
            fude = KenFx.fude(this, fx(who.home(), UP));
        }
        FxContext c = fx(who.home(), UP);
        switch (s) {
            case BURN -> {
                if (late <= 6 && who.foe() instanceof net.minecraft.world.entity.player.Player by) {
                    burnLetter(by);
                    c.after(22, this::hirogeru);
                }
            }
            case ARRIVAL -> {
                hirogeru();
                if (late < 4) arrive();
                else dan(1, Kami.SUGU);
            }
            case BOW, FIGHT -> {
                hirogeru();
                dan(dan(), Kami.SUGU);
                kyoku(s == Scene.BOW ? 70 : 24);
                mau();
            }
            case SHIFT -> shift(who.phase(), late);
            case FAREWELL -> farewell(c, late);
            case LEAVE -> {
                Kyoku.stop(30);
                Kami.kei(0, 40);
                Kami.ten(false);
                Kami.kyou(false);
                sora(HAKUSHI, 40);
                c.after(Math.max(1, 46 - late), Kami::shut);
            }
        }
    }

    /** 白い紙を敷く。まだ何も描かれていない */
    private void hirogeru() {
        if (front == Vec3.ZERO) front = toward();
        if (Kami.standing()) return;
        Kami.open(who.home(), front);
        Kami.kami(Kami.SHIRO, who.home(), front, Kami.SUGU);
        Kami.tone(1, 1, 1);
    }

    private SkyTone usual() {
        return phase >= 3 ? KON : phase == 2 ? SUMI : SUIBOKU;
    }

    static int kind(int dan) {
        return dan >= 3 ? Kami.KON : dan == 2 ? Kami.SUMI : Kami.SHIRO;
    }

    @Override
    protected void phase(int n) {
        if (scene == Scene.SHIFT || scene == null || scene == Scene.BURN || scene == Scene.ARRIVAL) return;
        dan(n, Kami.SUGU);
    }

    /** その段の景色を、すべて整える */
    private void dan(int n, int how) {
        sora(usual(), 30);
        Kami.kami(kind(n), who.position(), front, how);
        Kami.kei(1, how == Kami.SUGU ? 20 : 60);
        Kami.ten(true);
        Kami.kyou(n >= 3);
        if (n >= 3) Kami.tone(0.92F, 0.94F, 1);
        else Kami.tone(1, 1, 1);
        if (face != null) face.power = n == 1 ? 0.30F : 0.55F;
    }

    void sora(SkyTone t, int in) {
        if (sky != null) sky.end();
        Vec3 h = who.home(), b = front == Vec3.ZERO ? toward().scale(-1) : front.scale(-1);
        sky = Stage.sky(h.add(0, 8, 0), 130, t, in, -1, 60).glowAt(() -> h.add(b.scale(70)).add(t == KON ? Vec3.ZERO : new Vec3(-b.z, 0, b.x).scale(t == SUMI ? -28 : 28)).add(0, 38, 0));
    }

    /** この技の間だけ、景色を借りる。芸が変われば、段の景色へ戻る */
    void kari(SkyTone t, int in, int kami, int how, Vec3 at, boolean kei) {
        sora(t, in);
        if (kami >= 0) Kami.kami(kami, at, front, how);
        Kami.kei(kei ? 1 : 0, 26);
        Kami.ten(kei);
        Kami.kyou(false);
        kari = true;
    }

    @Override
    protected void close() {
        Kyoku.breath(() -> 1);
        Kami.shut();
        if (face != null) face.end();
        if (sky != null) sky.end();
        if (chiri != null) chiri.kill();
        if (fude != null) fude.kill();
        KenFx.kara(who, false);
        KenGyou.owaru();
        KenDaigi.move(this, 0, 0);
    }

    // ------------------------------------------------------------ 音と、舞う物

    void kyoku(int in) {
        if (!mine()) return;
        Kyoku.breath(() -> move == KenShibai.ICHI ? 0 : move == KenShibai.KUZURE || move == KenShibai.NEMURU ? 0.5 : 1);
        Kyoku.play("yasha.ken.kyoku." + (phase >= 3 ? "san" : phase == 2 ? "ni" : "ichi"), 0.46F, in, 40, () -> alive() && mine() && scene != Scene.FAREWELL && scene != Scene.LEAVE);
    }

    /** 一の段は墨の飛沫が斜めに流れ、二の段は墨の珠が地から昇り、三の段は金の粉と散り蓮華 */
    private void mau() {
        if (chiri != null && chiri.alive()) return;
        FxContext c = fx(who.home(), UP);
        chiri = c.every(3, n -> {
            if (!alive() || !mine() || scene == Scene.LEAVE || scene == Scene.FAREWELL || move == KenShibai.ICHI) return;
            var r = who.getRandom();
            Vec3 at = who.home().add(r.nextGaussian() * 8, 0, r.nextGaussian() * 8);
            if (phase >= 3) {
                c.emit(FxStyle.spark().ramp(Ji.KIN)).glow(1).bloom(0.5F).at(at.add(0, 5 + 3 * r.nextDouble(), 0)).dir(new Vec3(0.15, -1, 0.05), 20).speed(0.012F, 0.03F).turbulence(0.005F, 0.4F).life(110, 170).size(0.010F, 0.028F).dieOnHit().burst(3);
                if (n % 5 == 0) c.emit("kinpaku").ramp(Ji.KIN).glow(0.7F).bloom(0.3F).at(at.add(0, 7, 0)).dir(new Vec3(0.2, -1, 0), 25).speed(0.015F, 0.03F).turbulence(0.006F, 0.5F).life(120, 170).size(0.05F, 0.10F).pickFrame().tumble().spin(-7, 7).dieOnHit().burst(1);
            } else if (phase == 2) {
                c.emit("water_droplet").ramp(FxRamp.INK).glow(0).lit(0.3F).at(at.add(0, 0.1, 0)).upward(4).speed(0.012F, 0.04F).turbulence(0.003F, 0.4F).gravity(-0.0004F).life(70, 130).size(0.04F, 0.13F).pickFrame().sizeCurve(Curve.of(0, 0, 0.15F, 1, 0.8F, 1, 1, 0)).burst(1);
                if (n % 3 == 0) c.emit(FxStyle.spark().ramp(Ji.KAMI)).glow(0.6F).at(at.add(0, 0.3, 0)).upward(10).speed(0.01F, 0.03F).turbulence(0.004F, 0.4F).life(60, 110).size(0.008F, 0.02F).burst(1);
            } else if (n % 2 == 0) c.emit("ink_drip").ramp(Ji.USU).matte().at(at.add(0, 3 + 4 * r.nextDouble(), 0)).dir(new Vec3(1, -0.4, 0.3), 14).speed(0.03F, 0.07F).turbulence(0.006F, 0.4F).life(50, 90).size(0.02F, 0.06F).pickFrame().tumble().spin(-6, 6).alpha(0.7F, Curve.HOLD_FADE).dieOnHit().burst(1);
        });
    }

    // ------------------------------------------------------------ 登場

    /** 宙に自分の名を書く長さ（段取りの始まりから） */
    private static final int NA = 40;

    /** 何も無い白。墨の足跡がひとつずつ、こちらへ。立ち止まって、宙に名を書く。墨が弾けて、山水が描き起こされる */
    private void arrive() {
        boolean full = who.fullArrival();
        int walk = full ? 100 : 28, kaku = walk + 8, egaku = kaku + NA;
        FxContext c = fx(who.home(), UP);
        Kami.kei(0, 1);
        Kami.ten(false);
        c.after(kaku, () -> namae(c));
        c.after(egaku, () -> {
            sora(SUIBOKU, 50);
            Kami.kei(1, full ? 54 : 26);
            sound("yasha.ken.egaku", 1.2F, 1);
            if (mine()) FxScreen.flash(0xFFFFFF, 0.25F, 6);
        });
        c.after(egaku + (full ? 30 : 12), () -> {
            Kami.ten(true);
            sound("yasha.ken.in", 1.1F, 1);
            if (mine()) Daiji.show(who.role().title().getString(), I18n.get("yasha.ninkai." + who.role().id + ".yomi"), IRO, null);
        });
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(1, 12, () -> at(0, 1.4, 0), 0.85F).gaze(who.role().arrivalTicks(full) - 8, 10, null, 0);
        if (full) {
            // 引いた白。果ても地も無い中を、小さな影だけが歩いてくる
            l.cut(44).from(() -> at(2.0, 1.7, 8.4)).to(() -> at(1.6, 1.4, 6.4)).look(() -> at(0.5, 1.35, 0)).fov(-0.10F, -0.06F).ease(CutList::linear).free();
            // 紙の面すれすれ。素足が下りて、墨の跡が残る
            l.cut(32).from(() -> at(-0.75, 0.16, 1.5)).to(() -> at(-0.70, 0.22, 1.35)).look(() -> at(0.05, 0.16, -0.2)).lookTo(() -> at(0, 0.35, -0.1)).fov(-0.10F, -0.04F).roll(-3, -1).ease(CutList::linear).free();
            // 横顔。眼鏡の縁と、背の大筆
            l.cut(walk - 76 + 4).from(() -> at(-1.9, 1.62, 0.9)).to(() -> at(-1.6, 1.60, 1.15)).look(() -> at(0, 1.58, 0)).fov(-0.20F, -0.26F).ease(CutList::linear).free();
            // 正面から。宙に、二字
            l.cut(egaku - walk - 4).from(() -> at(1.0, 1.35, 5.2)).to(() -> at(0.5, 1.55, 6.0)).look(() -> at(-0.2, 1.9, 0)).fov(0.02F, 0.10F).free();
            // 引き。白い紙に、山と滝が描かれていく
            l.cut(who.role().arrivalTicks(true) - 14 - egaku).from(l.me(1.3, 0.9, -3.4)).to(l.me(1.0, 1.9, -5.2)).look(() -> at(0, 3.2, -6)).lookTo(() -> at(0, 4.6, -6)).fov(0.16F, 0.24F).roll(1.5F, 0).free();
        } else l.cut(56).from(() -> at(-1.8, 0.8, 4.8)).to(() -> at(-1.4, 1.3, 5.6)).look(() -> at(0, 1.8, 0)).fov(0.06F, 0.12F).free();
        l.out(12).play();
    }

    /** 宙に「硯海」。書き終えた字が弾けて、墨が四方へ走る */
    private void namae(FxContext c) {
        Vec3 f = toward(), r = new Vec3(-f.z, 0, f.x), o = who.position().add(f.scale(1.5));
        char[] ji = {'硯', '海'};
        for (int i = 0; i < 2; i++) {
            int k = i;
            Vec3 at = o.add(r.scale(k == 0 ? 0.95 : -0.95)).add(0, 2.55 - 0.18 * k, 0);
            c.after(1 + 18 * k, () -> sound("yasha.ken.kaku", 0.9F, 0.9F + 0.08F * k));
            c.draw(1 + 18 * k, NA + 26 - 18 * k, (d, t, a) -> {
                float gone = CoreCurve.clamp((a - (NA - 18 * k)) / 14F), kaki = Ji.kaki(a / 17F), big = 1 + 0.5F * CoreCurve.out(gone);
                Ji.tate(d, at.add(f.scale(-0.03)), f, 0.98F * big, Ji.sumi(ji[k]).ramp(Ji.USU).erode(Math.max(kaki, gone)).alpha(0.35F));
                Ji.tate(d, at, f, 0.92F * big, Ji.sumi(ji[k]).erode(Math.max(kaki, gone)));
            });
        }
        c.after(NA, () -> {
            Vec3 at = o.add(0, 2.4, 0);
            Sumi.tsubu(c, at, 1.0F, f, 85, 0.14F, 0.50F, 0.06F, 0.20F).burst(70);
            Sumi.kiri(c, at, 1.0F, 0.6F, 1.6F, 0.55F).burst(16);
            sound("yasha.ken.hane", 1.1F, 0.8F);
            // 地に、四方へ走る墨の筋
            for (int i = 0; i < 9; i++) {
                Vec3 v = Vec3.directionFromRotation(0, i * 40 + c.rand(-12, 12));
                Vec3 g = new Vec3(o.x, Kami.top(o) + 0.02, o.z);
                Fude.Kata s = Fude.suji(v.scale(1.2), v.scale(c.rand(7, 13)), 0, UP, 0, 0.06F, 0.3F, 0.46F, 1, 0.01F);
                c.draw(i % 3, 30, (d, t, a) -> Fude.hiku(d, g, s, 7, true, CoreCurve.clamp(a / 8F), CoreCurve.clamp((a - 10) / 18F), Ji.KOI, 0, 12));
            }
        });
    }

    // ------------------------------------------------------------ 段の変わり目

    /** 墨に筆を沈めるまで・頁を跳ね上げるまで（KenShibai.shifting の動きと揃える） */
    private static final int SOMARU = 24, MEKURU = 36;

    private void shift(int to, int late) {
        FxContext c = fx(who.position(), UP);
        int t = to == 2 ? SOMARU : MEKURU;
        c.after(Math.max(1, t - late), () -> {
            if (to == 2) {
                dan(2, Kami.NIJIMU);
                Vec3 at = at(0, 0, 1.1);
                // 墨の池へ、輪が広がる
                c.draw(40, (d, q, a) -> {
                    for (int i = 0; i < 4; i++) {
                        float k = CoreCurve.out(CoreCurve.clamp((a - 5 * i) / 26F));
                        Ji.wa(d, at, 0.4F + 8F * k, 0.16F, 0, 360, FxStyle.strip().ramp(Ji.KAMI).glow(0.7F).edge(0, 0.4F).alpha(0.8F * (1 - k)).soft(0), 0.03F);
                    }
                    if (a < 18) Sumi.kan(d, Sumi.e("ink_drip", Ji.KOI).frameAt(0.2F), at.add(0, 0.06, 0), 2.6F, Mth.sin(Math.min(1, a / 9F) * Mth.HALF_PI), CoreCurve.clamp((a - 7) / 11F), 7);
                });
                sound("yasha.ken.shimiru", 1.3F, 1);
                if (mine()) {
                    FxScreen.shake(0.6F, 12, at, 30);
                    Sakuga.hold(2, 0.03F);
                    Sakuga.look(Sakuga.Look.HANGA, 0, 3, 5, 0x08080C, 0xF6F0E2);
                    FxScreen.ink(0.5F, 14, 24);
                }
            } else {
                dan(3, Kami.MEKURU);
                sound("yasha.ken.mekuri", 1.4F, 1);
                if (mine()) FxScreen.shake(0.5F, 20, who.position(), 30);
                c.after(26, () -> {
                    if (mine()) FxScreen.flash(0xFFE0A0, 0.22F, 10);
                    kinpaku(c);
                });
            }
            kyoku(to == 2 ? 26 : 34);
        });
        mau();
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 10, () -> at(0, 1.5, 0), 0.8F).gaze(who.role().shiftTicks(to) - 14, 10, null, 0);
        if (to == 2) {
            // 大筆が、硯の墨へ沈む
            l.cut(SOMARU + 4).from(() -> at(-1.9, 0.5, 2.6)).to(() -> at(-1.5, 0.35, 2.2)).look(() -> at(0, 1.1, 0.5)).lookTo(() -> at(0, 0.5, 0.8)).fov(-0.02F, -0.10F).roll(-4, -1).free();
            // 俯瞰。黒が、紙を食っていく
            l.cut(32).from(() -> at(2.0, 6.2, 7.0)).to(() -> at(1.4, 7.4, 8.6)).look(() -> at(0, 0, 0)).fov(0.12F, 0.20F).roll(3, 0).free();
            l.cut(34).from(() -> at(1.2, 1.2, 3.6)).to(() -> at(0.8, 1.5, 4.4)).look(() -> at(0, 1.5, -1)).lookTo(() -> at(0, 2.6, -4)).fov(0.04F, 0.16F).free();
        } else {
            l.cut(24).from(() -> at(-0.9, 1.58, 1.35)).to(() -> at(-0.7, 1.60, 1.15)).look(() -> at(0, 1.58, 0)).fov(-0.18F, -0.26F).roll(-2, 0).free();
            // 低く。背の向こうから、頁が立ち上がって越えてくる
            l.cut(34).from(() -> at(-1.6, 0.4, 5.2)).to(() -> at(-1.2, 0.5, 6.0)).look(() -> at(0, 2.6, -4)).lookTo(() -> at(0, 3.6, -3)).fov(0.18F, 0.26F).roll(-3, 0).free();
            l.cut(28).from(() -> at(2.4, 1.0, 5.8)).to(() -> at(1.8, 1.6, 7.0)).look(() -> at(0, 4.2, -6)).fov(0.18F, 0.24F).free();
        }
        l.out(10).play();
    }

    private void kinpaku(FxContext c) {
        for (int i = 0; i < 3; i++) c.emit("kinpaku").ramp(Ji.KIN).glow(0.8F).bloom(0.4F).at(who.home().add(0, 6, 0)).ring(7, 1).dir(new Vec3(0, -1, 0), 40).speed(0.02F, 0.06F).turbulence(0.010F, 0.5F).gravity(0.0012F).drag(0.97F).life(70, 130).size(0.05F, 0.12F).pickFrame().tumble().spin(-9, 9).dieOnHit().burst(18);
    }

    // ------------------------------------------------------------ 芸

    @Override
    protected void move(int m, int late) {
        if (kari && scene == Scene.FIGHT) {
            kari = false;
            dan(dan(), Kami.NIJIMU);
        }
        if (m != KenWaza.TENCHI) KenFx.kara(who, false);
        KenDaigi.move(this, m, late);
        if (m == KenShibai.ICHI) shizuka();
        else KenGyou.owaru();
    }

    /** すべてが紙の白へ戻る。最後の一行の余白 */
    private void shizuka() {
        kari(HAKUSHI, 30, Kami.SHIRO, Kami.NIJIMU, who.position(), false);
        Kami.tone(1, 1, 1);
        LocalPlayer p = Minecraft.getInstance().player;
        if (mine() && p != null) {
            CutList l = CutList.of(p, JutsuRank.A);
            KenGyou.me(this, l);
            l.play();
        }
    }

    // ------------------------------------------------------------ 別れ

    /** 墨のにじみの奥へ歩いていき、一刷毛の遠山の、小舟の人になる */
    private void farewell(FxContext c, int late) {
        Kyoku.stop(30);
        c.after(Math.max(1, 6 - late), () -> {
            sora(HAKUSHI, 50);
            Kami.kami(Kami.SHIRO, who.position(), front, Kami.NIJIMU);
            Kami.tone(1, 1, 1);
            Kami.kyou(false);
            Kami.kei(1, 60);
            Kami.ten(true);
        });
        c.after(Math.max(1, 52 - late), () -> {
            if (mine()) Kyoku.once("yasha.ken.kyoku.wakare", 0.7F);
        });
        c.after(Math.max(1, 176 - late), () -> {
            Vec3 at = who.position().add(0, 1, 0);
            Sumi.kiri(c, at, 0.5F, 0.5F, 1.3F, 0.6F).burst(16);
            Sumi.tsubu(c, at, 0.5F, UP, 70, 0.02F, 0.10F, 0.04F, 0.10F).burst(24);
            Kami.fune(true);
            sound("yasha.ken.kieru", 1, 1);
        });
        c.after(Math.max(1, 196 - late), () -> {
            if (!mine()) return;
            Hokuto.kindle(who.star());
            c.after(14, () -> Sakuga.sound("yasha.hoshi", 1));
        });
        if (late < 4) c.after(20, this::wakare);
    }

    private void wakare() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!alive() || !mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 14, () -> at(0, 1.3, 0), 0.7F).gaze(44, 14, null, 0);
        l.cut(52).from(() -> at(-1.5, 1.3, 2.4)).to(() -> at(-1.2, 1.4, 2.0)).look(() -> at(0, 1.35, 0)).fov(0.0F, -0.08F).roll(-2, 0).free();
        l.cut(64).from(() -> at(0.9, 1.55, 1.7)).to(() -> at(0.7, 1.58, 1.4)).look(() -> at(0, 1.52, 0)).fov(-0.16F, -0.22F).free();
        // 引いて。山水の奥に、小舟がひとつ
        l.cut(70).from(l.me(0.8, 0.5, -2.2)).to(l.me(0.5, 0.9, -3.2)).look(() -> Kami.funeAt().scale(0.4).add(at(0, 1.6, 0).scale(0.6))).lookTo(Kami::funeAt).fov(0.02F, -0.10F).ease(CutList::linear).free();
        l.out(14).play();
    }
}
