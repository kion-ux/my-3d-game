package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 千早（風）: 十二の鈴と、十本の長い緒。緒が斬り、鈴は一打ごとに一度だけ鳴る */
final class Kaze extends Hashira {
    static final FxRamp AIR = FxRamp.stops(0F, 0x0E4A4E, 0.30F, 0x2F9A86, 0.60F, 0xA6EBD2, 0.85F, 0xF2FFF6, 1F, 0xFFFFFF);
    static final FxRamp AIR_DEEP = FxRamp.stops(0F, 0x072C34, 0.40F, 0x146058, 0.75F, 0x3FA892, 1F, 0xB8F0DA);
    private static final FxRamp LEAF = FxRamp.stops(0F, 0x1E4A24, 0.45F, 0x4E8A3A, 0.8F, 0x9CC860, 1F, 0xE8F4B0);
    private static final SkyTone SKY = SkyTone.of(0x0A2A34, 0x2F7C7C, 0xE6F2D8).glow(0xFFFBE0, 0.7F).streak(0xF2FFF4, 0.7F).cloud(0.55F, 0x2A5A60, 0xF6FFF2).land(0xD8F4E4, 0.30F, 0.12F);
    private static final Kage KAGE = Kage.of(0xEAF6EC, 0x06262C, 0xD8482E, 2).flip(1);
    /** 五声の音の高さ。一打ごとに昇っていく */
    static final float[] NOTE = {0.749F, 0.841F, 1.0F, 1.122F, 1.335F, 1.498F, 1.682F, 2.0F};
    private final Himo[][] o5 = new Himo[2][5];
    private final float[] ring = new float[2];
    private final Honoo.Ato[] ato = {new Honoo.Ato(), new Honoo.Ato()};
    private final FxStyle blade, bladeDeep, wind, windDeep;
    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();
    private int note;

    Kaze(Odori o) {
        super(o, AIR, AIR_DEEP, "wind");
        lamp = 0xC8FFE6;
        ink = 0x06262C;
        paper = 0xD8F4E4;
        for (int s = 0; s < 2; s++) for (int i = 0; i < 5; i++) o5[s][i] = new Himo(15, 5.6F + 0.5F * ((i * 2 + s) % 3), 0.115F, i * 64 + 1, 62, i * 1.3F + s * 2.1F);
        blade = paint(false, 3, 1, -0.10F).edge(0.02F, 0.30F).glow(0.25F).bloom(0.5F).heat(1.15F);
        bladeDeep = paint(true, 2, 1, -0.07F).edge(0.02F, 0.24F);
        wind = paint(false, 4, 2, 0.045F).uvA(3, 3).uvB(5, 4).edge(0.25F, 0.40F).glow(0.10F).alpha(0.85F);
        windDeep = paint(true, 3, 2, 0.030F).uvA(2, 3).uvB(4, 4).edge(0.25F, 0.40F).alpha(0.75F);
    }

    @Override
    SkyTone sky() {
        return SKY;
    }

    @Override
    FxEmitter mote(FxContext c) {
        return c.emit("leaf_" + (1 + c.random.nextInt(4))).ramp(LEAF).matte().tumble().pickFrame().size(0.10F, 0.19F);
    }

    // ------------------------------------------------------------ 鈴と緒

    @Override
    void tick() {
        for (int s = 0; s < 2; s++) {
            ring[s] *= 0.80F;
            o.hone.propMatrix(s, m);
            Vec3 r = o.rootAt(1);
            for (int i = 0; i < 5; i++) {
                float a = i * Mth.TWO_PI / 5;
                m.transformPosition(0.10F * Mth.sin(a), 0.28F, 0.10F * Mth.cos(a), v);
                o5[s][i].tick(r.add(v.x, v.y, v.z), o.who.tickCount + i * 7, o.fallAge >= 0 ? 0.004 : 0.016, 0.004, 0.003);
            }
        }
    }

    @Override
    void props(Nui.Fude f, float partial, float ox, float oy, float oz) {
        Vec3 r = o.rootAt(partial), cam = r.subtract(ox, oy, oz);
        boolean far = ox * ox + oz * oz > 26 * 26;
        float time = o.who.tickCount + partial;
        for (int s = 0; s < 2; s++) {
            o.now.propMatrix(s, m);
            for (int i = 0; i < 5; i++) {
                float a = i * Mth.TWO_PI / 5;
                m.transformPosition(0.10F * Mth.sin(a), 0.28F, 0.10F * Mth.cos(a), v);
                o5[s][i].draw(f, partial, r.add(v.x, v.y, v.z), cam, far ? 1 : 3);
            }
            m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
            Suzu.staff(f, m, time, ring[s], far);
        }
    }

    /** 鈴を一度だけ鳴らす */
    private void chime(int s, float loud) {
        ring[s] = 1;
        NkSounds.play(o.who, "keshin.chihaya.suzu", loud, NOTE[note % NOTE.length]);
        note++;
    }

    @Override
    void act(Furi f) {
        super.act(f);
        FxContext c = at(o.rootAt(1), UP);
        if (f == Furi.NAGI) note = 0;
        if (f == Furi.NAGI || f == Furi.KAESHI) c.after(f.hit, () -> chime(f == Furi.NAGI ? 0 : 1, 1.1F));
        if (f == Furi.OTOSHI) c.after(f.hit, () -> {
            chime(0, 1.2F);
            chime(1, 1.2F);
        });
        if (f == Furi.HAJIKI || f == Furi.SODE || f == Furi.SUSO) chime(f == Furi.SODE ? 1 : 0, 0.8F);
    }

    // ------------------------------------------------------------ 衣の下の風

    @Override
    void under(FxDraw d, Vec3 at, float rad, float flare, float age, float p) {
        for (int q = 0; q < 2; q++) {
            float e = q == 0 ? 1 : -1, big = rad * (q == 0 ? 1.02F : 0.72F), tall = (q == 0 ? 1.9F : 2.6F) + flare;
            d.at(at).lathe((q == 0 ? windDeep : wind).erode(0.30F + 0.70F * (1 - Math.min(1, p))), 40, 8, (u, v, n) -> {
                n.set(big * (1.12F - 0.42F * v + 0.06F * Mth.sin(v * 9 - age * 0.3F + e)), tall * v, 1, 0.95F - 0.35F * v);
                n.du = e * v * 0.35F;
                n.erode = 0.55F * v * v + 0.12F * Mth.sin(u * Mth.TWO_PI * 3 + age * 0.2F * e);
            });
        }
    }

    @Override
    void living(int age) {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        if (age % 5 == 0) mote(c).at(r.add(0, 0.6, 0)).ring(2.4F, 1).orbit(UP, 6).speed(0.01F, 0.05F).lift(0.05F).turbulence(0.02F, 0.5F).drag(0.98F).life(30, 60).burst(1);
        if (age % 4 == 0) c.emit("wind_streak").ramp(ramp).glow(0.1F).at(r.add(0, 0.5 + c.random.nextDouble() * 2, 0)).ring(2.3F, 0.4F).orbit(UP, 16).speed(0.01F, 0.04F).lift(0.04F).life(9, 16).size(0.35F, 0.7F).alpha(0.7F, Curve.FADE).burst(1);
        // 空の襟と袖口から、細い風だけが抜ける
        if (age % 7 == 0) c.emit("wind_swirl").ramp(ramp).glow(0.1F).at(age % 14 == 0 ? collar() : cuff(age / 7 % 2)).upward(24).speed(0.05F, 0.10F).drag(0.96F).life(14, 24).size(0.22F, 0.38F).alpha(0.7F, Curve.FADE).burst(1);
    }

    @Override
    void trails(FxDraw d, float age, Vec3 r, Hone now) {
        Furi act = o.swinging();
        for (int s = 0; s < 2; s++) {
            if ((act == Furi.NAGI && s == 0 || act == Furi.KAESHI && s == 1 || act == Furi.OTOSHI) && o.actAge() >= act.hit - 4 && o.actAge() <= act.hit + 3) {
                now.propMatrix(s, m);
                m.transformPosition(0, 0.5F, 0, v);
                m.transformPosition(0, 2.6F, 0, w);
                ato[s].add(r.add(v.x, v.y, v.z), r.add(w.x, w.y, w.z), age, 1);
            }
            ato[s].draw(d, bladeDeep, age, 8);
            ato[s].draw(d, blade, age, 6);
        }
    }

    // ------------------------------------------------------------ 緒の斬撃

    /** 薙ぎ: 緒の数だけ、薄い三日月の刃が高さを違えて走る */
    @Override
    void sweep(int side) {
        Vec3 f = forward(), me = o.who.position(), l = new Vec3(f.z, 0, -f.x);
        FxContext c = at(me.add(f.scale(3)), f);
        FxGround g = c.ground(13);
        float yaw = o.yaw();
        for (int k = 0; k < 5; k++) {
            float high = 0.55F + 0.72F * k, tilt = side * (k % 2 == 0 ? 0.16F : -0.12F), start = 3.4F + 0.35F * (k % 3), span = 74 - 5 * k;
            int late = k % 3;
            c.draw(late, 13, (d, t, age) -> {
                float grow = CoreCurve.out(age / 3.5F), r = start + 7.5F * CoreCurve.out(age / 11F), gone = CoreCurve.smooth((t - 0.30F) / 0.70F);
                for (int q = 0; q < 2; q++) {
                    float thick = (q == 0 ? 1.05F : 0.55F) * (1 - 0.35F * t);
                    d.at(me).cloth((q == 0 ? bladeDeep : blade).erode(0.05F + 0.95F * gone), 40, 4, (u, v, n) -> {
                        float a = (yaw + side * (span - 2 * span * u)) * Mth.DEG_TO_RAD, cut = Mth.clamp((grow * 1.25F - u) / 0.2F, 0, 1), belly = Mth.sin(u * Mth.PI), rr = r + (v - 1) * thick * 1.5F * belly;
                        double x = -Mth.sin(a) * rr, z = Mth.cos(a) * rr;
                        n.set((float) x, (float) (g.height(me.x + x, me.z + z) - me.y) + high + tilt * (u - 0.5F) * 9 + 0.10F * (v - 0.5F), (float) z);
                        n.heat = 0.35F + 0.80F * v;
                        n.erode = Mth.clamp(1 - cut + 0.5F * (1 - belly) * (1 - belly), 0, 1);
                    });
                }
            });
        }
        c.emit("wind_streak").ramp(ramp).glow(0.15F).at(me.add(f.scale(4.5)).add(0, 1.8, 0)).box(3, 1.6F, 2).dir(l.scale(side).add(f.scale(0.7)).normalize(), 14).speed(0.7F, 1.4F).drag(0.88F).life(7, 13).size(0.6F, 1.2F).alpha(0.9F, Curve.FADE).burst(22);
        mote(c).at(me.add(f.scale(4)).add(0, 0.8, 0)).box(3, 0.8F, 2).dir(l.scale(side).add(f).add(0, 0.5, 0).normalize(), 30).speed(0.3F, 0.9F).turbulence(0.03F, 0.5F).gravity(0.006F).drag(0.92F).life(24, 50).burst(26);
        c.emit("dust_kick").ramp(c.dustRamp(me.add(f.scale(5)))).matte().at(me.add(f.scale(5.5)).add(0, 0.3, 0)).box(3, 0.1F, 1.5F).dir(l.scale(side).add(f).add(0, 0.2, 0).normalize(), 25).speed(0.2F, 0.5F).drag(0.88F).life(12, 22).size(0.6F, 1.2F).burst(10);
        // 地に残る細い切り筋
        for (int i = 0; i < 3; i++) {
            float a = (yaw + side * (40 - 40 * i)) * Mth.DEG_TO_RAD;
            c.decal(FxStyle.sprite("slash_" + (1 + i)).ramp(FxRamp.stops(0F, 0x0A1512, 0.6F, 0x24443C, 1F, 0xCFF4E4)).glow(0.1F), me.add(-Mth.sin(a) * 6.5, 0.02, Mth.cos(a) * 6.5), 1.9F, yaw + side * (40 - 40 * i) + 90, 120);
        }
        if (o.mine()) {
            FxScreen.speedLines(0.35F, 5, 0xE8FFF4);
            FxScreen.radialBlur(0.10F, 5);
        }
    }

    /** 打ち下ろし: 十本の緒が地を放射に裂き、裂け目から風が立つ */
    @Override
    void slam() {
        Vec3 f = forward(), me = o.who.position(), at = me.add(f.scale(5.5));
        FxContext c = at(at, f);
        FxGround g = c.ground(13);
        Vec3 hit = new Vec3(at.x, g.height(at.x, at.z), at.z);
        sound(hit, "otoshi", 1.6F, 1F);
        float yaw = o.yaw();
        for (int i = 0; i < 10; i++) {
            float a = (yaw + (i - 4.5F) * 20) * Mth.DEG_TO_RAD, reach = 7.5F - 0.25F * Math.abs(i - 4.5F), lean = (i - 4.5F) * 0.13F;
            Vec3 dir = new Vec3(-Mth.sin(a), 0, Mth.cos(a)), base = me.add(f.scale(2.4));
            c.draw(i % 3, 15, (d, t, age) -> {
                float run = CoreCurve.out(age / 4F), gone = CoreCurve.smooth((t - 0.28F) / 0.72F);
                for (int q = 0; q < 2; q++) {
                    float tall = (q == 0 ? 3.4F : 2.4F);
                    d.at(base).cloth((q == 0 ? bladeDeep : blade).erode(0.05F + 0.95F * gone), 22, 5, (u, v, n) -> {
                        double x = dir.x * reach * u, z = dir.z * reach * u;
                        float cut = Mth.clamp((run * 1.2F - u) / 0.2F, 0, 1), h = tall * (0.25F + 0.9F * Mth.sin((0.12F + 0.86F * u) * Mth.PI)) * v * cut * (1 + 0.4F * t);
                        n.set((float) (x + dir.z * h * lean), (float) (g.height(base.x + x, base.z + z) - base.y) + 0.03F + h, (float) (z - dir.x * h * lean));
                        n.heat = 1.12F - 0.6F * v;
                        n.erode = Mth.clamp(1 - cut + 0.7F * v * v, 0, 1);
                    });
                }
            });
            c.decal(FxStyle.sprite("slash_" + (1 + i % 4)).ramp(FxRamp.stops(0F, 0x0A1512, 0.6F, 0x24443C, 1F, 0xCFF4E4)).glow(0.1F), base.add(dir.scale(reach * 0.6)).add(0, 0.02, 0), 2.6F, a * Mth.RAD_TO_DEG, 160);
        }
        gust(c, hit, 7);
        c.debris(hit.add(0, 0.2, 0), UP, 50, 0.6F, 18, 0.26F);
        c.light(16, lamp, 2.0F, 10);
        FxScreen.shake(0.7F, 12, hit, 48);
        if (o.mine()) {
            FxScreen.flash(0xE8FFF4, 0.22F, 4);
            FxScreen.radialBlur(0.22F, 7);
        }
    }

    /** 巻き上がる一陣: 地の輪・葉・風の筋 */
    private void gust(FxContext c, Vec3 at, float wide) {
        FxGround g = c.ground(wide + 5);
        FxStyle r1 = paint(false, 8, 1, 0).scrollA(0.02F, 0.09F).edge(0, 0.4F);
        c.draw(14, (d, t, age) -> d.groundRing(r1.erode(0.1F + 0.9F * CoreCurve.smooth((t - 0.2F) / 0.8F)), at, wide * CoreCurve.out(t), 0.9F + (wide + 0.4F) * CoreCurve.out(t), 1.3F * (1 - t), g));
        c.draw(9, (d, t, age) -> d.warpRing(at.add(0, 1.8, 0), wide * 1.1F, CoreCurve.out(t) * 0.9F, 0.16F, 0.7F * (1 - t)));
        mote(c).at(at.add(0, 0.6, 0)).ring(1.6F, 1).orbit(UP, 9).speed(0.1F, 0.35F).lift(0.32F).turbulence(0.03F, 0.5F).gravity(0.005F).drag(0.95F).life(30, 70).burst(50);
        c.emit("wind_streak").ramp(ramp).glow(0.15F).at(at.add(0, 1.6, 0)).ring(2.2F, 0.8F).orbit(UP, 22).speed(0.05F, 0.2F).lift(0.22F).life(9, 18).size(0.6F, 1.2F).alpha(0.9F, Curve.FADE).burst(22);
        c.emit("dust_ring_side").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.5, 0)).ring(1.5F, 0.6F).outward().speed(0.4F, 0.8F).drag(0.86F).life(14, 28).size(0.9F, 1.8F).burst(20);
    }

    @Override
    void fall() {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        NkSounds.play(o.who.level(), r.add(0, 4, 0), "keshin.ochiru", 1.3F, 1.1F);
        c.after(20, () -> NkSounds.play(o.who.level(), r.add(0, 7, 0), "keshin.men_ware", 1.2F, 1.1F));
        mote(c).at(r.add(0, 4, 0)).box(1.6F, 3.4F, 1.6F).orbit(UP, 4).speed(0.05F, 0.25F).lift(0.06F).turbulence(0.03F, 0.5F).gravity(0.003F).drag(0.97F).life(50, 110).burst(120);
        c.emit("wind_swirl").ramp(ramp).glow(0.1F).at(r.add(0, 3.6, 0)).box(1.2F, 3, 1.2F).upward(30).speed(0.06F, 0.18F).drag(0.95F).life(16, 34).size(0.5F, 1.0F).alpha(0.8F, Curve.FADE).burst(14);
    }

    // ------------------------------------------------------------ 舞納め「鈴の緒断ち」

    @Override
    void osame(FxContext c) {
        FxEngine.add(new Odachi(this, c.target, c.dir, at(c.target, c.dir).ground(16)));
        Vec3 at = c.target, dir = c.dir, r = new Vec3(-dir.z, 0, dir.x);
        FxContext a = at(at, dir);
        sound("osame", 1.5F, 1F);
        for (int i = 0; i < 12; i++) {
            int n = i;
            a.after(Odachi.beat(i), () -> NkSounds.play(o.who.level(), Odachi.spot(at, dir, n), "keshin.chihaya.suzu", 1.3F, NOTE[n % 5] * (n < 5 ? 0.75F : n < 10 ? 1F : 1.5F)));
        }
        a.after(KeshinLogic.MAI_HIT, () -> sound(at.add(0, 3, 0), "odachi", 2.0F, 1F));
        Stage.sky(at, 120, SKY, 12, KeshinLogic.MAI_HIT + 8, 30).glowAt(() -> at.add(dir.scale(50)).add(0, 24, 0));
        if (!c.mine()) return;
        Stage.quiet(KeshinLogic.MAI_TICKS);
        a.after(Odachi.beat(11) + 3, () -> Stage.hush(5));
        a.after(KeshinLogic.MAI_HIT - 1, () -> Sakuga.hold(2, 0.03F));
        a.after(KeshinLogic.MAI_HIT + 1, () -> Stage.kage(KAGE, () -> at.add(0, 3, 0)));
        a.after(KeshinLogic.MAI_HIT + 5, () -> Sakuga.look(Sakuga.Look.HANGA, 1, 7, 6, ink, paper));
        CutList l = CutList.of(o.who, JutsuRank.S);
        l.cut(12).from(l.me(1.2, 0.8, 8.0)).to(l.me(0.2, 0.5, 9.2)).look(l.me(-3.0, 6.4, -1.0)).lookTo(l.me(-3.0, 7.2, -1.0)).roll(6, 2).fov(0.02F, -0.02F).wipe(Sakuga.Wipe.HARAI, 6, paper);
        // 鈴が文字盤のように並んでいく。真上から
        l.cut(14).from(CutList.at(at.add(dir.scale(-9)).add(r.scale(7)).add(0, 14, 0))).to(CutList.at(at.add(dir.scale(-3)).add(r.scale(9)).add(0, 16, 0))).look(CutList.at(at.add(0, 2.5, 0))).lookTo(CutList.at(at.add(0, 3, 0))).roll(-10, 6).fov(0.10F, 0.16F).free();
        // 緒が頭の上を渡っていく。輪の内から見上げる
        l.cut(13).from(CutList.at(at.add(r.scale(3.2)).add(dir.scale(-2)).add(0, 0.8, 0))).to(CutList.at(at.add(r.scale(1.2)).add(dir.scale(-3.4)).add(0, 0.6, 0))).look(CutList.at(at.add(r.scale(-2.5)).add(dir.scale(3)).add(0, 5.2, 0))).lookTo(CutList.at(at.add(r.scale(-1)).add(dir.scale(4)).add(0, 5.0, 0))).roll(8, -3).fov(0.24F, 0.30F).free();
        // 止まった一拍。真正面、遠く
        l.cut(KeshinLogic.MAI_HIT - 39).from(CutList.at(at.add(r.scale(17)).add(0, 2.4, 0))).to(CutList.at(at.add(r.scale(16.4)).add(0, 2.4, 0))).look(CutList.at(at.add(0, 3.6, 0))).ease(CutList::linear).free();
        l.cut(20).from(CutList.at(at.add(dir.scale(-10)).add(r.scale(11)).add(0, 1.4, 0))).to(CutList.at(at.add(dir.scale(-12)).add(r.scale(12)).add(0, 1.0, 0))).look(CutList.at(at.add(0, 4.4, 0))).lookTo(CutList.at(at.add(0, 6.4, 0))).fov(0.10F, 0.20F).roll(3, 0).free();
        l.cut(20).from(l.me(3.4, 1.0, 8.6)).to(l.me(2.6, 0.8, 9.8)).look(l.me(-2.8, 5.6, -1.2)).lookTo(l.me(-2.8, 3.6, -1.2)).fov(0.06F, 0.10F).roll(-3, 0).wipe(Sakuga.Wipe.HIKARI, 7, paper);
        l.out(12);
        l.gaze(3, 7, () -> at.add(0, 5, 0), 0.6F).gaze(26, 8, () -> at.add(dir.scale(3)).add(0, 5.6, 0), 0.7F, 4, 0).gaze(KeshinLogic.MAI_HIT, 3, () -> at.add(0, 2.4, 0), 0.9F, 0, 0.35F).gaze(58, 6, () -> at.add(0, 7, 0), 0.6F).gaze(70, 9, () -> o.who.position().add(dir.scale(5)).add(0, 6.2, 0), 0.7F).gaze(84, 10, null, 0);
        l.play();
    }

    /** 十二の鈴が輪に並び、鳴るたびに向かいの鈴へ緒を渡す。張り詰めて、一息に断つ */
    private static final class Odachi extends FxNode {
        private static final float R = 7.2F;
        private final Kaze k;
        private final Vec3 at, dir;
        private final FxGround ground;
        private final FxStyle line = FxStyle.strip().ramp(AIR).glow(1).bloom(1).bias(0.4F);

        Odachi(Kaze k, Vec3 at, Vec3 dir, FxGround g) {
            super(KeshinLogic.MAI_TICKS);
            this.k = k;
            this.at = at;
            this.dir = dir;
            ground = g;
        }

        static int beat(int i) {
            return 15 + i * 2 - (i > 6 ? (i - 6) / 2 : 0);
        }

        /** 鈴 i の定位置。鳴る順は、輪を一つ飛びに回る */
        static Vec3 spot(Vec3 at, Vec3 dir, int i) {
            int seat = i * 5 % 12;
            double a = Mth.atan2(-dir.x, dir.z) + seat * Mth.TWO_PI / 12;
            return at.add(-Math.sin(a) * R, 3.6 + (seat % 2 == 0 ? 1.3 : -1.1), Math.cos(a) * R);
        }

        private Vec3 bell(int i, float t) {
            float a = CoreCurve.clamp((t - 6 - i * 0.35F) / 8F), e = CoreCurve.smooth(a);
            Vec3 to = spot(at, dir, i), from = k.o.rootAt(1).add(0, 7.5, 0).add(dir.scale(1.5));
            Vec3 mid = from.lerp(to, e).add(0, 5 * Math.sin(a * Math.PI), 0);
            if (t > HIT + 2) {   // 断った後は、鳴りながら落ちる
                float q = t - HIT - 2 - i % 4;
                if (q > 0) mid = mid.add(mid.subtract(at).multiply(1, 0, 1).normalize().scale(0.10 * q)).add(0, Math.max(-0.028 * q * q + 0.16 * q, ground.height(mid.x, mid.z) + 0.3 - mid.y), 0);
            }
            return mid;
        }

        private static final int HIT = KeshinLogic.MAI_HIT;
        private final Matrix4f m = new Matrix4f();

        @Override
        protected void solid(com.mojang.blaze3d.vertex.PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
            float t = age + partial;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Nui.Fude f = Nui.fude(buffers, Keshin.CHIHAYA, Nui.FAN, LevelRenderer.getLightColor(k.o.who.level(), BlockPos.containing(at.add(0, 4, 0))));
            f.inner = 0.7F;
            for (int i = 0; i < 12; i++) {
                if (t < 6 + i * 0.35F) continue;
                Vec3 p = bell(i, t).subtract(cam);
                float hit = t - beat(i), jig = hit > 0 ? 0.7F * (float) Math.exp(-hit * 0.16F) * Mth.sin(hit * 1.9F) : 0.12F * Mth.sin(t * 0.3F + i), big = 2.4F * CoreCurve.back(CoreCurve.clamp((t - 6 - i * 0.35F) / 7F));
                f.burn = CoreCurve.clamp((t - 66 - i % 4) / 14F);
                if (f.gone() || big < 0.05F) continue;
                m.translation((float) p.x, (float) p.y, (float) p.z).rotateY(i * 0.7F).rotateX(jig).rotateZ(jig * 0.7F);
                Suzu.bell(f, m, big, false);
            }
            // 渡された緒
            f.burn = 0;
            for (int i = 0; i < 12; i++) {
                float s = t - beat(i);
                if (s < 0 || t > HIT + 3) continue;
                Vec3 a = bell(i, t), b = bell((i + 5) % 12, t);
                float run = CoreCurve.clamp(s / 2.2F), taut = CoreCurve.clamp((t - 37) / 6F), sag = (1 - taut) * 1.5F * (float) Math.exp(-s * 0.06F), hum = (1 - taut) * 0.25F * Mth.sin(t * 1.4F + i) + taut * 0.04F * Mth.sin(t * 5 + i);
                band(f, a, b, cam, run, sag, hum, i % 5, 0.20F * (1 - 0.45F * taut), t);
            }
        }

        /** 二つの鈴の間の緒 */
        private void band(Nui.Fude f, Vec3 a, Vec3 b, Vec3 cam, float run, float sag, float hum, int row, float wide, float t) {
            Vec3 l = b.subtract(a), side = l.cross(UP).normalize();
            int n = 18;
            Vec3 p0 = null, q0 = null;
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n * run, belly = Mth.sin(u * Mth.PI), tw = u * 7 + t * 0.12F * sag;
                Vec3 p = a.add(l.scale(u)).add(0, -sag * belly + hum * belly, 0).add(side.scale(hum * belly)), w = side.scale(Mth.cos(tw) * wide).add(0, Mth.sin(tw) * wide, 0), x = p.subtract(w).subtract(cam), y = p.add(w).subtract(cam);
                if (p0 != null) {
                    float v0 = (row * 64 + 1) / 640F, v1 = (row * 64 + 63) / 640F, u0 = (i - 1F) / n, u1 = i / (float) n, ny = Mth.cos(tw), nx = -Mth.sin(tw);
                    f.v((float) p0.x, (float) p0.y, (float) p0.z, u0, v0, (float) side.x * nx, ny, (float) side.z * nx);
                    f.v((float) q0.x, (float) q0.y, (float) q0.z, u0, v1, (float) side.x * nx, ny, (float) side.z * nx);
                    f.v((float) y.x, (float) y.y, (float) y.z, u1, v1, (float) side.x * nx, ny, (float) side.z * nx);
                    f.v((float) x.x, (float) x.y, (float) x.z, u1, v0, (float) side.x * nx, ny, (float) side.z * nx);
                }
                p0 = x;
                q0 = y;
            }
        }

        @Override
        protected void tick() {
            for (int i = 0; i < 12; i++) if (age == beat(i)) {
                Vec3 p = spot(at, dir, i);
                FxContext c = k.at(p, UP);
                c.draw(9, (d, t, a) -> d.warpRing(p, 2.6F, CoreCurve.out(t) * 0.9F, 0.2F, 0.4F * (1 - t)));
                c.emit("light_flare").ramp(AIR).glow(1).bloom(1).at(p).life(5, 6).size(0.9F, 1.1F).alpha(Curve.FADE).burst(1);
                FxScreen.shake(0.10F, 3, p, 24);
            }
            if (age == HIT) cut();
        }

        /** 一息に断つ */
        private void cut() {
            FxContext c = k.at(at, dir);
            for (int i = 0; i < 12; i++) {
                Vec3 a = spot(at, dir, i), b = spot(at, dir, (i + 5) % 12), l = b.subtract(a).scale(0.45);
                c.draw(i / 4, 12, (d, t, age) -> {
                    float w = 0.30F * (1 - t) * (1 - t) + 0.02F;
                    d.beam(line, a.subtract(l), b.add(l), w);
                });
            }
            k.gust(c, at, 12);
            for (int q = 0; q < 2; q++) {
                FxStyle s = q == 0 ? k.windDeep : k.wind;
                float w = q == 0 ? 3.6F : 2.4F, h = q == 0 ? 17 : 14;
                c.draw(2, 34, (d, t, age) -> d.at(at).lathe(s.erode(0.10F + 0.90F * CoreCurve.smooth((t - 0.45F) / 0.55F)), 30, 20, (u, v, n) -> {
                    float up = CoreCurve.out(age / 7F);
                    n.set(w * (0.45F + 1.15F * v * v + 0.2F * Mth.sin(v * 13 - age * 0.6F)) * (0.5F + 0.5F * up), h * up * v, 1, 1.05F - 0.4F * v);
                    n.du = v * 0.9F + age * 0.05F;
                    n.dx = 0.7F * v * Mth.sin(v * 4 - age * 0.25F);
                    n.dz = 0.7F * v * Mth.cos(v * 4 - age * 0.22F);
                    n.erode = 0.45F * v * v;
                }));
            }
            c.debris(at.add(0, 0.2, 0), UP, 60, 0.9F, 34, 0.34F);
            k.mote(c).at(at.add(0, 2, 0)).ring(3, 2).orbit(UP, 11).speed(0.1F, 0.4F).lift(0.34F).turbulence(0.03F, 0.5F).gravity(0.004F).drag(0.96F).life(50, 110).burst(160);
            for (int i = 0; i < 6; i++) c.decal(FxStyle.sprite("slash_" + (1 + i % 4)).ramp(FxRamp.stops(0F, 0x0A1512, 0.6F, 0x24443C, 1F, 0xCFF4E4)).glow(0.1F), at.add(0, 0.02, 0), 6.5F, i * 30, 220);
            c.light(22, 0xE8FFF4, 3.6F, 12);
            FxScreen.shake(1.2F, 18, at, 70);
            FxScreen.flash(0xF2FFF6, c.mine() ? 0.35F : 0.18F, 4);
        }

        @Override
        protected void render(FxDraw d, float age) {
            // 張り詰めた緒を走る光
            if (age < 38 || age >= HIT) return;
            float g = (age - 38) / 8F;
            for (int i = 0; i < 12; i++) {
                Vec3 a = spot(at, dir, i), b = spot(at, dir, (i + 5) % 12);
                float u = (g * 1.6F + i * 0.13F) % 1;
                d.beam(line, a.lerp(b, Math.max(0, u - 0.12)), a.lerp(b, Math.min(1, u + 0.12)), 0.035F + 0.03F * g);
            }
        }
    }
}
