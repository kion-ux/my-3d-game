package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.suiton.Suijin;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 水刃。
 * 題: 指先の水糸が開く扇。骨は水の筋、天は泡の爪。
 * 流れ: 糸が伸びる(1) → 5tickで端から端まで薙ぎ、通った面に水の膜が張る → 膜がたわみ、骨だけ残って(10) → 雫の簾になって落ちる(20)
 * 見せ場: 三人称=的を貫いて開ききった青い扇。一人称=手元から視界の下半分へ開く扇と、的を過ぎていく白い糸
 */
final class SuijinFx {
    private static final int RAYS = 44;
    /** 三筋の波頭の位置（扇の長さに対する割合） */
    private static final float[] RING = {0.36F, 0.66F, 0.97F};

    private SuijinFx() {}

    static void register() {
        FxRegistry.register("suiton/suijin/fan", SuijinFx::fan);
    }

    /** 1本ぶんの行き先 */
    private record Ray(Vec3 dir, float len, float pass, BlockHitResult hit) {}

    private static void fan(FxContext c) {
        Vec3 o = c.pos, f = c.dir, side = new Vec3(c.param(0, 1), c.param(1, 0), c.param(2, 0)), nn = f.cross(side).normalize(), n = nn.y < 0 ? nn.scale(-1) : nn;
        Ray[] rays = new Ray[RAYS + 1];
        for (int i = 0; i <= RAYS; i++) {
            float k = i / (float) RAYS;
            Vec3 dir = Suijin.ray(f, side, k);
            BlockHitResult h = c.level.clip(new ClipContext(o, o.add(dir.scale(Suijin.LENGTH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            boolean wall = h.getType() != HitResult.Type.MISS;
            rays[i] = new Ray(dir, wall ? (float) h.getLocation().distanceTo(o) : Suijin.LENGTH, Suijin.passes(k), wall ? h : null);
        }
        FxStyle film = Mizu.body(2.6F, 5F, -0.16F, 0.01F).alpha(0.50F).edge(0, 0.02F).soft(0.05F), ribs = Mizu.lines(1.2F, 9F, -0.10F, 0).heat(1.35F).soft(0.03F), hem = Mizu.claws(1, 0.004F);
        FxStyle core = FxStyle.strip().ramp(Mizu.SHIZUKU).heat(1.3F).glow(0.75F).bloom(0.55F).soft(0), sleeve = Mizu.lines(3, 1, -0.30F, 0).heat(1.2F).alpha(0.9F).edge(0, 0.18F);
        c.draw(Suijin.TICKS + 19, (d, t, age) -> {
            float head = Suijin.progress(age);
            // 膜: 通った所から張り、たわみながら侵食で千切れる
            for (int layer = 0; layer < 2; layer++) {
                boolean bone = layer == 1;
                d.at(o).cloth(bone ? ribs : film, 16, RAYS, (u, v, p) -> {
                    float k = Math.min(v, head);
                    int i = Math.min(RAYS - 1, (int) (k * RAYS));
                    float w = k * RAYS - i, len = Mth.lerp(w, rays[i].len, rays[i + 1].len), q = Math.max(0, age - Mth.lerp(w, rays[i].pass, rays[i + 1].pass)), s = 0.05F + 0.95F * u;
                    Vec3 dir = rays[i].dir.lerp(rays[i + 1].dir, w);
                    float r = len * s, sag = 0.010F * q * q * (0.35F + 0.65F * s), wave = 0.07F * s * Mth.sin(u * 11 - age * 1.1F + v * 9) * Math.min(1, q * 0.3F) + 0.16F * bump(s) * CoreCurve.out(q / 3F);
                    p.set((float) (dir.x * r + n.x * wave), (float) (dir.y * r + n.y * wave) - sag, (float) (dir.z * r + n.z * wave));
                    float fold = 0.5F + 0.5F * Mth.cos(v * 13 * Mth.TWO_PI);
                    if (bone) {
                        // 骨: 折り目の筋だけが残り、最後に手元から切れる
                        p.erode = v > head ? 1 : Mth.clamp(0.36F + 0.40F * (1 - fold) + Math.max(0, q - 6) / 12F, 0, 1);
                        p.heat = 1.25F - 0.35F * Math.min(1, q / 5F);
                    } else {
                        p.erode = v > head ? 1 : Mth.clamp((q - 4.5F) / 10F * (1.25F - 0.45F * fold), 0, 1);
                        p.heat = (0.62F + 0.55F * fold) * (1.65F - 0.65F * Math.min(1, q / 3F));
                        p.alpha = 0.75F + 0.25F * fold;
                    }
                });
            }
            // 青海波: 泡の爪を立てた波頭が三筋、扇の上を外へ走る。いちばん外が天
            for (int ring = 0; ring < 3; ring++) {
                int g = ring;
                float at = RING[g], tall = 0.62F + 0.44F * g;
                d.at(o).cloth(hem.uvA(6 + 6 * g, 0.985F), RAYS, 6, (u, v, p) -> {
                    float k = Math.min(u, head);
                    int i = Math.min(RAYS - 1, (int) (k * RAYS));
                    float w = k * RAYS - i, q = Math.max(0, age - Mth.lerp(w, rays[i].pass, rays[i + 1].pass) - 0.4F * g), len = Mth.lerp(w, rays[i].len, rays[i + 1].len);
                    float h = tall * CoreCurve.back((q + 0.4F) / 4F) * (1 - CoreCurve.in((q - 5) / 11F)) * (0.86F + 0.14F * Mth.sin(u * 37 + g * 2)), r = Suijin.LENGTH * at * (1 + 0.012F * q) + h * (0.10F * v + 0.85F * v * v), y = h * (1.12F * v - 0.42F * v * v) - 0.010F * q * q * (0.35F + 0.65F * at);
                    Vec3 dir = rays[i].dir.lerp(rays[i + 1].dir, w);
                    p.set((float) (dir.x * r + n.x * y), (float) (dir.y * r + n.y * y), (float) (dir.z * r + n.z * y));
                    p.erode = u > head || r > len + 0.4F ? 1 : Mth.clamp((q - 5.5F) / 10F, 0, 1);
                });
            }
            // 糸: 白く張った高圧の芯と、まとわりつく水の袖。直前の位置にも残像を引く
            if (age < Suijin.TICKS + 1.5F) {
                for (int g = 2; g >= 0; g--) {
                    float k = Suijin.progress(age - g * 0.45F);
                    int i = Math.min(RAYS, Math.round(k * RAYS));
                    float len = rays[i].len * CoreCurve.out((age + 0.6F) / 1.6F);
                    Vec3 dir = Suijin.ray(f, side, k), tip = o.add(dir.scale(len));
                    float thin = g == 0 ? 1 : 0.55F, end = 1 - CoreCurve.smooth((age - Suijin.TICKS) / 1.5F);
                    if (g == 0) d.ribbon(sleeve.erode(0.15F + 0.85F * (1 - end)), new FxPath().add(o, 0.05F).add(o.add(dir.scale(len * 0.5)), 0.13F).add(tip, 0.17F));
                    d.beam(core.alpha((g == 0 ? 1 : 0.35F) * end), o, tip, 0.075F * thin);
                }
            }
        });
        for (int t = 0; t <= Suijin.TICKS; t++) {
            float k0 = Suijin.progress(t), k1 = Suijin.progress(t + 1);
            int a = Math.round(k0 * RAYS), b = Math.round(k1 * RAYS);
            c.after(t, () -> {
                Ray r = rays[Math.min(RAYS, (a + b) / 2)];
                Vec3 sweep = side.scale(-1), tip = o.add(r.dir.scale(r.len));
                Mizu.drops(c, 0.05F).at(o.add(r.dir.scale(0.8))).line(tip, 0.10F).dir(sweep.add(r.dir.scale(0.8)), 24).speed(0.08F, 0.34F).life(12, 22).burst(20);
                Mizu.beads(c, 0.07F).at(o.add(r.dir.scale(2))).line(tip, 0.10F).dir(sweep.add(0, 0.3, 0), 30).speed(0.05F, 0.2F).burst(4);
                for (int i = a; i < b; i++) if (rays[i].hit != null) cut(c, rays, i);
            });
        }
        // 膜がほどけて雫の簾になる
        for (int i = 2; i < RAYS; i += 5) {
            Ray r = rays[i];
            c.after(Math.round(r.pass + 7), () -> Mizu.drops(c, 0.045F).at(o.add(r.dir.scale(r.len * 0.25)).add(0, -0.35, 0)).line(o.add(r.dir.scale(r.len)).add(0, -0.45, 0), 0.25F).dir(new Vec3(0, -1, 0), 14).speed(0, 0.05F).life(12, 20).burst(9));
        }
        FxScreen.shake(0.10F, 5, c.pos, 10);
    }

    /** 波頭の下で膜が盛り上がる量 */
    private static float bump(float s) {
        float b = 0;
        for (float r : RING) b += Math.max(0, 1 - Math.abs(s - r) * 9);
        return b;
    }

    /** 壁や地面に残る濡れた切り筋と、食い込んだ所のしぶき */
    private static void cut(FxContext c, Ray[] rays, int i) {
        Ray r = rays[i], a = rays[Math.max(0, i - 1)], b = rays[Math.min(RAYS, i + 1)];
        Vec3 n = Vec3.atLowerCornerOf(r.hit.getDirection().getNormal()), at = r.hit.getLocation();
        // 隣の糸が同じ面に当たっていれば、その間を結ぶ
        Vec3 p = a.hit != null && a.hit.getDirection() == r.hit.getDirection() ? a.hit.getLocation() : at, q = b.hit != null && b.hit.getDirection() == r.hit.getDirection() ? b.hit.getLocation() : at;
        double len = p.distanceTo(q);
        if (len > 0.05 && len < 6) c.decal(FxStyle.sprite("mizu_kire").ramp(Mizu.AI).glow(0).bloom(0).lit(0.9F).alpha(0.9F), p.add(q).scale(0.5), n, (float) len * 0.42F + 0.10F, along(n, q.subtract(p)), 150);
        Mizu.drops(c, 0.045F).at(at.add(n.scale(0.05))).dir(n.add(0, 0.35, 0), 46).speed(0.10F, 0.34F).life(9, 18).burst(4);
        if (i % 3 == 0) Mizu.haze(c, 0.34F).at(at.add(n.scale(0.15))).dir(n, 40).speed(0.02F, 0.08F).burst(1);
    }

    /** 投影の絵の横向きが、面の上で dir に沿うような回し角。壁では絵の下が地面を向く */
    static float along(Vec3 normal, Vec3 dir) {
        Quaternionf q = new Quaternionf().rotationTo(0, 1, 0, (float) normal.x, (float) normal.y, (float) normal.z);
        Vector3f x = q.transform(new Vector3f(1, 0, 0)), z = q.transform(new Vector3f(0, 0, 1));
        Vec3 t = dir.subtract(normal.scale(dir.dot(normal)));
        float yaw = (float) Math.toDegrees(Math.atan2(-t.dot(new Vec3(z)), t.dot(new Vec3(x))));
        double down = -(z.y * Mth.cos(yaw * Mth.DEG_TO_RAD) + x.y * Mth.sin(yaw * Mth.DEG_TO_RAD));
        return down < -0.05 ? yaw + 180 : yaw;
    }
}
