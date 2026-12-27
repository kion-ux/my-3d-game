package dev.kiso.ninkai.client.keshin;

import com.mojang.blaze3d.vertex.PoseStack;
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
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.keshin.KeshinLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 遠鳴（雷）: 二本の桴と、腰の前に一列に浮く太鼓の皮。打った順に、地へ雷が落ちる */
final class Enrai extends Hashira {
    /** 藍の縁 → 冴えた青 → 薄い金 → 白 */
    static final FxRamp RAI = FxRamp.stops(0F, 0x0B1040, 0.28F, 0x2A48C8, 0.52F, 0x6FB0FF, 0.72F, 0xF2E6A8, 0.88F, 0xFFFBE6, 1F, 0xFFFFFF);
    static final FxRamp RAI_DEEP = FxRamp.stops(0F, 0x05061A, 0.40F, 0x141C5A, 0.75F, 0x3454B8, 1F, 0x9CC4FF);
    private static final FxRamp KUMO = FxRamp.stops(0F, 0x0A0C1C, 0.35F, 0x20264A, 0.7F, 0x4A5688, 1F, 0x9FB2DC);
    private static final FxRamp KOGE = FxRamp.stops(0F, 0x06070E, 0.55F, 0x161A2E, 0.85F, 0x3A56B8, 1F, 0xD8E8FF);
    private static final SkyTone SKY = SkyTone.of(0x05060F, 0x181C3E, 0x4C5C98).glow(0xE8EEFF, 0.55F).streak(0x8FB4FF, 0.25F).cloud(0.95F, 0x080A16, 0x5A6AA4).land(0x8C9CE0, 0.42F, 0.34F);
    private static final Kage KAGE = Kage.of(0xF4EFD0, 0x07081A, 0x3C68FF, 2).flip(1);
    /** 五つの皮の、中心からの並び（右へ・高さ・前へ・大きさ・傾き） */
    private static final float[][] ROW = {{-3.15F, 4.05F, 1.70F, 0.66F}, {-1.72F, 3.55F, 2.45F, 0.84F}, {0, 3.30F, 2.75F, 1.02F}, {1.72F, 3.55F, 2.45F, 0.84F}, {3.15F, 4.05F, 1.70F, 0.66F}};
    private static final float[] RIM = {1.00F, 0.05F, 1.09F, 0.03F, 1.10F, -0.10F, 1.04F, -0.16F, 0.94F, -0.13F};
    private static final float[] STICK = {0, 2.95F, 0.10F, 2.91F, 0.145F, 2.80F, 0.14F, 2.60F, 0.095F, 2.44F, 0.10F, 1.6F, 0.12F, 0.0F, 0.125F, -0.62F, 0.10F, -0.70F, 0, -0.73F};
    private static final float[] HOLD = {0.135F, 0.34F, 0.15F, 0.30F, 0.15F, 0.10F, 0.135F, 0.06F};
    private final float[] ring = new float[5];
    private final Honoo.Ato[] ato = {new Honoo.Ato(), new Honoo.Ato()};
    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();
    private final FxStyle bolt = FxStyle.strip().ramp(RAI).glow(0.20F).heat(1.5F).bloom(0.8F).soft(0), thin = FxStyle.strip().ramp(RAI).glow(1).heat(1.2F).bloom(1).soft(0), cloud, cloudDeep;

    Enrai(Odori o) {
        super(o, RAI, RAI_DEEP, "smoke");
        lamp = 0xA8C4FF;
        ink = 0x07081A;
        paper = 0xE4DFC0;
        cloud = FxStyle.tile("smoke", "noise").uvA(3, 1).scrollA(0.012F, -0.02F).uvB(4, 2).scrollB(-0.01F, -0.016F).ramp(KUMO).glow(0).bloom(0).lit(0.4F).edge(0.15F, 0.35F).soft(0.4F);
        cloudDeep = cloud.copy().heat(0.55F);
    }

    @Override
    SkyTone sky() {
        return SKY;
    }

    @Override
    FxEmitter mote(FxContext c) {
        return c.emit("bolt_spark").ramp(RAI).glow(0.8F).bloom(0.7F).randomStart().size(0.10F, 0.24F);
    }

    // ------------------------------------------------------------ 太鼓の列と桴

    /** 太鼓 i の置き場（根元から見た座標） */
    private Matrix4f drum(int i, float time, Hone now, Matrix4f q) {
        float[] a = ROW[i];
        float on = now.open[0], hum = ring[i], drift = 0.07F * Mth.sin(time * 0.07F + i * 1.3F), yaw = o.yaw() * Mth.DEG_TO_RAD;
        // 目の内から見る時は、視野の下に五つの皮が並ぶ所まで、前へ出しておく
        boolean in = o.eyes();
        q.identity().rotateY(-yaw).translate(-a[0] * (0.6F + 0.4F * on) * (in ? 1.25F : 1), a[1] + drift - 0.30F * hum + (in ? 0.9F : 0), a[2] - 0.10F * hum + (in ? 3.0F : 0));
        // 皮は舞い手の方へ、少し起きて向く
        return q.rotateY(a[0] * -0.20F).rotateX(-0.88F).scale(a[3] * (0.25F + 0.75F * on));
    }

    static void head(Nui.Fude f, Matrix4f q, float dent, boolean far) {
        int segs = far ? 14 : 26;
        Katachi.disc(f, q, 1.0F, 0.04F, -0.16F * dent, segs, 256, 256, 250, 1);
        Katachi.disc(f, q, 0.96F, -0.10F, 0, segs, 256, 256, 180, -1);
        Katachi.lathe(f, q, RIM, segs, 516, 4, 504, 248, 1, 0);
        // 鋲の代わりの、金の房どめ
        for (int i = 0; i < (far ? 6 : 12); i++) {
            float a = i * Mth.TWO_PI / (far ? 6 : 12);
            Katachi.box(f, q, Mth.sin(a) * 1.10F, -0.04F, Mth.cos(a) * 1.10F, 0.035F, 0.05F, 0.035F, GOLD, GOLD, GOLD, false);
        }
    }

    private static final float[] GOLD = {540, 400, 60, 60};

    @Override
    void tick() {
        for (int i = 0; i < 5; i++) ring[i] *= 0.72F;
    }

    @Override
    void props(Nui.Fude f, float partial, float ox, float oy, float oz) {
        boolean far = ox * ox + oz * oz > 26 * 26;
        float time = o.who.tickCount + partial;
        for (int s = 0; s < 2; s++) {
            o.now.propMatrix(s, m);
            m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
            Katachi.lathe(f, m, STICK, far ? 7 : 12, 516, 262, 500, 116, 1, 0);
            Katachi.lathe(f, m, HOLD, far ? 7 : 12, 516, 390, 500, 116, 1, 0);
        }
        if (o.now.open[0] < 0.04F) return;
        for (int i = 0; i < 5; i++) {
            drum(i, time, o.now, m);
            m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
            head(f, m, ring[i] * Mth.cos(time * 2.6F), far);
        }
    }

    /** 皮 i を打つ。鳴って、へこんで、光る */
    private void beat(int i, float loud) {
        ring[i] = 1;
        drum(i, o.who.tickCount, o.hone, m);
        m.transformPosition(0, 0.1F, 0, v);
        m.transformDirection(0, 1, 0, w);
        Vec3 p = o.rootAt(1).add(v.x, v.y, v.z), n = new Vec3(w.x, w.y, w.z).normalize();
        float big = ROW[i][3];
        FxContext c = at(p, n);
        FxStyle wave = FxStyle.ring(0.86F, 0.12F).ramp(RAI).glow(0.8F).bloom(0.8F).soft(0);
        c.draw(7, (d, t, age) -> d.at(p).face(n).quad(wave.alpha(1 - t), big * (2.0F + 2.6F * CoreCurve.out(t)), big * (2.0F + 2.6F * CoreCurve.out(t))));
        mote(c).at(p).dir(n, 55).speed(0.2F, 0.5F).drag(0.9F).life(5, 10).burst(7);
        c.light(5, lamp, 2.0F * loud, 6);
        NkSounds.play(o.who.level(), p, "keshin.toonari.kawa", loud, 1.42F - 0.42F * big);
    }

    // ------------------------------------------------------------ 立っている間

    /** 裾の下は、低く巻く雲。中で時々光る */
    @Override
    void under(FxDraw d, Vec3 at, float rad, float flare, float age, float p) {
        float e = 0.8F * (1 - Math.min(1, p));
        for (int q = 0; q < 3; q++) {
            float big = rad * (0.62F + 0.26F * q), k = q;
            d.at(at.add(0, 0.35 + 0.32 * (2 - q), 0)).lathe((q == 0 ? cloudDeep : cloud).erode(0.12F + e), 34, 7, (u, h, n) -> {
                float a = h * Mth.PI, lump = 1 + 0.16F * Mth.sin(u * Mth.TWO_PI * 5 + k * 2 + age * 0.05F) + 0.07F * Mth.sin(u * Mth.TWO_PI * 11 - age * 0.09F);
                n.set((big + 0.62F * Mth.sin(a)) * lump, -0.42F * Mth.cos(a) * lump, 1, 0.30F + 0.55F * h);
            });
        }
        int beat = (int) age / 3;
        if (beat % 5 == 0 || beat % 7 == 0) {
            float a = beat * 2.4F;
            Vec3 x = at.add(Mth.cos(a) * rad, 0.5, Mth.sin(a) * rad), y = at.add(Mth.cos(a + 1.5F) * rad * 1.1, 0.25, Mth.sin(a + 1.5F) * rad * 1.1);
            d.bolt(thin, x, y, 0.05F, 0.20F, 2, beat);
        }
    }

    @Override
    void living(int age) {
        FxContext c = at(o.rootAt(1), UP);
        if (age % 6 == 0) c.emit("smoke_billow").ramp(KUMO).matte().at(o.rootAt(1).add(0, 0.4, 0)).ring(2.2F, 0.5F).orbit(UP, 3).speed(0.01F, 0.03F).drag(0.97F).life(24, 40).size(0.5F, 0.9F).alpha(0.6F, Curve.PUFF).burst(1);
        // 空の襟と袖口から、静電気だけが散る
        if (age % 6 == 0) mote(c).at(age % 12 == 0 ? collar() : cuff(age / 6 % 2)).sphere(0.35F).upward(60).speed(0.03F, 0.12F).drag(0.92F).life(4, 8).burst(2);
        if (age % 47 == 0) NkSounds.play(o.who, "keshin.toonari.tooi", 0.5F, 1F);
    }

    @Override
    void trails(FxDraw d, float age, Vec3 r, Hone now) {
        Furi act = o.swinging();
        for (int s = 0; s < 2; s++) {
            now.propMatrix(s, m);
            m.transformPosition(0, 2.8F, 0, v);
            if ((act == Furi.NAGI && s == 0 || act == Furi.KAESHI && s == 1 || act == Furi.OTOSHI) && o.actAge() >= act.hit - 4 && o.actAge() <= act.hit + 2) {
                m.transformPosition(0, 1.5F, 0, w);
                ato[s].add(r.add(w.x, w.y, w.z), r.add(v.x, v.y, v.z), age, 1);
            }
            ato[s].draw(d, bolt.glow(0.35F), age, 6);
            // 桴の先に宿る小さな雷
            if (o.fallAge < 0 && o.propBurn < 0.5F && ((int) age / 2 + s * 3) % 4 == 0) {
                Vec3 p = r.add(v.x, v.y, v.z);
                int seed = (int) age / 2 * 31 + s;
                d.bolt(thin, p, p.add((hash(seed) - 0.5) * 1.2, (hash(seed + 1) - 0.3) * 1.1, (hash(seed + 2) - 0.5) * 1.2), 0.035F, 0.22F, 1, seed);
            }
        }
        for (int i = 0; i < 5; i++) if (ring[i] > 0.1F) {
            drum(i, age, now, m);
            m.transformPosition(0, 0.12F, 0, v);
            d.billboard(FxStyle.glow().ramp(RAI).heat(0.9F).bloom(0.6F).alpha(0.7F * ring[i]).soft(0), r.add(v.x, v.y, v.z), ROW[i][3] * 3.0F, 0);
        }
    }

    static float hash(int n) {
        int h = (n ^ n >>> 15) * 0x2C1B3C6D;
        h = (h ^ h >>> 12) * 0x297A2D39;
        return (h >>> 15 & 0xFFFF) / 65536F;
    }

    // ------------------------------------------------------------ 落雷

    /** 天から地へ一本。上から下へ走り、打ち直して、焼け跡を残す */
    private void strike(FxContext c, Vec3 to, float high, float big, int delay, int seed) {
        Vec3 from = to.add((hash(seed) - 0.5) * high * 0.5, high, (hash(seed + 1) - 0.5) * high * 0.5);
        Vec3[] p = kink(from, to, 9, high * 0.085, seed), q = kink(from.add(0.4, 0, -0.3), to, 8, high * 0.07, seed + 91);
        c.draw(delay, 9, (d, t, age) -> {
            float run = CoreCurve.clamp(age / 1.4F), pulse = age < 1.5F ? 1 : age < 2.6F ? 0.25F : age < 4.4F ? 0.85F : 1 - CoreCurve.smooth((age - 4.4F) / 4.4F);
            line(d, bolt, p, 0.12F * big * pulse, 0.26F * big * pulse, run);
            if (age > 1.2F) {
                line(d, bolt, q, 0.05F * big * pulse, 0.10F * big * pulse, 1);
                for (int i = 0; i < 4; i++) {
                    Vec3 b = p[2 + i * 2 % 7], e = b.add((hash(seed + i * 9) - 0.5) * 5 * big, -1.5 - 2 * hash(seed + i * 9 + 3), (hash(seed + i * 9 + 5) - 0.5) * 5 * big);
                    line(d, thin, kink(b, e, 4, 0.5, seed + i * 5), 0.07F * big * pulse, 0.01F, 1);
                }
            }
        });
        c.after(delay + 1, () -> {
            FxGround g = c.ground(10);
            c.draw(8, (d, t, age) -> {
                for (int i = 0; i < 6; i++) {
                    float a = i * 1.047F + seed, r = 2.4F * big * CoreCurve.out(age / 3F);
                    Vec3 e = to.add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
                    d.bolt(thin.alpha(1 - t), to.add(0, 0.12, 0), new Vec3(e.x, g.height(e.x, e.z) + 0.12, e.z), 0.07F * big, 0.16F, 2, seed + i + (int) (age / 2) * 7);
                }
            });
            c.decal(FxStyle.sprite("bolt_branch").ramp(KOGE).glow(0.25F), to.add(0, 0.02, 0), 2.4F * big, seed * 57F % 360, 180);
            mote(c).at(to.add(0, 0.3, 0)).upward(62).speed(0.25F, 0.8F).gravity(0.04F).drag(0.93F).life(7, 16).burst((int) (12 * big));
            c.emit("smoke_billow").ramp(KUMO).matte().at(to.add(0, 0.3, 0)).ring(0.6F, 0.4F).outward().speed(0.10F, 0.3F).lift(0.03F).drag(0.9F).life(16, 30).size(0.6F * big, 1.1F * big).burst((int) (6 * big));
            c.debris(to.add(0, 0.2, 0), UP, (int) (10 * big), 0.40F * big, 8, 0.20F);
            c.light(6, lamp, 3.0F * big, 10);
            FxScreen.shake(0.28F * big, 6, to, 30);
        });
    }

    static Vec3[] kink(Vec3 a, Vec3 b, int n, double amp, int seed) {
        Vec3[] p = new Vec3[n + 1];
        Vec3 d = b.subtract(a), e = d.normalize(), x = (Math.abs(e.y) > 0.9 ? new Vec3(1, 0, 0) : UP).cross(e).normalize(), z = e.cross(x);
        p[0] = a;
        p[n] = b;
        for (int i = 1; i < n; i++) {
            float t = (i + (hash(seed + i * 5) - 0.5F) * 0.6F) / n, side = (i % 2 == 0 ? 1 : -1) * (0.35F + 0.9F * hash(seed + i * 7)), th = hash(seed) * 6.28F + (hash(seed + i * 11) - 0.5F) * 1.8F;
            p[i] = a.add(d.scale(t)).add(x.scale(Mth.cos(th) * amp * side)).add(z.scale(Mth.sin(th) * amp * side));
        }
        return p;
    }

    private static void line(FxDraw d, FxStyle s, Vec3[] p, float w0, float w1, float run) {
        if (Math.max(w0, w1) < 0.006F) return;
        FxPath path = new FxPath();
        float n = (p.length - 1) * run;
        for (int i = 0; i < p.length && i <= n; i++) path.add(p[i].x, p[i].y, p[i].z, Mth.lerp(i / (p.length - 1F), w0, w1), 1F);
        int k = (int) n;
        if (k < p.length - 1) {
            Vec3 q = p[k].lerp(p[k + 1], n - k);
            path.add(q.x, q.y, q.z, Mth.lerp(run, w0, w1), 1F);
        }
        if (path.size() > 1) d.ribbon(s, path);
    }

    /** 薙ぎ: 列の端から順に打ち、同じ順で地に五本 */
    @Override
    void sweep(int side) {
        Vec3 me = o.who.position();
        FxContext c = at(me, forward());
        FxGround g = c.ground(13);
        float yaw = o.yaw();
        for (int k = 0; k < 5; k++) {
            int i = side > 0 ? k : 4 - k;
            float a = (yaw + side * (52 - 26 * k)) * Mth.DEG_TO_RAD, r = k % 2 == 0 ? 6.0F : 7.4F;
            double x = me.x - Mth.sin(a) * r, z = me.z + Mth.cos(a) * r;
            c.after(k == 0 ? 0 : (k + 1) / 2, () -> beat(i, 0.8F));
            strike(c, new Vec3(x, g.height(x, z), z), 11 + 2 * (k % 2), 0.95F, k / 2, (o.seed + o.who.tickCount * 7) + k * 13);
        }
        if (o.mine()) {
            FxScreen.flash(0xD8E6FF, 0.16F, 3);
            FxScreen.speedLines(0.25F, 4, 0xDCE8FF);
        }
    }

    /** 打ち下ろし: 五つを一度に鳴らし、太い一本が正面に落ちて、地を這って散る */
    @Override
    void slam() {
        Vec3 f = forward(), me = o.who.position(), p = me.add(f.scale(5.5));
        FxContext c = at(p, f);
        FxGround g = c.ground(13);
        Vec3 hit = new Vec3(p.x, g.height(p.x, p.z), p.z);
        sound(hit, "otoshi", 1.6F, 1F);
        for (int i = 0; i < 5; i++) beat(i, 0.5F);
        int seed = (o.seed + o.who.tickCount * 7);
        strike(c, hit, 20, 2.6F, 0, seed);
        for (int i = 0; i < 9; i++) {
            float a = i * Mth.TWO_PI / 9 + 0.2F, r = 5.5F + 2.2F * hash(seed + i);
            Vec3 e = hit.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), end = new Vec3(e.x, g.height(e.x, e.z) + 0.1, e.z);
            Vec3[] q = kink(hit.add(0, 0.15, 0), end, 8, 0.5, seed + i * 3);
            for (int k = 1; k < q.length; k++) q[k] = new Vec3(q[k].x, g.height(q[k].x, q[k].z) + 0.14, q[k].z);
            c.draw(1 + i % 2, 12, (d, t, age) -> line(d, bolt, q, 0.20F * (1 - t), 0.04F * (1 - t), CoreCurve.clamp(age / 3F)));
        }
        burst(c, hit, 7);
        FxScreen.shake(0.9F, 14, hit, 50);
        if (o.mine()) {
            FxScreen.flash(0xE4EEFF, 0.30F, 4);
            FxScreen.radialBlur(0.24F, 7);
        }
    }

    private void burst(FxContext c, Vec3 at, float wide) {
        c.draw(9, (d, t, age) -> d.warpRing(at.add(0, 1.6, 0), wide * 1.2F, CoreCurve.out(t) * 0.9F, 0.18F, 0.8F * (1 - t)));
        c.emit("smoke_billow").ramp(KUMO).matte().at(at.add(0, 0.5, 0)).ring(1.4F, 0.8F).outward().speed(0.35F, 0.8F).lift(0.03F).drag(0.86F).life(20, 40).size(1.0F, 2.0F).burst(26);
        c.debris(at.add(0, 0.2, 0), UP, 60, 0.75F, 24, 0.28F);
        c.light(12, lamp, 4.0F, 14);
    }

    @Override
    void fall() {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        NkSounds.play(o.who.level(), r.add(0, 4, 0), "keshin.ochiru", 1.3F, 1.05F);
        c.after(20, () -> NkSounds.play(o.who.level(), r.add(0, 7, 0), "keshin.men_ware", 1.2F, 0.9F));
        c.emit("smoke_billow").ramp(KUMO).matte().at(r.add(0, 3.6, 0)).box(1.2F, 3, 1.2F).upward(50).speed(0.05F, 0.2F).drag(0.95F).life(26, 50).size(0.7F, 1.4F).alpha(0.8F, Curve.PUFF).burst(26);
        for (int i = 0; i < 6; i++) c.after(i * 4, () -> mote(c).at(r.add(0, 6 - c.rand(0, 5), 0)).box(1.4F, 0.6F, 1.4F).upward(80).speed(0.04F, 0.2F).drag(0.92F).life(5, 11).burst(8));
    }

    // ------------------------------------------------------------ 舞納め「遠雷八つ打ち」

    @Override
    void osame(FxContext c) {
        Vec3 at = c.target, dir = c.dir;
        FxEngine.add(new Yatsu(this, at, dir, at(at, dir).ground(16)));
        if (!stage(c, SKY, KAGE, "yatsu")) return;
        CutList l = CutList.of(o.who, JutsuRank.S);
        l.cut(13).from(l.me(1.0, 0.7, 8.2)).to(l.me(0.2, 0.5, 9.0)).look(l.me(-3.0, 6.6, -1.0)).roll(-5, 1).fov(0.0F, -0.04F).wipe(Sakuga.Wipe.KIRI, 5, paper);
        // 雲の下に並ぶ八つの大太鼓を、列の端から見通す
        l.cut(14).from(CutList.at(rel(at, dir, -13, 5.0, -6))).to(CutList.at(rel(at, dir, -11, 6.4, -7))).look(CutList.at(rel(at, dir, 2, 11.0, 1))).lookTo(CutList.at(rel(at, dir, 4, 11.4, 1))).roll(9, 4).fov(0.16F, 0.20F).free();
        // 雷が一歩ずつ的へ歩いてくる。地を這う高さで
        l.cut(HIT - 27).from(CutList.at(rel(at, dir, 9, 1.3, 5))).to(CutList.at(rel(at, dir, 8, 1.8, 7))).look(CutList.at(rel(at, dir, -1, 3.4, -4))).lookTo(CutList.at(rel(at, dir, 0, 4.4, 0))).fov(0.18F, 0.12F).roll(-4, 2).free().wipe(Sakuga.Wipe.YABURE, 5, paper);
        l.cut(20).from(CutList.at(rel(at, dir, 13, 1.6, -13))).to(CutList.at(rel(at, dir, 14, 1.2, -15))).look(CutList.at(rel(at, dir, 0, 6.6, 0))).lookTo(CutList.at(rel(at, dir, 0, 5.4, 0))).fov(0.16F, 0.24F).roll(4, 0).free();
        farewell(l, Sakuga.Wipe.SUMI);
        l.gaze(3, 8, () -> at.add(0, 10.5, 0), 0.7F).gaze(20, 8, () -> at.add(dir.scale(-3)).add(0, 5, 0), 0.7F).gaze(38, 5, () -> at.add(0, 11.5, 0), 0.8F, 4, 0).gaze(HIT, 3, () -> at.add(0, 3, 0), 0.9F, 0, 0.35F).gaze(58, 6, () -> at.add(0, 7, 0), 0.6F).gaze(70, 9, () -> o.who.position().add(dir.scale(5)).add(0, 6.2, 0), 0.7F).gaze(84, 10, null, 0);
        l.play();
    }

    /** 八つの大太鼓が、的の上に一列に浮く。端から打つたびに雷が的へ一歩近づき、最後に八つが一度に鳴る */
    private static final class Yatsu extends FxNode {
        static final int[] BEAT = {16, 20, 24, 27, 30, 33, 35, 37};
        private final Enrai k;
        private final Vec3 at, dir;
        private final FxGround ground;
        private final Matrix4f m = new Matrix4f();
        private final int seed;

        Yatsu(Enrai k, Vec3 at, Vec3 dir, FxGround g) {
            super(KeshinLogic.MAI_TICKS);
            this.k = k;
            this.at = at;
            this.dir = dir;
            ground = g;
            seed = k.o.seed + k.o.who.tickCount * 7 + 400;
        }

        private float big(int i) {
            return 1.35F + 0.13F * i;
        }

        /** 太鼓 i の中心。まっすぐな一列が、奥へ向かって少しずつ大きく高くなる */
        private Vec3 drum(int i, float t) {
            float e = CoreCurve.back(CoreCurve.clamp((t - 5 - i * 0.8F) / 7F)), side = (i - 3.5F) * 3.1F;
            float fall = t > HIT + 8 ? (t - HIT - 8 - i % 3) : 0;
            return rel(at, dir, side, 10.2 + 0.25 * i + (1 - e) * 9 - (fall > 0 ? 0.030 * fall * fall : 0), 3.2);
        }

        /** 歩いてくる雷の足 i */
        private Vec3 step(int i) {
            float back = (7 - i) * 1.35F;
            Vec3 p = rel(at, dir, (i % 2 == 0 ? 1 : -1) * (0.7 + back * 0.28), 0, -back);
            return new Vec3(p.x, ground.height(p.x, p.z), p.z);
        }

        private float hit(int i, float t) {
            float a = t - BEAT[i], b = t - HIT;
            return Math.max(a >= 0 ? (float) Math.exp(-a * 0.35F) : 0, b >= 0 ? (float) Math.exp(-b * 0.25F) : 0);
        }

        @Override
        protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
            float t = age + partial;
            if (t < 5) return;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Nui.Fude f = Nui.fude(buffers, Keshin.TOONARI, Nui.FAN, LevelRenderer.getLightColor(k.o.who.level(), BlockPos.containing(at.add(0, 9, 0))));
            f.inner = 0.7F;
            float yaw = (float) Mth.atan2(dir.x, dir.z);
            for (int i = 0; i < 8; i++) {
                if (t < 5 + i * 0.8F) continue;
                float h = hit(i, t);
                f.burn = CoreCurve.clamp((t - 64 - i % 3 * 3) / 14F);
                if (f.gone()) continue;
                Vec3 p = drum(i, t).subtract(cam);
                // 皮は手前の下、舞い手の方を向く
                m.translation((float) p.x, (float) p.y - 0.35F * h, (float) p.z).rotateY(yaw + Mth.PI).rotateX(1.95F + 0.05F * Mth.sin(t * 0.2F + i)).scale(big(i));
                head(f, m, h * Mth.cos(t * 2.4F), false);
            }
        }

        @Override
        protected void tick() {
            for (int i = 0; i < 8; i++) if (age == BEAT[i]) {
                Vec3 p = drum(i, age);
                NkSounds.play(k.o.who.level(), p.add(0, -4, 0), "keshin.toonari.oodaiko", 1.2F + 0.08F * i, 1.10F - 0.045F * i);
                k.strike(k.at(step(i), dir), step(i), 11, 1.15F + 0.10F * i, 0, seed + i * 17);
            }
            if (age == HIT) {
                FxContext c = k.at(at, dir);
                for (int i = 0; i < 8; i++) {
                    Vec3 p = drum(i, age);
                    Vec3[] q = kink(p, at.add(0, 0.4, 0), 9, 1.1, seed + i * 31);
                    c.draw(i % 3, 13, (d, t, a) -> {
                        float pulse = a < 2 ? 1 : a < 3 ? 0.3F : 1 - CoreCurve.smooth((a - 3) / 10F);
                        line(d, k.bolt, q, 0.20F * pulse, 0.36F * pulse, CoreCurve.clamp(a / 1.6F));
                    });
                }
                k.strike(c, at, 26, 4.2F, 1, seed + 5);
                for (int i = 0; i < 14; i++) {
                    float a = i * Mth.TWO_PI / 14, r = 8 + 4 * hash(seed + i);
                    Vec3 e = at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
                    Vec3[] q = kink(at.add(0, 0.15, 0), e, 9, 0.7, seed + i * 3);
                    for (int j = 1; j < q.length; j++) q[j] = new Vec3(q[j].x, ground.height(q[j].x, q[j].z) + 0.14, q[j].z);
                    c.draw(2 + i % 3, 18, (d, t, g) -> line(d, k.bolt, q, 0.30F * (1 - t), 0.05F * (1 - t), CoreCurve.clamp(g / 4F)));
                }
                k.burst(c, at, 12);
                c.decal(FxStyle.sprite("bolt_branch").ramp(KOGE).glow(0.25F), at.add(0, 0.02, 0), 11, 40, 260);
                FxScreen.shake(1.4F, 20, at, 80);
                FxScreen.flash(0xEEF4FF, c.mine() ? 0.45F : 0.2F, 5);
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            // 列をつなぐ細い雷。鳴り終えた太鼓から、次の太鼓へ
            for (int i = 0; i < 8; i++) {
                float h = hit(i, age);
                Vec3 p = drum(i, age);
                if (h > 0.05F) d.billboard(FxStyle.glow().ramp(RAI).heat(0.9F).bloom(0.7F).alpha(0.8F * h).soft(0), p.add(0, -0.3, 0), big(i) * 3.2F, 0);
                if (i < 7 && age > BEAT[i] && age < HIT + 4 && ((int) age / 2 + i) % 3 != 0) d.bolt(k.thin, p, drum(i + 1, age), 0.07F, 0.14F, 1, (int) (age / 2) * 13 + i);
            }
            // 低い雲の天井
            float a = CoreCurve.smooth((age - 4) / 12F) * (1 - CoreCurve.smooth((age - 62) / 18F));
            if (a > 0.02F) for (int q = 0; q < 2; q++) {
                float up = q * 1.6F, e = q == 0 ? 1 : -1;
                float flash = 0;
                for (int i = 0; i < 8; i++) flash = Math.max(flash, hit(i, age));
                float glow = flash;
                d.at(rel(at, dir, 0, 14.5 + up, 3)).cloth(k.cloud.uvA(5, 4).uvB(7, 6).scrollA(0.004F * e, 0.002F).alpha(0.9F * a).erode(0.05F + 0.6F * (1 - a)).glow(0.25F * glow), 26, 26, (u, v, n) -> {
                    float x = u * 2 - 1, z = v * 2 - 1, r = Mth.sqrt(x * x + z * z);
                    n.set(x * 21, 1.3F * Mth.sin(x * 7 + age * 0.03F * e) * Mth.cos(z * 6) + 2.4F * r * r, z * 21);
                    n.heat = 0.25F + 0.35F * (0.5F + 0.5F * Mth.sin(x * 9 + z * 7)) + 0.5F * glow * (1 - r);
                    n.erode = Mth.clamp((r - 0.55F) / 0.4F, 0, 1);
                });
            }
        }
    }
}
