package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.camera.CameraCinematic;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.camera.CutMode;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.hud.Daiji;
import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 顕現の見せ場。空から面が落ちて顔に着き、面の内の闇を抜けると、そこは化身の目の高さ。四方から衣が飛び込んで、誰もいない所に形を結び、足をひとつ踏む。
 * <pre>
 *   0 音が消える   4 面が落ちてくる   26 顔の前で止まる   33 裏を向けて着く   38 闇と鼓動   47 目が開く（ここで視点は化身の高さ）
 *  50 衣が集まる   78 揃う            86 足を踏む・名乗り   104 終わり
 * </pre>
 * 短い方（46 tick）は、面が着くところから始まる。
 */
final class Hirogari {
    /** 面が落ち始める・止まる・裏を向けて動き出す・顔に着く・目が開く・衣が来始める */
    private static final int FALL = 4, HOVER = 26, DON = 32, SHUT = 38, WAKE = 47, ROBES = 50;
    private final Odori o;
    private final int ticks, stamp;
    private final boolean full;
    /** 自分の画面で、見せ場としての切り替えや面の内側を出してよいか */
    private final boolean staged;
    private final boolean eyes;
    private final Vec3 f, r;
    private final Vec3 home;
    private boolean ended;

    Hirogari(Odori o, int ticks) {
        this.o = o;
        this.ticks = ticks;
        full = ticks >= KeshinLogic.OPEN_FULL - 4;
        stamp = ticks - (full ? 18 : 10);
        f = Vec3.directionFromRotation(0, o.who.getYRot());
        r = new Vec3(-f.z, 0, f.x);
        home = o.who.position();
        eyes = o.eyes();
        staged = o.mine() && full && MoveClientConfig.CUTS.get() != CutMode.OFF;
        for (int i = 0; i < o.burn.length; i++) o.burn[i] = 1;
        o.maskBurn = full ? 0 : 1;
        o.propBurn = 1;
        o.power = 0;
        if (o.openAge <= 2) begin();
    }

    Keshin kind() {
        return o.kind;
    }

    private FxContext ctx(Vec3 at) {
        return DancerFx.at(o, at, new Vec3(0, 1, 0));
    }

    private void begin() {
        Vec3 sky = home.add(0, 8, 0);
        FxContext c = ctx(home);
        if (full) {
            if (o.mine()) {
                Stage.hush(5);
                if (staged) Stage.quiet(ticks + 4);
            }
            Stage.sky(sky, 110, o.nari.sky(), 5, ticks - 14, 26).glowAt(() -> home.add(f.scale(-60)).add(0, 26, 0));
            Stage.shine(() -> home.add(f.scale(-3)).add(0, 6, 0), 60, o.nari.lamp, 0.55F, 46, ticks - 60, 26);
            c.after(FALL, () -> NkSounds.play(o.who.level(), sky, "keshin.men_ochiru", 1.4F, 0.92F));
            c.after(HOVER, () -> NkSounds.play(o.who, "keshin.kon", 0.9F, 1F));
            c.after(SHUT - 1, () -> NkSounds.play(o.who, "keshin.men_tsuku", 1.3F, 1F));
            c.after(WAKE - 1, () -> NkSounds.play(o.who, "keshin.men_hiraku", 1.3F, 1F));
            if (o.mine()) c.after(SHUT + 1, () -> Sakuga.sound("keshin.uchi", 1F));
            if (staged) {
                Uchi.show = this;
                cuts();
            }
        } else {
            c.after(2, () -> NkSounds.play(o.who, "keshin.men_tsuku", 1.2F, 1.05F));
        }
        if (ticks > KeshinLogic.OPEN_QUICK) {
            c.after(full ? ROBES - 1 : 5, () -> NkSounds.play(o.who.level(), home.add(0, 4, 0), "keshin.koromo", 1.4F, full ? 1F : 1.2F));
            c.after(stamp + 2, () -> NkSounds.play(o.who.level(), home, "keshin.nanori", 1.2F, 1F));
        }
        if (o.mine()) c.after(stamp + 1, () -> {
            if (o.fallAge < 0) Daiji.show(o.kind.kanji, o.kind.yomi, o.kind.school == null ? new Sakuga.Iro(o.nari.lamp, o.nari.paper, o.nari.ink) : Sakuga.Iro.of(o.kind.school), null);
        });
    }

    private static float part() {
        return net.minecraft.client.Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    private Vec3 giant(double fwd) {
        return o.who.position().add(0, 7.6, 0).add(f.scale(fwd));
    }

    private void cuts() {
        CutList l = CutList.of(o.who, JutsuRank.S);
        // 一人称: 空を見上げ、降りてくる面と目を合わせ、着けたら真っ直ぐ、衣が揃うと手元を見渡し、踏む瞬間は遠くを
        l.gaze(3, 7, () -> face(o.openAge + part()), 0.92F).gaze(DON + 2, 5, () -> giant(20).add(0, -6, 0), 0.75F).gaze(WAKE + 3, 9, () -> giant(9).add(0, -5.4, 0), 0.85F, 0, 0).gaze(62, 10, () -> giant(12).add(r.scale(3.2)).add(0, -1.6, 0), 0.7F, 3, 0)
            .gaze(72, 9, () -> giant(18).add(0, -1.0, 0), 0.8F, 0, 0).gaze(stamp, 4, () -> giant(14).add(0, -6.6, 0), 0.8F, 0, 0.25F).gaze(stamp + 8, 9, null, 0);
        // 三人称: 空の面 → 顔と面 → 面の内 → 集まる衣 → 見上げる踏み込み
        l.cut(HOVER - 1).from(() -> men(-1.4).add(r.scale(0.75)).add(0, 0.85, 0)).to(() -> men(-1.15).add(r.scale(-0.55)).add(0, 0.55, 0)).look(() -> face(o.openAge + part()).lerp(home.add(0, 1, 0), 0.05)).roll(-7, 3).fov(-0.02F, -0.10F).free();
        l.cut(SHUT - 1 - HOVER + 1).from(l.me(2.3, 1.75, 0.75)).to(l.me(1.75, 1.68, 0.55)).look(l.me(0, 1.62, 0.52)).fov(-0.16F, -0.24F).ease(CutList::linear);
        l.cut(ROBES + 4 - SHUT).from(this::pov).to(this::pov).look(() -> pov().add(f.scale(10)).add(0, o.openAge < SHUT + 4 ? 0 : -2.4, 0)).fov(0.05F, 0.12F).free();
        // 敵の間を抜けて、結ばれていく衣へ寄る
        l.cut(73 - ROBES - 4).from(l.me(-6.9, 2.0, 12.8)).to(l.me(-5.8, 0.9, 6.9)).look(l.me(-3.5, 3.4, -0.4)).lookTo(l.me(-3.8, 5.0, -0.4)).roll(5, -3).fov(0.04F, 0.10F).wipe(Sakuga.Wipe.YABURE, 6, o.nari.paper);
        // 面の高さで向き合う。覆いが割れて、面が現れる
        l.cut(stamp - 2 - 73).from(l.me(-2.9, 6.6, 6.0)).to(l.me(-4.3, 7.4, 5.2)).look(this::menOfDancer).roll(6, -4).fov(-0.06F, 0.02F).free().wipe(Sakuga.Wipe.HARAI, 5, o.nari.paper);
        // 足元から仰ぐ。踏み込みと名乗り
        l.cut(ticks - stamp + 2).from(l.me(-0.9, 0.5, 7.0)).to(l.me(-1.4, 0.35, 8.8)).look(l.me(-3.6, 4.7, -0.4)).roll(-6, -2).fov(0.14F, 0.22F).wipe(Sakuga.Wipe.KIRI, 5, o.nari.paper);
        l.out(10).play();
    }

    /** 踊り手の面のある所 */
    private Vec3 menOfDancer() {
        return o.world(o.now.mask, part()).add(0, -0.3, 0);
    }

    /** 面の少し手前（術者から見て）の点 */
    private Vec3 men(double fwd) {
        return face(o.openAge + part()).add(f.scale(-fwd));
    }

    /** 面の内からの目の高さ。闇の間に、化身の高さまで上がる */
    private Vec3 pov() {
        float k = CoreCurve.smooth((o.openAge + part() - SHUT - 1) / 6F);
        return o.who.position().add(0, Mth.lerp(k, 1.62F, 7.6F), 0).add(f.scale(0.1 + 0.35 * k));
    }

    /** 一人称の目の高さ 0..1 */
    float risen(float t) {
        return full ? CoreCurve.clamp((t - SHUT - 1) / 6F) : CoreCurve.clamp((t - 2) / 10F);
    }

    // ------------------------------------------------------------ 面の道のり

    private static final float SMALL = 0.31F;

    /** 降りてくる面の場所（世界） */
    private Vec3 face(float t) {
        Vec3 eye = o.who.position().add(0, o.who.getEyeHeight() - 0.02, 0);
        float a = CoreCurve.clamp((t - FALL) / (HOVER - FALL)), y = 24 * (float) Math.pow(1 - a, 1.7);
        float sway = (float) Math.pow(1 - a, 0.8) * a * 4;
        float don = CoreCurve.clamp((t - DON) / (SHUT - DON));
        don = don * don * (3 - 2 * don);
        double ahead = Mth.lerp(a, 2.6F, 1.02F);
        ahead = Mth.lerp(don, ahead, 0.26);
        return eye.add(f.scale(ahead)).add(r.scale(sway * 0.42F * Mth.sin(t * 0.42F))).add(0, y + 0.035F * Mth.sin(t * 0.5F) * (1 - don), 0);
    }

    /** 今の面の行列（足元からの相対）。踊り手の面として動き始めたら false */
    boolean mask(float partial, Vec3 root, Hone h, Matrix4f out) {
        float t = o.openAge + partial;
        if (!full) return false;
        if (t >= WAKE + 9) return false;
        float yaw = o.who.getYRot();
        Vec3 p = face(t);
        // 回りながら落ち、術者と向き合って止まり、くるりと裏を向ける
        float a = CoreCurve.clamp((t - FALL) / (HOVER - FALL)), left = 1 - a, spin = 180 + 620 * left * left, tilt = 62 * left * Mth.sin(t * 0.27F) + 18 * left, roll = 34 * left * Mth.cos(t * 0.21F);
        float don = CoreCurve.smooth((t - DON) / (SHUT - 1F - DON));
        spin += 180 * don;
        Quaternionf q = new Quaternionf().rotateY((-yaw + spin) * Mth.DEG_TO_RAD).rotateX(tilt * Mth.DEG_TO_RAD).rotateZ(roll * Mth.DEG_TO_RAD);
        float size = SMALL;
        Vector3f at = new Vector3f((float) (p.x - root.x), (float) (p.y - root.y), (float) (p.z - root.z));
        if (t > SHUT + 3) {
            // 顔から離れ、大きくなりながら天へ
            float k = CoreCurve.clamp((t - SHUT - 3) / (WAKE + 9F - SHUT - 3)), e = k * k * (3 - 2 * k);
            at.lerp(h.mask, e);
            at.y += 0.9F * Mth.sin(k * Mth.PI);
            size = Mth.lerp(CoreCurve.back(k), SMALL, Odori.MEN);
            q.slerp(h.head, e);
        }
        out.identity().translate(at).rotate(q).scale(size);
        return true;
    }

    // ------------------------------------------------------------ 面の内側の画面

    boolean over() {
        return ended || !o.alive() || o.openAge > WAKE + 14;
    }

    @Nullable
    Uchi.Koma inside(float partial) {
        float t = o.openAge + partial;
        if (!staged || t < DON + 2.6F || t > WAKE + 8) return null;
        // 三人称は、面の内のカットの間だけ
        if (!eyes && !within()) return null;
        float in = CoreCurve.clamp((t - DON - 2.6F) / (SHUT - DON - 2.6F)), size = eyes ? Mth.lerp(in * in * in, 0.42F, 1.20F) : 1.20F;
        float bump = t > SHUT ? 0.05F * (float) Math.exp(-(t - SHUT) * 0.9F) * Mth.sin((t - SHUT) * 2.6F) : 0;
        // 鼓動に合わせて、わずかに寄る
        float beat = 0;
        for (float b : new float[] {SHUT + 1.4F, SHUT + 5, SHUT + 11.4F}) if (t > b) beat += 0.030F * (float) Math.exp(-(t - b) * 0.8F);
        float open = CoreCurve.clamp((t - WAKE) / 6.5F), dark = CoreCurve.smooth((t - SHUT + 0.5F) / 3F) * (1 - CoreCurve.smooth((t - WAKE + 2.5F) / 3F));
        // 闇が濃い間は、目の穴も光を失う。それから、細い光が灯る
        float fire = CoreCurve.smooth((t - WAKE + 5) / 5F);
        return new Uchi.Koma(0.012F * Mth.sin(t * 0.7F), 0.02F + (1 - in) * -0.10F, size + bump + beat + open * 0.35F, (1 - in) * 10 + 1.2F * Mth.sin(t * 0.33F), open * open * (3 - 2 * open), dark, fire);
    }

    /** 術者の体を隠す: 面の内から見ている間 */
    boolean hidesBody() {
        return staged && !eyes && o.openAge < ROBES + 6 && within();
    }

    /** 三人称のカメラが、いま面の内（目の位置）に置かれているか */
    private boolean within() {
        return CameraCinematic.cutting() && o.openAge >= SHUT - 4 && net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(pov()) < 0.36;
    }

    // ------------------------------------------------------------ 衣

    /** 布きれごと: 来始める tick・着く tick・来る方向（左 上 前）・回り */
    private static final float[][] KURU = {
        {50, 66, 5, 3, 14, 5.2F}, {60, 73, -4, 9, -15, -6}, {55, 70, -11, 1, 11, 7}, {57, 72, 12, 6, 10, -7}, {63, 76, 7, 13, -6, 9}, {65, 77, -8, 13, -5, -9}, {58, 70, -4, 8, 6, 5}, {58, 70, 4, 8, 6, -5}};

    void tick() {
        int t = o.openAge;
        float squeeze = full ? 1 : 0.5F;
        for (int i = 0; i < KURU.length; i++) {
            float[] k = KURU[i];
            float from = full ? k[0] : 4 + (k[0] - 50) * 0.8F, to = full ? k[1] : 14 + (k[1] - 66) * 1.0F, a = CoreCurve.clamp((t - from) / (to - from));
            if (ticks <= KeshinLogic.OPEN_QUICK) a = 1;
            Koromo.Fly y = o.koromo.fly[i];
            y.still = a >= 1;
            float left = 1 - CoreCurve.smooth(a), swirl = left * 1.9F;
            float cx = Mth.cos(swirl), sx = Mth.sin(swirl);
            y.x = (k[2] * cx - k[4] * sx) * left * squeeze;
            y.z = (k[4] * cx + k[2] * sx) * left * squeeze;
            y.y = k[3] * left * squeeze;
            y.turn = k[5] * left;
            y.tilt = k[5] * 0.35F * left;
            y.size = 0.55F + 0.45F * CoreCurve.smooth(a * 1.3F);
            y.hold = 0.35F + 0.65F * a * a;
            o.burn[i] = 1 - CoreCurve.clamp((t - from) / 5F);
            if (full && o.burn[i] < 1 && !y.still && t % 2 == 0) wake(i);
            if (t == (int) to && i < 6) tied(i);
        }
        if (full) {
            o.maskBurn = 0;
            o.power = CoreCurve.smooth((t - SHUT - 5) / 12F);
            o.propBurn = 1 - CoreCurve.clamp((t - 62) / 8F);
        } else {
            o.maskBurn = 1 - CoreCurve.clamp(t / 6F);
            o.power = CoreCurve.clamp(t / 10F);
            o.propBurn = 1 - CoreCurve.clamp((t - 8) / 6F);
        }
        if (t == WAKE && full) {
            FxContext c = ctx(home);
            c.light(16, o.nari.lamp, 2.2F, 12);
            Vec3 top = home.add(0, 7, 0);
            o.nari.mote(c).at(top).sphere(1.2F).outward().speed(0.15F, 0.6F).turbulence(0.03F, 0.5F).drag(0.92F).life(20, 50).burst(60);
            if (o.mine()) FxScreen.radialBlur(0.30F, 8);
        }
        if (t == stamp && ticks > KeshinLogic.OPEN_QUICK) {
            o.nari.stamp();
            if (staged) {
                Sakuga.look(Sakuga.Look.HANGA, 1, 6, 9, o.nari.ink, o.nari.paper);
                Sakuga.hold(3, 0.05F);
            }
        }
    }

    /** 飛んでくる布の後ろに残る火の粉 */
    private void wake(int i) {
        Nuno n = switch (i) {
            case 0 -> o.koromo.body;
            case 1 -> o.koromo.mo;
            case 2, 3 -> o.koromo.sleeve[i - 2];
            case 4, 5 -> o.koromo.tare[i - 4];
            default -> o.koromo.cord[i - 6];
        };
        int k = o.who.getRandom().nextInt(n.size());
        Vec3 at = o.rootAt(1).add(n.x[k], n.y[k], n.z[k]);
        o.nari.mote(ctx(at)).at(at).sphere(0.6F).upward(80).speed(0.02F, 0.12F).turbulence(0.02F, 0.5F).drag(0.95F).life(12, 30).burst(5);
    }

    /** 布が形に収まった時の、ひと締め */
    private void tied(int i) {
        Vec3 at = o.rootAt(1).add(0, i == 0 ? 4.6 : i == 1 ? 1.5 : 5.6, 0);
        FxContext c = ctx(at);
        c.draw(7, (d, t, age) -> d.warpRing(at, 4.5F, CoreCurve.out(t) * 0.9F, 0.18F, 0.22F * (1 - t)));
        if (o.mine()) FxScreen.shake(0.16F, 4);
    }

    void pose(float[] goal) {
        Kata mie = Mai.of(o.kind).mie;
        float t = o.openAge - stamp + 26;
        if (t >= 0 && ticks > KeshinLogic.OPEN_QUICK) mie.apply(t, goal, CoreCurve.clamp(t / 4F + 0.2F));
        else if (full) goal[Kata.Ch.MP.ordinal()] += 18;   // 衣を待つ間、面は静かに伏せている
    }

    private FxStyle bodyDeep, bodyFire;

    /** 衣が来るまでの、面の下に立つ炎だけの体 */
    void render(FxDraw d, float age) {
        if (!full) return;
        float t = o.openAge + d.partial(), a = CoreCurve.smooth((t - SHUT - 6) / 10F) * (1 - CoreCurve.smooth((t - 64) / 10F));
        if (a <= 0.01F) return;
        if (bodyDeep == null) {
            bodyDeep = o.nari.paint(true, 1, 1, 0).uvA(2, 1.6F).scrollA(0.004F, 0.07F).uvB(3, 2.2F).scrollB(-0.006F, 0.10F).edge(0, 0.16F);
            bodyFire = o.nari.paint(false, 1, 1, 0).uvA(2, 1.9F).scrollA(-0.005F, 0.10F).uvB(3, 2.6F).scrollB(0.006F, 0.14F).edge(0, 0.20F);
        }
        Vec3 root = o.rootAt(d.partial());
        for (int q = 0; q < 2; q++) {
            FxStyle s = q == 0 ? bodyDeep : bodyFire;
            float w = q == 0 ? 1 : 0.62F;
            d.at(root).lathe(s.erode(0.16F + 0.84F * (1 - a)), 22, 20, (u, v, n) -> {
                float y = 0.4F + 7.0F * v, r = w * (v < 0.5F ? Mth.lerp(v * 2, 1.7F, 0.62F) : v < 0.8F ? Mth.lerp((v - 0.5F) / 0.3F, 0.62F, 1.0F) : Mth.lerp((v - 0.8F) / 0.2F, 1.0F, 0.35F));
                n.set(r * (1 + 0.16F * Mth.sin(v * 15 - t * 0.7F + u * Mth.TWO_PI * 2)), y, 1, 1.0F - 0.35F * v);
                n.dx = 0.22F * Mth.sin(v * 5 - t * 0.35F);
                n.dz = 0.22F * Mth.cos(v * 4 - t * 0.30F);
                n.erode = 0.25F * v;
            });
        }
    }

    void stop() {
        ended = true;
        if (Uchi.show == this) Uchi.show = null;
        java.util.Arrays.fill(o.burn, 0);
        o.maskBurn = o.propBurn = 0;
        o.power = 1;
        for (Koromo.Fly y : o.koromo.fly) y.still = true;
    }
}
