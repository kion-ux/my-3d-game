package dev.kiso.ninkai.client.jutsu.saton;

import static dev.kiso.ninkai.jutsu.pack.saton.KuroganeOotachi.*;

import dev.kiso.ninkai.client.camera.CutList;
import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Kage;
import dev.kiso.ninkai.client.fx.stage.Sakuga;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.ChargeFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.jutsu.JutsuRank;
import dev.kiso.ninkai.jutsu.pack.saton.KuroganeOotachi;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 砂遁・黒鉄の大太刀の見た目。時刻は KuroganeOotachi（サーバー）と同じ定数を読む */
final class KuroganeFx {
    /** 鍛冶場の闇。地平だけが炉の色に焼ける */
    private static final SkyTone KAJIBA = SkyTone.of(0x0E0C14, 0x2A1A1C, 0x8E3A1A).cloud(0.45F, 0x140E12, 0xC45A24).glow(0xFF9A48, 0.30F).land(0xB06A48, 0.40F, 0.20F).dim(0.42F).haze(0.25F);
    /** 斬る空。刃と同じ鋼の色 */
    private static final SkyTone HAGANE = SkyTone.of(0x1C2430, 0x5C6A7A, 0xD8E0E4).cloud(0.35F, 0x323C48, 0xF6F8FA).streak(0xE8F0F4, 0.35F).glow(0xFFFFFF, 0.25F).land(0xC6D2DE, 0.35F, 0.28F).dim(0.18F).haze(0.20F);
    private static final Kage HI_KAGE = Kage.of(0xE8641C, 0x0C0608, 0xFFF0C0, 1).then(0x0C0608, 0xFFB050, 0xFFFFFF, 1);
    private static final Kage KURO_KAGE = Kage.of(0xEDEAE2, 0x0A0A10, 0xFFFFFF, 2).flip(1);

    private static final FxRamp TETSU = FxRamp.stops(0F, 0x04040A, 0.18F, 0x12131C, 0.34F, 0x2A2E3A, 0.52F, 0x596272, 0.72F, 0xA9B6C4, 0.88F, 0xE6EEF4, 1F, 0xFFFFFF);
    private static final FxRamp AKA = FxRamp.stops(0F, 0x2A0604, 0.18F, 0x8A1C08, 0.38F, 0xE24E12, 0.60F, 0xFF9A30, 0.80F, 0xFFDC86, 1F, 0xFFFBE8);
    private static final FxRamp SABI_IRO = FxRamp.stops(0F, 0x1C0C08, 0.3F, 0x54281A, 0.55F, 0x8E4A26, 0.8F, 0xC07A40, 1F, 0xE0AC6C);
    private static final FxRamp SATETSU = FxRamp.stops(0F, 0x08080E, 0.4F, 0x23242E, 0.75F, 0x5A6070, 1F, 0xB8C2CE);
    private static final FxRamp YUGE = FxRamp.stops(0F, 0x6E7680, 0.4F, 0xB4BCC4, 0.75F, 0xE8ECEE, 1F, 0xFFFFFF);
    private static final int HI = 0xFF8A3A;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private KuroganeFx() {}

    static void register() {
        ChargeFx.register("saton/kurogane_ootachi", KuroganeFx::tame);
        FxRegistry.register("saton/kurogane_ootachi/tanren", KuroganeFx::tanren);
        FxRegistry.register("saton/kurogane_ootachi/nagi", KuroganeFx::nagi);
        FxRegistry.register("saton/kurogane_ootachi/karatake", KuroganeFx::karatake);
    }

    private static float smooth(float t) {
        return CoreCurve.smooth(t);
    }

    private static float clamp(float t) {
        return CoreCurve.clamp(t);
    }

    // ------------------------------------------------------------ たたら（地の裂け目）

    /** 地面の裂け目。持ち上がった土の板が両側に並び、底で火が息をする */
    private static final class Tatara {
        private static final int N = 9;
        private final FxStyle hibi = FxStyle.sprite("rock_crack_2").ramp(AKA).heat(1.5F).glow(0.75F).bloom(0.8F), soko = FxStyle.glow().ramp(AKA).heat(0.7F).glow(1).bloom(0.6F);
        private final FxStyle[] ita = new FxStyle[N * 2];
        private final Vec3[] at = new Vec3[N * 2];
        private final float[] size = new float[N * 2];
        private final Vec3 mid, f, r;
        private final float yaw;

        Tatara(FxContext c, Vec3 at, Vec3 f) {
            this.f = f;
            r = new Vec3(-f.z, 0, f.x);
            mid = at.add(f.scale(1.9));
            yaw = (float) (Mth.atan2(-f.x, -f.z) * Mth.RAD_TO_DEG);
            FxGround g = FxGround.around(c.level, mid, 5);
            for (int i = 0; i < N * 2; i++) {
                int k = i / 2, side = i % 2 == 0 ? 1 : -1;
                float z = (k - (N - 1) / 2F) * 0.56F, open = 0.42F * (1 - (float) Math.pow(Math.abs(z) / 2.9F, 2)) + 0.08F;
                Vec3 p = mid.add(f.scale(z + 0.14 * side)).add(r.scale(side * (open + 0.24)));
                p = new Vec3(p.x, g.height(p.x, p.z), p.z);
                BlockPos b = BlockPos.containing(p.x, p.y - 0.4, p.z);
                ita[i] = FxStyle.block(c.level.getBlockState(b), b).lit(1).glow(0).bloom(0);
                this.at[i] = p;
                size[i] = 0.30F + 0.20F * SunaNami.hash(i + 11);
            }
        }

        /** open=開き 0..1 fire=火の強さ 0..1 */
        void draw(FxDraw d, float open, float fire, float time) {
            if (open <= 0.01F) return;
            float iki = 0.85F + 0.15F * Mth.sin(time * 0.35F);
            if (fire > 0.01F) {
                d.decal(soko.alpha(0.85F * fire * open * iki), mid, 3.0F * open, 0, 2);
                d.decal(hibi.alpha(fire).erode(1 - open), mid, UP, 2.4F, 3.4F, yaw, 2);
                d.light(mid.add(0, 0.7, 0), 9, HI, 2.6F * fire * open * iki);
            }
            for (int i = 0; i < at.length; i++) {
                int side = i % 2 == 0 ? 1 : -1;
                float lag = clamp(open * 1.6F - 0.6F * SunaNami.hash(i + 3)), up = CoreCurve.back(lag);
                // 板は裂け目の側を高くして外へ倒れる
                d.at(at[i].add(0, -0.34 + 0.32 * up, 0)).face(f).rotY(26 * (SunaNami.hash(i + 21) - 0.5F)).rotZ(side * 34 * up).box(ita[i], size[i], 0.16F, 0.34F);
            }
        }
    }

    // ------------------------------------------------------------ 溜め

    private static void tame(FxContext c, List<FxNode> nodes, ChargeFx.Level level) {
        Entity e = c.entity();
        if (e == null) return;
        Vec3 look = e.getViewVector(1), f = new Vec3(look.x, 0, look.z).normalize(), r = new Vec3(-f.z, 0, f.x), base = e.position();
        Tatara t0 = new Tatara(c, base, f);
        FxAnchor hand = FxAnchor.bone(e, "hand_r");
        NkSounds.play(c.level, t0.mid, "saton.kurogane.tatara", 3F, 1);
        FxScreen.shake(0.25F, 8, base, 30);
        FxStyle kawa = FxStyle.tile("flow", "noise").uvA(2.5F, 1).scrollA(-0.09F, 0).warp(0.4F).ramp(AKA).heat(1.4F).glow(0.7F).bloom(0.8F).soft(0.2F).edge(0.22F, 0.3F);
        FxPath path = new FxPath();
        nodes.add(c.draw(-1, (d, t, age) -> {
            float k = level.at(d.partial());
            t0.draw(d, CoreCurve.out(k * 1.5F), clamp(k * 1.6F), age);
            // 溶けた砂鉄の川が三筋、地を離れて手元の一点へ流れこむ
            Vec3 to = base.add(f.scale(1.5)).add(0, 1.05, 0);
            for (int i = 0; i < 3; i++) kawa(d, kawa, path, base, f, r, to, i, age, clamp(k * 1.5F - 0.2F * i), 1);
        }));
        nodes.add(c.emit("fire_ember").ramp(AKA).at(t0.mid).box(0.7F, 0.1F, 1.8F).upward(14).speed(0.05F, 0.16F).gravity(-0.002F).turbulence(0.012F, 0.5F).drag(0.98F).life(18, 34).size(0.03F, 0.07F).alpha(Curve.HOLD_FADE).rate(2.6F, -1));
        nodes.add(c.emit("sand_grain").ramp(SATETSU).lit(0.6F).at(base.add(f.scale(2)).add(0, 0.2, 0)).box(4, 0.1F, 4).upward(10).speed(0.01F, 0.05F).gravity(-0.003F).life(16, 30).size(0.03F, 0.08F).pickFrame().alpha(Curve.BELL).rate(5, -1));
    }

    /** 砂鉄の川の一筋。on=流れ出している割合 */
    private static void kawa(FxDraw d, FxStyle s, FxPath path, Vec3 base, Vec3 f, Vec3 r, Vec3 to, int i, float age, float on, float thick) {
        if (on <= 0.02F) return;
        float a = new float[] {-2.5F, 2.3F, 0.35F}[i], len = 4.6F + 0.8F * i;
        path.clear();
        for (int k = 0; k <= 22; k++) {
            float q = k / 22F;
            if (q > on) break;
            // 遠い地面から低く這い、巻き上がって先端へ
            float ang = a + (i == 1 ? -1 : 1) * 2.1F * q * q, dist = len * (1 - q) * (1 - 0.15F * q), wob = 0.22F * Mth.sin(q * 9 - age * 0.35F + i * 2) * (1 - q);
            Vec3 g = base.add(f.scale(1.5 + Mth.cos(ang) * dist)).add(r.scale(Mth.sin(ang) * dist));
            double y = Mth.lerp(q * q * (3 - 2 * q), base.y + 0.10, to.y) + 0.9 * Mth.sin(q * Mth.PI) * (0.6 + 0.3 * i) + wob;
            Vec3 p = new Vec3(Mth.lerp(q * q, g.x, to.x), y, Mth.lerp(q * q, g.z, to.z));
            path.add(p.x, p.y, p.z, thick * (0.17F - 0.09F * q) * Math.min(1, 0.25F + k * 0.18F), 1);
        }
        if (path.size() > 2) d.ribbon(s, path);
    }

    // ------------------------------------------------------------ 刃の置き方

    /** 刃先の向きと刃（切る側）の向きから、模型の姿勢を作る。模型は +Z=切っ先 +Y=棟 */
    private static Quaternionf basis(Vec3 dir, Vec3 edge) {
        Vec3 z = dir.normalize(), y = edge.scale(-1);
        y = y.subtract(z.scale(y.dot(z))).normalize();
        Vec3 x = y.cross(z);
        return new Matrix3f(new Vector3f((float) x.x, (float) x.y, (float) x.z), new Vector3f((float) y.x, (float) y.y, (float) y.z), new Vector3f((float) z.x, (float) z.y, (float) z.z)).getNormalizedRotation(new Quaternionf());
    }

    /** 横一文字の刃の角度。0=正面 正=右 */
    private static float yokogiri(float age) {
        if (age < NAGI - 1.4F) return 128;
        if (age < NAGI + 1) return Mth.lerp(CoreCurve.smooth((age - NAGI + 1.4F) / 2.4F), 128, -52);
        return -52 - 66 * CoreCurve.out((age - NAGI - 1) / 5F);
    }

    /** 真っ向の刃の角度。0=正面 90=真上 */
    private static float tatewari(float age) {
        if (age < KARATAKE - 3) return 142;
        if (age < KARATAKE) {
            float k = (age - KARATAKE + 3) / 3;
            return Mth.lerp(k * k * k, 142, -5);
        }
        // 食い込んで、わずかに震える
        return -5 + 1.4F * (float) Math.exp(-(age - KARATAKE) * 0.45F) * Mth.sin((age - KARATAKE) * 2.6F);
    }

    /** 右 r・上・前 f の組で向きを作る */
    private static Vec3 muki(Vec3 f, Vec3 r, double right, double up, double fwd) {
        return r.scale(right).add(0, up, 0).add(f.scale(fwd));
    }

    private static Quaternionf nagiPose(Vec3 f, Vec3 r, float deg) {
        float a = deg * Mth.DEG_TO_RAD, tan = (float) Math.tan(KATAMUKI * Mth.DEG_TO_RAD);
        return basis(muki(f, r, Mth.sin(a), -Mth.sin(a) * tan, Mth.cos(a)), muki(f, r, -Mth.cos(a), Mth.cos(a) * tan, Mth.sin(a)));
    }

    private static Quaternionf tatePose(Vec3 f, Vec3 r, float deg) {
        float a = deg * Mth.DEG_TO_RAD;
        return basis(muki(f, r, 0.02, Mth.sin(a), Mth.cos(a)), muki(f, r, 0, -Mth.cos(a), Mth.sin(a)));
    }

    /** 刃の姿勢。時刻だけで決まる */
    private static Quaternionf ha(Vec3 f, Vec3 r, float age) {
        if (age < MIZU - 5) {
            // 裂け目の上へ平らに差し出す。打たれるたびに切っ先が沈む
            float dip = 0;
            for (int i = 0; i < 3; i++) {
                float a = age - TSUCHI[i];
                if (a >= 0) dip = (float) Math.exp(-a * 0.42F) * Mth.cos(a * 0.9F) * (0.10F + 0.02F * i);
            }
            return basis(muki(f, r, 0.03, 0.05 - dip, 1), muki(f, r, -0.97, 0.22, 0));
        }
        Quaternionf uchi = basis(muki(f, r, 0.03, 0.05, 1), muki(f, r, -0.97, 0.22, 0)), tatsu = basis(muki(f, r, 0.10, 1, 0.14), muki(f, r, -1, 0.10, 0.06));
        if (age < MIZU + 1) return uchi.slerp(tatsu, smooth((age - MIZU + 5) / 6F));
        if (age < NAGI - 6) return tatsu;
        if (age < NAGI - 1.5F) return tatsu.slerp(nagiPose(f, r, 128), smooth((age - NAGI + 6) / 4.5F));
        if (age < NAGI + 6) return nagiPose(f, r, yokogiri(age));
        if (age < KARATAKE - 3) return nagiPose(f, r, yokogiri(age)).slerp(tatePose(f, r, 142), smooth((age - NAGI - 6) / (KARATAKE - 9F - NAGI)));
        return tatePose(f, r, tatewari(age));
    }

    // ------------------------------------------------------------ 刃

    /** 手に握られた一振り。どの視点でも世界の層に描く（十四ブロックは手元の層に入らない） */
    private static final class Katana {
        final FxContext c;
        final Vec3 f, r;
        final float size;
        final FxModel ha = new FxModel("jutsu/kurogane"), tsuka = new FxModel("jutsu/kurogane_tsuka");
        private final FxStyle tetsu = ha.skin(TETSU).lit(0.55F).glow(0).bloom(0.2F).fresnel(0.25F, 0.3F).front(), yaki = ha.skin(AKA).glow(0.85F).bloom(1.0F).lit(0).front();
        private final FxStyle sabi = ha.skin(SABI_IRO).flow("noise", 0.5F).lit(0.8F).glow(0).bloom(0).front(), e = tsuka.plain().lit(0.8F).glow(0).bloom(0).front();
        private final FxPose p = new FxPose(), q = new FxPose(), pose = new FxPose();
        private final FxAnchor right, left;
        private final Entity who;
        Vec3 nigiri;

        Katana(FxContext c, Vec3 f, float size) {
            this.c = c;
            this.f = f;
            this.size = size;
            r = new Vec3(-f.z, 0, f.x);
            right = c.bone("hand_r");
            left = c.bone("hand_l");
            who = c.entity();
            nigiri = c.pos.add(0, 1, 0).add(f.scale(0.8));
            ha.play("kurogane/tanren");
        }

        private Vec3 world(FxDraw d, FxPose a) {
            if (!a.view) return a.pos();
            // 一人称の手: 視点の座標を世界へ直す
            var cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
            Vector3f u = cam.getUpVector(), l = cam.getLeftVector(), n = cam.getLookVector();
            Vec3 v = a.pos();
            return cam.getPosition().add(-l.x * v.x + u.x * v.y - n.x * v.z, -l.y * v.x + u.y * v.y - n.y * v.z, -l.z * v.x + u.z * v.y - n.z * v.z);
        }

        void draw(FxDraw d, float age) {
            boolean fp = who != null && FxAnchor.firstPerson(who);
            Vec3 at = nigiri;
            if (right.resolve(d.partial(), p) && left.resolve(d.partial(), q)) at = world(d, p).lerp(world(d, q), 0.40);
            nigiri = at;
            float hot = netsu(age), rust = smooth((age - SABI) / 9F), gone = smooth((age - SABI - 7) / (KAERU - SABI - 7F));
            pose.set(false, at.x, at.y, at.z);
            pose.rot.set(ha(f, r, age));
            // 一人称では、手元の太さが目をふさがないように細身に描く
            float thin = fp ? 0.62F : 1, k = 2 * size;
            float born = smooth((age + 1) / 3F);
            FxDraw o = d.anchor(pose).scale(thin * born, thin * born, 1);
            ha.draw(o, k, tetsu.erode(Math.max(gone, 0)));
            if (rust > 0) ha.draw(d.anchor(pose).scale(thin * 1.012F, thin * 1.012F, 1), k, sabi.erode(Math.max(1 - rust, gone)).bias(0.02F));
            if (hot > 0.01F) ha.draw(d.anchor(pose).scale(thin * born * 1.01F, thin * born * 1.01F, 1), k, yaki.heat(1.0F + 1.5F * hot).alpha(clamp(hot * 1.7F)).bias(0.01F));
            float t = (fp ? 0.55F : 1.55F) * size;
            tsuka.draw(d.anchor(pose), t, e.erode(Math.max(1 - smooth(age / 4F), smooth((age - KAERU + 9) / 10F))));
        }

        /** 刃の熱さ 0..1。打たれると火花で一瞬明るみ、段々冷め、焼き入れで消える */
        static float netsu(float age) {
            if (age >= MIZU) return 0.55F * (1 - clamp((age - MIZU) / 3.5F));
            float h = 1 - 0.14F * clamp(age / MIZU);
            for (int i = 0; i < 3; i++) {
                float a = age - TSUCHI[i];
                if (a >= 0) h = Math.min(1, 0.55F + 0.45F * (float) Math.exp(-a * 0.35F));
            }
            return h;
        }

        /** 刃の上の点。t=0 根元 1 切っ先 */
        Vec3 at(float t) {
            float x = Mth.clamp(t, 0, 1) * 4;
            int i = Math.min(3, (int) x);
            Vec3 a = ha.at("ha" + i), b = ha.at("ha" + (i + 1));
            return a == null || b == null ? nigiri.add(f.scale(1 + 12 * t)) : a.lerp(b, x - i);
        }

        /** 刃（切る側）の向き */
        Vec3 edge() {
            Vector3f v = new Vector3f(0, -1, 0).rotate(pose.rot);
            return new Vec3(v.x, v.y, v.z);
        }
    }

    // ------------------------------------------------------------ 鍛え → 焼き入れ → 構え

    private static void tanren(FxContext c) {
        Vec3 f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x), base = c.pos;
        Katana k = new Katana(c, f, c.scale);
        Tatara t0 = new Tatara(c, base, f);
        if (c.mine()) Stage.quiet(98);
        Stage.sky(base, 110, KAJIBA, 5, MIZU - 5, 8).glowAt(base.add(f.scale(60)));
        c.after(MIZU + 1, () -> Stage.sky(base, 110, HAGANE, 8, KARATAKE - MIZU + 6, 26));
        Stage.shine(() -> base.add(f.scale(2)).add(0, 0.4, 0), 24, HI, 1.0F, 3, MIZU - 5, 5);

        FxStyle kawa = FxStyle.tile("flow", "noise").uvA(2.5F, 1).scrollA(-0.13F, 0).warp(0.4F).ramp(AKA).heat(1.5F).glow(0.7F).bloom(0.9F).soft(0.2F).edge(0.22F, 0.3F);
        FxPath path = new FxPath();
        c.draw(KAERU + 4, (d, t, age) -> {
            float shut = smooth((age - MIZU) / 5F);
            t0.draw(d, 1 - smooth((age - KAERU + 14) / 14F), 1 - shut, age);
            k.draw(d, age);
            // 川は切っ先へ流れこみ、刃を伸ばす
            float on = 1 - smooth((age - TSUCHI[2]) / 5F);
            if (on > 0.05F) for (int i = 0; i < 3; i++) kawa(d, kawa.erode(1 - on), path, base, f, r, k.at(0.92F), i, age + 30, 1, 1.25F * on + 0.1F);
            if (age < MIZU) d.light(k.at(0.4F), 11, HI, 2.4F * Katana.netsu(age));
        });
        c.emit("fire_ember").ramp(AKA).at(t0.mid).box(0.8F, 0.1F, 2.0F).upward(16).speed(0.08F, 0.24F).gravity(-0.002F).turbulence(0.014F, 0.5F).drag(0.98F).life(18, 36).size(0.03F, 0.08F).alpha(Curve.HOLD_FADE).rate(5, MIZU);
        c.emit("fire_tongue").ramp(AKA).at(t0.mid.add(0, 0.25, 0)).box(0.35F, 0.05F, 1.9F).upward(8).speed(0.03F, 0.09F).life(7, 13).size(0.28F, 0.55F).alpha(Curve.HOLD_FADE).rate(1.6F, MIZU - 2);
        for (int i = 0; i < 3; i++) {
            int n = i;
            c.after(TSUCHI[i], () -> tsuchi(c, k, n));
        }
        c.after(MIZU, () -> mizu(c, k, t0));
        hamon(c, k);
        satetsu(c, k);
        c.after(NAGI - 1, () -> NkSounds.play(c.level, base.add(0, 1.4, 0), "saton.kurogane.nagi", 4F, 1));
        c.after(SABI, () -> NkSounds.play(c.level, k.at(0.2F), "saton.kurogane.kuzureru", 3F, 1));
        if (c.entity() instanceof LivingEntity e) cuts(e, c, f, r, k);
    }

    /** 見えない槌。火花が花の形に開く */
    private static void tsuchi(FxContext c, Katana k, int n) {
        float s = 1 + 0.28F * n;
        Vec3 at = k.at(new float[] {0.35F, 0.40F, 0.48F}[n]);
        NkSounds.play(c.level, at, n == 0 ? "saton.kurogane.tsuchi1" : n == 1 ? "saton.kurogane.tsuchi2" : "saton.kurogane.tsuchi3", 4F, 1);
        FxScreen.shake(0.45F + 0.14F * n, 7, at, 40);
        FxScreen.flash(0xFFD08A, (0.22F + 0.06F * n) * FxScreen.near(at, 40), 3);
        Stage.shine(() -> at, 46, 0xFFC070, 1.3F + 0.4F * n, 0, 2, 6);
        if (c.mine()) {
            FxScreen.radialBlur(0.22F, 4);
            if (n == 2) Stage.kage(HI_KAGE, () -> at);
        }
        // 花: 尖った花弁を二重に。刃の平らな面の上に咲く
        FxStyle hana = FxStyle.tile("flow", "noise").uvA(1, 1).calm(0.6F).ramp(AKA).heat(1.8F).glow(0.9F).bloom(1.1F).edgeSoft(0.1F);
        float turn = 23 * n;
        c.draw(9, (d, t, age) -> {
            float o = CoreCurve.out(age / 5F), er = smooth((age - 2.5F) / 6.5F);
            d.at(at).rotY(turn).petals(hana.erode(er), 11 + 2 * n, 0.15F, (1.7F + 0.5F * n) * o, 0.30F * s, 22, 10, 0.1F, 1.5F, er);
            d.at(at).rotY(turn + 15).petals(hana.erode(er), 8 + n, 0.1F, (1.3F + 0.4F * n) * o, 0.24F * s, 52, 24, 0.1F, 1.9F, er);
        });
        FxStyle flare = FxStyle.flare().ramp(AKA).heat(2.2F).glow(1).bloom(1.4F), ring = FxStyle.ring(0.93F, 0.045F).ramp(AKA).heat(1.5F).glow(1).bloom(0.9F);
        c.draw(6, (d, t, age) -> {
            d.billboard(flare.alpha(1 - t * t), at, (1.9F + 0.6F * n) * (1 - 0.6F * t), 14 * n + 8 * age);
            d.at(at).floor(ring.alpha(1 - t), (0.6F + 3.4F * CoreCurve.out(t)) * s, (0.6F + 3.4F * CoreCurve.out(t)) * s);
            d.warpRing(at, 5 * s, CoreCurve.out(t), 0.2F, 0.5F * (1 - t));
        });
        // 尾を引いて弧を描く火花。地面で跳ねる
        c.emit(FxStyle.spark()).ramp(AKA).heat(2.0F).glow(1).bloom(1.2F).at(at).upward(78).speed(0.22F, 0.62F).lift(0.08F).gravity(0.035F).drag(0.97F).bounce(0.45F).life(12, 28).size(0.028F, 0.06F).streak(3.2F).core().burst(70 + 30 * n);
        c.emit("fire_ember").ramp(AKA).at(at).sphere(0.3F).outward().lift(0.08F).speed(0.05F, 0.22F).drag(0.93F).turbulence(0.012F, 0.5F).life(16, 36).size(0.04F, 0.09F).alpha(Curve.HOLD_FADE).burst(26);
        // 剥がれた黒い鉄の皮
        c.emit("rock_chip_2").ramp(SATETSU).lit(0.7F).at(at).upward(65).speed(0.12F, 0.34F).gravity(0.045F).bounce(0.3F).life(18, 32).size(0.04F, 0.10F).spin(-20, 20).burst(12);
    }

    /** 焼き入れ。火が一気に白い湯気に変わる */
    private static void mizu(FxContext c, Katana k, Tatara t0) {
        NkSounds.play(c.level, t0.mid, "saton.kurogane.mizu", 4F, 1);
        FxScreen.shake(0.25F, 8, t0.mid, 30);
        for (int i = 0; i < 9; i++) {
            float q = i / 8F;
            c.emit("smoke_steam").ramp(YUGE).matte().at(k.at(q)).sphere(0.3F).outward().lift(0.05F).speed(0.05F, 0.20F).drag(0.90F).turbulence(0.01F, 0.4F).life(12, 26).size(0.5F, 1.1F).sizeCurve(Curve.POP).alpha(0.8F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.15F, 1, 1)).burst(3);
        }
        FxGround g = FxGround.around(c.level, t0.mid, 9);
        FxStyle wa = FxStyle.tile("flow", "noise").uvA(10, 1).ramp(YUGE).matte().soft(0.4F).edge(0, 0.4F);
        c.draw(18, (d, t, age) -> {
            float q = 0.8F + 7.5F * CoreCurve.out(t);
            d.groundRing(wa.alpha(0.85F).erode(t * t), t0.mid, q, q + 1.6F, 1.7F * (1 - t), g);
        });
        for (int i = 0; i < 22; i++) {
            float a = Mth.TWO_PI * i / 22;
            Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
            c.emit("smoke_steam").ramp(YUGE).matte().at(t0.mid.add(o.scale(0.7)).add(0, 0.3, 0)).sphere(0.3F).dir(o.add(0, 0.12, 0), 14).speed(0.16F, 0.44F).drag(0.88F).life(16, 34).size(0.7F, 1.5F).sizeCurve(Curve.POP).alpha(0.7F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.12F, 1, 1)).burst(2);
        }
        c.emit("water_droplet").ramp(FxRamp.WATER).at(t0.mid).sphere(0.6F).upward(40).speed(0.2F, 0.5F).gravity(0.05F).life(14, 24).size(0.03F, 0.08F).burst(24);
    }

    /** 刃文を、根元から切っ先へ光が走る */
    private static void hamon(FxContext c, Katana k) {
        int from = MIZU + 3;
        FxStyle line = FxStyle.strip().ramp(FxRamp.WHITE).heat(1.6F).glow(1).bloom(1.3F).edge(0.1F, 0.4F).front(), flare = FxStyle.flare().ramp(FxRamp.WHITE).heat(1.8F).glow(1).bloom(1.4F).front();
        FxPath path = new FxPath();
        c.after(from, () -> NkSounds.play(c.level, k.at(0.5F), "saton.kurogane.hamon", 3F, 1));
        c.draw(from, NAGI - from, (d, t, age) -> {
            float run = smooth(age / 7F), tail = smooth((age - 3) / 9F), w = 0.30F * k.size;
            Vec3 e = k.edge();
            path.clear();
            for (int i = 0; i <= 26; i++) {
                float q = Mth.lerp(i / 26F, tail * 0.98F, run);
                Vec3 p = k.at(q).add(e.scale(w + 0.06 * Mth.sin(q * 40)));
                path.add(p.x, p.y, p.z, 0.055F * (0.3F + 0.7F * i / 26F), 1);
            }
            if (run - tail > 0.03F) d.ribbon(line, path);
            if (age < 13) {
                float end = clamp((age - 7) / 6F);
                Vec3 p = k.at(run).add(e.scale(w));
                d.billboard(flare.alpha(1 - end), p, 0.7F + 1.7F * smooth((age - 5) / 3F) * (1 - end), 20 * age);
                d.light(p, 8, 0xDDE8FF, 1.8F * (1 - end));
            }
        });
    }

    /** 錆びて、根元から順に砂鉄へ還る。細い砂の糸が指のあいだから落ちる */
    private static void satetsu(FxContext c, Katana k) {
        c.every(KAERU, t -> {
            if (t < SABI) return;
            float q = (t - SABI) / (float) (KAERU - SABI);
            for (int i = 0; i < 9; i++) {
                float at = c.rand(0, 1);
                c.emit("sand_grain").ramp(i % 3 == 0 ? SATETSU : SABI_IRO).lit(0.8F).at(k.at(at)).sphere(0.25F).upward(180).speed(0.005F, 0.03F).gravity(0.02F).turbulence(0.004F, 0.4F).life(14, 26).size(0.03F, 0.09F).pickFrame().burst(1 + Math.round(3 * q));
            }
            if (t % 3 == 0) c.emit("smoke_sand").ramp(SABI_IRO).matte().at(k.at(c.rand(0.1F, 0.95F))).sphere(0.3F).upward(170).speed(0.01F, 0.05F).life(14, 26).size(0.4F, 0.9F).alpha(0.45F, Curve.BELL).burst(1);
        });
        FxAnchor hand = c.bone("hand_r");
        c.after(SABI + 8, () -> c.emit("sand_grain").ramp(SATETSU).lit(0.7F).at(hand).sphere(0.08F).upward(180).speed(0.01F, 0.03F).gravity(0.022F).life(12, 18).size(0.02F, 0.05F).pickFrame().rate(5, 26));
    }

    // ------------------------------------------------------------ 横一文字

    private static void nagi(FxContext c) {
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x), eye = at.add(0, 1.25, 0);
        float reach = (float) TODOKU * c.scale;
        FxScreen.shake(0.8F, 10, at, 60);
        FxStyle kuro = FxStyle.tile("flow", "noise").uvA(3, 1).scrollA(-0.05F, 0).calm(0.3F).ramp(TETSU).heat(0.55F).glow(0).bloom(0).lit(0.3F).edgeSoft(0.15F), shiro = FxStyle.strip().ramp(FxRamp.WHITE).heat(1.5F).glow(1).bloom(1.1F).edgeSoft(0.1F);
        c.draw(13, (d, t, age) -> {
            // 刃が掃いた扇。合図は刃が正面にある時に届く
            float head = yokogiri(NAGI + age), tail = Mth.lerp(smooth(age / 7F), 128, head), er = smooth((age - 3) / 10F);
            d.at(eye).face(f).rotZ((float) KATAMUKI).slash(kuro.alpha(0.92F).erode(0.08F + 0.92F * er), reach * 0.42F, reach * 1.0F, tail, head);
            d.at(eye).face(f).rotZ((float) KATAMUKI).slash(shiro.alpha(1 - er).erode(er), reach * 0.975F, reach * 1.025F, tail, head);
        });
        // 刃風に乗った砂鉄
        for (int i = 0; i < 26; i++) {
            float a = Mth.lerp(i / 25F, 118, -112) * Mth.DEG_TO_RAD, q = reach * c.rand(0.45F, 1.0F);
            Vec3 o = r.scale(Mth.sin(a)).add(f.scale(Mth.cos(a))), p = at.add(o.scale(q)), go = r.scale(-Mth.cos(a)).add(f.scale(Mth.sin(a)));
            p = new Vec3(p.x, KuroganeOotachi.plane(at, f, p.x, p.z), p.z);
            c.emit("sand_grain").ramp(SATETSU).lit(0.6F).at(p).sphere(0.4F).dir(go.add(o.scale(0.25)), 14).speed(0.2F, 0.7F).drag(0.92F).gravity(0.012F).life(10, 24).size(0.04F, 0.11F).streak(2.2F).pickFrame().burst(6);
            if (i % 3 == 0) c.emit("smoke_sand").ramp(c.dustRamp(p)).matte().at(new Vec3(p.x, at.y + 0.2, p.z)).box(0.8F, 0.1F, 0.8F).dir(o, 30).speed(0.1F, 0.35F).drag(0.88F).life(14, 28).size(0.7F, 1.5F).alpha(0.55F, Curve.BELL).burst(1);
        }
        if (c.param(0, 0) > 0) {
            List<List<BlockPos>> parts = KuroganeOotachi.kiru(c.level, at, f, reach);
            if (!parts.isEmpty()) {
                Zureru.start(c, at, f, parts);
                c.after(4, () -> NkSounds.play(c.level, at.add(f.scale(7)).add(0, 3, 0), "saton.kurogane.zureru", 4F, 1));
            }
        }
    }

    // ------------------------------------------------------------ 真っ向

    private static void karatake(FxContext c) {
        Vec3 at = c.pos, f = c.dir.multiply(1, 0, 1).normalize(), r = new Vec3(-f.z, 0, f.x);
        float reach = (float) TODOKU * c.scale;
        Vec3 mid = at.add(f.scale(reach * 0.62));
        NkSounds.play(c.level, mid, "saton.kurogane.karatake", 4F, 1);
        FxScreen.shake(1.0F, 18, mid, 60);
        FxScreen.flash(0xFFFFFF, 0.25F * FxScreen.near(at, 50), 3);
        if (c.mine()) {
            Stage.kage(KURO_KAGE, () -> mid);
            FxScreen.radialBlur(0.4F, 6);
        }
        FxGround g = FxGround.around(c.level, at.add(f.scale(reach / 2)), reach / 2 + 5);
        FxStyle kuro = FxStyle.tile("flow", "noise").uvA(3, 1).calm(0.3F).ramp(TETSU).heat(0.5F).glow(0).bloom(0).lit(0.3F).edgeSoft(0.15F), shiro = FxStyle.strip().ramp(FxRamp.WHITE).heat(1.5F).glow(1).bloom(1.1F).edgeSoft(0.1F);
        c.draw(9, (d, t, age) -> {
            float tail = Mth.lerp(smooth(age / 5F), -138, 0), er = smooth((age - 1) / 8F);
            d.at(at.add(0, 1.2, 0)).face(f).rotZ(90).slash(kuro.alpha(0.9F).erode(0.08F + 0.92F * er), reach * 0.45F, reach, tail, 5);
            d.at(at.add(0, 1.2, 0)).face(f).rotZ(90).slash(shiro.alpha(1 - er).erode(er), reach * 0.975F, reach * 1.03F, tail, 5);
        });
        // 割れ目の両側へ、土の壁がめくれて走る
        FxRamp dust = c.dustRamp(mid);
        for (int i = 0; i < 13; i++) {
            float z = 2.2F + (reach - 1.4F) * i / 12F;
            int late = i / 4;
            for (int side = -1; side <= 1; side += 2) {
                Vec3 p = at.add(f.scale(z)).add(r.scale(side * 1.1)), o = r.scale(side);
                Vec3 q = new Vec3(p.x, g.height(p.x, p.z) + 0.2, p.z);
                c.emit("smoke_billow").ramp(dust).matte().at(q).box(0.5F, 0.2F, 0.5F).dir(o.add(0, 0.55, 0), 18).speed(0.18F, 0.45F).gravity(0.008F).drag(0.88F).life(16, 32).size(0.8F, 1.7F).sizeCurve(Curve.POP).alpha(0.85F, Curve.HOLD_FADE).erode(Curve.of(0, 0, 0.35F, 0.1F, 1, 1)).after(late).burst(2);
                c.emit("sand_grain").ramp(SATETSU).lit(0.7F).at(q).sphere(0.3F).dir(o.scale(0.6).add(0, 1, 0), 22).speed(0.2F, 0.6F).gravity(0.045F).life(14, 30).size(0.05F, 0.13F).streak(1.2F).pickFrame().after(late).burst(6);
                FxStyle ita = FxStyle.block(c.level.getBlockState(BlockPos.containing(q.x, q.y - 0.6, q.z)), BlockPos.containing(q.x, q.y - 0.6, q.z)).lit(1).glow(0).bloom(0);
                float h = 0.5F + 0.55F * SunaNami.hash(i * 2 + side + 9), lean = side;
                c.draw(late, 40, (d, t, age) -> {
                    float up = CoreCurve.back(age / 5F) * (1 - smooth((age - 28) / 12F));
                    d.at(q.add(0, -h * 1.1 + h * 0.9 * up, 0)).face(f).rotZ(-lean * 28 * up).box(ita, 0.24F, h, 0.42F);
                });
            }
        }
        FxStyle ring = FxStyle.tile("flow", "noise").uvA(12, 1).ramp(dust).matte().soft(0.4F).edge(0, 0.35F);
        c.draw(20, (d, t, age) -> {
            float q = 1 + 5.5F * CoreCurve.out(t);
            d.groundRing(ring.alpha(0.8F).erode(t * t), mid, q, q + 1.4F, 0.8F * (1 - t), g);
        });
        c.debris(mid, UP, 40, 0.55F, 18, 0.25F);
    }

    // ------------------------------------------------------------ カット割り

    private static void cuts(LivingEntity e, FxContext c, Vec3 f, Vec3 r, Katana k) {
        Vec3 b = c.pos;
        CutList l = CutList.of(e, JutsuRank.A);
        // 序: 裂け目ごしに、火に照らされた顔を見上げる
        l.cut(TSUCHI[0]).from(l.me(-1.0, 0.35, 3.4)).to(l.me(-0.8, 0.45, 2.9)).look(l.me(0, 1.25, 0)).roll(4, 2).fov(-0.04F, -0.08F);
        // 一打: 真横。火花の花
        l.cut(TSUCHI[1] - TSUCHI[0]).from(l.me(5.0, 1.3, 2.6)).to(l.me(4.6, 1.2, 2.4)).look(l.me(0, 1.1, 1.7)).fov(-0.04F, 0).roll(-4, -1);
        // 二打: 真上から
        l.cut(TSUCHI[2] - TSUCHI[1]).from(l.me(-1.2, 6.6, 1.2)).to(l.me(-0.9, 7.2, 1.6)).look(l.me(0, 0.8, 3.4)).roll(-14, -8).fov(0, 0.04F);
        // 三打: 切っ先の先から。刃がこちらへ伸びてくる
        l.cut(MIZU - TSUCHI[2]).from(l.me(1.9, 0.75, 10.5)).to(l.me(2.6, 0.8, 13.2)).look(l.me(0.2, 1.3, 4)).lookTo(l.me(0, 1.5, 3)).fov(0.05F, 0.12F).roll(3, 0);
        // 立つ: 足もとから、十四ブロックの刃を見上げる
        l.cut(NAGI - 3 - MIZU).from(l.me(-2.4, 0.30, 4.4)).to(l.me(-3.0, 0.25, 5.4)).look(l.me(0.2, 4.0, 0)).lookTo(l.me(0.7, 6.6, 0)).fov(0.18F, 0.30F).roll(-7, -2).wipe(Sakuga.Wipe.HARAI, 6, 0xE8ECEE);
        // 薙ぐ: 刃がレンズのすぐ上を渡る
        l.cut(5).from(l.me(0.9, 0.42, 5.0)).to(l.me(0.8, 0.40, 4.5)).look(l.me(0, 1.55, 0)).fov(0.16F, 0.10F).roll(6, 2);
        // 画が二つに割れて、斬られた物が滑り落ちる
        int side = l.side(b.add(f.scale(7)).add(0, 3, 0), 5, 4, 14, b);
        l.cut(KARATAKE - 4 - NAGI - 2).from(l.me(side * 3.2, 1.7, -4.6)).to(l.me(side * 2.9, 1.9, -5.4)).look(l.me(0, 2.9, 8)).fov(0.18F, 0.22F).roll(-2, 0).wipe(Sakuga.Wipe.KIRI, 8, 0xFFFFFF);
        // 真っ向
        l.cut(SABI + 2 - KARATAKE + 4).from(l.me(-8.0, 2.0, 4.6)).to(l.me(-9.0, 2.5, 5.4)).look(l.me(0, 3.8, 3.4)).lookTo(l.me(0, 1.7, 5.6)).fov(0.14F, 0.10F).roll(5, 1);
        // 残心: 刃が先まで錆びて、砂に還っていくのを見送る
        l.cut(KAERU - SABI - 4).from(l.me(-2.0, 1.75, -1.9)).to(l.me(-1.8, 1.65, -1.5)).look(l.me(0.5, 0.95, 4.0)).ease(CutList::linear).fov(0.02F, -0.04F);
        l.out(9);
        c.after(NAGI - 3, () -> Stage.hush(3));
        if (c.mine()) c.after(NAGI, () -> Sakuga.hold(3, 0.05F));
        l.gaze(0, 5, () -> b.add(f.scale(5)).add(0, 0.9, 0), 0.75F).gaze(MIZU - 4, 8, () -> b.add(f.scale(7)).add(0, 4.6, 0), 0.8F, 0, 0.2F).gaze(MIZU + 5, 6, () -> b.add(f.scale(6)).add(0, 6.2, 0), 0.8F, -3, 0.1F)
            .gaze(NAGI - 6, 4, () -> b.add(f.scale(10)).add(r.scale(3)).add(0, 2, 0), 0.8F, 4, 0).gaze(NAGI, 4, () -> b.add(f.scale(10)).add(r.scale(-3.5)).add(0, 2.4, 0), 0.8F, -5, 0.3F).gaze(NAGI + 6, 5, () -> b.add(f.scale(10)).add(0, 3, 0), 0.7F, 0, 0)
            .gaze(KARATAKE - 1, 3, () -> b.add(f.scale(7)).add(0, 0.2, 0), 0.8F, 0, 0.3F).gaze(SABI + 6, 8, () -> k.nigiri.add(f.scale(2.4)), 0.6F).gaze(KAERU, 9, null, 0);
        l.play();
    }
}
