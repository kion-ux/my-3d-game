package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 氷華盾。題: 掌の前でひらく氷の八重咲き。蕾が前へふくらみ、外の輪から順にほどけて盾になり、終わりは花びらの一枚ずつが刃になる。 */
final class HyoukajunFx {
    /** 今ひらいている花。{残り, 受けた時の age, 終わり方(0=まだ 1=散る 2=飛ぶ)} */
    private static final Map<Integer, float[]> NOW = new HashMap<>();
    private static final float[] LEN = {1.62F, 1.22F, 0.80F}, WIDE = {1.10F, 0.84F, 0.56F}, ROOT = {0.40F, 0.30F, 0.18F};
    /** 蕾の時と、開ききった時の 花びらの起き上がり（度。0=寝ている 90=前を向く） */
    private static final float[] TOJI = {86, 92, 98}, HIRAKI = {6, 27, 54};

    private HyoukajunFx() {}

    static void register() {
        FxRegistry.register("hyoton/hyoukajun/saku", HyoukajunFx::saku);
        FxRegistry.register("hyoton/hyoukajun/uke", HyoukajunFx::uke);
        FxRegistry.register("hyoton/hyoukajun/chiru", c -> {
            float[] z = c.entity() == null ? null : NOW.get(c.entity().getId());
            if (z != null) z[2] = c.param(0, 0) > 0.5F ? 2 : 1;
        });
    }

    /** 花びら一枚。中ほどがふくらみ、先は小さく尖って外へ反る。縁に硬い白、真ん中に筋 */
    private static void petal(Kata k, int ring, float turn, float up, float curl, int seed) {
        int rows = 6;
        float len = LEN[ring], sn = Mth.sin(turn), cs = Mth.cos(turn), r = ROOT[ring], z = 0.05F * ring;
        float[][] p = new float[(rows + 1) * 3][3];
        for (int j = 0; j <= rows; j++) {
            float t = j / (float) rows, w = WIDE[ring] * 0.5F * (j == rows ? 0 : (float) Math.pow(Mth.sin(Mth.PI * (0.14F + 0.80F * t)), 0.72)) * (1 + 0.06F * (Koori.hash(seed + j) - 0.5F));
            if (j > 0) {
                float a = (up + 16 - curl * 44 * t * t) * Mth.DEG_TO_RAD;
                r += Mth.cos(a) * len / rows;
                z += Mth.sin(a) * len / rows;
            }
            for (int i = 0; i < 3; i++) {
                float x = (i - 1) * w, d = z + (i == 1 ? -0.10F * w : 0.13F * w);
                p[j * 3 + i] = new float[]{x * cs + r * sn, r * cs - x * sn, d};
            }
        }
        for (int j = 0; j < rows; j++) {
            float t0 = j / (float) rows, t1 = (j + 1F) / rows, h0 = 0.62F + 0.95F * t0 * t0 + 0.16F * ring, h1 = 0.62F + 0.95F * t1 * t1 + 0.16F * ring;
            for (int i = 0; i < 2; i++) {
                float[] a = p[j * 3 + i], b = p[j * 3 + i + 1], c = p[j * 3 + i + 4], d = p[j * 3 + i + 3];
                k.shade = 0.84F + 0.16F * Koori.hash(seed + j * 5 + i * 3);
                k.quad(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], d[0], d[1], d[2], h0, h1);
            }
            k.shade = 1;
            for (int i = 0; i < 3; i++) {
                // 縁と筋
                float[] a = p[j * 3 + i], d = p[j * 3 + i + 3], m0 = p[j * 3 + 1], m1 = p[j * 3 + 4], o0 = i == 1 ? p[j * 3] : m0, o1 = i == 1 ? p[j * 3 + 3] : m1;
                float w = i == 1 ? 0.035F : 0.075F, e = 0.012F;
                k.quad(a[0], a[1], a[2] + e, a[0] + (o0[0] - a[0]) * w, a[1] + (o0[1] - a[1]) * w, a[2] + (o0[2] - a[2]) * w + e, d[0] + (o1[0] - d[0]) * w, d[1] + (o1[1] - d[1]) * w, d[2] + (o1[2] - d[2]) * w + e, d[0], d[1], d[2] + e, i == 1 ? 1.9F : 3, i == 1 ? 2.2F : 3.4F);
            }
        }
    }

    private static void form(Kata k, float age, float hit, int seed) {
        k.clear();
        k.sheet(0.7F);
        for (int ring = 0; ring < 3; ring++) {
            float open = CoreCurve.back((age - 2.5F - ring * 1.6F) / 7), big = CoreCurve.back((age + 1 - ring * 0.6F) / 5);
            for (int i = 0; i < 8; i++) {
                int s = seed + ring * 97 + i * 13;
                float up = Mth.lerp(open, TOJI[ring], HIRAKI[ring] + 6 * (Koori.hash(s) - 0.5F)) + 1.6F * Mth.sin(age * 0.11F + i * 0.8F + ring) + hit * 14, at = k.n;
                petal(k, ring, (i + 0.5F * (ring % 2) + 0.08F * (Koori.hash(s + 1) - 0.5F)) * Mth.TWO_PI / 8, up, 0.35F + 0.65F * Mth.clamp(open, 0, 1.1F), s);
                if (big < 1) for (int o = (int) at; o < k.n; o += 9) for (int e = 0; e < 3; e++) k.v[o + e] *= Math.max(0.02F, big);
            }
        }
        // 蕊: 前へ立つ細い針
        for (int i = 0; i < 9; i++) {
            float a = i * 0.698F, l = (i == 0 ? 0.62F : 0.42F + 0.12F * Koori.hash(seed + i)) * CoreCurve.back((age - 8) / 5), q = i == 0 ? 0 : 0.10F;
            if (age > 8) k.paint(1, 1.9F, 1).toge(new Vector3f(Mth.sin(a) * q, Mth.cos(a) * q, 0.02F), new Vector3f(Mth.sin(a) * q * 2.6F, Mth.cos(a) * q * 2.6F, l), 0.030F, 4, 1, 0, 0.2F, 0.006F, seed + i * 7);
        }
        k.paint(1, 1, 1);
    }

    private static Vec3 face(Entity e, float partial) {
        return Vec3.directionFromRotation(Mth.clamp(e.getViewXRot(partial), -35, 25), e.getViewYRot(partial));
    }

    /** 花の芯のある所 */
    private static Vec3 heart(Entity e, float partial, boolean one) {
        Vec3 f = face(e, partial);
        return one ? e.getEyePosition(partial).add(f.scale(2.35)).add(0, -0.22, 0) : e.getPosition(partial).add(0, e.getBbHeight() * 0.68, 0).add(f.scale(1.25));
    }

    private static void saku(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int life = (int) c.param(0, 110), seed = c.raw.seed() & 1023;
        boolean one = c.mine() && FxAnchor.firstPerson(e);
        float[] state = {1, -99, 0, 0};
        NOW.put(e.getId(), state);
        FxStyle ice = Koori.hada().heat(1.30F).alpha(one ? 0.26F : 0.72F).bloom(0.30F), hibi = FxStyle.sprite("hibi_1").ramp(Koori.SHIMO).heat(1.2F).glow(0.5F).bloom(0.5F).lit(0).soft(0).bias(0.05F), rikka = Koori.rikka(2), niji = Koori.niji();
        Kata k = new Kata();
        Kudake[] ware = {null};
        Vec3[] put = new Vec3[2];
        float[] end = {0};
        c.draw(life + 50, (d, t, age) -> {
            state[3] = age;
            float p = d.partial();
            Vec3 sun = new Vec3(0.35 + 0.2 * Mth.sin(age * 0.05F), 0.8, 0.35).normalize();
            if (ware[0] == null && state[2] == 0 && age < life + 4 && e.isAlive()) {
                Vec3 at = heart(e, p, one), f = face(e, p);
                float since = age - state[1], hit = since < 0 ? 0 : (float) Math.exp(-since * 0.45), worn = 1 - state[0];
                form(k, age, hit * 0.35F, seed);
                d.at(at.subtract(f.scale(0.22 * hit))).face(f).rotZ(age * 0.35F + 14 * (1 - CoreCurve.out(age / 10)));
                Koori.facets(d, ice.heat(1.30F + 0.9F * (float) Math.exp(-Math.max(0, age - 9) * 0.35) * (age > 6 ? 1 : 0.4F) + 0.9F * hit), k, sun, 1.7F + 1.2F * hit);
                if (age < 16) d.quad(rikka.alpha(0.8F * (1 - age / 16)).erode(age / 18), 0.6F + 1.9F * CoreCurve.out(age / 12), 0.6F + 1.9F * CoreCurve.out(age / 12));
                if (worn > 0.05F) d.move(0, 0, 0.16).quad(hibi.erode(1 - Math.min(1, worn * 1.2F)).alpha(0.9F), 1.75F, 1.75F);
                if (!one) d.light(at, 5, 0xBFE8FF, 0.45F + hit);
                return;
            }
            if (ware[0] == null) {
                boolean fly = state[2] > 1.5F;
                NOW.remove(e.getId(), state);
                put[0] = heart(e, p, one);
                put[1] = fly ? e.getViewVector(p) : face(e, p);
                end[0] = age;
                form(k, Math.max(age, 30), 0, seed);
                ware[0] = new Kudake(k, 0.30F, 900, seed, (x, y, z, i, o) -> {
                    float h = Koori.hash(seed + i * 3), q = Koori.hash(seed + i * 7), l = Mth.sqrt(x * x + y * y);
                    // 内の輪が先に抜け、外の花びらが追う
                    o[0] = x * (fly ? 0.045F : 0.02F);
                    o[1] = y * (fly ? 0.045F : 0.02F) + (fly ? 0.03F : 0);
                    o[2] = fly ? 0.62F + 0.45F * h : 0.03F * h;
                    o[3] = fly ? l * 1.6F : (2.2F - l) * 2 + 2 * q;
                    o[4] = 0.10F + 0.25F * q;
                });
                ware[0].gravity = fly ? 0.012F : 0.035F;
                ware[0].floor = (float) (HakuginSekaiFx.ground(c, put[0], 0, 5).y - put[0].y);
                chiru(c, put[0], put[1], fly);
            }
            float gone = age - end[0];
            boolean fly = state[2] > 1.5F;
            d.at(put[0]).face(put[1]);
            ware[0].draw(d, ice.heat(1.5F).alpha(0.75F).erode(CoreCurve.clamp((gone - (fly ? 14 : 22)) / 12)), gone, fly ? 1.2F : 0.8F, (float) sun.x, (float) sun.y, (float) sun.z, 2.4F);
            ware[0].niji(d, niji.alpha(0.7F).erode(CoreCurve.clamp((gone - 14) / 12)), 3, 0.10F);
        });
        // 花びらが開く時に縁からこぼれる粉と、立ちのぼる冷気
        c.after(6, () -> {
            Vec3 at = heart(e, 1, one), f = face(e, 1);
            c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at).sphere(1.4F).outward().speed(0.02F, 0.08F).gravity(0.003F).drag(0.93F).life(12, 28).size(0.03F, 0.08F).alpha(Curve.BELL).burst(26);
            c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(0.8F).at(at).sphere(0.9F).dir(f, 60).speed(0.03F, 0.10F).drag(0.88F).life(10, 20).size(0.3F, 0.7F).alpha(0.6F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.3F, 1, 1)).rotation(0, 360).burst(one ? 3 : 8);
        });
        Koori.hana(c, HakuginSekaiFx.ground(c, e.position().add(face(e, 1).multiply(1, 0, 1).normalize().scale(1.2)), 0.6, 3), 2.2F, 3, 7, life);
    }

    /** 受け止めた一撃: 花が押され、当たった所から細かな破片 */
    private static void uke(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        float[] z = NOW.get(e.getId());
        if (z != null) {
            z[0] = c.param(0, 1);
            z[1] = z[3];
        }
        boolean one = c.mine() && FxAnchor.firstPerson(e);
        Vec3 at = heart(e, 1, one).add(c.dir.scale(0.35)), f = c.dir;
        FxStyle wa = FxStyle.ring(0.88F, 0.06F).ramp(Koori.SHIMO).glow(0.8F).bloom(0.8F).lit(0).soft(0);
        c.draw(8, (d, t, age) -> d.at(at).face(f).quad(wa.alpha(1 - t), 0.4F + 1.9F * CoreCurve.out(t), 0.4F + 1.9F * CoreCurve.out(t)));
        Koori.kona(c, at, f.add(0, 0.4, 0), 0.8F, 9);
        c.light(FxAnchor.at(at), 6, 0xCFF0FF, 1.4F, 5);
        if (c.mine()) FxScreen.shake(0.25F, 5);
    }

    private static void chiru(FxContext c, Vec3 at, Vec3 f, boolean fly) {
        if (!fly) {
            Koori.kona(c, at, new Vec3(0, 1, 0), 1.2F, 14);
            return;
        }
        FxStyle wa = FxStyle.ring(0.86F, 0.08F).ramp(Koori.SHIMO).glow(0.6F).bloom(0.7F).lit(0).soft(0.1F);
        c.draw(10, (d, t, age) -> {
            for (int i = 0; i < 3; i++) {
                float q = CoreCurve.clamp((age - i * 1.5F) / 7);
                if (q > 0 && q < 1) d.at(at.add(f.scale(0.6 + 5.5 * q))).face(f).quad(wa.alpha(0.8F * (1 - q)), 1.0F + 1.7F * q, 1.0F + 1.7F * q);
            }
        });
        c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(1).at(at).sphere(0.8F).dir(f, 26).speed(0.22F, 0.60F).drag(0.88F).life(12, 24).size(0.4F, 0.9F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.5F)).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.3F, 1, 1)).rotation(0, 360).burst(14);
        c.emit("ice_shard").ramp(Koori.USUI).glow(0.4F).bloom(0.5F).lit(0).at(at).sphere(1.1F).dir(f, 18).speed(0.45F, 0.95F).gravity(0.012F).drag(0.97F).life(12, 22).size(0.06F, 0.16F).spin(-25, 25).rotation(0, 360).pickFrame().burst(34);
        c.emit(FxStyle.spark()).ramp(Koori.SHIMO).glow(1).bloom(1).lit(0).at(at).sphere(0.9F).dir(f, 20).speed(0.4F, 0.9F).drag(0.92F).life(7, 14).size(0.02F, 0.05F).streak(3).burst(22);
        c.light(FxAnchor.at(at), 9, 0xCFF0FF, 2, 6);
        FxScreen.shake(0.4F, 7, at, 24);
    }
}
