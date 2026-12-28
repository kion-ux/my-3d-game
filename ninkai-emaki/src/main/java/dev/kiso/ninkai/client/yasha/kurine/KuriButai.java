package dev.kiso.ninkai.client.yasha.kurine;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxEmitter;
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
import dev.kiso.ninkai.entity.yasha.kurine.Kugutsu;
import dev.kiso.ninkai.entity.yasha.kurine.KuriShibai;
import dev.kiso.ninkai.entity.yasha.kurine.KuriWaza;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 繰音の舞台。暗い野に檜の床が敷かれ、拍子木の一打で灯が入り、定式幕が開く。書割は段ごとに、老松・夜の町・糸の北斗と返る。
 * 空は芝居小屋の天井の代わりで、いつも暗い。明るいのは舞台の上だけ。
 */
public final class KuriButai extends Butai {
    static final FxRamp KEMURI = FxRamp.stops(0F, 0x3A3444, 0.35F, 0x8A8296, 0.7F, 0xD0C8D4, 1F, 0xF8F4F6), HOKORI = FxRamp.stops(0F, 0x2A1C10, 0.35F, 0x7A5A38, 0.7F, 0xC8A070, 1F, 0xF4DCB0), SHU = FxRamp.stops(0F, 0x3A0408, 0.35F, 0xA8141C, 0.65F, 0xF04A34, 0.88F, 0xFFB070, 1F, 0xFFF2D8),
        KIN = Ito.KIN, YAMI = FxRamp.stops(0F, 0x040206, 1F, 0x0C080E);
    /** 地に走る輪・墨の影 */
    static final FxStyle WA = FxStyle.tile("fude", "noise").ramp(SHU).glow(0.7F).bloom(0.5F).uvA(8, 1).uvB(11, 1).edge(0, 0.30F).soft(0), KAGE = FxStyle.tile("noise").ramp(YAMI).glow(0).bloom(0).lit(0).edge(0, 0.25F).soft(0);
    /** 登場の前と、最後の一糸: 灯の無い小屋 */
    private static final SkyTone YAMIYO = SkyTone.of(0x020104, 0x05030A, 0x0C0812).cloud(0.10F, 0x040308, 0x140E1C).land(0x6A5C78, 0.80F, 0.62F).haze(0.30F);
    /** 一の段: 宵の口の、金の灯 */
    private static final SkyTone YOI = SkyTone.of(0x0A0814, 0x1E1428, 0x6A3A24).cloud(0.35F, 0x100B18, 0x7A4A34).stars(0.22F).glow(0xFFC47A, 0.42F).land(0xE0B890, 0.52F, 0.88F).haze(0.30F);
    /** 二の段: 夜の町の、藤色の夜 */
    private static final SkyTone YORU = SkyTone.of(0x070A20, 0x1C1C46, 0x5A3A6E).cloud(0.42F, 0x0C0E26, 0x7A5A98).stars(0.60F).glow(0xF0D8FF, 0.50F).land(0xB4A4DC, 0.54F, 0.86F).haze(0.28F);
    /** 三の段: 糸の巣。紅い筋の走る暗い空 */
    private static final SkyTone SU = SkyTone.of(0x080208, 0x24060E, 0x7A1420).cloud(0.55F, 0x0E0308, 0x8A1C24).stars(0.35F).streak(0xFF4A3A, 0.20F).glow(0xFF8A5A, 0.55F).land(0xD88A80, 0.56F, 0.84F).haze(0.30F);
    /** 別れ: 小屋のはねた後の、白みかけた空 */
    private static final SkyTone SHIRAMU = SkyTone.of(0x1C2A4C, 0x6A7090, 0xE8B49C).cloud(0.30F, 0x4A5270, 0xF0C8B8).stars(0.30F).streak(0xFFE0C8, 0.08F).glow(0xFFE4C8, 0.70F).land(0xD8C8D0, 0.36F, 0.96F).haze(0.40F);
    static final Sakuga.Iro IRO = new Sakuga.Iro(0xB01E30, 0xFFE6D0, 0x140810);

    @Nullable private Sky sky;
    @Nullable private Glow rim, face;
    @Nullable private FxNode ito, chiri;
    @Nullable Te te;
    /** 傀儡振りの軸。振られている間だけ */
    @Nullable Vec3 jiku;
    private final List<Kugutsu> za = new ArrayList<>();
    private Vec3 front = Vec3.ZERO;
    private boolean kari;
    private int hi;

    KuriButai(Yasha who) {
        super(who);
    }

    static void register() {
        KuriFx.register();
        KuriOugi.register();
        KuriDaigi.register();
    }

    @Nullable
    static KuriButai of(FxContext c) {
        return YashaClient.stage(c.entity()) instanceof KuriButai b ? b : null;
    }

    @Override
    protected Sakuga.Iro iro() {
        return IRO;
    }

    Scene scene() {
        return scene;
    }

    int dan() {
        return phase;
    }

    /** 舞台の上に居る傀儡 */
    List<Kugutsu> za() {
        return za;
    }

    /** 檜の床を蹴る。板が鳴って、白い埃が立つ */
    @Override
    protected void kick(FxContext c, Vec3 at, float k) {
        Hinoki.bata(at, 0.6F * k);
        NkSounds.play(who.level(), at, "yasha.kuri.fumu", 0.5F * k, 1.2F);
        c.emit("dust_kick").ramp(HOKORI).matte().at(at.add(0, 0.12, 0)).ring(0.25F, 0.3F).outward().lift(0.02F).speed(0.04F, 0.14F * k).drag(0.86F).life(8, 18).size(0.18F, 0.42F).alpha(Curve.HOLD_FADE).playSpeed().burst(Math.round(8 * k));
    }

    /** 相手のいる向き。いなければ体の向き */
    Vec3 toward() {
        Vec3 d = who.foe() == null ? forward() : who.foe().position().subtract(who.position()).multiply(1, 0, 1);
        return d.lengthSqr() < 0.04 ? forward() : d.normalize();
    }

    /** 台紙の 512x512 から、一片 */
    static FxStyle e(int x, int y, int w, int h) {
        return FxStyle.texture(NkId.of("textures/yasha/butai.png")).window(x / 512F, y / 512F, (x + w) / 512F, (y + h) / 512F);
    }

    /** 桜(0〜7)・紙吹雪(8〜15) */
    static FxStyle hira(int i) {
        return e(128 + 16 * (i % 4), 160 + 16 * (i / 4), 16, 16).glow(0.18F).bloom(0).lit(0.55F).soft(0);
    }

    /** 木っ端(0〜9)・金箔(10〜15) */
    static FxStyle koppa(int i) {
        return e(448 + 16 * (i % 4), 288 + 16 * (i / 4), 16, 16).glow(i < 10 ? 0.10F : 0.55F).bloom(i < 10 ? 0 : 0.25F).lit(0.45F).soft(0);
    }

    /** 折れた床板が飛ぶ */
    static void chiru(FxContext c, Vec3 at, float r, float up, int n) {
        for (int i = 0; i < 3; i++)
            c.emit(koppa(c.random.nextInt(10))).at(at.add(0, 0.12, 0)).ring(r, 0.3F).upward(48).speed(0.10F * up, 0.34F * up).gravity(0.030F).drag(0.965F).bounce(0.35F).life(22, 48).size(0.10F, 0.26F).tumble().spin(-22, 22).burst(Math.max(1, n / 3));
    }

    /** 紙吹雪が舞う。hana なら桜 */
    static FxEmitter mau(FxContext c, Vec3 at, boolean hana) {
        return c.emit(hira((hana ? 0 : 8) + c.random.nextInt(8))).at(at).gravity(0.0018F).drag(0.955F).turbulence(0.010F, 0.6F).tumble().spin(-9, 9).life(60, 120).size(0.07F, 0.14F).dieOnHit();
    }

    // ------------------------------------------------------------ 場面

    @Override
    protected void scene(Scene s, int late) {
        if (sky == null && s != Scene.LEAVE) {
            sora(s == Scene.BURN || s == Scene.ARRIVAL ? YAMIYO : usual(), 40);
            rim = Stage.shine(() -> feet().add(forward().scale(-2.6)).add(-1.6, 5.2, 0), 8.5F, 0xFF9A8A, 0.62F, 20, -1, 30).shade(0.05F);
            face = Stage.shine(() -> feet().add(forward().scale(3.2)).add(1.5, 3.0, 0), 8.0F, 0xFFE0C0, 0.58F, 20, -1, 30).shade(0);
            FxContext c = fx(who.home(), UP);
            ito = c.draw(-1, (d, t, a) -> Ito.za(d, who, za, move == KuriWaza.HAYA, jiku));
        }
        FxContext c = fx(who.home(), UP);
        switch (s) {
            case BURN -> {
                if (late <= 6 && who.foe() instanceof net.minecraft.world.entity.player.Player by) {
                    burnLetter(by);
                    c.after(22, this::shiku);
                }
            }
            case ARRIVAL -> {
                shiku();
                if (late < 4) arrive();
                else akari(0);
            }
            case BOW, FIGHT -> {
                shiku();
                akari(0);
                kyoku(s == Scene.BOW ? 70 : 24);
                mau();
            }
            case SHIFT -> shift(who.phase(), late);
            case FAREWELL -> farewell(c, late);
            case LEAVE -> {
                Kyoku.stop(30);
                Hinoki.maku(1, 40);
                c.after(Math.max(1, 34 - late), () -> kesu(2));
            }
        }
    }

    private void shiku() {
        if (front == Vec3.ZERO) front = toward();
        if (!Hinoki.standing()) {
            Hinoki.open(who.home(), front);
            Hinoki.tone(0.10F, 0.09F, 0.14F);
            Hinoki.maku(1, 1);
        }
    }

    private SkyTone usual() {
        return phase >= 3 ? SU : phase == 2 ? YORU : YOI;
    }

    @Override
    protected void phase(int n) {
        if (scene == Scene.SHIFT || scene == null || scene == Scene.BURN || scene == Scene.ARRIVAL) return;
        // 途中から見始めた人には、すぐその段の景色を
        dan(n);
    }

    /** その段の、空と灯の色と書割 */
    private void dan(int n) {
        sora(usual(), 30);
        Hinoki.kaki(Math.max(0, Math.min(2, n - 1)));
        if (n >= 3) Hinoki.tone(0.52F, 0.26F, 0.28F);
        else if (n == 2) Hinoki.tone(0.46F, 0.42F, 0.66F);
        else Hinoki.tone(0.62F, 0.48F, 0.36F);
    }

    /** 灯が入り、幕が開いている。いつもの舞台 */
    private void akari(int in) {
        hi = 16;
        Hinoki.lamps(16);
        Hinoki.candles(true);
        Hinoki.maku(0, Math.max(1, in));
        dan(Math.max(1, phase));
    }

    /** 提灯を客席の側から奥へ、ひとつずつ消す */
    void kesu(int every) {
        FxContext c = fx(who.home(), UP);
        for (int i = 0; i < 16; i++) {
            int k = 15 - i;
            c.after(1 + every * i, () -> {
                hi = k;
                Hinoki.lamps(k);
                if (k % 2 == 0) NkSounds.play(who.level(), Hinoki.at(0, 2.5, 13 - k * 1.6), "yasha.kuri.hi_kie", 0.5F, 0.9F + 0.02F * k);
            });
        }
        c.after(1 + every * 12, () -> Hinoki.candles(false));
    }

    /** 灯を、客席の側から二つずつ */
    void tomosu(int every) {
        FxContext c = fx(who.home(), UP);
        for (int i = 1; i <= 8; i++) {
            int k = i * 2;
            c.after(1 + every * (i - 1), () -> {
                hi = k;
                Hinoki.lamps(k);
                NkSounds.play(who.level(), Hinoki.at(0, 2.5, k * 1.6 - 13), "yasha.kuri.hi", 0.7F, 0.9F + 0.03F * k);
            });
        }
    }

    void sora(SkyTone t, int in) {
        if (sky != null) sky.end();
        Vec3 h = who.home();
        sky = Stage.sky(h.add(0, 8, 0), 120, t, in, -1, 60).glowAt(() -> t == SHIRAMU ? Hinoki.at(30, 12, 60) : t == KuriDaigi.TENJOU ? h.add(0, 90, 0) : Hinoki.at(-26, 34, 60));
    }

    /** この技の間だけの空と床の色。芸が変われば、段の景色へ戻る */
    void karisora(SkyTone t, int in, float r, float g, float b) {
        sora(t, in);
        Hinoki.tone(r, g, b);
        kari = true;
    }

    @Override
    protected void close() {
        Kyoku.breath(() -> 1);
        Hinoki.shut();
        for (Glow g : new Glow[] {rim, face}) if (g != null) g.end();
        if (sky != null) sky.end();
        if (ito != null) ito.kill();
        if (chiri != null) chiri.kill();
        if (te != null) te.end();
        te = null;
    }

    @Override
    protected void tick() {
        za.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Kugutsu k && k.owner() == who) za.add(k);
        if (te != null && !te.alive()) {
            te.end();
            te = null;
        }
    }

    // ------------------------------------------------------------ 音と、舞う物

    private void kyoku(int in) {
        if (!mine()) return;
        Kyoku.breath(() -> move == KuriShibai.ICHI ? 0 : move == KuriShibai.KUZURE ? 0.55 : 1);
        Kyoku.play("yasha.kuri.kyoku." + (phase >= 3 ? "san" : phase == 2 ? "ni" : "ichi"), 0.46F, in, 40, () -> alive() && mine() && scene != Scene.FAREWELL && scene != Scene.LEAVE);
    }

    /** 一の段は金箔、二の段は桜、三の段は赤い糸屑 */
    private void mau() {
        if (chiri != null && chiri.alive()) return;
        FxContext c = fx(who.home(), UP);
        chiri = c.every(5, n -> {
            if (!alive() || !mine() || scene == Scene.LEAVE || move == KuriShibai.ICHI) return;
            Vec3 at = who.home().add(who.getRandom().nextGaussian() * 7, 6.5 + who.getRandom().nextDouble() * 2, who.getRandom().nextGaussian() * 7);
            if (phase == 2) {
                mau(c, at, true).dir(new Vec3(0.35, -1, 0.1), 20).speed(0.02F, 0.05F).life(110, 170).burst(2);
            } else if (phase >= 3) c.emit(Ito.HOSO).ramp(Ito.AKA).glow(0.8F).bloom(0.3F).at(at).dir(new Vec3(0.1, -1, 0), 25).speed(0.015F, 0.03F).turbulence(0.006F, 0.5F).life(90, 150).size(0.05F, 0.11F).tumble().spin(-5, 5).dieOnHit().burst(1);
            else if (n % 2 == 0) c.emit(koppa(10 + who.getRandom().nextInt(6))).at(at).dir(new Vec3(0.1, -1, 0), 25).speed(0.012F, 0.03F).turbulence(0.004F, 0.5F).life(110, 170).size(0.03F, 0.07F).tumble().spin(-9, 9).dieOnHit().burst(1);
        });
    }

    // ------------------------------------------------------------ 登場

    /** 暗い小屋。摺り足の音。立ち止まり、拍子木がひとつ。灯が走り、幕が開き、天から二体が下りてくる */
    private void arrive() {
        boolean full = who.fullArrival();
        int walk = full ? 92 : 30, ki = walk + 14, name = ki + (full ? 52 : 22);
        FxContext c = fx(who.home(), UP);
        Hinoki.lamps(0);
        Hinoki.candles(false);
        // 足もとだけを、細い灯が追う
        Glow sashi = Stage.shine(() -> feet().add(0, 4.5, 0).add(forward().scale(1.2)), 6.5F, 0xFFD8B0, 0.95F, 10, ki - 6, 14).shade(0.35F);
        c.after(ki, () -> {
            sashi.end();
            Vec3 at = this.at(0, 1.3, 0.5);
            uchi(c, at, 1);
            tomosu(2);
            Hinoki.candles(true);
            Hinoki.maku(0, full ? 44 : 26);
            sound("yasha.kuri.maku", 0.9F, 1);
            dan(1);
            hi = 16;
            if (mine()) FxScreen.flash(0xFFD8A0, 0.18F, 6);
        });
        c.after(name, () -> {
            sound("yasha.kuri.ki_oo", 1.1F, 1);
            if (mine()) Daiji.show(who.role().title().getString(), I18n.get("yasha.ninkai." + who.role().id + ".yomi"), IRO, null);
        });
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null) return;
        Vec3 h = who.home(), f = forward(), r = new Vec3(-f.z, 0, f.x);
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(1, 12, () -> at(0, 1.4, 0), 0.85F).gaze(who.role().arrivalTicks(full) - 8, 10, null, 0);
        if (full) {
            // 床すれすれ。暗がりの奥から、摺り足だけが来る
            l.cut(52).from(CutList.at(h.add(f.scale(1.9)).add(r.scale(-0.9)).add(0, 0.24, 0))).to(CutList.at(h.add(f.scale(1.5)).add(r.scale(-0.8)).add(0, 0.30, 0))).look(() -> at(0, 0.35, 0)).lookTo(() -> at(0, 0.7, 0)).fov(-0.10F, -0.02F).roll(-3, 0).ease(CutList::linear).free();
            // 横から。頭巾の垂れと、指先の糸
            l.cut(ki - 52).from(() -> at(-3.0, 1.35, 1.0)).to(() -> at(-2.5, 1.35, 1.4)).look(() -> at(0, 1.35, 0.1)).fov(-0.10F, -0.18F).ease(CutList::linear).free();
            // 一打。挑む者の肩ごしに、灯が奥へ走り、幕が開く
            l.cut(46).from(l.me(1.6, 1.0, -3.6)).to(l.me(1.2, 1.7, -4.6)).look(() -> Hinoki.at(0, 1.6, 4)).fov(0.10F, 0.18F).roll(2, 0).free();
            // 仰ぐ。両手を上げた黒衣と、その上に吊られた二体
            l.cut(who.role().arrivalTicks(true) - 14 - ki - 46).from(() -> at(1.5, 0.5, 3.5)).to(() -> at(1.2, 0.6, 3.2)).look(() -> at(0, 2.2, 0)).lookTo(() -> at(0, 1.5, 0)).fov(0.10F, 0.0F).roll(-4, -1).free();
        } else l.cut(52).from(() -> at(-1.8, 0.6, 4.4)).to(() -> at(-1.5, 0.9, 4.0)).look(() -> at(0, 1.5, 0)).fov(0.06F, 0.02F).free();
        l.out(12).play();
    }

    /** 拍子木の一打。白い線が輪になって走る */
    static void uchi(FxContext c, Vec3 at, float k) {
        FxStyle s = FxStyle.tile("fude", "noise").ramp(KIN).glow(0.9F).bloom(0.7F).uvA(6, 1).uvB(5, 1).edge(0, 0.3F).soft(0);
        c.draw(12, (d, t, a) -> d.at(at).faceCamera().rotX(90).ring(s.erode(0.05F + 0.95F * t * t).alpha(1 - t), 2.6F * k * CoreCurve.out(t) * 0.90F, 2.6F * k * CoreCurve.out(t)));
        c.draw(5, (d, t, a) -> d.billboard(FxStyle.flare().ramp(KIN).glow(1).bloom(1).soft(0).alpha(1 - t), at, 1.1F * k, 20));
        c.light(7, 0xFFE0A0, 1.4F * k, 7);
    }

    // ------------------------------------------------------------ 段の変わり目

    private void shift(int to, int late) {
        FxContext c = fx(who.position(), UP);
        int kaeru = to == 2 ? 60 : 42;
        c.after(Math.max(1, kaeru - late), () -> {
            dan(to);
            sound("yasha.kuri.kaki", 1.2F, to == 2 ? 1 : 0.86F);
            uchi(c, at(0, 1.4, 0.5), 1.2F);
            if (mine()) FxScreen.shake(0.35F, 7, who.position(), 26);
            kyoku(to == 2 ? 20 : 34);
        });
        if (to >= 3) {
            // 頭巾の垂れが跳ね上がる。糸が一斉に張る
            c.after(Math.max(1, 40 - late), () -> {
                if (mine()) {
                    Sakuga.arm(5);
                    Sakuga.hold(2, 0.04F);
                    c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 4, 0x18060A, 0xFFD8C0));
                }
                haritsumeru(c);
            });
        }
        mau();
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 10, () -> at(0, 1.5, 0), 0.8F).gaze(who.role().shiftTicks(to) - 14, 10, null, 0);
        if (to == 2) {
            l.cut(44).from(() -> at(1.7, 1.1, 2.4)).to(() -> at(1.3, 1.25, 2.0)).look(() -> at(0, 1.45, 0)).fov(-0.06F, -0.14F).roll(3, 0).free();
            l.cut(30).from(() -> at(-2.6, 0.9, 6.2)).to(() -> at(-2.2, 1.4, 7.0)).look(() -> Hinoki.at(0, 2.2, 8)).fov(0.10F, 0.16F).roll(-2, 0).free();
        } else {
            // 背から仰ぐ。天を見上げる黒衣
            l.cut(38).from(() -> at(-1.3, 0.45, 2.7)).to(() -> at(-1.0, 0.6, 2.3)).look(() -> at(0, 1.7, 0)).fov(0.02F, -0.10F).roll(-5, -2).free();
            // 初めて見せる目元
            l.cut(34).from(() -> at(0.45, 1.62, 1.35)).to(() -> at(0.35, 1.62, 1.10)).look(() -> at(0, 1.60, 0)).fov(-0.26F, -0.32F).roll(2, 0).free();
            l.cut(36).from(() -> at(-3.2, 0.6, 5.0)).to(() -> at(-3.8, 1.2, 6.2)).look(() -> at(0, 2.0, -1)).lookTo(() -> at(0, 3.0, -1)).fov(0.06F, 0.18F).free();
        }
        l.out(10).play();
    }

    /** 舞台の端から端へ、赤い糸が次々に張られていく */
    private void haritsumeru(FxContext c) {
        sound("yasha.kuri.haru", 1.2F, 1);
        Vec3[][] l = new Vec3[14][];
        for (int i = 0; i < l.length; i++) {
            double x = c.rand(-1, 1), y = c.rand(3.2F, 7.5F);
            l[i] = new Vec3[] {Hinoki.at(-14, y, x * 13), Hinoki.at(14, c.rand(3.0F, 7.5F), c.rand(-12, 12))};
        }
        for (int i = 0; i < l.length; i++) {
            Vec3[] v = l[i];
            c.draw(2 + i, 70, (d, t, a) -> {
                float run = CoreCurve.clamp(a / 3F), gone = CoreCurve.clamp((a - 40) / 28F), hot = (float) Math.exp(-a * 0.18);
                Vec3 z = v[0].lerp(v[1], run);
                Ito.haru(d, Ito.NIJIMI.alpha(0.8F * hot), v[0], z, 0, 0.12 * hot, 0.07F);
                Ito.haru(d, Ito.TERU.alpha((0.35F + 0.65F * hot) * (1 - gone)), v[0], z, 0, 0.12 * hot, 0.012F);
            });
            if (i % 3 == 0) c.after(2 + i, () -> NkSounds.play(c.level, v[0].lerp(v[1], 0.5), "yasha.kuri.hajiku", 0.6F, 0.8F + 0.12F * c.rand(0, 4)));
        }
    }

    // ------------------------------------------------------------ 芸

    @Override
    protected void move(int m, int late) {
        if (kari) {
            kari = false;
            dan(Math.max(1, phase));
            Hinoki.hashiruClear();
        }
        if (te != null && m != KuriWaza.TEN) te.kaeru();
        if (hi < 16 && m != KuriShibai.ICHI && scene == Scene.FIGHT) {
            tomosu(1);
            Hinoki.candles(true);
        }
        switch (m) {
            case KuriShibai.ICHI -> shizuka();
            case KuriWaza.AYATORI, KuriWaza.HAYA, KuriWaza.NARAKU -> KuriOugi.move(this, m, late);
            case KuriWaza.MAKU, KuriWaza.TEN -> KuriDaigi.move(this, m, late);
            default -> { }
        }
    }

    /** 灯が奥から順に消えて、赤い一本だけが残る */
    private void shizuka() {
        karisora(YAMIYO, 34, 0.12F, 0.09F, 0.13F);
        kesu(2);
        if (mine()) FxScreen.vignette(0x040206, 0.55F, 260, 40);
    }

    // ------------------------------------------------------------ 別れ

    /** 糸を巻き取り、灯をひとつずつ消し、定式幕の向こうへ */
    private void farewell(FxContext c, int late) {
        Kyoku.stop(30);
        c.after(Math.max(1, 58 - late), () -> {
            if (mine()) Kyoku.once("yasha.kuri.kyoku.wakare", 0.7F);
            sora(SHIRAMU, 90);
            Hinoki.tone(0.62F, 0.56F, 0.60F);
        });
        c.after(Math.max(1, 60 - late), () -> maku(c));
        c.after(Math.max(1, 96 - late), () -> kesu(5));
        c.after(Math.max(1, 172 - late), () -> {
            Hinoki.maku(1, 40);
            sound("yasha.kuri.maku", 0.9F, 0.94F);
        });
        c.after(Math.max(1, 186 - late), () -> {
            sound("yasha.kuri.ki_oo", 1, 1);
            uchi(c, at(0, 1.4, 0.4), 0.8F);
            if (!mine()) return;
            Hokuto.kindle(who.star());
            c.after(14, () -> Sakuga.sound("yasha.hoshi", 1));
        });
        if (late < 4) c.after(20, this::wakare);
    }

    /** 床に散った糸が、巻き取られていく */
    private void maku(FxContext c) {
        for (int i = 0; i < 9; i++) {
            Vec3 at = Hinoki.at(c.rand(-9, 9), 0.05, c.rand(-6, 9)), to = Hinoki.at(c.rand(-9, 9), 0.05, c.rand(-6, 9));
            float curl = c.rand(0.4F, 1.2F);
            c.draw(3 * i, 70, (d, t, a) -> {
                Vec3 te = Ito.hone(who, "hand_r", d.partial());
                float hiku = CoreCurve.smooth(a / 60F), in = CoreCurve.clamp(a / 6F);
                Vec3 s = at.lerp(te, hiku), z = to.lerp(te, Math.min(1, hiku * 0.55F));
                Ito.haru(d, Ito.HOSO.alpha(in * (1 - t * t)), te, s, 0.25 * (1 - hiku), 0.02, 0.009F);
                Ito.haru(d, Ito.HOSO.alpha(0.8F * in * (1 - CoreCurve.clamp(hiku * 1.6F))), s, z, 0, curl * (1 - hiku) * 0.4, 0.009F);
            });
        }
    }

    private void wakare() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!alive() || !mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 14, () -> at(0, 1.3, 0), 0.7F).gaze(44, 14, null, 0);
        l.cut(46).from(() -> at(-2.6, 0.5, 2.9)).to(() -> at(-2.3, 0.7, 2.6)).look(() -> at(0, 1.0, 0)).fov(0.0F, -0.06F).roll(-2, 0).free();
        l.cut(52).from(() -> at(0.8, 1.5, 1.8)).to(() -> at(0.62, 1.52, 1.55)).look(() -> at(0, 1.48, 0)).fov(-0.18F, -0.24F).free();
        // 引いて。灯がひとつずつ消えていく舞台と、小さな黒衣
        l.cut(66).from(() -> Hinoki.at(-3.5, 1.4, -11)).to(() -> Hinoki.at(-3.0, 2.2, -13)).look(() -> at(0, 1.3, 0)).fov(0.04F, 0.14F).ease(CutList::linear).free();
        l.out(14).play();
    }
}
