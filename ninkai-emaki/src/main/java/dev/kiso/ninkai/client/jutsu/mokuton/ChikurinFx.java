package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.Chikurinsou.*;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.mokuton.TakeSao;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 木遁・竹林槍の見た目: 節を伸ばして突き出す竹、風にそよぐ林、林を渡る一筋の線と、滑り落ちる竹 */
final class ChikurinFx {
    private static final int HOU = 6, FUSHI = 8, EDA = 15, MEN = FUSHI * 3 * HOU + 2 * HOU + HOU / 2 + EDA * 2;
    private static final float PX = 1 / 128F;
    private static final float[] COS = new float[HOU + 1], SIN = new float[HOU + 1], HI = new float[HOU + 1];
    /** 斜めの線の傾き（横へ 1 進むと上がる高さ）と、林の真ん中での高さ */
    private static final float KATAMUKI = 0.50F, TAKASA = 2.6F;
    /** 研いだ竹の、白から若竹色へ */
    private static final FxRamp SEN = FxRamp.stops(0F, 0x3E7A34, 0.4F, 0xA8D878, 0.75F, 0xF2FFD8, 1F, 0xFFFFFF);

    static {
        for (int i = 0; i <= HOU; i++) {
            float a = Mth.TWO_PI * i / HOU;
            COS[i] = Mth.cos(a);
            SIN[i] = Mth.sin(a);
            HI[i] = 0.70F + 0.30F * Mth.clamp(COS[i] * 0.62F + SIN[i] * 0.50F + 0.30F, 0, 1);
        }
    }

    private ChikurinFx() {}

    static void register() {
        FxRegistry.register("mokuton/chikurinsou/haeru", ChikurinFx::haeru);
        FxRegistry.register("mokuton/chikurinsou/tsuki", ChikurinFx::tsuki);
    }

    /** 竹一本 */
    private static final class Take {
        final Vec3 foot;
        final BlockPos base;
        final float h, delay, r, lx, lz, phase, drop;
        final float[] u = new float[FUSHI + 1], edaU = new float[EDA], edaA = new float[EDA], edaL = new float[EDA], edaRoll = new float[EDA];
        final float[] v = new float[MEN * 24];
        int n;
        boolean aru;
        /** 断たれた時刻・高さ・傾く向き */
        float kiru = Float.MAX_VALUE, cy, gx, gz;

        Take(FxContext c, BlockPos base, double top, float h, float delay) {
            Vec3 z = TakeSao.zure(base);
            this.base = base;
            foot = new Vec3(base.getX() + 0.5 + z.x, top, base.getZ() + 0.5 + z.z);
            this.h = h;
            this.delay = delay;
            r = c.rand(0.13F, 0.175F);
            float a = c.rand(0, Mth.TWO_PI), k = c.rand(0.10F, 0.42F);
            lx = Mth.cos(a) * k;
            lz = Mth.sin(a) * k;
            phase = c.rand(0, 6.28F);
            drop = c.rand(0, 3.5F);
            // 節の間は、根元が詰まり、中ほどが長い
            float sum = 0;
            for (int i = 0; i < FUSHI; i++) u[i + 1] = sum += 0.62F + 0.55F * Mth.sin(Mth.PI * (i + 0.6F) / (FUSHI + 1)) + c.rand(-0.06F, 0.06F);
            for (int i = 1; i <= FUSHI; i++) u[i] /= sum;
            for (int i = 0; i < EDA; i++) {
                int node = i >= EDA - 2 ? FUSHI : 3 + i * 5 / (EDA - 2);
                edaU[i] = u[Math.min(FUSHI, node)] - 0.004F;
                edaA[i] = a + node * 2.4F + (i % 2) * Mth.PI + c.rand(-0.5F, 0.5F);
                edaL[i] = c.rand(1.05F, 1.55F) * (1.12F - 0.25F * edaU[i]) * (node == 3 ? 0.8F : 1);
                edaRoll[i] = c.rand(-0.7F, 0.7F);
            }
        }

        private void p(float x, float y, float z, float tu, float tv, float shade) {
            v[n++] = x;
            v[n++] = y;
            v[n++] = z;
            v[n++] = tu * PX;
            v[n++] = tv * PX;
            v[n++] = shade;
        }

        /** 芯のたわみ */
        private float bend(float y, float t, boolean z) {
            float q = Math.max(0, y) / h, w = q * q;
            return w * (z ? lz + 0.10F * Mth.sin(t * 0.071F + phase * 1.3F) : lx + 0.16F * Mth.sin(t * 0.083F + phase));
        }

        /** 断たれた面で切りそろえた高さ。part: 0=まるごと -1=切り株 1=上 */
        private float cut(float x, float y, float z, int part) {
            if (part == 0) return y;
            float w = cy + gx * x + gz * z;
            return part < 0 ? Math.min(y, w) : Math.max(y, w);
        }

        private void band(float y0, float r0, float v0, float y1, float r1, float v1, float t, int part, float u0) {
            float ax = bend(y0, t, false), az = bend(y0, t, true), bx = bend(y1, t, false), bz = bend(y1, t, true);
            float s0 = 0.66F + 0.34F * Mth.clamp(y0 / 0.9F, 0, 1), s1 = 0.66F + 0.34F * Mth.clamp(y1 / 0.9F, 0, 1);
            for (int i = 0; i < HOU; i++) {
                float x0 = ax + COS[i] * r0, z0 = az + SIN[i] * r0, x1 = ax + COS[i + 1] * r0, z1 = az + SIN[i + 1] * r0;
                float x2 = bx + COS[i + 1] * r1, z2 = bz + SIN[i + 1] * r1, x3 = bx + COS[i] * r1, z3 = bz + SIN[i] * r1;
                float ua = u0 + 0.3F + (u0 > 0 ? 15.4F : 31.4F) * i / HOU, ub = u0 + 0.3F + (u0 > 0 ? 15.4F : 31.4F) * (i + 1) / HOU;
                p(x0, cut(x0, y0, z0, part), z0, ua, v0, HI[i] * s0);
                p(x1, cut(x1, y0, z1, part), z1, ub, v0, HI[i + 1] * s0);
                p(x2, cut(x2, y1, z2, part), z2, ub, v1, HI[i + 1] * s1);
                p(x3, cut(x3, y1, z3, part), z3, ua, v1, HI[i] * s1);
            }
        }

        /** a=自分が芽を出してからの tick */
        void build(float a, float t, int part, float kuchi) {
            n = 0;
            // 下の節から順に伸びる。伸びきると、少し行き過ぎて戻る
            float f = CoreCurve.out(Mth.clamp(a / NOBI, 0, 1)) * 1.5F, over = 1 + 0.10F * Mth.sin(Mth.clamp((a - NOBI + 1) / 5F, 0, 1) * Mth.PI);
            float y = 0, w = r * Mth.clamp(0.5F + a * 0.25F, 0, 1);
            float[] ys = tmp;
            ys[0] = 0;
            for (int i = 0; i < FUSHI; i++) ys[i + 1] = y += (u[i + 1] - u[i]) * h * over * CoreCurve.smooth(Mth.clamp(f * 1.35F - 0.9F * i / FUSHI, 0.02F, 1));
            for (int i = 0; i < FUSHI; i++) {
                float y0 = ys[i], y1 = ys[i + 1], g = Math.min(0.04F, (y1 - y0) * 0.3F), k0 = w * (1 - 0.62F * u[i]), k1 = w * (1 - 0.62F * u[i + 1]);
                band(y0 + g * 0.8F, k0 * 0.97F, 61, y1 - g, k1, 3, t, part, 0);
                band(y1 - g, k1, 3, y1, k1 * 1.20F, 0.4F, t, part, 0);
                band(y1, k1 * 1.20F, 63.5F, y1 + g * 0.8F, k1 * 0.97F, 61, t, part, 0);
            }
            // 筍の皮をかぶった穂先。伸びきると脱げる
            float nugu = 1 - CoreCurve.smooth(Mth.clamp((a - NOBI - 1) / 3F, 0, 1)), ko = w * (0.40F + 1.15F * nugu), yk = ys[FUSHI], len = 0.25F + 1.0F * nugu;
            band(Math.max(0, yk - len * 0.75F), ko * 1.05F, 62, yk + len * 0.12F, ko * 0.72F, 30, t, part, 32);
            band(yk + len * 0.12F, ko * 0.72F, 30, yk + len, 0.008F, 2, t, part, 32);
            // 切り口
            float bx = bend(cy, t, false), bz = bend(cy, t, true), rc = w * (1 - 0.62F * Mth.clamp(cy / h, 0, 1)) * 1.02F * kuchi;
            for (int i = 0; i < HOU; i += 2) {
                if (part == 0) {
                    for (int k = 0; k < 4; k++) p(0, -1, 0, 0, 0, 0);
                    continue;
                }
                for (int k = 0; k < 4; k++) {
                    float x = k == 0 ? bx : bx + COS[i + k - 1] * rc, z = k == 0 ? bz : bz + SIN[i + k - 1] * rc;
                    p(x, cy + gx * x + gz * z + (part < 0 ? 0.004F : -0.004F), z, k == 0 ? 56 : 56 + COS[i + k - 1] * 7.4F, k == 0 ? 8 : 8 + SIN[i + k - 1] * 7.4F, 1);
                }
            }
            // 笹
            for (int i = 0; i < EDA; i++) {
                float yr = edaU[i] * h * over, k = CoreCurve.back(Mth.clamp((a - NOBI - 1 - 0.28F * i) / 5F, 0, 1));
                if (part != 0 && (yr > cy) != (part > 0)) k = 0;
                eda(i, yr, k, t);
            }
        }

        private void eda(int i, float yr, float k, float t) {
            boolean top = i >= EDA - 2;
            float L = edaL[i] * k * (top ? 1.25F : 1), W = L * 0.62F, az = edaA[i], ca = Mth.cos(az), sa = Mth.sin(az);
            float el = (top ? 1.05F : 0.42F) + 0.07F * Mth.sin(t * 0.21F + phase + i * 1.7F), e2 = el - 0.62F - 0.10F * Mth.sin(t * 0.17F + phase * 2 + i);
            float ro = edaRoll[i], sx = -sa * Mth.cos(ro), sy = Mth.sin(ro), sz = ca * Mth.cos(ro);
            float x0 = bend(yr, t, false), z0 = bend(yr, t, true), h1 = Mth.cos(el) * L * 0.5F, x1 = x0 + ca * h1, y1 = yr + Mth.sin(el) * L * 0.5F, z1 = z0 + sa * h1, h2 = Mth.cos(e2) * L * 0.5F, x2 = x1 + ca * h2, y2 = y1 + Mth.sin(e2) * L * 0.5F, z2 = z1 + sa * h2;
            float o = top ? 0 : 64, q = top ? 64 : i % 2 == 0 ? 0 : 64, m = 0.76F + 0.24F * ((i * 7 + (int) (phase * 10)) % 5) / 4F, e = 0.4F, hw = W * 0.5F;
            p(x0 - sx * hw, yr - sy * hw, z0 - sz * hw, o + e, q + 63.6F, m * 0.82F);
            p(x0 + sx * hw, yr + sy * hw, z0 + sz * hw, o + 64 - e, q + 63.6F, m * 0.82F);
            p(x1 + sx * hw, y1 + sy * hw, z1 + sz * hw, o + 64 - e, q + 32, m);
            p(x1 - sx * hw, y1 - sy * hw, z1 - sz * hw, o + e, q + 32, m);
            p(x1 - sx * hw, y1 - sy * hw, z1 - sz * hw, o + e, q + 32, m);
            p(x1 + sx * hw, y1 + sy * hw, z1 + sz * hw, o + 64 - e, q + 32, m);
            p(x2 + sx * hw, y2 + sy * hw, z2 + sz * hw, o + 64 - e, q + e, m);
            p(x2 - sx * hw, y2 - sy * hw, z2 - sz * hw, o + e, q + e, m);
        }

        void tatsu(float when, float y, float sx, float sz) {
            kiru = when;
            cy = y;
            gx = sx;
            gz = sz;
        }
    }

    private static final float[] tmp = new float[FUSHI + 1];

    private static void haeru(FxContext c) {
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), right = new Vec3(-f.z, 0, f.x);
        BlockPos o = BlockPos.containing(c.target.add(0.5, 0.5, 0.5));
        List<Take> yabu = new ArrayList<>();
        for (float q : c.raw.params()) {
            Sao s = Sao.of(q);
            BlockPos b = s.base(o);
            double top = Te.ground(c.level, new Vec3(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5), b.getY() + 1);
            yabu.add(new Take(c, b, top, s.height(), s.delay()));
        }
        FxStyle iro = FxStyle.texture(NkId.of("textures/fx_mesh/mokuton/take.png")).lit(1).soft(0).solid(true);
        c.draw(KIRU + 56, (d, u, age) -> {
            for (Take k : yabu) egaku(d, k, iro, age);
        });
        Te.burst(c, at, 1.7F, 12);
        for (Take k : yabu) {
            c.after((int) k.delay, () -> {
                c.emit("rock_pebble").ramp(Te.DUST).matte().at(k.foot.add(0, 0.08, 0)).ring(0.18F, 0.1F).upward(38).speed(0.12F, 0.30F).gravity(0.035F).bounce(0.3F).life(14, 26).size(0.04F, 0.10F).burst(3);
                c.emit("smoke_poof").ramp(Te.DUST).matte().soft(0.5F).at(k.foot.add(0, 0.12, 0)).ring(0.2F, 0.1F).outward().speed(0.03F, 0.09F).lift(0.02F).drag(0.86F).life(12, 20).size(0.16F, 0.34F).burst(1);
            });
            c.after((int) k.delay + NOBI + 1, () -> {
                // 皮が脱げ、葉がひらく
                Te.leaves(c, "leaf_3", Te.KARE).at(k.foot.add(k.lx, k.h * 0.95, k.lz)).sphere(0.15F).upward(60).speed(0.05F, 0.16F).life(26, 44).size(0.07F, 0.13F).burst(1);
                Te.leaves(c, "leaf_2", Te.AO).at(k.foot.add(k.lx, k.h * 0.8, k.lz)).sphere(0.7F).outward().speed(0.03F, 0.10F).life(24, 46).size(0.05F, 0.09F).burst(2);
            });
        }
        c.after(7, () -> NkSounds.play(c.level, at.add(0, 3, 0), "mokuton.chikurinsou.sasa", 1.2F, 1));
        c.every(KIRU, t -> {
            if (t == 16) for (Take k : yabu) k.aru = c.level.getBlockState(k.base.above()).is(TakeSao.BLOCK.get());
            if (t > 16 && t % 2 == 0) for (Take k : yabu) if (k.aru && k.kiru > t) oreru(c, k, t);
            if (t > 20 && t % 5 == 0) {
                Take k = yabu.isEmpty() ? null : yabu.get(c.random.nextInt(yabu.size()));
                if (k != null && k.kiru > t) Te.leaves(c, "leaf_2", Te.AO).at(k.foot.add(k.lx, k.h * (0.6 + 0.4 * c.random.nextFloat()), k.lz)).sphere(0.6F).speed(0.01F, 0.04F).life(50, 80).size(0.05F, 0.09F).burst(1);
            }
            if (t > 40 && t % 58 == 0) NkSounds.play(c.level, at.add(0, 3, 0), "mokuton.chikurinsou.sasa", 0.6F, c.rand(0.92F, 1.05F));
        });
        c.after(KIRU, () -> sen(c, at, f, right, yabu));
        c.after(UTSU, () -> {
            NkSounds.play(c.level, at.add(0, 1, 0), "mokuton.chikurinsou.kuzure", 1.8F, 1);
            for (int i = 0; i < 7; i++) {
                Vec3 p = at.add(right.scale(-0.8 * i + 1.2)).add(f.scale(c.rand(-3, 3)));
                c.after(i / 2, () -> c.emit("smoke_poof").ramp(Te.DUST).matte().soft(0.5F).at(new Vec3(p.x, Te.ground(c.level, p.add(0, 2, 0), at.y) + 0.12, p.z)).ring(0.6F, 0.2F).outward().speed(0.04F, 0.12F).lift(0.012F).drag(0.88F).life(16, 28).size(0.24F, 0.5F).burst(2));
            }
        });
    }

    private static void egaku(FxDraw d, Take k, FxStyle iro, float age) {
        float a = age - k.delay;
        if (a <= 0.05F) return;
        float tc = age - k.kiru;
        if (tc < 0) {
            // まわりを押しのけた勢いで、しばらく揺れる
            float yure = 5.5F * (float) Math.exp(-Math.max(0, a - NOBI) / 7F) * Mth.sin(a * 0.9F + k.phase);
            k.build(a, age, 0, 1);
            d.push().at(k.foot).litFrom(k.foot.add(0, 1.6, 0)).rotX(a > NOBI ? yure * 0.5F : 0).rotZ(a > NOBI ? yure * 0.4F : 0).mesh(iro.erode(0), k.v).pop();
            return;
        }
        // 切り株: しばらく残り、土へ沈む
        float shizumu = CoreCurve.in(Mth.clamp((age - Math.max(k.kiru, KIRU) - 34 - k.drop) / 11F, 0, 1));
        if (shizumu < 1) {
            k.build(99, age, -1, 1);
            d.push().at(k.foot.add(0, -shizumu * (k.cy + 1.2), 0)).litFrom(k.foot.add(0, 1.6, 0)).mesh(iro.erode(0), k.v).pop();
        }
        // 上: 一拍おいて、面に沿って滑り、倒れる
        float ts = tc - (SUBERU - KIRU) - k.drop * 0.5F, gone = CoreCurve.clamp((ts - 17 - k.drop) / 10F);
        if (gone >= 1) return;
        float m = Mth.sqrt(k.gx * k.gx + k.gz * k.gz), dx = m < 1.0E-3F ? 1 : -k.gx / m, dz = m < 1.0E-3F ? 0 : -k.gz / m;
        float q = Math.max(0, ts), s = Math.min(0.045F * q * q, 0.42F + 0.06F * q), t2 = Math.max(0, ts - 3), th = Math.min(84 + 3 * Mth.sin(k.phase), 0.95F * t2 * t2 + 1.5F * t2);
        float y = Math.max(0.14F - k.cy, -s * m - 0.040F * t2 * t2);
        k.build(99, age, 1, 1 - CoreCurve.clamp(gone * 2.2F));
        d.push().at(k.foot.add(dx * s, y + k.cy, dz * s)).litFrom(k.foot.add(0, 1.6, 0));
        // 倒れる向きのまま軸を立て、切り口を支点に回す
        float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
        d.rotY(yaw).rotX(th).rotY(-yaw).move(0, -k.cy, 0).mesh(iro.erode(gone * 0.95F), k.v).pop();
    }

    /** 誰かに斬られた竹は、そこから上が倒れる */
    private static void oreru(FxContext c, Take k, int t) {
        for (int i = 1; i <= Mth.floor(k.h); i++) {
            if (c.level.getBlockState(k.base.above(i)).is(TakeSao.BLOCK.get())) continue;
            float a = c.rand(0, Mth.TWO_PI);
            k.tatsu(t - 3, i - 0.55F, Mth.cos(a) * 0.6F, Mth.sin(a) * 0.6F);
            Te.leaves(c, "leaf_2", Te.AO).at(k.foot.add(0, k.h * 0.8, 0)).sphere(0.7F).speed(0.02F, 0.08F).life(24, 46).size(0.05F, 0.09F).burst(6);
            c.after(14, () -> NkSounds.play(c.level, k.foot, "mokuton.chikurinsou.kuzure", 0.6F, 1.25F));
            return;
        }
    }

    /** 林を渡る一筋の線。通った竹から順に、音もなく断たれる */
    private static void sen(FxContext c, Vec3 at, Vec3 f, Vec3 right, List<Take> yabu) {
        for (Take k : yabu) {
            if (k.kiru < KIRU) continue;
            float w = (float) k.foot.subtract(at).dot(right), cy = (float) (at.y + TAKASA + KATAMUKI * w - k.foot.y);
            if (cy > k.h * 0.96F) cy = k.h * 0.96F;
            k.tatsu(KIRU + 1.4F * (w + (float) R) / (float) R, Math.max(0.35F, cy), (float) right.x * KATAMUKI * 1.25F, (float) right.z * KATAMUKI * 1.25F);
        }
        NkSounds.play(c.level, at.add(0, 2.5, 0), "mokuton.chikurinsou.kiru", 1.7F, 1);
        FxStyle sen = FxStyle.strip().ramp(SEN).glow(0.75F).bloom(0.5F).soft(0);
        // 断つ面が分かるように、手前・中・奥の三筋を同時に走らせる
        for (int n = -1; n <= 1; n++) {
            Vec3 o = at.add(f.scale(n * (R + 0.5)));
            FxPath p = new FxPath();
            c.draw(9, (d, t, age) -> {
                float head = CoreCurve.out(Math.min(1, age / 3F)), foot = CoreCurve.in(Mth.clamp((age - 3) / 6F, 0, 1)), L = (float) R + 2.2F;
                p.clear();
                for (int i = 0; i <= 12; i++) {
                    float s = Mth.lerp(Mth.lerp(i / 12F, foot, head), -L, L);
                    p.add(o.add(right.scale(s)).add(0, TAKASA + KATAMUKI * s, 0), 0.06F * Mth.sin(Mth.PI * (0.04F + 0.92F * i / 12F)));
                }
                if (head - foot > 0.02F) d.ribbon(sen.alpha(1 - 0.5F * t), p);
            });
        }
        for (int i = 0; i < 9; i++) {
            float s = -(float) R + i * (float) R / 4;
            Vec3 q = at.add(right.scale(s)).add(0, TAKASA + KATAMUKI * s, 0);
            c.after(i / 3, () -> Te.leaves(c, "leaf_2", Te.AO).at(q).sphere(1.2F).dir(right.add(0, KATAMUKI, 0), 24).speed(0.10F, 0.30F).drag(0.88F).life(30, 60).size(0.05F, 0.10F).burst(5));
        }
    }

    /** 突き上げられた者: 足もとから穂先が抜け、葉が散る */
    private static void tsuki(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Vec3 p = e.position();
        float w = e.getBbWidth() * 0.5F, h = e.getBbHeight();
        FxStyle line = FxStyle.strip().ramp(SEN).glow(0.6F).bloom(0.3F).soft(0);
        for (int i = 0; i < 4; i++) {
            float a = i * 1.57F + c.rand(0, 0.9F), far = w + c.rand(0.05F, 0.28F), high = h + c.rand(0.8F, 2.4F);
            Vec3 q = p.add(Mth.cos(a) * far, 0, Mth.sin(a) * far);
            c.draw(i / 2, 6, (d, t, age) -> {
                float head = CoreCurve.out(Math.min(1, age / 2.5F)), foot = CoreCurve.in(Math.min(1, age / 6F));
                if (head > foot) d.beam(line.alpha(1 - t), q.add(0, high * foot, 0), q.add(0, high * head, 0), 0.045F);
            });
        }
        Te.leaves(c, "leaf_2", Te.AO).at(p.add(0, h * 0.6, 0)).sphere(0.5F).upward(50).speed(0.10F, 0.26F).life(24, 44).size(0.06F, 0.11F).burst(10);
        NkSounds.play(c.level, p, "mokuton.chikurinsou.sasaru", 1.3F, c.rand(0.95F, 1.06F));
    }
}
