package dev.kiso.ninkai.client.jutsu.kuchiyose;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPath;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.Sky;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.jutsu.suiton.Mizu;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.kuchiyose.Gama.*;

/**
 * 題: 雨の主のお出まし。
 * 流れ: 晴れた空から雫がひとつ、地に水の輪 → 輪に影が落ちて、空が雨雲の色になる → 傘をおちょこにした大蝦蟇が、風を引いて落ちる →
 *   泥水の王冠と、三重の波紋。濡れた地から蓮が次々にひらく → 雨が降り出す。傘の下だけ乾いていて、縁から雫が垂れる。
 * 雨は飾りでなく、この生き物の一部として扱う。喉を鳴らせば、宙の雨粒が丸く吹き払われる。帰る時には、雨が地から空へ昇り、あとに虹が残る。
 */
public final class OhgamaFx {
    /** 降っている雨。蝦蟇の id → 雨 */
    private static final Map<Integer, Ame> AME = new HashMap<>();

    static final FxRamp MIZU = FxRamp.stops(0F, 0x12304A, 0.30F, 0x3E7E9C, 0.60F, 0x9CD0D8, 0.82F, 0xE6F6F2, 1F, 0xFFFFFF),
        TAMARI = FxRamp.stops(0F, 0x0A141A, 0.35F, 0x1E3A44, 0.62F, 0x4E7E86, 0.84F, 0xB4D8D4, 1F, 0xF6FFFA),
        DORO = FxRamp.stops(0F, 0x1E140C, 0.4F, 0x5E442A, 0.75F, 0x9E7E54, 1F, 0xE0C89C),
        SITA = FxRamp.stops(0F, 0x4A0E1C, 0.38F, 0xB4465C, 0.72F, 0xEE949E, 1F, 0xFFE6E2),
        HA = FxRamp.stops(0F, 0x1E4A24, 0.4F, 0x5EA848, 0.75F, 0xC6EE8E, 1F, 0xFCFFE4),
        HANA = FxRamp.stops(0F, 0x8A2A50, 0.45F, 0xE88AAE, 0.8F, 0xFFD4E2, 1F, 0xFFFAFC),
        KURO = FxRamp.stops(0F, 0x050A0C, 1F, 0x0C1618);
    private static final SkyTone AMAGUMO = SkyTone.of(0x46545F, 0x6E8088, 0xA6B4B2).cloud(0.80F, 0x3C4852, 0xB4C2C2).land(0x7C9A92, 0.22F, 0.08F).dim(0.20F).haze(0.30F);
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final float KUTI = (float) KUTI_Z + 0.4F;

    private OhgamaFx() {}

    public static void register() {
        FxRegistry.register("kuchiyose/ohgama/yobu", OhgamaFx::yobu);
        FxRegistry.register("kuchiyose/ohgama/tyakuti", OhgamaFx::tyakuti);
        FxRegistry.register("kuchiyose/ohgama/ame", c -> ame(c));
        FxRegistry.register("kuchiyose/ohgama/geko", OhgamaFx::geko);
        FxRegistry.register("kuchiyose/ohgama/taiko", OhgamaFx::taiko);
        FxRegistry.register("kuchiyose/ohgama/sita", c -> {
            if (c.entity() != null && c.targetEntity() != null) FxEngine.add(new Sita(c));
        });
        FxRegistry.register("kuchiyose/ohgama/nageru", OhgamaFx::nageru);
        FxRegistry.register("kuchiyose/ohgama/tobu", OhgamaFx::tobu);
        FxRegistry.register("kuchiyose/ohgama/kasa", OhgamaFx::kasa);
        FxRegistry.register("kuchiyose/ohgama/sizuku", OhgamaFx::sizuku);
        FxRegistry.register("kuchiyose/ohgama/utau", OhgamaFx::utau);
        FxRegistry.register("kuchiyose/ohgama/kaeru", OhgamaFx::kaeru);
        FxRegistry.register("kuchiyose/ohgama/asi", OhgamaFx::asi);
    }

    private static float hash(int n) {
        float x = Mth.sin((n % 100003) * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    /** 向き f の者の、右 r・上 y・前 z（ブロック、一倍の時）の場所 */
    private static Vec3 oku(Vec3 at, Vec3 f, double r, double y, double z, double s) {
        return at.add((-f.z * r + f.x * z) * s, y * s, (f.x * r + f.z * z) * s);
    }

    private static Vec3 mae(Entity e, float p) {
        return Vec3.directionFromRotation(0, e.getViewYRot(p));
    }

    private static FxStyle awa(float n, float flow) {
        return FxStyle.tile("tsume").uvA(n, 0.985F).scrollA(flow, 0).ramp(MIZU).glow(0.02F).bloom(0.03F).lit(0.35F).edgeSoft(0.03F).soft(0.05F);
    }

    // ------------------------------------------------------------ 雨

    private static Ame ame(FxContext c) {
        if (c.entity() == null) return null;
        Ame a = AME.get(c.entity().getId());
        if (a == null || !a.alive() || a.yamu >= 0) {
            a = FxEngine.add(new Ame(c));
            AME.put(c.entity().getId(), a);
        }
        a.kita = a.age;
        return a;
    }

    /** 蝦蟇に付いてまわる小雨 */
    private static final class Ame extends FxNode {
        static final int N = 560;
        static final float TAKASA = 15;
        final FxContext c;
        final Entity o;
        final float s, r;
        final FxStyle suji = FxStyle.strip().ramp(MIZU).heat(1.25F).glow(0.08F).bloom(0).lit(0.25F).alpha(0.70F).soft(0),
            wa = FxStyle.sprite("water_ripple").ramp(MIZU).glow(0.04F).bloom(0).lit(0.45F).soft(0);
        final float[] v = new float[N * 24];
        FxGround g;
        Vec3 at, soraAt;
        Sky sora;
        int kita, yamu = -1, haraiT = -99, noboruT = -1;
        Vec3 harai = Vec3.ZERO;
        float haraiR;

        Ame(FxContext c) {
            super(-1);
            this.c = c;
            o = c.entity();
            s = Math.max(0.6F, c.scale);
            r = (float) AME_R * s;
            at = c.pos;
            g = FxGround.around(c.level, at, r + 1);
            LoopSound.follow(o, "kuchiyose.ohgama.ame", 1.3F, () -> yamu < 0).fade(24, 40);
        }

        /** 喉の音で、宙の雨粒を丸く吹き払う */
        void harau(Vec3 p, float far) {
            harai = p;
            haraiR = far;
            haraiT = age;
        }

        /** まだ地の上にいるか */
        boolean iru() {
            return !o.isRemoved() && noboruT < 0;
        }

        void yameru() {
            if (yamu < 0) yamu = age;
            if (sora != null) sora.end();
            sora = null;
        }

        @Override
        protected void tick() {
            if (yamu >= 0) {
                if (age - yamu > 44) kill();
            } else if (o.isRemoved() || age - kita > 70 && noboruT < 0 || noboruT >= 0 && age - noboruT > 34) yameru();
            if (iru()) at = o.position();
            if (yamu < 0 && (sora == null || soraAt.distanceToSqr(at) > 30 * 30)) {
                if (sora != null) sora.end();
                soraAt = at;
                sora = Stage.sky(at, 90, AMAGUMO, 14, -1, 46);
            }
            if (age % 16 == 0) g = FxGround.around(c.level, at, r + 1);
            if (tuyo(0) < 0.4F || noboruT >= 0) return;
            for (int i = 0; i < 2; i++) {
                float a = c.rand(0, Mth.TWO_PI), q = r * 0.8F * Mth.sqrt(c.rand(0.02F, 1));
                double x = at.x + q * Mth.cos(a), z = at.z + q * Mth.sin(a);
                if (!nureru(x, z)) continue;
                c.emit("water_crown_small").ramp(MIZU).glow(0.04F).bloom(0).lit(0.4F).at(new Vec3(x, g.height(x, z) + 0.13, z)).life(8, 11).size(0.12F, 0.22F).burst(1);
            }
            if (!iru() || o.tickCount < CHAKU + 8) return;
            // 傘を打つ雨と、縁から垂れる雫
            Vec3 f = mae(o, 1), k = oku(at, f, -0.25, 6.45, 1, s);
            float a = c.rand(0, Mth.TWO_PI), q = c.rand(0.2F, 2.5F) * s;
            c.emit("water_crown_small").ramp(MIZU).glow(0.04F).bloom(0).lit(0.4F).at(k.add(q * Mth.cos(a), 0.10 - 0.09 * q * q / s, q * Mth.sin(a))).life(7, 10).size(0.10F, 0.17F).burst(1);
            if (age % 2 == 0) {
                a = Mth.TWO_PI * ((age / 2 * 5) % 11) / 11;
                Mizu.beads(c, 0.10F).at(k.add(3.2 * s * Mth.cos(a), -0.85 * s, 3.2 * s * Mth.sin(a))).speed(0, 0.01F).life(18, 24).burst(1);
            }
        }

        boolean nureru(double x, double z) {
            if (!iru() || o.tickCount < CHAKU) return true;
            Vec3 k = oku(at, mae(o, 1), -0.25, 0, 1, s);
            return (x - k.x) * (x - k.x) + (z - k.z) * (z - k.z) > 10.5 * s * s;
        }

        float tuyo(float p) {
            float a = age + p;
            return CoreCurve.clamp(a / 26F) * (yamu < 0 ? 1 : 1 - CoreCurve.clamp((a - yamu) / 40F));
        }

        @Override
        protected void render(FxDraw d, float a) {
            float k = tuyo(a - age);
            if (k <= 0) return;
            Vec3 mid = iru() ? o.getPosition(d.partial()) : at, right = d.right(), kasa = oku(mid, mae(o, d.partial()), -0.25, 6.5, 1, s);
            boolean sasu = iru() && o.tickCount > CHAKU, noboru = noboruT >= 0;
            float hh = noboru ? (a - noboruT) : 0, hr = haraiR * CoreCurve.out((a - haraiT) / 6F), hk = 1 - CoreCurve.smooth((a - haraiT - 5) / 12F);
            int n = (int) (N * k);
            Vec3 me = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            java.util.Arrays.fill(v, 0);
            for (int i = 0; i < n; i++) {
                float per = 11 + 4 * hash(i), t = a / per + hash(i * 3 + 1);
                int kk = Mth.floor(t);
                float f = t - kk, an = Mth.TWO_PI * hash(i * 7 + kk * 13 + 5), q = r * Mth.sqrt(hash(i * 11 + kk * 17 + 2));
                double x = mid.x + q * Mth.cos(an), z = mid.z + q * Mth.sin(an), gy = g.height(x, z);
                if (noboru) f = 1 - f;
                double y = gy + TAKASA * (1 - f);
                boolean sita = sasu && (x - kasa.x) * (x - kasa.x) + (z - kasa.z) * (z - kasa.z) < 10.5 * s * s;
                if (!noboru && i < 90 && !sita && f * per < 7 && kk > 0) {
                    // ひとつ前の粒が落ちた所の、小さな輪
                    float an0 = Mth.TWO_PI * hash(i * 7 + (kk - 1) * 13 + 5), q0 = r * Mth.sqrt(hash(i * 11 + (kk - 1) * 17 + 2)), u = f * per / 7;
                    double x0 = mid.x + q0 * Mth.cos(an0), z0 = mid.z + q0 * Mth.sin(an0);
                    if (nureru(x0, z0)) d.at(x0, g.height(x0, z0) + 0.035, z0).rotY(i * 40).floor(wa.alpha(0.85F * k).frameAt(u), 0.30F + 0.16F * hash(i), 0.30F + 0.16F * hash(i));
                }
                if (sita && y < kasa.y - 0.2) continue;
                if (hk > 0 && a - haraiT < 18) {
                    double dx = x - harai.x, dy = y - harai.y, dz = z - harai.z;
                    if (dx * dx + dy * dy + dz * dz < hr * hr) continue;
                }
                // 目のすぐ前を通る粒は、太い帯に見えるので描かない
                if ((x - me.x) * (x - me.x) + (z - me.z) * (z - me.z) < 5) continue;
                float len = (0.55F + 0.55F * hash(i + 77)) * (noboru ? 1 + hh * 0.02F : 1), w = 0.013F + 0.012F * hash(i + 31);
                put(v, i * 24, x, y, z, right, w, len);
            }
            d.at(0, 0, 0).mesh(suji, v);
        }

        /** 一本の雨。風で少しだけ傾く */
        private static void put(float[] v, int o, double x, double y, double z, Vec3 right, float w, float len) {
            float rx = (float) right.x * w, rz = (float) right.z * w, lx = 0.05F * len;
            float[] q = {-1, 0, 0, 0, 1, 0, 1, 0, 1, 1, 1, 1, -1, 1, 0, 1};
            for (int i = 0; i < 4; i++) {
                float a = q[i * 4], b = q[i * 4 + 1];
                v[o + i * 6] = (float) x + a * rx + b * lx;
                v[o + i * 6 + 1] = (float) y + b * len;
                v[o + i * 6 + 2] = (float) z + a * rz;
                v[o + i * 6 + 3] = q[i * 4 + 2];
                v[o + i * 6 + 4] = q[i * 4 + 3];
                v[o + i * 6 + 5] = 1;
            }
        }
    }

    // ------------------------------------------------------------ 降ってくる

    private static void yobu(FxContext c) {
        Vec3 at = c.pos;
        float s = c.scale;
        // 最初の雫がひとつ
        FxStyle tama = FxStyle.sprite("water_droplet").ramp(MIZU).glow(0.10F).bloom(0.05F).lit(0.3F);
        c.draw(5, (d, t, age) -> d.billboard(tama.frameAt(age * 0.1F % 1), at.add(0, 0.2 + 7 * (1 - Math.min(1, age / 4.6F)), 0), 0.16F, 0));
        NkSounds.play(c.level, at, "kuchiyose.ohgama.sizuku", 1.6F, 0.8F);
        c.after(4, () -> {
            Mizu.crown(c, at, UP, 0.55F, 4, false, false);
            ame(c);
        });
        Mizu.ripple(c, at, 5 * s, 5, 16);
        Mizu.ripple(c, at, 9 * s, 9, 18);
        Mizu.ripple(c, at, 13 * s, 14, 20);
        NkSounds.play(c.level, at.add(0, 6, 0), "kuchiyose.ohgama.otiru", 3.4F, 1);
        // 影。まわりから集まるように濃くなる
        FxStyle kage = FxStyle.sprite("light_glow").ramp(KURO).glow(0).bloom(0).lit(1);
        c.draw(3, CHAKU - 2, (d, t, age) -> d.decal(kage.alpha(0.20F + 0.62F * t * t), at, (1.6F + 3.6F * t) * s, 0, 1.2F));
        // 落ちる風
        FxStyle kaze = FxStyle.strip().ramp(MIZU).heat(1.1F).glow(0.05F).bloom(0).lit(0.3F).soft(0);
        c.draw(6, CHAKU - 6, (d, t, age) -> {
            float u = (age + 6) / CHAKU, y = 26.9F * (1 - (float) Math.pow(u, 1.55)) * s;
            for (int i = 0; i < 14; i++) {
                float an = Mth.TWO_PI * hash(i), q = (1.6F + 2.2F * hash(i + 9)) * s, up = (3 + 5 * hash(i + 4)) * s;
                Vec3 p = at.add(q * Mth.cos(an), y + 2 * s * hash(i + 20) + 1, q * Mth.sin(an));
                d.beam(kaze.alpha(0.5F * CoreCurve.clamp(t * 4)), p, p.add(0, up * (0.6F + t), 0), 0.05F);
            }
        });
    }

    /** 着いた足もと。k=1 で降ってきた時、小さければ大跳び */
    private static void tyakuti(FxContext c) {
        Vec3 at = c.pos;
        float k = c.param(0, 1), s = c.scale * k;
        boolean kuru = k > 0.9F;
        NkSounds.play(c.level, at, "kuchiyose.ohgama.tyakuti", kuru ? 5F : 3.4F, kuru ? 1 : 1.12F);
        FxScreen.shake(kuru ? 1.25F : 0.7F, kuru ? 14 : 9, at, 34);
        // 泥水の王冠。外は澄んだ水、内は泥
        Mizu.crown(c, at, UP, 4.8F * s, 10, false, false);
        Mizu.crown(c, at, UP, 3.4F * s, 8, false, false);
        Mizu.ripple(c, at, 9 * s, 0, 22);
        Mizu.ripple(c, at, 14 * s, 4, 26);
        if (kuru) Mizu.ripple(c, at, 19 * s, 9, 30);
        c.debris(at.add(0, 0.3, 0), UP, 58, 0.42F * k, kuru ? 34 : 18, 0.30F * s);
        for (int i = 0; i < (kuru ? 16 : 9); i++) {
            float a = Mth.TWO_PI * (i + c.rand(0, 0.5F)) / (kuru ? 16 : 9);
            Vec3 o = new Vec3(Mth.cos(a), 0, Mth.sin(a));
            c.emit("dust_kick").ramp(DORO).matte().at(at.add(o.scale(1.7 * s)).add(0, 0.35 * s, 0)).dir(o.add(0, 0.35, 0), 12).speed(0.12F, 0.30F).drag(0.88F).life(14, 22).size(0.9F * s, 1.5F * s).burst(1);
        }
        Mizu.haze(c, 1.7F * s).at(at.add(0, 0.6, 0)).ring(2.4F * s, 0.5F).outward().speed(0.05F, 0.14F).burst(10);
        // 地に薄く張る水。蓮がひらいているあいだ残る
        FxStyle mizu = FxStyle.sprite("ink_blot").ramp(TAMARI).heat(0.85F).glow(0.03F).bloom(0).lit(0.6F).frameAt(0.99F);
        float yaw = c.rand(0, 360);
        int life = kuru ? 150 : 90;
        c.draw(1, life, (d, t, age) -> d.decal(mizu.alpha(0.52F * CoreCurve.clamp(age / 4F) * (1 - CoreCurve.smooth((t - 0.72F) / 0.28F))), at, (3.4F + 1.8F * CoreCurve.out(age / 12F)) * s, yaw, 1.0F));
        // 蓮
        int n = kuru ? 9 : 4;
        FxGround g = c.ground(7 * s);
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * (i + c.rand(-0.24F, 0.24F)) / n + 0.35F, q = c.rand(3.7F, 5.4F) * s, big = c.rand(0.85F, 1.35F) * (0.5F + 0.5F * c.scale), muki = c.rand(0, 360);
            double x = at.x + q * Mth.cos(a), z = at.z + q * Mth.sin(a);
            Vec3 p = new Vec3(x, g.height(x, z), z);
            int de = 6 + (i * 5) % n * (kuru ? 3 : 2);
            FxModel hasu = new FxModel("jutsu/hasu");
            FxStyle st = hasu.plain().lit(1);
            hasu.play("hasu/hiraku");
            boolean[] ok = {false};
            c.draw(de, kuru ? 118 : 84, (d, t, age) -> {
                if (!ok[0]) {
                    ok[0] = true;
                    hasu.play("hasu/hiraku");
                }
                float si = kuru ? 0 : Math.max(0, age - 62) / 22;
                hasu.draw(d.at(p.add(0, -1.5 * si * si * big, 0)).rotY(muki), big, st);
            });
            c.after(de, () -> {
                Mizu.crown(c, p, UP, 0.32F, 4, false, false);
                if (hash(c.random.nextInt(999)) > 0.4F) NkSounds.play(c.level, p, "kuchiyose.ohgama.hiraku", 0.9F, c.rand(0.85F, 1.25F));
            });
            c.after(de + 14, () -> c.emit("chakra_mote").ramp(HANA).glow(0.35F).bloom(0.2F).at(p.add(0, 1.35 * big, 0)).sphere(0.15F).dir(UP, 60).speed(0.01F, 0.04F).drag(0.95F).life(18, 34).size(0.05F, 0.10F).burst(5));
        }
    }

    /** 一声。喉から丸い音の輪が三つ */
    private static void geko(FxContext c) {
        Vec3 at = c.pos, f = c.dir;
        float s = c.scale;
        for (int i = 0; i < 3; i++) oto(c, at.add(f.scale(0.3 * i)), f, (1.6F + i * 1.1F) * s, 2 + 3 * i, 9);
        Ame a = c.entity() == null ? null : AME.get(c.entity().getId());
        if (a != null) c.after(2, () -> a.harau(at, 5 * s));
        FxScreen.shake(0.25F, 8, at, 16);
    }

    /** 音の輪。空気のゆがみと、はじけた雨粒の縁 */
    private static void oto(FxContext c, Vec3 at, Vec3 f, float r, int delay, int life) {
        FxStyle st = FxStyle.brushRing(0.86F, 0.05F).ramp(MIZU).glow(0.06F).bloom(0).lit(0.25F);
        float yaw = c.rand(0, 360);
        c.draw(delay, life, (d, t, age) -> {
            float q = r * (0.25F + 0.75F * CoreCurve.out(t));
            d.warpRing(at.add(f.scale(1.4 * t)), q * 1.3F, 0.72F, 0.20F, 0.030F * (1 - t));
            d.at(at.add(f.scale(1.4 * t))).face(f).rotZ(yaw).quad(st.alpha(0.55F * (1 - t)).erode(t * 0.6F), q, q);
        });
    }

    // ------------------------------------------------------------ 喉太鼓

    private static void taiko(FxContext c) {
        int i = (int) c.param(0, 0);
        boolean oo = i == 2;
        Vec3 at = c.pos, asi = new Vec3(at.x, at.y - 1.4 * c.scale, at.z);
        float s = c.scale, r = (oo ? 9.5F : 5.5F) * s;
        NkSounds.play(c.level, at, oo ? "kuchiyose.ohgama.taiko_oo" : "kuchiyose.ohgama.taiko", oo ? 5F : 3.2F, oo ? 1 : 1 + 0.06F * i);
        Ame a = c.entity() == null ? null : AME.get(c.entity().getId());
        if (a != null) a.harau(at, r);
        FxGround g = c.ground(r + 1);
        FxStyle w1 = awa(oo ? 14 : 9, 0.004F), w2 = awa(oo ? 10 : 7, -0.006F).heat(0.8F);
        int life = oo ? 15 : 10;
        c.draw(life, (d, t, age) -> {
            float q = r * CoreCurve.out((age + 1) / life);
            d.groundRing(w1.erode(t * t), asi, Math.max(0, q - 0.9F * s), q + 0.3F, (oo ? 0.9F : 0.45F) * s * (1 - t), g);
            d.groundRing(w2.erode(CoreCurve.smooth(t * 1.1F)), asi, q * 0.72F - 0.5F * s, q * 0.72F + 0.2F, (oo ? 0.5F : 0.28F) * s * (1 - t), g);
            d.warpRing(at, q * 1.35F, 0.72F, 0.12F, (oo ? 0.060F : 0.034F) * (1 - t));
        });
        // 吹き払われて、丸い殻になって飛ぶ雨粒
        Mizu.drops(c, oo ? 0.13F : 0.09F).at(at).sphere(1.6F * s).outward().speed(0.35F, oo ? 0.75F : 0.5F).drag(0.90F).life(9, 16).burst(oo ? 90 : 34);
        Mizu.haze(c, 1.0F * s).at(asi.add(0, 0.3, 0)).ring(2.2F * s, 0.3F).outward().speed(0.14F, 0.30F).burst(oo ? 14 : 5);
        FxScreen.shake(oo ? 0.75F : 0.28F, oo ? 10 : 5, at, oo ? 26 : 16);
        if (oo) {
            Vec3 f = c.dir;
            for (int k = 0; k < 2; k++) oto(c, at.add(f.scale(1.6 * s)), f, (3.4F + 1.6F * k) * s, k * 3, 10);
        }
    }

    // ------------------------------------------------------------ 舌

    /** 伸びて、巻いて、引いて、投げる。口は体の向きから、先は捕らえた相手から毎こま引き直す */
    private static final class Sita extends FxNode {
        final FxContext c;
        final Entity o, e;
        final float s;
        final FxStyle st = FxStyle.tile("noise", "flow").uvA(2, 5).uvB(1, 3).warp(0.12F).calm(0.45F).ramp(SITA).heat(1.05F).glow(0.02F).bloom(0).lit(0.75F).solid(true).soft(0),
            tuya = FxStyle.tile("flow").uvA(1, 4).ramp(SITA).heat(1.8F).glow(0.10F).bloom(0).lit(0.3F).alpha(0.45F).soft(0);
        final FxPath p = new FxPath(), maki = new FxPath();
        Vec3 saki;
        boolean hazure;

        Sita(FxContext c) {
            super(-1);
            this.c = c;
            o = c.entity();
            e = c.targetEntity();
            s = c.scale;
            saki = c.target;
        }

        Vec3 kuti(float a, float part) {
            float furu = a <= 24 ? 0 : a <= 27.5F ? -26 * CoreCurve.smooth((a - 24) / 3.5F) : a <= NAGERU + 1 ? -26 + 54 * CoreCurve.in((a - 27.5F) / 3.5F) : 28;
            Vec3 f = Vec3.directionFromRotation(0, o.getViewYRot(part) + furu);
            return o.getPosition(part).add(f.scale((KUTI_Z - 0.35) * s)).add(0, KUTI_Y * s, 0);
        }

        @Override
        protected void tick() {
            if (age > 38 || !o.isAlive()) {
                kill();
                return;
            }
            Vec3 k = kuti(age, 1);
            if (age == NOBIRU) {
                NkSounds.play(c.level, k, "kuchiyose.ohgama.sita", 2.6F, 1);
                Mizu.drops(c, 0.08F).at(k).sphere(0.4F).dir(mae(o, 1), 24).speed(0.2F, 0.5F).burst(14);
            }
            if (age == TORAE) {
                hazure = !e.isAlive() || e.position().distanceTo(o.position()) > (SITA_L + 3) * s;
                if (!hazure) {
                    Vec3 m = mannaka(1);
                    NkSounds.play(c.level, m, "kuchiyose.ohgama.maku", 2.4F, 1);
                    Mizu.crown(c, m, k.subtract(m).normalize(), 0.7F, 5, true, false);
                    Mizu.drops(c, 0.10F).at(m).sphere(0.4F).outward().speed(0.12F, 0.34F).burst(22);
                }
            }
            // 引ききれない相手（主や大物）からは、離す
            if (age == 21 && !hazure && mannaka(1).distanceTo(k) > 5.5 * s) hazure = true;
            if (age > TORAE && age < NAGERU && !hazure && age % 2 == 0) Mizu.drops(c, 0.06F).at(mannaka(1)).sphere(0.5F).speed(0.02F, 0.10F).burst(2);
        }

        Vec3 mannaka(float part) {
            return e.getPosition(part).add(0, e.getBbHeight() * 0.55, 0);
        }

        @Override
        protected void render(FxDraw d, float a) {
            if (a < NOBIRU || a > 35) return;
            Vec3 k = kuti(a, d.partial()), to = a > TORAE && !hazure && a < NAGERU ? mannaka(d.partial()) : saki;
            boolean tuku = a >= TORAE && !hazure && a < NAGERU;
            if (a < TORAE) to = saki = mannaka(d.partial());
            else if (tuku) saki = to;
            float u = a < TORAE ? CoreCurve.out((a - NOBIRU + 0.6F) / (TORAE - NOBIRU)) : tuku ? 1 : hazure ? 1 - CoreCurve.smooth((a - Math.max(TORAE, a < 21 ? TORAE : 21)) / 7F) : 1 - CoreCurve.out((a - NAGERU) / 5F);
            if (u <= 0.02F) return;
            Vec3 tip = k.lerp(to, u), ax = tip.subtract(k);
            double far = ax.length();
            float hari = tuku ? CoreCurve.clamp((a - TORAE) / 3F) : 0, yure = (1 - hari) * 0.35F * s;
            Vec3 side = new Vec3(-ax.z, 0, ax.x).normalize();
            p.clear();
            for (int i = 0; i <= 18; i++) {
                float q = i / 18F, b = Mth.sin(q * Mth.PI);
                Vec3 x = k.lerp(tip, q).add(side.scale(yure * b * Mth.sin(q * 9 - a * 1.7F))).add(0, (-0.03 * far * (1 - 0.6 * hari)) * b + 0.14 * yure * Mth.sin(q * 11 + a), 0);
                p.add(x, (0.30F - 0.17F * CoreCurve.smooth(q * 1.5F) + (tuku ? 0.02F : 0.26F) * CoreCurve.smooth((q - 0.86F) / 0.14F)) * s);
            }
            d.at(0, 0, 0).tube(st, p, 9);
            if (!tuku) d.billboard(tuya, tip, 0.18F * s, 0);
            if (!tuku) return;
            // 相手の胴へ二巻き半
            float w = Math.max(0.42F, e.getBbWidth() * 0.62F), open = 1 + 0.8F * (1 - CoreCurve.out((a - TORAE) / 3F)), an0 = (float) Mth.atan2(k.z - to.z, k.x - to.x);
            maki.clear();
            int n = 40;
            float kuru = CoreCurve.clamp((a - TORAE + 0.6F) / 3F);
            for (int i = 0; i <= n; i++) {
                float q = i / (float) n * kuru, an = an0 + q * 2.5F * Mth.TWO_PI;
                maki.add(to.add(w * open * Mth.cos(an), (0.30 - 0.60 * q) * e.getBbHeight() * 0.5, w * open * Mth.sin(an)), (0.13F + 0.05F * Mth.sin(q * 3) + 0.09F * CoreCurve.smooth((i / (float) n - 0.9F) / 0.1F)) * Math.max(0.8F, s));
            }
            d.at(0, 0, 0).tube(st, maki, 8);
        }
    }

    private static void nageru(FxContext c) {
        Vec3 at = c.pos, f = c.dir, r = new Vec3(-f.z, 0, f.x), to = r.scale(0.85).add(f.scale(0.75)).add(0, 0.35, 0).normalize();
        NkSounds.play(c.level, at, "kuchiyose.ohgama.nageru", 2.8F, 1);
        Mizu.drops(c, 0.12F).at(at).sphere(0.5F).dir(to, 20).speed(0.4F, 1.0F).burst(34);
// 首の一振りの弧
        FxStyle ko = FxStyle.strip().ramp(MIZU).heat(1.2F).glow(0.08F).bloom(0).lit(0.25F).soft(0);
        Vec3 naka = at.subtract(f.scale(KUTI_Z * c.scale));
        FxPath p = new FxPath();
        c.draw(9, (d, t, age) -> {
            for (int k = 0; k < 4; k++) {
                p.clear();
                float saki = -26 + 74 * CoreCurve.out((age + 1) / 5F), moto = -26 + 74 * CoreCurve.smooth(age / 9F);
                for (int i = 0; i <= 12; i++) {
                    float q = i / 12F, an = Mth.lerp(q, moto, saki) * Mth.DEG_TO_RAD, w = (KUTI + 0.30F * k + 0.9F * q) * c.scale;
                    p.add(naka.add(f.scale(w * Mth.cos(an))).add(r.scale(w * Mth.sin(an))).add(0, 0.30 * k - 0.35 + 0.5 * q, 0), 0.13F * q * (1 - t));
                }
                d.at(0, 0, 0).ribbon(ko.alpha(0.7F * (1 - t)), p);
            }
        });
        FxScreen.shake(0.3F, 5, at, 14);
    }

    // ------------------------------------------------------------ 大跳び

    private static void tobu(FxContext c) {
        Vec3 at = c.pos, to = c.target;
        float s = c.scale;
        c.after(KERU, () -> {
            Mizu.crown(c, at, UP, 1.9F * s, 7, false, false);
            Mizu.ripple(c, at, 8 * s, 0, 18);
            c.debris(at.add(0, 0.2, 0), UP, 46, 0.30F, 14, 0.24F * s);
            c.emit("dust_kick").ramp(DORO).matte().at(at.add(0, 0.3, 0)).ring(1.8F * s, 0.4F).outward().lift(0.3F).speed(0.08F, 0.22F).drag(0.88F).life(12, 20).size(0.8F * s, 1.3F * s).burst(9);
            FxScreen.shake(0.35F, 6, at, 18);
        });
        // 落ちる所の影と、濡れた輪
        FxStyle kage = FxStyle.sprite("light_glow").ramp(KURO).glow(0).bloom(0).lit(1), wa = awa(8, 0.01F);
        FxGround g = FxGround.around(c.level, to, 6 * s);
        c.draw(KERU + 2, FUMU - KERU - 2, (d, t, age) -> {
            d.decal(kage.alpha(0.15F + 0.6F * t * t), to, (1.4F + 3.2F * t) * s, 0, 1.2F);
            float q = (6.0F - 2.4F * t) * s;
            d.groundRing(wa.alpha(0.55F * CoreCurve.clamp(t * 4)).erode(0.35F * (1 - t)), to, q - 0.35F, q, 0.06F, g);
        });
        // 引いていく雨の筋
        Entity o = c.entity();
        if (o == null) return;
        FxStyle suji = FxStyle.strip().ramp(MIZU).glow(0.05F).bloom(0).lit(0.3F).soft(0);
        Vec3[] ato = new Vec3[14];
        c.draw(KERU, FUMU - KERU + 6, (d, t, age) -> {
            int n = Math.min(ato.length - 1, (int) age);
            ato[(int) age % ato.length] = o.getPosition(d.partial());
            FxPath p = new FxPath();
            for (int k = -1; k <= 1; k++) {
                p.clear();
                for (int i = n; i >= 0; i--) {
                    Vec3 x = ato[Math.floorMod((int) age - i, ato.length)];
                    if (x == null) continue;
                    float q = 1 - i / (float) ato.length;
                    p.add(oku(x, c.dir, k * 1.9, 1.6 - 0.5 * Math.abs(k), -0.8, s).add(0, 0, 0), 0.10F * q * q * s);
                }
                if (p.size() > 2) d.at(0, 0, 0).ribbon(suji.alpha(0.5F * (1 - CoreCurve.smooth((t - 0.75F) / 0.25F))), p);
            }
        });
    }

    // ------------------------------------------------------------ 傘

    /** 回る傘から、水が渦の腕になって飛ぶ */
    private static void kasa(FxContext c) {
        Entity o = c.entity();
        if (o == null) return;
        float s = c.scale;
        NkSounds.play(c.level, c.pos.add(0, 5, 0), "kuchiyose.ohgama.kasa", 3F, 1);
        FxStyle ude = FxStyle.tile("tsume", "flow").uvA(2.2F, 0.985F).uvB(2, 1).ramp(MIZU).heat(1.05F).glow(0.05F).bloom(0.03F).lit(0.35F).edgeSoft(0.05F).soft(0.05F),
            usu = FxStyle.tile("nami").uvA(1.4F, 1).scrollA(0.03F, 0).ramp(MIZU).glow(0.03F).bloom(0).lit(0.35F).alpha(0.55F).soft(0.05F);
        FxPath p = new FxPath();
        c.draw(9, 36, (d, t, age) -> {
            float a = age + 9;
            Vec3 k = kasaNaka(o, d.partial(), s);
            float tuyo = CoreCurve.smooth((a - 11) / 6F) * (1 - CoreCurve.smooth((a - 36) / 8F));
            if (tuyo <= 0) return;
            for (int w = 0; w < 7; w++) {
                p.clear();
                for (int i = 0; i <= 32; i++) {
                    float b = a - i * 0.19F, an = mawari(b) + Mth.TWO_PI * w / 7, j = i * 0.19F;
                    double q = (3.3 + 0.44 * j * (1 + 0.02 * j)) * s;
                    p.add(k.add(q * Mth.cos(an), (-0.30 - 0.028 * j * j) * s, -q * Mth.sin(an)), 0.34F * s * (1 - i / 33F) * tuyo);
                }
                d.at(0, 0, 0).ribbon(w % 2 == 0 ? ude : usu, p);
            }
            d.at(k.add(0, -0.25 * s, 0)).rotY(mawari(a) * Mth.RAD_TO_DEG).ring(usu.alpha(0.35F * tuyo), 2.7F * s, 3.6F * s);
        });
        c.every(1, i -> {
            if (i < 12 || i > 38 || !o.isAlive()) return;
            float an = mawari(i) + c.rand(0, 6.28F);
            Vec3 k = kasaNaka(o, 1, s), e = new Vec3(Mth.cos(an), 0, -Mth.sin(an)), ta = new Vec3(-Mth.sin(an), 0.12, -Mth.cos(an));
            Mizu.drops(c, 0.08F).at(k.add(e.scale(3.2 * s))).dir(ta.add(e.scale(0.5)), 10).speed(0.35F, 0.7F).burst(5);
        });
    }

    /** 傘の回り（ラジアン）。模型の動き ohgama/kasa と同じ式 */
    private static float mawari(float t) {
        return 8 * Mth.PI * CoreCurve.smooth((t - 7) / 36F);
    }

    private static Vec3 kasaNaka(Entity o, float part, float s) {
        return oku(o.getPosition(part), mae(o, part), -0.15, 6.7, 0.35, s);
    }

    private static void sizuku(FxContext c) {
        int no = (int) c.param(0, 0);
        Vec3 at = c.pos, k = c.entity() == null ? at.add(0, 6, 0) : kasaNaka(c.entity(), 1, c.scale);
        float t0 = mawari(KASA_HAJIME + no * 3);
        FxStyle tama = FxStyle.sprite("water_ball").ramp(MIZU).glow(0.06F).bloom(0.03F).lit(0.35F), o = FxStyle.strip().ramp(MIZU).glow(0.05F).bloom(0).lit(0.3F).alpha(0.6F).soft(0);
        for (int j = 0; j < 4; j++) {
            Vec3 to = at.add(c.param(1 + j * 3, 0), c.param(2 + j * 3, 0), c.param(3 + j * 3, 0)), g = to.subtract(k).multiply(1, 0, 1);
            // 渦の向きに出て、弧を描いて落ちる
            float an = (float) Mth.atan2(-g.z, g.x) - 0.7F;
            Vec3 de = k.add(3.2 * c.scale * Mth.cos(an), -0.3, -3.2 * c.scale * Mth.sin(an)), naka = de.lerp(to, 0.5).add(new Vec3(-Mth.sin(an), 0, -Mth.cos(an)).scale(1.6)).add(0, 1.9, 0);
            float ph = t0 + j;
            FxPath p = new FxPath();
            c.draw(SIZUKU_T, (d, t, age) -> {
                p.clear();
                for (int i = 0; i <= 6; i++) p.add(ten(de, naka, to, Math.max(0, t - i * 0.035F)), 0.15F * (1 - i / 7F));
                d.at(0, 0, 0).ribbon(o, p);
                d.billboard(tama.frameAt((age * 0.05F + ph) % 1), ten(de, naka, to, t), 0.30F + 0.03F * Mth.sin(age * 1.4F + ph), ph * 50);
            });
            c.after(SIZUKU_T, () -> {
                Mizu.crown(c, to, UP, 0.75F, 5, false, false);
                NkSounds.play(c.level, to, "kuchiyose.ohgama.sizuku", 1.3F, c.rand(0.85F, 1.2F));
            });
        }
    }

    private static Vec3 ten(Vec3 a, Vec3 b, Vec3 c, float t) {
        return a.lerp(b, t).lerp(b.lerp(c, t), t);
    }

    // ------------------------------------------------------------ 輪唱

    /** 雨蛙が一拍鳴くごとに、池の水の輪が地へ広がり、味方の足もとに若葉色の雫が昇る */
    private static void utau(FxContext c) {
        int i = (int) c.param(0, 0);
        Entity o = c.entity();
        if (o == null) return;
        float s = c.scale;
        Vec3 at = c.pos, f = mae(o, 1);
        if (i == 0) NkSounds.play(c.level, at.add(0, 4, 0), "kuchiyose.ohgama.gassyou", 2.4F, 1);
        FxGround g = c.ground(10 * s);
        FxStyle wa = FxStyle.tile("nami").uvA(9, 1).ramp(HA).glow(0.16F).bloom(0.06F).lit(0.25F).edgeSoft(0.10F).soft(0.05F);
        c.draw(18, (d, t, age) -> {
            float q = 9 * s * CoreCurve.out(t);
            d.groundRing(wa.alpha(0.75F * (1 - t)), at, Math.max(0, q - 0.5F), q, 0.05F, g);
        });
        // 鳴いた一匹の頭の上に、丸い泡の声
        double[][] doko = {{0.06, 3.95, 2.06}, {-0.76, 3.9, 1.1}, {0.72, 3.9, 0.92}};
        double[] k = doko[i % 3];
        Vec3 p = oku(at, f, k[0], k[1], k[2], s);
        FxStyle koe = FxStyle.brushRing(0.82F, 0.09F).ramp(HA).glow(0.18F).bloom(0.05F).lit(0.2F);
        for (int j = 0; j < 3; j++) {
            float dx = c.rand(-0.25F, 0.25F), yaw = c.rand(0, 360), big = 0.10F + 0.07F * j;
            c.draw(j * 2, 14, (d, t, age) -> d.billboard(koe.alpha(1 - t * t).erode(t * 0.5F), p.add(dx * (1 + t), (0.35 + 0.22 * dx + 0.9 * CoreCurve.out(t)) * s, 0), big * (0.5F + 0.8F * t) * 2 * s, yaw + age * 5));
        }
        for (int j = 0; j < 9; j++) {
            float a = c.rand(0, Mth.TWO_PI), q = 8.5F * s * Mth.sqrt(c.rand(0.05F, 1));
            double x = at.x + q * Mth.cos(a), z = at.z + q * Mth.sin(a);
            c.emit("chakra_mote").ramp(HA).glow(0.5F).bloom(0.25F).at(new Vec3(x, g.height(x, z) + 0.1, z)).dir(UP, 6).speed(0.03F, 0.08F).drag(0.97F).turbulence(0.004F, 0.3F).life(18, 32).size(0.07F, 0.15F).alpha(1, Curve.BELL).burst(1);
        }
    }

    // ------------------------------------------------------------ 帰る

    private static final int[] NIJI = {0xE05A5A, 0xF09A50, 0xF4DC70, 0x86CC78, 0x68B8DC, 0x6A80D4, 0xA47CCC};

    private static void kaeru(FxContext c) {
        Vec3 at = c.pos;
        float s = c.scale;
        Ame a = c.entity() == null ? null : AME.get(c.entity().getId());
        NkSounds.play(c.level, at.add(0, 2, 0), "kuchiyose.ohgama.kaeru", 3.4F, 1);
        c.after(24, () -> {
            Mizu.crown(c, at, UP, 2.8F * s, 8, false, false);
            Mizu.ripple(c, at, 10 * s, 0, 20);
            Mizu.ripple(c, at, 16 * s, 5, 26);
            FxScreen.shake(0.6F, 9, at, 26);
            if (a != null) a.noboruT = a.age;
        });
        // 跳んだあとを追って、水が螺旋に昇る
        FxStyle obi = awa(3, 0.03F), naka = FxStyle.tile("nami", "noise").uvA(3, 1).scrollA(0.05F, 0).uvB(2, 1).warp(0.1F).ramp(MIZU).glow(0.04F).bloom(0.02F).lit(0.35F).alpha(0.7F).edgeSoft(0.06F).soft(0.1F);
        FxPath p = new FxPath();
        c.draw(24, 34, (d, t, age) -> {
            float h = 40 * (float) Math.pow(Math.min(1, age / 26F), 1.1) * s;
            for (int w = 0; w < 3; w++) {
                p.clear();
                for (int i = 0; i <= 34; i++) {
                    float q = i / 34F, y = h * q, an = w * 2.09F + y * 0.42F - age * 0.16F, r = (2.0F - 1.1F * q + 0.5F * CoreCurve.smooth((t - 0.5F) * 2)) * s;
                    p.add(at.x + r * Mth.cos(an), at.y + y, at.z + r * Mth.sin(an), 0.55F * s * (1 - 0.55F * q), CoreCurve.clamp(q * 8) * CoreCurve.clamp((1 - q) * 3) * (1 - CoreCurve.smooth((t - 0.55F) / 0.45F)));
                }
                d.at(0, 0, 0).ribbon(w == 0 ? naka : obi, p);
            }
        });
        for (int i = 0; i < 3; i++) c.after(26 + 4 * i, () -> Mizu.drops(c, 0.12F).at(at.add(0, 0.3, 0)).ring(2.2F * s, 0.6F).dir(UP, 8).speed(0.5F, 1.1F).gravity(0.004F).life(20, 32).burst(26));
        // 花びらが舞い降りて、虹が出る
        c.after(44, () -> c.emit("petal_1").ramp(HANA).matte().lit(0.8F).at(at.add(0, 7 * s, 0)).sphere(3.4F * s).dir(new Vec3(0.3, -1, 0.1), 20).speed(0.02F, 0.06F).gravity(0.0016F).drag(0.96F).turbulence(0.010F, 0.25F).tumble().randomStart().life(70, 110).size(0.10F, 0.18F).burst(22));
        FxStyle[] iro = new FxStyle[7];
        for (int i = 0; i < 7; i++) iro[i] = FxStyle.strip().ramp(FxRamp.stops(0F, NIJI[i], 1F, NIJI[i])).glow(0.10F).bloom(0.02F).lit(0).soft(0.6F);
        Vec3 f = c.dir.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : c.dir, yoko = new Vec3(-f.z, 0, f.x), moto = at.add(f.scale(9 * s)).add(0, -1.5, 0);
        FxPath n = new FxPath();
        c.draw(58, 130, (d, t, age) -> {
            float k = CoreCurve.smooth(age / 26F) * (1 - CoreCurve.smooth((age - 88) / 42F)), nobi = CoreCurve.smooth(age / 34F);
            for (int i = 0; i < 7; i++) {
                float r = (15.4F - 0.42F * i) * s;
                n.clear();
                for (int j = 0; j <= 36; j++) {
                    float q = j / 36F * nobi, an = Mth.PI * q;
                    n.add(moto.x + yoko.x * r * Mth.cos(an), moto.y + r * Mth.sin(an) * 0.92, moto.z + yoko.z * r * Mth.cos(an), 0.23F * s, CoreCurve.clamp(j / 5F) * CoreCurve.clamp((36 - j) / 5F));
                }
                d.at(0, 0, 0).ribbon(iro[i].alpha(0.40F * k), n);
            }
        });
    }

    /** ぺたり。足が着くたび、浅い水が跳ねる */
    private static void asi(FxContext c) {
        float s = c.scale;
        NkSounds.play(c.level, c.pos, "kuchiyose.ohgama.asi", 1.1F, c.rand(0.9F, 1.1F));
        Mizu.ripple(c, c.pos.add(0, 0.05, 0), 1.5F * s, 0, 12);
        Mizu.drops(c, 0.06F).at(c.pos.add(0, 0.1, 0)).ring(0.5F * s, 0.1F).outward().lift(0.6F).speed(0.05F, 0.12F).burst(7);
    }
}
