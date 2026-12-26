package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyougarou;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** 氷牙狼。題: 風下へ鬣を寝かせて駆ける、割れたての氷。群れが扇に開き、順に跳んで、噛んだ形のまま砕ける。 */
final class HyougarouFx {
    private static final float SIZE = 1.32F;

    private HyougarouFx() {}

    static void register() {
        FxRegistry.register("hyoton/hyougarou/call", HyougarouFx::call);
        FxRegistry.register("hyoton/hyougarou/kudake", HyougarouFx::kudake);
        FxRegistry.registerEntity("hyoton/hyougarou/ookami", (JutsuZone e) -> new Hashiri(e));
    }

    static FxStyle hada() {
        return Koori.hada().heat(1.34F).alpha(0.68F).uvB(0.6F, 0.6F);
    }

    static FxStyle me() {
        return FxStyle.glow().ramp(Koori.SHIMO).heat(1.2F).glow(1).bloom(1).lit(0).soft(0);
    }

    /** 掌の下で地面が割れ、氷の牙が輪になって押し上がる */
    private static void call(FxContext c) {
        Vec3 at = c.pos, f = c.dir;
        int seed = c.raw.seed() & 1023;
        FxStyle ice = Koori.hada().alpha(0.62F), crack = FxStyle.sprite("hibi_1").ramp(Koori.SHIMO).heat(1.1F).glow(0.45F).bloom(0.5F).lit(0.2F);
        Kata k = new Kata().sheet(0.8F);
        for (int i = 0; i < 17; i++) {
            float a = i * Mth.TWO_PI / 17 + 0.3F * Koori.hash(seed + i), r = 1.0F + 0.55F * Koori.hash(seed + i * 3), l = 0.45F + 0.95F * Koori.hash(seed + i * 7), x = Mth.sin(a), z = Mth.cos(a);
            if (z > 0.55F) l *= 0.45F;
            k.paint(1, 1.1F, 1).toge(new org.joml.Vector3f(x * r, -0.15F, z * r), new org.joml.Vector3f(x * (r + l * 0.62F), l, z * (r + l * 0.62F)), 0.08F + 0.10F * l, 5, 2, 0.03F, 0.4F, 0.012F, seed + i * 13);
        }
        Kudake[] ware = {null};
        c.draw(34, (d, t, age) -> {
            d.decal(crack.erode(1 - Koori.smoothOut(age / 5)).alpha(1 - CoreCurve.smooth((age - 24) / 10)), at, 3.6F, seed, 1.2F);
            Vec3 sun = new Vec3(0.4, 0.8, 0.4).normalize();
            if (age < 13) {
                float up = CoreCurve.back(age / 5);
                Koori.facets(d.at(at).face(f).scale(0.7F + 0.3F * up, up, 0.7F + 0.3F * up), ice, k, sun, 1.4F);
                return;
            }
            if (ware[0] == null) {
                ware[0] = new Kudake(k, 0.4F, 300, seed, (x, y, z, i, o) -> {
                    o[0] = x * 0.05F;
                    o[1] = 0.05F + 0.10F * Koori.hash(seed + i);
                    o[2] = z * 0.05F;
                });
                ware[0].floor = 0;
            }
            ware[0].draw(d.at(at).face(f), ice.erode(CoreCurve.clamp((age - 24) / 10)), age - 13, 0.6F, 0.4F, 0.8F, 0.4F, 2);
        });
        Koori.hana(c, at, 3.4F, 1, 6, 90);
        Koori.kona(c, at.add(f.scale(0.4)).add(0, 0.2, 0), f.add(0, 0.9, 0), 1.3F, 18);
        Koori.yukikemuri(c, at, 0.9F, 9, 0.22F);
        if (c.mine()) FxScreen.shake(0.35F, 8);
    }

    /** 走る一頭 */
    private static final class Hashiri extends BodyFx<JutsuZone> {
        private final Ookami wolf;
        private final FxStyle ice = hada(), eye = me(), trail = FxStyle.strip().ramp(Koori.SHIMO).heat(0.95F).glow(0.45F).bloom(0.6F).soft(0.1F);
        private final Vec3[] past = new Vec3[9];
        private Vec3 dir = new Vec3(0, 0, 1), dirO = dir;
        private float run, runO, leap, leapO, pitch, pitchO;
        private int tracks;

        Hashiri(JutsuZone e) {
            super(e);
            wolf = new Ookami(e.getId() * 37 & 1023);
            Vec3 v = e.velocity().multiply(1, 0, 1);
            if (v.lengthSqr() > 1.0E-6) dir = dirO = v.normalize();
            run = runO = (e.getId() % 7) * 0.9F;
            LoopSound.follow(e, "hyoton.hyougarou.run", 0.9F, () -> !e.ending()).pitch(() -> 0.92 + (e.getId() % 5) * 0.05).fade(2, 3);
        }

        @Override
        protected void update() {
            Vec3 v = e.velocity(), flat = v.multiply(1, 0, 1), at = e.position();
            dirO = dir;
            runO = run;
            leapO = leap;
            pitchO = pitch;
            boolean jump = Math.round(e.fxParam()) == Hyougarou.LEAP;
            if (flat.lengthSqr() > 1.0E-4) dir = dir.lerp(flat.normalize(), 0.55).normalize();
            run += jump ? 0.1F : 0.62F + 0.9F * (float) flat.horizontalDistance();
            leap += ((jump ? 1 : 0) - leap) * 0.55F;
            float up = (float) Mth.atan2(v.y, flat.horizontalDistance() + 0.3);
            pitch += (Mth.clamp(up, -0.6F, 0.8F) * (jump ? 1 : 0.7F) - pitch) * 0.45F;
            for (int i = past.length - 1; i > 0; i--) past[i] = past[i - 1];
            past[0] = at.add(0, 0.95 * SIZE, 0).subtract(dir.scale(0.5));
            if (jump) return;
            // 霜の足あと: 右と左を交互に
            if (age % 3 == 0) {
                Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(tracks++ % 2 == 0 ? 0.24 : -0.24);
                Koori.hana(c, at.add(side), 0.62F + 0.25F * c.random.nextFloat(), 0, 4, 46);
            }
            if (age % 2 == 0) c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(0.8F).at(at.add(0, 0.12, 0).subtract(dir.scale(0.6))).sphere(0.2F).dir(dir.scale(-1).add(0, 0.5, 0), 40).speed(0.02F, 0.08F).drag(0.9F).life(9, 17).size(0.22F, 0.5F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).alpha(0.65F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.3F, 1, 1)).rotation(0, 360).burst(1);
            if (age % 3 == 1) c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at.add(0, 0.8, 0)).sphere(0.5F).speed(0, 0.02F).gravity(0.004F).life(8, 18).size(0.03F, 0.07F).alpha(Curve.BELL).burst(1);
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (e.ending()) return;
            float grow = CoreCurve.back((age + partial) / 6), l = Mth.lerp(partial, leapO, leap);
            wolf.pose(Mth.lerp(partial, runO, run), 1 - l, l, Mth.lerp(partial, pitchO, pitch), Math.max(l, 0.25F + 0.2F * Mth.sin((age + partial) * 0.5F)));
            Vec3 at = e.getPosition(partial), f = dirO.lerp(dir, partial).normalize(), sun = new Vec3(0.3, 0.85, 0.3).normalize();
            // 走った跡に残る冷気の筋
            for (int i = 0; i + 2 < past.length && past[i + 1] != null; i++) d.beam(trail.alpha(0.5F * (1 - i / 8F)), past[i], past[i + 1], 0.10F * (1 - i / 9F));
            d.at(at.add(0, 0.02, 0)).face(f).scale(SIZE * grow);
            Koori.facets(d, ice, wolf.kata, sun, 1.5F);
            Koori.facets(d, eye, wolf.me, sun, 0);
            d.light(at.add(0, 0.8, 0), 3.2F, 0xBFE8FF, 0.5F);
        }
    }

    /** 噛みついた姿のまま一瞬止まり、牙の形の氷を残して砕け散る */
    private static void kudake(FxContext c) {
        Vec3 at = c.pos, f = c.dir;
        boolean hit = c.param(0, 0) > 0.5F;
        int seed = c.raw.seed() & 1023, stop = hit ? 3 : 1;
        Ookami w = new Ookami(seed);
        w.pose(0, 0, 1, hit ? 0.15F : -0.2F, 1);
        FxStyle ice = hada(), eye = me();
        Vec3 sun = new Vec3(0.3, 0.85, 0.3).normalize();
        Kudake[] ware = {null};
        c.draw(46, (d, t, age) -> {
            d.at(at.add(0, 0.02, 0)).face(f).scale(SIZE);
            if (age < stop) {
                Koori.facets(d, ice.heat(1.9F), w.kata, sun, 2.4F);
                Koori.facets(d, eye, w.me, sun, 0);
                return;
            }
            if (ware[0] == null) {
                ware[0] = new Kudake(w.kata, 0.26F, 420, seed, (x, y, z, i, o) -> {
                    float h = Koori.hash(seed + i * 3), q = Koori.hash(seed + i * 7);
                    o[0] = x * 0.22F + (h - 0.5F) * 0.10F;
                    o[1] = 0.04F + 0.15F * q;
                    o[2] = 0.05F + 0.16F * h + z * 0.05F;
                });
                ware[0].gravity = 0.030F;
                ware[0].floor = (float) (HakuginSekaiFx.ground(c, at.add(0, 0.4, 0), 0.5, 4).y - at.y) / SIZE;
            }
            ware[0].draw(d, ice.erode(CoreCurve.clamp((age - 26) / 18)), age - stop, 1.2F, 0.3F, 0.85F, 0.3F, 2.6F);
        });
        Vec3 mouth = at.add(f.scale(1.1)).add(0, 0.9, 0), side = new Vec3(-f.z, 0, f.x);
        c.after(stop, () -> {
            Koori.kona(c, mouth, f.add(0, 0.5, 0), 1.1F, 16);
            c.light(FxAnchor.at(mouth), 6, 0xCFF0FF, 1.6F, 7);
        });
        if (!hit) return;
        FxScreen.shake(0.20F, 5, at, 14);
        // 噛み跡: 上下から閉じる八本の牙。相手に刺さったまま残り、やがて欠けて消える
        Entity prey = c.level.getEntity((int) c.param(2, 0));
        Vec3 off = prey == null ? Vec3.ZERO : mouth.subtract(prey.position());
        Kata fang = new Kata().sheet(1.2F);
        for (int i = 0; i < 8; i++) {
            float s = i % 4 / 3F * 2 - 1, up = i < 4 ? 1 : -1, l = 0.34F + 0.10F * (1 - s * s);
            fang.paint(1, 1.8F, 1).toge(new org.joml.Vector3f(s * 0.34F, up * 0.48F, 0.10F * s * s), new org.joml.Vector3f(s * 0.24F, up * (0.48F - l), 0.22F), 0.070F, 4, 1, 0, 0.2F, 0.008F, seed + i);
        }
        c.draw(stop - 1, 44, (d, t, age) -> {
            float shut = CoreCurve.back(age / 3), gone = CoreCurve.clamp((age - 30) / 14);
            Vec3 p = prey == null || prey.isRemoved() ? mouth : prey.getPosition(d.partial()).add(off);
            d.at(p.add(side.scale(0))).face(f).scale(1.15F, 1.7F - 0.75F * shut, 1.15F);
            Koori.facets(d, ice.heat(1.5F).erode(gone), fang, sun, 2);
        });
    }
}
