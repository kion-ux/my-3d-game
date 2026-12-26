package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 踊り手のまわりに出る物: 火の粉、扇の風、足拍子の輪、落ちる衣 */
final class DancerFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private DancerFx() {}

    static FxContext at(Odori o, Vec3 pos, Vec3 dir) {
        return new FxContext(new FxPayload(NkId.of("keshin"), pos, dir, pos, 1, -1, o.who.getId(), -1, o.who.getRandom().nextInt(), new float[0]));
    }

    /** 立っている間ずっと: 裾と袖口から昇る火の粉、床を舐める舌 */
    static void living(Hashira h, int age) {
        Odori o = h.o;
        Vec3 r = o.rootAt(1);
        FxContext c = at(o, r, UP);
        FxRamp ramp = h.ramp;
        if (age % 2 == 0) c.emit("fire_ember").ramp(ramp).glow(0.8F).bloom(0.7F).at(r.add(0, 0.5, 0)).ring(2.1F, 0.8F).upward(24).speed(0.05F, 0.16F).turbulence(0.014F, 0.6F).gravity(-0.003F).drag(0.97F).life(24, 60).size(0.04F, 0.10F).playSpeed().burst(2);
        if (age % 3 == 0) {
            float a = c.rand(0, Mth.TWO_PI);
            c.emit(c.random.nextBoolean() ? "fire_tongue" : "fire_tongue_b").ramp(ramp).glow(0.15F).bloom(0.4F).at(r.add(Mth.cos(a) * 1.9, 0.25, Mth.sin(a) * 1.9)).upward(16).speed(0.05F, 0.10F).drag(0.93F).life(10, 18).size(0.45F, 0.85F).erode(Curve.of(0, 0, 0.5F, 0.1F, 1, 0.95F)).rotation(-14, 14).burst(1);
        }
        // 空の襟と袖口から、火の粉だけがこぼれて昇る
        if (age % 3 == 0) {
            Vector3f n = o.hone.neck;
            c.emit("fire_ember").ramp(ramp).glow(0.9F).bloom(0.8F).at(r.add(n.x, n.y - 0.1, n.z)).sphere(0.35F).upward(26).speed(0.05F, 0.13F).turbulence(0.02F, 0.5F).gravity(-0.004F).drag(0.97F).life(20, 48).size(0.04F, 0.10F).playSpeed().burst(2);
            Vector3f q = new Vector3f();
            o.koromo.cuff(age / 3 % 2, 0.5F, q);
            c.emit("fire_ember").ramp(ramp).glow(0.9F).bloom(0.7F).at(r.add(q.x, q.y, q.z)).sphere(0.5F).upward(60).speed(0.02F, 0.08F).turbulence(0.02F, 0.5F).drag(0.96F).life(16, 34).size(0.04F, 0.08F).playSpeed().burst(1);
        }
    }

    /** 薙ぎの当たり: 扇が押した風と炎が、弧になって地を走る。side=1 は右から左 */
    static void gale(Hashira h, int side) {
        Odori o = h.o;
        Vec3 f = h.forward(), me = o.who.position(), l = new Vec3(f.z, 0, -f.x);
        FxContext c = at(o, me.add(f.scale(3)), f);
        FxGround g = c.ground(11);
        FxStyle deep = h.paint(true, 3, 1, 0).uvA(3, 1.1F).scrollA(-0.03F * side, 0.05F).edge(0.02F, 0.20F), fire = h.paint(false, 4, 1, 0).uvA(4, 1.2F).scrollA(-0.05F * side, 0.07F).edge(0.02F, 0.26F);
        float yaw = o.yaw();
        for (int k = 0; k < 2; k++) {
            FxStyle s = k == 0 ? deep : fire;
            float back = k * 0.5F, tall = k == 0 ? 2.8F : 2.0F;
            c.draw(16, (d, t, age) -> {
                float grow = CoreCurve.out(age / 5F), r = 4.2F + 4.6F * CoreCurve.out(age / 9F) - back, gone = CoreCurve.smooth((t - 0.25F) / 0.75F);
                Vec3 at = me;
                d.at(at).cloth(s.erode(0.10F + 0.9F * gone), 44, 7, (u, v, q) -> {
                    float span = 78, a = (yaw + side * (span - 2 * span * u)) * Mth.DEG_TO_RAD, cut = Mth.clamp((grow * 1.25F - u) / 0.25F, 0, 1);
                    float lump = 0.55F + 0.45F * Mth.sin(u * 23 + age * 0.4F) * Mth.sin(u * 9 - age * 0.3F), rr = r + 0.9F * v * v;
                    double x = -Mth.sin(a) * rr, z = Mth.cos(a) * rr;
                    q.set((float) x, (float) (g.height(at.x + x, at.z + z) - at.y) + 0.05F + tall * v * cut * (0.45F + 0.75F * lump) * (1 - 0.3F * t), (float) z);
                    q.heat = 1.05F - 0.5F * v - 0.4F * t;
                    q.erode = Mth.clamp(1 - cut + 0.65F * v * v + 0.4F * Math.abs(u - 0.5F) * v, 0, 1);
                });
            });
        }
        c.emit("fire_ember").ramp(h.ramp).glow(0.9F).bloom(0.8F).at(me.add(f.scale(4)).add(0, 0.8, 0)).box(2.6F, 0.8F, 2.6F).dir(l.scale(side).add(f.scale(0.8)).add(0, 0.35, 0).normalize(), 28).speed(0.25F, 0.8F).turbulence(0.03F, 0.5F).drag(0.90F).life(16, 40).size(0.05F, 0.13F).playSpeed().burst(46);
        c.emit("dust_kick").ramp(c.dustRamp(me.add(f.scale(5)))).matte().at(me.add(f.scale(5.5)).add(0, 0.3, 0)).box(3, 0.1F, 1.5F).dir(l.scale(side).add(f).add(0, 0.25, 0).normalize(), 25).speed(0.15F, 0.4F).drag(0.88F).life(14, 26).size(0.7F, 1.5F).burst(12);
        c.light(12, 0xFF8A34, 1.6F, 9);
        if (o.mine()) {
            FxScreen.speedLines(0.35F, 5, 0xFFD9A0);
            FxScreen.radialBlur(0.10F, 5);
        }
    }

    /** 打ち下ろし: 二枚の扇が地を割り、扇の形に炎が噴き上がる */
    static void slam(Hashira h) {
        Odori o = h.o;
        Vec3 f = h.forward(), me = o.who.position(), at = me.add(f.scale(5.5));
        FxContext c = at(o, at, f);
        FxGround g = c.ground(13);
        Vec3 hit = new Vec3(at.x, g.height(at.x, at.z), at.z);
        NkSounds.play(o.who.level(), hit, "keshin.hiougi.otoshi", 1.6F, 1F, 0.04F);
        float yaw = o.yaw();
        FxStyle deep = h.paint(true, 1, 1, 0).uvA(1.2F, 1.4F).scrollA(0.004F, 0.06F).edge(0.16F, 0.10F), fire = h.paint(false, 1, 1, 0).uvA(1.2F, 1.6F).scrollA(-0.004F, 0.09F).edge(0.20F, 0.14F).bias(0.05F);
        // 扇の骨の並びに噴き上がる火柱
        for (int i = 0; i < 9; i++) {
            float an = (i - 4) * 17F, a = (yaw + an) * Mth.DEG_TO_RAD, far = 3.2F + 1.4F * Mth.cos(an * Mth.DEG_TO_RAD * 1.2F);
            Vec3 dir = new Vec3(-Mth.sin(a), 0, Mth.cos(a));
            for (int k = 0; k < 2; k++) {
                Vec3 p0 = me.add(f.scale(3.2)).add(dir.scale(far * (0.55 + 0.75 * k)));
                Vec3 p = new Vec3(p0.x, g.height(p0.x, p0.z), p0.z);
                float big = (1.2F - 0.10F * Math.abs(i - 4)) * (k == 0 ? 0.8F : 1.1F);
                int late = 1 + k * 2 + Math.abs(i - 4) / 2;
                c.draw(late, 18, (d, t, age) -> {
                    float up = CoreCurve.out(age / 5F), gone = CoreCurve.smooth((t - 0.35F) / 0.65F);
                    for (int q = 0; q < 2; q++) {
                        FxStyle s = q == 0 ? deep : fire;
                        float w = (q == 0 ? 0.95F : 0.62F) * big, tall = (q == 0 ? 5.4F : 4.4F) * big * (0.15F + 0.85F * up) * (1 + 0.15F * t);
                        d.at(p).lathe(s.erode(0.08F + 0.92F * gone), 14, 12, (u, v, n) -> {
                            n.set(w * (v < 0.25F ? 0.7F + 1.2F * v : (float) Math.pow(1 - (v - 0.25F) / 0.75F, 0.8)) * (1 + 0.16F * Mth.sin(v * 11 - age * 0.9F + an)), tall * v, 1, 1.05F - 0.65F * v);
                            n.dx = (float) dir.x * tall * 0.32F * v * v + Mth.sin(v * 5 - age * 0.5F + an) * 0.2F * v;
                            n.dz = (float) dir.z * tall * 0.32F * v * v + Mth.cos(v * 4 - age * 0.4F + an) * 0.2F * v;
                            n.erode = 0.5F * v * v;
                        });
                    }
                });
            }
        }
        FxStyle ring = h.paint(false, 1, 1, 0).uvA(9, 1).scrollA(0.01F, 0.09F).edge(0, 0.35F);
        c.draw(14, (d, t, age) -> d.groundRing(ring.erode(0.1F + 0.9F * CoreCurve.smooth((t - 0.2F) / 0.8F)), hit, 0.6F + 8.5F * CoreCurve.out(t), 1.6F + 8.8F * CoreCurve.out(t), 1.1F * (1 - t), g));
        c.decal(FxStyle.sprite("rock_crack_1").ramp(FxRamp.stops(0F, 0x080405, 0.5F, 0x1A0D0B, 0.8F, 0x8A2A10, 1F, 0xFFA040)).glow(0.2F), hit, 4.6F, yaw, 160);
        c.debris(hit.add(0, 0.2, 0), UP, 60, 0.6F, 26, 0.34F);
        c.emit("dust_ring_side").ramp(c.dustRamp(hit)).matte().at(hit.add(0, 0.5, 0)).ring(1.5F, 0.6F).outward().speed(0.35F, 0.7F).drag(0.86F).life(16, 30).size(1.0F, 2.0F).burst(22);
        c.emit("fire_ember").ramp(h.ramp).glow(0.9F).bloom(0.9F).at(hit.add(0, 0.6, 0)).sphere(2.4F).upward(60).speed(0.3F, 1.1F).gravity(0.012F).turbulence(0.03F, 0.5F).drag(0.93F).life(24, 60).size(0.06F, 0.16F).playSpeed().burst(80);
        c.light(18, 0xFF8A34, 3.2F, 12);
        c.draw(9, (d, t, age) -> d.warpRing(hit.add(0, 1.5, 0), 7, CoreCurve.out(t) * 0.9F, 0.16F, 0.5F * (1 - t)));
        FxScreen.shake(0.8F, 14, hit, 48);
        if (o.mine()) {
            FxScreen.flash(0xFFE2B0, 0.28F, 4);
            FxScreen.radialBlur(0.22F, 7);
        }
    }

    /** 顕現の足拍子 */
    static void stamp(Hashira h) {
        Odori o = h.o;
        Vec3 at = o.who.position();
        FxContext c = at(o, at, UP);
        FxGround g = c.ground(16);
        NkSounds.play(o.who.level(), at, "keshin.ashibyoushi", 1.8F, 1F);
        FxStyle ring = h.paint(false, 1, 1, 0).uvA(11, 1).scrollA(0.01F, 0.09F).edge(0, 0.35F), deep = h.paint(true, 1, 1, 0).uvA(8, 1).scrollA(-0.01F, 0.06F).edge(0, 0.35F);
        c.draw(20, (d, t, age) -> {
            float r = 14 * CoreCurve.out(t), e = 0.08F + 0.92F * CoreCurve.smooth((t - 0.25F) / 0.75F);
            d.groundRing(deep.erode(e), at, r - 1.2F, r + 0.7F, 2.6F * (1 - 0.6F * t), g);
            d.groundRing(ring.erode(e), at, r - 0.9F, r + 0.3F, 1.7F * (1 - 0.6F * t), g);
        });
        c.debris(at.add(0, 0.2, 0), UP, 70, 0.55F, 30, 0.30F);
        c.emit("dust_ring_side").ramp(c.dustRamp(at)).matte().at(at.add(0, 0.6, 0)).ring(2.5F, 0.6F).outward().speed(0.55F, 1.0F).drag(0.88F).life(18, 34).size(1.2F, 2.4F).burst(34);
        h.mote(c).at(at.add(0, 0.6, 0)).ring(3, 1).upward(40).speed(0.2F, 0.8F).turbulence(0.03F, 0.5F).drag(0.94F).life(30, 80).burst(90);
        c.decal(FxStyle.sprite("rock_crack_2").ramp(FxRamp.stops(0F, 0x080405, 0.5F, 0x1A0D0B, 0.8F, 0x2A1510, 1F, h.lamp)).glow(0.2F), at, 5.5F, o.yaw(), 160);
        c.light(20, h.lamp, 3.0F, 14);
        c.draw(10, (d, t, age) -> d.warpRing(at.add(0, 2.5, 0), 11, CoreCurve.out(t) * 0.9F, 0.14F, 0.6F * (1 - t)));
        FxScreen.shake(0.9F, 16, at, 60);
    }

    /** 衣が空になって落ちる時の、抜けていく炎 */
    static void fall(Hashira h) {
        Odori o = h.o;
        Vec3 r = o.rootAt(1);
        FxContext c = at(o, r, UP);
        NkSounds.play(o.who.level(), r.add(0, 4, 0), "keshin.ochiru", 1.3F, 1F);
        c.after(20, () -> NkSounds.play(o.who.level(), r.add(0, 7, 0), "keshin.men_ware", 1.2F, 1F));
        c.emit("fire_ember").ramp(h.ramp).glow(0.9F).bloom(0.9F).at(r.add(0, 4, 0)).box(1.6F, 3.4F, 1.6F).upward(50).speed(0.06F, 0.3F).turbulence(0.03F, 0.5F).gravity(-0.004F).drag(0.96F).life(40, 100).size(0.05F, 0.15F).playSpeed().burst(110);
        c.emit("fire_tongue").ramp(h.ramp).glow(0.15F).bloom(0.4F).at(r.add(0, 3.6, 0)).box(1.2F, 3.0F, 1.2F).upward(24).speed(0.08F, 0.2F).drag(0.94F).life(12, 26).size(0.7F, 1.4F).erode(Curve.of(0, 0, 0.4F, 0.2F, 1, 1)).burst(20);
    }
}
