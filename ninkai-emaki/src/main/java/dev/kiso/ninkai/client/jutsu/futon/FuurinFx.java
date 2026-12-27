package dev.kiso.ninkai.client.jutsu.futon;

import static dev.kiso.ninkai.jutsu.pack.futon.Fuurin.*;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/**
 * 風遁・風鈴の見た目。
 * 題: 江戸の硝子風鈴。金魚・朝顔・花火の絵が裏から透け、後ろの景色が丸く曲がって映る。
 * 流れ: 指から放った糸が宙に結び目を作り、風鈴がことんと下がる → 風に揺れて待つ → 鳴って音の輪が広がり、短冊が帯のように伸びて斬る → 糸が切れ、硝子がほどけ、短冊が舞い落ちる
 * 見せ場: 三つの短冊が、三つの音と一緒に敵へ走るところ
 */
final class FuurinFx {
    private static final Map<Integer, Suzu> IMA = new HashMap<>();
    private static final int[] IRO = {0xD8402C, 0x2A56B4, 0x2E8A54};
    /** 硝子の色 */
    private static final FxRamp GARASU = FxRamp.stops(0F, 0x24474E, 0.3F, 0x6FA3A6, 0.6F, 0xC2E2DE, 0.85F, 0xF2FCF8, 1F, 0xFFFFFF);
    private static final FxRamp KAMI = FxRamp.stops(0F, 0x7C7260, 0.35F, 0xCFC4A8, 0.7F, 0xF5EDD8, 1F, 0xFFFDF4);
    private static final KazeGl.Mesh KARA = new KazeGl.Mesh(false), TANZAKU = new KazeGl.Mesh(false);
    private static final float R = 0.36F;

    private FuurinFx() {}

    static void register() {
        FxRegistry.register("futon/fuurin/tsuru", FuurinFx::tsuru);
        FxRegistry.registerEntity("futon/fuurin/suzu", (JutsuZone e) -> new Suzu(e));
        FxRegistry.register("futon/fuurin/naru", c -> {
            Suzu s = c.entity() == null ? null : IMA.get(c.entity().getId());
            if (s != null) s.naru(c.targetEntity(), c.target);
        });
        FxRegistry.register("futon/fuurin/kiru", FuurinFx::kiru);
    }

    private static FxRamp iro(int no) {
        return FxRamp.stops(0F, FxRamp.mix(IRO[no], 0x0C1014, 0.6F), 0.35F, IRO[no], 0.65F, FxRamp.mix(IRO[no], 0xFFF6E0, 0.55F), 1F, 0xFFFDF4);
    }

    /** 指先から糸が走り、宙で小さな結び目になる */
    private static void tsuru(FxContext c) {
        Vec3 hand = (c.entity() == null ? c.pos : c.entity().position()).add(c.dir.multiply(1, 0, 1).normalize().scale(0.55)).add(0, 1.75, 0), hook = c.target.add(0, 0.38, 0);
        FxStyle s = Kaze.brush(KAMI, 1.2F, 1, -0.05F);
        c.draw(13, (d, t, age) -> {
            float head = CoreCurve.out((age + 0.5F) / TSURU), tail = CoreCurve.smooth((age - 4) / 8F);
            FxPath p = new FxPath();
            for (int i = 0; i <= 22; i++) {
                float u = Mth.lerp(i / 22F, tail, Math.max(tail + 0.01F, head)), k = Mth.clamp((u - 0.72F) / 0.28F, 0, 1), a = k * 9.5F;
                Vec3 q = hand.lerp(hook, Math.min(1, u / 0.80F)).add(0, 0.35 * Mth.sin(Mth.PI * Math.min(1, u / 0.8F)), 0);
                p.add(q.add(Mth.sin(a) * 0.20 * k * (1.2 - k), Mth.cos(a) * 0.20 * k * (1.2 - k) - 0.03, 0), 0.030F + 0.03F * k);
            }
            d.ribbon(s, p);
        });
        double g = Targets.groundY(c.level, c.target.x, c.target.y, c.target.z, 1, 8);
        if (Double.isNaN(g)) return;
        // 聞こえる範囲を、地に一度だけ描く
        Vec3 at = new Vec3(c.target.x, g, c.target.z);
        FxGround ground = c.ground(KIKU + 2);
        FxStyle wa = FxStyle.tile("fude", "noise").uvA(7, 1).uvB(9, 1).ramp(GARASU).glow(0.02F).lit(0.7F).edge(0, 0.4F).edgeSoft(0.12F);
        c.draw(TSURU, 26, (d, t, age) -> {
            float r = KIKU * CoreCurve.out(age / 12F);
            d.groundRing(wa.alpha(0.55F).erode(0.35F + 0.65F * CoreCurve.smooth((t - 0.35F) / 0.65F)), at, r - 0.16F, r, 0.05F, ground);
        });
    }

    /** 短冊の刃が抜けた跡 */
    private static void kiru(FxContext c) {
        int no = Math.round(c.param(0, 0));
        FxStyle s = Kaze.brush(iro(no), 1.8F, 1, 0.03F).edge(0.02F, 0.14F).heat(1.2F).bias(0.4F);
        float tilt = new float[] {35, -40, 88}[no];
        c.draw(9, (d, t, age) -> Kaze.crescent(d.at(c.pos.subtract(c.dir.scale(0.75))).face(c.dir).rotZ(tilt), s.erode(0.05F + 0.95F * CoreCurve.smooth((t - 0.3F) / 0.7F)), 1.05F + 0.15F * t, 0.40F, -78, -78 + 156 * CoreCurve.out((age + 1) / 3F)));
        c.draw(6, (d, t, age) -> d.warpRing(c.pos, 1.8F, t, 0.3F, 0.6F * (1 - t)));
        c.emit("petal_2").ramp(KAMI).lit(1).at(c.pos).sphere(0.25F).dir(c.dir, 50).speed(0.08F, 0.22F).drag(0.90F).gravity(0.008F).turbulence(0.015F, 0.4F).life(16, 30).size(0.05F, 0.10F).tumble().randomStart().alpha(Curve.HOLD_FADE).burst(8);
    }

    private static final class Suzu extends BodyFx<JutsuZone> {
        private final int no = Mth.clamp(Math.round(e.fxParam()), 0, 2);
        private final float phase = (e.seed() & 1023) * 0.1F;
        private final float[] se = new float[64], ito = new float[16];
        private final FxStyle oto = Kaze.ring(iro(no), 6, 0.05F);
        private int hit = -1000, gone = -1;
        private Entity foe;
        private Vec3 aim = Vec3.ZERO;
        /** いまの傾き（二軸）と、鳴る向き */
        private float swayX, swayZ, pushX, pushZ;

        Suzu(JutsuZone e) {
            super(e);
            IMA.put(e.getId(), this);
            if (KazeGl.usable()) {
                KazeGl.add(this::ito);
                KazeGl.addClear(this::kara);
            }
        }

        void naru(Entity t, Vec3 at) {
            hit = age;
            foe = t;
            aim = at;
            Vec3 d = at.subtract(e.position()).multiply(1, 0, 1);
            double l = Math.max(0.1, d.length());
            pushX = (float) (d.x / l);
            pushZ = (float) (d.z / l);
            // 音の輪。糸のように細く、水平に三つ、間をおいて広がる
            for (int i = 0; i < 3; i++) c.draw(i * 3, 13, (g, u, a) -> Kaze.torus(g.at(e.position().add(0, -0.45, 0)), oto.erode(0.22F + 0.78F * CoreCurve.smooth((u - 0.10F) / 0.90F)), 0.42F + 2.3F * CoreCurve.out(u), 0.030F * (1 - 0.6F * u), 44, 0.10F, a));
        }

        @Override
        protected void update() {
            if (!e.ending() || gone >= 0) return;
            gone = age;
            // 糸が切れて硝子がほどける
            Vec3 at = e.position().add(0, -0.36, 0);
            c.emit("ice_shard").ramp(GARASU).lit(0.9F).glow(0.05F).at(at).sphere(0.28F).outward().speed(0.05F, 0.16F).gravity(0.030F).drag(0.96F).life(16, 28).size(0.06F, 0.13F).tumble().randomStart().burst(18);
        }

        /** 吊り糸の結び目は動かず、その下が振り子になる。k は遅れ（下の物ほど遅い） */
        private void fureru(float t, float lag) {
            float a = t - lag, b = a - hit, z = b < 0 || b > 70 ? 0 : 0.42F * (float) Math.exp(-b * 0.055F) * Mth.sin(b * 0.95F);
            swayX = 0.07F * Mth.sin(a * 0.061F + phase) + 0.03F * Mth.sin(a * 0.17F) + z * pushX;
            swayZ = 0.06F * Mth.cos(a * 0.053F + phase * 1.7F) + z * pushZ;
        }

        private Vec3 at(float t, float lag, double down) {
            fureru(t, lag);
            return new Vec3(Mth.sin(swayX) * down, 0.38 - down * Mth.cos(swayX) * Mth.cos(swayZ) + otosu(t), Mth.sin(swayZ) * down);
        }

        /** 下がってくる時の、ことんという弾み */
        private static float otosu(float t) {
            return 0.55F * (1 - CoreCurve.back(Math.min(1, t / 9)));
        }

        private int light() {
            return LevelRenderer.getLightColor(c.level, BlockPos.containing(e.position().add(0, -0.3, 0)));
        }

        /** 糸・舌・短冊 */
        private boolean ito(KazeGl.Frame fr) {
            if (e.isRemoved()) {
                IMA.remove(e.getId(), this);
                return false;
            }
            FxShader g = KazeGl.shader("futon_tanzaku", "futon_tanzaku");
            if (g == null) return true;
            if (TANZAKU.n == 0) {
                for (int i = 0; i < 40; i++) for (int k = 0; k < 4; k++) for (int q = 0; q < 4; q++) {
                    float v = (i + (q >= 2 ? 1 : 0)) / 40F, u = (k + (q == 1 || q == 2 ? 1 : 0)) / 4F;
                    TANZAKU.vertex(u * 2 - 1, v, 0, 0, 0, 0, u, v, 0, 0);
                }
                for (int s = 0; s < 3; s++) for (int k = 0; k < 5; k++) for (int q = 0; q < 4; q++) TANZAKU.vertex((k + (q == 1 || q == 2 ? 1 : 0)) * Mth.TWO_PI / 5, q >= 2 ? 1 : 0, 0, s, 0, 0, 0, 0, 1, 0);
                for (int i = 0; i < 10; i++) for (int k = 0; k < 6; k++) for (int q = 0; q < 4; q++) {
                    float a = (i + (q == 1 || q == 2 ? 1 : 0)) * Mth.TWO_PI / 10, b = ((k + (q >= 2 ? 1 : 0)) / 6F - 0.5F) * Mth.PI;
                    TANZAKU.vertex(Mth.cos(a) * Mth.cos(b), Mth.sin(b), Mth.sin(a) * Mth.cos(b), 0, 0, 0, 0, 0, 2, 0);
                }
                TANZAKU.upload(true);
            }
            float t = age + fr.partial, b = t - hit, end = e.ending() ? 1 - e.fade(fr.partial) : 0;
            Vec3 o = e.position(), hole = at(t, 1.6F, 1.18).subtract(0, end * end * 2.2, 0);
            put(ito, 0, new Vec3(0, 0.38, 0), 0);
            put(ito, 1, at(t, 0, 0.40), 0);
            put(ito, 2, at(t, 1.0F, 0.98), 0);
            put(ito, 3, hole, 0);
            // 伸びて、斬って、するすると戻る
            float ext = b < 0 || b > 17 ? 0 : b < KIRU ? (float) Math.pow(b / KIRU, 1.6) : b < KIRU + 2.5F ? 1 : 1 - CoreCurve.smooth((b - KIRU - 2.5F) / 9.5F);
            if (foe != null && foe.isAlive() && b < KIRU + 1) aim = foe.getPosition(fr.partial).add(0, foe.getBbHeight() * 0.55, 0);
            Vec3 way = aim.subtract(o).subtract(hole), over = hole.add(way).add(way.normalize().scale(0.55)), low = hole.add(way.scale(0.35)).add(0, -0.55 - 0.10 * way.length(), 0);
            float blend = CoreCurve.smooth(ext * 4), kaze = t * 0.11F + phase;
            for (int i = 0; i < 16; i++) {
                float u = i / 15F, w = u * ext;
                Vec3 yasumu = hole.add(0.24 * u * u * (0.7 + 0.5 * Mth.sin(kaze)) + 0.05 * u * Mth.sin(t * 0.34F - u * 5), -0.92 * u * (1 - 0.07 * u), 0.14 * u * u * Mth.sin(kaze * 0.8F + 1) + 0.04 * u * Mth.cos(t * 0.29F - u * 4));
                Vec3 hashiru = hole.scale((1 - w) * (1 - w)).add(low.scale(2 * w * (1 - w))).add(over.scale(w * w)).add(0, 0.16 * Mth.sin(u * 9 - b * 1.4F) * Math.min(1, u * 3) * (1 - ext * 0.6), 0);
                put(se, i, yasumu.lerp(hashiru, blend), Mth.lerp(blend, 0.5F * Mth.sin(t * 0.07F + phase) + 0.7F * u * Mth.sin(t * 0.13F), 1.2F * Mth.sin(u * 4 - b * 0.9F) * (1 - ext) + 0.5F));
            }
            int l = light();
            fr.use(g, o);
            KazeGl.array(0, KazeGl.sheet("textures/jutsu/fuurin/fuurin.png", 3, 6));
            g.set("E", 0).setArray4("Se", se).setArray4("Ito", ito).set("Haba", 0.115F * CoreCurve.back((t - 2) / 6) + 0.06F * ext, CoreCurve.smooth(ext * 2.5F), ext, 0F).set("LightOne", (float) (l >> 4 & 15), (float) (l >> 20 & 15)).set("SunDir", 0.42F, 0.80F, 0.43F)
                .set("Kami", 3F + no, ext, end, (float) FxShared.tileLayer("noise")).set("Iro", (IRO[no] >> 16 & 255) / 255F, (IRO[no] >> 8 & 255) / 255F, (IRO[no] & 255) / 255F);
            TANZAKU.draw();
            return true;
        }

        private static void put(float[] a, int i, Vec3 p, float w) {
            a[i * 4] = (float) p.x;
            a[i * 4 + 1] = (float) p.y;
            a[i * 4 + 2] = (float) p.z;
            a[i * 4 + 3] = w;
        }

        /** 硝子の殻。後ろの景色を写して曲げる */
        private boolean kara(KazeGl.Frame fr) {
            if (e.isRemoved()) return false;
            float t = age + fr.partial, b = t - hit;
            // 終わりの二拍はひびだけ見せて、砕けて消える
            if (gone >= 0 && age > gone + 1) return true;
            FxShader g = KazeGl.shader("futon_fuurin", "futon_fuurin");
            if (g == null) return true;
            if (KARA.n == 0) {
                float open = (float) Math.acos(-0.74);
                for (int i = 0; i < 36; i++) for (int k = 0; k < 18; k++) for (int q = 0; q < 4; q++) {
                    float a = (i + (q == 1 || q == 2 ? 1 : 0)) * Mth.TWO_PI / 36, p = (k + (q >= 2 ? 1 : 0)) / 18F * open;
                    KARA.vertex(Mth.cos(a) * Mth.sin(p), Mth.cos(p), Mth.sin(a) * Mth.sin(p), 0, 1, 0, 0, 0, 0, 0);
                }
                KARA.upload(true);
            }
            Vec3 o = e.position();
            fureru(t, 0);
            float r = R * CoreCurve.back(t / 7);
            // 結び目を軸に傾く。てっぺんは糸の先
            Matrix4f m = new Matrix4f().translate(0, 0.38F + otosu(t), 0).rotateZ(swayX).rotateX(-swayZ).translate(0, -0.40F - r * 0.94F, 0).rotateY(phase + 0.22F * Mth.sin(t * 0.045F)).scale(r, r * 0.94F, r);
            Vector3f me = new Matrix4f(m).invert().transformPosition(new Vector3f((float) (fr.cam.x - o.x), (float) (fr.cam.y - o.y), (float) (fr.cam.z - o.z)));
            int scene = KazeGl.scene(), l = light();
            fr.use(g, o);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, scene);
            KazeGl.array(2, KazeGl.sheet("textures/jutsu/fuurin/fuurin.png", 3, 6));
            float nari = b < 0 || b > 40 ? 0 : (float) Math.exp(-b * 0.10F);
            g.set("Scene", 0).set("E", 2).set("Muki", m).set("Me", me.x, me.y, me.z).set("LightOne", (float) (l >> 4 & 15), (float) (l >> 20 & 15)).set("SunDir", 0.42F, 0.80F, 0.43F).set("Nari", (float) no, nari, b, gone >= 0 ? 1F : 0F);
            KARA.draw();
            return true;
        }
    }
}
