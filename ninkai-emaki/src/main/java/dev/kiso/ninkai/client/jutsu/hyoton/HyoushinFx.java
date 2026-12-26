package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyoushin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 氷針。題: 息をひそめて並ぶ十二本。扇の端から、琴の糸を弾くように一本ずつ離れる。 */
final class HyoushinFx {
    private static final Vec3 SUN = new Vec3(0.35, 0.85, 0.3).normalize();

    private HyoushinFx() {}

    static void register() {
        FxRegistry.register("hyoton/hyoushin/call", HyoushinFx::call);
        FxRegistry.register("hyoton/hyoushin/sasaru", HyoushinFx::sasaru);
        FxRegistry.registerEntity("hyoton/hyoushin/hari", (JutsuProjectile e) -> new Hari(e));
    }

    /** 六角の細い結晶。腹が太く、前へ長く尖る */
    private static Kata hari(int seed) {
        Kata k = new Kata().sheet(2.2F);
        k.paint(1, 1.35F, 1).toge(new Vector3f(0, 0, -0.26F), new Vector3f(0, 0, 0.62F), 0.058F, 6, 2, 0, 0.18F, 0.009F, seed);
        k.toge(new Vector3f(0, 0, -0.26F), new Vector3f(0, 0, -0.56F), 0.058F, 6, 1, 0, 0.18F, 0.009F, seed + 3);
        return k;
    }

    private static FxStyle koori() {
        return Koori.hada().heat(1.45F).alpha(0.80F).bloom(0.35F).glow(0.10F);
    }

    /** 自分の目から見る時の並び。頭の後ろでは見えないので、視界の上のふちへ扇を移す */
    static Vec3 mieru(Vec3 eye, Vec3 look, int i) {
        double a = Math.toRadians(-78 + 156.0 * i / (Hyoushin.HARI - 1));
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize(), up = side.cross(look).normalize();
        return eye.add(look.scale(1.75)).add(side.scale(-Math.sin(a) * 1.55)).add(up.scale(0.12 + 0.72 * Math.cos(a) + 0.07 * (i % 2)));
    }

    private static void call(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        boolean one = c.mine() && FxAnchor.firstPerson(e);
        int seed = c.raw.seed() & 1023;
        FxStyle ice = koori(), hoshi = FxStyle.flare().ramp(Koori.SHIMO).glow(1).bloom(1).lit(0), rikka = Koori.rikka(seed);
        Kata[] k = new Kata[4];
        for (int i = 0; i < 4; i++) k[i] = hari(seed + i * 31);
        double tall = e.getBbHeight();
        c.draw(Hyoushin.at(Hyoushin.HARI - 1) + 2, (d, t, age) -> {
            Vec3 feet = e.getPosition(d.partial()), eye = e.getEyePosition(d.partial()), look = e.getViewVector(d.partial()), f = look.multiply(1, 0, 1).normalize();
            for (int i = 0; i < Hyoushin.HARI; i++) {
                float a = age - i * 0.45F, left = Hyoushin.at(i) - age;
                if (a < 0 || left < 0) continue;
                float g = CoreCurve.back(a / 3.5F), pull = CoreCurve.clamp(1 - left / 2.5F);
                Vec3 p = (one ? mieru(eye, look, i) : Hyoushin.slot(feet, f, tall, i)).subtract(look.scale(0.22 * pull)).add(0, 0.02 * Mth.sin(age * 0.5F + i * 1.7F), 0);
                d.at(p).face(look).rotZ(i * 40 + age * 3).scale(Math.min(1, g) * (one ? 0.8F : 1.05F), Math.min(1, g) * (one ? 0.8F : 1.05F), g * (one ? 0.8F : 1.05F));
                Koori.facets(d, ice.heat(1.45F + 1.2F * (float) Math.exp(-a * 0.5F) + 0.7F * pull), k[i % 4], SUN, 2);
                // 結ばれる一瞬、六花がほどける
                if (a < 6) d.at(p).face(look).rotZ(i * 30).quad(rikka.alpha(0.9F * (1 - a / 6)).erode(a / 7), 0.14F + 0.09F * a * 0.5F, 0.14F + 0.09F * a * 0.5F);
                if (left < 2) d.billboard(hoshi.alpha(1 - left / 2), p.add(look.scale(0.5)), 0.24F, 0);
            }
        });
        c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(e.position().add(0, tall * 0.95, 0)).sphere(1.1F).speed(0.002F, 0.02F).gravity(0.002F).life(8, 20).size(0.03F, 0.07F).alpha(Curve.BELL).rate(3, 8);
    }

    private static final class Hari extends BodyFx<JutsuProjectile> {
        private final Kata k;
        private final FxStyle ice = koori(), trail = FxStyle.strip().ramp(Koori.SHIMO).heat(1.1F).glow(0.6F).bloom(0.7F).soft(0);
        private final boolean one;
        private final Vec3 start;
        private Vec3 off = Vec3.ZERO;

        Hari(JutsuProjectile e) {
            super(e);
            k = hari(e.seed() & 1023);
            start = e.position();
            Entity o = e.owner();
            one = o != null && c.mine() && FxAnchor.firstPerson(o);
            if (one) {
                // 一番近い並びの場所から出たように見せ、三 tick で本当の道筋へ寄せる
                Vec3 look = o.getLookAngle(), f = look.multiply(1, 0, 1).normalize();
                int best = 0;
                double near = 99;
                for (int i = 0; i < Hyoushin.HARI; i++) {
                    double q = Hyoushin.slot(o.position(), f, o.getBbHeight(), i).distanceToSqr(start);
                    if (q < near) {
                        near = q;
                        best = i;
                    }
                }
                off = mieru(o.getEyePosition(), look, best).subtract(start);
            }
        }

        @Override
        protected void update() {
            if (e.ending()) return;
            if (age % 2 == 0) c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at(1)).sphere(0.06F).speed(0, 0.02F).gravity(0.003F).life(6, 14).size(0.02F, 0.06F).alpha(Curve.BELL).burst(2);
        }

        private Vec3 at(float partial) {
            return e.getPosition(partial).add(off.scale(Math.max(0, 1 - (age + partial) / 3.5F)));
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (e.ending()) return;
            Vec3 v = e.velocity(), f = v.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : v.normalize(), p = at(partial);
            double back = Math.min(1.9, Math.max(0, p.distanceTo(start.add(off)) - 0.1));
            if (back > 0.1) d.beam(trail.alpha(0.65F), p.subtract(f.scale(back)), p, 0.035F);
            d.at(p).face(f).rotZ((age + partial) * 24).scale(1.15F);
            Koori.facets(d, ice.heat(1.7F), k, SUN, 2.2F);
        }
    }

    /** 刺さった針と、その根元に咲く小さな霜の花 */
    private static void sasaru(FxContext c) {
        Entity on = c.param(0, 0) > 0.5F ? c.entity() : null;
        Vec3 dir = c.dir, at = c.pos, n = on == null ? c.target.subtract(at).normalize() : dir.scale(-1);
        int seed = c.raw.seed() & 1023;
        Kata k = hari(seed), hana = new Kata().sheet(1.6F);
        for (int i = 0; i < 7; i++) {
            float a = i * Mth.TWO_PI / 7 + 0.4F * Koori.hash(seed + i), l = 0.16F + 0.16F * Koori.hash(seed + i * 3), x = Mth.sin(a), y = Mth.cos(a);
            hana.paint(1, 1.5F, 1).toge(new Vector3f(x * 0.03F, y * 0.03F, -0.02F), new Vector3f(x * l, y * l, l * 0.55F), 0.030F, 4, 1, 0, 0.3F, 0.006F, seed + i * 7);
        }
        Vec3 off = on == null ? Vec3.ZERO : at.subtract(on.position());
        FxStyle ice = koori(), fern = Koori.rikka(seed).heat(1.15F);
        float roll = Koori.hash(seed) * 360;
        c.draw(on == null ? 64 : 44, (d, t, age) -> {
            if (on != null && on.isRemoved()) return;
            Vec3 p = on == null ? at : on.getPosition(d.partial()).add(off);
            float out = CoreCurve.clamp((t - 0.72F) / 0.28F), g = CoreCurve.back(age / 4);
            // 刺さって震える
            Vec3 way = dir.add(new Vec3(0, 1, 0).scale(0.10 * Math.exp(-age * 0.4) * Mth.sin(age * 3.1F)));
            d.at(p.subtract(dir.scale(0.36))).face(way).scale(1.05F);
            Koori.facets(d, ice.heat(1.5F).erode(out), k, SUN, 1.8F);
            d.at(p.add(n.scale(0.01))).face(n).scale(g);
            Koori.facets(d, ice.heat(1.7F).erode(out), hana, SUN, 2);
            d.at(p.add(n.scale(0.02))).face(n).rotZ(roll).quad(fern.erode(Math.max(1 - Koori.smoothOut(age / 6), out)).alpha(0.9F), 0.40F, 0.40F);
        });
        Koori.kona(c, at, n, 0.42F, 5);
    }
}
