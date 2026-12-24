package dev.kiso.ninkai.client.jutsu.katon;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuBeam;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 火遁・灼熱の息吹の見た目。
 * 題: 絵巻の「業火」。不動明王の迦楼羅炎のように、縁で鉤に巻く火の舌が連なって走る。
 * 流れ: 口元の青白い種火 → 根元から橙の奔流が走り出て、向きを変えると鞭のように遅れてしなる → 地で左右に割れ、壁では円く開く → 先は赤黒く巻いて黒煙に変わる → 吐き切りで炎の輪が一つ飛ぶ。
 * 見せ場: 薙いだ瞬間、大きくしなった炎の帯の外側に鉤の火の舌がずらりと立つ1枚。
 */
final class ShakunetsuIbukiFx {
    /** 縁は葡萄色で締め、朱 → 橙 → 山吹 */
    private static final FxRamp FLAME = FxRamp.stops(0F, 0x16050A, 0.16F, 0x570C14, 0.34F, 0xB81C12, 0.54F, 0xF04E16, 0.72F, 0xFF962A, 0.88F, 0xFFD46A, 1F, 0xFFFADC);
    private static final FxRamp ROOT = FxRamp.stops(0F, 0x7A1C10, 0.20F, 0xD8501C, 0.36F, 0xB98AA8, 0.55F, 0x7C9CFF, 0.80F, 0xE4EEFF, 1F, 0xFFFFFF);
    private static final FxRamp SOOT_FIRE = FxRamp.stops(0F, 0x0C0708, 0.32F, 0x271A1A, 0.56F, 0x51403C, 0.74F, 0x9C3A1C, 0.88F, 0xF06A22, 1F, 0xFFC060);
    /** 炎の一粒が先端で消えるまでの時間と、そこまでの距離 */
    private static final float LIVE = 8.5F, REACH = 9.6F;
    private static final int KEEP = 16;

    private ShakunetsuIbukiFx() {}

    static void register() {
        FxRegistry.registerEntity("katon/shakunetsu_ibuki/jet", (JutsuBeam e) -> new Jet(e));
        FxRegistry.register("katon/shakunetsu_ibuki/gust", ShakunetsuIbukiFx::gust);
    }

    /** 口を出た炎の一粒ずつが、出た時の向きのまま飛ぶ。だから振り向くと帯がしなる */
    private static final class Jet extends BodyFx<JutsuBeam> {
        private final Vec3[] from = new Vec3[KEEP], dir = new Vec3[KEEP];
        private final float[] len = new float[KEEP];
        private int filled, endAge = -1;
        private final boolean fp;
        private FxGround ground;
        private Vec3 wall, wallNormal;
        private float walled;
        private final FxStyle outer = Homura.fire(FLAME, 3, 1.6F, 0.10F).calm(0.55F).edge(0, 0.10F).heat(0.92F);
        private final FxStyle mid = Homura.fire(FLAME, 3, 1.3F, 0.13F).edge(0, 0.12F).heat(1.2F);
        private final FxStyle core = Homura.fire(FLAME, 2, 1.0F, 0.16F).edge(0, 0.2F).heat(1.75F).bloom(0.7F);
        private final FxStyle root = Homura.fire(ROOT, 2, 0.7F, 0.16F).edge(0, 0.12F).heat(1.2F).bloom(0.7F).bias(0.35F);
        private final FxStyle tongue = Homura.fire(FLAME, 1.3F, 0.5F, 0.06F).calm(0.62F).edge(0.05F, 0);
        private final FxStyle pilot = FxStyle.glow().ramp(ROOT).heat(1.1F).bloom(0.8F).soft(0);
        private final FxStyle burnt = FxStyle.glow().ramp(Homura.SOOT).glow(0).bloom(0).lit(0.7F).alpha(0.40F);

        private final FxStyle cinder = FxStyle.glow().ramp(FLAME).heat(0.75F).glow(0.25F).bloom(0.3F);

        Jet(JutsuBeam e) {
            super(e);
            fp = e.owner() != null && FxAnchor.firstPerson(e.owner());
            LoopSound.follow(e, "katon.shakunetsu_ibuki.loop", 1.5F, () -> endAge < 0).fade(3, 5);
        }

        @Override
        protected void update() {
            if (endAge < 0 && (e.ending() || e.owner() == null)) endAge = age;
            for (int i = KEEP - 1; i > 0; i--) {
                from[i] = from[i - 1];
                dir[i] = dir[i - 1];
                len[i] = len[i - 1];
            }
            if (e.owner() != null || from[1] == null) {
                Vec3 a = e.start(1), b = e.end(1).subtract(a);
                from[0] = a;
                len[0] = (float) b.length();
                dir[0] = len[0] < 0.05F ? (from[1] == null ? new Vec3(0, 0, 1) : dir[1]) : b.normalize();
            } else {
                from[0] = from[1];
                dir[0] = dir[1];
                len[0] = len[1];
            }
            filled = Math.min(KEEP, filled + 1);
            if (ground == null || age % 4 == 0) ground = FxGround.around(e.level(), from[0].add(dir[0].scale(4.5)), 8);
            findWall();
            if (endAge >= 0) return;
            // 帯から零れる火の粉と、先で冷えて巻き上がる黒煙
            float tip = Math.min(LIVE, age);
            Vec3 end = point(tip * 0.92F, 1), vel = dir[Math.min(filled - 1, 5)];
            if (age > 4) {
                c.emit("smoke_billow").ramp(SOOT_FIRE).glow(0.06F).bloom(0.12F).lit(0.75F).soft(0.7F).at(end.add(0, 0.25, 0)).sphere(0.45F).dir(vel.scale(0.6).add(0, 0.7, 0).normalize(), 24).speed(0.10F, 0.20F).drag(0.93F).gravity(-0.004F).life(18, 32)
                    .size(0.55F, 1.25F).alpha(Curve.of(0, 0.8F, 1, 0.8F)).sizeCurve(Curve.of(0, 0.4F, 0.35F, 0.95F, 1, 1.6F)).heat(Curve.of(0, 1.45F, 0.25F, 1.05F, 0.5F, 0.7F, 1, 0.6F)).erode(Curve.of(0, 0.10F, 0.3F, 0.34F, 1, 1)).spin(-3, 3).burst(1);
            }
            Vec3 q = point(c.rand(1, tip), 1);
            c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.8F).at(q).sphere(0.35F).dir(vel, 38).speed(0.25F, 0.6F).lift(0.02F).drag(0.94F).turbulence(0.02F, 0.8F).life(10, 22).size(0.025F, 0.05F).sizeCurve(Curve.SHRINK).streak(1.1F).burst(3);
            // 地をなめた所は焦げ、左右へ火が走る
            float d = c.rand(2.5F, LIVE);
            if (d < tip) {
                Vec3 p = point(d, 1);
                double gy = ground.height(p.x, p.z);
                float r = width(reach(d));
                if (p.y - gy < r * 1.1F) {
                    Vec3 g = new Vec3(p.x, gy + 0.05, p.z), side = new Vec3(-vel.z, 0, vel.x).normalize();
                    if (age % 3 == 0) {
                        Vec3 s = g.add(side.scale(c.rand(-1, 1) * r)).add(vel.scale(c.rand(-0.8F, 0.8F)));
                        c.decal(burnt, s, r * c.rand(0.45F, 1.0F), c.rand(0, 360), 240);
                        c.decal(cinder, s, r * c.rand(0.25F, 0.5F), c.rand(0, 360), 45);
                    }
                    for (int k = -1; k <= 1; k += 2) {
                        c.emit("fire_tongue").ramp(FLAME).glow(0.15F).bloom(0.4F).soft(0.25F).at(g.add(side.scale(k * r * 0.8)).add(0, 0.25, 0)).dir(side.scale(k).add(vel.scale(0.7)).normalize(), 14).speed(0.10F, 0.20F).drag(0.88F).slide().life(9, 16).size(0.32F, 0.55F).sizeCurve(Curve.of(0, 0.5F, 0.3F, 1, 1, 0.6F)).rotation(-12, 12).burst(1);
                    }
                }
            }
        }

        private void findWall() {
            wall = null;
            if (e.blocked() && endAge < 0) {
                BlockHitResult h = e.level().clip(new ClipContext(from[0], from[0].add(dir[0].scale(len[0] + 0.8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                if (h.getType() != HitResult.Type.MISS && h.getDirection().getAxis().isHorizontal()) {
                    wall = h.getLocation();
                    wallNormal = Vec3.atLowerCornerOf(h.getDirection().getNormal());
                }
            }
            walled = Mth.clamp(walled + (wall != null ? 0.25F : -0.2F), 0, 1);
            if (wall != null && age % 5 == 0) c.decal(burnt, wall, wallNormal, 1.5F, c.rand(0, 360), 200);
        }

        /** 口を出て tau tick たった粒の飛んだ距離。出だしが速く、先で息切れする */
        private static float reach(float tau) {
            return REACH * (1 - (float) Math.exp(-tau / 2.7F)) / (1 - (float) Math.exp(-LIVE / 2.7F));
        }

        private float width(float d) {
            return (0.07F + 0.085F * d + 0.0105F * d * d) * (fp ? 0.85F : 1);
        }

        private float at(float tau, float partial) {
            return Mth.clamp(1 - partial + tau, 0, filled - 1);
        }

        private Vec3 heading(float tau, float partial) {
            float i = at(tau, partial);
            int a = (int) i, b = Math.min(filled - 1, a + 1);
            return dir[a].lerp(dir[b], i - a).normalize();
        }

        private float cap(float tau, float partial) {
            return e.blocked() ? Math.max(0.4F, len[0] - 0.12F) : 99;
        }

        /** 粒の今の場所。一人称では手の間から出て、狙いの下を走る */
        private Vec3 point(float tau, float partial) {
            float i = at(tau, partial);
            int a = (int) i, b = Math.min(filled - 1, a + 1);
            Vec3 o = from[a].lerp(from[b], i - a), v = heading(tau, partial);
            float d = Math.min(reach(tau), cap(tau, partial));
            Vec3 p = o.add(v.scale(d + (fp ? 0.45 : 0))).add(0, (fp ? 0.006 : 0.016) * tau * tau, 0);
            return fp ? p.add(0, -0.36 - 0.055 * d, 0) : p;
        }

        @Override
        public void render(FxDraw d, float partial) {
            if (filled < 1) return;
            float now = age - 1 + partial, lo = endAge < 0 ? 0 : Math.max(0, now - endAge + 1), hi = Math.min(LIVE, now + 0.6F);
            if (hi - lo < 0.15F) return;
            float open = CoreCurve.out(now / 3F);
            layer(d, core, partial, now, lo, Mth.lerp(0.72F, lo, hi), 0.42F, 10, 12, 1.25F, 0.72F, 0, open);
            layer(d, mid, partial, now, lo, Mth.lerp(0.90F, lo, hi), 0.72F, 14, 15, 1.55F, 0.52F, 2, open);
            layer(d, outer, partial, now, lo, hi, 1.0F, 18, 20, 1.60F, 0.30F, 4, open);
            curls(d, partial, now, lo, hi);
            if (endAge < 0) {
                layer(d, root, partial, now, 0, Math.min(hi, fp ? 0.20F : 0.42F), 1F, 12, 8, 1.25F, 0.55F, 9, open);
                Vec3 m = point(0, partial);
                d.billboard(pilot.alpha(0.8F), m, (fp ? 0.16F : 0.30F) * (0.9F + 0.15F * Mth.sin(now * 2.3F)), now * 20);
                d.light(point(hi * 0.35F, partial), 7, 0xFF9A40, 2.0F * open);
            }
            d.light(point(hi * 0.85F, partial), 7, 0xFF5A20, 1.7F * open);
            if (hi - lo > 3) d.warpHeat(point(hi * 0.7F, partial).add(0, 0.7, 0), 1.5F, 0.28F);
            if (walled > 0 && wall != null) splash(d, now);
        }

        private void layer(FxDraw d, FxStyle s, float partial, float now, float lo, float hi, float k, int cols, int rows, float h0, float h1, float seed, float open) {
            Vec3[] p = new Vec3[rows + 1], x = new Vec3[rows + 1], y = new Vec3[rows + 1];
            float[] r = new float[rows + 1], tau = new float[rows + 1];
            float cap = cap(0, partial);
            for (int j = 0; j <= rows; j++) {
                // 根元を細かく刻む
                float v = j / (float) rows, q = lo + (hi - lo) * (0.55F * v + 0.45F * v * v), dist = reach(q);
                tau[j] = q;
                p[j] = point(q, partial);
                Vec3 f = heading(q, partial);
                x[j] = new Vec3(-f.z, 0, f.x).normalize();
                y[j] = x[j].cross(f).normalize();
                float puff = 1 + 0.20F * Mth.sin((now - q) * 1.7F + seed) * Math.min(1, dist / 3);
                r[j] = (seed == 9 ? (0.05F + 0.13F * v * (1.6F - v)) * (fp ? 0.24F : 1) : width(dist) * k * Mth.lerp(CoreCurve.smooth(q / 1.1F), 0.62F, 1F)) * puff * (0.6F + 0.4F * open) + Math.max(0, dist - cap) * 0.17F * k;
            }
            Vec3 o = p[0];
            d.at(o).cloth(s, cols, rows, (u, v, n) -> {
                int j = Math.round(v * rows);
                float a = u * Mth.TWO_PI, b = now - tau[j], w = v * v;
                float lump = 1 + 0.15F * Mth.sin(a * 3 + b * 1.3F + seed) + 0.10F * Mth.sin(a * 5 - b * 2.1F + seed * 2);
                float fan = fp ? v : CoreCurve.smooth(v / 0.5F), cx = Mth.cos(a) * r[j] * lump * (1 + (fp ? 0.95F : 0.32F) * fan), cy = Mth.sin(a) * r[j] * lump * (1 - (fp ? 0.42F : 0.20F) * fan);
                double px = p[j].x + x[j].x * cx + y[j].x * cy, py = p[j].y + x[j].y * cx + y[j].y * cy, pz = p[j].z + x[j].z * cx + y[j].z * cy;
                if (ground != null) {
                    double gy = ground.height(px, pz) + 0.06 + 0.05 * k;
                    if (py < gy) {
                        // 地に押された分だけ左右へ割れて広がる
                        double pen = Math.min(1.2, gy - py), sg = cx >= 0 ? 1 : -1;
                        px += x[j].x * pen * 1.15 * sg;
                        pz += x[j].z * pen * 1.15 * sg;
                        py = gy + 0.10 * Mth.sin(a * 4 + b * 2);
                    }
                }
                n.set((float) (px - o.x), (float) (py - o.y), (float) (pz - o.z));
                n.heat = Mth.lerp((float) Math.pow(v, 0.8), h0, h1) + 0.10F * Mth.sin(a * 2 + b * 1.5F + seed);
                n.erode = seed == 9 ? 0.06F + 0.88F * v * (0.35F + 0.65F * v) : Mth.clamp(0.20F * k + (0.30F * v + 0.52F * w * w) * (0.55F + 0.45F * k), 0, 0.97F);
            });
        }

        /** 縁で鉤に巻く火の舌。粒と一緒に流れ、育ってから丸まって消える */
        private void curls(FxDraw d, float partial, float now, float lo, float hi) {
            float step = 0.21F;
            int first = Mth.floor((now - hi) / step), last = Mth.floor((now - lo) / step);
            for (int i = first; i <= last; i++) {
                float q = now - i * step;
                if (q < Math.max(lo, 0.7F) || q > hi || i < 0) continue;
                float dist = reach(q), k = q / LIVE, grow = CoreCurve.smooth(k / 0.35F), burn = CoreCurve.smooth((k - 0.60F) / 0.40F);
                if (burn > 0.97F || dist > cap(q, partial)) continue;
                float an = i * 137.5F, r = width(dist) * (1 + (fp ? 0.9F : 0.28F) * Mth.abs(Mth.sin(an * Mth.DEG_TO_RAD))), size = (0.45F + (0.95F + 0.55F * Mth.frac(i * 0.37F)) * grow) * (fp ? 0.6F : 1);
                Vec3 p = point(q, partial);
                if (ground != null && p.y - ground.height(p.x, p.z) < 0.25) p = new Vec3(p.x, ground.height(p.x, p.z) + 0.25, p.z);
                d.at(p).standOn(heading(q, partial)).rotY(an).move(0, 0, r * 0.66F).petal(tongue.heat(1.40F - 0.86F * k), size, size * 0.24F, 80 - 8 * k, -25 - 120 * k * (0.4F + 0.9F * Mth.frac(i * 0.61F)), 0.30F, 0.40F, burn);
            }
        }

        /** 壁に当たって円く開く炎 */
        private void splash(FxDraw d, float now) {
            d.at(wall.add(wallNormal.scale(0.12))).standOn(wallNormal);
            for (int ring = 0; ring < 2; ring++) {
                for (int i = 0; i < 8; i++) {
                    float q = Mth.frac(now * 0.085F + i * 0.375F + ring * 0.5F), z = (0.9F + 1.0F * CoreCurve.out(q)) * walled;
                    d.push().rotY(i * 45 + ring * 22 + 9 * Mth.sin(now * 0.3F + i)).move(0, 0.06F * ring, 0.10F + 0.55F * q).petal(tongue.heat(1.15F - 0.45F * q), z, z * 0.62F, 8 + 10 * ring, 22 + 50 * q, 0.25F, 0.4F, CoreCurve.smooth((q - 0.35F) / 0.65F)).pop();
                }
            }
        }
    }

    // ------------------------------------------------------------ 吐き切り: 炎の輪

    private static void gust(FxContext c) {
        boolean fp = c.entity() != null && FxAnchor.firstPerson(c.entity());
        Vec3 f = c.dir.normalize(), o = c.pos.add(0, fp ? -0.25 : 0, 0);
        FxStyle ring = Homura.fire(FLAME, 5, 0.8F, 0.09F).edge(0, 0.2F).heat(1.2F), tongue = Homura.fire(FLAME, 1.3F, 0.5F, 0.06F).calm(0.62F).edge(0.05F, 0);
        c.draw(15, (d, t, age) -> {
            float go = 9.5F * CoreCurve.out(age / 13F), r = 0.35F + 1.75F * CoreCurve.out(age / 10F), w = 0.42F + 0.22F * Mth.sin(t * Mth.PI), gone = CoreCurve.smooth((t - 0.42F) / 0.58F);
            d.at(o.add(f.scale(0.6 + go))).standOn(f);
            // 内から外へめくれながら進む輪
            d.lathe(ring.erode(0.12F + 0.86F * gone), 28, 8, (u, v, m) -> {
                float a = v * Mth.TWO_PI - age * 0.55F, l = 1 + 0.12F * Mth.sin(u * 7 * Mth.TWO_PI + age * 0.7F);
                m.set(r + Mth.cos(a) * w * l, Mth.sin(a) * w * 1.15F * l, 1, 1.15F - 0.45F * t - 0.25F * Mth.cos(a));
            });
            for (int i = 0; i < 11; i++) d.push().rotY(i * 360F / 11 + age * 2.5F).move(0, -0.1F, r + w * 0.55F).petal(tongue.heat(1.1F - 0.4F * t), 0.55F + 0.85F * CoreCurve.out(age / 5F), 0.52F, -35, -150, 0.35F, 0.45F, gone).pop();
            d.light(o.add(f.scale(go)), 8, 0xFF7A30, 2.4F * (1 - t));
        });
        c.draw(8, (d, t, age) -> d.warpRing(o.add(f.scale(1 + age)), 4, t, 0.22F, 1.1F * (1 - t)));
        c.emit("smoke_billow").ramp(SOOT_FIRE).glow(0.06F).bloom(0.1F).lit(0.75F).soft(0.7F).at(o.add(f.scale(2.4))).sphere(0.7F).dir(f, 20).speed(0.45F, 0.95F).drag(0.88F).gravity(-0.003F).life(24, 42).size(0.5F, 1.5F).alpha(Curve.of(0, 0.8F, 1, 0.8F)).sizeCurve(Curve.of(0, 0.35F, 0.4F, 1, 1, 1.6F))
            .heat(Curve.of(0, 1.45F, 0.25F, 1.05F, 0.5F, 0.72F, 1, 0.6F)).erode(Curve.of(0, 0.10F, 0.3F, 0.36F, 1, 1)).spin(-3, 3).after(4).burst(5);
        c.emit(FxStyle.spark()).ramp(Homura.SPARKS).glow(1).bloom(0.9F).at(o.add(f)).dir(f, 24).speed(0.5F, 1.1F).drag(0.93F).gravity(0.01F).life(12, 26).size(0.03F, 0.06F).sizeCurve(Curve.SHRINK).streak(1.3F).burst(26);
        FxScreen.shake(0.35F, 8, c.pos, 12);
    }
}
