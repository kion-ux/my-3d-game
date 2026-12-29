package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxCapture;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.model.BoneSources;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.pack.teiban.Keiraku;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static dev.kiso.ninkai.jutsu.pack.teiban.Keiraku.HI;
import static dev.kiso.ninkai.jutsu.pack.teiban.Keiraku.ZENBU;

/**
 * 題: 人の体を、夜の家のように見る。
 * 体が夜の色に沈み、中に吊られた五つの丸提灯と、灯から灯へ渡る金の道だけが透ける。
 * 突いた灯は、炎が指と逆へひとなびきして消え、紙が灰色に冷え、白い煙が一本のぼる。その先の道も灰になる。
 * 三つで体じゅうの紐が締まり、五つで足元の明かりの輪が縮んで落ちる。
 */
public final class KeirakuFx {
    private static final FxRamp KIN = FxRamp.stops(0F, 0x5A2A06, 0.35F, 0xE08A1C, 0.7F, 0xFFD878, 1F, 0xFFFBE4), HONOO = FxRamp.stops(0F, 0x7A1E06, 0.35F, 0xF07A18, 0.7F, 0xFFD070, 1F, 0xFFFFF0),
        YORU = FxRamp.stops(0F, 0x05060F, 0.5F, 0x10142C, 0.85F, 0x27305C, 1F, 0x6A78B8), KEMURI = FxRamp.stops(0F, 0x5A5C6A, 0.4F, 0xB4B6C2, 1F, 0xFFFFFF), HAI = FxRamp.stops(0F, 0x24242C, 0.6F, 0x6A6A74, 1F, 0xB0B0B8),
        FUCHI = FxRamp.stops(0F, 0x141C48, 0.5F, 0x3A4C9C, 1F, 0x9CB4FF), SUMI = FxRamp.stops(0F, 0x050408, 0.6F, 0x1C1822, 1F, 0x5A5266), AKA = FxRamp.stops(0F, 0x3A0606, 0.45F, 0xA81C14, 0.8F, 0xE85A40, 1F, 0xFFD0B8);
    /** 灯のある骨と、骨の中の場所(px)。額 右肩 左肩 胸 腹 */
    private static final String[] HONE = {"head", "arm_r", "arm_l", "chest", "hips"};
    private static final float[][] PX = {{0, 5.4F, -2.6F}, {0, -0.4F, 0}, {0, -0.4F, 0}, {0, 1.6F, 0}, {0, 2.2F, 0}};
    /** 提灯の大きさ（額と胸をわずかに大きく） */
    private static final float[] OOKISA = {1.06F, 0.96F, 0.96F, 1.22F, 1.14F};
    private static final Map<Integer, Karada> MIERU = new HashMap<>();
    private static final Map<Integer, Yubi> YUBI = new HashMap<>();

    private KeirakuFx() {}

    public static void register() {
        FxRegistry.registerEntity("fuuin/keiraku/hi", (JutsuZone e) -> new Karada(e));
        FxRegistry.register("fuuin/keiraku/kamae", KeirakuFx::kamae);
        FxRegistry.register("fuuin/keiraku/toku", c -> {
            Yubi y = YUBI.remove(c.entity() == null ? -1 : c.entity().getId());
            if (y != null) y.owari = Math.min(y.owari, y.toki + 8);
        });
        FxRegistry.register("fuuin/keiraku/kesu", KeirakuFx::kesu);
        FxRegistry.register("fuuin/keiraku/tatu", KeirakuFx::tatu);
        FxRegistry.register("fuuin/keiraku/tomosu", KeirakuFx::tomosu);
    }

    private static Vec3 me() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** 体の中の物を、見た目の位置と大きさを変えずに目の方へ寄せる割合。体の皮より手前に描けるので、透けて見える */
    private static float yose(Vec3 p, float hiku) {
        double l = p.distanceTo(me());
        return (float) (1 - Math.min(hiku, l * 0.55) / Math.max(0.01, l));
    }

    private static Vec3 yose(Vec3 p, Vec3 me, float k) {
        return me.add(p.subtract(me).scale(k));
    }

    // ------------------------------------------------------------ 構え

    private static void kamae(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Yubi mae = YUBI.remove(e.getId());
        if (mae != null) mae.kill();
        Yubi y = new Yubi(c, e, Math.round(c.param(0, 140)));
        YUBI.put(e.getId(), y);
        FxEngine.add(y);
        if (c.mine()) {
            FxScreen.vignette(0x05060F, 0.42F, 10, 26);
            FxScreen.wave(0.12F, 2, 8);
        }
        Vec3 o = e.position();
        FxStyle wa = FxStyle.brushRing(0.86F, 0.08F).ramp(KIN).glow(0.6F).bloom(0.35F).lit(0);
        FxGround g = c.ground(5);
        // 気の輪が足元から一度だけ広がり、触れた体が透ける
        c.draw(14, (d, t, a) -> d.groundRing(wa.alpha(0.8F * (1 - t)).erode(t * 0.6F), o, 4.6F * CoreCurve.out(t) - 0.35F * (1 - t), 4.6F * CoreCurve.out(t), 0.04F, g));
        c.emit("chakra_mote").ramp(KIN).glow(0.8F).bloom(0.4F).at(o.add(0, 0.1, 0)).ring(0.7F, 0.1F).lift(0.045F).speed(0.01F, 0.03F).drag(0.95F).life(14, 28).size(0.03F, 0.07F).burst(14);
    }

    /** 術者の、二本ずつの指先にともる小さな光 */
    private static final class Yubi extends FxNode {
        final FxContext c;
        final LivingEntity e;
        final FxAnchor[] te;
        final FxPose pose = new FxPose();
        final FxStyle hi = FxStyle.sprite("rousoku_hi").ramp(HONOO).glow(0.9F).bloom(0.7F).lit(0).soft(0).front(), ten = FxStyle.glow().ramp(KIN).glow(0.9F).bloom(0.6F).soft(0).front();
        int toki, owari;

        Yubi(FxContext c, LivingEntity e, int life) {
            super(-1);
            this.c = c;
            this.e = e;
            te = new FxAnchor[] {FxAnchor.bone(e, "item_r"), FxAnchor.bone(e, "item_l")};
            owari = life;
        }

        @Override
        protected void tick() {
            if (++toki >= owari || !e.isAlive() || e.isRemoved()) kill();
        }

        @Override
        public void render(FxDraw d, float age) {
            float a = Math.min(1, age / 5) * Mth.clamp((owari - age) / 6, 0, 1);
            for (int i = 0; i < 2; i++) {
                if (!te[i].resolve(d.partial(), pose)) continue;
                float f = 0.86F + 0.14F * Mth.sin(age * 0.9F + i * 2);
                d.anchor(pose).billboard(ten.alpha(0.55F * a * f), 0.11F, 0);
                d.anchor(pose).billboard(ten.alpha(0.9F * a), 0.035F, 0);
                d.anchor(pose).billboard(hi.frameAt((age / 11 + i * 0.4F) % 1).alpha(0.75F * a), 0.075F * f, 0);
            }
        }
    }

    // ------------------------------------------------------------ 透けた体

    private static final class Karada extends BodyFx<JutsuZone> {
        /** 道の一本: 通る骨の並びは {@link #miti}、どの灯が消えると灰になるか */
        static final int[] MOTO = {3, 0, 1, 2, 4, 4};
        static final int KIZAMI = 14;
        final FxModel[] tyoutin = new FxModel[HI];
        final FxStyle[] kami = new FxStyle[HI], hai = new FxStyle[HI];
        final FxStyle miti = FxStyle.strip().ramp(KIN).glow(1).bloom(0.55F).soft(0), nijimi = FxStyle.strip().ramp(KIN).heat(0.7F).glow(0.8F).bloom(0.5F).soft(0), sumi = FxStyle.strip().ramp(HAI).heat(0.6F).glow(0.12F).bloom(0).soft(0),
            honoo = FxStyle.sprite("rousoku_hi").ramp(HONOO).glow(1).bloom(0.9F).lit(0).soft(0), halo = FxStyle.glow().ramp(KIN).glow(0.9F).bloom(0.55F).soft(0), tubu = FxStyle.glow().ramp(KIN).heat(1.2F).glow(1).bloom(0.8F).soft(0),
            kemuri = FxStyle.tile("smoke", "noise").uvA(1.6F, 0.8F).scrollA(0, -0.02F).uvB(1, 1).ramp(KEMURI).glow(0.42F).bloom(0).lit(0.2F).edge(0.30F, 0.42F).edgeSoft(0.5F).soft(0), sin = FxStyle.glow().ramp(AKA).glow(0.9F).bloom(0.5F).soft(0),
            nerai = FxStyle.brushRing(0.80F, 0.10F).ramp(KIN).glow(0.8F).bloom(0.4F).lit(0).soft(0);
        /** 灯の明るさ 0..1 と、消えた・ともった時 */
        final float[] akari = {1, 1, 1, 1, 1}, mae = {1, 1, 1, 1, 1};
        final int[] kieta = {-99, -99, -99, -99, -99}, tomotta = {-99, -99, -99, -99, -99};
        final Vec3[] kiedokoro = new Vec3[HI], muki = new Vec3[HI];
        final FxPath path = new FxPath(), kage = new FxPath();
        final Matrix4f tmp = new Matrix4f();
        int bits;
        boolean ningen;
        float yami, yamiMae;

        Karada(JutsuZone e) {
            super(e);
            bits = (int) e.fxParam();
            for (int i = 0; i < HI; i++) {
                tyoutin[i] = new FxModel("jutsu/kei_hi").wind(0.1F);
                kami[i] = tyoutin[i].plain().lit(0).glow(0.85F).bloom(0.28F).soft(0);
                hai[i] = tyoutin[i].plain().lit(0.35F).glow(0.10F).bloom(0).soft(0).tint(0x7C7C88);
                akari[i] = mae[i] = 0;
                tomotta[i] = 3 + (HI - 1 - i) * 2;
            }
            Entity h = e.host();
            ningen = h != null && BoneSources.matrix(h, "arm_r", 1, tmp);
            if (h != null) MIERU.put(h.getId(), this);
        }

        boolean tomoru(int i) {
            return (bits >> i & 1) != 0;
        }

        /** 灯の、世界の中の場所 */
        Vec3 hi(Entity h, int i, float p) {
            if (ningen) return BoneSources.pos(h, HONE[i], p, PX[i][0], PX[i][1], PX[i][2]);
            return h instanceof LivingEntity l ? Keiraku.basyo(l, i, p) : h.getPosition(p).add(0, h.getBbHeight() * 0.6, 0);
        }

        /** k 番の道の、曲がり角 */
        private Vec3[] miti(Entity h, int k, float p) {
            Vec3 mune = hi(h, 3, p), hara = hi(h, 4, p);
            if (!ningen) return switch (k) {
                case 0 -> new Vec3[] {hara, hara.lerp(mune, 0.5), mune};
                case 1, 2, 3 -> new Vec3[] {mune, mune.lerp(hi(h, k - 1, p), 0.5).add(0, 0.05, 0), hi(h, k - 1, p)};
                default -> {
                    Vec3 s = h.getPosition(p).add(hi(h, k - 3, p).subtract(mune).multiply(0.6, 0, 0.6));
                    yield new Vec3[] {hara, hara.lerp(s, 0.5), s.add(0, 0.06, 0)};
                }
            };
            String s = k == 2 || k == 4 ? "_r" : "_l";
            return switch (k) {
                case 0 -> new Vec3[] {hara, BoneSources.pos(h, "torso", p, 0.7F, 2, 0), mune};
                case 1 -> new Vec3[] {mune, BoneSources.pos(h, "head", p, 0, 0, 0), hi(h, 0, p)};
                case 2, 3 -> new Vec3[] {mune, hi(h, k - 1, p), BoneSources.pos(h, "forearm" + s, p, 0, 0, 0), BoneSources.pos(h, "hand" + s, p, 0, -1, 0)};
                default -> new Vec3[] {hara, BoneSources.pos(h, "leg" + s, p, 0, 0, 0), BoneSources.pos(h, "shin" + s, p, 0, 0, 0), BoneSources.pos(h, "shin" + s, p, 0, -5.4F, 0)};
            };
        }

        @Override
        protected void update() {
            Entity h = e.host();
            int b = (int) e.fxParam();
            if (h != null && b != bits) {
                for (int i = 0; i < HI; i++) {
                    boolean x = (bits >> i & 1) != 0, y = (b >> i & 1) != 0;
                    if (x && !y) {
                        kieta[i] = age;
                        kiedokoro[i] = hi(h, i, 1);
                        muki[i] = kiedokoro[i].subtract(e.owner() == null ? me() : e.owner().getEyePosition()).normalize();
                    } else if (!x && y) tomotta[i] = age + (Integer.bitCount(b & ~bits) > 1 ? i * 3 : 0);
                }
                bits = b;
            }
            for (int i = 0; i < HI; i++) {
                mae[i] = akari[i];
                float m = tomoru(i) && age >= tomotta[i] ? 1 : 0;
                akari[i] += (m - akari[i]) * (m > 0 ? 0.34F : 0.62F);
            }
            yamiMae = yami;
            yami += ((HI - Integer.bitCount(bits)) / (float) HI - yami) * 0.2F;
        }

        @Override
        public void render(FxDraw d, float partial) {
            Entity h = e.host();
            if (h == null || FxAnchor.firstPerson(h)) return;
            float t = age - 1 + partial, a = (1 - e.fade(partial)) * CoreCurve.smooth(t / 6);
            if (a <= 0.01F) return;
            Vec3 me = me(), oo = h.getPosition(partial), mannaka = oo.add(0, h.getBbHeight() * 0.6, 0);
            if (me.distanceToSqr(mannaka) > 40 * 40) return;
            float kUra = yose(mannaka, 0.30F), k = yose(mannaka, 0.85F), y = Mth.lerp(partial, yamiMae, yami);
            // 体が夜の色に沈む。下から上へ染まる
            FxCapture sugata = FxCapture.entity(h, partial);
            if (!sugata.isEmpty()) {
                float take = h.getBbHeight() * 1.15F, nobori = CoreCurve.smooth(t / 9) * 1.5F;
                FxStyle s = FxStyle.ghost(sugata.texture).ramp(YORU).heat(0.66F - 0.26F * y).glow(0).bloom(0).fresnel(0, 0.5F).alpha((0.80F + 0.10F * y) * a), fuchi = FxStyle.ghost(sugata.texture).ramp(FUCHI).heat(0.9F).glow(0.8F).bloom(0.25F).fresnel(1, 0.55F).alpha((0.75F - 0.45F * y) * a);
                Vec3 q = yose(oo, me, kUra);
                FxDraw.Eaten someru = (lx, ly, lz) -> Mth.clamp((ly / take + 0.25F - nobori) * 2.5F, 0, 1);
                d.at(q).scale(kUra).captured(s, sugata, someru).captured(fuchi, sugata, someru);
            }
            Vec3[] hi = new Vec3[HI];
            float[] ak = new float[HI];
            for (int i = 0; i < HI; i++) {
                hi[i] = hi(h, i, partial);
                ak[i] = Mth.lerp(partial, mae[i], akari[i]);
            }
            for (int i = 0; i < 6; i++) if (ningen || i < 6) michi(d, h, i, partial, t, me, k, a, ak[MOTO[i]], ak);
            float yaw = h instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : h.getViewYRot(partial);
            for (int i = 0; i < HI; i++) akari(d, i, hi[i], ak[i], t, me, k, a, yaw, h.getBbHeight() / 1.8F);
            for (int i = 0; i < HI; i++) if (kiedokoro[i] != null) kemuri(d, i, hi[i], t - kieta[i], me, k, a);
            if (ak[3] > 0.05F) d.light(hi[3], 3.2F, 0xFFB450, 0.5F * a * (ak[0] + ak[1] + ak[2] + ak[3] + ak[4]) / HI);
        }

        /** 金の道。細い芯とにじみ、灯から先へ流れる粒 */
        private void michi(FxDraw d, Entity h, int n, float p, float t, Vec3 me, float k, float a, float iki, float[] ak) {
            FxPath s = FxPath.spline(miti(h, n, p), KIZAMI, Curve.ONE);
            if (n == 0) iki = Math.max(ak[3], ak[4]) * 0.5F + Math.min(ak[3], ak[4]) * 0.5F;
            float nobi = CoreCurve.smooth((t - 3 - (n == 0 ? 0 : 3)) / 8);
            for (int q = 0; q < 2; q++) {
                path.clear();
                kage.clear();
                for (int i = 0; i < s.size(); i++) {
                    float u = i / (float) (s.size() - 1);
                    if (u > nobi + 0.001F) break;
                    Vec3 w = yose(s.point(i), me, k);
                    float hosoku = 1 - 0.45F * u, nami = 0.85F + 0.3F * Mth.sin(u * 9 - t * 0.35F + n), sub = 1 - 0.55F * Mth.clamp(1 - iki, 0, 1);
                    path.add(w.x, w.y, w.z, (q == 0 ? 0.060F : 0.0135F) * hosoku * nami * k * sub, 1);
                    kage.add(w.x, w.y, w.z, 0.010F * hosoku * k, 1);
                }
                if (path.size() < 2) return;
                if (iki > 0.03F) d.ribbon((q == 0 ? nijimi : miti).alpha((q == 0 ? 0.34F : 0.95F) * a * iki), path);
                if (q == 1 && iki < 0.97F) d.ribbon(sumi.alpha(0.75F * a * (1 - iki)), kage);
            }
            if (iki < 0.4F || nobi < 1) return;
            for (int i = 0; i < 3; i++) {
                float u = Mth.frac(t * 0.022F + i / 3F + n * 0.17F), f = Mth.sin(u * Mth.PI);
                d.billboard(tubu.alpha(a * iki * f), yose(s.at(u), me, k), (0.026F + 0.012F * f) * k, 0);
            }
        }

        /** 提灯をひとつ。揺れながら吊られ、中の火が紙を透かす */
        private void akari(FxDraw d, int i, Vec3 w, float on, float t, Vec3 me, float k, float a, float yaw, float dai) {
            float deru = CoreCurve.back(Mth.clamp((t - 2 - (HI - 1 - i) * 1.5F) / 6, 0, 1));
            if (deru <= 0.01F) return;
            float yure = 5 * Mth.sin(t * 0.13F + i * 1.7F), tuki = t - kieta[i], hazumi = tuki >= 0 && tuki < 16 ? 26 * (float) Math.exp(-tuki * 0.18F) * Mth.sin(tuki * 0.9F) : 0;
            float tomo = t - tomotta[i], pon = tomo >= 0 && tomo < 8 && tomotta[i] > 14 ? 0.35F * (1 - tomo / 8) * Mth.sin(tomo / 8 * Mth.PI) : 0;
            float hiraki = OOKISA[i] * dai * (deru + pon) * (0.90F + 0.10F * on), tira = 0.90F + 0.07F * Mth.sin(t * 0.83F + i * 2.1F) + 0.05F * Mth.sin(t * 2.1F + i);
            Vec3 q = yose(w, me, k);
            d.at(q).scale(k).rotY(-yaw).rotZ(yure + hazumi * 0.4F).rotX(hazumi);
            // 灯っている間は紙そのものが光り、消えると灰色の紙になる
            if (on > 0.02F) tyoutin[i].draw(d, hiraki, kami[i].alpha(a).glow(0.35F + 0.60F * on * tira).tint(iro(on)));
            else tyoutin[i].draw(d, hiraki, hai[i].alpha(a));
            Vec3 temae = q.add(me.subtract(q).normalize().scale(0.12 * dai * k));
            if (on > 0.02F) {
                d.billboard(halo.alpha(0.42F * a * on * tira), temae, 0.30F * dai * k * (0.92F + 0.08F * tira), 0);
                d.billboard(halo.alpha(0.55F * a * on), temae, 0.13F * dai * k, 0);
                d.billboard(honoo.frameAt((t / 12 + i * 0.23F) % 1).alpha(0.95F * a * on), temae.add(0, 0.012 * k, 0), 0.105F * dai * k * tira, 0);
            }
            // 消えぎわ: 炎が指と逆へひとなびき。そのあと芯だけが赤く残る
            if (tuki >= 0 && tuki < 5 && muki[i] != null) {
                float z = tuki / 5;
                Vec3 n = temae.add(muki[i].scale(0.30 * CoreCurve.out(z) * k)).add(0, 0.05 * z * k, 0);
                d.billboard(honoo.frameAt(z).alpha((1 - z) * a), n, 0.17F * dai * k * (1 - 0.6F * z), 0);
                d.billboard(halo.alpha(0.8F * (1 - z) * a), n, 0.24F * dai * k * (1 - z), 0);
            }
            if (tuki >= 0 && tuki < 26 && !tomoru(i)) d.billboard(sin.alpha(a * (1 - tuki / 26) * (0.7F + 0.3F * Mth.sin(tuki * 1.3F))), temae, 0.030F * k, 0);
            if (tomo >= 0 && tomo < 9 && tomotta[i] > 14) d.billboard(nerai.alpha(a * (1 - tomo / 9)).erode(tomo / 13), temae, (0.10F + 0.34F * CoreCurve.out(tomo / 9)) * k, i * 40);
            Yubi y = e.owner() == null ? null : YUBI.get(e.owner().getId());
            if (y != null && on > 0.5F && e.owner() == Minecraft.getInstance().player && nerai(i)) d.billboard(nerai.alpha(0.85F * a).erode(0.05F), temae, (0.165F + 0.012F * Mth.sin(t * 0.5F)) * dai * k, t * 5);
        }

        private static int iro(float on) {
            int r = (int) Mth.lerp(on, 0x7C, 0xFF), g = (int) Mth.lerp(on, 0x7C, 0xFF), b = (int) Mth.lerp(on, 0x88, 0xFF);
            return r << 16 | g << 8 | b;
        }

        /** 自分の狙いに、いちばん近い灯か */
        private boolean nerai(int i) {
            Entity h = e.host();
            if (!(e.owner() instanceof LivingEntity o) || h == null || h == o || o.distanceTo(h) > 4.6F + h.getBbWidth()) return false;
            Vec3 eye = o.getEyePosition(), look = o.getLookAngle();
            int best = -1;
            double b = 0.78;
            for (int n = 0; n < HI; n++) {
                double q = tomoru(n) ? hi(h, n, 1).subtract(eye).normalize().dot(look) : -1;
                if (q > b) {
                    b = q;
                    best = n;
                }
            }
            return best == i;
        }

        /** 消えた灯から一本のぼる、細い白い煙。はじめはまっすぐ、上でほどけて渦になる */
        private void kemuri(FxDraw d, int i, Vec3 ima, float t, Vec3 me, float k, float a) {
            if (t < 0 || t > 46) return;
            Vec3 moto = kiedokoro[i].lerp(ima, 0.7);
            path.clear();
            float naga = Math.min(t, 24), ase = t < 24 ? 1 : 1 - (t - 24) / 22;
            for (int n = 0; n <= 22; n++) {
                float u = n / 22F, g = u * naga + Math.max(0, t - 24), hiro = g * g * 0.00075F, f = g * 0.33F - t * 0.10F + i * 2;
                Vec3 q = moto.add(Mth.sin(f) * hiro * 0.6 + 0.02 * Mth.sin(t * 0.2F) * u, 0.05 + g * 0.043, Mth.cos(f * 0.8F) * hiro * 0.45);
                if (muki[i] != null) q = q.add(muki[i].multiply(0.16, 0, 0.16).scale(CoreCurve.out(Math.min(1, g / 8))));
                float kk = yose(q, 0.85F);
                q = yose(q, me, kk);
                path.add(q.x, q.y, q.z, (0.018F + 0.0042F * g) * kk, Mth.clamp((1 - u) * 2.2F, 0, 1) * Mth.clamp(0.25F + u * 6, 0, 1));
            }
            d.ribbon(kemuri.alpha(0.85F * ase * a).erode(0.10F + 0.45F * (1 - ase)), path);
        }

        @Override
        public void end() {
            Entity h = e.host();
            if (h != null) MIERU.remove(h.getId(), this);
        }
    }

    // ------------------------------------------------------------ 突いた所

    @Nullable
    private static Karada karada(FxContext c) {
        return c.targetEntity() == null ? null : MIERU.get(c.targetEntity().getId());
    }

    /** 突いた灯の、今の本当の場所（体は動いているので、骨から採り直す） */
    private static Vec3 iti(FxContext c) {
        Karada k = karada(c);
        return k == null ? c.pos : k.hi(c.targetEntity(), Mth.clamp(Math.round(c.param(0, 3)), 0, HI - 1), 1);
    }

    /** 指先が届いた所。小さな金の輪が開き、気が細い一筋になって背中へ抜ける */
    private static void kesu(FxContext c) {
        float s = c.scale;
        int kazu = Math.round(c.param(1, 1));
        Vec3 dir = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir.normalize(), tokoro = iti(c), omote = tokoro.subtract(dir.scale(0.20));
        FxStyle wa = FxStyle.brushRing(0.78F, 0.16F).ramp(KIN).glow(0.8F).bloom(0.45F).lit(0).soft(0), siro = FxStyle.brushRing(0.86F, 0.06F).ramp(FxRamp.WHITE).glow(0.8F).bloom(0.3F).lit(0).soft(0), hari = FxStyle.strip().ramp(KIN).heat(1.2F).glow(1).bloom(0.7F),
            ten = FxStyle.flare().ramp(KIN).heat(1.2F).glow(1).bloom(0.8F).soft(0);
        float r = c.rand(0, 360);
        Karada k = karada(c);
        int no = Mth.clamp(Math.round(c.param(0, 3)), 0, HI - 1);
        Entity aite = c.targetEntity();
        // 輪は、のけぞる体の灯に付いていく
        java.util.function.Function<Float, Vec3> ima = p -> k == null || aite.isRemoved() ? omote : k.hi(aite, no, p).subtract(dir.scale(0.20));
        c.draw(3, (d, t, a) -> d.billboard(ten.alpha(1 - t), omote, 0.42F * s * (1 - 0.5F * t), r));
        c.draw(9, (d, t, a) -> d.at(ima.apply(d.partial())).face(dir).rotZ(r).quad(wa.alpha(1 - t).erode(t * 0.75F), (0.07F + 0.20F * CoreCurve.out(t)) * s, (0.07F + 0.20F * CoreCurve.out(t)) * s));
        c.draw(2, 9, (d, t, a) -> d.at(ima.apply(d.partial()).subtract(dir.scale(0.04))).face(dir).rotZ(-r).quad(siro.alpha(0.5F * (1 - t)).erode(t * 0.6F), (0.10F + 0.26F * CoreCurve.out(t)) * s, (0.10F + 0.26F * CoreCurve.out(t)) * s));
        c.draw(7, (d, t, a) -> {
            float saki = CoreCurve.out((a + 0.6F) / 4), ato = CoreCurve.smooth((a - 1.5F) / 5);
            d.beam(hari.alpha(1 - t * t), tokoro.add(dir.scale(0.2 + 1.7 * ato)), tokoro.add(dir.scale(0.2 + 1.7 * saki)), 0.030F * s * (1 - t));
        });
        c.emit("light_sparkle").ramp(KIN).glow(0.9F).bloom(0.4F).at(tokoro.add(dir.scale(0.4))).sphere(0.05F).dir(dir, 22).speed(0.10F, 0.30F).drag(0.84F).life(6, 13).size(0.05F, 0.12F).burst(8);
        c.emit("chakra_mote").ramp(KIN).glow(0.8F).bloom(0.3F).at(omote).sphere(0.06F).dir(dir.scale(-1), 50).speed(0.05F, 0.14F).gravity(0.004F).drag(0.88F).life(8, 16).size(0.03F, 0.06F).burst(7);
        c.emit("smoke_poof_small").ramp(KEMURI).matte().at(omote).sphere(0.05F).dir(new Vec3(0, 1, 0), 30).speed(0.02F, 0.05F).drag(0.92F).life(14, 24).size(0.06F, 0.14F).alpha(0.5F, Curve.HOLD_FADE).burst(3);
        if (c.mine() || c.targetEntity() == Minecraft.getInstance().player) {
            FxScreen.shake(0.10F + 0.03F * kazu, 4);
            if (c.targetEntity() == Minecraft.getInstance().player) FxScreen.vignette(0x05060F, 0.22F + 0.12F * kazu, 4, 18);
        }
    }

    // ------------------------------------------------------------ 三つ・五つ

    private static void tatu(FxContext c) {
        if (c.targetEntity() instanceof LivingEntity e) {
            if (c.param(0, 3) < 4) simaru(c, e);
            else otiru(c, e);
        }
    }

    /** 三つ: 墨色の紐が二本、体を斜めに回って締まる。術の出口が結ばれる */
    private static void simaru(FxContext c, LivingEntity e) {
        FxStyle himo = FxStyle.tile("tsuna", "noise").uvA(18, 1).uvB(3, 1).calm(0.9F).ramp(AKA).heat(0.84F).glow(0.24F).bloom(0.05F).lit(0.3F).soft(0), fuchi = FxStyle.strip().ramp(AKA).glow(0.7F).bloom(0.3F).soft(0);
        FxPath p = new FxPath(), q = new FxPath();
        float dai = e.getBbHeight() / 1.8F, haba = e.getBbWidth() / 0.6F;
        c.draw(46, (d, t, a) -> {
            if (e.isRemoved()) return;
            float sim = CoreCurve.in(Mth.clamp(a / 5, 0, 1)), hane = a > 5 && a < 12 ? 0.05F * Mth.sin((a - 5) * 1.8F) * (1 - (a - 5) / 7) : 0, r = Mth.lerp(sim, 0.92F, 0.40F) + hane, kie = CoreCurve.smooth((a - 30) / 16), al = Math.min(1, a / 2);
            float yaw = Mth.rotLerp(d.partial(), e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD;
            Vec3 me = me(), o = e.getPosition(d.partial()).add(0, 1.18 * dai, 0), f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), m = new Vec3(-f.z, 0, f.x);
            for (int s = -1; s <= 1; s += 2) {
                p.clear();
                q.clear();
                for (int i = 0; i <= 40; i++) {
                    float u = i / 40F, an = u * Mth.TWO_PI * 1.04F + (1 - sim) * 2.6F * s;
                    Vec3 w = o.add(m.scale(Mth.cos(an) * r * haba)).add(f.scale(Mth.sin(an) * r * 0.72 * haba)).add(0, s * Mth.cos(an) * Mth.lerp(sim, 0.55F, 0.30F) * dai, 0);
                    // 体の手前を通る所だけ、透けた体より前へ寄せる
                    Vec3 mk = me.subtract(o).normalize();
                    float kk = yose(w, 0.62F * CoreCurve.smooth((float) (w.subtract(o).dot(mk) / 0.22 + 0.7)));
                    w = yose(w, me, kk);
                    float hi = kk * 0.040F * dai * (0.9F + 0.1F * Mth.sin(an * 5));
                    p.add(w, hi);
                    q.add(w, hi * 0.35F);
                }
                d.tube(himo.alpha(al).erode(kie), p, 7);
                d.ribbon(fuchi.alpha(0.55F * al * (1 - kie) * (a < 5 ? 0.4F : Math.max(0.15F, 1 - (a - 5) / 10))), q);
            }
        });
        c.after(5, () -> {
            Vec3 o = e.position().add(0, 1.18 * dai, 0);
            FxStyle wa = FxStyle.brushRing(0.84F, 0.10F).ramp(AKA).glow(0.6F).bloom(0.3F).lit(0).soft(0);
            c.draw(11, (d, t, a) -> d.billboard(wa.alpha(0.9F * (1 - t)).erode(t * 0.8F), yose(o, me(), yose(o, 0.8F)), (0.22F + 0.42F * CoreCurve.out(t)) * yose(o, 0.8F), 20));
            c.emit("kinpaku").ramp(KIN).glow(0.5F).bloom(0.2F).at(o).sphere(0.35F).outward().speed(0.05F, 0.17F).gravity(0.010F).drag(0.93F).tumble().life(20, 40).size(0.03F, 0.07F).burst(20);
            c.emit("smoke_poof_small").ramp(HAI).matte().at(o).sphere(0.35F).outward().speed(0.03F, 0.08F).drag(0.88F).life(12, 22).size(0.12F, 0.26F).alpha(0.5F, Curve.HOLD_FADE).burst(8);
            FxScreen.shake(0.24F, 6, o, 12);
        });
        if (e == Minecraft.getInstance().player) FxScreen.vignette(0x0A0610, 0.55F, 10, 30);
    }

    /** 五つ: 足元を照らしていた明かりの輪がすっと縮み、体の真下で消える。五本の煙のほか、何も残らない */
    private static void otiru(FxContext c, LivingEntity e) {
        Vec3 o = e.position();
        FxGround g = FxGround.around(c.level, o, 5);
        FxStyle akari = FxStyle.tile("noise", "smoke").uvA(0.5F, 0.5F).uvB(0.8F, 0.8F).scrollB(0.01F, 0.02F).calm(0.5F).ramp(KIN).glow(0.8F).bloom(0.45F).lit(0).edge(0, 0.34F).edgeSoft(0.6F), wa = FxStyle.brushRing(0.88F, 0.08F).ramp(KIN).glow(0.9F).bloom(0.5F).lit(0),
            yami = FxStyle.sprite("ink_blot").ramp(SUMI).glow(0).bloom(0).lit(0.3F);
        // 輪が縮んで落ちる
        c.draw(11, (d, t, a) -> {
            float r = 3.4F * (1 - CoreCurve.in(t));
            d.groundRing(akari.alpha(0.40F * Math.min(1, a / 2)), o, Math.max(0, r - 1.6F), r, 0.04F, g);
            d.groundRing(wa.alpha(0.95F), o, Math.max(0, r - 0.30F), r + 0.05F, 0.05F, g);
            d.light(o.add(0, 0.6, 0), 1 + r * 1.6F, 0xFFB450, 1.4F * (1 - t * 0.6F));
        });
        c.draw(10, 54, (d, t, a) -> d.decal(yami.frameAt(0.99F).alpha(0.62F * CoreCurve.smooth(a / 6) * (1 - CoreCurve.smooth((t - 0.6F) / 0.4F))), o, 0.85F + 0.25F * CoreCurve.out(a / 16), 30, 0.6F));
        c.after(10, () -> {
            c.emit("light_sparkle").ramp(KIN).glow(0.9F).bloom(0.4F).at(o.add(0, 0.08, 0)).ring(0.15F, 0.05F).lift(0.09F).speed(0.02F, 0.08F).drag(0.92F).life(12, 26).size(0.04F, 0.10F).burst(16);
            c.emit("smoke_poof_small").ramp(HAI).matte().at(o.add(0, 0.1, 0)).ring(0.5F, 0.1F).outward().lift(0.05F).speed(0.05F, 0.13F).drag(0.87F).life(16, 28).size(0.22F, 0.42F).alpha(0.55F, Curve.HOLD_FADE).burst(12);
            FxScreen.shake(0.34F, 8, o, 14);
        });
        if (c.mine()) FxScreen.vignette(0x05060F, 0.5F, 12, 24);
        if (e == Minecraft.getInstance().player) FxScreen.vignette(0x000000, 0.9F, 40, 30);
    }

    // ------------------------------------------------------------ ともす

    /** 指先の火がひとつぶ、弧を描いて灯へ移る。ともると、温かい粒が体をのぼる */
    private static void tomosu(FxContext c) {
        LivingEntity t = c.targetEntity() instanceof LivingEntity l ? l : null;
        if (t == null) return;
        int i = Mth.clamp(Math.round(c.param(0, 3)), 0, HI - 1);
        Karada k = karada(c);
        boolean jibun = FxAnchor.firstPerson(t);
        FxStyle hi = FxStyle.sprite("rousoku_hi").ramp(HONOO).glow(1).bloom(0.8F).lit(0).soft(0).front(), halo = FxStyle.glow().ramp(KIN).glow(0.9F).bloom(0.6F).soft(0).front(), wa = FxStyle.brushRing(0.82F, 0.10F).ramp(KIN).glow(0.8F).bloom(0.4F).lit(0).soft(0);
        Vec3 omote = k == null ? c.pos : k.hi(t, i, 1);
        if (jibun) {
            // 自分の体は見えないので、目の前に五つの灯を並べて見せる
            int bits = k == null ? ZENBU : k.bits | 1 << i;
            FxStyle kie = FxStyle.disc().ramp(HAI).glow(0.2F).bloom(0).lit(0).soft(0).front();
            float[][] xy = {{0, 0.30F}, {0.20F, 0.12F}, {-0.20F, 0.12F}, {0, 0}, {0, -0.24F}};
            FxPose p = new FxPose();
            c.draw(24, (d, u, a) -> {
                float al = Math.min(1, a / 3) * Mth.clamp((24 - a) / 7, 0, 1);
                for (int n = 0; n < HI; n++) {
                    p.set(true, xy[n][0] * 0.62, xy[n][1] * 0.62 - 0.16, -0.95);
                    boolean on = (bits >> n & 1) != 0;
                    if (on) {
                        d.anchor(p).billboard(halo.alpha(0.5F * al), 0.10F + (n == i ? 0.08F * (1 - u) : 0), 0);
                        d.anchor(p).billboard(hi.frameAt((a / 12 + n * 0.2F) % 1).alpha(al), 0.055F, 0);
                    } else d.anchor(p).billboard(kie.alpha(0.5F * al), 0.018F, 0);
                }
            });
            FxScreen.vignette(0xFFB450, 0.16F, 4, 14);
            return;
        }
        c.draw(10, (d, u, a) -> d.billboard(wa.alpha(0.8F * (1 - u)).erode(u * 0.8F), omote, 0.10F + 0.36F * CoreCurve.out(u), 60));
        c.emit("light_sparkle").ramp(KIN).glow(0.9F).bloom(0.45F).at(omote).sphere(0.1F).outward().lift(0.03F).speed(0.03F, 0.09F).drag(0.9F).life(10, 22).size(0.05F, 0.11F).burst(12);
        c.every(2, n -> {
            if (n > 8 || t.isRemoved()) return;
            c.emit("chakra_mote").ramp(KIN).glow(0.9F).bloom(0.45F).at(t.position().add(0, 0.1 + n * 0.18, 0)).ring(t.getBbWidth() * 0.75F, 0.1F).lift(0.05F).speed(0.01F, 0.03F).drag(0.95F).life(12, 24).size(0.04F, 0.08F).burst(3);
        });
    }
}
