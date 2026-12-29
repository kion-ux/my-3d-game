package dev.kiso.ninkai.client.jutsu.teiban;

import static dev.kiso.ninkai.jutsu.pack.teiban.Aoandon.KAZU;
import static dev.kiso.ninkai.jutsu.pack.teiban.Aoandon.OWARI;
import static dev.kiso.ninkai.jutsu.pack.teiban.Aoandon.TOJIRU;
import static dev.kiso.ninkai.jutsu.pack.teiban.Aoandon.WA;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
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
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 瞳術・青行灯の見た目。
 * 題: 百物語。灯が一つ消えるたび、闇が濃くなり、輪の外に立つ者が一人増える。
 * 流れ: 青い行灯が十、ぽ、ぽ、ぽと輪に灯る → 語りとともに一つずつ「ふっ」と消え、白い煙を引く。消えた行灯のうしろに、髪の長い影が一人ずつ立ち、だんだん近づく → 最後の灯が消えると、影たちが足もとの闇へ溶け、鬼女の額がのぞく → 目がひらく、せり上がる、首をかしげて笑う → 口と両手が敵を覆って閉じ、闇ごと引きずり込む。
 * 見せ場: 額だけ出した大きな顔の、金の目がひらく瞬間。
 */
public final class AoandonFx {
    private static final FxRamp YAMI = FxRamp.stops(0F, 0x020206, 0.6F, 0x080914, 1F, 0x161A30), HI = FxRamp.stops(0F, 0x123A8A, 0.35F, 0x2E7CE0, 0.7F, 0x9ADCFF, 1F, 0xFFFFFF), KEMURI = FxRamp.stops(0F, 0x5A6A90, 0.5F, 0xB4C4DC, 1F, 0xFFFFFF);
    private static final Map<Integer, Wa> IMA = new HashMap<>();

    private AoandonFx() {}

    public static void register() {
        FxRegistry.register("doujutsu/aoandon/mitsumeru", AoandonFx::mitsumeru);
        FxRegistry.register("doujutsu/aoandon/tomosu", c -> {
            if (c.entity() == null) return;
            Wa mae = IMA.get(c.entity().getId());
            if (mae != null) mae.kill();
            Wa w = new Wa(c, c.entity());
            IMA.put(c.entity().getId(), w);
            FxEngine.add(w);
        });
        FxRegistry.register("doujutsu/aoandon/kieru", c -> {
            Wa w = wa(c);
            if (w != null) w.kesu((int) c.param(0, 0));
        });
        FxRegistry.register("doujutsu/aoandon/kuru", c -> {
            Wa w = wa(c);
            if (w == null) return;
            w.kuru = w.age;
            w.kijo = new FxModel("jutsu/kijo").play("sarau");
        });
        FxRegistry.register("doujutsu/aoandon/tojiru", c -> {
            Wa w = wa(c);
            if (w != null) w.tojiru();
        });
        FxRegistry.register("doujutsu/aoandon/toku", c -> {
            Wa w = wa(c);
            if (w != null && w.toku < 0) w.toku = w.age;
        });
    }

    private static Wa wa(FxContext c) {
        return c.entity() == null ? null : IMA.get(c.entity().getId());
    }

    private static float hash(int n) {
        float x = Mth.sin(n * 12.9898F) * 43758.547F;
        return x - Mth.floor(x);
    }

    /** 術者の目から相手の目へ、青い火の粉がひと筋 */
    private static void mitsumeru(FxContext c) {
        Vec3 a = c.pos, b = c.target;
        c.every(7, i -> {
            Vec3 p = a.lerp(b, CoreCurve.smooth((i + 1) / 7F));
            c.with(p, b.subtract(a).normalize(), 1).emit("fire_onibi").ramp(HI).at(p).sphere(0.05F).speed(0, 0.02F).life(6, 12).size(0.06F, 0.12F).glow(0.8F).sizeCurve(Curve.SHRINK).pickFrame().burst(3);
        });
    }

    private static final class Wa extends FxNode {
        final FxContext c;
        final Entity e;
        final float s, muki0;
        final int hajime, tane;
        final float[] kieta = new float[KAZU];
        final FxModel waku = new FxModel("jutsu/andon"), kami = new FxModel("jutsu/andon_kami"), kage = new FxModel("jutsu/kage_onna");
        FxModel kijo;
        final FxStyle wakuS = waku.plain().lit(1).glow(0).bloom(0).soft(0), kamiS = kami.plain().soft(0), kageS = kage.plain().lit(0.25F).glow(0).bloom(0).soft(0.2F), kijoS = new FxModel("jutsu/kijo").plain().lit(0.62F).glow(0.10F).bloom(0).soft(0);
        final FxStyle yami = FxStyle.disc().ramp(YAMI).glow(0).bloom(0).lit(0).soft(0), uzu = FxStyle.sprite("ink_cloud").ramp(YAMI).glow(0).bloom(0).lit(0).soft(0), hi = FxStyle.sprite("fire_onibi").ramp(HI).glow(0.9F).bloom(0.6F).soft(0);
        final FxStyle kaminoke = FxStyle.tile("noise").uvA(1, 6).calm(0.4F).ramp(FxRamp.stops(0F, 0x020206, 0.6F, 0x0C0E1A, 1F, 0x3A4464)).heat(1.3F).glow(0).bloom(0).lit(0.6F).soft(0).solid(true);
        final FxPath m = new FxPath();
        final boolean jibun;
        Vec3 o, oo;
        FxGround g;
        Vec3 gAt;
        /** 鬼女が出た時 / ほどけはじめた時 */
        float kuru = -1, toku = -1;
        final float mukiKijo;

        Wa(FxContext c, Entity e) {
            super(-1);
            this.c = c;
            this.e = e;
            hajime = (int) c.param(0, 0);
            s = c.param(1, 1);
            tane = c.random.nextInt(1000);
            muki0 = c.rand(0, 36);
            jibun = FxAnchor.firstPerson(e);
            o = oo = e.position();
            for (int i = 0; i < KAZU; i++) kieta[i] = i < hajime ? -99 : Float.MAX_VALUE;
            Vec3 d = c.target.subtract(o);
            mukiKijo = (float) (Mth.atan2(d.x, d.z) * Mth.RAD_TO_DEG);
            hakaru();
        }

        private void hakaru() {
            gAt = o;
            g = FxGround.around(c.level, o, 6 * s + 1);
        }

        void kesu(int i) {
            if (i < 0 || i >= KAZU || kieta[i] < 9000) return;
            kieta[i] = age;
            Vec3 p = andon(i, 1).add(0, 0.62 * s, 0);
            c.with(p, new Vec3(0, 1, 0), 1).emit("smoke_steam").ramp(KEMURI).matte().soft(0.3F).at(p).sphere(0.05F).upward(10).speed(0.03F, 0.07F).turbulence(0.02F, 0.7F).drag(0.98F).life(20, 36).size(0.10F, 0.26F)
                .sizeCurve(Curve.of(0, 0.3F, 0.5F, 1, 1, 1.5F)).erode(Curve.of(0, 0.1F, 0.5F, 0.4F, 1, 1)).burst(7);
            if (jibun) FxScreen.vignette(0x02040C, 0.25F + 0.05F * i, 10, 26);
        }

        void tojiru() {
            Vec3 p = e.position().add(0, e.getBbHeight() * 0.5, 0);
            FxContext k = c.with(p, new Vec3(0, 1, 0), 1);
            FxStyle hane = FxStyle.sprite("ink_splash_3").ramp(YAMI).glow(0).bloom(0).soft(0).bias(0.35F);
            float r = c.rand(0, 360);
            k.draw(9, (d, t, a) -> d.billboard(hane.frameAt(Math.min(0.97F, 0.3F + t * 0.65F)).erode(CoreCurve.in((a - 2) / 7F)), p, 3.2F * s * (0.8F + 0.3F * CoreCurve.out(t)), r));
            k.emit("water_droplet").ramp(YAMI).matte().at(p).sphere(0.6F * s).upward(80).speed(0.12F, 0.50F).gravity(0.035F).drag(0.95F).life(12, 26).size(0.06F, 0.18F).streak(0.8F).sizeCurve(Curve.SHRINK).burst(30);
            k.emit("fire_onibi").ramp(HI).at(p).sphere(0.9F * s).outward().speed(0.03F, 0.12F).drag(0.94F).life(16, 34).size(0.08F, 0.20F).glow(0.8F).sizeCurve(Curve.SHRINK).pickFrame().burst(14);
            FxScreen.shake(0.7F, 10, p, 18);
            if (jibun) FxScreen.vignette(0x000000, 1, 8, 20);
            if (FxScreen.near(p, 8) > 0.5F) FxScreen.impact(1, true);
        }

        /** i 番目の行灯の足もと */
        private Vec3 andon(int i, float p) {
            Vec3 k = oo.lerp(o, p);
            float a = (muki0 + 36 * i) * Mth.DEG_TO_RAD, r = WA * s;
            double x = k.x + Mth.sin(a) * r, z = k.z + Mth.cos(a) * r;
            return new Vec3(x, g.height(x, z), z);
        }

        private int kietaKazu() {
            int n = 0;
            for (float k : kieta) if (k < 9000) n++;
            return n;
        }

        private float hodoke(float p) {
            return toku < 0 ? 0 : CoreCurve.clamp((age - 1 + p - toku) / 14F);
        }

        @Override
        protected void tick() {
            oo = o;
            if (kuru < 0) o = o.lerp(e.position(), 0.22);
            if (o.distanceToSqr(gAt) > 1.4) hakaru();
            if (toku < 0 && (e.isRemoved() || age > 400)) toku = age;
            if (kuru >= 0 && age >= kuru + OWARI - 8 && toku < 0) toku = age;
            if (toku >= 0 && age > toku + 14) {
                IMA.remove(e.getId(), this);
                kill();
                return;
            }
            int n = kietaKazu();
            if (n > 0 && c.random.nextInt(12) < n) { // 足もとの闇が立ちのぼる
                float a = c.rand(0, 6.28F), r = c.rand(0.4F, 1.3F) * WA * s;
                double x = o.x + Mth.cos(a) * r, z = o.z + Mth.sin(a) * r;
                c.with(new Vec3(x, g.height(x, z), z), new Vec3(0, 1, 0), 1).emit("shadow_flame").ramp(YAMI).matte().soft(0.3F).at(new Vec3(x, g.height(x, z) + 0.05, z)).upward(8).speed(0.02F, 0.05F).life(14, 26).size(0.12F, 0.34F).sizeCurve(Curve.of(0, 0.5F, 0.4F, 1, 1, 0.4F)).erode(Curve.of(0, 0.2F, 1, 1)).burst(1);
            }
        }

        @Override
        protected void render(FxDraw d, float age) {
            float p = d.partial(), t = this.age - 1 + p, hod = hodoke(p);
            Vec3 k = oo.lerp(o, p);
            int n = 0;
            float kage0 = 0;
            for (float q : kieta) if (q < 9000) {
                n++;
                kage0 += CoreCurve.smooth((t - q) / 10F);
            }
            float ku = kuru < 0 ? -1 : t - kuru;
            // 足もとの闇。灯が消えるほど濃く、広く
            float koi = Math.min(1, kage0 / KAZU) * (1 - hod), hiro = (1.0F + 0.45F * koi) * WA * s * (ku > 40 ? 1 - 0.8F * CoreCurve.in((ku - 40) / 14F) : 1);
            if (koi > 0.01F) {
                d.decal(yami.alpha(Math.min(1, 1.25F * koi)), k, hiro * 1.25F, 0, 1.6F);
                d.decal(yami.alpha(0.9F * koi), k, hiro * 0.95F, 0, 1.6F);
                for (int i = 0; i < 3; i++) d.decal(uzu.frameAt(0.55F).alpha(0.7F * koi).erode(0.25F + 0.1F * i), k, hiro * (1.25F - 0.22F * i), t * (1.6F + i) * (i == 1 ? -1 : 1) + 120 * i, 1.6F);
            }
            for (int i = 0; i < KAZU; i++) {
                if (kieta[i] < -50) continue;
                andonKaku(d, i, t, p, hod);
            }
            // 影。行灯のうしろに一人ずつ
            float shizu = ku < 0 ? 0 : CoreCurve.smooth(ku / 8F);
            for (int i = 0; i < KAZU; i++) {
                float q = kieta[i] < -50 ? t + 20 : t - kieta[i];
                if (q <= 3 || shizu >= 1) continue;
                float deru = CoreCurve.smooth((q - 3) / 9F), a = (muki0 + 36 * i + 18 + 4 * Mth.sin(t * 0.03F + i)) * Mth.DEG_TO_RAD, r = (WA + 1.75F - 0.13F * n) * s;
                double x = k.x + Mth.sin(a) * r, z = k.z + Mth.cos(a) * r;
                d.at(x, g.height(x, z) - 1.9 * s * shizu, z).rotY(a * Mth.RAD_TO_DEG + 180).rotZ(5 * Mth.sin(t * 0.05F + i * 2)).rotX(3 * Mth.sin(t * 0.04F + i));
                kage.draw(d, (0.92F + 0.14F * hash(i + tane)) * s, kageS.erode(Math.max(1 - 0.94F * deru, hod)));
            }
            if (ku >= 0 && kijo != null) kijoKaku(d, k, ku, hod);
        }

        private void andonKaku(FxDraw d, int i, float t, float p, float hod) {
            float t0 = (i - hajime) * 1.1F, deru = CoreCurve.back((t - t0) / 5F);
            if (deru <= 0) return;
            Vec3 a = andon(i, p);
            float kie = t - kieta[i], moe = kie < 0 ? CoreCurve.smooth((t - t0 - 3) / 4F) : 1 - CoreCurve.clamp(kie / 3F), yura = 0.86F + 0.10F * Mth.sin(t * 0.9F + i * 2.1F) + 0.07F * Mth.sin(t * 2.3F + i);
            // 次に消える灯は、直前にふるえる
            if (kie < 0 && (i == 0 || kieta[i - 1] < 9000)) yura -= 0.22F * Math.max(0, Mth.sin(t * 3.1F));
            float hikari = moe * yura, sizumu = kuru < 0 ? 0 : CoreCurve.in((t - kuru - 2 - (i % 5)) / 12F);
            if (sizumu >= 1) return;
            float muki = muki0 + 36 * i;
            d.at(a.x, a.y - 1.2 * s * sizumu, a.z).rotY(muki).rotZ(7 * sizumu * (i % 2 == 0 ? 1 : -1));
            waku.draw(d, 0.86F * s * deru, wakuS.erode(hod));
            d.at(a.x, a.y - 1.2 * s * sizumu, a.z).rotY(muki).rotZ(7 * sizumu * (i % 2 == 0 ? 1 : -1));
            kami.draw(d, 0.86F * s * deru, kamiS.lit(1 - 0.75F * hikari).glow(0.62F * hikari).bloom(0.30F * hikari).tint(FxRamp.mix(0x55607C, 0xFFFFFF, hikari)).erode(hod));
            if (hikari > 0.02F && hod < 1) {
                Vec3 f = a.add(0, 0.40 * s, 0);
                d.billboard(hi.frameAt((t * 0.06F + i * 0.17F) % 1), f, 0.17F * s * hikari, 0);
                d.light(a.add(0, 0.5, 0), 2.6F * s, 0x4A9CFF, 0.42F * hikari * (1 - hod));
            }
        }

        private void kijoKaku(FxDraw d, Vec3 k, float ku, float hod) {
            float oki = 2.0F * s;
            Vec3 a = new Vec3(k.x, g.height(k.x, k.z), k.z);
            // 髪: 闇の池から這いあがり、敵の体に巻きつく。閉じた後はいっしょに沈む
            float nobi = CoreCurve.smooth((ku - 3) / 16F), sime = CoreCurve.smooth((ku - 24) / 7F), siz = CoreCurve.in((ku - 36) / 13F);
            if (nobi > 0 && siz < 1) for (int i = 0; i < 22; i++) {
                float h = hash(i * 7 + tane), h2 = hash(i * 13 + tane), a0 = i * 2.39996F + tane, len = (1.5F + 1.3F * h) * s * nobi, r0 = (1.9F + 0.9F * h2) * s;
                m.clear();
                for (int j = 0; j <= 14; j++) {
                    float u = j / 14F, an = a0 + u * (1.2F + 3.6F * sime * u) + 0.16F * Mth.sin(ku * 0.22F + i + u * 5), r = Mth.lerp(CoreCurve.smooth(u) * (0.55F + 0.45F * sime), r0, 0.44F * s * (1 + 0.3F * h)), y = len * (float) Math.pow(u, 1.15) * (1 - 0.25F * sime * h2) - 0.15F - 2.4F * s * siz;
                    m.add(a.add(Mth.cos(an) * r, y, Mth.sin(an) * r), 0.055F * s * (1 - u * 0.85F));
                }
                d.ribbon(kaminoke.erode(hod), m);
            }
            // 顔と手。青い残り火に下から照らされる
            d.at(a.add(0, -0.02, 0)).litFrom(a.add(0, 2.6 * s, 0)).rotY(mukiKijo);
            kijo.draw(d, oki, kijoS.erode(hod));
            float me = CoreCurve.smooth((ku - 9) / 3F) * (1 - CoreCurve.smooth((ku - 30) / 3F));
            if (me > 0) d.light(a.add(Mth.sin(mukiKijo * Mth.DEG_TO_RAD) * 1.2 * s, 2.4 * s, Mth.cos(mukiKijo * Mth.DEG_TO_RAD) * 1.2 * s), 5 * s, 0x5AA8FF, 0.55F * me);
        }
    }
}
