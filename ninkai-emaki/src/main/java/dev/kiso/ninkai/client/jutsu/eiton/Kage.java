package dev.kiso.ninkai.client.jutsu.eiton;

import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * 影遁の術が分け合う道具。
 * 影そのもの = 実体の今の姿（{@link FxCapture}）を地面へ寝かせたもの。動けば影も同じ形で動き、起こせば影法師になる。
 */
final class Kage {
    /** 影の墨。縁だけがわずかに紫 */
    static final FxRamp SUMI = FxRamp.stops(0F, 0x020204, 0.45F, 0x07060D, 0.8F, 0x151126, 1F, 0x33285A);
    /** 影の刃: 黒い身、紫の刃文、白い切っ先 */
    static final FxRamp HA = FxRamp.stops(0F, 0x020205, 0.22F, 0x0C0918, 0.5F, 0x46298C, 0.75F, 0x9A66F0, 1F, 0xF0E2FF);

    private Kage() {}

    // ------------------------------------------------------------ 体を沈める・隠す

    /** 体を地面へ沈める深さ（ブロック）。{@link #NAI} でまったく描かない、NaN で終わり */
    interface Fukasa {
        float at(float partial);
    }

    static final float NAI = 99;
    private static final Map<Integer, Fukasa> SHIZUMI = new HashMap<>();
    private static final Set<Integer> OSHITA = new HashSet<>();
    private static boolean utsushiteiru;

    static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderLivingEvent.Pre.class, Kage::mae);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLivingEvent.Post.class, Kage::ato);
    }

    /** 姿を写し取っている最中か */
    static boolean utsushiteiru() {
        return utsushiteiru;
    }

    static void shizumeru(Entity e, Fukasa f) {
        SHIZUMI.put(e.getId(), f);
    }

    private static void mae(RenderLivingEvent.Pre<?, ?> e) {
        if (utsushiteiru || SHIZUMI.isEmpty()) return;
        int id = e.getEntity().getId();
        Fukasa f = SHIZUMI.get(id);
        if (f == null) return;
        float k = f.at(e.getPartialTick());
        if (Float.isNaN(k)) SHIZUMI.remove(id);
        else if (k >= NAI) e.setCanceled(true);
        else if (k != 0) {
            e.getPoseStack().pushPose();
            e.getPoseStack().translate(0, -k, 0);
            OSHITA.add(id);
        }
    }

    private static void ato(RenderLivingEvent.Post<?, ?> e) {
        if (!utsushiteiru && !OSHITA.isEmpty() && OSHITA.remove(e.getEntity().getId())) e.getPoseStack().popPose();
    }

    // ------------------------------------------------------------ 影

    /** 実体の今の姿。隠れている者も採れる */
    static FxCapture utsushi(Entity e, float partial) {
        boolean kakure = e.isInvisible();
        utsushiteiru = true;
        try {
            if (kakure) e.setInvisible(false);
            return FxCapture.entity(e, partial);
        } finally {
            if (kakure) e.setInvisible(true);
            utsushiteiru = false;
        }
    }

    /** 影の肌 */
    static FxStyle hada(FxCapture c) {
        return FxStyle.ghost(c.texture).ramp(SUMI).glow(0).bloom(0).lit(0).soft(0).solid(true).fresnel(0.30F, 0.3F);
    }

    /**
     * 姿を影として描く。
     * @param dir 影の伸びる向き @param len 背丈の何倍に伸びるか @param tatsu 0=地面の影 1=起き上がった影法師 @param kake 破れて消える具合 0..1
     */
    static void kage(FxDraw d, FxCapture c, Vec3 at, Vec3 dir, double len, float tatsu, float kake) {
        if (c.isEmpty()) return;
        float l = (float) (len * (1 - tatsu)), up = Math.max(0.004F, tatsu);
        d.at(at.add(0, 0.035, 0)).push();
        d.matrix().mul(new Matrix4f(1, 0, 0, 0, (float) dir.x * l, up, (float) dir.z * l, 0, 0, 0, 1, 0, 0, 0, 0, 1));
        d.captured(hada(c).erode(kake).bias(tatsu < 0.5F ? 0.25F : 0), c);
        d.pop();
    }

    // ------------------------------------------------------------ 地を走る影の帯

    /** 二点を結ぶ、地面に沿う道 */
    static final class Michi {
        final Vec3 base, f, r;
        final double len;
        private final double[] y;

        Michi(Level level, Vec3 base, Vec3 to) {
            this.base = base;
            Vec3 d = to.subtract(base).multiply(1, 0, 1);
            len = Math.max(0.1, d.length());
            f = d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
            r = new Vec3(-f.z, 0, f.x);
            y = new double[(int) (len * 2) + 6];
            double last = 0;
            for (int i = 0; i < y.length; i++) {
                last = takasa(level, base.add(f.scale(i * 0.5)).add(0, last, 0), base.y + last) - base.y;
                y[i] = last;
            }
        }

        double up(double s) {
            double q = Mth.clamp(s * 2, 0, y.length - 1.001);
            int i = (int) q;
            return Mth.lerp(q - i, y[i], y[i + 1]);
        }

        Vec3 at(double s, double lat) {
            return base.add(f.scale(s)).add(r.scale(lat)).add(0, up(s) + 0.04, 0);
        }
    }

    /** その場所の地面の高さ。無ければ other */
    static double takasa(Level level, Vec3 p, double other) {
        HitResult h = level.clip(new ClipContext(p.add(0, 1.6, 0), p.add(0, -4, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return h.getType() == HitResult.Type.MISS ? other : h.getLocation().y;
    }

    /** a から b までの影の帯。先は尖り、縁は水のように揺れる。haba=半分の幅 */
    static void obi(FxDraw d, Michi m, double a, double b, double haba, float t, FxStyle s) {
        if (b - a < 0.1) return;
        int rows = Mth.clamp((int) ((b - a) * 2.5), 2, 56);
        d.at(m.base).cloth(s, 4, rows, (u, v, n) -> {
            double q = a + (b - a) * v, tip = Math.min(1, (b - q) * 0.7 + 0.04), w = haba * (1 + 0.22 * Math.sin(q * 2.1 - t * 0.9)) * tip;
            double lat = (u - 0.5) * 2 * w + 0.14 * Math.sin(q * 0.9 + t * 0.35) * Math.min(1, q * 0.4) * Math.min(1, m.len - q);
            n.set((float) (m.f.x * q + m.r.x * lat), (float) (m.up(q) + 0.05), (float) (m.f.z * q + m.r.z * lat));
        });
    }

    /** 帯の肌。地面の凹凸に食い込まないよう少し手前へ出す */
    static FxStyle obiHada() {
        return FxStyle.tile("noise", "smoke").uvA(1, 3).scrollA(0, -0.03F).uvB(2, 2).calm(0.4F).ramp(SUMI).glow(0).bloom(0).lit(0).soft(0).edge(0.10F, 0).edgeSoft(0.03F).bias(0.15F);
    }

    // ------------------------------------------------------------ 影の水面

    /** 足元に開く黒い水面。開いて、波紋を立てて、閉じる */
    static void mizu(FxContext c, Vec3 at, float size, int start, int life) {
        FxStyle ike = FxStyle.sprite("ink_blot").ramp(SUMI).glow(0).lit(0), wa = FxStyle.ring(0.86F, 0.07F).ramp(HA).heat(0.72F).glow(0.1F).bloom(0.1F).soft(0);
        float muki = c.random.nextFloat() * 6;
        c.after(start, () -> {
            c.draw(life, (d, t, age) -> {
                float in = CoreCurve.back(age / 4), out = CoreCurve.smooth((age - life + 7) / 7), k = in * (1 - out);
                d.decal(ike, at, size * 1.55F * k * (1 + 0.03F * Mth.sin(age * 0.9F)), muki, 1.2F);
                for (int i = 0; i < 3; i++) {
                    float q = (age - i * 3.2F) / 11;
                    if (q > 0 && q < 1) d.decal(wa.alpha((1 - q) * (1 - out)).erode(q * 0.7F), at, size * (0.25F + 0.95F * CoreCurve.out(q)), 0, 1.2F);
                }
            });
            c.emit("ink_splash_3").ramp(SUMI).glow(0).at(at).ring(size * 0.6F, 0.4F).outward().lift(0.14F).speed(0.06F, 0.16F).gravity(0.03F).life(9, 16).size(0.25F, 0.7F).playSpeed().burst(7);
        });
    }

    /** 影が飛び散る雫 */
    static void shizuku(FxContext c, Vec3 at, Vec3 dir, float hirogari, float power, int n) {
        c.emit("ink_splash_2").ramp(SUMI).glow(0).at(at).dir(dir, hirogari).speed(power * 0.4F, power).gravity(0.035F).drag(0.95F).life(9, 17).size(0.25F, 0.8F).playSpeed().burst(Math.max(2, n / 3));
        c.emit("ink_blot").ramp(SUMI).glow(0).at(at).dir(dir, hirogari * 1.3F).speed(power * 0.5F, power * 1.2F).gravity(0.045F).life(10, 20).size(0.05F, 0.15F).sizeCurve(Curve.SHRINK).streak(1.1F).burst(n);
    }

    /** 通った跡（影の尾）。前へ進むと細く引かれて、古い方から消える */
    static final class Ato {
        private final ArrayDeque<Vec3> pos = new ArrayDeque<>();
        private final int max;

        Ato(int max) {
            this.max = max;
        }

        void add(Vec3 p) {
            pos.addFirst(p);
            while (pos.size() > max) pos.removeLast();
        }

        void draw(FxDraw d, Vec3 now, float haba, float partial, FxStyle s) {
            int n = pos.size();
            if (n < 2) return;
            Vec3[] p = pos.toArray(new Vec3[0]);
            p[0] = now;
            if (p[0].distanceToSqr(p[n - 1]) < 0.04) return;
            d.at(now).cloth(s, 4, n - 1, (u, v, o) -> {
                int i = Math.min(n - 1, Math.round(v * (n - 1)));
                Vec3 a = p[Math.max(0, i - 1)], b = p[Math.min(n - 1, i + 1)], t = a.subtract(b).multiply(1, 0, 1), w = t.lengthSqr() < 1e-5 ? Vec3.ZERO : new Vec3(-t.z, 0, t.x).normalize().scale((u - 0.5) * 2 * haba * (1 - (double) i / n));
                Vec3 q = p[i].add(w).subtract(now);
                o.set((float) q.x, (float) q.y + 0.04F, (float) q.z);
            });
        }
    }

    static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }
}
