package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.Jusou.*;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.mokuton.Jusou;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 樹槍の見た目。題: 春の一突き。掌から太い枝が裂けて伸び(0-2)、削いだような白木の穂先で貫き、止まる。
 * 刺さったまま小枝と若葉が一斉に芽吹き(8-14)、葉が満ちた所で幹が内から割れて砕ける(16)。
 */
final class JusouFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** 削ぎたての白木 */
    private static final FxRamp SHIRAKI = FxRamp.stops(0F, 0x6A4424, 0.35F, 0xB4854E, 0.65F, 0xE6C48A, 1F, 0xFFF6DC);

    private JusouFx() {}

    static void register() {
        FxRegistry.register("mokuton/jusou/nobiru", JusouFx::nobiru);
        FxRegistry.register("mokuton/jusou/sasaru", JusouFx::sasaru);
    }

    /** 枝の芯の道筋。まっすぐに見えて、節で少しずつ折れる */
    private static Vec3[] line(Vec3 from, Vec3 look, int i, double len, int n) {
        Vec3 d = Jusou.way(look, i), side = look.cross(UP);
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look);
        // 三つに裂けた太い根もとから、七本へ分かれる
        double lead = (i - 3) * 0.075;
        Vec3 start = from.subtract(look.scale(0.15)).add(side.scale(lead)), split = from.add(Jusou.way(look, i < 2 ? 1 : i < 5 ? 3 : 5).scale(len * 0.22)).add(side.scale(lead * 0.8));
        Vec3 end = from.add(0, 0.30, 0).add(d.scale(len));
        Vec3[] p = new Vec3[n + 1];
        for (int j = 0; j <= n; j++) {
            double u = j / (double) n, w = 0.20 * Math.sin(Math.PI * u);
            Vec3 a = u < 0.22 ? start.lerp(split, u / 0.22) : split.lerp(end, (u - 0.22) / 0.78);
            p[j] = a.add(side.scale((Te.hash(i * 17 + j) - 0.5) * w * 1.6)).add(up.scale((Te.hash(i * 23 + j + 5) - 0.5) * w * 1.6));
        }
        return p;
    }

    private static void nobiru(FxContext c) {
        Vec3 from = c.pos, look = c.dir.normalize();
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        // 腰を落とした掌の高さから生やす。一人称では、掌の先・画面の下から出して視界を空ける
        Vec3 o = fp ? from.add(look.scale(0.55)).add(0, -0.46, 0) : from.add(look.scale(0.10)).add(0, -0.40, 0);
        int n = 13;
        Vec3[][] at = new Vec3[HON][];
        float[] len = new float[HON];
        for (int i = 0; i < HON; i++) {
            len[i] = c.param(i, (float) NAGASA);
            at[i] = line(o, look, i, len[i], n);
        }
        Mori m = new Mori(o, 12);
        m.base[0] = o;
        m.plant(1, () -> {
            Ki k = new Ki(o.hashCode() * 31L + 11);
            Ki.Shape thin = new Ki.Shape();
            thin.flare = 0;
            for (int i = 0; i < HON; i++) {
                Vector3f[] p = new Vector3f[n + 1];
                for (int j = 0; j <= n; j++) p[j] = at[i][j].subtract(o).toVector3f();
                float fat = 0.21F - 0.018F * Math.abs(i - 3);
                k.vine(0, thin, p, null, j -> {
                    float u = j / (float) n;
                    // 掌の間では細く絞り、押し出されて太る
                    return fat * (1 - 0.62F * u) * (1 + 0.20F * Mth.sin(j * 2.3F)) * Math.min(1, 0.30F + 0.70F * j / 2.5F) + 0.012F;
                }, 7, 0, 0.9F);
                // 途中の折れ枝。刺さる向きへ寝ている
                for (int b = 0; b < 3; b++) {
                    int j = 4 + b * 3;
                    Vector3f q = new Vector3f(p[j]), w = new Vector3f(p[j + 1]).sub(p[j]).normalize(), s = new Vector3f(w).cross(0, 1, 0).normalize().mul(b % 2 == 0 ? 1 : -1).add(0, 0.5F * (k.rnd.nextFloat() - 0.3F), 0);
                    float l = 0.45F + 0.55F * k.rnd.nextFloat();
                    Vector3f[] t = new Vector3f[5];
                    for (int g = 0; g < 5; g++) {
                        float u = g / 4F;
                        t[g] = new Vector3f(q).add(new Vector3f(w).mul(l * u)).add(new Vector3f(s).mul(l * 0.62F * u * (1.2F - 0.2F * u)));
                    }
                    k.vine(0, thin, t, null, g -> fat * 0.42F * (1 - g / 4F * 0.94F), 5, 0.25F + 0.5F * j / n, 0.35F + 0.6F * j / n);
                }
            }
            return k;
        });
        Mori.Iro hi = Te.hi(c.level);
        Ha leaves = new Ha(HON * 26);
        FxStyle leaf = Ha.style(), hosaki = FxStyle.tile("flow", "noise").uvA(1, 2).uvB(2, 3).calm(0.6F).ramp(SHIRAKI).glow(0.08F).lit(0.7F).soft(0).solid(true),
            wind = FxStyle.tile("wind").uvA(1, 1).scrollA(-0.12F, 0).calm(0.4F).ramp(FxRamp.stops(0F, 0x6A8A5A, 0.5F, 0xD8EEB8, 1F, 0xFFFFFF)).glow(0.35F).bloom(0.2F).soft(0.3F).edge(0.25F, 0.40F).edgeSoft(0.5F);
        c.draw(KUDAKU + 6, (d, u, age) -> {
            float shot = CoreCurve.out((age + 0.7F) / 2.6F), swell = CoreCurve.smooth((age - ME) / (KUDAKU - ME)), gone = CoreCurve.clamp((age - KUDAKU) / 5F);
            m.iro.set(hi);
            m.time = age;
            m.grow[0] = 1.15F * shot;
            m.thick[0] = 1 + 0.16F * swell + 0.10F * Mth.sin(age * 5) * swell * (age < KUDAKU ? 1 : 0);
            m.crumble[0] = gone;
            leaves.clear(o);
            for (int i = 0; i < HON; i++) {
                Vec3 a = at[i][n - 1], b = at[i][n], w = b.subtract(a).normalize();
                float reach = CoreCurve.clamp(shot * 1.12F);
                Vec3 tip = spot(at[i], reach), q = spot(at[i], Math.max(0, reach - 0.02F)), dir = reach < 1 ? tip.subtract(q).normalize() : w;
                // 穂先
                if (gone < 1) d.push().at(tip.subtract(dir.scale(0.10))).standOn(dir).spike(hosaki.erode(gone), 0.115F, 0.85F, 5, 0, 0).pop();
                if (age < 4) {
                    FxPath p = new FxPath();
                    for (int j = 0; j <= 6; j++) p.add(spot(at[i], Math.max(0, reach - 0.55F + 0.55F * j / 6)), 0.34F * j / 6F);
                    d.ribbon(wind.alpha(0.6F * (1 - age / 4)), p);
                }
                // 芽吹き: 根もとから穂先へ走る
                for (int j = 0; j < 24; j++) {
                    float h = Te.hash(i * 41 + j * 3), s = 0.20F + 0.78F * (j + h) / 24, pop = CoreCurve.back((age - ME - s * 4.0F) / 2.6F) * (1 - gone);
                    if (pop <= 0) continue;
                    Vec3 p = spot(at[i], s), t = spot(at[i], Math.min(1, s + 0.03F)).subtract(p).normalize();
                    float an = j * 2.4F + i;
                    Vec3 r1 = t.cross(UP).normalize(), r2 = r1.cross(t), out = r1.scale(Mth.cos(an)).add(r2.scale(Mth.sin(an)));
                    leaves.put(p.add(out.scale(0.10)), out.add(t.scale(0.55)).add(0, 0.12, 0), t.scale(-1).add(out.scale(0.4)), (0.34F + 0.26F * h) * pop, (0.22F + 0.14F * h) * pop, 0.12F, h > 0.88F ? 5 : h > 0.5F ? 3 + (j & 1) : j % 3, 1);
                }
            }
            leaves.draw(d, leaf);
            // 芽吹く時、枝の芯を若い光が走る
            float run = (age - ME) / (KUDAKU - ME);
            if (run > 0 && run < 1.1F) d.light(from.add(look.scale(1 + 7 * run)), 5, 0xC8F48A, 1.2F);
        });
        c.after(KUDAKU + 8, m::kill);
        // 掌の気合い: 土ぼこりと木っ端
        c.emit("rock_pebble").ramp(Te.KI).matte().at(o.add(look.scale(0.6))).sphere(0.25F).dir(look, 38).speed(0.15F, 0.55F).gravity(0.03F).bounce(0.3F).life(12, 24).size(0.03F, 0.08F).burst(18);
        Te.leaves(c, "leaf_1", Te.AO).at(o.add(look.scale(0.8))).sphere(0.3F).dir(look, 40).speed(0.12F, 0.40F).life(16, 30).size(0.07F, 0.13F).burst(8);
        if (!fp) FxScreen.shake(0.30F, 6, from, 14);
        // 砕ける: 幹が裂けて木っ端に、葉は吹き散る
        c.after(KUDAKU, () -> {
            for (int i = 0; i < HON; i++) for (int j = 2; j <= n; j += 2) {
                Vec3 p = at[i][j];
                c.emit("rock_pebble").ramp(j % 4 == 0 ? SHIRAKI : Te.KI).matte().at(p).sphere(0.18F).outward().speed(0.05F, 0.22F).lift(0.05F).gravity(0.03F).bounce(0.3F).life(14, 30).size(0.03F, 0.09F).burst(4);
                Te.leaves(c, i % 2 == 0 ? "leaf_1" : "leaf_2", Te.AO).at(p).sphere(0.3F).outward().speed(0.06F, 0.20F).life(22, 44).size(0.08F, 0.16F).burst(2);
            }
            FxScreen.shake(0.34F, 7, from.add(look.scale(4)), 14);
        });
    }

    private static Vec3 spot(Vec3[] p, float u) {
        float s = Mth.clamp(u, 0, 1) * (p.length - 1);
        int i = Math.min((int) s, p.length - 2);
        return p[i].lerp(p[i + 1], s - i);
    }

    /** 貫かれた所: 体を抜けた木っ端と、刺さり口に巻きつく小枝。最後に若葉ごと弾ける */
    private static void sasaru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity foe)) return;
        Vec3 d = c.dir.normalize(), at = foe.position().add(0, foe.getBbHeight() * 0.58, 0);
        c.emit("rock_pebble").ramp(SHIRAKI).matte().at(at.add(d.scale(0.4))).sphere(0.1F).dir(d, 24).speed(0.25F, 0.60F).gravity(0.03F).bounce(0.3F).life(12, 22).size(0.025F, 0.07F).burst(12);
        FxStyle hit = FxStyle.spokes(9, 0.06F, 0.7F).ramp(SHIRAKI).glow(0.7F).bloom(0.5F).soft(0);
        c.draw(4, (q, t, age) -> q.push().at(at.subtract(d.scale(0.45))).face(d).quad(hit.alpha(1 - t), 0.9F + 0.5F * t, 0.9F + 0.5F * t).pop());
        c.after(KUDAKU - TSUKU, () -> {
            if (!foe.isAlive()) return;
            Vec3 b = foe.position().add(0, foe.getBbHeight() * 0.6, 0);
            FxStyle petal = FxStyle.tile("flow", "noise").uvA(1.2F, 1).calm(0.7F).ramp(Te.AO).glow(0.12F).bloom(0.1F).lit(0.5F).soft(0);
            c.draw(9, (q, t, age) -> q.push().at(b).face(d).rotX(90).petals(petal.erode(CoreCurve.smooth(t * 1.3F - 0.3F)), 9, 0.10F, 1.5F * CoreCurve.out(t * 1.4F), 0.62F, 16 + 10 * t, -30, 0.2F, 0.95F, 0).pop());
            c.emit(FxStyle.spark()).ramp(SHIRAKI).glow(1).bloom(0.5F).at(b).sphere(0.3F).outward().speed(0.18F, 0.42F).drag(0.88F).life(5, 10).size(0.02F, 0.045F).streak(1.6F).burst(12);
        });
    }
}
