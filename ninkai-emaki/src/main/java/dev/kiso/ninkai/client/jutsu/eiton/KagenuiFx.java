package dev.kiso.ninkai.client.jutsu.eiton;

import static dev.kiso.ninkai.jutsu.pack.eiton.Kagenui.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 影縫いの見た目。縫い目は一針ずつ、大針は一本だけ */
final class KagenuiFx {
    /** 黒漆 / 金蒔絵 / 朱の糸 */
    private static final FxRamp URUSHI = FxRamp.stops(0F, 0x050406, 0.45F, 0x120C12, 0.72F, 0x3A2630, 0.88F, 0xA08890, 1F, 0xFFF4EC), KIN = FxRamp.stops(0F, 0x5A3408, 0.4F, 0xB87820, 0.75F, 0xF2C450, 1F, 0xFFF4C0), SHU = FxRamp.stops(0F, 0x5A0A0C, 0.4F, 0xB81E1C, 0.8F, 0xF05038, 1F, 0xFFC0A0);
    private static final float NAGASA = 5.2F;
    /** 糸を引かれた術者と、その時刻 */
    private static final Map<Integer, Long> HIITA = new HashMap<>();

    private KagenuiFx() {}

    static void register() {
        FxRegistry.register("eiton/kagenui/nuu", KagenuiFx::nuu);
        FxRegistry.register("eiton/kagenui/tomeru", KagenuiFx::tomeru);
        FxRegistry.register("eiton/kagenui/hiku", c -> {
            HIITA.put(c.raw.entityId(), c.level.getGameTime());
            hiku(c);
        });
        FxRegistry.register("eiton/kagenui/sakeru", KagenuiFx::sakeru);
    }

    /** 糸を引かれてから何tick。引かれていなければ負 */
    private static float hiita(FxContext c, long since, float partial) {
        Long t = HIITA.get(c.raw.entityId());
        return t == null || t < since ? -1 : c.level.getGameTime() - t + partial;
    }

    // ------------------------------------------------------------ 縫い目

    private static final double HARIME = 0.95;

    /** 地を縫う糸。針目は半分が地の上、半分が地の下。saki=針先の位置 */
    private static void ito(FxDraw d, Kage.Michi m, double a, double saki, float hari, float t, FxStyle s) {
        int n = (int) Math.ceil(saki / HARIME);
        for (int i = (int) (a / HARIME); i < n; i++) {
            double z0 = Math.max(a, i * HARIME), z1 = Math.min(saki, z0 + HARIME * 0.68);
            if (z1 - z0 < 0.06) continue;
            // 通ったばかりの針目はまだ緩く、きゅっと締まって地へ沈む
            double yurumi = 0.10 + 0.34 * Math.exp(-(saki - z1) * 0.55) * hari, fx = 0.13 * ((i & 1) == 0 ? 1 : -1);
            d.at(m.base).cloth(s, 2, 6, (u, v, o) -> {
                double z = z0 + (z1 - z0) * v, w = (u - 0.5) * 0.20 * (0.55 + 0.45 * Math.sin(v * Math.PI)), lat = fx * (v - 0.5) * 2 + w;
                o.set((float) (m.f.x * z + m.r.x * lat), (float) (m.up(z) + 0.05 + yurumi * Math.sin(v * Math.PI)), (float) (m.f.z * z + m.r.z * lat));
            });
        }
    }

    private static FxStyle itoHada() {
        return FxStyle.tile("nuno", "noise").uvA(1, 4).uvB(1, 3).calm(0.3F).ramp(Kage.HA).heat(0.62F).glow(0.06F).bloom(0.08F).lit(0).soft(0).edge(0.10F, 0).edgeSoft(0.04F).bias(0.12F);
    }

    private static void nuu(FxContext c) {
        float n = c.param(0, 5);
        Kage.Michi m = new Kage.Michi(c.level, c.pos, c.target);
        FxStyle s = itoHada(), obi = Kage.obiHada();
        long t0 = c.level.getGameTime();
        int owari = (int) n + OCHIRU + TOMERU + 6;
        c.draw(owari, (d, t, age) -> {
            float h = hiita(c, t0, d.partial());
            double saki = m.len * CoreCurve.clamp(age / n), kiru = h >= 0 ? m.len * CoreCurve.clamp(h / HIKU) : m.len * CoreCurve.smooth((age - owari + 9) / 9);
            if (kiru >= m.len) return;
            Kage.obi(d, m, 0.3 + kiru, saki, 0.20, age, obi);
            ito(d, m, 0.3 + kiru, saki, 1, age, s);
            // 縫い針: いるかのように地を出入りする
            if (age < n + 1) {
                double ph = saki / HARIME * Math.PI, y = 0.42 * Math.sin(ph * 2);
                hari(d.at(m.at(saki, 0).add(0, y, 0)).face(m.f).rotX((float) (90 - 50 * Math.cos(ph * 2))), 1.15F, 0);
            }
        });
        for (int i = 0; i * HARIME < m.len; i++) {
            int k = i;
            c.after((int) (i * HARIME / m.len * n), () -> {
                c.emit("dust_kick").ramp(c.dustRamp(c.pos)).matte().at(m.at(k * HARIME, 0)).ring(0.12F, 0.5F).upward(40).speed(0.05F, 0.13F).drag(0.88F).life(7, 12).size(0.18F, 0.4F).alpha(Curve.HOLD_FADE).playSpeed().burst(2);
            });
        }
    }

    // ------------------------------------------------------------ 針

    /** 針。局所の原点が穂先、+Y が頭。saki=1 なら大針（金の帯と朱の糸の穴） */
    private static void hari(FxDraw d, float len, float dai) {
        FxStyle s = FxStyle.tile("noise").uvA(1, 5).ramp(URUSHI).calm(0.8F).heat(0.75F).glow(0).bloom(0.05F).lit(0).soft(0).solid(true).fresnel(0.55F, 0.35F);
        float r = dai > 0 ? 0.135F : 0.035F;
        d.lathe(s, 8, 9, (u, v, o) -> o.set((float) (r * (v < 0.55 ? Math.pow(v / 0.55, 0.62) : v > 0.965 ? Math.sqrt(Math.max(0, 1 - (v - 0.965) / 0.035)) : 1)), (float) (v * len), 1, 1));
        if (dai <= 0) return;
        FxStyle k = FxStyle.tile("noise").uvA(2, 1).ramp(KIN).calm(0.6F).glow(0.12F).bloom(0.2F).lit(0).soft(0).solid(true).fresnel(0.4F, 0.4F);
        for (float y : new float[] {0.60F, 0.64F, 0.84F}) d.lathe(k, 8, 2, (u, v, o) -> o.set(r * 1.16F, (float) (len * (y + 0.018 * v)), 1, 1));
        // 糸を通す環
        d.push().move(0, len * 1.03, 0).rotX(90);
        d.lathe(k, 14, 5, (u, v, o) -> {
            double g = v * Math.PI * 2;
            o.set((float) (0.20 + 0.05 * Math.cos(g)), (float) (0.05 * Math.sin(g)), 1, 1);
        });
        d.pop();
    }

    /** 糸を握る手。自分の目からは、画面の右下へ細く入って来る */
    private static Vec3 te(Entity e, float partial) {
        Vec3 f = e.getViewVector(partial), r = new Vec3(-f.z, 0, f.x).normalize();
        return FxAnchor.firstPerson(e) ? e.getEyePosition(partial).add(f.scale(1.3)).add(r.scale(0.75)).add(0, -0.62, 0) : e.getPosition(partial).add(0, 1.15, 0).add(r.scale(0.35)).add(f.multiply(1, 0, 1).scale(0.45));
    }

    private static void tomeru(FxContext c) {
        Vec3 at = c.pos, f = c.dir;
        Entity foe = c.targetEntity();
        long t0 = c.level.getGameTime();
        int naga = (int) c.param(0, 80);
        double se = foe == null ? 1 : Mth.clamp(foe.getBbHeight() / 1.9, 0.6, 2.4);
        Vec3 ana = at.add(f.scale(KAGE * se));
        Vec3 g = new Vec3(ana.x, Kage.takasa(c.level, ana, at.y), ana.z);
        FxStyle ito = FxStyle.tile("nuno").uvA(1, 5).ramp(SHU).glow(0.05F).bloom(0.05F).lit(0).soft(0);
        c.draw(naga + 14, (d, t, age) -> {
            float h = hiita(c, t0, d.partial()), out = Math.max(CoreCurve.in((age - naga) / 12), h >= 0 ? CoreCurve.in((h - HIKU + 1) / 7) : 0);
            if (out >= 1) return;
            // 落ちて来た針は、刺さって震え、終わりは空へ抜ける
            float y = age < 1.2F ? 16 * (1 - age / 1.2F) : 0, furue = Mth.sin(age * 4.1F) * 7 * (float) Math.exp(-age * 0.28) + (h >= 0 && h < HIKU ? 12 * h / HIKU : 0) + Mth.sin(age * 0.9F) * 0.8F;
            Vec3 p = g.add(0, y - 0.75 + 14 * out, 0);
            d.at(p).face(f).rotX(-14).rotZ(furue);
            hari(d, NAGASA, 1);
            Vec3 me = d.toWorld(0, NAGASA * 1.03F, 0);
            // 朱の糸: 環から術者の側へ垂れ、引くと一直線に張る
            float haru = h >= 0 ? CoreCurve.out(h / 3) : 0;
            Vec3 te = haru > 0 && c.entity() != null ? te(c.entity(), d.partial()) : g.add(f.scale(-1.6)).add(f.yRot(1.57F).scale(1.1)).add(0, 0.06, 0);
            d.at(me).cloth(ito, 1, 14, (u, v, o) -> {
                Vec3 q = me.lerp(te, v).subtract(me);
                double tare = Math.sin(v * Math.PI) * (1 - haru) * (0.35 + 0.10 * Math.sin(age * 0.23 + v * 5)), w = (u - 0.5) * 0.13 * (1 - 0.8 * v * haru);
                o.set((float) (q.x + f.z * w + f.x * tare), (float) (q.y - tare * 0.6), (float) (q.z - f.x * w + f.z * tare));
            });
        });
        if (foe != null) c.draw(naga, (d, t, age) -> {
            float h = hiita(c, t0, d.partial());
            if (h >= 0 || foe.isRemoved()) return;
            // 体は縛られたまま、影だけがもがく。針に留められた胸を軸に、伸び、縮み、よじれる
            float aba = 0.55F + 0.45F * Mth.sin(age * 0.21F), in = CoreCurve.smooth(age / 3), out = CoreCurve.smooth((age - naga + 8) / 8);
            Vec3 muki = f.yRot((0.34F * Mth.sin(age * 1.15F) + 0.16F * Mth.sin(age * 2.7F)) * aba);
            Vec3 p = foe.getPosition(d.partial());
            Kage.kage(d, Kage.utsushi(foe, d.partial()), new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z), muki, (1.35 + 0.22 * Mth.sin(age * 1.7F) * aba) * in * (1 - 0.6 * out), 0, out * 0.8F);
        });
        // 刺さった瞬間
        c.after(1, () -> {
            FxScreen.shake(0.42F, 8, g, 30);
            FxStyle wa = FxStyle.ring(0.84F, 0.10F).ramp(Kage.HA).heat(0.8F).glow(0.2F).bloom(0.3F).soft(0);
            c.draw(9, (d, t, age) -> d.decal(wa.alpha(1 - t).erode(t * 0.8F), g, 0.5F + 2.6F * CoreCurve.out(t), 0, 1.4F));
            c.decal(FxStyle.sprite("rock_crack_2").ramp(Kage.SUMI).glow(0), g, 1.1F, 30, naga + 10);
            c.emit("dust_kick").ramp(c.dustRamp(g)).matte().at(g).ring(0.4F, 0.4F).outward().lift(0.08F).speed(0.12F, 0.28F).drag(0.87F).life(10, 20).size(0.5F, 1.2F).alpha(Curve.HOLD_FADE).playSpeed().burst(12);
            c.emit("rock_pebble").ramp(c.dustRamp(g)).matte().at(g).upward(34).speed(0.2F, 0.5F).gravity(0.045F).bounce(0.35F).life(16, 30).size(0.03F, 0.09F).playSpeed().burst(14);
            Kage.shizuku(c, g, new Vec3(0, 1, 0), 40, 0.4F, 12);
        });
        // もがく影の縁から墨が散る
        c.emit("shadow_flame").ramp(Kage.SUMI).glow(0).lit(0).at(g).ring(1.0F, 0.6F).upward(12).speed(0.01F, 0.05F).life(10, 18).size(0.25F, 0.7F).erode(Curve.of(0, 0.05F, 0.6F, 0.2F, 1, 1)).playSpeed().rate(0.6F, naga - 6);
    }

    // ------------------------------------------------------------ 糸を引く

    /** 縫い目が術者の側から順に、ばりばりと裂けて行く */
    private static void hiku(FxContext c) {
        Kage.Michi m = new Kage.Michi(c.level, c.target, c.pos);
        for (int i = 0; i * HARIME < m.len; i++) {
            int k = i;
            c.after((int) (i * HARIME / m.len * HIKU), () -> {
                Vec3 p = m.at(k * HARIME, 0);
                c.emit("ink_splash_3").ramp(Kage.HA).heat(0.6F).glow(0.05F).at(p).upward(30).speed(0.14F, 0.34F).gravity(0.035F).life(8, 15).size(0.25F, 0.7F).playSpeed().burst(3);
                c.debris(p, new Vec3(0, 1, 0), 0.6F, 0.34F, 3, 0.13F);
            });
        }
        FxScreen.shake(0.25F, HIKU + 2, c.pos, 26);
    }

    /** 敵の影が術者の側へ伸びて、体を引き倒す */
    private static void sakeru(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 mae = c.dir;
        c.draw(HIKU + 14, (d, t, age) -> {
            if (e.isRemoved()) return;
            float k = CoreCurve.in(age / HIKU), out = CoreCurve.smooth((age - HIKU - 2) / 11);
            Vec3 p = e.getPosition(d.partial());
            Kage.kage(d, Kage.utsushi(e, d.partial()), new Vec3(p.x, Kage.takasa(c.level, p, p.y), p.z), mae, 1.0 + 1.9 * k - 1.6 * out, 0, out);
        });
        c.after(HIKU, () -> {
            Vec3 p = e.position();
            c.emit("dust_kick").ramp(c.dustRamp(p)).matte().at(p).ring(0.6F, 0.4F).outward().lift(0.05F).speed(0.12F, 0.30F).drag(0.87F).life(12, 22).size(0.6F, 1.4F).alpha(Curve.HOLD_FADE).playSpeed().burst(14);
            Kage.shizuku(c, p.add(0, 0.1, 0), mae.add(0, 0.6, 0), 44, 0.45F, 14);
            FxScreen.shake(0.45F, 8, p, 30);
        });
    }
}
