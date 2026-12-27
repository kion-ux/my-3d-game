package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Ribbon;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 題: 頭の上でゆっくり息をする、大きな海月。
 * 流れ: 足元から泡が昇り、頭上で小さな傘がひらく(0-12) → 二秒に一度、すぼんでは開く。縁を光の粒が追いかけ合う。触手は動きに遅れてなびく → 打たれると傘が深くたわみ、押し返す → 解くと、すぼんで上へ泳ぎ去りながら、透けて消える
 * 見せ場: 傘の内から透ける四つの輪と、枝分かれする管。昼は浅葱、暮れは藤、夜と深みは金。
 */
final class KurageFx {
    /** 浅葱 → 藤 → 金。昼から夜、浅瀬から深みへ */
    private static final FxRamp[] IRO = new FxRamp[7];
    private static final int[][] STOPS = {{0x07304A, 0x1C7FA0, 0x7ED6E0, 0xE8FFF8}, {0x231548, 0x6A4BB0, 0xC79BE6, 0xFFEEFC}, {0x3A1E1C, 0xB0702E, 0xF4C662, 0xFFF9DA}};

    static {
        for (int i = 0; i < IRO.length; i++) {
            float k = i / (IRO.length - 1F) * 2;
            int a = Math.min(1, (int) k);
            float t = k - a;
            int[] x = STOPS[a], y = STOPS[a + 1];
            IRO[i] = FxRamp.stops(0F, FxRamp.mix(x[0], y[0], t), 0.36F, FxRamp.mix(x[1], y[1], t), 0.70F, FxRamp.mix(x[2], y[2], t), 0.90F, FxRamp.mix(x[3], y[3], t), 1F, 0xFFFFFF);
        }
    }

    private KurageFx() {}

    static void register() {
        FxRegistry.registerEntity("suiton/kurage/koromo", (JutsuZone e) -> new Kasa(e));
        FxRegistry.register("suiton/kurage/sasu", KurageFx::sasu);
    }

    /** 今の時刻と、そこの深さの色 0=浅葱 1=金 */
    private static float hue(Vec3 p) {
        var l = Minecraft.getInstance().level;
        if (l == null) return 0;
        float sun = Mth.cos(l.getTimeOfDay(1) * Mth.TWO_PI), night = CoreCurve.smooth((0.45F - sun) / 1.0F);
        if (!l.dimensionType().hasSkyLight()) night = 1;
        double sea = l.getSeaLevel() - p.y;
        float deep = l.isWaterAt(net.minecraft.core.BlockPos.containing(p.x, p.y + 2, p.z)) ? CoreCurve.clamp((float) (sea - 2) / 16F) : 0;
        return Math.max(night, deep);
    }

    private static FxRamp iro(float k) {
        return IRO[Mth.clamp(Math.round(k * (IRO.length - 1)), 0, IRO.length - 1)];
    }

    /** 触手が巻き付いて刺す。光が根元から先へ走る */
    private static void sasu(FxContext c) {
        Entity t = c.entity();
        if (t == null) return;
        Vec3 from = c.target;
        FxRamp r = iro(hue(from));
        FxStyle line = FxStyle.strip().ramp(r).heat(1.2F).glow(0.55F).bloom(0.2F).edge(0.04F, 0).soft(0);
        float w = t.getBbWidth() * 0.5F + 0.16F, h = t.getBbHeight(), seed = c.rand(0, 6.28F);
        c.draw(20, (d, tt, age) -> {
            if (t.isRemoved()) return;
            Vec3 o = t.getPosition(d.partial());
            float er = CoreCurve.smooth((age - 12) / 8F);
            for (int k = 0; k < 3; k++) {
                float show = CoreCurve.out((age - k * 0.8F) / 5F), a0 = seed + k * 2.1F;
                FxPath p = new FxPath();
                Vec3 on = o.add(Mth.cos(a0) * w, h * (0.86F - 0.1F * k), Mth.sin(a0) * w);
                for (int i = 0; i <= 34; i++) {
                    float u = i / 34F;
                    if (u > show) break;
                    Vec3 q;
                    if (u < 0.4F) {
                        float v = u / 0.4F;
                        q = from.lerp(on, v).add(0, -0.45 * Mth.sin(v * Mth.PI) + 0.06 * Mth.sin(v * 12 - age), 0);
                    } else {
                        float v = (u - 0.4F) / 0.6F, an = a0 + v * 8.6F * (k % 2 == 0 ? 1 : -1), rr = w * (1 + 0.10F * Mth.sin(v * 20 + age * 1.4F));
                        q = o.add(Mth.cos(an) * rr, h * (0.86F - 0.1F * k - 0.56F * v), Mth.sin(an) * rr);
                    }
                    float spot = (float) Math.exp(-Math.pow((u - age * 0.09F + 0.1F) * 9, 2));
                    p.add(q.x, q.y, q.z, (0.034F - 0.018F * u) * (1 + 1.6F * spot), 0.75F + 0.25F * spot);
                }
                if (p.size() > 1) d.ribbon(line.erode(er), p);
            }
        });
        c.after(5, () -> {
            if (t.isRemoved()) return;
            // 刺された所から、細かな針の光
            c.emit(FxStyle.spark()).ramp(r).glow(0.9F).bloom(0.2F).at(t.position().add(0, h * 0.55, 0)).sphere(w, 1).speed(0.05F, 0.16F).drag(0.82F).life(6, 11).size(0.02F, 0.045F).streak(1.4F).burst(22);
        });
    }

    // ------------------------------------------------------------ 傘

    private static final class Kasa extends BodyFx<JutsuZone> {
        private static final float R = 2.0F, H = 1.32F;
        private static final int HOSO = 16, FUDE = 5;
        private final FxStyle kasa = FxStyle.tile("kurage_kasa").uvA(8, 1).scrollA(0.0004F, 0).glow(0.30F).bloom(0.14F).lit(0.22F).alpha(0.92F).edgeSoft(0.08F).soft(0.05F);
        private final FxStyle uchi = FxStyle.tile("noise").uvA(3, 1).scrollA(-0.001F, 0.002F).calm(0.55F).glow(0.10F).bloom(0.05F).lit(0.25F).alpha(0.42F).edgeSoft(0.2F).soft(0.05F);
        private final FxStyle nure = Mizu.body(3, 1, 0.003F, 0.004F).alpha(0.40F).fresnel(0.92F, 0.35F);
        private final FxStyle wa = FxStyle.ring(0.72F, 0.13F).glow(0.55F).bloom(0.25F).lit(0).soft(0), tama = FxStyle.glow().glow(1).bloom(0.5F).soft(0);
        private final FxStyle hoso = FxStyle.strip().glow(0.42F).bloom(0.10F).lit(0.2F).edge(0.02F, 0).soft(0), fude = FxStyle.tile("kurage_fude").uvA(2.4F, 1).scrollA(-0.002F, 0).glow(0.20F).bloom(0.08F).lit(0.28F).alpha(0.88F).edge(0.02F, 0).edgeSoft(0.08F).soft(0.04F);
        private final Ribbon[] te = new Ribbon[HOSO + FUDE];
        private Vec3 lean = Vec3.ZERO, leanO = Vec3.ZERO, prev;
        private float beat, beatO, soft, softO, hits, hue = -1;

        Kasa(JutsuZone e) {
            super(e);
            prev = e.position();
            hits = e.fxParam();
            for (int i = 0; i < te.length; i++) {
                boolean fat = i >= HOSO;
                te[i] = new Ribbon(fat ? 11 : 9, fat ? 1.55F + 0.2F * (i % 3) : 1.75F + 0.42F * (i * 7 % 5) / 4F)
                    .width(fat ? Curve.of(0, 0.07F, 0.25F, 0.20F, 0.7F, 0.15F, 1, 0.03F) : Curve.of(0, 0.030F, 0.6F, 0.020F, 1, 0.008F)).wind(fat ? 0.28 : 0.42).gravity(fat ? 3.6 : 2.6).drag(2.6).stiff(0.03);
            }
            LoopSound.follow(e, "suiton.kurage.loop", 0.5F, () -> !e.ending()).fade(14, 14);
        }

        private Entity host() {
            Entity h = e.host();
            return h != null ? h : e.getOwner();
        }

        @Override
        protected void update() {
            Entity h = host();
            Vec3 at = h == null ? e.position() : h.position(), v = at.subtract(prev);
            prev = at;
            if (v.lengthSqr() > 4) v = Vec3.ZERO;
            leanO = lean;
            // 傘は体に遅れて傾く。昇る時はすぼんで押し、落ちる時は開いて受ける
            lean = lean.lerp(new Vec3(Mth.clamp(v.x * 2.4, -0.7, 0.7), Mth.clamp(v.y * 1.6, -0.5, 0.5), Mth.clamp(v.z * 2.4, -0.7, 0.7)), 0.16);
            beatO = beat;
            beat += 0.023F + (v.y > 0.08 ? 0.05F : 0) + (float) Math.min(0.02, v.horizontalDistance() * 0.08);
            softO = soft;
            if (e.fxParam() != hits) {
                hits = e.fxParam();
                soft = 1;
                Vec3 o = at.add(0, 3.2, 0);
                c.draw(12, (d, t, y) -> d.at(o).ring(FxStyle.ring(0.4F + 0.55F * CoreCurve.out(t), 0.05F * (1 - t)).ramp(iro(hue)).glow(0.7F).bloom(0.2F).erode(t * t).soft(0), 0, 2.8F));
                Mizu.drops(c, 0.04F).at(o).ring(1.2F, 0.3F).upward(50).speed(0.06F, 0.2F).life(10, 18).burst(14);
            } else soft *= 0.80F;
            if (hue < 0 || age % 20 == 0) hue = hue(at);
            if (age == 1) {
                Mizu.beads(c, 0.05F).at(at.add(0, 0.1, 0)).ring(0.7F, 0.3F).upward(12).speed(0.10F, 0.24F).life(12, 22).burst(26);
                Mizu.ripple(c, at.add(0, 0.06, 0), 1.6F, 0, 16);
            }
            if (e.ending()) return;
            if (age % 5 == 0) c.emit(FxStyle.glow()).ramp(iro(hue)).glow(0.9F).at(at.add(c.rand(-1.9F, 1.9F), c.rand(0.3F, 2.6F), c.rand(-1.9F, 1.9F))).speed(0.004F, 0.014F).turbulence(0.003F, 0.5F).lift(0.006F).life(26, 44).size(0.018F, 0.045F).alpha(0.8F, Curve.BELL).burst(1);
        }

        /** すぼみ具合。きゅっと縮んで、ゆっくり開く */
        private static float pulse(float b) {
            float t = b - Mth.floor(b);
            return t < 0.28F ? CoreCurve.smooth(t / 0.28F) : 1 - CoreCurve.smooth((t - 0.28F) / 0.72F);
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity h = host();
            if (h == null) return;
            float a = age + partial, open = CoreCurve.back((a - 2) / 13F), out = e.fade(partial), er = CoreCurve.smooth(out);
            if (a < 2) return;
            boolean fp = FxAnchor.firstPerson(h);
            FxRamp ramp = iro(hue);
            float b = Mth.lerp(partial, beatO, beat), k = Math.max(pulse(b), CoreCurve.smooth(out * 2)), s = Mth.lerp(partial, softO, soft), dent = s * Mth.cos((1 - s) * 5.5F);
            Vec3 l = leanO.lerp(lean, partial), pos = h.getPosition(partial).add(-l.x * 0.55, h.getBbHeight() + 0.34 + 0.10 * Mth.sin(b * Mth.TWO_PI - 1.2F) - l.y * 0.5 + 1.8 * CoreCurve.in(out) - 0.16 * dent, -l.z * 0.55);
            Vec3 up = new Vec3(l.x, 1, l.z).normalize();
            float size = 0.25F + 0.75F * open, rr = R * size * (1 - 0.20F * k + 0.10F * Math.max(0, dent)), hh = H * size * (1 + 0.20F * k - 0.42F * dent);
            FxDraw.Profile bell = (u, v, o) -> shape(o, u, v, rr, hh, k, b, 1);
            d.at(pos).standOn(up).lathe(uchi.ramp(ramp).erode(er), 40, 8, (u, v, o) -> {
                shape(o, u, v, rr, hh, k, b, 0.90F);
                o.heat = 0.34F + 0.24F * v;
            });
            // 四つの輪
            for (int i = 0; i < 4; i++) {
                float an = i * Mth.HALF_PI + 0.4F, q = 0.52F * rr / R * 1.05F;
                d.at(pos).standOn(up).rotY(an * Mth.RAD_TO_DEG).move(0, hh * 0.80F, q).rotX(-66).scale(1, 0.72F, 1).quad(wa.ramp(ramp).heat(0.95F + 0.15F * Mth.sin(a * 0.12F + i)).alpha(0.85F).erode(er), 0.40F * size, 0.40F * size);
            }
            d.at(pos).standOn(up).lathe(kasa.ramp(ramp).erode(er).alpha(fp ? 0.62F : 0.92F), 64, 14, bell);
            if (!fp) d.at(pos).standOn(up).lathe(nure.erode(er), 36, 9, (u, v, o) -> shape(o, u, v, rr, hh, k, b, 1.025F));
            // 縁を追いかけ合う光の粒
            FxDraw.Rim rim = new FxDraw.Rim();
            for (int i = 0; i < 32; i++) {
                float u = i / 32F, lit = (float) Math.pow(0.5 + 0.5 * Mth.sin(u * Mth.TWO_PI * 3 - a * 0.22F), 5);
                bell.at(u, 0.015F, rim);
                float an = u * Mth.TWO_PI;
                d.at(pos).standOn(up).move(Mth.sin(an) * rim.r, rim.y, Mth.cos(an) * rim.r).billboard(tama.ramp(ramp).alpha((0.28F + 0.72F * lit) * (1 - er) * size), 0.055F + 0.075F * lit, 0);
            }
            // 触手
            Vec3 look = fp ? new Vec3(Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector()).multiply(1, 0, 1).normalize() : Vec3.ZERO;
            for (int i = 0; i < te.length; i++) {
                boolean fat = i >= HOSO;
                float u = fat ? (i - HOSO + 0.35F) / FUDE : (i + 0.5F) / HOSO, an = u * Mth.TWO_PI;
                bell.at(u, fat ? 0.42F : 0.02F, rim);
                float r = fat ? 0.80F * size : rim.r * 0.97F, y = fat ? hh * 0.20F : rim.y;
                Vec3 dir = new Vec3(Mth.sin(an), 0, Mth.cos(an)), root = d.at(pos).standOn(up).toWorld(Mth.sin(an) * r, y, Mth.cos(an) * r);
                double front = dir.dot(look);
                if (fp && fat && front > -0.15) continue;
                float al = fp ? (float) Mth.clamp(0.9 - 0.7 * Math.max(0, front), 0.25, 1) : 1;
                te[i].side(new Vec3(dir.z, 0, -dir.x), fat ? 150 : 0).root(root, new Vec3(dir.x * (fat ? 0.10 : 0.22 - 0.30 * k), -1, dir.z * (fat ? 0.10 : 0.22 - 0.30 * k)));
                te[i].draw(d, (fat ? fude : hoso).ramp(ramp).erode(Math.max(er, 1 - Math.min(1, (a - 3) / 12F))).alpha(al * (fat ? 0.88F : 0.9F)));
            }
            d.light(pos.add(0, 0.4, 0), 7.5F, ramp.at(0.72F), (0.55F + 0.25F * (1 - k)) * (1 - er) * size);
        }

        /** v=0 縁 → 1 頂。縁は内へ巻き、八つの浅い切れ込みがある */
        private static void shape(FxDraw.Rim o, float u, float v, float rr, float hh, float k, float b, float fit) {
            float th = (float) Math.pow(v, 0.86) * Mth.HALF_PI, r = rr * (float) Math.pow(Math.max(0, Mth.cos(th)), 0.72), y = hh * Mth.sin(th), low = Math.max(0, 0.20F - v) / 0.20F;
            float lobe = Mth.cos(u * Mth.TWO_PI * 8), wave = 0.035F * Mth.sin(u * Mth.TWO_PI * 5 + b * 9);
            r *= 1 - low * low * (0.07F + 0.13F * k) + (0.020F * lobe + wave * 0.5F) * (1 - v) * (1 - v);
            y -= low * (0.10F + 0.10F * k) - low * low * (0.055F * -lobe + wave);
            o.set(r * fit, y * fit, 1, 0.80F + 0.34F * v * v + 0.30F * low);
        }
    }
}
