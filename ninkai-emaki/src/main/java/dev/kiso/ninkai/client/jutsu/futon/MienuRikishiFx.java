package dev.kiso.ninkai.client.jutsu.futon;

import static dev.kiso.ninkai.jutsu.pack.futon.MienuRikishi.*;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxQuality;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxShared;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.gl.FxShader;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.pack.futon.MienuRikishi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;

/**
 * 風遁・見えずの力士の見た目。
 * 題: 姿の無い高さ 7 の力士。見えるのは、体に当たった葉が描く輪郭と、曲がった向こうの景色と、地にめり込む足跡だけ。
 * 流れ: 拍子木 → 砂の輪 → 四股 → 足跡が一つずつ近づく → 突っ張り三度（野に巨大な手形）→ 抱え上げて投げる → 手刀を切り、葉がほどけて落ちる
 * 見せ場: 何も無い所へ差し上げられた敵と、その下に葉の輪郭で浮かぶ、両腕を伸ばした巨体
 */
final class MienuRikishiFx {
    private static final int HONE = 18;
    private static final Map<Integer, Kyojin> IMA = new HashMap<>();
    private static final FxRamp KI_IRO = FxRamp.stops(0F, 0x4A2E1C, 0.4F, 0x8E6238, 0.75F, 0xC99A5E, 1F, 0xEFD29A);

    private MienuRikishiFx() {}

    static void register() {
        FxRegistry.register("futon/mienu_rikishi/yobu", MienuRikishiFx::yobu);
        FxRegistry.register("futon/mienu_rikishi/aruku", c -> dan(c, 1));
        FxRegistry.register("futon/mienu_rikishi/kumu", c -> dan(c, 2));
        FxRegistry.register("futon/mienu_rikishi/kakae", c -> dan(c, 3));
        FxRegistry.register("futon/mienu_rikishi/nage", c -> dan(c, 4));
        FxRegistry.register("futon/mienu_rikishi/morote", c -> dan(c, 5));
        FxRegistry.register("futon/mienu_rikishi/ashi", MienuRikishiFx::ashi);
        FxRegistry.register("futon/mienu_rikishi/tsuki", MienuRikishiFx::tsuki);
        FxRegistry.register("futon/mienu_rikishi/ochi", MienuRikishiFx::ochi);
    }

    // ------------------------------------------------------------ 呼び出し

    private static void yobu(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        if (KazeGl.usable()) {
            Kyojin k = new Kyojin(c, e);
            IMA.put(e.getId(), k);
            KazeGl.add(k);
            KazeGl.addClear(k.karada);
        }
        hyoushigi(c, e);
        FxGround g = c.ground(7);
        FxRamp dust = c.dustRamp(c.pos);
        float s = c.param(0, 1), r = 3.9F * s;
        // 土俵: 砂が細い輪になって走り、もう一度回って俵の形に積もる
        FxStyle wa = FxStyle.tile("smoke", "noise").uvA(14, 1).uvB(9, 1).scrollA(0.05F, 0).scrollB(0.07F, 0).ramp(dust).matte().edge(0, 0.42F).edgeSoft(0.18F).soft(0.25F);
        c.draw(40, (d, t, age) -> {
            float in = CoreCurve.out(age / 9), out = CoreCurve.smooth((age - 22) / 18);
            d.groundRing(wa.erode(1 - 0.85F * in + 0.85F * out).alpha(0.95F), c.pos, r - 0.34F, r + 0.18F, 0.34F * (0.4F + 0.6F * in), g);
        });
        c.every(20, i -> {
            for (int k = 0; k < 3; k++) {
                float a = i * 0.62F + k * Mth.TWO_PI / 3;
                Vec3 p = c.pos.add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
                c.emit("sand_grain").ramp(dust).matte().at(new Vec3(p.x, g.height(p.x, p.z) + 0.15, p.z)).dir(new Vec3(-Mth.sin(a), 0.35, Mth.cos(a)), 20).speed(0.10F, 0.24F).drag(0.92F).gravity(0.012F).life(10, 18).size(0.05F, 0.10F).burst(3);
            }
        });
    }

    /** 拍子木。二本の樫の角材を、手の中に描く */
    private static void hyoushigi(FxContext c, LivingEntity e) {
        FxStyle ki = FxStyle.tile("fude", "noise").uvA(1.4F, 0.8F).uvB(1, 1).ramp(KI_IRO).matte().lit(1F).edge(0, 0);
        FxAnchor l = FxAnchor.bone(e, "hand_l"), r = FxAnchor.bone(e, "hand_r");
        FxPose pose = new FxPose();
        c.draw(SHIKO, (d, t, age) -> {
            float out = CoreCurve.smooth((age - 13) / 4);
            for (int k = 0; k < 2; k++) {
                if (!(k == 0 ? l : r).resolve(d.partial(), pose)) continue;
                d.anchor(pose).rotX(k == 0 ? 6 : -6).move(0, 0, 0.12).box(ki.erode(out), 0.035F, 0.035F, 0.17F);
            }
        });
        // 打ち合った所から、乾いた音の輪
        for (int at : new int[]{KI, KI2}) c.after(at, () -> {
            if (!l.resolve(1, pose)) return;
            Vec3 p = pose.view ? e.getEyePosition().add(e.getLookAngle().scale(0.8)) : pose.pos();
            c.draw(6, (d, t, age) -> d.warpRing(p, 1.5F, 0.15F + 0.75F * CoreCurve.out(t), 0.18F, 0.5F * (1 - t)));
            c.emit("sand_grain").ramp(KI_IRO).matte().at(p).sphere(0.05F).outward().speed(0.05F, 0.14F).drag(0.88F).gravity(0.01F).life(6, 11).size(0.02F, 0.045F).burst(7);
        });
    }

    private static void dan(FxContext c, int stage) {
        Kyojin k = c.entity() == null ? null : IMA.get(c.entity().getId());
        if (k != null) k.tsugi(c, stage);
    }

    // ------------------------------------------------------------ 足跡・手形・落下

    private static void ashi(FxContext c) {
        float s = c.param(0, 1), power = c.param(1, 1), yaw = (float) Math.toDegrees(Math.atan2(c.dir.x, c.dir.z));
        Kyojin k = c.entity() == null ? null : IMA.get(c.entity().getId());
        if (k != null) k.tataku(power);
        FxGround g = c.ground(4);
        FxRamp dust = c.dustRamp(c.pos);
        FxScreen.shake(0.30F * power, power > 1 ? 14 : 9, c.pos, 26);
        FxStyle ato = FxStyle.sprite("rikishi_ato").ramp(tsuchi(c, c.pos)).matte().lit(1).soft(0);
        c.draw(150, (d, t, age) -> d.decal(ato.erode(CoreCurve.smooth((t - 0.75F) / 0.25F)).alpha(0.95F), c.pos, 1.55F * s * (0.9F + 0.1F * CoreCurve.back(age / 3)), yaw, 1.6F));
        // 土が輪になってめくれ、低く走る
        FxStyle wa = FxStyle.tile("smoke", "noise").uvA(9, 1).uvB(6, 1).scrollA(0, -0.04F).ramp(dust).matte().edge(0, 0.45F).edgeSoft(0.2F).soft(0.4F);
        float w = (power > 1 ? 4.6F : 2.5F) * s;
        c.draw(power > 1 ? 16 : 11, (d, t, age) -> d.groundRing(wa.erode(0.2F + 0.8F * t).alpha(0.9F), c.pos, w * (0.25F + 0.62F * CoreCurve.out(t)), w * (0.42F + 0.75F * CoreCurve.out(t)), 0.42F * power * s * Mth.sin(Mth.PI * Math.min(1, 0.25F + t)) + 0.05F, g));
        Kaze.dust(c, dust, 0.42F * power).at(c.pos.add(0, 0.1, 0)).ring(1.4F * s, 0.4F).outward().upward(3).speed(0.14F, 0.26F * power).life(8, 15).burst(power > 1 ? 8 : 3);
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(0, 0.2, 0)).ring(0.9F * s, 0.4F).outward().upward(58).speed(0.14F, 0.34F * power).gravity(0.035F).life(12, 22).size(0.05F, 0.13F).burst(power > 1 ? 16 : 7);
        // 沈んだ足跡の縁で、草が外へ倒れる（中は土が見える）
        fuseru(c, c.pos, c.dir, 1.5F * s, 90, 0.62F, (x, z) -> {
            float a = Math.max(Math.abs(x) - 0.42F, 0), b = Math.max(Math.abs(z) - 0.62F, 0), q = a * a + b * b;
            return q > 0.045F && q < 0.17F;
        }, false);
    }

    private interface Kata {
        boolean in(float x, float z);
    }

    /** 掌の形。x=右 z=指先。親指は side の側 */
    private static boolean tenohira(float x, float z, float side) {
        float qx = Math.max(Math.abs(x) - 0.30F, 0), qz = Math.max(Math.abs(z + 0.05F) - 0.30F, 0);
        if (qx * qx + qz * qz < 0.030F) return true;
        float[] tip = {0.80F, 1.0F, 1.06F, 0.94F};
        for (int i = 0; i < 4; i++) {
            float fx = (-0.36F + 0.24F * i) * side, lean = (-0.14F + 0.093F * i) * side, h = Mth.clamp((z - 0.3F) / (tip[i] - 0.3F), 0, 1), dx = x - fx - lean * h, dz = z - Mth.lerp(h, 0.3F, tip[i]);
            if (dx * dx + dz * dz < 0.0105F) return true;
        }
        float ax = 0.42F * side, h = Mth.clamp(((x - ax) * 0.44F * side + (z + 0.12F) * 0.42F) / (0.44F * 0.44F + 0.42F * 0.42F), 0, 1), dx = x - ax - 0.44F * side * h, dz = z + 0.12F - 0.42F * h;
        return dx * dx + dz * dz < 0.0135F;
    }

    /** 型の内側の草だけが、べたりと伏せる */
    private static void fuseru(FxContext c, Vec3 at, Vec3 f, float size, int life, float take, Kata kata, boolean along) {
        FxGround g = c.ground(size * 1.3F + 2);
        Vec3 r = new Vec3(-f.z, 0, f.x);
        record Kusa(Vec3 at, float x, float z, float size, float late, FxStyle style) {}
        List<Kusa> all = new ArrayList<>();
        float step = 0.36F * (0.4F + 0.6F * take) / size;
        for (float z = -1.1F; z <= 1.2F; z += step) for (float x = -1.1F; x <= 1.1F; x += step) {
            float px = x + c.rand(-0.3F, 0.3F) * step, pz = z + c.rand(-0.3F, 0.3F) * step;
            if (!kata.in(px, pz)) continue;
            Vec3 p = at.add(r.scale(px * size)).add(f.scale(pz * size));
            double y = g.height(p.x, p.z);
            Vec3 on = new Vec3(p.x, y, p.z);
            FxRamp ramp = Math.abs(y - at.y) > 2.2 ? null : Kaze.grass(c, on);
            if (ramp == null) continue;
            Vec3 way = along ? f.add(r.scale(px * 0.5)) : r.scale(px).add(f.scale(pz + 0.01));
            double l = Math.max(1e-3, way.length());
            all.add(new Kusa(on, (float) (way.x / l), (float) (way.z / l), take * c.rand(0.24F, 0.36F), along ? (pz + 1) * 1.1F : 0, Kaze.kusa(ramp, all.size())));
        }
        if (all.isEmpty()) return;
        c.draw(life, (d, t, age) -> {
            float er = CoreCurve.smooth((t - 0.8F) / 0.2F), up = 0.5F * CoreCurve.smooth((t - 0.6F) / 0.4F);
            for (Kusa k : all) {
                float q = age - k.late;
                if (q < 0) continue;
                Kaze.tuft(d, k.style.erode(er), k.at, k.x, k.z, k.size * CoreCurve.out((q + 0.6F) / 2), Mth.clamp(CoreCurve.back(q / 3) - up, 0, 1.12F));
            }
        });
    }

    /** 踏まれた土の色。元の地面より暗く、縁だけが乾いて白い */
    private static FxRamp tsuchi(FxContext c, Vec3 at) {
        return FxRamp.stops(0F, 0x1C130C, 0.30F, 0x3A2A1A, 0.55F, 0x6A5034, 0.78F, 0x9C7C54, 1F, 0xD0B487);
    }

    private static void tsuki(FxContext c) {
        int i = Math.round(c.param(0, 0));
        float s = c.param(1, 1), yaw = (float) Math.toDegrees(Math.atan2(c.dir.x, c.dir.z));
        boolean both = i == 3;
        Vec3 f = c.dir, r = new Vec3(-f.z, 0, f.x), root = c.target;
        Kyojin k = c.entity() == null ? null : IMA.get(c.entity().getId());
        if (k != null) k.tataku(both ? 1.2F : 0.8F);
        FxScreen.shake(both ? 0.5F : 0.32F, both ? 14 : 9, c.pos, 30);
        if (c.mine()) FxScreen.speedLines(both ? 0.35F : 0.18F, 6, 0xF3EEDC);
        FxGround g = c.ground(9);
        FxRamp dust = c.dustRamp(root);
        for (int h = both ? 0 : i % 2; h <= (both ? 1 : i % 2); h++) {
            float side = h == 0 ? 1 : -1, big = (both ? 2.9F : 2.5F) * s;
            Vec3 palm = c.pos.add(r.scale(side * 0.55 * s));
            // 掌の形に押された空気。指の並びのまま飛んで、ほどける
            FxStyle ate = FxStyle.tile("fude", "noise").uvA(1.2F, 2).scrollA(0.05F, 0).uvB(2, 2).scrollB(0.08F, 0).calm(0.3F).ramp(Kaze.AIR).glow(0.04F).lit(0.4F).edge(0.18F, 0.18F).edgeSoft(0.1F).soft(0.2F);
            c.draw(9, (d, t, age) -> {
                float go = 0.2F + 3.2F * CoreCurve.out(t), er = 0.10F + 0.9F * CoreCurve.smooth((t - 0.15F) / 0.85F), z = big * 0.62F * (1 + 0.25F * t);
                d.at(palm.add(f.scale(go * s))).rotY(yaw).rotX(-6);
                te(d, ate.erode(er), side, z);
            });
            c.draw(9, (d, t, age) -> d.warpRing(palm.add(f.scale(0.4 + 2.4 * t)), 4.4F * s, (0.5F + 1.5F * CoreCurve.out(t)) * s, 0.7F, 0.9F * (1 - t)));
            // 突き抜けた風が、敵の向こうの野に手形を押す
            Vec3 on = root.add(f.scale((6.0 + 0.3 * i) * s)).add(r.scale(side * (both ? 1.9 : 1.1) * s));
            Vec3 at = new Vec3(on.x, g.height(on.x, on.z), on.z);
            if (Math.abs(at.y - root.y) > 3) continue;
            FxStyle kata = FxStyle.sprite("rikishi_te").frame(h).ramp(tsuchi(c, at)).matte().lit(1).soft(0);
            fuseru(c, at, f, big, 110, 1, (x, z) -> tenohira(x, z, -side), true);
            c.draw(1, 110, (d, t, age) -> {
                d.decal(kata.erode(CoreCurve.smooth((t - 0.75F) / 0.25F)).alpha(0.80F * CoreCurve.out(age / 2)), at, 1.2F * big, yaw, 1.2F);
            });
            c.emit("sand_grain").ramp(dust).matte().at(at.add(0, 0.15, 0)).sphere(big * 0.6F).dir(f.add(0, 0.5, 0), 40).speed(0.12F, 0.36F).drag(0.92F).gravity(0.015F).life(10, 22).size(0.05F, 0.11F).burst(20);
            Kaze.dust(c, dust, 0.8F * s).at(at.add(f.scale(big * 0.9)).add(0, 0.2, 0)).line(at.add(f.scale(big * 1.1)).add(r.scale(1.6)), 1.4F).dir(f, 30).speed(0.14F, 0.34F).burst(7);
        }
        Kaze.nabiki(c, root.add(f.scale(2 * s)), f, 20, 5.5F, 11, 2.6F, 3, 46);
    }

    /** 掌を、丸い板五つと一枚で作る。局所 XY 面。指先が上 */
    private static void te(dev.kiso.ninkai.client.fx.FxDraw d, FxStyle s, float side, float size) {
        yubi(d, s, 0, -0.30F, 0, 0.26F, 0.47F, 0.44F, size);
        float[] tip = {0.82F, 1.02F, 1.08F, 0.96F};
        for (int i = 0; i < 4; i++) {
            float x = (-0.36F + 0.24F * i) * side;
            yubi(d, s, x, 0.30F, x + (-0.14F + 0.093F * i) * side, tip[i], 0.105F, 0.085F, size);
        }
        yubi(d, s, 0.40F * side, -0.14F, 0.88F * side, 0.32F, 0.13F, 0.095F, size);
    }

    private static void yubi(dev.kiso.ninkai.client.fx.FxDraw d, FxStyle s, float x0, float y0, float x1, float y1, float w0, float w1, float size) {
        float dx = x1 - x0, dy = y1 - y0, l = Mth.sqrt(dx * dx + dy * dy), nx = -dy / l, ny = dx / l;
        d.cloth(s, 10, 4, (u, v, o) -> {
            // 両端の丸い、厚みを持った板。真ん中が前へふくらむ
            float q = u * (l + w0 + w1) - w0, w = q < 0 ? w0 * Mth.sqrt(Math.max(0, 1 - q * q / (w0 * w0))) : q > l ? w1 * Mth.sqrt(Math.max(0, 1 - (q - l) * (q - l) / (w1 * w1))) : Mth.lerp(q / l, w0, w1), e = (v - 0.5F) * 2;
            o.set((x0 + dx / l * q + nx * w * e) * size, (y0 + dy / l * q + ny * w * e) * size, (0.16F * (1 - e * e) - 0.10F * Math.max(0, y0 + dy / l * q)) * size);
            o.heat = 0.40F + 0.55F * (1 - e * e);
            o.erode = 0.30F * e * e;
        });
    }

    private static void ochi(FxContext c) {
        float s = c.param(0, 1);
        FxGround g = c.ground(8);
        FxRamp dust = c.dustRamp(c.pos);
        FxScreen.shake(0.7F, 18, c.pos, 34);
        FxStyle wa = FxStyle.tile("smoke", "noise").uvA(12, 1).uvB(8, 1).scrollA(0, -0.04F).ramp(dust).matte().edge(0, 0.45F).edgeSoft(0.2F).soft(0.4F);
        c.draw(18, (d, t, age) -> d.groundRing(wa.erode(0.15F + 0.85F * t), c.pos, 1 + 4.6F * CoreCurve.out(t), 1.6F + 5.4F * CoreCurve.out(t), 1.5F * Mth.sin(Mth.PI * Math.min(1, 0.3F + t)) + 0.05F, g));
        // 投げられた勢いのまま、土が前へ跳ねる
        Kaze.dust(c, dust, 1.15F).at(c.pos.add(0, 0.3, 0)).sphere(0.9F).dir(c.dir.add(0, 0.7, 0), 44).speed(0.18F, 0.52F).burst(15);
        c.emit("rock_pebble").ramp(dust).matte().at(c.pos.add(0, 0.3, 0)).sphere(0.6F).dir(c.dir.scale(0.7).add(0, 1, 0), 46).speed(0.28F, 0.72F).gravity(0.04F).life(18, 34).size(0.07F, 0.19F).burst(26);
        Kaze.parted(c, c.pos, 4.2F * s, 60);
    }

    // ------------------------------------------------------------ 力士

    /** 姿勢。局所座標は x=右 y=上 z=前（ブロック） */
    private static final class Sugata {
        final float[] v = new float[17];

        /** 腰 xyz・前傾・ひねり / 左足 xyz / 右足 xyz / 左手 xyz / 右手 xyz */
        Sugata set(float... a) {
            System.arraycopy(a, 0, v, 0, 17);
            return this;
        }

        void mix(Sugata from, Sugata to, float k) {
            for (int i = 0; i < 17; i++) v[i] = Mth.lerp(k, from.v[i], to.v[i]);
        }
    }

    private static final class Kyojin implements KazeGl.Scene {
        final LivingEntity who;
        final Vec3 origin;
        final float size;
        final int light;
        final FxContext c;
        final FxGround ground;
        final KazeGl.Mesh ha = new KazeGl.Mesh(true);
        final Karada karada = new Karada(this);
        final float[] a = new float[HONE * 4], b = new float[HONE * 4], yose = new float[4], iro;
        final int n;
        private boolean sent;
        /** 段: 0=四股 1=歩く 2=突く 3=抱える 4=投げる 5=両手突き 6=ほどける */
        int dan;
        long t0 = FxEngine.ticks();
        Vec3 root, goal, f, f0;
        int steps = 1;
        private final Sugata now = new Sugata(), old = new Sugata(), want = new Sugata();
        private float oldYaw, yaw;
        private Vec3 oldRoot, ima;
        private long hit = -100;
        private float hitPower;
        private long hodoke = Long.MAX_VALUE / 2;
        boolean dead;

        Kyojin(FxContext c, LivingEntity who) {
            this.c = c;
            this.who = who;
            origin = root = goal = ima = oldRoot = c.pos;
            f = f0 = c.dir;
            size = c.param(0, 1);
            yaw = oldYaw = (float) Math.atan2(f.x, f.z);
            ground = c.ground(32);
            int l = LevelRenderer.getLightColor(c.level, BlockPos.containing(origin.add(0, 2.5, 0)));
            light = (l >> 4 & 15) | (l >> 20 & 15) << 8;
            n = FxQuality.current().ordinal() == 0 ? 1000 : 2600;
            int grass = BiomeColors.getAverageGrassColor(c.level, BlockPos.containing(origin));
            int[] cs = {FxRamp.mix(grass, 0x2E5A1E, 0.35F), FxRamp.mix(grass, 0xE0D060, 0.45F), 0xC98A34, 0xA8502A, 0xDCCBA2};
            iro = new float[20];
            for (int i = 0; i < 5; i++) {
                iro[i * 4] = (cs[i] >> 16 & 255) / 255F;
                iro[i * 4 + 1] = (cs[i] >> 8 & 255) / 255F;
                iro[i * 4 + 2] = (cs[i] & 255) / 255F;
            }
        }

        private void kata() {
            // 葉 1 枚。真ん中の筋で軽く折れている
            for (int s = 0; s < 2; s++) {
                float x0 = s == 0 ? -0.5F : 0, x1 = s == 0 ? 0 : 0.5F, z0 = s == 0 ? 0.16F : 0, z1 = s == 0 ? 0 : 0.16F, nx = s == 0 ? 0.3F : -0.3F;
                ha.vertex(x0, -0.5F, z0, nx, 0, 0.95F, x0 + 0.5F, 1, 0, 0);
                ha.vertex(x1, -0.5F, z1, nx, 0, 0.95F, x1 + 0.5F, 1, 0, 0);
                ha.vertex(x1, 0.5F, z1, nx, 0, 0.95F, x1 + 0.5F, 0, 0, 0);
                ha.vertex(x0, 0.5F, z0, nx, 0, 0.95F, x0 + 0.5F, 0, 0, 0);
            }
            ha.upload(true);
            // 太い所ほど葉を多く
            float[] area = {3.6F, 2.4F, 2.2F, 2.0F, 0.6F, 1.3F, 1.3F, 1.1F, 1.1F, 0.9F, 0.9F, 1.7F, 1.7F, 1.4F, 1.4F, 0.7F, 0.7F, 0.6F};
            float sum = 0;
            for (float v : area) sum += v;
            float[] data = new float[n * KazeGl.Mesh.I];
            RandomSource r = RandomSource.create(77);
            for (int i = 0; i < n; i++) {
                float q = r.nextFloat() * sum;
                int k = 0;
                while (k < HONE - 1 && (q -= area[k]) > 0) k++;
                boolean sand = r.nextFloat() < 0.34F;
                int o = i * KazeGl.Mesh.I;
                data[o] = k;
                data[o + 1] = r.nextFloat();
                data[o + 2] = r.nextFloat() * Mth.TWO_PI;
                data[o + 3] = -0.03F + 0.10F * r.nextFloat() * r.nextFloat() + (sand ? 0.02F : 0);
                data[o + 4] = sand ? 0.12F + 0.10F * r.nextFloat() : 0.27F + 0.19F * r.nextFloat();
                data[o + 5] = sand ? 6 + r.nextInt(2) : r.nextInt(6);
                data[o + 6] = r.nextFloat() * Mth.TWO_PI;
                data[o + 7] = r.nextFloat();
                data[o + 8] = r.nextFloat() * Mth.TWO_PI;
                data[o + 9] = r.nextFloat();
                data[o + 10] = r.nextFloat() < 0.05F ? 1 : 0;
                data[o + 11] = sand ? 4 : r.nextFloat() < 0.62F ? r.nextInt(2) : 2 + r.nextInt(2);
            }
            ha.instances(data, n, true);
        }

        void tsugi(FxContext m, int stage) {
            old.mix(now, now, 0);
            oldYaw = yaw;
            oldRoot = ima;
            dan = stage;
            t0 = FxEngine.ticks();
            f = m.dir;
            if (stage == 1) {
                root = m.pos;
                goal = m.target;
                steps = Math.max(1, Math.round(m.param(0, 3)));
            } else if (stage == 2) root = goal = m.pos;
            else root = goal = m.pos;
            if (stage == 4) hodoke = t0 + HODOKE - NAGE;
            if (stage == 5) hodoke = t0 + 26;
        }

        void tataku(float power) {
            hit = FxEngine.ticks();
            hitPower = Math.min(1, 0.75F * power);
        }

        private static float smooth(float t, float a, float b) {
            return CoreCurve.smooth((t - a) / (b - a));
        }

        private static float bump(float t, float a, float b) {
            return t <= a || t >= b ? 0 : Mth.sin((t - a) / (b - a) * Mth.PI);
        }

        /** 段と時刻から、目指す姿勢を決める */
        private void kamae(float t) {
            float lift, k;
            switch (dan) {
                case 0 -> {
                    // 蹲踞から腰を割り、右足を高く上げて踏む
                    float up = smooth(t, 5, 12) * (1 - smooth(t, SHIKO - 3, SHIKO)), sq = 1 - 0.55F * smooth(t, 0, 6) + 0.5F * bump(t, SHIKO - 1, SHIKO + 9);
                    want.set(-0.85F * up, 2.75F - 0.95F * sq + 0.25F * up, -0.15F, 0.28F - 0.10F * up, 0,
                        -1.15F, 0, 0.05F, 1.25F + 1.35F * up, 2.9F * up, 0.25F * up,
                        Mth.lerp(up, -1.45F, -1.75F), Mth.lerp(up, 1.95F, 2.35F), Mth.lerp(up, 0.75F, 0.55F), Mth.lerp(up, 1.45F, 2.05F), Mth.lerp(up, 1.95F, 2.75F), Mth.lerp(up, 0.75F, 0.75F));
                }
                case 1 -> {
                    float s = t / HO, total = steps, x = Math.min(s, total), stride = HOHABA / 2;
                    // 奇数歩目は左足、偶数歩目は右足が着く
                    float ph = x + 1, cyc = x % 2, l = foot(cyc, 1), r = foot(cyc, 0), end = smooth(s, total - 0.6F, total);
                    float lu = cyc < 1 ? Mth.sin(cyc * Mth.PI) : 0, ru = cyc >= 1 ? Mth.sin((cyc - 1) * Mth.PI) : 0, sway = Mth.sin(x * Mth.PI) * (cyc < 1 ? 1 : 1);
                    want.set(0.30F * (ru > 0 ? -ru : lu), 2.30F + 0.16F * Math.abs(sway), 0.1F, 0.42F, 0.16F * (lu - ru),
                        -0.80F, 0.95F * lu, stride * l * (1 - end) + 0.5F * end, 0.80F, 0.95F * ru, stride * r * (1 - end) - 0.4F * end,
                        -1.05F, 2.75F + 0.2F * ru, 1.55F + 0.5F * ru, 1.05F, 2.75F + 0.2F * lu, 1.55F + 0.5F * lu);
                }
                case 2 -> {
                    float z = 0;
                    float[] h = {0, 0};
                    for (int i = 0; i < 3; i++) {
                        float q = t - TSUKI - i * MA;
                        int s = i % 2 == 0 ? 1 : 0;
                        h[s] = Math.max(h[s], q < -2.6F ? 0 : q < 0 ? -0.35F * bump(q, -2.6F, 0) + CoreCurve.in((q + 1.6F) / 1.6F) : 1 - smooth(q, 1.8F, 5));
                        z = Math.max(z, i == 0 ? 0 : 1.5F * i * smooth(q, -2.5F, 0));
                    }
                    z = Math.max(z, 3.4F * smooth(t, KAKAE - 4, KAKAE));
                    float tw = 0.30F * (h[0] - h[1]);
                    want.set(0, 2.15F, z + 0.15F, 0.46F, tw,
                        -0.95F, 0, z + 0.7F * h[0] - 0.35F, 0.95F, 0, z + 0.7F * h[1] - 0.35F,
                        -0.75F + 0.35F * h[0], 2.6F + 0.2F * h[0], z + 1.35F + 1.75F * h[0], 0.75F - 0.35F * h[1], 2.6F + 0.2F * h[1], z + 1.35F + 1.75F * h[1]);
                }
                case 3 -> {
                    Vec3 p = MienuRikishi.tenohira(Vec3.ZERO, new Vec3(0, 0, 1), 1, t);
                    k = smooth(t, 0, SASHI - KAKAE);
                    float tre = 0.05F * Mth.sin(t * 2.6F) * k;
                    want.set(0, 1.75F + 0.95F * k, 0.25F * (1 - k), 0.50F * (1 - k) - 0.10F * k, 0,
                        -1.05F, 0, 0.2F, 1.05F, 0, -0.25F, -0.55F, (float) p.y - 0.35F + tre, (float) p.z, 0.55F, (float) p.y - 0.35F - tre, (float) p.z);
                }
                case 4 -> {
                    // 投げる: 腰から前へ。振り切ってから、手刀を三つ切る
                    k = CoreCurve.out(t / 3.5F);
                    float rec = smooth(t, 8, 13), l0 = bump(t, 12, 16.5F), l1 = bump(t, 15.5F, 20), swing = 1 - rec;
                    float hx = 0.55F + 0.35F * swing * k, cx = t < 14.5F ? Mth.lerp(smooth(t, 11, 14.5F), 0.5F, -0.75F) : t < 17.5F ? Mth.lerp(smooth(t, 14.5F, 17.5F), -0.75F, 0.95F) : Mth.lerp(smooth(t, 17.5F, 20), 0.95F, 0.1F);
                    want.set(0, Mth.lerp(rec, 2.05F, 2.65F), 0.75F * k * swing + 0.1F, Mth.lerp(rec, 0.62F * k, 0.12F), 0,
                        -1.0F, 0, 1.15F * swing + 0.1F, 1.0F, 0.0F, -0.7F * swing - 0.1F,
                        Mth.lerp(rec, -hx, -1.25F), Mth.lerp(rec, 7.2F - 4.6F * k, 2.3F), Mth.lerp(rec, 0.35F + 2.6F * k, 0.75F),
                        Mth.lerp(rec, hx, cx), Mth.lerp(rec, 7.2F - 4.6F * k, 3.5F + 0.35F * l0 - 0.25F * l1), Mth.lerp(rec, 0.35F + 2.6F * k, 1.85F));
                }
                case 5 -> {
                    float at = MOROTE - KAKAE + 5, back = smooth(t, 0, at - 2) * (1 - smooth(t, at - 2, at)), go = CoreCurve.in((t - at + 1.8F) / 1.8F) * (1 - 0.8F * smooth(t, at + 5, at + 12));
                    want.set(0, 2.1F - 0.35F * back + 0.45F * smooth(t, at + 6, at + 14), 0.55F * go - 0.5F * back, 0.30F + 0.28F * go, 0,
                        -1.0F, 0, 1.0F * go - 0.2F, 1.0F, 0, -0.75F, -0.62F, 2.7F + 0.3F * go, 1.2F - 0.5F * back + 2.1F * go, 0.62F, 2.7F + 0.3F * go, 1.2F - 0.5F * back + 2.1F * go);
                }
                default -> {}
            }
        }

        /** 歩く足の前後。接地している間は体の下を後ろへ流れる。first=この足が先に出る側 */
        private static float foot(float cyc, int first) {
            float q = first == 1 ? cyc : (cyc + 1) % 2;
            // 0→1 で後ろから前へ振り出し、1→2 で地に着いたまま後ろへ
            return q < 1 ? -1 + 2 * CoreCurve.smooth(q) : 1 - 2 * (q - 1);
        }

        private void bone(int i, Vec3 o, float[] r, float[] u, float[] w, float ax, float ay, float az, float ar, float bx, float by, float bz, float br) {
            put(a, i, o, r, w, ax, ay, az, ar);
            put(b, i, o, r, w, bx, by, bz, br);
        }

        private void put(float[] d, int i, Vec3 o, float[] r, float[] w, float x, float y, float z, float rad) {
            d[i * 4] = (float) (o.x - origin.x) + (r[0] * x + w[0] * z) * size;
            d[i * 4 + 1] = (float) (o.y - origin.y) + y * size;
            d[i * 4 + 2] = (float) (o.z - origin.z) + (r[2] * x + w[2] * z) * size;
            d[i * 4 + 3] = rad * size;
        }

        /** 二本の棒の間の関節。pole の側へ折れる */
        private static float[] hiji(float[] s, float[] e, float l1, float l2, float px, float py, float pz) {
            float dx = e[0] - s[0], dy = e[1] - s[1], dz = e[2] - s[2], d = Mth.sqrt(dx * dx + dy * dy + dz * dz), m = Math.min(d, (l1 + l2) * 0.985F);
            if (d > m) {
                e[0] = s[0] + dx * m / d;
                e[1] = s[1] + dy * m / d;
                e[2] = s[2] + dz * m / d;
                dx = e[0] - s[0];
                dy = e[1] - s[1];
                dz = e[2] - s[2];
                d = m;
            }
            d = Math.max(d, 0.2F);
            float q = (l1 * l1 - l2 * l2 + d * d) / (2 * d), h = Mth.sqrt(Math.max(0, l1 * l1 - q * q)), ux = dx / d, uy = dy / d, uz = dz / d, dot = px * ux + py * uy + pz * uz;
            px -= ux * dot;
            py -= uy * dot;
            pz -= uz * dot;
            float pl = Math.max(1e-3F, Mth.sqrt(px * px + py * py + pz * pz));
            return new float[]{s[0] + ux * q + px / pl * h, s[1] + uy * q + py / pl * h, s[2] + uz * q + pz / pl * h};
        }

        private void hone(float t) {
            float blend = dan == 0 ? 1 : CoreCurve.smooth(t / (dan == 3 ? 3F : dan == 4 ? 1.2F : 3.5F));
            kamae(t);
            now.mix(old, want, blend);
            float wantYaw = (float) Math.atan2(f.x, f.z), dy = Mth.wrapDegrees((wantYaw - oldYaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            yaw = oldYaw + dy * CoreCurve.smooth(t / 5);
            Vec3 at = dan == 1 ? root.lerp(goal, Math.min(1, t / (HO * (float) steps))) : root;
            at = oldRoot.lerp(at, dan == 0 ? 1 : dan == 1 ? 1 : CoreCurve.smooth(t / 3));
            ima = new Vec3(at.x, dan == 1 ? Mth.lerp(0.5, at.y, ground.height(at.x, at.z)) : at.y, at.z);
            float[] w = {Mth.sin(yaw), 0, Mth.cos(yaw)}, r = {-w[2], 0, w[0]};
            float[] v = now.v;
            float lean = v[3], tw = v[4], hx = v[0], hy = v[1], hz = v[2], sl = Mth.sin(lean), cl = Mth.cos(lean), breath = 0.03F * Mth.sin((FxEngine.ticks() % 1000) * 0.12F);
            // 胸・首・頭（腰から前傾で積む）
            float cx = hx * 0.55F, cy = hy + 1.42F * cl, cz = hz + 1.42F * sl, nx = cx, ny = hy + 2.35F * cl, nz = hz + 2.35F * sl, tx = Mth.cos(tw), tz = Mth.sin(tw);
            bone(0, ima, r, null, w, hx, hy + 0.35F, hz + 0.32F, 1.16F + breath, cx, cy - 0.15F, cz + 0.12F, 1.02F + breath);
            bone(1, ima, r, null, w, cx - 0.66F * tx, cy + 0.42F, cz - 0.66F * tz, 0.80F, cx + 0.66F * tx, cy + 0.42F, cz + 0.66F * tz, 0.80F);
            bone(2, ima, r, null, w, hx - 0.52F, hy + 0.02F, hz - 0.22F, 0.86F, hx + 0.52F, hy + 0.02F, hz - 0.22F, 0.86F);
            float look = 0.10F + 0.35F * sl;
            bone(3, ima, r, null, w, nx, ny - 0.05F, nz + 0.02F, 0.46F, nx, ny + 0.62F, nz + look, 0.52F);
            // 大銀杏の髷。頭の後ろから前へ倒れる
            bone(4, ima, r, null, w, nx, ny + 1.02F, nz + look - 0.52F, 0.13F, nx, ny + 1.24F, nz + look + 0.10F, 0.17F);
            for (int s = 0; s < 2; s++) {
                float sg = s == 0 ? -1 : 1;
                float[] sh = {cx + sg * 1.08F * tx, cy + 0.55F, cz + sg * 1.08F * tz}, hd = {v[11 + s * 3], v[12 + s * 3], v[13 + s * 3]}, el = hiji(sh, hd, 1.30F, 1.22F, sg * 0.9F, -0.8F, -0.35F);
                bone(5 + s, ima, r, null, w, sh[0], sh[1], sh[2], 0.50F, el[0], el[1], el[2], 0.36F);
                bone(7 + s, ima, r, null, w, el[0], el[1], el[2], 0.37F, hd[0], hd[1], hd[2], 0.25F);
                float fx = hd[0] - el[0], fy = hd[1] - el[1], fz = hd[2] - el[2], fl = Math.max(0.1F, Mth.sqrt(fx * fx + fy * fy + fz * fz));
                // 掌は、突く時は立ち、差し上げる時は上を向く
                float ux = fx / fl * 0.35F, uy = dan == 3 ? 0.18F : 0.45F, uz = fz / fl * 0.35F;
                bone(9 + s, ima, r, null, w, hd[0], hd[1], hd[2], 0.29F, hd[0] + ux, hd[1] + uy, hd[2] + uz, 0.23F);
                float[] hip = {hx + sg * 0.62F, hy - 0.12F, hz - 0.05F}, ft = {v[5 + s * 3], v[6 + s * 3] + 0.34F, v[7 + s * 3]}, kn = hiji(hip, ft, 1.24F, 1.22F, sg * 0.95F, 0.15F, 0.75F);
                bone(11 + s, ima, r, null, w, hip[0], hip[1], hip[2], 0.78F, kn[0], kn[1], kn[2], 0.50F);
                bone(13 + s, ima, r, null, w, kn[0], kn[1], kn[2], 0.49F, ft[0], ft[1], ft[2], 0.29F);
                float drop = v[6 + s * 3] > 1.4F ? 0.25F : 0;
                bone(15 + s, ima, r, null, w, ft[0], ft[1] - 0.08F, ft[2] - 0.28F, 0.26F, ft[0] + sg * 0.12F, ft[1] - 0.12F - drop, ft[2] + 0.72F, 0.22F);
            }
            // 廻しの前みつ。腹の下に、横へ渡した布の厚み
            bone(17, ima, r, null, w, hx - 0.42F, hy - 0.22F, hz + 0.62F, 0.44F, hx + 0.42F, hy - 0.22F, hz + 0.62F, 0.44F);
        }

        @Override
        public boolean draw(KazeGl.Frame fr) {
            float t = fr.tick - t0 + fr.partial, off = fr.tick - hodoke + fr.partial;
            if (dan < 4 && !who.isAlive() && hodoke > fr.tick + 1000) hodoke = fr.tick;
            // 知らせが来なくなったら（相手が消えたなど）、静かにほどける
            if (dan < 4 && t > 60 && hodoke > fr.tick + 1000) hodoke = fr.tick;
            if (off > 54 || who.isRemoved()) {
                dead = true;
                IMA.remove(who.getId(), this);
                return false;
            }
            if (off <= 0) hone(t);
            yose[0] = dan == 0 ? CoreCurve.clamp(t / 13) : 1;
            yose[1] = Math.max(0, off);
            yose[2] = hitPower * Mth.clamp(1 - (fr.tick - hit + fr.partial) / 6, 0, 1);
            yose[3] = (float) (ground.height(ima.x, ima.z) - origin.y);
            FxShader s = KazeGl.shader("futon_rikishi_ha", "futon_rikishi_ha");
            if (s == null) return true;
            if (!sent) kata();
            sent = true;
            fr.use(s, origin);
            int sheet = KazeGl.sheet("textures/fx/rikishi_ha.png", 4, 8);
            KazeGl.array(0, sheet);
            s.set("Ha", 0).setArray4("A", a).setArray4("B", b).set("Yose", yose).set("Mae", Mth.sin(yaw), Mth.cos(yaw), size, 1F).setArray4("Iro", iro).set("LightOne", (float) (light & 255), (float) (light >> 8));
            ha.draw(n);
            ame(fr.tick);
            return true;
        }

        private long lastAme;

        /** 雨の日は、肩と頭で雨が跳ねる */
        private void ame(long tick) {
            if (tick == lastAme || !c.level.isRainingAt(BlockPos.containing(ima.add(0, 8, 0))) || yose[1] > 0) return;
            lastAme = tick;
            for (int i : new int[]{3, 5, 6, 1, 0}) {
                Vec3 p = origin.add(b[i * 4], b[i * 4 + 1] + b[i * 4 + 3], b[i * 4 + 2]);
                c.emit("water_droplet").ramp(FxRamp.stops(0F, 0x5E7886, 0.5F, 0xB6CAD2, 1F, 0xFFFFFF)).lit(0.7F).at(p).sphere(0.4F).upward(50).speed(0.05F, 0.14F).gravity(0.02F).life(5, 10).size(0.03F, 0.06F).burst(3);
            }
        }

        @Override
        public void close() {
            dead = true;
            ha.delete();
        }
    }

    /** 透ける体。葉より後、世界の最後に描く */
    private static final class Karada implements KazeGl.Scene {
        final Kyojin k;
        final KazeGl.Mesh box = new KazeGl.Mesh(false);

        Karada(Kyojin k) {
            this.k = k;
        }

        @Override
        public boolean draw(KazeGl.Frame fr) {
            if (k.dead) return false;
            if (!k.sent || k.yose[0] < 0.5F || k.yose[1] > 9) return true;
            FxShader s = KazeGl.shader("futon_rikishi", "futon_rikishi");
            if (s == null) return false;
            if (box.n == 0) {
                float[][] q = {{0, 0, 0, 1, 0, 0, 1, 1, 0, 0, 1, 0}, {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1}, {0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0}, {1, 0, 0, 1, 0, 1, 1, 1, 1, 1, 1, 0}, {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}, {0, 1, 0, 1, 1, 0, 1, 1, 1, 0, 1, 1}};
                // どの面も外向きの巻きにそろえる（裏だけを描いて、箱の中に入っても消えないように）
                for (int i = 0; i < 6; i++) for (int v = 0; v < 4; v++) {
                    int e = i % 2 == 0 ? v : 3 - v;
                    if (i >= 4) e = 3 - e;
                    if (i / 2 == 1) e = 3 - e;
                    box.vertex(q[i][e * 3], q[i][e * 3 + 1], q[i][e * 3 + 2], 0, 1, 0, 0, 0, 0, 0);
                }
                box.upload(true);
            }
            float[] lo = {99, 99, 99}, hi = {-99, -99, -99};
            for (int i = 0; i < HONE; i++) for (int x = 0; x < 3; x++) {
                lo[x] = Math.min(lo[x], Math.min(k.a[i * 4 + x] - k.a[i * 4 + 3], k.b[i * 4 + x] - k.b[i * 4 + 3]) - 0.1F);
                hi[x] = Math.max(hi[x], Math.max(k.a[i * 4 + x] + k.a[i * 4 + 3], k.b[i * 4 + x] + k.b[i * 4 + 3]) + 0.1F);
            }
            int scene = KazeGl.scene();
            fr.use(s, k.origin);
            GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, scene);
            s.set("Scene", 0).setArray4("A", k.a).setArray4("B", k.b).set("Yose", k.yose).set("Mae", Mth.sin(k.yaw), Mth.cos(k.yaw), k.size, 1F).set("Lo", lo[0], lo[1], lo[2]).set("Hi", hi[0], hi[1], hi[2])
                .set("Layers", (float) FxShared.tileLayer("fude"), 0F, 0F, 0F).set("Suna", 0.92F, 0.90F, 0.80F).set("LightOne", (float) (k.light & 255), (float) (k.light >> 8));
            GlStateManager._depthMask(false);
            GlStateManager._enableCull();
            GL11C.glCullFace(GL11C.GL_FRONT);
            box.draw();
            GL11C.glCullFace(GL11C.GL_BACK);
            GlStateManager._disableCull();
            GlStateManager._depthMask(true);
            return true;
        }

        @Override
        public void close() {
            box.delete();
        }
    }
}
