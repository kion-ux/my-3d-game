package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.anim.fp.FirstPerson;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.combat.entity.JutsuProjectile;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyoujintou;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 氷刃刀。題: 斬った跡が、斬った形のまま凍る。刃文は育つ霜。 */
final class HyoujintouFx {
    private HyoujintouFx() {}

    static void register() {
        FxRegistry.registerEntity("hyoton/hyoujintou/katana", (JutsuZone e) -> new Katana(e));
        FxRegistry.registerEntity("hyoton/hyoujintou/tsuki", (JutsuProjectile e) -> new Tsuki(e));
        FxRegistry.register("hyoton/hyoujintou/kiri", HyoujintouFx::kiri);
        FxRegistry.register("hyoton/hyoujintou/watari", HyoujintouFx::watari);
        FxRegistry.register("hyoton/hyoujintou/kaeshi", HyoujintouFx::kaeshi);
        FxRegistry.register("hyoton/hyoujintou/saku", HyoujintouFx::saku);
        FxRegistry.register("hyoton/hyoujintou/muhyou", HyoujintouFx::muhyou);
    }

    /**
     * 凍った斬り跡。局所 XZ 面の三日月で、+Z が前。外の縁は薄く白く、内は厚い。外側へ霜の刺が立つ。
     * 角は from→to の順に欠け(erode)の値へ 0..1 の順番を仮に入れておく
     */
    static Kata mikazuki(float r, float thick, float from, float to, int seed) {
        Kata k = new Kata().sheet(0.55F);
        int n = 26;
        float[][] p = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, a = Mth.lerp(u, from, to) * Mth.DEG_TO_RAD, w = thick * (float) Math.pow(Math.sin(Math.PI * Mth.clamp(u * 0.96F + 0.02F, 0, 1)), 0.75), j = 1 + 0.035F * (Koori.hash(seed + i * 3) - 0.5F);
            p[i] = new float[]{Mth.sin(a) * r * j, Mth.cos(a) * r * j, Mth.sin(a) * r * (1 - w * 0.45F), Mth.cos(a) * r * (1 - w * 0.45F), Mth.sin(a) * r * (1 - w), Mth.cos(a) * r * (1 - w), 0.055F * r * w / thick * (0.7F + 0.6F * Koori.hash(seed + i * 7))};
        }
        for (int i = 0; i < n; i++) {
            float[] a = p[i], b = p[i + 1];
            k.erode = i / (float) n;
            for (int s = -1; s <= 1; s += 2) {
                k.paint(0.88F + 0.12F * Koori.hash(seed + i * 11 + s), 1.35F, 1).quad(a[2], s * a[6], a[3], b[2], s * b[6], b[3], b[0], 0, b[1], a[0], 0, a[1], 0.95F, 1.7F);
                k.paint(0.88F + 0.12F * Koori.hash(seed + i * 13 + s), 0.95F, 0.85F).quad(a[4], 0, a[5], b[4], 0, b[5], b[2], s * b[6], b[3], a[2], s * a[6], a[3], 1.1F, 0.85F);
            }
            if (i % 3 == 1) {
                float l = r * (0.05F + 0.13F * Koori.hash(seed + i * 17)), x = a[0] / r, z = a[1] / r, side = Math.signum(to - from) * 0.8F;
                k.paint(1, 1.4F, 1).toge(new Vector3f(a[0] * 0.98F, 0, a[1] * 0.98F), new Vector3f(a[0] + (x + z * side) * l, l * (Koori.hash(seed + i * 19) - 0.5F), a[1] + (z - x * side) * l), 0.022F * r, 4, 1, 0, 0.2F, 0.006F, seed + i);
            }
        }
        k.erode = 0;
        return k;
    }

    static float[] order(Kata k) {
        float[] o = new float[k.n / 9];
        for (int i = 0; i < o.length; i++) {
            o[i] = k.v[i * 9 + 8];
            k.v[i * 9 + 8] = 0;
        }
        return o;
    }

    static void open(Kata k, float[] order, float run) {
        for (int i = 0; i < order.length; i++) k.v[i * 9 + 8] = CoreCurve.clamp((order[i] - run) / 0.08F + 1);
    }

    private static Vec3 sun(float a) {
        return new Vec3(0.5 * Mth.cos(a * 0.06F), 0.75, 0.5 * Mth.sin(a * 0.06F)).normalize();
    }

    // ------------------------------------------------------------ 刀

    private static final class Katana extends BodyFx<JutsuZone> {
        private final Yaiba yaiba = new Yaiba();
        private final Matrix4f bone = new Matrix4f();
        private final FxPose view = new FxPose();
        private int serial = -1, action, since = -99;

        Katana(JutsuZone e) {
            super(e);
        }

        private LivingEntity who() {
            return e.host() instanceof LivingEntity l ? l : e.owner();
        }

        @Override
        protected void update() {
            int code = (int) e.fxParam();
            if (code / 10 != serial) {
                if (serial >= 0) since = age;
                serial = code / 10;
                action = code % 10;
            }
            LivingEntity h = who();
            if (h == null) return;
            boolean fp = FxAnchor.firstPerson(h);
            if (age == 0) {
                // 霜が手の中へ吸い寄せられる
                Vec3 hand = h.position().add(0, 1.0, 0).add(h.getLookAngle().multiply(0.5, 0, 0.5));
                c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(0.8F).lit(0).at(hand).sphere(1.4F, 1).inward().speed(0.10F, 0.2F).drag(0.96F).life(7, 13).size(0.03F, 0.08F).alpha(Curve.BELL).burst(30);
                c.emit("ice_snowflake").ramp(Koori.SHIMO).glow(0.4F).bloom(0.3F).at(hand).sphere(1.1F, 1).inward().speed(0.07F, 0.14F).life(7, 12).size(0.05F, 0.11F).rotation(0, 360).spin(-12, 12).alpha(Curve.BELL).burst(12);
            }
            if (e.ending() || fp || !BoneSources.matrix(h, "item_r", 1, bone)) return;
            // 刃から冷気が滴る
            if (age > 6 && age % 2 == 0) {
                Vector3f p = bone.transformPosition(new Vector3f(0, 0, -4 - 20 * c.random.nextFloat()));
                Vec3 at = h.position().add(p.x, p.y, p.z);
                c.emit("mist_loop").ramp(Koori.KEMURI).matte().glow(0).soft(0.3F).at(at).sphere(0.05F).dir(new Vec3(0, -1, 0), 30).speed(0.01F, 0.03F).drag(0.95F).life(12, 22).size(0.10F, 0.24F).sizeCurve(Curve.of(0, 0.5F, 1, 1.5F)).alpha(0.45F, Curve.BELL).rotation(0, 360).randomStart().burst(1);
                if (age % 8 == 0) c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at).speed(0, 0.01F).life(5, 9).size(0.05F, 0.10F).alpha(Curve.BELL).burst(1);
            }
        }

        @Override
        public void render(FxDraw d, float partial) {
            LivingEntity h = who();
            if (h == null || h.isInvisible()) return;
            float a = age + partial, t = a - since, grow = CoreCurve.out((a - 1) / 6), gone = e.ending() ? e.fade(partial) : 0, flash = (float) Math.exp(-Math.max(0, a - 7) * 0.35) * (a > 7 ? 1 : 0) + (since > 0 && t < 10 ? 0.6F * (float) Math.exp(-Math.abs(t - 5) * 0.5) : 0);
            if (FxAnchor.firstPerson(h)) {
                if (!FirstPerson.arm(0, bone)) return;
                FxDraw v = d.anchor(view.set(true, 0, 0, 0));
                v.matrix().mul(bone).translate(0, -5.0F, 0);
                yaiba.draw(v, grow, gone, flash, new Vec3(0.3, 0.8, 0.5).normalize());
                return;
            }
            if (!BoneSources.matrix(h, "item_r", partial, bone)) return;
            d.at(h.getPosition(partial)).matrix().mul(bone);
            yaiba.draw(d, grow, gone, flash, sun(a));
        }
    }

    // ------------------------------------------------------------ 霜月

    private static void kiri(FxContext c) {
        int s = (int) c.param(0, 0), seed = c.raw.seed() & 1023;
        Vec3 at = c.pos, f = c.dir;
        float roll = s == 0 ? 34 : -34, r = 2.9F;
        Kata k = mikazuki(r, 0.30F, s == 0 ? 82 : -82, s == 0 ? -82 : 82, seed);
        float[] order = order(k);
        FxStyle ice = Koori.hada().heat(1.45F).alpha(0.56F).bloom(0.35F);
        Kudake[] ware = {null};
        c.draw(34, (d, t, age) -> {
            d.at(at).face(f).rotZ(roll);
            if (age < 9) {
                open(k, order, CoreCurve.out((age + 0.7F) / 2.6F) * 1.15F);
                Koori.facets(d, ice.heat(1.45F + 0.9F * (float) Math.exp(-age * 0.5)), k, sun(age), 1.8F);
                if (age < 4) d.warpHeat(at.add(f.scale(r * 0.7)), 1.6F, 0.35F * (1 - age / 4));
                return;
            }
            if (ware[0] == null) {
                open(k, order, 2);
                ware[0] = new Kudake(k, 0.22F, 260, seed, (x, y, z, i, o) -> {
                    o[0] = x * 0.012F + (Koori.hash(seed + i) - 0.5F) * 0.03F;
                    o[1] = 0.01F + 0.03F * Koori.hash(seed + i * 3);
                    o[2] = z * 0.016F;
                    o[3] = 2 * Koori.hash(seed + i * 5);
                });
                ware[0].gravity = 0.014F;
            }
            ware[0].draw(d, ice.erode(CoreCurve.clamp((age - 18) / 15)), age - 9, 0.9F, 0.3F, 0.8F, 0.4F, 2.4F);
        });
        Koori.kona(c, at.add(f.scale(r * 0.8)), f, 0.7F, 8);
    }

    /** 三の太刀。縦の三日月が霜を引いて飛ぶ */
    private static final class Tsuki extends BodyFx<JutsuProjectile> {
        private final Kata k;
        private final float[] order;
        private final int seed;
        private final FxStyle ice = Koori.hada().heat(1.5F).alpha(0.60F).bloom(0.4F), hibi = FxStyle.sprite("gennichi").ramp(Koori.SHIMO).glow(0.7F).bloom(0.4F).lit(0).soft(0.1F);
        private Kudake ware;
        private Vec3 f = new Vec3(0, 0, 1);
        private int stop = -1;

        Tsuki(JutsuProjectile e) {
            super(e);
            seed = e.seed() & 1023;
            k = mikazuki(1.75F, 0.42F, 88, -88, seed);
            order = order(k);
            if (e.velocity().lengthSqr() > 1.0E-6) f = e.velocity().normalize();
        }

        @Override
        protected void update() {
            if (!e.ending() && e.velocity().lengthSqr() > 0.01) f = e.velocity().normalize();
            if (e.ending() && stop < 0) {
                stop = age;
                Koori.kona(c, e.position(), f.add(0, 0.3, 0), 1.2F, 18);
            }
            if (stop >= 0) return;
            Vec3 g = HakuginSekaiFx.ground(c, e.position(), 0.2, 4);
            if (g != e.position()) Koori.hana(c, g, 1.3F + 0.5F * c.random.nextFloat(), 0, 5, 70);
            c.emit("ice_shard").ramp(Koori.USUI).glow(0.35F).bloom(0.4F).at(e.position()).box(0.1F, 1.4F, 0.1F).dir(f.scale(-1), 40).speed(0.03F, 0.12F).gravity(0.02F).drag(0.95F).life(12, 22).size(0.04F, 0.10F).spin(-20, 20).rotation(0, 360).pickFrame().burst(3);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial;
            Vec3 at = e.getPosition(partial).subtract(f.scale(0.9));
            if (stop < 0) {
                open(k, order, CoreCurve.out((a + 1) / 2.5F) * 1.15F);
                d.at(at).face(f).rotZ(90).scale(0.8F + 0.2F * CoreCurve.back(a / 4));
                Koori.facets(d, ice.heat(1.5F + 0.6F * (float) Math.exp(-a * 0.3)), k, sun(a * 6), 2.2F);
                d.at(at.add(f.scale(0.5))).face(f).quad(hibi.alpha(0.35F), 2.3F, 2.3F);
                d.light(at, 5, 0xCFF0FF, 0.9F);
                return;
            }
            float gone = a - stop;
            if (ware == null) {
                open(k, order, 2);
                ware = new Kudake(k, 0.24F, 300, seed, (x, y, z, i, o) -> {
                    o[0] = x * 0.04F;
                    o[1] = 0.05F * (Koori.hash(seed + i) - 0.3F);
                    o[2] = 0.05F + 0.16F * Koori.hash(seed + i * 3);
                });
                ware.gravity = 0;
            }
            d.at(at).face(f).rotZ(90);
            ware.draw(d, ice.erode(CoreCurve.clamp((gone - 4) / 12)), gone, 0.9F, 0.3F, 0.8F, 0.4F, 2.4F);
        }
    }

    // ------------------------------------------------------------ 氷渡り

    private static void watari(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 f = c.dir;
        float yaw = (float) Math.toDegrees(Math.atan2(-f.x, -f.z));
        FxStyle run = FxStyle.sprite("shimo_hashiri").ramp(Koori.SHIMO).heat(0.78F).glow(0.05F).lit(0.45F);
        Koori.yukikemuri(c, c.pos, 0.7F, 7, 0.20F);
        c.every(Hyoujintou.GLIDE + Hyoujintou.GLIDE_FROM + 2, i -> {
            Vec3 p = HakuginSekaiFx.ground(c, e.position().add(f.scale(0.8)), 0.6, 3);
            c.draw(80, (d, t, age) -> d.decal(run.erode(Math.max(1 - Koori.smoothOut(age / 4), CoreCurve.clamp((age - 58) / 22))), p, 1.15F, yaw + 18 * (i % 2 == 0 ? 1 : -1), 1));
            c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(0.8F).at(p.add(0, 0.15, 0)).sphere(0.3F).dir(f.scale(-1).add(0, 0.6, 0), 34).speed(0.05F, 0.18F).drag(0.88F).life(10, 20).size(0.25F, 0.6F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.3F, 1, 1)).rotation(0, 360).burst(2);
            c.emit(FxStyle.spark()).ramp(Koori.SHIMO).glow(1).bloom(0.8F).lit(0).at(p.add(0, 0.1, 0)).dir(f.scale(-1).add(0, 0.5, 0), 26).speed(0.12F, 0.32F).gravity(0.02F).drag(0.93F).life(6, 13).size(0.02F, 0.04F).streak(2.5F).burst(4);
        });
        if (c.mine()) {
            FxScreen.radialBlur(0.22F, 10);
            FxScreen.speedLines(0.25F, 10, 0xE6F6FF);
        }
    }

    /** 刃を返す音とともに、抜けた道に細い一線が走る */
    private static void kaeshi(FxContext c) {
        Vec3 a = c.pos.add(0, 1.0, 0), b = c.target.add(0, 1.0, 0);
        FxStyle line = FxStyle.strip().ramp(Koori.SHIMO).heat(1.2F).glow(1).bloom(1);
        c.draw(9, (d, t, age) -> d.beam(line.alpha(1 - t * t), a.lerp(b, CoreCurve.out(age / 2.5F) * 0.2F), b, 0.09F * (1 - t)));
        c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(a).line(b, 0.25F).speed(0, 0.03F).life(8, 18).size(0.03F, 0.09F).alpha(Curve.BELL).burst(26);
        if (c.mine()) FxScreen.shake(0.18F, 4);
    }

    /** 斬り口から咲く氷の花 */
    private static void saku(FxContext c) {
        Entity e = c.entity();
        Vec3 f = c.dir, at = (e == null ? c.pos : e.position()).add(0, (e == null ? 1.8 : e.getBbHeight()) * 0.55, 0);
        int seed = c.raw.seed() & 1023;
        Kata k = new Kata().sheet(0.8F);
        for (int i = 0; i < 16; i++) {
            float a = i * Mth.TWO_PI / 16 + 0.2F * Koori.hash(seed + i), l = 0.75F + 0.75F * Koori.hash(seed + i * 3), y = 0.55F * (Koori.hash(seed + i * 5) - 0.4F), x = Mth.sin(a), z = Mth.cos(a);
            k.paint(1, 1.2F, 1).toge(new Vector3f(x * 0.22F, y * 0.3F, z * 0.22F), new Vector3f(x * l, y * l, z * l), 0.05F + 0.07F * l, 5, 2, 0.03F, 0.4F, 0.010F, seed + i);
        }
        FxStyle ice = Koori.hada().heat(1.35F).alpha(0.58F);
        Kudake[] ware = {null};
        c.draw(46, (d, t, age) -> {
            d.at(at).face(f).rotZ(28);
            if (age < 15) {
                Koori.facets(d.scale(CoreCurve.back(age / 4)), ice.heat(1.35F + 0.9F * (float) Math.exp(-age * 0.4)), k, sun(age * 2), 1.8F);
                return;
            }
            if (ware[0] == null) {
                ware[0] = new Kudake(k, 0.3F, 260, seed, (x, y, z, i, o) -> {
                    o[0] = x * 0.10F;
                    o[1] = 0.04F + 0.10F * Koori.hash(seed + i);
                    o[2] = z * 0.10F;
                });
            }
            ware[0].draw(d, ice.erode(CoreCurve.clamp((age - 30) / 15)), age - 15, 0.8F, 0.4F, 0.8F, 0.3F, 2.2F);
        });
        Koori.kona(c, at, new Vec3(0, 1, 0), 1.0F, 14);
        c.light(FxAnchor.at(at), 6, 0xCFF0FF, 1.5F, 7);
    }

    // ------------------------------------------------------------ 霧氷

    /** 霜の林。羊歯の葉のような霜が、輪を追って立ち上がる */
    private static void muhyou(FxContext c) {
        Vec3 at = c.pos;
        int seed = c.raw.seed() & 1023;
        FxStyle crack = FxStyle.sprite("hibi_2").ramp(Koori.SHIMO).heat(1.1F).glow(0.5F).bloom(0.5F).lit(0.2F), ring = FxStyle.ring(0.92F, 0.05F).ramp(Koori.SHIMO).glow(0.5F).bloom(0.6F).soft(0.2F);
        c.draw(70, (d, t, age) -> d.decal(crack.erode(1 - Koori.smoothOut(age / 6)).alpha(1 - CoreCurve.smooth((age - 52) / 18)), at, 4.4F, seed, 1.4F));
        int n = 34;
        for (int i = 0; i < n; i++) {
            double r = 1.1 + 3.7 * Math.sqrt((i + 0.3) / n), a = i * 2.39996 + 0.4 * Koori.hash(seed + i);
            Vec3 p = HakuginSekaiFx.ground(c, at.add(Math.cos(a) * r, 0, Math.sin(a) * r), 1.4, 3);
            float h = (0.55F + 0.75F * Koori.hash(seed + i * 3)) * (1.25F - 0.12F * (float) r), yaw = (float) Math.toDegrees(a) + 60 * Koori.hash(seed + i * 5), lean = 4 + 4 * Koori.hash(seed + i * 9);
            int born = (int) (r * 1.3), life = 44 + (int) (10 * Koori.hash(seed + i * 7));
            FxStyle s = FxStyle.sprite("shimo_hashiri").ramp(Koori.SHIMO).heat(0.72F).glow(0.03F).bloom(0.10F).lit(0.50F).soft(0).solid(true);
            c.draw(born, life, (d, t, age) -> {
                float up = CoreCurve.back(age / 6), er = CoreCurve.clamp((age - life + 14) / 14);
                for (int j = 0; j < 3; j++) d.at(p.add(0, h * up - 0.06, 0)).rotY(yaw + j * 60).rotX(lean * Mth.sin(j * 2)).quad(s.erode(er), h * 0.62F * (0.6F + 0.4F * up), h * up);
            });
            if (i % 4 == 0) c.after(born, () -> c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(p.add(0, h, 0)).sphere(0.3F).upward(60).speed(0.01F, 0.05F).life(10, 22).size(0.03F, 0.08F).alpha(Curve.BELL).burst(4));
        }
        c.draw(9, (d, t, age) -> d.at(at.add(0, 0.25, 0)).rotX(90).quad(ring.alpha(1 - t), 0.6F + 5 * CoreCurve.out(t), 0.6F + 5 * CoreCurve.out(t)));
        Koori.yukikemuri(c, at, 1.2F, 10, 0.36F);
        Koori.hana(c, at, 3.6F, 0, 7, 100);
        c.light(FxAnchor.at(at.add(0, 0.8, 0)), 9, 0xCFF0FF, 1.6F, 8);
        FxScreen.shake(0.40F, 8, at, 16);
    }
}
