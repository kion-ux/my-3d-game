package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kagemusubi.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 影結びの見た目。結び目は術者から見て正面を向く、地に置いた大きな蝶 */
final class KagemusubiFx {
    /** 影の組紐: 芯は墨、縁に藤色の糸 */
    private static final FxRamp HIMO = FxRamp.stops(0F, 0x030306, 0.30F, 0x110C20, 0.55F, 0x3A2470, 0.78F, 0x8E62DC, 1F, 0xE6D8FF);
    /** 結ばれた者 → ほどける時刻（演出の時計） */
    private static final Map<Integer, Float> HODOKU = new HashMap<>();

    private KagemusubiFx() {}

    static void register() {
        FxRegistry.register("eiton/kagemusubi/musubu", KagemusubiFx::musubu);
        FxRegistry.register("eiton/kagemusubi/hodokeru", c -> HODOKU.put(c.raw.entityId(), (float) FxEngine.ticks()));
        FxRegistry.register("eiton/kagemusubi/sukaru", c -> {
            Kage.mizu(c, c.target, 0.6F, 0, 14);
            NkSounds.play(c.level, c.target, "eiton.kagemusubi.nobiru", 0.7F, 1.1F);
        });
    }

    private static FxStyle hada() {
        return FxStyle.tile("nuno", "noise").uvA(1, 6).uvB(1, 3).calm(0.5F).ramp(HIMO).glow(0.05F).bloom(0.08F).lit(0).soft(0).edgeSoft(0.03F).bias(0.12F);
    }

    /** 縁の糸を立てた濃さ */
    private static float iro(float u, double hikari) {
        float e = Math.abs(u - 0.5F) * 2;
        return e > 0.70F ? 1.75F : (float) (0.42 + 0.34 * hikari);
    }

    private static void musubu(FxContext c) {
        Entity a = c.entity();
        if (a == null) return;
        Entity b = c.param(0, -1) >= 0 ? c.level.getEntity((int) c.param(0, -1)) : null, me = c.level.getEntity((int) c.param(3, -1));
        int shurui = (int) c.param(1, HITO), naga = (int) c.param(2, NAGASA);
        HODOKU.remove(a.getId());
        Vec3 kui = c.target, f0 = a.position().subtract(me == null ? c.pos.subtract(c.dir) : me.position()).multiply(1, 0, 1), f = f0.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : f0.normalize(), r = new Vec3(-f.z, 0, f.x);
        FxStyle hada = hada(), ike = FxStyle.sprite("ink_blot").ramp(Kage.SUMI).glow(0).lit(0);
        NkSounds.play(c.level, a.position(), "eiton.kagemusubi.nobiru", 1.3F, 1F);
        c.after(MUSUBU - 4, () -> NkSounds.play(c.level, a.position(), "eiton.kagemusubi.musubu", 1.5F, 1F));
        float t0 = FxEngine.ticks();
        float[] himo = {4};
        boolean[] pachin = {false}, shu = {false};
        Vec3[] saigo = {a.position(), b == null ? kui : b.position(), null};
        c.draw(MUSUBU + naga + 40, (d, t, age) -> {
            Float h = HODOKU.get(a.getId());
            float modoru = h == null ? 0 : (FxEngine.ticks() + d.partial() - h) / MODORU, out = CoreCurve.clamp((modoru - 1) / 2.2F);
            if (out >= 1 || age > MUSUBU + naga + 12) return;
            float p = d.partial();
            if (!a.isRemoved()) saigo[0] = a.getPosition(p);
            if (b != null && !b.isRemoved()) saigo[1] = b.getPosition(p);
            Vec3 pa = yuka(c, saigo[0]), pb = yuka(c, saigo[1]), n = pb.subtract(pa).multiply(1, 0, 1);
            double nagasa = Math.max(0.3, n.length());
            n = n.normalize();
            if (shurui == HASHIRA) pb = yuka(c, saigo[1].subtract(n.scale(0.66 / Math.max(Math.abs(n.x), Math.abs(n.z))))); // 柱の中ではなく、手前の地面
            if (age < MUSUBU) himo[0] = (float) Mth.clamp(nagasa * 0.8, 2.0, 5.0);
            // 0=たるみ 1=ぴんと張る
            float haru = age < MUSUBU ? 0.3F * CoreCurve.smooth((age - DEAU) / 4) : CoreCurve.smooth((float) (nagasa - himo[0] + 0.45) / 0.6F), nobi = CoreCurve.smooth((age - 0.5F) / (DEAU - 0.5F)) * (1 - CoreCurve.in(Math.min(1, modoru)));
            // 結び目は、二人の間をわずかに遅れて付いて行く
            Vec3 naka = yuka(c, pa.add(pb).scale(0.5).subtract(f.scale(0.55)));
            saigo[2] = saigo[2] == null || saigo[2].distanceTo(naka) > 3 ? naka : saigo[2].lerp(naka, 0.35);
            Vec3 k = saigo[2];
            kage(d, c, a, pa, k, nobi, haru, age, out, hada, p);
            if (b != null) kage(d, c, b, pb, k, nobi, haru, age + 9, out, hada, p);
            else {
                himo(d, c, pb, k, nobi, haru, age + 9, out, hada, 0);
                if (shurui == HASHIRA) maki(d, new Vec3(saigo[1].x, pb.y, saigo[1].z), hada.erode(Math.max(1 - CoreCurve.clamp(age / 6), out)));
                else kui(d, pb, CoreCurve.back((age - 1) / 5F) * (1 - CoreCurve.in(out)));
            }
            // 蝶
            float hira = CoreCurve.back((age - DEAU) / 4F) * (1 - CoreCurve.smooth(modoru * 1.2F)), kyu = age > MUSUBU ? (float) Math.exp(-(age - MUSUBU) * 0.42) * Mth.cos((age - MUSUBU) * 1.5F) : 0;
            if (hira > 0.02F) {
                float s = Mth.clamp(0.95F + himo[0] * 0.13F, 1.2F, 1.6F) * (1 + 0.22F * kyu);
                d.decal(ike, k, 0.95F * s * hira, 0, 0.8F);
                chou(d, k.add(0, 0.16 * s, 0), r, f, s, hira, haru, age, hada.erode(out));
            }
        });
        // 結ばれた瞬間と、戻る瞬間
        c.after(MUSUBU, () -> {
            if (HODOKU.containsKey(a.getId()) || saigo[2] == null) return;
            FxScreen.shake(0.12F, 4, saigo[2], 18);
            FxStyle wa = FxStyle.ring(0.86F, 0.07F).ramp(HIMO).heat(1.4F).glow(0.25F).bloom(0.3F).soft(0);
            Vec3 k = saigo[2];
            c.draw(8, (d, t, age) -> d.decal(wa.alpha(1 - t).erode(t * 0.7F), k, 0.9F + 2.3F * CoreCurve.out(t), 0, 1.0F));
            c.emit("dust_kick").ramp(c.dustRamp(k)).matte().at(k).ring(0.6F, 0.4F).outward().lift(0.03F).speed(0.05F, 0.14F).drag(0.88F).life(8, 15).size(0.3F, 0.6F).alpha(Curve.HOLD_FADE).playSpeed().burst(7);
        });
        c.every(MUSUBU + naga + 24, i -> {
            Float h = HODOKU.get(a.getId());
            if (h == null || pachin[0] || h < t0) return;
            if (!shu[0] && FxEngine.ticks() - h >= 1) { // しゅっ、の後の「ぱちん」が、影の戻り切る所へ来る
                shu[0] = true;
                NkSounds.play(c.level, saigo[0], "eiton.kagemusubi.hodokeru", 1.6F, 1F);
            }
            if (FxEngine.ticks() - h < MODORU) return;
            pachin[0] = true;
            for (int q = 0; q < (b == null ? 1 : 2); q++) {
                Vec3 at = yuka(c, saigo[q]);
                FxScreen.shake(0.16F, 5, at, 20);
                Kage.shizuku(c, at.add(0, 0.1, 0), new Vec3(0, 1, 0), 60, 0.30F, 10);
                c.emit("dust_kick").ramp(c.dustRamp(at)).matte().at(at).ring(0.4F, 0.4F).outward().lift(0.04F).speed(0.08F, 0.20F).drag(0.88F).life(9, 17).size(0.35F, 0.85F).alpha(Curve.HOLD_FADE).playSpeed().after(2).burst(9);
            }
        });
    }

    private static Vec3 yuka(FxContext c, Vec3 p) {
        return new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z);
    }

    /** 本人の影が結び目の方へ寝て、その先が紐になる */
    private static void kage(FxDraw d, FxContext c, Entity e, Vec3 at, Vec3 k, float nobi, float haru, float t, float kake, FxStyle hada, float partial) {
        Vec3 n = k.subtract(at).multiply(1, 0, 1);
        double len = n.length(), h = Math.max(0.6, e.getBbHeight()), kage = Math.min(1.25 * h, len * 0.62);
        if (e.isRemoved() || len < 0.05) return;
        Kage.kage(d, Kage.utsushi(e, partial), at, n.normalize(), kage / h * CoreCurve.out(nobi * 1.6F), 0, kake);
        himo(d, c, at, k, nobi, haru, t, kake, hada, kage * 0.55);
    }

    private static void himo(FxDraw d, FxContext c, Vec3 from, Vec3 k, float nobi, float haru, float t, float kake, FxStyle hada, double hajime) {
        Kage.Michi m = new Kage.Michi(c.level, from, k);
        double saki = m.len * nobi;
        if (saki - hajime < 0.08) return;
        // 裾は広く、結び目へ向かって細く。たるめば波打ち、張れば一直線
        d.at(m.base).cloth(hada.erode(kake), 4, Mth.clamp((int) (m.len * 5), 6, 40), (u, v, o) -> {
            double z = hajime + (saki - hajime) * v, q = z / m.len, nami = (1 - haru) * 0.20 * Math.sin(z * 2.6 - t * 0.22) * Math.sin(Math.PI * Mth.clamp(q, 0, 1)), w = 0.115 - 0.035 * haru + 0.26 * Math.pow(1 - v, 3) * Math.min(1, hajime * 2);
            double lat = nami + (u - 0.5) * 2 * w;
            o.set((float) (m.f.x * z + m.r.x * lat), (float) (m.up(z) + 0.07 + 0.05 * (1 - Math.abs(u - 0.5) * 2) + 0.16 * haru * Math.sin(Math.PI * q)), (float) (m.f.z * z + m.r.z * lat));
            o.heat = iro(u, 0.5 + 0.5 * Math.sin(z * 5));
        });
    }

    /** 柱の根元に、紐が二巻き */
    private static void maki(FxDraw d, Vec3 at, FxStyle s) {
        for (int k = 0; k < 2; k++) {
            double y = 0.07 + 0.17 * k;
            d.at(at).cloth(s, 3, 28, (u, v, o) -> {
                double a = v * Math.PI * 2, r = Math.min(0.80, 0.56 / Math.max(Math.abs(Math.cos(a)), Math.abs(Math.sin(a)))) + 0.04 * Math.sin(Math.PI * u);
                o.set((float) (Math.cos(a) * r), (float) (y + 0.13 * u + 0.02 * Math.sin(a * 2)), (float) (Math.sin(a) * r));
                o.heat = iro(u, 0.5);
            });
        }
    }

    /** 影の杭 */
    private static void kui(FxDraw d, Vec3 at, float in) {
        if (in <= 0.01F) return;
        FxStyle s = FxStyle.tile("noise").uvA(1, 3).calm(0.6F).ramp(Kage.SUMI).glow(0).bloom(0).lit(0).soft(0).solid(true).fresnel(0.45F, 0.3F);
        d.at(at.add(0, -1.5 * (1 - in), 0)).rotX(7).rotZ(-6);
        d.lathe(s, 6, 6, (u, v, o) -> o.set(v > 0.86F ? 0.19F * (1 - v) / 0.14F : 0.14F + 0.05F * v, v * 1.5F, 1, 1));
    }

    /** 大きな蝶結び。x=術者から見た右、y=奥へ寝かせて起こした上。hira=輪の開き */
    private static void chou(FxDraw d, Vec3 k, Vec3 r, Vec3 f, float s, float hira, float haru, float t, FxStyle hada) {
        double ne = Math.toRadians(40);
        Vec3 Y = f.scale(Math.cos(ne)).add(0, Math.sin(ne), 0), N = f.scale(-Math.sin(ne)).add(0, Math.cos(ne), 0);
        float iki = 0.05F * Mth.sin(t * 0.21F);
        for (int g = -1; g <= 1; g += 2) {
            int q = g;
            // 垂れ
            d.at(k).cloth(hada, 4, 12, (u, v, o) -> {
                double w = (0.085 + 0.075 * v) * s, l = v * hira, kire = v > 0.9 ? 0.16 * (q * (u - 0.5) + 0.2) * (v - 0.9) * 10 : 0;
                double x = q * (0.10 + 0.80 * Math.pow(l, 0.85)) * s + (u - 0.5) * 2 * w * 0.9, y = -(0.98 * l - kire) * s + (u - 0.5) * 2 * w * 0.45 * q, z = (0.05 + 0.10 * Math.sin(v * 4.2 + t * 0.16 + q)) * s * v;
                oku(o, r, Y, N, x, y, z, 0.03);
                o.heat = iro(u, 0.5 + 0.5 * Math.sin(v * 4.2 + t * 0.16));
            });
            // 輪: しずく形。上の側が手前へ、下の側が奥へ
            d.at(k).cloth(hada, 5, 26, (u, v, o) -> {
                double a = v * Math.PI * 2, m = Math.sin(a / 2), L = Mth.lerp(u, 1.32, 0.98) * hira, H = Mth.lerp(u, 0.60, 0.27) * hira * (1 + iki - 0.12 * haru);
                double x = q * (0.06 + L * Math.pow(m, 0.9)) * s, y = (H * Math.sin(a) * Math.pow(m, 0.35) + 0.26 * L * m * m) * s, z = (0.10 + 0.20 * m * Math.cos(a * 0.5 + 0.4) + 0.10 * Math.sin(Math.PI * u) * m) * s;
                oku(o, r, Y, N, x, y, z, 0.03);
                o.heat = iro(u, v < 0.5 ? 0.9 : 0.1);
            });
        }
        // 結び目
        Vec3 c = k.add(N.scale(0.10 * s)).add(Y.scale(0.02 * s));
        d.at(c).cloth(hada, 6, 8, (u, v, o) -> {
            double a = (u - 0.5) * Math.PI, x = (v - 0.5) * 0.42 * s * hira, y = Math.sin(a) * 0.21 * s * hira * (1 + 0.25 * Math.sin(Math.PI * v)), z = Math.cos(a) * 0.17 * s;
            oku(o, r, Y, N, x, y, z, 0);
            o.heat = v < 0.13 || v > 0.87 ? 1.75F : (float) (0.55 + 0.5 * Math.sin(a));
        });
    }

    private static void oku(FxDraw.Node o, Vec3 r, Vec3 y, Vec3 n, double a, double b, double c, double soko) {
        o.set((float) (r.x * a + y.x * b + n.x * c), (float) Math.max(y.y * b + n.y * c, -0.10 + soko), (float) (r.z * a + y.z * b + n.z * c));
    }
}
