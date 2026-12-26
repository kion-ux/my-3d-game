package dev.kiso.ninkai.client.jutsu.hyoton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.hyoton.Hyouzoushin;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 氷像身。題: 抜け殻。着物の柄まで彫られた透明な自分が、印を結んだまま立っている。砕ける時は、罅が顔から走って花のように開く。 */
final class HyouzoushinFx {
    private static final Map<Integer, float[]> NOW = new HashMap<>();

    private HyouzoushinFx() {}

    static void register() {
        FxRegistry.register("hyoton/hyouzoushin/call", HyouzoushinFx::call);
        FxRegistry.register("hyoton/hyouzoushin/kudake", c -> {
            float[] z = c.entity() == null ? null : NOW.get(c.entity().getId());
            if (z != null) z[0] = 1;
        });
    }

    /** 今の姿勢を、そのまま氷の型にする。面は少し外へ膨らませ、縁に白い稜を立てる */
    static Kata mold(FxCapture cap, float swell, Vector3f high) {
        Kata k = new Kata();
        float[] f = cap.faces();
        for (int i = 0; i + 32 <= f.length; i += 32) {
            float nx = f[i + 5], ny = f[i + 6], nz = f[i + 7];
            k.shade = 0.82F + 0.18F * Math.abs(ny) + 0.10F * Math.abs(nx);
            for (int j = 0; j < 4; j++) {
                int o = i + j * 8;
                k.put(f[o] + nx * swell, f[o + 1] + ny * swell, f[o + 2] + nz * swell, f[o + 3], f[o + 4], 1);
                if (f[o + 1] > high.y) high.set(f[o], f[o + 1], f[o + 2]);
            }
        }
        k.shade = 1;
        return k;
    }

    private static void call(FxContext c) {
        Entity e = c.entity();
        if (e == null) return;
        int life = (int) c.param(0, 130), seed = c.raw.seed() & 1023;
        Vec3 at = c.pos, f = c.dir;
        FxCapture cap = FxCapture.entity(e, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (cap.isEmpty()) return;
        Vector3f high = new Vector3f(0, 0, 0);
        Kata zou = mold(cap, 0.035F, high);
        float tall = Math.max(1.2F, high.y);
        FxStyle skin = FxStyle.ghost(cap.texture).flow("koori", 0.42F).uvB(1.5F, 1.5F).ramp(Koori.ATSUI).heat(1.55F).glow(0.05F).bloom(0.25F).lit(0).soft(0).edgeSoft(0.12F).alpha(0.62F).refract().solid(true);
        FxStyle shell = Koori.usu().alpha(0.20F).fresnel(0.8F, 0.5F).bias(0.02F), ice = Koori.hada().alpha(0.60F), crack = FxStyle.strip().ramp(Koori.SHIMO).heat(1.4F).glow(0.7F).bloom(1).soft(0).bias(0.10F);
        // 足元から生えた霜柱と、肩・頭に積もった雪
        Kata base = new Kata().sheet(1.1F);
        for (int i = 0; i < 13; i++) {
            float a = i * 0.483F + Koori.hash(seed + i), r = 0.30F + 0.22F * Koori.hash(seed + i * 3), l = 0.22F + 0.50F * (float) Math.pow(Koori.hash(seed + i * 7), 1.6), x = Mth.sin(a), z = Mth.cos(a);
            base.paint(1, 1.15F, 1).toge(new Vector3f(x * r, -0.08F, z * r), new Vector3f(x * (r + l * 0.5F), l, z * (r + l * 0.5F)), 0.05F + 0.09F * l, 5, 2, 0.03F, 0.4F, 0.008F, seed + i * 11);
        }
        float[] state = {0, -1};
        NOW.put(e.getId(), state);
        Kudake[] ware = new Kudake[2];
        FxPath path = new FxPath();
        Vec3 side = new Vec3(-f.z, 0, f.x);
        Koori.hana(c, at, 2.6F, 0, 6, life);
        slide(c, e, at, f);
        c.draw(life + 70, (d, t, age) -> {
            Vec3 sun = new Vec3(0.35 + 0.25 * Mth.sin(age * 0.045F), 0.8, 0.4 * Mth.cos(age * 0.045F)).normalize();
            if (state[0] > 0 && state[1] < 0) {
                state[1] = age;
                NOW.remove(e.getId(), state);
                c.after(3, () -> burst(c, at, tall));
            }
            float gone = state[1] < 0 ? -1 : age - state[1];
            if (gone < 3) {
                float in = CoreCurve.clamp(age / 5);
                // 足元から頭へ、写し取られるように凍る
                for (int o = 0; o < zou.n; o += 9) zou.v[o + 8] = 1 - CoreCurve.clamp((in * 1.35F - zou.v[o + 1] / tall) / 0.30F);
                float hot = 1.55F + 0.9F * (float) Math.exp(-Math.max(0, age - 5) * 0.3) + (gone >= 0 ? 0.7F : 0);
                Koori.facets(d.at(at), skin.heat(hot), zou, sun, 0.9F);
                Koori.facets(d.at(at), shell, zou, sun, 2.2F);
                d.at(at).face(f).scale(1, CoreCurve.back(age / 6), 1);
                Koori.facets(d, ice, base, sun, 1.4F);
                if (gone >= 0) {
                    // 罅: 額から胸、腰へ
                    float run = CoreCurve.clamp((gone + 1) / 3);
                    for (int b = 0; b < 3; b++) {
                        path.clear();
                        int n = 9;
                        for (int i = 0; i <= n * run; i++) {
                            float q = i / (float) n;
                            Vec3 p = at.add(0, tall * (0.94 - q * (0.85 - 0.2 * b)), 0).add(side.scale((b - 1) * 0.30 * q + 0.10 * (Koori.hash(seed + i * 5 + b) - 0.5))).add(f.scale(0.34 + 0.05 * Koori.hash(seed + i + b * 3)));
                            path.add(p.x, p.y, p.z, 0.022F * (1.2F - q), 1);
                        }
                        if (path.size() > 1) d.ribbon(crack, path);
                    }
                }
                return;
            }
            if (ware[0] == null) {
                for (int o = 0; o < zou.n; o += 9) zou.v[o + 8] = 0;
                Kudake.Push p = (x, y, z, i, o) -> {
                    float h = Koori.hash(seed + i * 3), q = Koori.hash(seed + i * 7), r = Mth.sqrt(x * x + z * z) + 0.15F;
                    o[0] = x / r * (0.05F + 0.24F * h);
                    o[1] = 0.02F + 0.17F * q + 0.03F * y;
                    o[2] = z / r * (0.05F + 0.24F * h);
                };
                ware[0] = new Kudake(zou, 0.20F, 700, seed, p);
                ware[1] = new Kudake(base, 0.25F, 200, seed + 1, p);
                ware[0].floor = ware[1].floor = 0;
            }
            float er = CoreCurve.clamp((gone - 26) / 20);
            ware[0].draw(d.at(at), skin.heat(1.8F).erode(er), gone - 3, 1.2F, (float) sun.x, (float) sun.y, (float) sun.z, 2.6F);
            ware[1].draw(d.at(at).face(f), ice.erode(er), gone - 3, 1, (float) sun.x, (float) sun.y, (float) sun.z, 2);
        });
        // 像から立つ冷気
        c.emit("mist_loop").ramp(Koori.KEMURI).matte().glow(0).soft(0.6F).at(at.add(0, 0.25, 0)).ring(0.5F, 0.4F).outward().speed(0.008F, 0.022F).life(24, 40).size(0.5F, 1.0F).alpha(0.38F, Curve.of(0, 0, 0.25F, 1, 1, 0)).rotation(0, 360).randomStart().after(5).rate(0.45F, 60);
    }

    /** 退く術者の足元: 二筋の霜の轍と、後ろへ巻く雪煙 */
    private static void slide(FxContext c, Entity e, Vec3 at, Vec3 f) {
        FxStyle groove = FxStyle.sprite("shimo_hashiri").ramp(Koori.SHIMO).heat(1.05F).glow(0.12F).lit(0.3F);
        float yaw = (float) Math.toDegrees(Math.atan2(f.x, f.z));
        c.every(Hyouzoushin.SLIDE + 1, i -> {
            Vec3 p = HakuginSekaiFx.ground(c, e.position(), 0.6, 3);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 q = p.add(new Vec3(-f.z, 0, f.x).scale(s * 0.17));
                c.draw(70, (d, t, age) -> d.decal(groove.erode(Math.max(1 - Koori.smoothOut(age / 4), CoreCurve.clamp((age - 48) / 22))), q, 0.62F, yaw, 0.9F));
            }
            c.emit("smoke_poof").ramp(Koori.KEMURI).matte().glow(0).soft(0.8F).at(p.add(0, 0.12, 0).add(f.scale(0.2))).sphere(0.2F).dir(f.add(0, 0.35, 0), 30).speed(0.05F, 0.16F).drag(0.88F).life(10, 20).size(0.22F, 0.55F).sizeCurve(Curve.of(0, 0.4F, 0.4F, 1, 1, 1.4F)).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.5F, 0.3F, 1, 1)).rotation(0, 360).burst(2);
            c.emit(FxStyle.spark()).ramp(Koori.SHIMO).glow(1).bloom(0.8F).lit(0).at(p.add(0, 0.08, 0)).dir(f.add(0, 0.3, 0), 24).speed(0.10F, 0.30F).gravity(0.02F).drag(0.93F).life(6, 13).size(0.02F, 0.04F).streak(2.5F).burst(3);
        });
    }

    /** 砕けた像から、氷の花弁が輪になって地を割る */
    private static void burst(FxContext c, Vec3 at, float tall) {
        int seed = c.raw.seed() & 1023;
        FxStyle ice = Koori.hada().alpha(0.62F), ring = FxStyle.ring(0.90F, 0.06F).ramp(Koori.SHIMO).glow(0.5F).bloom(0.6F).soft(0.2F);
        Vec3 g = HakuginSekaiFx.ground(c, at, 0.5, 3), sun = new Vec3(0.4, 0.8, 0.4).normalize();
        Kata k = new Kata().sheet(0.8F);
        for (int j = 0; j < 3; j++) for (int i = 0; i < 9 + j * 5; i++) {
            float a = (i + 0.5F * j) * Mth.TWO_PI / (9 + j * 5) + 0.2F * Koori.hash(seed + i + j * 31), r = 1.0F + 1.25F * j, l = (1.35F - 0.28F * j) * (0.6F + 0.6F * Koori.hash(seed + i * 7 + j)), x = Mth.sin(a), z = Mth.cos(a);
            k.erode = j;
            k.paint(1, 1.1F, 1).toge(new Vector3f(x * r, -0.15F, z * r), new Vector3f(x * (r + l * 0.75F), l, z * (r + l * 0.75F)), 0.07F + 0.10F * l, 5, 2, 0.03F, 0.4F, 0.012F, seed + i * 13 + j * 71);
        }
        float[] order = new float[k.n / 9], high = new float[k.n / 9];
        for (int i = 0; i < order.length; i++) {
            order[i] = k.v[i * 9 + 8];
            high[i] = k.v[i * 9 + 1];
            k.v[i * 9 + 8] = 0;
        }
        c.draw(56, (d, t, age) -> {
            for (int i = 0; i < order.length; i++) {
                k.v[i * 9 + 1] = high[i] * CoreCurve.back((age - order[i] * 1.8F) / 4.5F);
                k.v[i * 9 + 8] = CoreCurve.clamp((age - 32 - order[i] * 3) / 14);
            }
            Koori.facets(d.at(g), ice.heat(1.25F + 0.6F * (float) Math.exp(-age * 0.25)), k, sun, 1.6F);
            if (age < 8) {
                float q = CoreCurve.out(age / 8);
                d.at(g.add(0, 0.9, 0)).rotX(90).quad(ring.alpha(1 - q), 0.5F + 4.6F * q, 0.5F + 4.6F * q);
            }
        });
        Koori.kona(c, at.add(0, tall * 0.55, 0), new Vec3(0, 1, 0), 2.0F, 36);
        Koori.yukikemuri(c, g, 1.6F, 13, 0.42F);
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7, r = 1.4 + 2.4 * Koori.hash(seed + i * 3);
            Koori.hana(c, HakuginSekaiFx.ground(c, g.add(Math.cos(a) * r, 0, Math.sin(a) * r), 1, 3), 1.2F + Koori.hash(seed + i), (int) (r * 0.7), 5, 80);
        }
        c.light(FxAnchor.at(at.add(0, 1, 0)), 12, 0xCFF0FF, 2.2F, 9);
        FxScreen.shake(0.5F, 9, at, 24);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (cam.distanceTo(at) < 7) FxScreen.frost(0.6F, 14, 30);
    }
}
