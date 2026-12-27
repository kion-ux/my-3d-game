package dev.kiso.ninkai.client.jutsu.futon;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.combat.melee.Bosom;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

import static dev.kiso.ninkai.jutsu.pack.futon.Shinkuuken.*;

/**
 * 風遁・真空圏の見た目。
 * 題: 音の無い場所。小さな鈴が揺れているのに、鳴らない。
 * 流れ: 赤い紐の鈴が一つ。鳴った音の輪が、野の一点へ吸われて消える → 空気の抜けた暗い球が開き、景色を曲げ、草も土も敵も吸い寄せて三度締まる
 * → 何の音もしない。振り切れた鈴が、鳴らないまま止まる → 白い球が弾ける → 風が戻り、いまさら鈴が一度だけ鳴る
 * 見せ場: 無音。大きな術と違い、狭く、静かで、息が詰まる
 */
final class ShinkuukenFx {
    /** 風が戻って、鈴が鳴る */
    private static final int NARU = HAJIKE + 17, OWARI = HAJIKE + 31;
    private static final SkyTone YORU = SkyTone.of(0x0A0D18, 0x262C42, 0x9AA3B4).cloud(0.55F, 0x141826, 0x6A7288).streak(0x8C95AC, 0.20F).glow(0xC8D2E6, 0.30F).land(0xA8B2CC, 0.55F, 0.20F).dim(0.42F).haze(0.10F);
    private static final Kage SHIRO = Kage.of(0xF7F8FA, 0x10131C, 0xFFFFFF, 2).then(0x10131C, 0xF7F8FA, 0xFFFFFF, 1);
    private static final FxRamp GIN = FxRamp.stops(0F, 0x3A4254, 0.35F, 0x8B97AC, 0.65F, 0xD6DEEA, 1F, 0xFFFFFF);
    private static final FxStyle KIN = FxStyle.texture(NkId.of("textures/jutsu/washi/suzu.png")).solid(true).soft(0).lit(0.20F).front();

    private ShinkuukenFx() {}

    static void register() {
        FxRegistry.register("futon/shinkuuken/suzu", ShinkuukenFx::suzu);
        FxRegistry.register("futon/shinkuuken/hajike", ShinkuukenFx::hajike);
    }

    private static float hash(int n) {
        return Mth.frac(Mth.sin(n * 12.9898F) * 43758.547F);
    }

    /** 0..1 の跳ね。締まる一瞬 */
    private static float beat(float t, int at) {
        return t < at ? 0 : 1 - (float) Math.exp(-(t - at) * 0.9F) * Mth.cos((t - at) * 1.1F);
    }

    /** 球の半径（倍率）。開いて、三度締まり、弾ける前に針の先ほどまで縮む */
    static float size(float t) {
        float k = CoreCurve.back(t / HIRAKU) - 0.15F * beat(t, SHIME1) - 0.16F * beat(t, SHIME2) - 0.17F * beat(t, SHIME3);
        return Math.max(0.02F, k * (1 - 0.90F * CoreCurve.in((t - HAJIKE + 4) / 3.6F)));
    }

    // ------------------------------------------------------------ 紐の鈴

    /** 手から下げた鈴。一人称と三人称で同じ形を使う */
    private static final class Suzu {
        private static final float R = 0.125F, HIMO = 0.34F;
        private float[] v = new float[24 * 640];
        private int n;
        private final Vector3f sun = new Vector3f(), half = new Vector3f(), p = new Vector3f(), m = new Vector3f();
        private Matrix4f at;

        /** 面の色は「明るさ→金の階段」で選ぶ。row 0=金 1=赤い紐 2=鳴り口の闇 */
        private void corner(float x, float y, float z, float nx, float ny, float nz, int row, float ao) {
            at.transformPosition(p.set(x, y, z));
            at.transformDirection(m.set(nx, ny, nz)).normalize();
            float nl = m.dot(sun), sp = Math.max(0, m.dot(half)), k = 0.20F + 0.34F * CoreCurve.clamp(0.5F + nl * 0.8F) + 0.16F * Math.max(0, m.y) + 0.42F * CoreCurve.smooth((sp - 0.90F) / 0.08F);
            if (n + 6 > v.length) v = Arrays.copyOf(v, v.length * 2);
            v[n] = p.x;
            v[n + 1] = p.y;
            v[n + 2] = p.z;
            v[n + 3] = Mth.clamp(k * ao, 0.02F, 0.98F);
            v[n + 4] = (row + 0.5F) / 4;
            v[n + 5] = 1;
            n += 6;
        }

        private void band(float y0, float r0, float y1, float r1, int row, boolean slit) {
            int seg = 28;
            float l = Mth.sqrt((r1 - r0) * (r1 - r0) + (y1 - y0) * (y1 - y0)) + 1e-6F, ny = (r0 - r1) / l, nr = (y1 - y0) / l;
            for (int i = 0; i < seg; i++) {
                float a = i * Mth.TWO_PI / seg, b = (i + 1) * Mth.TWO_PI / seg, mid = (a + b) / 2;
                // 下半分を横切る一文字の鳴り口
                int w = slit && Math.abs(Mth.sin(mid)) * (r0 + r1) / 2 < R * 0.17F ? 2 : row;
                float ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b);
                boolean ball = row == 0;
                for (int q = 0; q < 4; q++) {
                    float c = q == 0 || q == 3 ? ca : cb, s = q == 0 || q == 3 ? sa : sb, r = q < 2 ? r0 : r1, y = q < 2 ? y0 : y1;
                    float k = ball ? 1 / R : 0;
                    corner(c * r, y, s * r, ball ? c * r * k : c * nr, ball ? y * k : ny, ball ? s * r * k : s * nr, w, w == 2 ? 0.2F : 1);
                }
            }
        }

        /** base: 手の下（紐の付け根）。lean=紐の傾き（前へ、右へ） */
        void draw(FxDraw d, Matrix4f base, float fore, float side, float spin, Vector3f light, Vector3f eye) {
            n = 0;
            sun.set(light).normalize();
            Matrix4f hang = new Matrix4f(base).rotateX(-fore).rotateZ(side);
            Vector3f c = hang.transformPosition(new Vector3f(0, -HIMO - R, 0));
            half.set(eye).sub(c).normalize().add(sun).normalize();
            // 紐。撚りが見えるよう、節ごとに太さを変える
            at = hang;
            for (int i = 0; i < 9; i++) {
                float y = 0.06F - (HIMO + 0.02F) * i / 8, q = y - (HIMO + 0.02F) / 8, r = 0.011F + 0.004F * (i % 2);
                tube(y, q, r);
            }
            at = new Matrix4f(hang).translate(0, -HIMO - R, 0).rotateY(spin);
            for (int i = 0; i < 10; i++) {
                float a = (i / 10F - 0.5F) * Mth.PI, b = ((i + 1) / 10F - 0.5F) * Mth.PI;
                band(Mth.sin(a) * R, Mth.cos(a) * R, Mth.sin(b) * R, Mth.cos(b) * R, 0, i < 5);
            }
            // 胴の帯と、釣り手の環
            band(-0.012F, R * 1.02F, -0.012F, R * 1.13F, 3, false);
            band(-0.012F, R * 1.13F, 0.012F, R * 1.13F, 3, false);
            band(0.012F, R * 1.13F, 0.012F, R * 1.02F, 3, false);
            band(R * 0.95F, R * 0.30F, R * 1.22F, R * 0.20F, 3, false);
            band(R * 1.22F, R * 0.20F, R * 1.24F, 0.004F, 3, false);
            // 結び目の房
            at = new Matrix4f(hang).translate(0, -HIMO + R * 0.36F, 0);
            for (int i = 0; i < 4; i++) {
                at.rotateY(Mth.HALF_PI);
                Matrix4f keep = at;
                at = new Matrix4f(at).rotateX(0.55F + fore * 0.5F);
                tube(0, -0.10F, 0.012F);
                at = keep;
            }
            d.mesh(KIN, v.length == n ? v : Arrays.copyOf(v, n));
        }

        private void tube(float y0, float y1, float r) {
            for (int i = 0; i < 5; i++) {
                float a = i * Mth.TWO_PI / 5, b = (i + 1) * Mth.TWO_PI / 5, ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b);
                corner(ca * r, y0, sa * r, ca, 0, sa, 1, 1);
                corner(cb * r, y0, sb * r, cb, 0, sb, 1, 1);
                corner(cb * r, y1, sb * r, cb, 0, sb, 1, 1);
                corner(ca * r, y1, sa * r, ca, 0, sa, 1, 1);
            }
        }
    }

    /** 鈴の揺れ。球の方へ引かれ、締まるたびに振れ、音の尽きた所で凍り、風が戻って跳ね返る */
    private static float fore(float t) {
        float pull = 0.18F * CoreCurve.smooth(t / 8) + 0.20F * beat(t, SHIME1) + 0.22F * beat(t, SHIME2) + 0.24F * beat(t, SHIME3), wild = 0.10F + 0.012F * Math.min(t, SHIZUKA);
        if (t < SHIZUKA) return pull + wild * Mth.sin(t * 0.62F);
        float held = pull + wild * Mth.sin(SHIZUKA * 0.62F);
        if (t < HAJIKE) return held;
        float a = t - HAJIKE;
        return Mth.lerp(CoreCurve.out(a / 3), held, 0) - 1.25F * (float) Math.exp(-a * 0.085F) * Mth.sin(a * 0.46F);
    }

    private static float side(float t) {
        float a = Math.min(t, SHIZUKA), k = 0.16F * Mth.sin(a * 0.41F + 1);
        return t < HAJIKE ? k : k * (float) Math.exp(-(t - HAJIKE) * 0.1F) + 0.30F * (float) Math.exp(-(t - HAJIKE) * 0.07F) * Mth.sin((t - HAJIKE) * 0.39F);
    }

    // ------------------------------------------------------------ 空気の無い球

    private static final class Tama implements KazeGl.Scene {
        private final long from = FxEngine.ticks();
        private final KazeGl.Mesh box = new KazeGl.Mesh(false);
        private final Vec3 core;
        private final float s, yaw;
        private final Entity owner;

        Tama(FxContext c, Vec3 core, float s) {
            this.core = core;
            this.s = s;
            owner = c.entity();
            yaw = (float) Math.atan2(c.dir.x, c.dir.z);
            for (int f = 0; f < 6; f++) for (int q = 0; q < 4; q++) {
                int ax = f / 2;
                float[] p = new float[3], n = new float[3];
                p[ax] = f % 2 == 0 ? 0.5F : -0.5F;
                n[ax] = 1;
                p[(ax + 1) % 3] = q == 1 || q == 2 ? 0.5F : -0.5F;
                p[(ax + 2) % 3] = q >= 2 ? 0.5F : -0.5F;
                box.vertex(p[0], p[1], p[2], n[0], n[1], n[2], 0, 0, 0, 1);
            }
        }

        @Override
        public boolean draw(KazeGl.Frame f) {
            float t = f.age(from);
            if (t > HAJIKE + 1 || owner == null || !owner.isAlive()) return false;
            FxShader g = KazeGl.shader("futon_suzu", "futon_suzu");
            if (g == null) return false;
            int copy = KazeGl.scene();
            f.use(g, core);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, copy);
            // 締まるたびに傾きが揺れ、鳴り口が術者の方を向いていく
            float spin = yaw + 0.5F + 0.010F * t, tip = 0.16F * Mth.sin(t * 0.23F) + 0.10F * (beat(t, SHIME1) - beat(t, SHIME2) + beat(t, SHIME3));
            Matrix4f m = new Matrix4f().rotateY(spin).rotateX(0.24F + tip).rotateZ(0.12F * Mth.sin(t * 0.31F));
            Vector3f up = m.transformDirection(new Vector3f(0, 1, 0)), front = m.transformDirection(new Vector3f(1, 0, 0));
            float in = CoreCurve.smooth(t / HIRAKU), leak = CoreCurve.in((t - SHIME3) / (HAJIKE - SHIME3 - 2F));
            float day = Math.max(0.55F, 1 - 0.45F * (f.fogColor[0] + f.fogColor[1] + f.fogColor[2] < 0.6F ? 1 : 0)), r = TAMA * s * size(t);
            g.set("Scene", 0).set("NoiseLayer", (float) FxShared.tileLayer("fude")).set("Reach", r * 1.46F).set("Radius", r)
                .set("Up", up.x, up.y, up.z).set("Front", front.x, front.y, front.z)
                .set("Mood", 0.62F * in + 0.12F * beat(t, SHIME2) + 0.12F * beat(t, SHIME3), 0.62F * in + 0.18F * beat(t, SHIME1) + 0.2F * beat(t, SHIME3), in, leak)
                .set("Open", in, 0, CoreCurve.in((t - HAJIKE + 3) / 3), day);
            box.upload(false);
            box.draw();
            return true;
        }

        @Override
        public void close() {
            box.delete();
        }
    }

    // ------------------------------------------------------------ 場面

    private static void suzu(FxContext c) {
        Vec3 core = c.target, f = core.subtract(c.pos).multiply(1, 0, 1).normalize();
        float s = c.scale;
        Entity e = c.entity();
        if (KazeGl.usable()) KazeGl.addClear(new Tama(c, core, s));
        Stage.sky(core, 70, YORU, 9, HAJIKE + 3, 34).glowAt(core);
        if (e instanceof LivingEntity l) Bosom.keep(l, OWARI);
        air(c, core, s);
        FxRamp dust = c.dustRamp(core.add(0, -TAMA * 0.7F * s, 0));
        Vec3 foot = core.add(0, -TAMA * 0.7F * s, 0);
        c.every(HAJIKE - 18, i -> {
            // 土も草も、球の表まで来て消える
            if (i % 2 == 0) Kaze.dust(c, dust, 0.26F).at(foot.add(0, 0.2, 0)).ring(6 * s, 2).attract(() -> core, 0.09F, TAMA * s * size(i) * 0.95F).drag(0.95F).life(12, 17).burst(2);
            c.emit("kusa").ramp(Kaze.leafy(c, foot)).matte().at(foot.add(0, 0.4, 0)).ring(9 * s, 4).attract(() -> core, 0.10F, TAMA * s * size(i) * 0.95F).drag(0.94F).life(12, 18).size(0.07F, 0.14F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(3);
        });
        for (int at : new int[]{SHIME1, SHIME2, SHIME3}) c.after(at, () -> {
            float r = TAMA * s;
            c.draw(7, (d, t, age) -> d.warpRing(core, r * (3.4F - 2.4F * t), 0.86F, 0.12F, 0.9F * Mth.sin(t * Mth.PI)));
            FxScreen.shake(0.16F + 0.05F * (at / 10), 5, core, 26);
            c.debris(foot.add(0, 0.2, 0), Kaze.UP, 50, 0.35F, 8, 0.24F);
        });
        // 鈴。rest=揺れていない時の鈴の場所（カメラが見る）
        Vec3[] rest = {c.pos.add(0, 1, 0)};
        if (e != null) {
            Suzu bell = new Suzu();
            FxAnchor hand = c.bone("hand_r");
            FxPose pose = new FxPose();
            rest[0] = c.pos.add(f.scale(0.86)).add(0, 1.05, 0);
            c.draw(-1, OWARI + 8, (d, u, age) -> {
                float t = age;
                if (!hand.resolve(d.partial(), pose)) return;
                float grow = CoreCurve.back(t / 4) * (1 - CoreCurve.smooth((t - OWARI - 3) / 5));
                if (grow < 0.02F) return;
                Vec3 p = pose.pos();
                if (!pose.view) rest[0] = rest[0].lerp(p.add(0, -0.46, 0), 0.25);
                if (pose.view) bell.draw(d.anchor(pose).at(p), new Matrix4f().translate(0, -0.03F, -0.02F).scale(grow * 0.92F), -fore(t), side(t), 0.5F + t * 0.05F, new Vector3f(-0.5F, 0.7F, 0.6F), new Vector3f((float) -p.x, (float) -p.y, (float) -p.z));
                else {
                    float yaw = (float) Math.atan2(f.x, f.z);
                    Vec3 q = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(p);
                    bell.draw(d.at(p), new Matrix4f().rotateY(yaw).translate(0, -0.05F, 0).scale(grow * 1.08F), fore(t), side(t), 0.5F + t * 0.05F, new Vector3f(-0.4F, 0.8F, 0.3F).rotateY(yaw + 2.6F), new Vector3f((float) q.x, (float) q.y, (float) q.z));
                }
            });
            oto(c, e, f, core);
        }
        c.after(NARU, () -> {
            if (e != null) NkSounds.play(c.level, e.position().add(0, 1.4, 0), "futon.shinkuuken.suzu", 1.6F, 1F);
        });
        if (c.mine()) {
            Stage.quiet(OWARI);
            FxScreen.vignette(0x04060C, 0.55F, SHIZUKA, 10);
            c.after(SHIZUKA - 1, () -> Stage.hush(8));
            c.after(HAJIKE - 4, () -> Sakuga.hold(3, 0.05F));
            c.after(HAJIKE, () -> Stage.kage(SHIRO, () -> core));
        }
        if (e instanceof LivingEntity l) cuts(l, core, f, rest);
    }

    /** 鳴ったはずの音の輪。広がりかけて、球の方へ細長く引き伸ばされ、消える */
    private static void oto(FxContext c, Entity e, Vec3 f, Vec3 core) {
        Vec3 right = new Vec3(-f.z, 0, f.x);
        FxPath path = new FxPath();
        FxStyle line = Kaze.brush(GIN, 3, 0.9F, 0.02F).glow(0.5F);
        for (int k = 0; k < 5; k++) {
            int no = k;
            c.after(2 + 5 * k, () -> c.draw(9 - no, (d, t, age) -> {
                boolean own = FxAnchor.firstPerson(e);
                Vec3 o = e.getPosition(d.partial()).add(0, own ? 1.36 : 1.02, 0).add(f.scale(own ? 1.9 : 0.86)).add(right.scale(own ? 0.62 : 0.21)), way = core.subtract(o).normalize();
                float r = (0.18F + 0.55F * CoreCurve.out(t * 1.6F)) * (1 - 0.75F * CoreCurve.in((t - 0.35F) / 0.65F)), far = 7 * CoreCurve.in((t - 0.12F) / 0.88F);
                path.clear();
                for (int i = 0; i <= 28; i++) {
                    float a = i * Mth.TWO_PI / 28, up = Mth.sin(a), side = Mth.cos(a), late = 0.5F + 0.5F * Mth.sin(a * 2 + no);
                    Vec3 q = o.add(way.scale(far * (0.7F + 0.6F * late))).add(right.scale(side * r)).add(0, up * r, 0);
                    path.add(q.x, q.y, q.z, 0.020F + 0.012F * late, 1);
                }
                d.ribbon(line.alpha((0.9F - 0.14F * no) * (1 - t * t)).erode(0.10F + 0.75F * t), path);
            }));
        }
    }

    /** 球へ落ちていく空気の筋 */
    private static void air(FxContext c, Vec3 core, float s) {
        FxPath path = new FxPath();
        FxStyle a = Kaze.brush(GIN, 1.6F, 0.8F, 0.05F);
        c.draw(4, HAJIKE - 9, (d, u, age) -> {
            for (int i = 0; i < 46; i++) {
                float life = 7 + 4 * hash(i * 3), t0 = age + life * hash(i * 7), q = Mth.frac(t0 / life);
                int turn = (int) (t0 / life), seed = i * 31 + turn * 17;
                if (t0 - age < 0 || age < 2) continue;
                float yaw = hash(seed) * 6.283F, pitch = -0.25F + 1.35F * hash(seed + 5), R = TAMA * s * size(age);
                float head = Mth.lerp(CoreCurve.in(q), SUU * s * 0.85F, R * 0.98F), tail = Math.min(SUU * s, head + 1 + 4.5F * q * (1 - 0.4F * q));
                path.clear();
                for (int k = 0; k <= 10; k++) {
                    float w = k / 10F, r = Mth.lerp(w, tail, head), an = yaw + 1.5F * (float) Math.log(r / R + 0.4F), pp = pitch * Mth.clamp(r / (R * 2.2F), 0.45F, 1);
                    path.add(core.x + Mth.cos(an) * Mth.cos(pp) * r, core.y + Mth.sin(pp) * r, core.z + Mth.sin(an) * Mth.cos(pp) * r, (0.08F + 0.11F * hash(seed + 9)) * Mth.sin(Mth.PI * (0.1F + 0.85F * w)), 1);
                }
                d.ribbon(a.alpha(0.95F * Mth.sin(Mth.PI * Math.min(1, q * 1.05F))).erode(0.12F + 0.35F * q), path);
            }
        });
    }

    // ------------------------------------------------------------ 弾ける

    private static void hajike(FxContext c) {
        Vec3 core = c.pos, foot = c.target;
        float s = c.scale, R = 9.5F * s;
        FxGround g = FxGround.around(c.level, foot, 16);
        FxRamp dust = c.dustRamp(foot);
        FxStyle mass = FxStyle.tile("smoke", "fude").uvA(5, 3).uvB(4, 2).scrollA(0.004F, 0.01F).ramp(GIN).heat(1.5F).glow(0.55F).bloom(0.35F).calm(0.45F).fresnel(0.30F, 0.6F).soft(0.4F).edgeSoft(0.05F);
        FxStyle core0 = FxStyle.disc().ramp(GIN).glow(1).bloom(0.8F).soft(0), shell = FxStyle.tile("fude", "noise").uvA(4, 2).uvB(3, 2).scrollA(0, 0.02F).ramp(GIN).glow(0.75F).bloom(0.5F).fresnel(0.92F, 0.35F).soft(0.3F).edgeSoft(0.06F);
        FxStyle low = FxStyle.tile("smoke", "noise").uvA(20, 1).uvB(13, 1).scrollA(0, -0.015F).ramp(dust).matte().edge(0, 0.40F).edgeSoft(0.20F).soft(0.5F), ink = Kaze.brush(GIN, 1.4F, 0.9F, 0.04F).glow(0.7F);
        FxPath path = new FxPath();
        c.draw(3, 16, (d, t, age) -> {
            if (age < 4) d.billboard(core0.alpha(1 - age / 4), core, (0.6F + 2.6F * age) * s, 0);
            // 白い球。まん丸に張ってから、筆の形に破れる
            float r = R * CoreCurve.out(age / 9), torn = CoreCurve.smooth((age - 4) / 9);
            if (age < 10) d.at(core).rotY(-age * 3).sphere(mass.erode(0.02F + 0.98F * CoreCurve.smooth((age - 2) / 7.5F)), r * 0.94F);
            if (age < 13) for (int i = 0; i < 2; i++) d.at(core).rotY(40 * i + age * 2).rotX(25 * i).sphere(shell.erode(0.04F + 0.12F * i + 0.96F * torn).alpha(0.95F), r * (1 - 0.13F * i));
            d.warpRing(core, 2 + r * 2.0F, 0.86F, 0.14F, 1.3F * (1 - t));
            // 芯から四方へ、まっすぐ
            for (int i = 0; i < 30; i++) {
                float y = 1 - 2 * (i + 0.5F) / 30, a = i * 2.39996F, h = hash(i * 5), k = Mth.sqrt(1 - y * y), q = age - 2 * h;
                if (q < 0 || q > 9 + 4 * h || y < -0.45F) continue;
                float head = R * (0.5F + 0.8F * h) * CoreCurve.out(q / 7), tail = head * CoreCurve.smooth(q / (8 + 4 * h));
                path.clear();
                for (int w = 0; w <= 6; w++) {
                    float u = w / 6F, l = Mth.lerp(u, tail, head);
                    path.add(core.x + Mth.cos(a) * k * l, core.y + y * l, core.z + Mth.sin(a) * k * l, (0.10F + 0.16F * h) * (1 - u) * Math.min(1, 0.25F + u * 5), 1);
                }
                d.ribbon(ink.erode(0.08F + 0.7F * CoreCurve.smooth((q - 4) / 6)), path);
            }
            float rr = 13 * s * CoreCurve.out(t);
            if (age > 1.5F) d.groundRing(low.erode(0.22F + 0.78F * CoreCurve.smooth((t - 0.25F) / 0.7F)), foot, rr * 0.60F, rr, 1.1F * (1 - 0.6F * t), g);
            if (age < 5) d.light(core, 22, 0xE8F0FF, 3.4F * (1 - age / 5));
        });
        Kaze.dust(c, dust, 1.7F).at(foot.add(0, 0.4, 0)).ring(3 * s, 2).outward().speed(0.6F, 1.2F).life(16, 28).burst(18);
        // 吸われていた草と土が、遅れて降ってくる
        c.emit("kusa").ramp(Kaze.leafy(c, foot)).matte().at(core).sphere(2.5F).outward().speed(0.35F, 0.9F).lift(0.25F).gravity(0.035F).drag(0.93F).turbulence(0.02F, 0.4F).life(30, 52).size(0.08F, 0.16F).tumble().pickFrame().alpha(Curve.HOLD_FADE).burst(46);
        c.debris(core, Kaze.UP, 80, 0.6F, 20, 0.30F);
        Kaze.parted(c, foot, 9 * s, 60);
        FxScreen.shake(0.75F, 11, core, 50);
        if (FxScreen.near(core, 30) > 0) FxScreen.radialBlur(0.30F, 5);
    }

    private static void cuts(LivingEntity e, Vec3 core, Vec3 f, Vec3[] rest) {
        CutList l = CutList.of(e, JutsuRank.A);
        Vec3 right = new Vec3(-f.z, 0, f.x);
        // 一: 腕の下から、紐の鈴が一つ。その向こうに球が開く
        l.cut(20).from(() -> rest[0].add(right.scale(0.44)).add(f.scale(-0.46)).add(0, -0.05, 0)).to(() -> rest[0].add(right.scale(0.36)).add(f.scale(-0.38)).add(0, -0.06, 0)).look(() -> rest[0].add(right.scale(0.08)).add(f.scale(0.52)).add(0, 0.18, 0)).lookTo(() -> rest[0].add(right.scale(0.06)).add(f.scale(0.60)).add(0, 0.10, 0)).fov(0.0F, -0.08F).roll(3, 0).ease(CutList::linear);
        // 二: 球のそば。景色ごと曲がり、引かれてくる者たち。締まるたびに寄る
        int lr = l.side(core, 9, -0.6, 4, core);
        l.cut(40 - 20).from(l.aim(core, lr * 10.0, -1.4, 5.0)).to(l.aim(core, lr * 6.4, -1.7, 3.2)).look(CutList.at(core.add(0, 0.2, 0))).fov(0.04F, -0.12F).roll(lr * -8, lr * -2).ease(CutList::linear).free().wipe(Sakuga.Wipe.HARAI, 5, 0xD8DEE8);
        // 三: 正面。握り締める手と、振り切れたまま鳴らない鈴。もう何の音もしない
        l.cut(HAJIKE - 1 - 40).from(l.me(0.62, 1.16, 2.25)).to(l.me(0.40, 1.24, 1.62)).look(l.me(0.12, 1.28, 0.2)).fov(-0.10F, -0.24F).roll(-4, 0).ease(CutList::in);
        // 四: 芯のそば。白い球がこちらを呑んで過ぎる
        l.cut(14).from(l.aim(core, lr * -3.0, -1.5, 8.0)).to(l.aim(core, lr * -4.2, -0.9, 12.5)).look(CutList.at(core)).lookTo(CutList.at(core.add(0, 0.8, 0))).fov(0.10F, 0.02F).roll(lr * 6, 0).free();
        // 五: 始めと同じ絵。風の戻った野に、鈴だけが揺れて、いまさら鳴る
        l.cut(OWARI - HAJIKE - 13).from(() -> rest[0].add(right.scale(0.38)).add(f.scale(-0.42)).add(0, 0.02, 0)).to(() -> rest[0].add(right.scale(0.52)).add(f.scale(-0.56)).add(0, 0.02, 0)).look(() -> rest[0].add(right.scale(0.08)).add(f.scale(0.54)).add(0, 0.10, 0)).lookTo(() -> rest[0].add(right.scale(0.14)).add(f.scale(0.48)).add(0, 0.16, 0)).fov(-0.06F, 0.02F).roll(0, 2).ease(CutList::linear);
        l.out(8);
        l.gaze(4, 7, () -> core, 0.9F, -2, 0).gaze(SHIME2, 5, () -> core.add(0, -0.4, 0), 0.95F, 3, -0.4F).gaze(HAJIKE, 3, () -> core.add(0, 1.6, 0), 0.8F, -4, 1.2F).gaze(NARU - 4, 9, () -> core.add(0, -2, 0), 0.4F).gaze(OWARI - 9, 9, null, 0);
        l.play();
    }
}
