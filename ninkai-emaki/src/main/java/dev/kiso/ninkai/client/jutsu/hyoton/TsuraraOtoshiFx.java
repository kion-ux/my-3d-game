package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.hyoton.TsuraraOtoshi;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 氷柱落とし。題: 空にできた軒。渦を巻く雪雲の底から氷柱が育ち、重さに耐えきれなくなった順に落ちる。最後の一本だけが、ひと呼吸遅れる。 */
final class TsuraraOtoshiFx {
    private static final Vec3 SUN = new Vec3(0.35, 0.85, 0.3).normalize();
    private static final int HON = TsuraraOtoshi.HON, OCHIRU = TsuraraOtoshi.OCHIRU, KUDAKERU = TsuraraOtoshi.KUDAKERU;

    private TsuraraOtoshiFx() {}

    static void register() {
        FxRegistry.register("hyoton/tsurara_otoshi/call", TsuraraOtoshiFx::call);
    }

    /** 根元（0）から先（-len）へ垂れる一本。ねじれた多面体で、脇に小さな氷柱を連れる */
    private static Kata tsurara(float len, int seed) {
        Kata k = new Kata().sheet(0.85F);
        float r = 0.09F + 0.105F * len, lean = 0.05F * len * (Koori.hash(seed) - 0.5F);
        k.paint(1, 1.12F, 1).toge(new Vector3f(0, 0, 0), new Vector3f(lean, -len, lean * 0.5F), r, 7, 5, 0, 0.55F, 0.010F + 0.004F * len, seed);
        for (int i = 0; i < 4; i++) {
            float a = i * 1.7F + seed, l = len * (0.22F + 0.26F * Koori.hash(seed + i * 5)), x = Mth.sin(a) * r * 0.85F, z = Mth.cos(a) * r * 0.85F;
            k.toge(new Vector3f(x, 0.02F, z), new Vector3f(x * 1.35F, -l, z * 1.35F), r * 0.42F, 5, 2, 0, 0.5F, 0.008F, seed + i * 17);
        }
        // 折れ口: 上は不揃いに欠けている
        k.paint(1, 1.9F, 1).toge(new Vector3f(0, -0.02F, 0), new Vector3f(lean, r * 0.7F, 0), r * 0.98F, 7, 1, 0.45F, 0.8F, 0.012F, seed + 91);
        return k;
    }

    private static void call(FxContext c) {
        Vec3 mid = c.pos, top = c.target;
        int seed = (int) c.param(0, 0);
        double high = top.y - mid.y;
        float wide = (float) TsuraraOtoshi.HIROSA;
        // 雪雲: 外から巻き込みながら厚くなり、落とし終えると千切れる
        c.every(38, i -> {
            for (int j = 0; j < 4; j++) {
                double a = i * 0.46 + j * Mth.HALF_PI, r = (0.35 + 0.8 * Koori.hash(seed + i * 5 + j)) * wide;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a)), turn = new Vec3(-out.z, 0, out.x).subtract(out.scale(0.35));
                boolean low = j % 2 == 0;
                c.emit("smoke_billow").ramp(Koori.KEMURI).matte().glow(0).soft(1.6F).at(top.add(out.scale(r)).add(0, low ? 0 : 0.7 + 0.5 * Koori.hash(seed + i), 0)).dir(turn, 8).speed(0.10F, 0.19F).drag(0.965F).life(20, 34).size(low ? 0.9F : 1.3F, low ? 1.6F : 2.2F).sizeCurve(Curve.of(0, 0.3F, 0.35F, 1, 1, 1.25F)).heat(low ? 0.62F : 1.05F).alpha(0.92F, Curve.of(0, 0, 0.18F, 1, 0.7F, 0.9F, 1, 0)).erode(Curve.of(0, 0.1F, 0.6F, 0.12F, 1, 1)).rotation(0, 360).burst(1);
            }
            if (i % 2 == 0) c.emit(FxStyle.flare()).ramp(Koori.SHIMO).glow(0.8F).bloom(0.7F).lit(0).at(top.subtract(0, 0.5, 0)).box(wide, 0.2F, wide).dir(new Vec3(0.2, -1, 0.1), 20).speed(0.05F, 0.12F).life((int) (high * 7), (int) (high * 10)).size(0.03F, 0.08F).alpha(Curve.HOLD_FADE).burst(3);
        });
        FxStyle ice = Koori.hada().heat(1.35F).alpha(0.76F), trail = FxStyle.strip().ramp(Koori.SHIMO).heat(0.9F).glow(0.35F).bloom(0.4F).soft(0.1F);
        FxStyle kage = FxStyle.flare().ramp(Koori.ATSUI).heat(0.12F).glow(0).bloom(0).lit(0), wa = FxStyle.ring(0.88F, 0.07F).ramp(Koori.SHIMO).glow(0.35F).bloom(0.3F).soft(0.1F);
        for (int i = 0; i < HON; i++) {
            boolean big = i == HON - 1;
            int s = seed + i * 53, at = TsuraraOtoshi.at(i);
            float len = TsuraraOtoshi.size(i, seed), rest = 0.16F * len;
            Vec3 spot = mid.add(TsuraraOtoshi.spot(i, seed)), g = HakuginSekaiFx.ground(c, spot.add(0, 1.5, 0), 0, 6);
            Kata k = tsurara(len, s);
            Kudake[] ware = {null};
            // 根元の高さ: 雲の底 → 地に刺さった時
            double from = top.y - 0.25, to = g.y + len - rest;
            float tilt = (Koori.hash(s) - 0.5F) * (big ? 6 : 20), turn = Koori.hash(s + 3) * 360;
            int birth = Math.max(0, at - (big ? 20 : 9)), brk = KUDAKERU + (int) (4 * Koori.hash(s + 9)), hit = at + OCHIRU;
            // 影の印: 落ちる前から地に濃くなる
            c.draw(birth, hit - birth, (d, t, age) -> {
                float q = CoreCurve.clamp(t);
                d.decal(kage.alpha(0.62F * q), g, (big ? 2.6F : 1.1F) * (0.6F + 0.4F * q), 0, 1.6F);
                d.decal(wa.alpha(0.85F * q), g, (big ? 2.7F : 1.25F) * (1.7F - 0.8F * q), age * 4, 1.6F);
            });
            c.draw(birth, brk - birth + 46, (d, t, raw) -> {
                float now = raw + birth;
                if (now < hit) {
                    float grow = CoreCurve.back((now - birth) / (at - birth) * 1.05F), fall = CoreCurve.clamp((now - at) / OCHIRU);
                    double y = Mth.lerp(fall * fall, from, to);
                    float shiver = now < at && now > at - 4 ? 0.03F * Mth.sin(now * 9) : 0;
                    Vec3 p = new Vec3(g.x + shiver, y, g.z);
                    d.at(p).rotY(turn + fall * 40).scale(Math.min(1, 0.35F + 0.65F * grow), grow, Math.min(1, 0.35F + 0.65F * grow));
                    Koori.facets(d, ice.heat(1.35F + 0.35F * fall), k, SUN, 1.9F);
                    if (fall > 0.05F) d.beam(trail.alpha(0.55F * fall), p.add(0, Math.min(from - y, 5), 0), p, (big ? 0.5F : 0.20F) * len * 0.4F);
                    return;
                }
                d.at(g.x, to, g.z).rotY(turn);
                float age = now - hit;
                if (now < brk) {
                    // 刺さった先を支点に、震えて止まる
                    float w = tilt + 5 * (float) Math.exp(-age * 0.35) * Mth.sin(age * 2.6F);
                    d.move(0, -len + rest, 0).rotZ(w).move(0, len - rest, 0);
                    Koori.facets(d, ice.heat(1.35F + 0.9F * (float) Math.exp(-age * 0.4) + (now > brk - 3 ? 0.6F : 0)), k, SUN, 1.8F);
                    return;
                }
                if (ware[0] == null) {
                    ware[0] = new Kudake(k, big ? 0.34F : 0.22F, big ? 420 : 110, s, (x, y, z, j, o) -> {
                        float h = Koori.hash(s + j * 3), l = Mth.sqrt(x * x + z * z) + 0.1F;
                        o[0] = x / l * (0.04F + 0.13F * h);
                        o[1] = 0.05F + 0.13F * Koori.hash(s + j * 7);
                        o[2] = z / l * (0.04F + 0.13F * h);
                    });
                    ware[0].floor = -len + rest;
                }
                ware[0].draw(d, ice.erode(CoreCurve.clamp((now - brk - 24) / 20)), now - brk, 1.1F, (float) SUN.x, (float) SUN.y, (float) SUN.z, 2.4F);
            });
            c.after(hit, () -> {
                Koori.kona(c, g.add(0, 0.2, 0), new Vec3(0, 1, 0), big ? 2.1F : 0.9F, big ? 26 : 6);
                Koori.hana(c, g, big ? 4.6F : 1.7F, 0, 5, 90);
                if (!big) {
                    FxScreen.shake(0.10F, 3, g, 18);
                    return;
                }
                Koori.yukikemuri(c, g, 1.7F, 15, 0.44F);
                c.light(FxAnchor.at(g.add(0, 1.5, 0)), 10, 0xCFF0FF, 1.8F, 8);
                FxScreen.shake(0.55F, 9, g, 30);
            });
            c.after(brk, () -> Koori.kona(c, g.add(0, len * 0.4, 0), new Vec3(0, 1, 0), big ? 1.8F : 0.7F, big ? 20 : 3));
        }
    }
}
