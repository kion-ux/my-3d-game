package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.keshin.Furi;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 北辰（夜そのもの）: 七つ星の柄杓と水鏡。振れば星が弧を引き、裾の下にはいつも静かな水がある */
final class Yoru extends Hashira {
    static final FxRamp HOSHI = FxRamp.stops(0F, 0x0A1238, 0.28F, 0x2C4CB4, 0.55F, 0x8FB2FF, 0.80F, 0xE6EFFF, 1F, 0xFFFFFF);
    private static final FxRamp DEEP = FxRamp.stops(0F, 0x02040F, 0.40F, 0x0A1740, 0.75F, 0x24479C, 1F, 0x8CB0F4);
    /** 夜の布と、夜の水。暗く沈み、筋と縁だけが星の白に光る */
    private static final FxRamp NUNO = FxRamp.stops(0F, 0x01030E, 0.30F, 0x060F34, 0.46F, 0x16296E, 0.60F, 0x5C78D0, 0.80F, 0xD6E2FF, 1F, 0xFFFFFF);
    private static final FxRamp MAKU = FxRamp.stops(0F, 0x040A22, 0.40F, 0x10265E, 0.66F, 0x2F5CB4, 0.84F, 0x8CB8F4, 0.95F, 0xE4F0FF, 1F, 0xFFFFFF);
    /** 七つの星の色。六人の夜叉と、名を無くした一人 */
    private static final int[] IRO = {0x9FE0FF, 0xFFD08A, 0xFF9EB8, 0xC8B6FF, 0xFFA45C, 0xA8E8B8, 0xF2F6FF};
    private static final FxRamp[] NANA = new FxRamp[7];
    /** 空の七つ星（右と上） */
    private static final double[][] HOKUTO = {{1.75, 2.08}, {2.25, -0.75}, {-1.58, -1.75}, {-2.42, 0.42}, {-5.58, 1.08}, {-8.25, 1.92}, {-11.25, 0.08}};
    private static final SkyTone SKY = SkyTone.of(0x01030E, 0x071440, 0x2A4C94).glow(0xCFDCFF, 0.45F).streak(0x8FB2FF, 0.10F).cloud(0.15F, 0x040A20, 0x3C5CA8).stars(1F).land(0x9CB8F0, 0.45F, 0.26F);
    private static final Kage KAGE = Kage.of(0xDCE6FF, 0x040818, 0x6F92E8, 3);

    static {
        for (int i = 0; i < 7; i++) {
            int c = IRO[i];
            NANA[i] = FxRamp.stops(0F, FxRamp.mix(0x060A1C, c, 0.25F), 0.4F, FxRamp.mix(0x1C2A5C, c, 0.6F), 0.7F, c, 0.9F, FxRamp.mix(c, 0xFFFFFF, 0.7F), 1F, 0xFFFFFF);
        }
    }

    /** 面の七つの穴（面の座標）。tools/nk/content/keshin_men_shiki.py の Hokushin と同じ並び */
    private static final float[][] MEN = new float[7][];

    static {
        float a = 38 * Mth.DEG_TO_RAD, c = Mth.cos(a), s = Mth.sin(a), k = 0.118F;
        for (int i = 0; i < 7; i++) {
            float x = (float) HOKUTO[i][0] + 4.6F, y = (float) HOKUTO[i][1];
            MEN[i] = new float[] {0.06F + k * (x * c - y * s), 0.16F + k * (x * s + y * c)};
        }
    }

    private final Honoo.Ato cloth = new Honoo.Ato();
    private final Honoo.Ato[] suji = new Honoo.Ato[7];
    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();
    /** 水鏡の波紋が立ってからの tick。盾が受けるたび 0 に戻る */
    private float hamon = 99;

    Yoru(Odori o) {
        super(o, HOSHI, DEEP, "flow");
        lamp = 0x9CB8FF;
        ink = 0x040818;
        paper = 0xCBD8F6;
        for (int i = 0; i < 7; i++) suji[i] = new Honoo.Ato();
    }

    // ------------------------------------------------------------ 塗り

    /** 光の帯 */
    private static FxStyle obi(FxRamp r, float alpha) {
        return FxStyle.strip().ramp(r).glow(0.95F).bloom(0.55F).edge(0, 0.42F).alpha(alpha).soft(0);
    }

    private static FxStyle hoshi(FxRamp r, float alpha) {
        return FxStyle.flare().ramp(r).heat(1.5F).glow(1).bloom(0.9F).alpha(alpha).soft(0);
    }

    private static FxStyle ten(float alpha) {
        return FxStyle.glow().ramp(HOSHI).heat(1.2F).glow(1).bloom(0.5F).alpha(alpha).soft(0);
    }

    /** 星を縫い込んだ、夜の布 */
    private static FxStyle yozora(float u, float v, float gone, float alpha) {
        return FxStyle.tile("yozora").ramp(NUNO).heat(1.08F).glow(0.40F).bloom(0.30F).lit(0.25F).uvA(u, v).edge(0.01F, 0.05F).erode(gone).alpha(alpha).soft(0.1F);
    }

    /** 立ち上がる夜の水 */
    private static FxStyle maku(float u, float v, float gone, float alpha) {
        return FxStyle.tile("flow", "water").ramp(MAKU).glow(0.42F).bloom(0.18F).lit(0.35F).uvA(u, v).uvB(u * 0.7F, v * 1.2F).scrollA(0.004F, -0.05F).scrollB(-0.003F, -0.03F).edge(0.04F, 0.16F).edgeSoft(0.45F).erode(gone).alpha(alpha * 0.94F).soft(0.1F);
    }

    /** 縦に垂れる、光の糸 */
    private static FxStyle ito(float u, float gone, float alpha) {
        return FxStyle.tile("hikarimaku", "noise").ramp(HOSHI).heat(1.15F).glow(0.95F).bloom(0.40F).uvA(u, 0.8F).uvB(u * 0.9F, 0.6F).scrollA(0.0016F, -0.03F).edge(0, 0.42F).edgeSoft(0.5F).erode(0.04F + 0.94F * gone).alpha(alpha).soft(0.1F);
    }

    /** 毛筋の通った光 */
    private static FxStyle ha(FxRamp r) {
        return FxStyle.tile("fude", "noise").ramp(r).glow(0.95F).bloom(0.7F).uvA(2, 1).uvB(3, 1).calm(0.35F).edge(0.05F, 0.30F).edgeSoft(0.12F).soft(0);
    }

    /** 水に寝かせた輪 */
    private static void wa(FxDraw d, Vec3 at, float r, float wide, FxStyle s) {
        float in = Math.max(0, r - wide), out = r + wide;
        d.at(at).lathe(s, Mth.clamp(Math.round(20 + r * 9), 24, 110), 1, (a, b, n) -> n.set(Mth.lerp(b, in, out), 0, 1, 1));
    }

    private static float hash(int i) {
        return Mth.frac(Mth.sin(i * 12.9898F + 4.1F) * 43758.547F);
    }

    private static float u(float t) {
        return CoreCurve.clamp(t);
    }

    private static float sm(float t) {
        return CoreCurve.smooth(CoreCurve.clamp(t));
    }

    @Override
    SkyTone sky() {
        return SKY;
    }

    @Override
    FxEmitter mote(FxContext c) {
        return c.emit(FxStyle.spark().ramp(c.random.nextInt(3) == 0 ? NANA[c.random.nextInt(7)] : HOSHI)).glow(1).bloom(0.7F).size(0.022F, 0.060F).streak(1.2F);
    }

    // ------------------------------------------------------------ 道具

    @Override
    void tick() {
        hamon++;
    }

    @Override
    void props(Nui.Fude f, float partial, float ox, float oy, float oz) {
        boolean far = ox * ox + oz * oz > 34 * 34;
        o.now.propMatrix(0, m);
        m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
        Hishaku.shaku(f, m, far);
        o.now.propMatrix(1, m);
        m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
        Hishaku.kagami(f, m, 0.92F * Math.max(0.05F, o.now.open[1]), 0, far);
    }

    /** 柄杓の星（世界） */
    private Vec3 star(Matrix4f p, Vec3 r, int i) {
        p.transformPosition(0, Hishaku.HOSHI[i][0], Hishaku.HOSHI[i][1], v);
        return r.add(v.x, v.y, v.z);
    }

    @Override
    void trails(FxDraw d, float age, Vec3 r, Hone now) {
        Furi act = o.swinging();
        float on = (1 - Math.min(1, o.propBurn * 1.4F)) * Math.min(1, o.power * 1.5F);
        now.propMatrix(0, m);
        boolean swing = (act == Furi.NAGI || act == Furi.KAESHI || act == Furi.OTOSHI) && o.actAge() >= act.hit - 4 && o.actAge() <= act.hit + 3;
        Vec3[] h = new Vec3[7];
        for (int i = 0; i < 7; i++) h[i] = star(m, r, i);
        if (swing) {
            cloth.add(h[5], h[0].lerp(h[1], 0.5), age, 1);
            Vec3 axis = h[0].subtract(h[5]).normalize();
            for (int i = 0; i < 7; i++) {
                Vec3 q = axis.scale(i < 4 ? 0.085 : 0.055);
                suji[i].add(h[i].subtract(q), h[i].add(q), age, 1);
            }
        }
        cloth.draw(d, yozora(2, 1, 0, 0.96F), age, 9);
        for (int i = 0; i < 7; i++) suji[i].draw(d, FxStyle.strip().ramp(NANA[i]).heat(1.35F).glow(1).bloom(0.6F).edge(0, 0.42F).soft(0), age, 13);
        if (on <= 0.02F) return;
        for (int i = 0; i < 7; i++) d.billboard(hoshi(NANA[i], on), h[i], 0.50F + 0.07F * Mth.sin(age * 0.23F + i * 1.9F), 0);
        // 器に汲んである夜。傾けるほど減る
        float full = Mth.clamp(now.open[0], 0, 1) * on;
        if (full > 0.03F) {
            m.transformPosition(0, Hishaku.NAKA, -0.18F, v);
            d.billboard(ten(0.55F * full), r.add(v.x, v.y, v.z), 0.85F, 0);
            for (int i = 0; i < 11; i++) {
                if (i / 11F > full) break;
                float a = i * 2.399F + age * 0.03F, q = 0.55F * Mth.sqrt((i + 0.5F) / 11F);
                m.transformPosition(Mth.cos(a) * q, Hishaku.NAKA + Mth.sin(a) * q, -0.42F + 0.09F * Mth.sin(age * 0.17F + i), v);
                d.billboard(hoshi(NANA[i % 7], on * (0.65F + 0.35F * Mth.sin(age * 0.3F + i * 2))), r.add(v.x, v.y, v.z), 0.16F + 0.12F * hash(i), 0);
            }
        }
        mirror(d, age, r, now, on);
        if (o.masked()) men(d, age, r, now, on);
    }

    /** 面の七つの穴から漏れる星。正面を向いている時だけ見える */
    private void men(FxDraw d, float age, Vec3 r, Hone now, float on) {
        now.maskMatrix(Odori.MEN, m);
        m.transformDirection(0, 0, 1, w).normalize();
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < 7; i++) {
            m.transformPosition(MEN[i][0], MEN[i][1], 0.44F * Mth.cos(MEN[i][0] * 1.25F) + 0.05F, v);
            Vec3 p = r.add(v.x, v.y, v.z), to = cam.subtract(p).normalize();
            float face = u(((float) (to.x * w.x + to.y * w.y + to.z * w.z) - 0.15F) * 3);
            if (face > 0) d.billboard(hoshi(NANA[i], on * face * (0.75F + 0.25F * Mth.sin(age * 0.19F + i * 2.1F))), p, 0.26F, 0);
        }
    }

    /** 水鏡の面。静かな時は細い輪がひとつ、受けた時は幾重にも */
    private void mirror(FxDraw d, float age, Vec3 r, Hone now, float on) {
        float size = 0.92F * now.open[1];
        if (size < 0.1F) return;
        now.propMatrix(1, m);
        m.transformPosition(0, 0, 0.06F, v);
        m.transformDirection(0, 0, 1, w).normalize();
        Vec3 p = r.add(v.x, v.y, v.z), n = new Vec3(w.x, w.y, w.z);
        for (int i = 0; i < 2; i++) {
            float t = Mth.frac(age / 46F + i * 0.5F), q = size * 0.94F * t;
            d.at(p).face(n).rotX(90).ring(obi(HOSHI, 0.75F * on * (1 - t) * Math.min(1, t * 6)), Math.max(0, q - 0.022F * size), q + 0.022F * size);
        }
        if (hamon < 16) for (int i = 0; i < 4; i++) {
            float t = u((hamon + d.partial() - i * 1.6F) / 11F), q = size * 1.02F * CoreCurve.out(t);
            if (t > 0) d.at(p).face(n).rotX(90).ring(obi(i == 0 ? NANA[6] : HOSHI, on * (1 - t)).heat(1.4F), Math.max(0, q - 0.07F * size), q + 0.07F * size);
        }
        // 盾のとき、鏡の外へも夜の水が張る
        float g = o.guard();
        if (g > 0.05F) {
            d.at(p).face(n).rotX(90).ring(yozora(6, 1, 0.12F + 0.6F * (1 - g), 0.92F * g), size * 1.10F, size * (1.12F + 0.42F * g));
            d.at(p).face(n).rotX(90).ring(obi(HOSHI, 0.9F * g * on), size * (1.50F + 0.02F * Mth.sin(age * 0.4F)), size * 1.58F);
            for (int i = 0; i < 7; i++) {
                float a = age * 0.045F + i * Mth.TWO_PI / 7;
                m.transformPosition(Mth.cos(a) * size * 1.54F, Mth.sin(a) * size * 1.54F, 0.1F, v);
                d.billboard(hoshi(NANA[i], g * on), r.add(v.x, v.y, v.z), 0.55F, 0);
            }
        }
        d.billboard(ten(0.16F * on), p.add(n.scale(0.1)), size * 1.7F, 0);
    }

    // ------------------------------------------------------------ 裾の水

    @Override
    void under(FxDraw d, Vec3 at, float rad, float flare, float age, float p) {
        float e = 1 - Math.min(1, p), a = Math.min(1, p);
        // 裾からほどけて、水へ垂れる光の糸
        d.at(at).lathe(ito(9, 0.20F + 0.7F * e, 0.85F * a), 40, 6, (s, t, n) -> {
            n.set(rad * (0.98F + 0.16F * (1 - t) + 0.04F * Mth.sin(s * Mth.TWO_PI * 5 + age * 0.05F)), 0.02F + (1.7F + flare) * t, 1, 0.55F + 0.45F * t);
            n.erode = 0.55F * (1 - t) * (1 - t) + 0.35F * t * t;
        });
        // 足元の、どこにも繋がっていない水。空が映って、ゆっくり回る
        d.at(at).rotY(-age * 0.35F).lathe(yozora(5, 1, 0.9F * e, 0.94F * a), 56, 6, (s, t, n) -> {
            float lap = 1 + 0.05F * Mth.sin(s * Mth.TWO_PI * 5 + age * 0.05F) + 0.04F * Mth.sin(s * Mth.TWO_PI * 11 - age * 0.07F);
            n.set(rad * 1.95F * t * lap + 0.01F, -0.03F + 0.02F * Mth.sin(t * 14 - age * 0.18F), 1 - sm((t - 0.72F) / 0.28F), 1.04F);
        });
        for (int i = 0; i < 3; i++) {
            float t = Mth.frac(age / 58F + i / 3F);
            wa(d, at.add(0, 0.02, 0), rad * (0.55F + 1.65F * t), 0.035F, obi(HOSHI, 0.8F * a * Mth.sin(t * Mth.PI)));
        }
    }

    @Override
    void living(int age) {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        // 水に映った星が、離れて昇る
        if (age % 3 == 0) mote(c).at(r.add(0, 0.15, 0)).ring(3.0F, 1.6F).upward(6).speed(0.02F, 0.07F).drag(0.995F).turbulence(0.003F, 0.4F).life(40, 90).burst(2);
        if (age % 5 == 0) mote(c).at(age % 10 == 0 ? collar() : cuff(age / 5 % 2)).sphere(0.3F).upward(20).speed(0.03F, 0.09F).gravity(-0.0015F).drag(0.98F).life(30, 60).burst(1);
        // 袖口からひと雫。落ちて輪になる
        if (age % 34 == 0) {
            Vec3 q = cuff(age / 34 % 2);
            float ground = o.floor();
            drip(c, q, new Vec3(q.x, r.y + Math.max(ground, -3) + 0.05, q.z));
        }
        if (age % 90 == 45) shooting(c, r);
    }

    private static void drip(FxContext c, Vec3 from, Vec3 to) {
        int n = 13;
        c.draw(n, (d, t, a) -> d.billboard(hoshi(HOSHI, 1), from.lerp(to, t * t), 0.20F, 0));
        c.after(n, () -> c.draw(16, (d, t, a) -> {
            for (int i = 0; i < 2; i++) wa(d, to, 1.3F * CoreCurve.out(u(t * 1.2F - 0.2F * i)) + 0.02F, 0.03F, obi(HOSHI, 0.9F * (1 - t)));
        }));
    }

    /** ときどき、衣のまわりをひとつ、流れ星がかすめる */
    private static void shooting(FxContext c, Vec3 r) {
        float a0 = c.rand(0, Mth.TWO_PI), y0 = c.rand(7.5F, 10.5F), y1 = c.rand(2.0F, 4.5F), turn = c.rand(1.4F, 2.4F);
        FxRamp q = NANA[c.random.nextInt(7)];
        c.draw(11, (d, t, a) -> {
            FxPath p = new FxPath();
            for (int i = 0; i <= 10; i++) {
                float s = Mth.clamp(t * 1.25F - 0.30F * (1 - i / 10F), 0, 1), w = a0 + turn * s;
                p.add(r.x + Mth.cos(w) * 3.1, r.y + Mth.lerp(s, y0, y1), r.z + Mth.sin(w) * 3.1, 0.012F + 0.05F * i / 10F, i / 10F * (1 - t * t));
            }
            d.ribbon(obi(q, 1).heat(1.4F), p);
        });
    }

    // ------------------------------------------------------------ 舞

    private static void splash(FxContext c, Vec3 at, Vec3 dir, float wide, int n) {
        c.emit("water_droplet").ramp(HOSHI).glow(0.55F).bloom(0.2F).at(at).box(wide, 0.6F, wide * 0.6F).dir(dir, 40).speed(0.25F, 0.8F).gravity(0.045F).drag(0.98F).pickFrame().life(14, 30).size(0.03F, 0.085F).streak(1.2F).burst(n / 2);
        c.emit(FxStyle.spark().ramp(HOSHI)).glow(1).bloom(0.7F).at(at).box(wide, 0.7F, wide * 0.6F).dir(dir, 38).speed(0.25F, 0.95F).gravity(0.022F).drag(0.95F).life(14, 34).size(0.02F, 0.06F).streak(2.2F).burst(n);
        c.emit("water_mist").ramp(FxRamp.stops(0F, 0x18264E, 0.5F, 0x5C7CC0, 1F, 0xD0DEFA)).glow(0.2F).at(at).box(wide, 0.4F, wide * 0.6F).dir(dir, 50).speed(0.06F, 0.2F).drag(0.92F).life(18, 34).size(0.8F, 1.6F).alpha(0.32F, Curve.PUFF).burst(n / 9);
    }

    @Override
    void sweep(int side) {
        Vec3 f = forward(), me = o.who.position(), l = new Vec3(f.z, 0, -f.x);
        FxContext c = at(me.add(f.scale(3)), f);
        FxGround g = c.ground(13);
        float yaw = o.yaw();
        // 掬い上げられた夜が、弧になって走る: 裏地の布、足元の水、七筋の星
        c.draw(18, (d, t, age) -> {
            float r = 3.2F + 6.6F * CoreCurve.out(age / 12F), grow = CoreCurve.out(age / 4F), gone = CoreCurve.smooth((t - 0.40F) / 0.60F);
            for (int q = 0; q < 2; q++) {
                int layer = q;
                float tall = q == 0 ? 3.0F : 1.35F;
                d.at(me).cloth(q == 0 ? yozora(5, 1, 0.92F * gone, 0.96F) : maku(9, 1.2F, 0.16F + 0.80F * gone, 1), 46, 7, (s, w, n) -> {
                    float a = (yaw + side * (74 - 148 * s)) * Mth.DEG_TO_RAD, cut = Mth.clamp((grow * 1.3F - s) / 0.25F, 0, 1), belly = Math.min(1, Mth.sin(s * Mth.PI) * 2.0F), high = tall * cut * belly * (1 - 0.45F * gone) * (0.86F + 0.14F * Mth.sin(s * 23 + age * 0.35F));
                    float rr = r + (layer == 0 ? 1.5F * w * w - 0.5F * w : 0.45F + 0.7F * w) + 0.16F * Mth.sin(s * 31 - age * 0.5F) * w;
                    double x = -Mth.sin(a) * rr, z = Mth.cos(a) * rr;
                    n.set((float) x, (float) (g.height(me.x + x, me.z + z) - me.y) + 0.05F + high * w, (float) z);
                    n.heat = layer == 0 ? 1 : 0.55F + 0.6F * w;
                    n.erode = Mth.clamp((1 - cut) * 0.9F + (layer == 0 ? 0.10F * w * w * w : 0.35F * w * w), 0, 1);
                });
            }
            for (int i = 0; i < 7; i++) {
                FxPath p = new FxPath();
                float rr = r + 1.0F - 0.42F * i, lead = Math.min(1, grow * 1.05F), len = 0.55F + 0.35F * hash(i + 3), high = 0.45F + 0.36F * i + 0.5F * hash(i);
                for (int k = 0; k <= 26; k++) {
                    float s = Math.max(0, lead - len * (1 - k / 26F)), a = (yaw + side * (78 - 156 * s)) * Mth.DEG_TO_RAD;
                    double x = me.x - Mth.sin(a) * rr, z = me.z + Mth.cos(a) * rr;
                    p.add(x, g.height(x, z) + high, z, (0.02F + 0.075F * k / 26F) * (1 - 0.6F * t), k / 26F * (1 - gone));
                    if (k == 26) d.billboard(hoshi(NANA[i], 1 - gone), new Vec3(x, g.height(x, z) + high, z), 0.95F, 0);
                }
                d.ribbon(obi(NANA[i], 1).heat(1.3F), p);
            }
        });
        splash(c, me.add(f.scale(5.4)).add(0, 0.8, 0), l.scale(side).add(f).add(0, 0.55, 0).normalize(), 3.0F, 50);
        c.light(12, lamp, 1.5F, 9);
        if (o.mine()) {
            FxScreen.speedLines(0.28F, 5, 0xDCE6FF);
            FxScreen.radialBlur(0.10F, 5);
        }
    }

    /** 地に写る七つ星。順に灯って、線で結ばれ、消える */
    private static void onGround(FxContext c, Vec3 at, Vec3 f, float k, int life, FxGround g) {
        Vec3 r = new Vec3(-f.z, 0, f.x);
        Vec3[] h = new Vec3[7];
        for (int i = 0; i < 7; i++) {
            Vec3 p = at.add(r.scale((HOKUTO[i][0] + 2.2) * k)).add(f.scale(HOKUTO[i][1] * k));
            h[i] = new Vec3(p.x, g.height(p.x, p.z) + 0.10, p.z);
        }
        c.draw(life, (d, t, a) -> {
            float gone = sm((t - 0.55F) / 0.45F);
            for (int i = 0; i < 7; i++) {
                float in = u((a - i * 0.7F) / 2.5F);
                if (in <= 0) continue;
                d.billboard(hoshi(NANA[i], (1 - gone) * in), h[i].add(0, 0.12, 0), 1.7F - 0.9F * u((a - i * 0.7F) / 7), 0);
                d.at(h[i]).floor(ten(0.7F * (1 - gone) * in), 0.9F, 0.9F);
                Vec3 q = i == 6 ? null : h[i + 1];
                if (q != null) d.beam(obi(HOSHI, (1 - gone) * u((a - i * 0.7F - 1) / 2)).heat(1.2F), h[i], h[i].lerp(q, u((a - i * 0.7F) / 2)), 0.055F);
            }
            d.beam(obi(HOSHI, (1 - gone) * u((a - 3) / 2)).heat(1.2F), h[3], h[0], 0.055F);
        });
    }

    /** 冠のように立つ、夜の水。角は七の倍数 */
    private static void crown(FxContext c, Vec3 at, float wide, float tall, int life, FxGround g) {
        c.draw(life, (d, t, age) -> {
            float r = wide * (0.22F + 0.78F * CoreCurve.out(t)), h = tall * Mth.sin((float) Math.pow(t, 0.55) * Mth.PI) + 0.02F, gone = CoreCurve.smooth((t - 0.50F) / 0.50F);
            d.at(at).lathe(maku(10, 1.1F, 0.06F + 0.92F * gone, 1), 98, 9, (s, w, n) -> {
                float a = s * Mth.TWO_PI, horn = 0.5F + 0.5F * Mth.sin(a * 14 + 0.8F * Mth.sin(a * 3) + 1.6F * w), size = 0.72F + 0.28F * Mth.sin(a * 5 + 1);
                n.set(r * (0.80F + 0.62F * w * w), h * (float) Math.pow(w, 0.8) * (0.50F + 0.62F * horn * size), 1, 0.62F + 0.62F * w);
                n.erode = Mth.clamp(1.7F * w * w * (0.72F - horn), 0, 1);
            });
            d.at(at).lathe(yozora(4, 1, 0.06F + 0.92F * gone, 0.92F), 48, 6, (s, w, n) -> {
                n.set(r * (0.66F + 0.26F * w * w), h * 0.62F * w, 1, 1);
                n.erode = 0.55F * w * w;
            });
            d.groundRing(yozora(5, 1, 0.04F + 0.94F * gone, 0.92F), at, 0.05F, r * 1.15F, 0.05F, g);
            for (int i = 0; i < 3; i++) d.groundRing(obi(HOSHI, 0.95F * (1 - t)), at, r * (0.7F + 0.45F * i), r * (0.7F + 0.45F * i) + 0.13F, 0.03F, g);
        });
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 1.4, 0), wide * 1.3F, CoreCurve.out(t) * 0.9F, 0.16F, 0.65F * (1 - t)));
    }

    /** 高い所の口から、的へ注ぐ星の滝。thick は 1 で半径 2 ほど */
    private static void fallDraw(FxDraw d, Vec3 lip, Vec3 g, float a, float al, float thick, float reach) {
        FxPath p = new FxPath(), q = new FxPath();
        Vec3 bend = new Vec3(g.x, Math.max(lip.y, g.y + 6) + 0.6, g.z);
        for (int i = 0; i <= 16; i++) {
            float s = i / 16F * reach, t = 1 - s;
            Vec3 x = lip.scale(t * t).add(bend.scale(2 * s * t)).add(g.scale(s * s));
            float wide = Mth.lerp(s, 0.50F, 1.9F) * thick * (0.4F + 0.6F * al);
            p.add(x.x, x.y, x.z, wide, al);
            q.add(x.x, x.y, x.z, wide * 0.55F, al);
        }
        // 芯は暗い夜の水。まわりを七色の星の糸が撚れながら落ちる
        d.tube(yozora(2, 4, 0.85F * (1 - al), 0.92F).scrollA(0.002F, 0.10F), q, 14);
        d.tube(FxStyle.glow().ramp(HOSHI).heat(0.55F).glow(0.8F).bloom(0.3F).alpha(0.22F * al).soft(0.1F), p, 14);
        for (int i = 0; i < 14; i++) {
            FxPath z = new FxPath();
            float ph = i * Mth.TWO_PI / 14 + 0.6F * hash(i), far = 0.55F + 0.55F * hash(i + 20);
            for (int k = 0; k <= 16; k++) {
                float t0 = k / 16F * reach, t1 = 1 - t0, w = Mth.lerp(t0, 0.40F, 1.9F) * thick * far, g0 = ph + t0 * 2.6F - a * 0.10F;
                Vec3 x = lip.scale(t1 * t1).add(bend.scale(2 * t0 * t1)).add(g.scale(t0 * t0));
                z.add(x.x + Mth.cos(g0) * w, x.y, x.z + Mth.sin(g0) * w, (0.03F + 0.05F * hash(i + 40)) * (0.6F + 0.4F * thick), al * (0.35F + 0.65F * Mth.frac(t0 * 1.3F - a * 0.14F + hash(i + 60))));
            }
            d.ribbon(obi(NANA[i % 7], 1).heat(1.3F), z);
        }
        for (int i = 0; i < 18; i++) {
            float t0 = Mth.frac(a / 9F + hash(i)) * reach, t = 1 - t0, r = (float) Math.pow(t0, 1.3) * 1.7F * thick, z = i * 2.4F + a * 0.12F;
            Vec3 x = lip.scale(t * t).add(bend.scale(2 * t0 * t)).add(g.scale(t0 * t0)).add(Mth.cos(z) * r, 0, Mth.sin(z) * r);
            d.billboard(hoshi(NANA[i % 7], al), x, (0.40F + 0.40F * hash(i + 3)) * (0.7F + 0.3F * thick), 0);
        }
    }

    @Override
    void slam() {
        Vec3 f = forward(), me = o.who.position(), p = me.add(f.scale(5.5));
        FxContext c = at(p, f);
        FxGround g = c.ground(10);
        Vec3 hit = new Vec3(p.x, g.height(p.x, p.z) + 0.03, p.z);
        sound(hit, "otoshi", 1.6F, 1F);
        // 器の夜が、ひとかたまりで落ちる
        c.draw(9, (d, t, age) -> {
            o.hone.propMatrix(0, m);
            m.transformPosition(0, Hishaku.NAKA, -0.7F, v);
            Vec3 lip = o.rootAt(1).add(v.x, Math.max(v.y, 4.5F), v.z);
            fallDraw(d, lip, hit, age, u((1 - t) * 1.6F), 1.15F, u(0.35F + age / 2));
        });
        crown(c, hit, 5.4F, 3.6F, 22, g);
        onGround(c, hit, f, 0.62F, 34, g);
        splash(c, hit.add(0, 0.7, 0), UP, 2.6F, 90);
        if (!mizunoue()) c.debris(hit.add(0, 0.2, 0), UP, 50, 0.42F, 12, 0.22F);
        c.light(14, lamp, 2.4F, 14);
        FxScreen.shake(0.8F, 14, hit, 48);
        if (o.mine()) FxScreen.radialBlur(0.20F, 7);
    }

    /** 名無の背に立つ時、足元は土ではなく、星の水 */
    private boolean mizunoue() {
        return o.who instanceof dev.kiso.ninkai.entity.yasha.Yasha;
    }

    /** 足踏みは、土埃を立てない。夜の水が一枚、星を乗せて跳ね、輪になって引いてゆく */
    @Override
    void stamp() {
        Vec3 at = o.who.position();
        FxContext c = at(at, UP);
        FxGround g = c.ground(16);
        NkSounds.play(o.who.level(), at, "keshin.ashibyoushi", 1.5F, 1.12F);
        sound(at, "taki", 1.0F, 0.9F);
        for (int i = 0; i < 3; i++) {
            int k = i;
            c.after(1 + 3 * i, () -> c.draw(24, (d, t, age) -> {
                float r = (13 - 3 * k) * CoreCurve.out(t), q = 1 - CoreCurve.smooth((t - 0.2F) / 0.8F);
                d.groundRing(obi(k == 1 ? NANA[3] : HOSHI, q).heat(1.25F), at, r - 0.10F, r + 0.12F, 0.06F, g);
                if (k == 0) d.groundRing(yozora(9, 1, 0.06F, 0.9F * q), at, Math.max(0, r - 2.6F), r, 0.4F * (1 - t), g);
            }));
        }
        crown(c, new Vec3(at.x, g.height(at.x, at.z) + 0.03, at.z), 4.8F, 3.0F, 26, g);
        splash(c, at.add(0, 0.6, 0), UP, 3.0F, 80);
        mote(c).at(at.add(0, 0.6, 0)).ring(3, 1).upward(40).speed(0.2F, 0.8F).turbulence(0.03F, 0.5F).drag(0.94F).life(30, 80).burst(90);
        c.light(20, lamp, 3.0F, 14);
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 2.5, 0), 11, CoreCurve.out(t) * 0.9F, 0.14F, 0.6F * (1 - t)));
        FxScreen.shake(0.8F, 16, at, 60);
    }

    @Override
    void shield(FxContext c) {
        hamon = 0;
        Vec3 at = c.pos, n = c.dir;
        float hard = 0.5F + 0.5F * Mth.clamp(c.param(1, 5) / 12F, 0, 1);
        c.draw(13, (d, t, age) -> {
            for (int i = 0; i < 3; i++) {
                float g = CoreCurve.out(u(t * 1.4F - 0.20F * i)), r = 3.0F * hard * g + 0.05F;
                d.at(at).face(n).rotX(90).ring(obi(i == 1 ? NANA[3] : HOSHI, 1 - t).heat(1.3F), Math.max(0, r - 0.10F), r + 0.10F);
            }
            d.at(at).face(n).rotX(90).ring(yozora(4, 1, 0.10F + 0.88F * t, 1 - t * t), 0.02F, 2.2F * hard * CoreCurve.out(t * 1.5F));
            d.billboard(hoshi(HOSHI, 1 - t), at, 2.6F * hard * (1 - 0.6F * t), 0);
        });
        c.draw(7, (d, t, age) -> d.warpRing(at, 3.2F * hard, CoreCurve.out(t) * 0.9F, 0.2F, 0.5F * (1 - t)));
        // 受けた物は、星になって来た方へ返る
        mote(c).at(at).sphere(0.6F).dir(n, 60).speed(0.2F, 0.8F).drag(0.92F).life(14, 34).burst((int) (40 * hard));
        c.light(8, lamp, 2.2F * hard, 7);
        if (c.mine()) FxScreen.shake(0.25F * hard, 5);
    }

    @Override
    void fall() {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        NkSounds.play(o.who.level(), r.add(0, 4, 0), "keshin.ochiru", 1.3F, 0.85F);
        c.after(20, () -> NkSounds.play(o.who.level(), r.add(0, 7, 0), "keshin.men_ware", 1.2F, 1.1F));
        // 衣から星が離れて、元の空へ帰る
        for (int i = 0; i < 12; i++) {
            int k = i;
            c.after(i * 3, () -> mote(c).at(r.add(0, 1.5 + k * 0.6, 0)).box(1.7F, 1.4F, 1.7F).upward(9).speed(0.06F, 0.24F).gravity(-0.004F).drag(0.99F).life(50, 110).burst(12));
        }
        for (int i = 0; i < 7; i++) {
            float a = i * Mth.TWO_PI / 7;
            FxRamp q = NANA[i];
            Vec3 s = r.add(Mth.cos(a) * 1.8, 5 + 1.4 * Mth.sin(a * 2), Mth.sin(a) * 1.8);
            c.after(6 + i * 4, () -> c.draw(30, (d, t, age) -> {
                Vec3 p = s.add(0, 26 * t * t, 0);
                d.billboard(hoshi(q, Math.min(1, (1 - t) * 3)), p, 0.9F, 0);
                d.beam(obi(q, 0.8F * (1 - t)), s.add(0, 26 * Math.max(0, t - 0.10) * Math.max(0, t - 0.10), 0), p, 0.05F);
            }));
        }
        c.after(8, () -> {
            Vec3 g = new Vec3(r.x, r.y + o.floor() + 0.04, r.z);
            c.draw(26, (d, t, age) -> {
                for (int i = 0; i < 4; i++) wa(d, g, 5.2F * CoreCurve.out(u(t * 1.3F - 0.1F * i)) + 0.02F, 0.06F, obi(HOSHI, 0.9F * (1 - t)));
            });
        });
    }

    // ------------------------------------------------------------ 舞納め「星汲み」

    private static final float AIDA = 9;

    @Override
    void osame(FxContext c) {
        Vec3 at = c.target, dir = c.dir;
        FxContext a = at(at, dir);
        FxEngine.add(new Hoshikumi(this, at, dir, a.ground(16)));
        a.after(HIT + 9, () -> sound(at.add(0, 3, 0), "hoshi", 1.7F, 1.12F));
        a.after(HIT + 18, () -> sound(at.add(0, 3, 0), "taki", 2.2F, 1F));
        if (!stage(c, SKY, KAGE, "hoshi")) return;
        CutList l = CutList.of(o.who, JutsuRank.S);
        // 裾の水へ、柄杓を下ろす
        l.cut(11).from(l.me(-6.6, 1.0, 6.4)).to(l.me(-5.6, 0.8, 5.6)).look(l.me(-3.6, 2.6, 0.6)).lookTo(l.me(-3.8, 3.4, 0.4)).roll(4, -2).fov(-0.02F, 0.04F).wipe(Sakuga.Wipe.SUMI, 6, paper);
        // 掲げた先で、星が一つずつ灯る。空が柄杓になる
        l.cut(14).from(l.me(-5.4, 0.55, 3.6)).to(l.me(-5.0, 0.45, 4.6)).look(() -> o.rootAt(1).add(0, 9, 0)).lookTo(CutList.at(rel(at, dir, -2, 17, 1))).roll(-8, 4).fov(0.16F, 0.30F).free();
        // 的の向こうから、踊り手と空をいっしょに: 天の川を渡り、星をすくう
        l.cut(HIT - 27).from(CutList.at(rel(at, dir, 6.0, 1.2, 12))).to(CutList.at(rel(at, dir, 3.0, 0.9, 14.5))).look(CutList.at(rel(at, dir, -3.5, 12.0, -2))).lookTo(CutList.at(rel(at, dir, -1.0, 9.6, -2))).fov(0.24F, 0.14F).roll(-4, 2).free().wipe(Sakuga.Wipe.HARAI, 6, paper);
        // 的の足元から仰ぐ: 傾いて、こぼれる
        l.cut(11).from(CutList.at(rel(at, dir, 5.0, 0.7, -6.4))).to(CutList.at(rel(at, dir, 6.4, 0.9, -8.2))).look(CutList.at(rel(at, dir, 0, 8.6, 0))).lookTo(CutList.at(rel(at, dir, 0, 6.0, 0))).fov(0.24F, 0.14F).roll(9, 3).free();
        // 引いて、三つめ。湖ごと落ちる
        l.cut(20).from(CutList.at(rel(at, dir, -6.5, 0.7, 11))).to(CutList.at(rel(at, dir, -8.0, 0.6, 14.5))).look(CutList.at(rel(at, dir, 0, 7.4, -1))).lookTo(CutList.at(rel(at, dir, 0, 5.4, -1))).fov(0.16F, 0.26F).roll(-3, 0).free().wipe(Sakuga.Wipe.KIRI, 4, paper);
        l.cut(20).from(l.me(-10.2, 1.2, 3.4)).to(l.me(-11.0, 1.0, 4.0)).look(l.me(-3.0, 5.8, -0.6)).lookTo(l.me(-3.0, 4.2, -0.6)).fov(0.06F, 0.12F).roll(3, 0).wipe(Sakuga.Wipe.HIKARI, 7, paper);
        l.out(12);
        l.gaze(4, 8, () -> at.add(0, 4, 0), 0.7F).gaze(20, 9, () -> at.add(0, 15, 0), 0.85F, 4, 0).gaze(HIT, 3, () -> at.add(0, 4, 0), 0.9F, 0, 0.3F).gaze(HIT + 12, 4, () -> at.add(0, 9, 0), 0.8F).gaze(HIT + 18, 3, () -> at.add(0, 3, 0), 0.9F, 0, 0.4F).gaze(74, 9, () -> o.who.position().add(dir.scale(5)).add(0, 7, 0), 0.7F).gaze(86, 10, null, 0);
        l.play();
    }

    /** 空の七つ星が、そのまま柄杓になる。天の川をくぐって汲み、三度傾けて注ぐ */
    private static final class Hoshikumi extends FxNode {
        /** 時・右・上・傾き（度。0 で口が上） */
        private static final float[][] KAGI = {{8, -1.5F, 17.5F, 10}, {16, -5.5F, 18.0F, 52}, {25, -6.0F, 13.5F, 34}, {34, 0.5F, 13.0F, 2}, {41, 0.0F, 14.2F, 10}, {46, -0.6F, 13.2F, -62}, {50, -0.4F, 13.6F, -44}, {55, -0.8F, 12.8F, -88}, {59, -0.6F, 13.2F, -70}, {64, -1.6F, 12.0F, -138}, {74, -1.6F, 12.6F, -146}, {90, -1.0F, 20F, -120}};
        private static final float K = 1.22F;
        private final Yoru k;
        private final Vec3 at, dir, right;
        private final FxGround ground;
        private final Vec3[] h = new Vec3[7];

        Hoshikumi(Yoru k, Vec3 at, Vec3 dir, FxGround g) {
            super(KeshinLogic.MAI_TICKS + 10);
            this.k = k;
            this.at = new Vec3(at.x, g.height(at.x, at.z) + 0.04, at.z);
            this.dir = dir;
            right = new Vec3(-dir.z, 0, dir.x);
            ground = g;
        }

        private static float kagi(float t, int j) {
            if (t <= KAGI[0][0]) return KAGI[0][j];
            for (int i = 1; i < KAGI.length; i++) if (t < KAGI[i][0]) return Mth.lerp(sm((t - KAGI[i - 1][0]) / (KAGI[i][0] - KAGI[i - 1][0])), KAGI[i - 1][j], KAGI[i][j]);
            return KAGI[KAGI.length - 1][j];
        }

        private Vec3 star(float t, double hx, double hy) {
            float w = kagi(t, 3) * Mth.DEG_TO_RAD;
            double x = hx * K, y = hy * K, p = x * Mth.cos(w) - y * Mth.sin(w), q = x * Mth.sin(w) + y * Mth.cos(w);
            return at.add(right.scale(p + kagi(t, 1))).add(0, q + kagi(t, 2), 0);
        }

        @Override
        protected void tick() {
            FxContext c = k.at(at, UP);
            if (age >= 9 && age < 23 && (age - 9) % 2 == 0) {
                int i = (age - 9) / 2;
                k.sound(star(age, HOKUTO[i][0], HOKUTO[i][1]), "tomoru", 1.5F, 0.84F + 0.07F * i);
            }
            // 水に映った星が、足をさらって渦になる
            if (age >= 14 && age < HIT) {
                k.mote(c).at(at.add(0, 0.2, 0)).ring(8.0F, 1.6F).inward().speed(0.12F, 0.26F).attract(() -> at.add(0, 0.6, 0), 0.010F, 0.8F).drag(0.97F).life(16, 30).burst(5);
                if (age % 4 == 0) c.draw(20, (d, t, a) -> wa(d, at, 9.0F * (1 - t) + 0.1F, 0.05F, obi(HOSHI, 0.8F * Mth.sin(t * Mth.PI))));
            }
            for (int i = 0; i < 3; i++) if (age == HIT + (int) AIDA * i) {
                boolean last = i == 2;
                crown(c, at, last ? 8.8F : 5.0F + i, last ? 6.4F : 3.2F + 0.6F * i, last ? 22 : 16, ground);
                splash(c, at.add(0, 1, 0), UP, last ? 5 : 2.4F, last ? 180 : 60);
                c.light(last ? 30 : 16, 0xCFDCFF, last ? 3.4F : 2.0F, last ? 22 : 10);
                FxScreen.shake(last ? 1.4F : 0.6F, last ? 22 : 9, at, 70);
                if (last) {
                    c.debris(at.add(0, 0.2, 0), UP, 60, 0.7F, 28, 0.32F);
                    onGround(c, at, dir, 0.95F, 44, ground);
                    FxScreen.flash(0xE6EEFF, c.mine() ? 0.34F : 0.16F, 4);
                    // 七つの星も、器を離れて落ちる
                    for (int s = 0; s < 7; s++) spikes(c, s);
                }
            }
            if (age > HIT + 20 && age < 84) k.mote(c).at(at.add(0, 0.3, 0)).ring(6.5F, 4.0F).upward(5).speed(0.10F, 0.34F).gravity(-0.004F).drag(0.99F).life(40, 80).burst(7);
        }

        /** 落ちた星が、七方へ割れて立つ */
        private void spikes(FxContext c, int i) {
            float a = i * Mth.TWO_PI / 7 + 0.3F;
            Vec3 f = new Vec3(Mth.cos(a), 0.55, Mth.sin(a)).normalize(), p = at.add(Mth.cos(a) * 3.4, 0, Mth.sin(a) * 3.4), g = new Vec3(p.x, ground.height(p.x, p.z), p.z);
            c.draw(18, (d, t, age) -> {
                d.at(g).face(f).rotX(90).spike(ha(NANA[i]).uvA(2, 2).heat(1.2F).alpha(1 - t).erode(0.06F + 0.92F * t * t), 0.55F * (1 - 0.6F * t), 7.5F * CoreCurve.out(age / 3.5F), 5, 0, 0);
                d.billboard(hoshi(NANA[i], 1 - t), g.add(f.scale(7.0 * CoreCurve.out(age / 3.5F))), 2.2F * (1 - 0.5F * t), 0);
            });
        }

        @Override
        protected void render(FxDraw d, float age) {
            float out = sm((age - 80) / 16F), bones = sm((age - 20) / 6F) * (1 - out);
            // 足元の水。星空が映り、的へ向かって渦を巻く
            float water = sm((age - 6) / 16F) * (1 - out);
            if (water > 0.01F) {
                d.groundRing(yozora(6, 1, 0.03F + 0.95F * (1 - water), 0.95F), at, 0.02F, 9.2F * (0.3F + 0.7F * water), 0.02F, ground);
                float pull = u((age - 14) / 8F) * u((HIT + 2 - age) / 6F);
                if (pull > 0) for (int i = 0; i < 14; i++) {
                    FxPath p = new FxPath();
                    float t0 = Mth.frac(age / 22F + hash(i));
                    for (int j = 0; j <= 12; j++) {
                        float t = Mth.clamp(t0 - 0.22F * (1 - j / 12F), 0, 1), r = 9.0F * (1 - t), a = i * 0.449F + 3.6F * t * t + age * 0.02F;
                        double x = at.x + Mth.cos(a) * r, z = at.z + Mth.sin(a) * r;
                        p.add(x, ground.height(x, z) + 0.10, z, 0.02F + 0.06F * j / 12F, pull * j / 12F * Mth.sin(t0 * Mth.PI));
                    }
                    d.ribbon(obi(NANA[i % 7], 0.95F).heat(1.25F), p);
                }
            }
            for (int i = 0; i < 7; i++) h[i] = star(age, HOKUTO[i][0], HOKUTO[i][1]);
            // 柄と器の骨
            if (bones > 0.01F) {
                for (int i = 0; i < 6; i++) d.beam(obi(HOSHI, bones).heat(1.25F), h[i], h[i + 1], i < 3 ? 0.13F : 0.17F);
                d.beam(obi(HOSHI, bones).heat(1.25F), h[3], h[0], 0.13F);
            }
            for (int i = 0; i < 7; i++) {
                float in = u((age - 9 - i * 2) / 2F) * (1 - out), pop = 1 + 1.6F * (1 - u((age - 9 - i * 2) / 7F));
                if (in > 0) d.billboard(hoshi(NANA[i], in), h[i], (2.0F + 0.2F * Mth.sin(age * 0.4F + i)) * pop, 0);
            }
            // 天の川。汲まれるにつれて痩せる
            float river = sm((age - 8) / 12F) * (1 - sm((age - 24) / 18F));
            if (river > 0.01F) milky(d, age, river);
            float full = u((age - 22) / 16F) * (1 - 0.35F * u((age - HIT) / 4F) - 0.35F * u((age - HIT - 9) / 4F) - 0.30F * u((age - HIT - 18) / 8F));
            bowl(d, age, bones, full);
            // 星が器へ流れ込む
            if (age > 20 && age < 42) for (int i = 0; i < 26; i++) {
                float t = Mth.frac((age - 20) / 13F + hash(i)), al = Mth.sin(t * Mth.PI) * u((age - 20) / 4F) * u((42 - age) / 5F), q = t * t, q0 = Math.max(0, t - 0.15F);
                Vec3 mouth = h[0].lerp(h[3], 0.2 + 0.6 * hash(i + 11)), s = at.add(right.scale((hash(i + 5) - 0.72) * 46)).add(dir.scale((hash(i + 6) - 0.25) * 22)).add(0, 21 + 12 * hash(i + 7), 0);
                d.beam(obi(NANA[i % 7], al).heat(1.3F), s.lerp(mouth, q0 * q0), s.lerp(mouth, q), 0.10F);
                d.billboard(hoshi(NANA[i % 7], al), s.lerp(mouth, q), 0.6F, 0);
            }
            // 三度の滝
            for (int i = 0; i < 3; i++) {
                float t = age - (HIT + AIDA * i - 3.5F), life = i == 2 ? 15 : 8;
                if (t < 0 || t > life) continue;
                Vec3 lip = h[0].lerp(h[3], 0.10);
                fallDraw(d, lip, at, age, u((life - t) / (life * 0.55F)), i == 2 ? 2.6F : 1.0F + 0.35F * i, u(t / 3.5F));
            }
        }

        /** 斜めに空を渡る星の川 */
        private void milky(FxDraw d, float age, float al) {
            for (int i = 0; i < 90; i++) {
                float s = hash(i * 3 + 1), t = (hash(i * 3 + 2) + hash(i * 3 + 7) + hash(i * 3 + 9)) / 3 - 0.5F;
                Vec3 p = at.add(right.scale(-30 + 56 * s)).add(dir.scale(9 + 10 * t)).add(0, 14 + 20 * s + 15 * t, 0);
                d.billboard(hoshi(NANA[i % 7], al * (0.5F + 0.5F * Mth.sin(age * 0.35F + i))), p, 0.35F + 0.75F * hash(i + 200) * hash(i + 201), 0);
            }
            for (int i = 0; i < 9; i++) {
                float s = (i + 0.5F) / 9;
                d.billboard(ten(0.13F * al), at.add(right.scale(-30 + 56 * s)).add(dir.scale(10)).add(0, 14 + 20 * s, 0), 8.5F + 2 * hash(i), 0);
            }
        }

        /** 器: 夜の水の膜。汲んだ星が透ける */
        private void bowl(FxDraw d, float age, float al, float full) {
            if (al <= 0.01F) return;
            Vec3 c = h[0].add(h[1]).add(h[2]).add(h[3]).scale(0.25);
            for (int s = -1; s <= 1; s += 2) {
                int z = s;
                d.at(c).cloth(maku(2, 2, 0.10F, 0.66F * al).glow(0.45F + 0.4F * full), 14, 9, (a, b, n) -> {
                    double deep = 2.0 * Math.sqrt(Math.max(0, 1 - (2 * a - 1) * (2 * a - 1))) * Math.sqrt(Math.max(0, 1 - b * b * b));
                    Vec3 p = h[0].lerp(h[3], a).lerp(h[1].lerp(h[2], a), b).subtract(c).add(dir.scale(z * deep));
                    n.set((float) p.x, (float) p.y, (float) p.z);
                });
            }
            if (full <= 0.02F) return;
            d.billboard(ten(0.75F * full * al), c, 3.6F, 0);
            for (int i = 0; i < 34; i++) {
                if (i / 34F > full) break;
                Vec3 p = star(age, (hash(i) - 0.5) * 3.2, (hash(i + 40) - 0.58) * 2.2).add(dir.scale((hash(i + 80) - 0.5) * 2.6));
                d.billboard(hoshi(NANA[i % 7], al * (0.7F + 0.3F * Mth.sin(age * 0.5F + i))), p, 0.5F + 0.5F * hash(i + 9), 0);
            }
        }
    }
}
