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
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 澪（水）: 番傘と水の玉。まわりの雨は、地から天へ昇る */
final class Shigure extends Hashira {
    static final FxRamp AI = FxRamp.stops(0F, 0x061530, 0.20F, 0x10386E, 0.42F, 0x2470A8, 0.62F, 0x58AECB, 0.80F, 0xB9E6EA, 1F, 0xFCFFF8);
    static final FxRamp AI_DEEP = FxRamp.stops(0F, 0x040C1E, 0.40F, 0x0D2C58, 0.75F, 0x1F6496, 1F, 0x7CC4D6);
    private static final FxRamp SHIZUKU = FxRamp.stops(0F, 0x1E5A96, 0.35F, 0x68B6D6, 0.7F, 0xD4F2F4, 1F, 0xFFFFFF);
    private static final SkyTone SKY = SkyTone.of(0x050B1C, 0x12325C, 0x6FB4CC).glow(0xDCF4FF, 0.8F).streak(0x9FD8F0, 0.35F).cloud(0.8F, 0x0A1830, 0x5C9CC0).land(0x9CC8E8, 0.40F, 0.26F);
    private static final Kage KAGE = Kage.of(0xD6EEF2, 0x06142C, 0x2C8CC0, 2).flip(1);
    /** 袖から地まで、水の帯が残す跡 */
    private final Honoo.Ato whip = new Honoo.Ato(), sweep = new Honoo.Ato();
    private final FxStyle water, dark, claw, orb;
    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();
    private float spin, spinV, spinO;
    /** 傘を手放しているか（舞納め） */
    private boolean thrown;

    Shigure(Odori o) {
        super(o, AI, AI_DEEP, "nami");
        lamp = 0x8FD8F4;
        ink = 0x06142C;
        paper = 0xBFE4EC;
        water = flow(false, 3, 1.4F, 0.04F);
        dark = flow(true, 2, 1.2F, 0.028F);
        claw = FxStyle.tile("tsume").uvA(3, 0.985F).scrollA(0.02F, 0).ramp(AI).glow(0.03F).bloom(0.05F).lit(0.25F).edgeSoft(0.03F).soft(0.05F);
        orb = flow(false, 2, 2, 0.03F).glow(0.10F);
    }

    private FxStyle flow(boolean deepOne, float u, float v, float speed) {
        return FxStyle.tile("nami", "noise").uvA(u, v).scrollA(speed, 0.004F).uvB(u * 0.6F + 0.5F, v * 0.6F + 0.5F).scrollB(speed * 1.4F, -0.006F).warp(0.14F).calm(0.25F).ramp(deepOne ? AI_DEEP : AI).heat(1.05F).glow(0.05F).bloom(0.06F).lit(0.35F).edgeSoft(0.06F).soft(0.10F);
    }

    @Override
    SkyTone sky() {
        return SKY;
    }

    @Override
    FxEmitter mote(FxContext c) {
        return c.emit("water_droplet").ramp(SHIZUKU).glow(0.10F).bloom(0.1F).lit(0.4F).randomStart().size(0.06F, 0.14F);
    }

    // ------------------------------------------------------------ 傘

    @Override
    void tick() {
        spinO = spin;
        boolean busy = o.guard() > 0.1F;
        spinV += ((busy ? 26 : 2.2F) - spinV) * 0.2F;
        spin += spinV;
        if (spin > 720) {
            spin -= 720;
            spinO -= 720;
        }
        // 傘の下では、雨が地から昇って紙の裏を打つ
        if (thrown || o.now.open[0] < 0.6F && o.guard() < 0.1F || o.fallAge >= 0) return;
        o.hone.propMatrix(0, m);
        m.transformPosition(0, Kasa.rim(1), 0, v);
        m.transformDirection(0, 1, 0, w);
        Vec3 r = o.rootAt(1);
        if (w.y < 0.6F) return;
        double ground = r.y + Math.max(o.floor(), -3), high = r.y + v.y - ground;
        FxContext c = at(r, UP);
        for (int i = 0; i < 2; i++) {
            float a = c.rand(0, Mth.TWO_PI), q = 2.7F * Mth.sqrt(c.rand(0.02F, 1));
            Vec3 p = new Vec3(r.x + v.x + Mth.cos(a) * q, ground + 0.1, r.z + v.z + Mth.sin(a) * q);
            float speed = c.rand(0.38F, 0.55F), life = (float) (high / speed);
            c.emit(FxStyle.spark()).ramp(SHIZUKU).glow(0.12F).bloom(0.05F).lit(0.3F).at(p).upward(1).speed(speed, speed).drag(1).life(life, life + 1).size(0.030F, 0.045F).streak(1.6F).burst(1);
        }
    }

    @Override
    void props(Nui.Fude f, float partial, float ox, float oy, float oz) {
        if (thrown) return;
        o.now.propMatrix(0, m);
        m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
        m.rotateY(Mth.lerp(partial, spinO, spin) * Mth.DEG_TO_RAD);
        Kasa.draw(f, m, o.now.open[0]);
    }

    /** 左の袖の先に浮く水の玉 */
    @Override
    void trails(FxDraw d, float age, Vec3 r, Hone now) {
        Furi act = o.swinging();
        boolean lash = act == Furi.KAESHI && o.actAge() >= act.hit - 5 && o.actAge() <= act.hit + 4;
        now.propMatrix(1, m);
        m.transformPosition(0, 0.1F, 0.25F, v);
        Vec3 p = r.add(v.x, v.y, v.z);
        if (o.propBurn < 0.6F && o.fallAge < 0) {
            float k = (1 - o.propBurn) * (lash ? 0.55F : 1);
            d.at(p).lathe(orb.heat(1.10F), 18, 12, (u, h, n) -> {
                float a = h * Mth.PI, wob = 1 + 0.09F * Mth.sin(a * 3 + age * 0.35F + u * Mth.TWO_PI * 2);
                n.set(0.52F * k * Mth.sin(a) * wob, -0.52F * k * Mth.cos(a) * (1 + 0.08F * Mth.sin(age * 0.23F)), 1, 0.35F + 0.65F * h);
            });
            d.billboard(FxStyle.flare().ramp(SHIZUKU).glow(1).bloom(0.6F).alpha(0.5F), p.add(-0.12, 0.2, 0), 0.34F * k, 20);
        }
        if (lash) {
            m.transformPosition(0, 0, 3.4F, w);
            whip.add(p, r.add(w.x, w.y - 1.2, w.z), age, 1);
        }
        whip.draw(d, dark, age, 11);
        whip.draw(d, water, age, 9);
        if (act == Furi.NAGI && o.actAge() >= act.hit - 4 && o.actAge() <= act.hit + 3) {
            now.propMatrix(0, m);
            m.transformPosition(0, 0.8F, 0, v);
            m.transformPosition(0, 3.9F, 0, w);
            sweep.add(r.add(v.x, v.y, v.z), r.add(w.x, w.y, w.z), age, 1);
        }
        sweep.draw(d, dark, age, 11);
        sweep.draw(d, water, age, 8);
    }

    // ------------------------------------------------------------ 裾の潮

    @Override
    void under(FxDraw d, Vec3 at, float rad, float flare, float age, float p) {
        float e = 0.70F * (1 - Math.min(1, p));
        d.at(at).lathe(dark.erode(0.10F + e), 40, 8, (u, v, n) -> {
            float a = u * Mth.TWO_PI, lap = 0.5F + 0.5F * Mth.sin(a * 5 - age * 0.16F + Mth.sin(a * 2 + age * 0.05F) * 2);
            n.set(rad * (1.55F - 1.0F * (float) Math.pow(v, 0.55)), 0.05F + (1.5F + flare) * v * v + 0.18F * lap * (1 - v), 1, 0.45F + 0.35F * lap * (1 - v));
            n.erode = 0.45F * v * v;
        });
        // 潮の縁の、泡の爪
        d.at(at).lathe(claw.erode(e), 44, 3, (u, v, n) -> {
            float a = u * Mth.TWO_PI, lap = 0.5F + 0.5F * Mth.sin(a * 5 - age * 0.16F + Mth.sin(a * 2 + age * 0.05F) * 2);
            n.set(rad * (1.50F + 0.28F * lap + 0.42F * v), 0.06F + 0.34F * Mth.sin(v * Mth.PI) * (0.5F + lap), 1, 1);
        });
    }

    @Override
    void living(int age) {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        if (age % 4 == 0) rise(c, r, 3.4F, 6, 2);
        if (age % 9 == 0) {
            float a = c.rand(0, Mth.TWO_PI);
            Vec3 q = r.add(Mth.cos(a) * 2.6, o.floor() + 0.03, Mth.sin(a) * 2.6);
            FxStyle s = FxStyle.sprite("water_ripple").ramp(SHIZUKU).glow(0.05F).bloom(0).lit(0.4F).alpha(0.85F);
            c.draw(16, (d, t, g) -> d.decal(s.frameAt(t), q, 0.8F, 0, 0.7F));
        }
        // 空の襟と袖口から、しずくだけがこぼれて昇る
        if (age % 5 == 0) mote(c).at(age % 10 == 0 ? collar() : cuff(age / 5 % 2)).sphere(0.3F).upward(20).speed(0.05F, 0.12F).gravity(-0.002F).drag(0.98F).life(24, 44).burst(1);
    }

    /** 地から昇る雨 */
    private static void rise(FxContext c, Vec3 at, float wide, float high, int n) {
        c.emit(FxStyle.spark()).ramp(SHIZUKU).glow(0.12F).bloom(0.05F).lit(0.3F).at(at.add(0, 0.2, 0)).ring(wide * 0.6F, wide * 0.8F).upward(2).speed(high * 0.05F, high * 0.09F).drag(0.995F).life(14, 22).size(0.030F, 0.05F).streak(1.6F).burst(n);
    }

    // ------------------------------------------------------------ 波

    @Override
    void sweep(int side) {
        Vec3 f = forward(), me = o.who.position(), l = new Vec3(f.z, 0, -f.x);
        FxContext c = at(me.add(f.scale(3)), f);
        FxGround g = c.ground(13);
        float yaw = o.yaw(), tall = side > 0 ? 3.3F : 2.7F;
        // 弧になって走る波: 立ち上がる背、巻く波頭、爪の泡
        c.draw(18, (d, t, age) -> {
            float r = 3.4F + 6.2F * CoreCurve.out(age / 13F), grow = CoreCurve.out(age / 4F), gone = CoreCurve.smooth((t - 0.45F) / 0.55F), high = tall * grow * (1 - 0.75F * gone);
            for (int q = 0; q < 3; q++) {
                FxStyle s = q == 0 ? dark.erode(0.75F * gone) : q == 1 ? water.erode(0.10F + 0.80F * gone) : claw.uvA(7, 0.985F).erode(0.9F * gone);
                int layer = q;
                d.at(me).cloth(s, 46, q == 2 ? 3 : 9, (u, v, n) -> {
                    float a = (yaw + side * (74 - 148 * u)) * Mth.DEG_TO_RAD, cut = Mth.clamp((grow * 1.3F - u) / 0.25F, 0, 1), lump = 0.72F + 0.28F * Mth.sin(u * 19 + age * 0.25F) * Mth.sin(u * 7 - age * 0.2F), h = high * lump * cut * Math.min(1, Mth.sin(u * Mth.PI) * 2.2F);
                    float vv = layer == 2 ? 0.86F + 0.34F * v : v * 0.92F, curl = vv * 2.5F, out, up;
                    // 断面: 背は寝て、頭は前へ巻く
                    if (vv < 0.62F) {
                        out = -1.5F + 1.5F * (float) Math.pow(vv / 0.62F, 1.6);
                        up = (float) Math.sin(vv / 0.62F * Mth.HALF_PI);
                    } else {
                        float b = (vv - 0.62F) / 0.38F * 2.4F;
                        out = 0.55F * Mth.sin(b);
                        up = 1 - 0.36F * (1 - Mth.cos(b));
                    }
                    float rr = r + out * (0.35F + 0.65F * h / Math.max(0.1F, tall)) - (layer == 1 ? 0.06F : 0);
                    double x = -Mth.sin(a) * rr, z = Mth.cos(a) * rr;
                    n.set((float) x, (float) (g.height(me.x + x, me.z + z) - me.y) + 0.04F + h * up, (float) z);
                    n.heat = layer == 2 ? 1 : 0.25F + 0.75F * vv + (layer == 1 ? 0.15F : 0);
                    n.erode = Mth.clamp(1 - cut, 0, 1);
                });
            }
        });
        splash(c, me.add(f.scale(5.2)).add(0, 1.0, 0), l.scale(side).add(f).add(0, 0.7, 0).normalize(), 3.2F, 46);
        if (o.mine()) {
            FxScreen.speedLines(0.30F, 5, 0xDCF4FF);
            FxScreen.radialBlur(0.10F, 5);
        }
    }

    private static void splash(FxContext c, Vec3 at, Vec3 dir, float wide, int n) {
        c.emit(FxStyle.spark()).ramp(SHIZUKU).glow(0.12F).bloom(0.05F).lit(0.3F).at(at).box(wide, 0.7F, wide * 0.6F).dir(dir, 34).speed(0.3F, 0.9F).gravity(0.045F).drag(0.98F).life(14, 28).size(0.04F, 0.09F).streak(0.6F).dieOnHit().burst(n);
        c.emit("water_droplet").ramp(SHIZUKU).glow(0.05F).lit(0.35F).at(at).box(wide, 0.7F, wide * 0.6F).dir(dir, 44).speed(0.2F, 0.7F).gravity(0.045F).drag(0.98F).randomStart().life(14, 28).size(0.08F, 0.20F).dieOnHit().burst(n / 3);
        c.emit("water_mist").ramp(FxRamp.stops(0F, 0x5C7C94, 0.5F, 0xA8C8D4, 1F, 0xF0F8F8)).matte().at(at).box(wide, 0.5F, wide * 0.6F).dir(dir, 50).speed(0.08F, 0.25F).drag(0.92F).life(18, 34).size(0.9F, 1.8F).alpha(0.45F, Curve.PUFF).burst(n / 7);
    }

    /** 冠のように立つ水 */
    private void crown(FxContext c, Vec3 at, float wide, float tall, int life) {
        FxGround g = c.ground(wide + 5);
        c.draw(life, (d, t, age) -> {
            float r = wide * (0.25F + 0.75F * CoreCurve.out(t)), h = tall * Mth.sin((float) Math.pow(t, 0.55) * Mth.PI) + 0.02F, gone = CoreCurve.smooth((t - 0.55F) / 0.45F);
            for (int q = 0; q < 2; q++) {
                float in = q * 0.12F;
                d.at(at).lathe((q == 0 ? dark : water).erode(0.8F * gone), 48, 8, (u, v, n) -> {
                    float a = u * Mth.TWO_PI, horn = (float) Math.pow(Math.abs(Mth.sin(a * 6.5F + 0.5F * Mth.sin(a * 3))), 0.7);
                    n.set((r - in) * (0.86F + 0.34F * v * v), h * v * (0.45F + 0.75F * horn), 1, 0.35F + 0.75F * v);
                    n.erode = 0.35F * v * (1 - horn);
                });
            }
            d.at(at).lathe(claw.uvA(6, 0.985F).erode(gone), 48, 2, (u, v, n) -> {
                float a = u * Mth.TWO_PI, horn = (float) Math.pow(Math.abs(Mth.sin(a * 6.5F + 0.5F * Mth.sin(a * 3))), 0.7);
                n.set(r * (1.18F + 0.16F * v), h * (0.45F + 0.75F * horn) * (0.94F + 0.10F * v), 1, 1);
            });
            d.groundRing(water.erode(0.1F + 0.9F * gone), at, r * 1.25F, r * 1.25F + 1.3F, 0.7F * (1 - t), g);
        });
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 1.5, 0), wide * 1.3F, CoreCurve.out(t) * 0.9F, 0.16F, 0.7F * (1 - t)));
        c.decal(FxStyle.sprite("ink_blot").ramp(FxRamp.stops(0F, 0x04070D, 0.5F, 0x0B1524, 1F, 0x1C3048)).glow(0).bloom(0).lit(1).alpha(0.5F).frameAt(0.99F), at, wide * 0.9F, c.rand(0, 360), 200);
    }

    @Override
    void slam() {
        Vec3 f = forward(), me = o.who.position(), p = me.add(f.scale(5.5));
        FxContext c = at(p, f);
        Vec3 hit = new Vec3(p.x, c.ground(8).height(p.x, p.z), p.z);
        sound(hit, "otoshi", 1.6F, 1F);
        // 傘に溜めた水が、ひとかたまりで落ちる
        c.draw(7, (d, t, age) -> {
            float top = 7.5F * (1 - CoreCurve.clamp(t * 1.6F - 0.3F));
            for (int q = 0; q < 2; q++) {
                float wd = q == 0 ? 2.1F : 1.6F;
                d.at(hit).lathe((q == 0 ? dark : water).erode(0.6F * CoreCurve.clamp(t * 1.4F - 0.5F)), 26, 10, (u, v, n) -> n.set(wd * (1.15F - 0.45F * v + 0.10F * Mth.sin(v * 14 + age * 2)), top * v, 1, 0.45F + 0.5F * (1 - v)));
            }
        });
        crown(c, hit, 5.6F, 4.4F, 20);
        splash(c, hit.add(0, 0.8, 0), UP, 2.6F, 90);
        c.debris(hit.add(0, 0.2, 0), UP, 50, 0.45F, 14, 0.24F);
        FxScreen.shake(0.8F, 14, hit, 48);
        if (o.mine()) FxScreen.radialBlur(0.22F, 7);
    }

    @Override
    void fall() {
        Vec3 r = o.rootAt(1);
        FxContext c = at(r, UP);
        NkSounds.play(o.who.level(), r.add(0, 4, 0), "keshin.ochiru", 1.3F, 0.95F);
        c.after(20, () -> NkSounds.play(o.who.level(), r.add(0, 7, 0), "keshin.men_ware", 1.2F, 0.95F));
        mote(c).at(r.add(0, 4, 0)).box(1.6F, 3.4F, 1.6F).upward(40).speed(0.05F, 0.2F).gravity(-0.003F).drag(0.98F).life(40, 100).burst(110);
        c.after(8, () -> crown(at(r, UP), new Vec3(r.x, r.y + o.floor(), r.z), 3.4F, 1.6F, 20));
        for (int i = 0; i < 10; i++) c.after(i * 3, () -> rise(c, r, 3, 7, 6));
    }

    // ------------------------------------------------------------ 舞納め「逆さ時雨」

    @Override
    void osame(FxContext c) {
        Vec3 at = c.target, dir = c.dir;
        FxEngine.add(new Sakasa(this, at, dir, at(at, dir).ground(16)));
        at(at, dir).after(8, () -> thrown = true);
        if (!stage(c, SKY, KAGE, "sakasa")) return;
        CutList l = CutList.of(o.who, JutsuRank.S);
        l.cut(13).from(l.me(1.4, 0.7, 8.0)).to(l.me(0.6, 0.5, 9.0)).look(l.me(-3.2, 6.6, -1.0)).lookTo(l.me(-3.2, 8.6, -1.0)).roll(5, -2).fov(0.02F, 0.04F).wipe(Sakuga.Wipe.SUMI, 6, paper);
        // 傘を真下から。雨が自分の横を昇っていく
        l.cut(15).from(CutList.at(rel(at, dir, 1.6, 0.6, -2.6))).to(CutList.at(rel(at, dir, -1.4, 1.0, -2.2))).look(CutList.at(rel(at, dir, 0, 12, 0.2))).roll(-14, 10).fov(0.22F, 0.30F).free();
        // 横から、昇る雨の柱と、満ちていく傘
        l.cut(HIT - 28).from(CutList.at(rel(at, dir, 17, 3.4, -5))).to(CutList.at(rel(at, dir, 15.5, 5.6, -5))).look(CutList.at(rel(at, dir, 0, 5.4, 0))).lookTo(CutList.at(rel(at, dir, 0, 8.4, 0))).fov(0.10F, 0.04F).roll(3, -2).free().wipe(Sakuga.Wipe.HARAI, 6, paper);
        l.cut(20).from(CutList.at(rel(at, dir, 11, 1.4, -11))).to(CutList.at(rel(at, dir, 12.5, 1.0, -13))).look(CutList.at(rel(at, dir, 0, 6, 0))).lookTo(CutList.at(rel(at, dir, 0, 5, 0))).fov(0.14F, 0.22F).roll(-3, 0).free();
        farewell(l, Sakuga.Wipe.HIKARI);
        l.gaze(3, 8, () -> at.add(0, 9, 0), 0.75F).gaze(26, 8, () -> at.add(0, 11, 0), 0.8F, 5, 0).gaze(HIT, 3, () -> at.add(0, 3, 0), 0.9F, 0, 0.35F).gaze(58, 6, () -> at.add(0, 7, 0), 0.6F).gaze(70, 9, () -> o.who.position().add(dir.scale(5)).add(0, 6.2, 0), 0.7F).gaze(84, 10, null, 0);
        l.play();
    }

    /** 傘は天で逆さに開き、昇る雨を受けて湖になる。ひっくり返ると、湖がそのまま落ちる */
    private static final class Sakasa extends FxNode {
        private static final float HIGH = 12.5F, BIG = 2.1F;
        private static final FxRamp NIJI = FxRamp.stops(0F, 0x7A5AD8, 0.18F, 0x4A7CE8, 0.36F, 0x4AC8C0, 0.52F, 0x9CDC7A, 0.68F, 0xF4E07A, 0.84F, 0xF29A5A, 1F, 0xD84A5A);
        private final Shigure k;
        private final Vec3 at, dir;
        private final FxGround ground;
        private final FxStyle bow = FxStyle.tile("noise").uvA(3, 1).calm(1).ramp(NIJI).glow(0.7F).bloom(0.2F).edge(0.06F, 0.25F), pool;

        Sakasa(Shigure k, Vec3 at, Vec3 dir, FxGround g) {
            super(KeshinLogic.MAI_TICKS + 14);
            this.k = k;
            this.at = at;
            this.dir = dir;
            ground = g;
            pool = k.flow(false, 2, 2, 0.02F);
        }

        /** 傘の手元の場所・傾き（180=逆さ）・開き・大きさ */
        private void put(float t, Vec3 cam, Matrix4f m) {
            float fly = CoreCurve.clamp((t - 8) / 9F), e = CoreCurve.out(fly);
            Vec3 from = k.o.rootAt(1).add(-0.6 * dir.x, 9.4, -0.6 * dir.z), top = at.add(0, HIGH, 0), p = from.lerp(top, e).add(0, 2.5 * Math.sin(fly * Math.PI), 0);
            float turn = t < 40 ? 180 * CoreCurve.smooth(fly * 1.3F) : 180 - 180 * CoreCurve.smooth((t - 41.5F) / 4F), sway = t > HIT ? 1 : 0, big = Mth.lerp(CoreCurve.clamp((t - 14) / 8F), 1, BIG);
            // 注いだ後は、舟のように揺れながら降りる
            float down = Math.max(0, t - HIT - 6);
            p = p.add(Math.sin(down * 0.13) * 1.6 * sway, -0.085 * down, Math.cos(down * 0.11) * 0.8 * sway - 0.8 * sway);
            float wob = t < 40 ? 4 * Mth.sin(t * 0.8F) * CoreCurve.clamp((t - 24) / 14F) : 10 * Mth.sin(down * 0.13F);
            m.translation((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).rotate(new Quaternionf().rotateY((float) Mth.atan2(dir.x, dir.z))).rotateX((turn + wob) * Mth.DEG_TO_RAD).scale(big).translate(0, -1.4F, 0).rotateY(t * 0.16F);
        }

        private static float open(float t) {
            return t < 14 ? 0.08F : CoreCurve.back(CoreCurve.clamp((t - 14) / 6F));
        }

        private final Matrix4f m = new Matrix4f();
        private final Vector3f v = new Vector3f();

        @Override
        protected void solid(PoseStack ps, MultiBufferSource buffers, FxDraw d, float partial) {
            float t = age + partial;
            if (t < 8) return;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Nui.Fude f = Nui.fude(buffers, Keshin.MIO, Nui.FAN, LevelRenderer.getLightColor(k.o.who.level(), BlockPos.containing(at.add(0, 8, 0))));
            f.inner = 0.8F;
            f.burn = CoreCurve.clamp((t - 80) / 20F);
            put(t, cam, m);
            Kasa.draw(f, m, open(t));
        }

        @Override
        protected void tick() {
            FxContext c = k.at(at, UP);
            if (age >= 14 && age < 40) {
                // 地の一面から雨が昇る。だんだん激しく
                int n = 8 + (age - 14);
                c.emit(FxStyle.spark()).ramp(SHIZUKU).glow(0.15F).bloom(0.08F).lit(0.3F).at(at.add(0, 0.2, 0)).ring(3.4F, 6.4F).upward(1).speed(0.55F, 0.95F).attract(() -> at.add(0, HIGH + 1.5, 0), 0.010F, 1.5F).drag(1).life(12, 17).size(0.035F, 0.065F).streak(1.8F).burst(n);
                if (age % 3 == 0) for (int i = 0; i < 3; i++) {
                    float a = c.rand(0, Mth.TWO_PI), q = c.rand(1, 8);
                    Vec3 p = at.add(Mth.cos(a) * q, 0, Mth.sin(a) * q), w = new Vec3(p.x, ground.height(p.x, p.z) + 0.03, p.z);
                    FxStyle s = FxStyle.sprite("water_ripple").ramp(SHIZUKU).glow(0.05F).bloom(0).lit(0.4F).alpha(0.9F);
                    c.draw(12, (d, u, g) -> d.decal(s.frameAt(1 - u), w, 1.0F, 0, 0.7F));   // 波紋まで逆に閉じる
                }
            }
            if (age == HIT) {
                k.crown(c, at, 11, 6.2F, 26);
                splash(c, at.add(0, 1.2, 0), UP, 5, 170);
                c.debris(at.add(0, 0.2, 0), UP, 60, 0.7F, 30, 0.32F);
                FxScreen.shake(1.3F, 20, at, 70);
                FxScreen.flash(0xE6F8FF, c.mine() ? 0.30F : 0.15F, 4);
            }
            if (age > HIT + 3 && age < 78 && age % 2 == 0) splash(c, at.add(0, 0.6, 0), UP, 4, 10);
        }

        @Override
        protected void render(FxDraw d, float age) {
            // 傘に溜まる湖
            float full = CoreCurve.clamp((age - 18) / 21F), tip = CoreCurve.clamp((age - 42.5F) / 2.5F);
            if (full > 0 && tip < 1) {
                Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                put(age, cam, m);
                float rim = Kasa.edge(1) * BIG * Mth.sqrt(full) * 0.93F;
                m.transformPosition(0, Mth.lerp(full, Kasa.TOP - 0.25F, Kasa.rim(1) + 0.12F), 0, v);
                Vec3 p = cam.add(v.x, v.y, v.z);
                for (int q = 0; q < 2; q++) {
                    int layer = q;
                    d.at(p).lathe((q == 0 ? k.dark : pool).erode(tip * 0.7F), 36, 6, (u, w, n) -> {
                        float a = u * Mth.TWO_PI;
                        n.set(rim * w, layer * 0.03F + 0.16F * Mth.sin(a * 4 + age * 0.5F) * w * w + 0.12F * Mth.sin(w * 9 - age * 0.6F), 1, 0.45F + 0.4F * w);
                    });
                }
                d.at(p).lathe(k.claw.uvA(6, 0.985F).erode(tip), 40, 2, (u, w, n) -> n.set(rim * (0.95F + 0.12F * w), 0.16F * Mth.sin(u * Mth.TWO_PI * 4 + age * 0.5F) + 0.14F * w, 1, 1));
            }
            // 落ちる湖
            if (age >= 43.5F && age < 74) {
                float head = CoreCurve.clamp((age - 43.5F) / 2.5F), thin = CoreCurve.smooth((age - 54) / 18F), top = HIGH + 1.2F - 9 * CoreCurve.clamp((age - 56) / 16F), low = (HIGH + 1.2F) * (1 - head * head);
                for (int q = 0; q < 2; q++) {
                    float wide = (q == 0 ? 5.3F : 4.4F) * (1 - 0.72F * thin), e = q;
                    d.at(at).lathe((q == 0 ? k.dark : k.water).uvA(4, 3).scrollA(0.004F, 0.16F).erode(0.75F * CoreCurve.smooth((age - 62) / 12F)), 40, 18, (u, w, n) -> {
                        float y = Mth.lerp(w, low, Math.max(low + 0.1F, top)), a = u * Mth.TWO_PI;
                        n.set(wide * (0.86F + 0.10F * Mth.sin(a * 7 + e) + 0.08F * Mth.sin(w * 16 + age * 1.6F) + 0.45F * (float) Math.pow(1 - w, 6) * head), y, 1, 0.35F + 0.30F * (0.5F + 0.5F * Mth.sin(a * 11 + e * 2)) + 0.35F * (float) Math.pow(1 - w, 3));
                    });
                }
                // 足元で砕ける泡
                if (head >= 1) d.at(at).lathe(k.claw.uvA(7, 0.985F).erode(thin), 44, 3, (u, w, n) -> n.set(5.2F * (1 - 0.5F * thin) + 1.7F * w, 0.1F + 1.5F * Mth.sin(w * Mth.PI) * (0.7F + 0.3F * Mth.sin(u * 40 + age * 1.3F)), 1, 1));
            }
            // 月虹
            if (age > 58) {
                float in = CoreCurve.smooth((age - 58) / 12F), out = CoreCurve.smooth((age - 88) / 16F), a = 0.55F * in * (1 - out);
                if (a > 0.01F) {
                    Vec3 r = new Vec3(-dir.z, 0, dir.x), mid = at.add(dir.scale(9)).add(0, -2, 0);
                    d.at(mid).cloth(bow.alpha(a), 48, 6, (u, w, n) -> {
                        float q = u * Mth.PI * in, rr = 13.5F + 1.9F * w;
                        n.set((float) (r.x * Mth.cos(q) * rr), Mth.sin(q) * rr, (float) (r.z * Mth.cos(q) * rr));
                        n.heat = w;
                    });
                }
            }
        }
    }
}
