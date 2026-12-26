package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.hyoton.Shimobashiri;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 霜走り。題: 地を縫う白い針目。筋が走り抜けたあとを追って、左右の棘が前へなびきながら逆立つ。 */
final class ShimobashiriFx {
    private static final Vec3 SUN = new Vec3(0.35, 0.85, 0.3).normalize();

    private ShimobashiriFx() {}

    static void register() {
        FxRegistry.register("hyoton/shimobashiri/hashiru", ShimobashiriFx::hashiru);
        FxRegistry.register("hyoton/shimobashiri/ashi", ShimobashiriFx::ashi);
    }

    /** 根元から順に生える棘の集まり。生える時刻を棘ごとに持つ */
    static final class Hae {
        final Kata kata = new Kata().sheet(0.9F);
        private final List<float[]> roots = new ArrayList<>();
        private float[] rest = new float[0];

        /** @param when 生え始める tick */
        void add(Vector3f from, Vector3f to, float r, int sides, int rows, float when, int seed) {
            int at = kata.n;
            kata.paint(1, 1.15F, 1).toge(from, to, r, sides, rows, 0.02F, 0.45F, 0.010F, seed);
            roots.add(new float[]{at, kata.n, from.x, from.y, from.z, when});
        }

        void done() {
            rest = Arrays.copyOf(kata.v, kata.n);
        }

        /** @param speed 一本が伸びきる tick */
        void grow(float age, float speed) {
            for (float[] r : roots) {
                float g = age < r[5] ? 0 : CoreCurve.back((age - r[5]) / speed);
                for (int o = (int) r[0]; o < r[1]; o += 9) for (int e = 0; e < 3; e++) kata.v[o + e] = r[2 + e] + (rest[o + e] - r[2 + e]) * g;
            }
        }
    }

    private static void hashiru(FxContext c) {
        Vec3 from = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), right = new Vec3(-f.z, 0, f.x);
        int seed = c.raw.seed() & 1023, life = (int) c.param(0, 120);
        float yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
        FxStyle groove = FxStyle.sprite("shimo_hashiri").ramp(Koori.SHIMO).heat(0.74F).glow(0.05F).lit(0.45F), ice = Koori.hada().heat(1.3F).alpha(0.70F);
        Hae hae = new Hae();
        List<Vec3> path = new ArrayList<>();
        Vec3 last = from;
        for (double s = 0.2; s < Shimobashiri.NAGASA; s += 0.55) {
            Vec3 q = from.add(f.scale(s)), g = HakuginSekaiFx.ground(c, new Vec3(q.x, last.y, q.z), 1.3, 4);
            if (g.y - last.y > 1.25) break;
            last = new Vec3(q.x, g.y, q.z);
            path.add(last);
            int j = path.size();
            float when = (float) (Shimobashiri.DERU + s / Shimobashiri.HAYASA), far = (float) (s / Shimobashiri.NAGASA);
            // 白い筋: 進む向きへ重ねて敷く
            if (j % 3 == 1) {
                Vec3 at = last;
                c.draw(Math.round(when), life - Math.round(when), (d, t, age) -> d.decal(groove.erode(Math.max(1 - Koori.smoothOut(age / 4), CoreCurve.clamp((t - 0.80F) / 0.20F))), at, 1.75F, yaw, 1.2F));
            }
            if (j % 4 == 2) Koori.hana(c, last.add(right.scale((Koori.hash(seed + j) - 0.5) * 2.4)), 1.0F + 0.7F * Koori.hash(seed + j * 3), Math.round(when) + 1, 5, life - 30);
            if (s < 1.1) continue;
            for (int side = -1; side <= 1; side += 2) {
                float h = Koori.hash(seed + j * 11 + side), h2 = Koori.hash(seed + j * 17 + side * 3);
                if (h < 0.10F) continue;
                // 大小の波を作りながら、先へ行くほど高く
                float l = (0.38F + 0.62F * h2 * h2 + 0.55F * far + 0.25F * Mth.sin(j * 0.9F)) * (h > 0.86F ? 1.35F : 1);
                Vec3 b = last.subtract(from).add(right.scale(side * (0.82 + 0.40 * h))), tip = b.add(right.scale(side * l * 0.62)).add(f.scale(l * (0.55 + 0.3 * h2))).add(0, l * 1.05, 0);
                hae.add(new Vector3f((float) b.x, (float) b.y - 0.12F, (float) b.z), tip.toVector3f(), 0.055F + 0.095F * l, 5, 2, when + 1.2F, seed + j * 13 + side);
            }
        }
        // 走り着いた先で、花のように立ち上がる
        float end = Shimobashiri.DERU + (float) (path.size() * 0.55 / Shimobashiri.HAYASA);
        Vec3 stop = last, o = last.subtract(from);
        for (int i = 0; i < 9; i++) {
            float a = i * 0.698F + 0.3F * Koori.hash(seed + i * 5), l = 0.9F + 0.9F * Koori.hash(seed + i * 23), x = Mth.sin(a), z = Mth.cos(a);
            hae.add(new Vector3f((float) o.x + x * 0.35F, (float) o.y - 0.12F, (float) o.z + z * 0.35F), new Vector3f((float) o.x + x * (0.35F + l * 0.6F), (float) o.y + l, (float) o.z + z * (0.35F + l * 0.6F)), 0.06F + 0.10F * l, 5, 2, end + i % 3, seed + i * 71);
        }
        hae.done();
        int wareru = 82;
        Kudake[] ware = {null};
        c.draw(wareru + 60, (d, t, age) -> {
            d.at(from);
            if (age < wareru) {
                hae.grow(age, 3.2F);
                Koori.facets(d, ice.heat(1.3F + 0.8F * (float) Math.exp(-Math.max(0, age - end) * 0.25)), hae.kata, SUN, 1.6F);
                return;
            }
            if (ware[0] == null) {
                hae.grow(999, 1);
                ware[0] = new Kudake(hae.kata, 0.34F, 900, seed, (x, y, z, i, w) -> {
                    float h = Koori.hash(seed + i * 3);
                    w[0] = (h - 0.5F) * 0.08F;
                    w[1] = 0.03F + 0.08F * Koori.hash(seed + i * 7);
                    w[2] = (Koori.hash(seed + i * 5) - 0.5F) * 0.08F;
                    // 走った順に崩れる
                    w[3] = Mth.sqrt(x * x + z * z) * 0.9F;
                });
                ware[0].floor = (float) (Math.min(from.y, stop.y) - from.y);
            }
            ware[0].draw(d, ice.erode(CoreCurve.clamp((age - wareru - 30) / 24)), age - wareru, 0.8F, (float) SUN.x, (float) SUN.y, (float) SUN.z, 2);
        });

        // 着いた掌: 冷気の輪
        c.after(2, () -> {
            Koori.yukikemuri(c, from.add(f.scale(0.5)), 0.7F, 8, 0.20F);
            Koori.kona(c, from.add(f.scale(0.6)).add(0, 0.15, 0), f.add(0, 0.5, 0), 0.9F, 9);
            Koori.hana(c, from.add(f.scale(0.4)), 1.9F, 0, 5, 80);
            if (c.mine()) FxScreen.shake(0.18F, 5);
        });
        // 先頭: 砕氷船の舳先のように、粉雪と破片を左右へ撥ねる
        FxStyle hoshi = FxStyle.flare().ramp(Koori.SHIMO).glow(1).bloom(1).lit(0);
        c.draw(Shimobashiri.DERU, Math.round(end) - Shimobashiri.DERU + 1, (d, t, age) -> {
            int i = Mth.clamp((int) (t * path.size()), 0, path.size() - 1);
            Vec3 p = path.get(i).add(0, 0.18, 0);
            d.billboard(hoshi.alpha(0.8F), p, 0.75F, age * 20);
            d.light(p, 5, 0xCFF0FF, 1.1F);
        });
        for (int i = 0; i < path.size(); i += 2) {
            Vec3 p = path.get(i);
            c.after(Shimobashiri.DERU + (int) (i * 0.55 / Shimobashiri.HAYASA), () -> {
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 way = f.scale(0.9).add(right.scale(s * 0.8)).add(0, 0.55, 0);
                    c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(0.8F).at(p.add(right.scale(s * 0.6)).add(0, 0.12, 0)).sphere(0.25F).dir(way, 22).speed(0.10F, 0.26F).drag(0.87F).life(11, 22).size(0.30F, 0.75F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).alpha(0.8F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.25F, 1, 1)).rotation(0, 360).burst(2);
                    c.emit("ice_shard").ramp(Koori.USUI).glow(0.35F).bloom(0.4F).at(p.add(right.scale(s * 0.6)).add(0, 0.15, 0)).dir(way, 26).speed(0.12F, 0.34F).gravity(0.035F).drag(0.95F).bounce(0.25F).life(12, 26).size(0.04F, 0.11F).spin(-20, 20).rotation(0, 360).pickFrame().burst(2);
                }
            });
        }
        // 霜の上を滑る術者: 足元から弧を描く雪しぶき
        Entity e = c.entity();
        if (e == null) return;
        Vec3[] was = {e.position()};
        c.every(84, i -> {
            Vec3 now = e.position(), v = now.subtract(was[0]).multiply(1, 0, 1);
            was[0] = now;
            if (i < 8 || v.length() < 0.16 || !e.onGround()) return;
            Vec3 g = now.add(0, 0.05, 0), sd = new Vec3(-v.z, 0, v.x).normalize().scale(i / 5 % 2 == 0 ? 0.2 : -0.2);
            if (i % 3 == 0) Koori.hana(c, g.add(sd), 0.7F, 0, 4, 40);
            c.emit(FxStyle.spark()).ramp(Koori.SHIMO).glow(1).bloom(0.8F).lit(0).at(g.add(sd)).dir(v.scale(-1).add(sd.scale(1.2)).add(0, 0.12, 0), 20).speed(0.10F, 0.26F).gravity(0.02F).drag(0.93F).life(6, 13).size(0.02F, 0.04F).streak(2.5F).burst(3);
            c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(0.6F).at(g.add(sd)).dir(v.scale(-1).add(0, 0.15, 0), 30).speed(0.03F, 0.10F).drag(0.88F).life(9, 16).size(0.18F, 0.42F).alpha(0.7F, Curve.HOLD_FADE).rotation(0, 360).burst(1);
        });
    }

    /** 足を捕らえた氷。膝まで斜めに噛み上がり、解ける時に割れる */
    private static void ashi(FxContext c) {
        Entity t = c.entity();
        if (t == null) return;
        int seed = c.raw.seed() & 1023;
        float r = Math.max(0.3F, t.getBbWidth() * 0.55F), tall = Mth.clamp(t.getBbHeight() * 0.42F, 0.4F, 2F);
        Hae hae = new Hae();
        for (int i = 0; i < 11; i++) {
            float a = i * Mth.TWO_PI / 11 + 0.4F * Koori.hash(seed + i), l = tall * (0.55F + 0.75F * Koori.hash(seed + i * 7)), x = Mth.sin(a), z = Mth.cos(a), in = i % 3 == 0 ? 0.5F : -0.35F;
            hae.add(new Vector3f(x * r * 1.15F, -0.1F, z * r * 1.15F), new Vector3f(x * r * (1.15F + in), l, z * r * (1.15F + in)), 0.07F + 0.11F * l, 5, 2, i * 0.25F, seed + i * 13);
        }
        hae.done();
        FxStyle ice = Koori.hada().heat(1.35F).alpha(0.72F);
        Kudake[] ware = {null};
        Vec3 at = t.position();
        c.draw(72, (d, q, age) -> {
            Vec3 p = age < 30 && !t.isRemoved() ? t.getPosition(d.partial()) : at;
            d.at(new Vec3(p.x, at.y, p.z));
            if (age < 30) {
                hae.grow(age, 3);
                Koori.facets(d, ice.heat(1.35F + (float) Math.exp(-age * 0.3)), hae.kata, SUN, 1.8F);
                return;
            }
            if (ware[0] == null) {
                ware[0] = new Kudake(hae.kata, 0.3F, 260, seed, (x, y, z, i, w) -> {
                    w[0] = x * 0.10F;
                    w[1] = 0.05F + 0.10F * Koori.hash(seed + i);
                    w[2] = z * 0.10F;
                });
                ware[0].floor = 0;
                Koori.kona(c, at.add(0, 0.4, 0), new Vec3(0, 1, 0), 0.9F, 8);
            }
            ware[0].draw(d, ice.erode(CoreCurve.clamp((age - 52) / 18)), age - 30, 1, (float) SUN.x, (float) SUN.y, (float) SUN.z, 2);
        });
        Koori.hana(c, at, r * 3.4F, 0, 4, 60);
        Koori.kona(c, at.add(0, 0.3, 0), new Vec3(0, 1, 0), 0.8F, 8);
    }
}
