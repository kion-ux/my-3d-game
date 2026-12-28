package dev.kiso.ninkai.client.yasha.daishou;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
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
import dev.kiso.ninkai.util.NkId;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.Yasha.Scene;
import dev.kiso.ninkai.entity.yasha.daishou.DaiShibai;
import dev.kiso.ninkai.entity.yasha.daishou.Hyoushi;
import dev.kiso.ninkai.entity.yasha.daishou.Tsurigane;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 大鐘坊の舞台。夕焼けの境内、灯の入る宵、雪の除夜、そして初日の出。太鼓は曲ではなく、戦いの拍そのもの */
public final class DaiButai extends Butai {
    static final FxRamp TSUCHI = FxRamp.stops(0F, 0x241A14, 0.35F, 0x6A5744, 0.7F, 0xA89070, 1F, 0xE0CDA8), DOU = FxRamp.stops(0F, 0x120E08, 0.3F, 0x4A3A1C, 0.6F, 0x8A6E34, 0.85F, 0xD8B468, 1F, 0xFFF0C0),
        HIKU = FxRamp.stops(0F, 0x3A1404, 0.35F, 0xA8480E, 0.7F, 0xF2963A, 1F, 0xFFE9B4), TAKA = FxRamp.stops(0F, 0x16283A, 0.35F, 0x4E7E94, 0.7F, 0xB0DCE4, 1F, 0xFAFFFF), YAMI = FxRamp.stops(0F, 0x050304, 1F, 0x0C0806),
        TETSU = FxRamp.stops(0F, 0x0C0D10, 0.4F, 0x2A2C32, 0.75F, 0x5A5C64, 1F, 0xA4A6AE);
    private static final FxStyle MAKU = FxStyle.tile("smoke", "noise").ramp(TSUCHI).glow(0).bloom(0).lit(0.8F).uvA(14, 1).uvB(9, 1).edge(0, 0.34F).soft(0), FUCHI = FxStyle.tile("fude", "noise").ramp(HIKU).glow(0.45F).bloom(0.4F).uvA(9, 1).uvB(11, 1).edge(0, 0.3F).soft(0),
        OBI = FxStyle.tile("fude", "noise").ramp(TAKA).glow(0.40F).bloom(0.4F).uvA(8, 1).uvB(13, 1).edge(0, 0.30F).soft(0), USU = FxStyle.tile("flow", "noise").ramp(TAKA).glow(0.25F).bloom(0.2F).uvA(10, 1).uvB(7, 1).edge(0, 0.45F).soft(0);
    /** 鐘の内側の鋳肌 */
    private static final FxStyle HADA = FxStyle.tile("noise", "noise").heat(3.4F).ramp(FxRamp.stops(0F, 0x140B06, 0.15F, 0x2E1B0E, 0.4F, 0x663E1C, 0.7F, 0xAC7234, 1F, 0xE8AE5E)).glow(0.35F).bloom(0).lit(0).uvA(5, 2).uvB(3, 1.4F).solid(true);
    private static final FxStyle KAGE = FxStyle.tile("noise").ramp(YAMI).glow(0).bloom(0).edge(0, 0.25F).soft(0), KUSARI = FxStyle.tile("noise").ramp(TETSU).glow(0).bloom(0).lit(1).solid(true), HEN = FxStyle.tile("water", "noise").ramp(DOU).glow(0.05F).bloom(0).lit(0.9F).uvA(0.8F, 0.8F).uvB(2, 2).solid(true);
    private static final SkyTone YUU = SkyTone.of(0x2C2244, 0xB2583E, 0xFFBC66).cloud(0.55F, 0x442434, 0xFFAE68).streak(0xFFD08A, 0.10F).glow(0xFFDC9A, 0.95F).land(0xFFCC98, 0.34F, 0.98F).haze(0.30F);
    private static final SkyTone YOI = SkyTone.of(0x100D26, 0x382A56, 0xB8604A).cloud(0.45F, 0x181330, 0x8E5E70).stars(0.40F).streak(0xC87A6A, 0.06F).glow(0xFF9A5C, 0.35F).land(0xBCA8CC, 0.42F, 0.90F).haze(0.30F);
    private static final SkyTone JOYA = SkyTone.of(0x060814, 0x121C36, 0x2E4064).cloud(0.60F, 0x0B1020, 0x6074A0).stars(0.30F).glow(0xDCE8FF, 0.55F).land(0xAEC0E4, 0.46F, 0.88F).haze(0.36F);
    /** 最後の一打の前。雪も止む */
    private static final SkyTone SEI = SkyTone.of(0x020309, 0x070C1C, 0x18243E).cloud(0.10F, 0x05070F, 0x30405E).stars(1F).glow(0xDCE8FF, 0.45F).land(0x9CB0DC, 0.52F, 0.80F).haze(0.20F);
    private static final SkyTone HATSU = SkyTone.of(0x34588C, 0xC68E98, 0xFFC884).cloud(0.34F, 0xA07C90, 0xFFF2CC).streak(0xFFF4D0, 0.14F).glow(0xFFE2A0, 0.72F).land(0xFFE8C8, 0.30F, 1.02F).haze(0.40F);

    /** 独楽鐘: 夕焼けが渦を巻く */
    private static final SkyTone TSUMUJI = SkyTone.of(0x241A34, 0x9A4A34, 0xF2A850).cloud(0.85F, 0x3A1E2A, 0xFFB068).swirl(0.95F).streak(0xFFD08A, 0.30F).glow(0xFFDC9A, 0.70F).land(0xF0B888, 0.40F, 0.90F).haze(0.34F);
    /** 木霊呑み: 音も色も、口へ吸われて薄くなる */
    private static final SkyTone KODAMA = SkyTone.of(0x15161E, 0x5A4A40, 0xC8A468).cloud(0.70F, 0x241C20, 0xD8AC74).swirl(0.60F).glow(0xF0D8A0, 0.60F).streak(0x8A6A4A, 0.35F).land(0xC8B088, 0.50F, 0.78F).dim(0.18F).haze(0.40F);
    /** 地太鼓: 太鼓の皮のように張った、赤い空 */
    private static final SkyTone JIDAI = SkyTone.of(0x1C0A14, 0x7A2A22, 0xF08A48).cloud(0.72F, 0x2A1018, 0xF08A54).streak(0xFFC080, 0.25F).glow(0xFFC888, 0.85F).land(0xE8A880, 0.44F, 0.86F).haze(0.34F);
    /** 北斗七重塔: 暮れ切った、星だけの空 */
    private static final SkyTone NANAE = SkyTone.of(0x03050F, 0x0A1430, 0x2A3A68).cloud(0.18F, 0x070A18, 0x5A78B8).stars(1F).streak(0x8FB0FF, 0.10F).glow(0xBCD4FF, 0.55F).land(0xA8BCEC, 0.50F, 0.84F).haze(0.24F);
    static final Vec3 UE = UP;
    /** 大鐘坊の色: 朽葉・燭・煤 */
    static final Sakuga.Iro IRO = new Sakuga.Iro(0xB8782A, 0xFFE8B8, 0x1C1008);

    @Nullable private Sky sky;
    @Nullable private Glow rim, face, kaneGlow;
    @Nullable private FxNode chain, slit;
    private int age, lit, count;
    private long last = -1;
    private boolean fallen, kari;

    DaiButai(Yasha who) {
        super(who);
    }

    // ---- 奥義の絵（同じ組の KomaganeFx など）が使う道具

    @Override
    protected Vec3 at(double right, double up, double fwd) {
        return super.at(right, up, fwd);
    }

    @Override
    protected boolean mine() {
        return super.mine();
    }

    @Override
    protected FxContext fx(Vec3 at, Vec3 dir) {
        return super.fx(at, dir);
    }

    @Override
    protected void sound(String id, float volume, float pitch) {
        super.sound(id, volume, pitch);
    }

    @Override
    protected Sakuga.Iro iro() {
        return IRO;
    }

    /** 山が踏み切る。石畳が跳ねる */
    @Override
    protected void kick(FxContext c, Vec3 at, float k) {
        super.kick(c, at, 1.6F * k);
        Ishidatami.beat(at, 1.6F * k);
        FxScreen.shake(0.3F * k, 5, at, 14);
    }

    int now() {
        return move;
    }

    static float koma() {
        return partial();
    }

    int dan() {
        return phase;
    }

    /** この奥義の間だけの空。芸が変われば、段の空へ戻る */
    void karisora(SkyTone t, int in) {
        sora(t, in);
        kari = true;
    }

    /** 相手のいる向き。いなければ体の向き */
    Vec3 toward() {
        Vec3 d = who.foe() == null ? forward() : who.foe().position().subtract(who.position()).multiply(1, 0, 1);
        return d.lengthSqr() < 0.04 ? forward() : d.normalize();
    }

    static void register() {
        KomaganeFx.register();
        KodamaFx.register();
        JidaiFx.register();
        NanaeFx.register();
        FxRegistry.register("yasha/dai/gaeshi", DaiButai::gaeshi);
        FxRegistry.register("yasha/dai/wa", c -> {
            boolean high = c.param(0, 0) > 0.5F;
            float reach = c.param(1, 17), power = c.param(2, 1);
            DaiButai b = of(c);
            boolean ware = b != null && b.hibi() > 0;
            NkSounds.play(c.level, c.pos.add(0, 1.4, 0), "yasha.dai.tsuku" + (ware ? "_ware" : "") + (high ? "_ue" : ""), Math.min(1, 0.55F + 0.5F * power) * (reach < 10 ? 0.6F : 1), 1, 0);
            wa(c, high, reach, Math.max(0.55F, power));
        });
        FxRegistry.register("yasha/dai/utsu", DaiButai::utsu);
        FxRegistry.register("yasha/dai/kaesu", DaiButai::kaesu);
        FxRegistry.register("yasha/dai/kage", DaiButai::kage);
        FxRegistry.register("yasha/dai/ochiru", c -> ochiru(c, c.param(0, 2)));
        FxRegistry.register("yasha/dai/uchi", c -> {
            NkSounds.play(c.level, c.pos.add(0, 1.4, 0), "yasha.dai.uchi", 1, 1);
            DaiButai b = of(c);
            if (b != null && b.inside()) {
                FxScreen.shake(0.75F, 9);
                FxScreen.flash(0xE8A850, 0.22F, 5);
                FxScreen.wave(0.5F, 3, 10);
            }
            hoop(c, c.pos.add(0, 1.2, 0), DOU, 1.2F, 3.0F, 12);
        });
        FxRegistry.register("yasha/dai/hajikeru", DaiButai::hajikeru);
        FxRegistry.register("yasha/dai/saigo", DaiButai::saigo);
        FxRegistry.register("yasha/dai/wareru", DaiButai::wareru);
        FxRegistry.register("yasha/dai/kodou", c -> {
            FxGround g = c.ground(3);
            c.draw(9, (d, t, a) -> d.groundRing(FUCHI.erode(0.2F + 0.8F * t).alpha(0.8F * (1 - t)), c.pos, 1.5F * CoreCurve.out(t), 1.5F * CoreCurve.out(t) + 0.16F, 0.03F, g));
        });
        FxRegistry.register("yasha/dai/hibiki", c -> {
            float r = c.param(0, 5);
            boolean two = c.param(1, 0) > 0.5F;
            FxGround g = c.ground(Mth.ceil(r) + 1);
            int life = Math.round(r / 0.8F) + 4;
            c.draw(life, (d, t, a) -> {
                float q = Math.min(r, a * 0.8F), gone = CoreCurve.clamp((a - r / 0.8F) / 4F);
                d.groundRing(MAKU.erode(0.12F + 0.55F * t).alpha(1 - gone), c.pos, Math.max(0, q - 1.1F), q, 0.55F * (1 - 0.4F * t), g);
                d.groundRing((two ? OBI : FUCHI).erode(0.05F + 0.6F * t).alpha(1 - gone), c.pos, Math.max(0, q - 0.22F), q + 0.05F, 0.10F, g);
            });
            c.emit(FxStyle.spark().ramp(TSUCHI)).matte().at(c.pos.add(0, 0.1, 0)).ring(r * 0.4F, 0.6F).upward(34).speed(0.10F, 0.30F).gravity(0.026F).drag(0.95F).life(12, 26).size(0.03F, 0.08F).burst(two ? 60 : 36);
            FxScreen.shake(two ? 0.4F : 0.28F, 6, c.pos, 16);
        });
    }

    @Nullable
    static DaiButai of(FxContext c) {
        return YashaClient.stage(c.entity()) instanceof DaiButai b ? b : null;
    }

    @Nullable
    Tsurigane kane() {
        return Tsurigane.of(who);
    }

    /** 鐘と、見ている目との間 */
    private Vec3 nearBell() {
        Tsurigane t = kane();
        Vec3 at = (t == null || t.hidden() ? feet() : t.sugata(0).at()).add(0, 1.6, 0), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), d = eye.subtract(at);
        return at.add(d.normalize().scale(Math.min(3.2, d.length() * 0.8))).add(0, 1.4, 0);
    }

    private int hibi() {
        Tsurigane t = kane();
        return t == null ? 0 : t.hibi();
    }

    private boolean inside() {
        Tsurigane t = kane();
        return t != null && TsuriganeRenderer.inside(t);
    }

    // ------------------------------------------------------------ 場面

    @Override
    protected void scene(Scene s, int late) {
        if (sky == null && s != Scene.FAREWELL && s != Scene.LEAVE) {
            sora(phase >= 3 ? JOYA : phase == 2 ? YOI : YUU, 50);
            rim = Stage.shine(() -> feet().add(forward().scale(-3.0)).add(-1.8, 5.6, 0), 9.5F, 0xFFC890, 0.50F, 20, -1, 30).shade(0.05F);
            face = Stage.shine(() -> feet().add(forward().scale(3.8)).add(1.8, 3.4, 0), 9.5F, 0xFFDCB8, 0.62F, 20, -1, 30).shade(0);
            // 鐘は暗い銅。いつも見ている側から、少しだけ照らす
            kaneGlow = Stage.shine(this::nearBell, 7.5F, 0xF2D2A0, 0.70F, 20, -1, 30).shade(0);
        }
        FxContext c = fx(who.home(), UP);
        switch (s) {
            case BURN -> burn(late);
            case ARRIVAL -> {
                if (late < 4) arrive();
                else Ishidatami.open(who.home());
            }
            case BOW, FIGHT -> {
                Ishidatami.open(who.home());
                ha();
                kyoku(s == Scene.BOW ? 80 : 30);
            }
            case SHIFT -> shift(who.phase(), late);
            case FAREWELL -> {
                Kyoku.stop(30);
                c.after(Math.max(1, 66 - late), () -> {
                    if (mine()) Kyoku.once("yasha.dai.kyoku.wakare", 0.7F);
                });
                for (int k : new int[] {52, 128}) c.after(Math.max(1, k - late), () -> NkSounds.play(who.level(), who.home().add(-30, 6, k - 90), "yasha.dai.kane_ma", 1, 1));
                c.after(Math.max(1, 84 - late), () -> {
                    sora(HATSU, 70);
                    Ishidatami.tone(1.08F, 0.92F, 0.76F);
                    lit = 0;
                    Ishidatami.lamps(0);
                });
                c.after(Math.max(1, 172 - late), () -> {
                    Ishidatami.beat(who.position(), 2.4F);
                    if (!mine()) return;
                    Hokuto.kindle(who.star());
                    fx(who.position(), UP).after(18, () -> Sakuga.sound("yasha.hoshi", 1));
                });
                if (late < 4) c.after(20, this::wakare);
            }
            case LEAVE -> Kyoku.stop(30);
        }
    }

    @Override
    protected void phase(int n) {
        if (n == 2 && scene != Scene.SHIFT) yoi(8);
        if (n >= 3 && scene != Scene.SHIFT) joya();
    }

    @Override
    protected boolean obi() {
        return super.obi() && move != DaiShibai.SAIGO;
    }

    /** 鐘の中では、腕しか動かせない */
    @Override
    protected boolean binds() {
        return inside();
    }

    @Override
    protected void close() {
        Kyoku.breath(() -> 1);
        Ishidatami.shut();
        if (sky != null) sky.end();
        if (rim != null) rim.end();
        if (face != null) face.end();
        if (kaneGlow != null) kaneGlow.end();
        if (chain != null) chain.kill();
        if (slit != null) slit.kill();
    }

    private void sora(SkyTone t, int in) {
        if (sky != null) sky.end();
        Vec3 h = who.home();
        sky = Stage.sky(h.add(0, 8, 0), 120, t, in, -1, 70).glowAt(() -> t == JOYA || t == SEI ? h.add(-20, 60, -34) : h.add(64, t == HATSU ? 13 : 15, -24));
    }

    private void yoi(int lamps) {
        sora(YOI, 40);
        Ishidatami.tone(0.60F, 0.55F, 0.70F);
        lit = lamps;
        Ishidatami.lamps(lamps);
    }

    private void joya() {
        sora(JOYA, 30);
        Ishidatami.tone(0.50F, 0.57F, 0.76F);
        Ishidatami.snow(true);
        lit = 8;
        Ishidatami.lamps(8);
    }

    // ------------------------------------------------------------ 拍

    @Override
    protected void tick() {
        age++;
        Tsurigane t = kane();
        Vec3 ride = t == null ? null : t.rider(0);
        if (ride != null) {
            who.setPos(ride);
            who.setDeltaMovement(Vec3.ZERO);
        }
        if (chain == null || !chain.alive()) chain = kusari();
        if (inside()) {
            if (age % 6 == 0) FxScreen.vignette(0x050302, 0.55F, 9, 8);
            if (slit == null || !slit.alive()) slit = sukima();
        } else if (slit != null) {
            slit.kill();
            slit = null;
        }
        if (scene == Scene.FIGHT || scene == Scene.BOW || scene == Scene.SHIFT) hyoushi();
    }

    private static void drum(String id, float v, float pitch) {
        if (v > 0.02F) Kyoku.hit("yasha.dai." + id, v, pitch);
    }

    /** 太鼓を打つ。拍の頭は大太鼓、裏は小太鼓と縁。落ち葉も石も、ここで跳ねる */
    private void hyoushi() {
        long now = who.level().getGameTime();
        if (now == last) return;
        last = now;
        boolean near = mine();
        if (move == DaiShibai.SAIGO) {
            // 四つ鳴らして、消える。あとは自分で数える
            long d = now - Hyoushi.next(who.moveAt(), Hyoushi.SAIGO, 84);
            if (d >= 0 && d % Hyoushi.SAIGO == 0 && d / Hyoushi.SAIGO < DaiShibai.NARU) {
                if (near) drum("taiko", 1, 1);
                Ishidatami.beat(who.position(), 1.5F);
            }
            return;
        }
        int p = Hyoushi.period(who), i = Hyoushi.in(now, p), h = p / 2, q = p / 4;
        long bar = Math.floorDiv(now, (long) p) % 4;
        boolean open = move == DaiShibai.HIRAKU, calm = scene != Scene.FIGHT;
        if (i == 0) {
            count++;
            Ishidatami.beat(who.position(), calm ? 0.8F : open ? 0.6F : 1 + 0.12F * phase);
            if (scene == Scene.SHIFT && phase == 2 || phase == 2 && lit < 8) Ishidatami.lamps(++lit);
        }
        if (!near || move == DaiShibai.TOJI && !inside() && i != 0) return;
        if (i == 0) drum("taiko", calm ? 0.55F : open ? 0.45F : 0.86F, 1);
        else if (calm) return;
        else if (i == h) drum(open || phase == 1 ? "fuchi" : "taiko_ko", phase == 1 ? 0.34F : 0.52F, 1);
        else if (open) return;
        else if (i == h + q && (bar == 3 || phase >= 3)) drum("taiko_ko", bar == 3 ? 0.5F : 0.30F, 1.12F);
        else if (i == q && phase >= 2) drum("fuchi", phase >= 3 ? 0.34F : 0.22F, 1);
        else if (i == p - q / 2 && bar == 3 && phase >= 2) drum("taiko_ko", 0.42F, 1.2F);
    }

    private void kyoku(int in) {
        if (!mine()) return;
        Kyoku.breath(() -> move == DaiShibai.SAIGO ? 0 : inside() || move == DaiShibai.KODAMA ? 0.35 : 1);
        Kyoku.play("yasha.dai.kyoku." + (phase >= 3 ? "joya" : phase == 2 ? "yoi" : "yuu"), 0.42F, in, 40, () -> alive() && mine() && scene != Scene.FAREWELL && scene != Scene.LEAVE);
    }

    /** 舞い落ちる物。銀杏、三の段からは雪 */
    private void ha() {
        if (fallen) return;
        fallen = true;
        FxContext c = fx(who.home(), UP);
        FxStyle leaf = FxStyle.texture(NkId.of("textures/yasha/keidai.png")).window(0, 0.5F, 0.25F, 0.75F).glow(0).bloom(0).lit(0.6F), yuki = FxStyle.texture(NkId.of("textures/yasha/keidai.png")).window(0, 0.75F, 0.125F, 0.875F).glow(0.1F).bloom(0).lit(0.4F);
        c.every(2, n -> {
            if (!alive() || !mine()) return;
            boolean snow = phase >= 3;
            if (scene == Scene.FAREWELL && n % 3 != 0) return;
            LocalPlayer p = Minecraft.getInstance().player;
            Vec3 at = (snow && p != null ? p.position() : who.home()).add(who.getRandom().nextGaussian() * 7, 6.5 + who.getRandom().nextDouble() * 3, who.getRandom().nextGaussian() * 7);
            if (snow) c.emit(yuki).at(at).box(7, 1, 7).dir(new Vec3(0.12, -1, 0.05), 12).speed(0.05F, 0.10F).turbulence(0.004F, 0.4F).life(80, 130).size(0.04F, 0.09F).dieOnHit().burst(5);
            else c.emit(leaf).at(at).dir(new Vec3(0.3, -1, 0.1), 25).speed(0.03F, 0.06F).turbulence(0.010F, 0.5F).drag(0.995F).life(130, 200).size(0.20F, 0.30F).tumble().spin(-4, 4).dieOnHit().burst(1);
        });
    }

    // ---- 果たし状が燃える

    private void burn(int late) {
        if (late > 6 || !(who.foe() instanceof net.minecraft.world.entity.player.Player by)) return;
        burnLetter(by);
        fx(who.position(), UP).after(26, () -> Ishidatami.open(who.home()));
    }

    // ---- 登場

    private void arrive() {
        boolean full = who.fullArrival();
        FxContext c = fx(who.position(), UP);
        int fall = full ? DaiShibai.OCHI : 14, up = full ? DaiShibai.AGE : 26, name = up + (full ? 48 : 26);
        Ishidatami.open(who.home());
        ha();
        FxGround g = c.ground(4);
        Vec3 h = who.position();
        // 影が先に落ちてくる。広く薄い影が、近づくほど濃く締まる
        c.draw(fall, (d, t, a) -> d.groundRing(KAGE.alpha(Math.min(1, a / 6F) * (0.30F + 0.55F * t * t)), h, 0, Mth.lerp(t * t, 3.2F, 1.15F), 0.12F, g));
        c.after(Math.max(1, fall - 12), () -> sound("yasha.dai.nageru", 0.7F, 0.7F));
        c.after(fall, () -> {
            sound("yasha.dai.ochiru", 1.3F, 0.94F);
            ochiru(c, 2.6F);
            Ishidatami.wave(h, false, 1.15F, 17);
            Ishidatami.beat(h, 3);
        });
        c.after(up, () -> sound("yasha.dai.kusari", 1, 0.8F));
        c.after(up + (full ? 44 : 26), () -> {
            sound("yasha.dai.shiko", 1, 1);
            Ishidatami.beat(who.position(), 2);
        });
        c.after(name, () -> {
            sound("yasha.dai.tsuku", 1, 1);
            Ishidatami.wave(who.position(), false, 0.6F, 17);
            if (mine()) Daiji.show(who.role().title().getString(), I18n.get("yasha.ninkai." + who.role().id + ".yomi"), IRO, null);
        });
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null) return;
        CutList l = CutList.of(p, JutsuRank.S);
        l.gaze(1, 12, () -> h.add(0, 1.4, 0), 0.85F).gaze(who.role().arrivalTicks(full) - 8, 10, null, 0);
        if (full) {
            Vec3 f = forward(), r = new Vec3(-f.z, 0, f.x);
            // 石畳すれすれ。葉だけの境内に、空から
            l.cut(42).from(CutList.at(h.add(f.scale(6.4)).add(r.scale(-1.6)).add(0, 2.9, 0))).to(CutList.at(h.add(f.scale(5.7)).add(r.scale(-1.4)).add(0, 0.80, 0))).look(CutList.at(h.add(0, 0.1, 0))).lookTo(CutList.at(h.add(0, 1.7, 0))).fov(0.02F, 0.06F).roll(-2, 0).ease(CutList::linear).free();
            // 挑む者の肩ごしに、黙っている鐘
            l.cut(34).from(l.me(1.0, 2.0, -3.4)).to(l.me(0.85, 1.9, -3.0)).look(CutList.at(h.add(0, 1.5, 0))).fov(-0.42F, -0.48F).ease(CutList::linear);
            // 縁が浮き、裸足が見える
            l.cut(30).from(CutList.at(h.add(f.scale(2.9)).add(r.scale(1.1)).add(0, 0.28, 0))).to(CutList.at(h.add(f.scale(2.7)).add(r.scale(0.9)).add(0, 0.34, 0))).look(CutList.at(h.add(0, 0.55, 0))).lookTo(CutList.at(h.add(0, 1.5, 0))).fov(-0.10F, 0F).roll(3, 0).free();
            // 仰ぐ。鐘を笠のように差し上げて、山が立っている
            l.cut(46).from(CutList.at(h.add(f.scale(4.6)).add(r.scale(-2.2)).add(0, 0.40, 0))).to(CutList.at(h.add(f.scale(5.2)).add(r.scale(-2.5)).add(0, 0.55, 0))).look(CutList.at(h.add(0, 2.3, 0))).lookTo(CutList.at(h.add(0, 2.9, 0))).fov(0.06F, 0.12F).roll(-4, -1).free();
        } else l.cut(64).from(() -> at(-2.0, 0.6, 5.6)).to(() -> at(-1.7, 0.8, 6.0)).look(CutList.at(h.add(0, 1.9, 0))).fov(0.06F, 0.10F).free();
        l.out(12).play();
    }

    // ---- 別れ

    /** 割れた鐘の間に座り、初めて静けさを聴く。日が昇り、最後に、挑んだ者の足音を聴く */
    private void wakare() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!alive() || !mine() || p == null) return;
        Vec3 h = who.position(), sun = new Vec3(64, 0, -24).normalize(), side = new Vec3(-sun.z, 0, sun.x);
        CutList l = CutList.of(p, JutsuRank.A);
        l.gaze(2, 14, () -> at(0, 1.3, 0), 0.7F).gaze(44, 14, null, 0);
        l.cut(42).from(() -> at(-3.3, 0.38, 3.4)).to(() -> at(-3.0, 0.5, 3.1)).look(() -> at(0, 1.25, 0.6)).fov(0.04F, 0F).roll(-2, 0).free();
        l.cut(40).from(() -> at(0.95, 1.25, 2.5)).to(() -> at(0.75, 1.35, 2.1)).look(() -> at(0, 1.45, 0)).fov(-0.16F, -0.22F).free();
        // 二人の背の向こうから、日が昇る
        l.cut(38).from(CutList.at(h.add(sun.scale(-6.2)).add(side.scale(0.9)).add(0, 0.7, 0))).to(CutList.at(h.add(sun.scale(-6.6)).add(side.scale(0.7)).add(0, 1.0, 0))).look(CutList.at(h.add(sun.scale(20)).add(0, 3.6, 0))).lookTo(CutList.at(h.add(sun.scale(20)).add(0, 4.4, 0))).fov(0.10F, 0.04F).ease(CutList::linear).free();
        l.cut(34).from(() -> at(-0.9, 1.05, 2.7)).to(() -> at(-0.75, 1.1, 2.35)).look(() -> at(0, 1.42, 0)).fov(-0.18F, -0.22F).free();
        l.out(14).play();
    }

    // ---- 段の変わり目

    private void shift(int to, int late) {
        FxContext c = fx(who.position(), UP);
        if (to == 2) {
            kyoku(30);
            for (int k : new int[] {20, 48}) c.after(Math.max(1, k - late), () -> {
                Ishidatami.wave(who.position(), false, 0.7F, 15);
                Ishidatami.beat(who.position(), 2.2F);
                if (k == 20) yoi(lit);
                if (mine()) FxScreen.shake(0.55F, 8, who.position(), 26);
            });
        } else c.after(Math.max(1, 28 - late), () -> {
            wari();
            joya();
            kyoku(40);
        });
        LocalPlayer p = Minecraft.getInstance().player;
        if (!mine() || p == null || late > 4) return;
        CutList l = CutList.of(p, JutsuRank.A);
        if (to == 2) {
            l.gaze(2, 10, () -> at(0, 2.2, 0), 0.8F).gaze(66, 10, null, 0);
            l.cut(44).from(() -> at(-3.4, 0.45, 3.6)).to(() -> at(-3.1, 0.6, 3.9)).look(() -> at(0, 1.5, 0)).fov(0.06F, 0.02F).roll(-3, 0).free();
            l.cut(30).from(() -> at(1.8, 2.9, 3.2)).to(() -> at(1.5, 2.8, 2.9)).look(() -> at(0, 2.35, 0)).fov(-0.10F, -0.18F).free();
        } else {
            l.gaze(2, 10, () -> at(0, 2.2, 0), 0.8F).gaze(92, 10, null, 0);
            // 額と鐘。のけぞり、割る
            l.cut(34).from(() -> at(3.6, 2.2, 1.5)).to(() -> at(3.2, 2.15, 1.2)).look(() -> at(0, 1.9, 0.6)).fov(-0.10F, -0.22F).roll(3, 0).free();
            // 引いて、雪
            l.cut(46).from(() -> at(-4.0, 0.7, 5.0)).to(() -> at(-4.4, 1.0, 5.6)).look(() -> at(0, 2.0, 0)).lookTo(() -> at(0, 2.6, 0)).fov(0.04F, 0.10F).free();
            l.cut(20).from(() -> at(-0.9, 2.55, 2.0)).to(() -> at(-0.75, 2.6, 1.8)).look(() -> at(0, 2.5, 0)).fov(-0.24F, -0.30F).free();
        }
        l.out(10).play();
    }

    /** 額で鐘を割った */
    private void wari() {
        Vec3 at = at(0, 1.5, 1.1);
        FxContext c = fx(at, forward());
        if (mine()) {
            Sakuga.arm(6);
            Sakuga.hold(3, 0.05F);
            FxScreen.shake(1.0F, 12, at, 26);
            FxScreen.flash(0xFFE8B0, 0.35F, 5);
            c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 3, 0x140C10, 0xFFE0A8));
        }
        c.emit(FxStyle.spark().ramp(DOU)).glow(0.8F).bloom(0.5F).at(at).sphere(0.4F).outward().speed(0.12F, 0.5F).gravity(0.02F).drag(0.93F).life(12, 30).size(0.02F, 0.05F).streak(1.8F).burst(70);
        c.light(8, 0xFFD080, 1.6F, 10);
        hoop(c, at, TAKA, 0.6F, 7, 16);
    }

    // ------------------------------------------------------------ 芸

    @Override
    protected void move(int m, int late) {
        if (kari) {
            kari = false;
            sora(phase >= 3 ? JOYA : phase == 2 ? YOI : YUU, 24);
        }
        if (m == DaiShibai.KOMA) {
            karisora(TSUMUJI, 16);
            KomaganeFx.begin(this, late);
        }
        if (m == DaiShibai.KODAMA) {
            karisora(KODAMA, 22);
            KodamaFx.begin(this, late);
        }
        if (m == DaiShibai.JIDAI) {
            karisora(JIDAI, 18);
            JidaiFx.begin(this, late);
        }
        if (m == DaiShibai.NANAE) karisora(NANAE, 16);
        if (m == DaiShibai.SAIGO) shizuka();
        else if (m == 0 && phase >= 3 && scene == Scene.FIGHT && sky != null) {
            Ishidatami.lamps(8);
            Ishidatami.snow(true);
        }
    }

    /** 灯がひとつずつ消え、雪が止み、太鼓だけになる */
    private void shizuka() {
        sora(SEI, 40);
        Ishidatami.tone(0.34F, 0.40F, 0.58F);
        FxContext c = fx(who.position(), UP);
        for (int i = 0; i < 7; i++) {
            int k = i;
            c.after(14 + 7 * i, () -> {
                if (move == DaiShibai.SAIGO) Ishidatami.lamps(7 - k);
            });
        }
        if (mine()) FxScreen.vignette(0x04050C, 0.55F, 230, 40);
    }

    // ---- 絵

    /** 鐘の輪。低い輪は石を持ち上げて土煙と橙の縁、高い輪は頭の高さの月白の帯 */
    private static void wa(FxContext c, boolean high, float reach, float k) {
        Vec3 at = c.pos;
        FxGround g = c.ground(Mth.ceil(reach) + 1);
        float v = (float) DaiShibai.HAYASA;
        int life = Math.round(reach / v) + 5;
        Ishidatami.wave(at, high, k, reach);
        FxScreen.shake(0.34F * k, 5, at, 16);
        c.light(9, high ? 0xBFE8F0 : 0xFFB868, 1.3F * k, 9);
        if (high) {
            c.draw(life, (d, t, a) -> {
                float r = a * v, gone = CoreCurve.clamp((r - reach + 2.5F) / 2.5F), in = Math.min(1, a / 2F);
                if (r < 0.3F) return;
                d.at(at.add(0, 1.62, 0));
                band(d, OBI.erode(0.04F + 0.7F * gone).alpha(in * (1 - gone)), r, 0.12F, 0.46F);
                band(d, USU.erode(0.20F + 0.6F * gone).alpha(0.55F * in * (1 - gone)), r - 0.55F, 0.0F, 0.72F);
                d.ring(OBI.erode(0.10F + 0.7F * gone).alpha(0.9F * in * (1 - gone)), Math.max(0, r - 0.34F), r + 0.04F);
                // 石の上に、通る場所の薄い影
                d.groundRing(KAGE.alpha(0.30F * (1 - gone)), at, Math.max(0, r - 0.5F), r + 0.1F, 0.12F, g);
            });
            return;
        }
        c.draw(life, (d, t, a) -> {
            float r = a * v, gone = CoreCurve.clamp((r - reach + 2.5F) / 2.5F), in = Math.min(1, a / 2F);
            if (r < 0.2F) return;
            d.at(at.add(0, 0.05, 0));
            band(d, MAKU.erode(0.22F + 0.6F * gone).alpha(0.85F * in * (1 - gone)), r - 0.12F, 0, 0.62F * k);
            d.groundRing(FUCHI.erode(0.05F + 0.7F * gone).alpha(in * (1 - gone)), at, Math.max(0, r - 0.26F), r + 0.12F, 0.52F * k, g);
        });
        for (int i = 1; i < life - 3; i += 3) {
            float r = i * v;
            c.after(i, () -> c.emit(FxStyle.spark().ramp(TSUCHI)).matte().at(at.add(0, 0.25, 0)).ring(r, 0.25F).upward(28).speed(0.05F, 0.17F).gravity(0.022F).drag(0.95F).life(8, 16).size(0.025F, 0.065F).burst(Math.min(26, 5 + (int) (r * 1.8F))));
        }
    }

    /** 立った帯の輪 */
    private static void band(dev.kiso.ninkai.client.fx.FxDraw d, FxStyle s, float r, float y0, float y1) {
        if (r > 0.1F) d.lathe(s, 84, 1, (u, w, o) -> o.set(r + 0.10F * w, y0 + (y1 - y0) * w, 1, 0.55F + 0.45F * w));
    }

    /** 宙で開く輪（衝撃） */
    static void hoop(FxContext c, Vec3 at, FxRamp ramp, float from, float to, int life) {
        FxStyle s = FxStyle.tile("fude", "noise").ramp(ramp).glow(0.5F).bloom(0.4F).uvA(6, 1).uvB(5, 1).edge(0, 0.3F).soft(0);
        c.draw(life, (d, t, a) -> {
            float r = Mth.lerp(CoreCurve.out(t), from, to);
            d.at(at).faceCamera().rotX(90).ring(s.erode(0.1F + 0.9F * t * t).alpha(1 - t * t), r * 0.86F, r);
        });
    }

    /** 返しの前触れ。石頭は額が光り、鐘ばたきは頭の高さに月白の輪、腹鼓は足元に橙の輪が、六 tick かけてすぼむ */
    private static void gaeshi(FxContext c) {
        DaiButai b = of(c);
        if (b == null) return;
        int n = Math.round(c.param(0, DaiShibai.ISHI));
        NkSounds.play(c.level, c.pos.add(0, 2, 0), "yasha.dai.fuchi", 1, n == DaiShibai.HATAKU ? 1.5F : n == DaiShibai.HARA ? 0.8F : 1.15F);
        if (n == DaiShibai.ISHI) {
            FxStyle star = FxStyle.flare().ramp(HIKU).glow(1).bloom(0.9F).soft(0);
            c.draw(3, 11, (d, t, a) -> {
                d.billboard(star.alpha(1 - t * t), b.at(0, 2.42, 0.18), 0.55F + 0.9F * Mth.sin(t * Mth.PI), 20 + a * 7);
            });
            c.after(11, () -> {
                Vec3 at = b.at(0, 1.2, 1.7);
                NkSounds.play(c.level, at, "yasha.dai.nibui", 1.2F, 0.8F);
                hoop(c, at, HIKU, 0.3F, 2.8F, 9);
                c.emit("smoke_billow").ramp(TSUCHI).matte().at(b.at(0, 0.15, 1.7)).ring(0.5F, 0.3F).outward().speed(0.10F, 0.26F).drag(0.88F).life(12, 24).size(0.22F, 0.55F).burst(14);
                FxScreen.shake(0.4F, 6, at, 12);
            });
            return;
        }
        boolean high = n == DaiShibai.HATAKU;
        FxGround g = c.ground(5);
        c.draw(11, (d, t, a) -> {
            Vec3 at = b.feet();
            float r = Mth.lerp(t * t, 4.6F, high ? 3.7F : 1.4F), in = Math.min(1, a / 2F);
            if (high) {
                d.at(at.add(0, 1.62, 0));
                band(d, OBI.erode(0.12F).alpha(0.9F * in), r, 0.05F, 0.22F);
            } else d.groundRing(FUCHI.erode(0.06F).alpha(in), at, r, r + 0.22F, 0.10F, g);
        });
        if (!high) {
            for (int k : new int[] {10, 19}) c.after(k, () -> hoop(c, b.at(0, 1.6, 0.8), HIKU, 0.4F, 2.2F, 8));
            return;
        }
        // 背の鐘が描く、太い輪
        FxStyle s = FxStyle.tile("fude", "noise").ramp(DOU).glow(0.25F).bloom(0.2F).uvA(2, 1).uvB(5, 1).edge(0.10F, 0.25F).soft(0);
        c.draw(10, 14, (d, t, a) -> {
            float yaw = -b.who.yBodyRot, turn = 400 * CoreCurve.out(Math.min(1, a / 9F));
            d.at(b.feet().add(0, 1.95, 0)).rotY(yaw + 180).slash(s.erode(0.10F + 0.9F * CoreCurve.clamp((a - 6) / 8F)), 1.5F, 3.8F, turn - 250, turn);
        });
    }

    private static void utsu(FxContext c) {
        boolean on = c.param(0, 0) > 0.5F;
        int good = Math.round(c.param(1, 0));
        DaiButai b = of(c);
        Vec3 at = c.pos.add(0, 1.3, 0).add(c.dir.scale(1.05));
        if (!on) {
            NkSounds.play(c.level, at, "yasha.dai.nibui", 1, 1);
            c.emit(FxStyle.spark().ramp(TSUCHI)).matte().at(at).dir(c.dir, 40).speed(0.05F, 0.14F).gravity(0.03F).life(6, 12).size(0.02F, 0.05F).burst(12);
            return;
        }
        NkSounds.play(c.level, at, "yasha.dai.tsuku_ue", 1, 0.9F + 0.12F * good, 0);
        c.emit(FxStyle.spark().ramp(HIKU)).glow(0.9F).bloom(0.6F).at(at).sphere(0.15F).outward().speed(0.10F, 0.36F).gravity(0.014F).drag(0.92F).life(9, 20).size(0.02F, 0.045F).streak(1.8F).burst(44);
        c.light(6, 0xFFC878, 1.5F, 7);
        hoop(c, at, HIKU, 0.3F, 2.6F, 10);
        FxScreen.shake(0.35F, 5, at, 10);
        if (b != null) Ishidatami.beat(c.pos, 2);
        if (b != null && b.inside()) FxScreen.flash(0xFFC060, 0.25F, 5);
    }

    /** 返った音が、撞いた者を貫く。輪が前へ前へと立って走る */
    private static void kaesu(FxContext c) {
        NkSounds.play(c.level, c.pos.add(0, 1.4, 0), "yasha.dai.kaesu", 1.2F, 1);
        if (!(c.entity() instanceof Yasha y)) return;
        Vec3 from = c.pos.add(0, 1.4, 0), to = y.position().add(0, 1.7, 0), d0 = to.subtract(from);
        double len = Math.max(0.5, d0.length());
        Vec3 d1 = d0.normalize();
        FxStyle s = FxStyle.tile("fude", "noise").ramp(HIKU).glow(0.6F).bloom(0.5F).uvA(6, 1).uvB(5, 1).edge(0, 0.3F).soft(0);
        for (int i = 0; i < 5; i++) {
            float far = (float) (len + 5) * (i + 1) / 5F, size = 0.9F + 0.55F * i;
            c.draw(i, 13, (d, t, a) -> d.at(from.add(d1.scale(far))).face(d1).rotX(90).ring(s.erode(0.05F + 0.95F * t * t).alpha(1 - t), size * CoreCurve.out(t) * 0.84F, size * CoreCurve.out(t)));
        }
        c.light(9, 0xFFC878, 1.8F, 9);
        c.emit(FxStyle.spark().ramp(HIKU)).glow(0.9F).bloom(0.6F).at(from).dir(d1, 22).speed(0.2F, 0.7F).drag(0.92F).life(10, 24).size(0.02F, 0.05F).streak(2).burst(60);
        DaiButai b = of(c);
        if (b == null || !b.mine()) return;
        Ishidatami.beat(c.pos, 3);
        Sakuga.arm(6);
        Sakuga.hold(3, 0.05F);
        FxScreen.shake(0.8F, 10, c.pos, 24);
        c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 3, 0x1A0E08, 0xFFDCA0));
    }

    /** 落ちてくる所。暗い影が濃くなり、橙の輪がすぼむ。すぼみ切った時に落ちる */
    private static void kage(FxContext c) {
        int life = Math.max(1, Math.round(c.param(0, 40)));
        float lock = c.param(1, 20);
        boolean follow = c.param(2, 0) > 0.5F;
        Vec3[] at = {c.pos};
        c.draw(life, (d, t, a) -> {
            if (follow && a < life - lock && c.targetEntity() != null) {
                Vec3 p = c.targetEntity().getPosition(d.partial());
                at[0] = new Vec3(p.x, c.pos.y, p.z);
            }
            boolean set = a >= life - lock;
            FxGround g = c.ground(24);
            float close = CoreCurve.clamp(a / life), r = Mth.lerp(close * close, 3.6F, 1.12F), in = Math.min(1, a / 8F);
            d.groundRing(KAGE.alpha(in * (0.35F + 0.50F * close)), at[0], 0, 0.35F + 0.80F * close, 0.13F, g);
            d.groundRing(FUCHI.erode(set ? 0.02F : 0.25F).alpha(in * (set ? 1 : 0.8F)), at[0], r, r + (set ? 0.26F : 0.14F), 0.13F, g);
            if (set) d.groundRing(FUCHI.erode(0.4F).alpha(0.6F), at[0], 1.0F, 1.12F, 0.13F, g);
        });
        if (follow) c.after(Math.max(1, Math.round(life - lock)), () -> NkSounds.play(c.level, at[0], "yasha.dai.fuchi", 1, 0.8F));
    }

    /** 鐘が地を打つ */
    static void ochiru(FxContext c, float r) {
        Vec3 at = c.pos;
        FxGround g = c.ground(8);
        c.draw(22, (d, t, a) -> {
            float q = r + 4.6F * CoreCurve.out(t);
            d.groundRing(MAKU.erode(0.10F + 0.9F * t).alpha(1 - 0.5F * t), at, Math.max(0.6F, q - 1.9F), q, 1.1F * (1 - 0.5F * t), g);
        });
        c.emit("smoke_billow").ramp(TSUCHI).matte().at(at.add(0, 0.2, 0)).ring(r * 0.8F, 0.5F).outward().lift(0.03F).speed(0.08F, 0.26F).drag(0.90F).life(18, 42).size(0.35F, 0.95F).burst(34);
        c.emit(FxStyle.spark().ramp(TSUCHI)).matte().at(at.add(0, 0.2, 0)).ring(r * 0.7F, 0.4F).upward(42).speed(0.16F, 0.46F).gravity(0.030F).drag(0.96F).life(14, 34).size(0.04F, 0.11F).burst(60);
        FxScreen.shake(1.0F, 12, at, 22);
        c.light(8, 0xFFC890, 1.0F, 8);
        Ishidatami.beat(at, 2.6F);
    }

    /** 中の者の音で、鐘が弾け飛ぶ */
    private static void hajikeru(FxContext c) {
        NkSounds.play(c.level, c.pos.add(0, 1.4, 0), "yasha.dai.hajikeru", 1.2F, 1);
        ochiru(c, 1.4F);
        Ishidatami.wave(c.pos, false, 1, 12);
        hoop(c, c.pos.add(0, 1.6, 0), HIKU, 0.8F, 8, 16);
        c.emit(FxStyle.spark().ramp(HIKU)).glow(0.9F).bloom(0.6F).at(c.pos.add(0, 1, 0)).sphere(0.8F).outward().lift(0.1F).speed(0.2F, 0.7F).drag(0.93F).gravity(0.01F).life(12, 30).size(0.02F, 0.055F).streak(2).burst(90);
        DaiButai b = of(c);
        if (b == null || !b.mine()) return;
        Sakuga.arm(6);
        Sakuga.hold(3, 0.06F);
        FxScreen.flash(0xFFF0C8, 0.55F, 7);
        c.after(3, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 3, 3, 0x1A0E08, 0xFFE0A8));
    }

    /** 百八つ目。matched=二つの音が重なった */
    private static void saigo(FxContext c) {
        DaiButai b = of(c);
        ochiru(c, 2.2F);
        Ishidatami.wave(c.pos, false, 1.5F, 17);
        Ishidatami.wave(c.pos, true, 1.2F, 17);
        hoop(c, c.pos.add(0, 1.8, 0), TAKA, 1, 14, 26);
        if (b == null || !b.mine()) return;
        Sakuga.arm(6);
        Sakuga.hold(4, 0.07F);
        FxScreen.shake(1.3F, 16, c.pos, 30);
        c.after(4, () -> Sakuga.look(Sakuga.Look.HANGA, 0, 5, 4, 0x0C0E1C, 0xFFE8C0));
    }

    /** 鐘が割れて散る。破片は石畳に落ち、しばらく横たわって、朝の光に溶ける */
    private static void wareru(FxContext c) {
        NkSounds.play(c.level, c.pos.add(0, 1.4, 0), "yasha.dai.wareru", 1.2F, 1);
        Vec3 at = c.pos;
        for (int i = 0; i < 18; i++) {
            float an = Mth.TWO_PI * (i + c.random.nextFloat() * 0.6F) / 18, out = 0.10F + 0.13F * c.random.nextFloat(), up = 0.22F + 0.24F * c.random.nextFloat(), size = 0.5F + 0.55F * c.random.nextFloat(), sp = 8 + 16 * c.random.nextFloat(), h = 0.5F + 2.0F * c.random.nextFloat(), curve = 0.32F * size;
            Vec3 dir = new Vec3(Mth.cos(an), 0, Mth.sin(an));
            float g = 0.030F, land = (up + Mth.sqrt(up * up + 2 * g * h)) / g;
            c.draw(190, (d, t, a) -> {
                float q = Math.min(a, land), y = Math.max(0.10F, h + up * q - 0.5F * g * q * q), spin = q * sp, gone = CoreCurve.clamp((a - 140) / 50F);
                float flat = CoreCurve.clamp((a - land + 6) / 6F);
                d.at(at.add(dir.scale(0.8 + out * q)).add(0, y, 0)).rotY(an * 57.3F + spin * 0.4F * (1 - flat)).rotX(Mth.lerp(flat, spin, Math.round(spin / 180F) * 180F + 84));
                d.cloth(HEN.erode(gone), 5, 5, (u, v, n) -> {
                    float x = (u - 0.5F) * size * (1.1F - 0.5F * v), z = (v - 0.5F) * size * 1.3F;
                    n.set(x, z + 0.12F * size * Mth.sin(u * 7 + size * 9), curve * (1 - 4 * (u - 0.5F) * (u - 0.5F)));
                    n.heat = 0.35F + 0.35F * v + 0.2F * Mth.sin(u * 5 + v * 9 + size * 20);
                });
            });
            c.after(Math.round(land), () -> {
                if (size > 0.75F) NkSounds.play(c.level, at, "yasha.dai.nibui", 0.5F, 1.3F);
            });
        }
        c.emit(FxStyle.spark().ramp(DOU)).glow(0.7F).bloom(0.5F).at(at.add(0, 1.6, 0)).sphere(1).outward().lift(0.08F).speed(0.1F, 0.6F).gravity(0.02F).drag(0.94F).life(16, 44).size(0.02F, 0.06F).streak(1.6F).burst(140);
        c.light(12, 0xFFE0A0, 2.0F, 16);
        if (of(c) != null && of(c).mine()) FxScreen.flash(0xFFF4D8, 0.6F, 12);
    }

    /** 手から鐘の耳まで、太い鎖が張る */
    private FxNode kusari() {
        FxContext c = fx(who.position(), UP);
        FxPath path = new FxPath();
        return c.draw(-1, (d, t, a) -> {
            Tsurigane k = kane();
            if (k == null || k.hidden() || k.owner() == null) return;
            int m = k.mode();
            boolean swing = m == Tsurigane.FURU || m == Tsurigane.TATAKI && !k.seated();
            if (!swing && m != Tsurigane.MODORU && m != Tsurigane.HAZUMU && !(m == Tsurigane.ORU && !k.seated()) && !(k.seated() && (move == DaiShibai.FURU || move == DaiShibai.TSUKU))) return;
            Tsurigane.Sugata s = k.sugata(d.partial());
            Vec3 ear = s.at().add(s.up().scale(2.95)), hand = swing ? at(0, 3.35, 0.25) : at(0.45, 1.9, 0.7);
            double far = ear.distanceTo(hand), sag = swing ? 0.05 * far : Math.min(1.2, 0.30 * far);
            path.clear();
            int n = 9;
            for (int i = 0; i <= n; i++) {
                double q = i / (double) n;
                Vec3 p = hand.lerp(ear, q).add(0, -sag * 4 * q * (1 - q), 0);
                path.add(p, 0.11F);
            }
            d.at(Vec3.ZERO).chain(KUSARI, path, 0.30F);
        });
    }

    /** 鐘の中。床との隙間から細く光が入り、拍のたびに明るくなる。打つたびに、壁のひびが光る */
    private FxNode sukima() {
        FxContext c = fx(who.position(), UP);
        FxGround g = c.ground(24);
        return c.draw(-1, (d, t, a) -> {
            Tsurigane k = kane();
            if (k == null || !inside()) return;
            Vec3 at = k.a();
            int p = Hyoushi.period(who);
            float in = Hyoushi.in(who.level().getGameTime(), p) + d.partial(), pulse = (float) Math.exp(-in / 5F), soon = CoreCurve.clamp((in - p + 7) / 7F);
            int good = Math.max(0, k.hibi() - (phase >= 3 ? 1 : 0));
            // 次の拍へ向けて、壁を光の輪がひとつ、目の高さまで昇る。その照り返しで、煤けた鋳肌が浮かぶ
            float y = 0.15F + 1.55F * CoreCurve.clamp(in / p), hot = 0.42F + 0.30F * soon;
            d.at(at);
            d.lathe(HADA, 40, 10, (u, w, o) -> {
                float h = 0.05F + 2.28F * w, near = (h - y) / 0.42F, low = h / 0.5F;
                o.set(uchi(h) - 0.012F, h, 1, Math.min(1, 0.26F + hot * (float) Math.exp(-near * near) + (0.34F + 0.4F * pulse) * (float) Math.exp(-low * low) - 0.10F * w));
            });
            FxStyle s = FxStyle.tile("flow", "noise").ramp(HIKU).glow(0.9F).bloom(0.6F).uvA(5, 1).uvB(4, 1).edge(0, 0.4F).soft(0);
            kabe(d, s.erode(0.15F).alpha(0.45F + 0.55F * pulse + 0.25F * soon), 0.03F, 0.12F + 0.14F * pulse);
            kabe(d, s.erode(0.22F).alpha(0.50F + 0.50F * soon), y, y + 0.07F + 0.06F * soon);
            // ひび
            for (int i = 0; i < good; i++) {
                float an = 0.6F + i * 2.2F;
                Vec3 a0 = at.add(Mth.cos(an) * 0.76, 0.1, Mth.sin(an) * 0.76), a1 = at.add(Mth.cos(an + 0.2F) * 0.56, 2.2, Mth.sin(an + 0.2F) * 0.56);
                d.bolt(FxStyle.strip().ramp(HIKU).glow(1).bloom(0.7F).soft(0).alpha(0.8F + 0.2F * pulse), a0, a1, 0.03F, 0.10F, 2, 91 + i);
            }
        });
    }

    /** 鐘の内側の半径（ブロック） */
    private static float uchi(float y) {
        return y < 0.81F ? Mth.lerp(y / 0.81F, 0.835F, 0.782F) : y < 1.62F ? Mth.lerp((y - 0.81F) / 0.81F, 0.782F, 0.728F) : Mth.lerp(Math.min(1, (y - 1.62F) / 0.65F), 0.728F, 0.584F);
    }

    private static void kabe(dev.kiso.ninkai.client.fx.FxDraw d, FxStyle s, float y0, float y1) {
        d.lathe(s, 40, 1, (u, w, o) -> o.set(uchi(Mth.lerp(w, y0, y1)) - 0.03F, Mth.lerp(w, y0, y1), 1, 0.55F + 0.45F * w));
    }
}
