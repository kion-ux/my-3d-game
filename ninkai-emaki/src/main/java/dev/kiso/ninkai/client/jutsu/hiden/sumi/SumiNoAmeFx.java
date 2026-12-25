package dev.kiso.ninkai.client.jutsu.hiden.sumi;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.client.fx.stage.Stage;
import dev.kiso.ninkai.client.jutsu.BodyFx;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.client.sound.LoopSound;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.entity.JutsuZone;
import dev.kiso.ninkai.jutsu.hiden.sumi.SumiNoAme;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 墨の雨。真っ直ぐに降る黒い針と、刺さって染みていく跡。まわりには薄墨の峰が一筆ずつ立ち、空が紙になる */
public final class SumiNoAmeFx {
    private static final SkyTone KAMI_ZORA = SkyTone.of(0x8F8A86, 0xC4BCAE, 0xEEE6D6).cloud(0.55F, 0x6E6A6C, 0xF6EFE0).land(0xE4DCCE, 0.85F, 0.12F).haze(0.30F);
    private static final FxRamp WASH = FxRamp.stops(0F, 0x6C6970, 0.30F, 0xA39D98, 0.55F, 0xD6CDBE, 1F, 0xF6EFE0);
    private static final int NEEDLES = 2000;

    private SumiNoAmeFx() {}

    public static void register() {
        FxRegistry.register("hiden/sumi_no_ame/scoop", SumiNoAmeFx::scoop);
        FxRegistry.registerEntity("hiden/sumi_no_ame/ame", (JutsuZone e) -> new Ame(e));
    }

    /** 穂から天へ、墨の柱がねじれて抜ける */
    private static void scoop(FxContext c) {
        int seed = c.random.nextInt(999);
        c.every(6, i -> {
            if (i < 1) return;
            Vec3 p = OofudeFx.tip(c.entity());
            if (p != null) SumiInk.drops(c, p, 0.15F, SumiInk.UP, 16, 0.5F, 1.3F, 0.06F, 0.16F, 12);
        });
        c.after(SumiNoAme.SCOOP, () -> {
            Vec3 t = OofudeFx.tip(c.entity()), at = t == null ? c.pos.add(0, 3, 0) : t;
            SumiInk.mist(c, at.add(0, 0.6, 0), 0.4F, new Vec3(0, 0.3, 0), 0.5F, 1.1F, 5, 0.5F);
            FxStyle koi = SumiInk.brush(SumiInk.KOI, 1.0F, 0.04F).uvA(2.4F, 0.9F), usu = SumiInk.brush(SumiInk.USU, 1.0F, 0.12F).uvA(2, 0.8F).alpha(0.6F);
            c.draw(17, (d, q, age) -> {
                float up = 11 * CoreCurve.out((age + 1) / 7F), low = 9 * CoreCurve.smooth((age - 2) / 9F), gone = CoreCurve.smooth((age - 6) / 11F);
                for (int j = 0; j < 9; j++) {
                    float ph = j * 2.39996F + seed, w = 0.20F + 0.22F * hash(j + seed), wide = 0.25F + 0.75F * hash(j * 3 + seed);
                    d.at(at).cloth((j < 6 ? koi : usu).erode(gone), 22, 3, (u, v, o) -> {
                        float y = Mth.lerp(u, low, up), a = ph + y * (0.10F + 0.16F * wide) + age * 0.16F, r = 0.08F + 0.15F * y * wide;
                        float e = (v * 2 - 1) * w * (0.35F + u);
                        o.set(Mth.cos(a) * r - Mth.sin(a) * e, y, Mth.sin(a) * r + Mth.cos(a) * e);
                        o.erode = Mth.clamp(0.5F * u * u + gone, 0, 1);
                    });
                }
            });
        });
    }

    private static float hash(int i) {
        // Mth.sin は大きな値で同じ答えになり、雨が一か所へ集まる。整数のまま混ぜる
        int h = i * 0x9E3779B9;
        h = (h ^ h >>> 15) * 0x85EBCA6B;
        h = (h ^ h >>> 13) * 0xC2B2AE35;
        return (h >>> 8) / 16777216F;
    }

    private static final class Ame extends BodyFx<JutsuZone> {
        private final Vec3 zero;
        private final FxGround ground;
        /** 日輪の立つ向き。術者が見ていた空 */
        private final float an;

        Ame(JutsuZone e) {
            super(e);
            zero = e.position();
            an = ((e.getOwner() == null ? 0 : e.getOwner().getYRot()) + 90 - 24) * Mth.DEG_TO_RAD;
            ground = FxGround.around(e.level(), zero, SumiNoAme.RADIUS + 4);
            // 染みより先に敷く（あとから落ちる墨が、紙の上に乗るように）
            c.draw(SumiNoAme.LIFE + 24, (d, t, a) -> paper(d, a, CoreCurve.smooth((a - SumiNoAme.LIFE) / 22F), Math.min(1, 0.3F + a / 14F)));
            Stage.sky(zero, 34, KAMI_ZORA, 16, SumiNoAme.LIFE - 20, 34);
            LoopSound.follow(e, "hiden.ame.rain", 1.6F, () -> !e.ending()).fade(8, 20);
        }

        @Override
        protected void update() {
            if (e.ending()) return;
            float r = SumiNoAme.RADIUS * Math.min(1, 0.3F + age / 14F);
            for (int i = 0; i < 7; i++) {
                Vec3 p = spot(r);
                SumiInk.drops(c, p.add(0, 0.05, 0), 0.03F, SumiInk.UP, 50, 0.05F, 0.16F, 0.02F, 0.05F, 3);
            }
            SumiInk.stain(c, spot(r), c.rand(0.12F, 0.42F), 60 + c.random.nextInt(50));
            // 濡れた敵の体を、墨が伝って落ちる
            if (age % 2 == 0) for (LivingEntity t : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(1))) {
                if (t == e.getOwner() || !t.isAlive() || !NkEffects.has(t, NkEffects.SUMIZOMI)) continue;
                double w = t.getBbWidth() * 0.62;
                float a = c.rand(0, Mth.TWO_PI);
                Vec3 p = t.position().add(Mth.cos(a) * w, t.getBbHeight() * c.rand(0.35F, 1.0F), Mth.sin(a) * w);
                SumiInk.drops(c, p, 0.10F, new Vec3(0, -1, 0), 8, 0.01F, 0.07F, 0.07F, 0.15F, 3);
                if (age % 8 == 0) SumiInk.stain(c, t.position().add(c.rand(-0.4F, 0.4F), 0, c.rand(-0.4F, 0.4F)), c.rand(0.4F, 0.8F), 90);
            }
            if (age % 7 == 0) SumiInk.stain(c, spot(r), c.rand(0.8F, 2.1F), 120 + c.random.nextInt(60));
            if (age % 5 == 0) SumiInk.mist(c, spot(r).add(0, 0.25, 0), 0.6F, new Vec3(c.rand(-0.02F, 0.02F), 0, c.rand(-0.02F, 0.02F)), 0.9F, 1.8F, 1, 0.26F);
        }

        private Vec3 spot(float r) {
            float a = c.rand(0, Mth.TWO_PI), q = r * Mth.sqrt(c.rand(0, 1));
            double x = zero.x + Mth.cos(a) * q, z = zero.z + Mth.sin(a) * q;
            return new Vec3(x, ground.height(x, z), z);
        }

        @Override
        public void render(FxDraw d, float partial) {
            float a = age + partial, end = e.fade(partial), in = Math.min(1, 0.3F + a / 14F);
            peaks(d, a, end);
            needles(d, a, end, in);
        }

        /** 地に敷く紙。濡れた薄墨の暈しが、縁からにじみ出る */
        private void paper(FxDraw d, float a, float end, float in) {
            float k = CoreCurve.smooth(a / 26F), r = 21F * (0.35F + 0.65F * in);
            FxStyle s = FxStyle.tile("noise", "flow").ramp(WASH).heat(1.15F).glow(0).bloom(0).lit(0.85F).calm(0.35F).uvA(1.7F, 1.7F).uvB(1.0F, 1.0F).warp(0.4F).edgeSoft(0.35F).soft(0);
            d.decal(s.alpha(0.86F * k * (1 - end)).erode(0.10F + 0.5F * (1 - k) + 0.6F * end), zero, r, 30, 1.6F);
        }

        /** 三つに二つは霧のように細い線、残りは筆から落ちた太い一滴。太い滴は地で弾け、小さな花に滲む */
        private void needles(FxDraw d, float a, float end, float in) {
            FxStyle ink = FxStyle.tile("fude").ramp(SumiInk.KOI).heat(0.7F).glow(0).bloom(0).lit(0.3F).calm(0.8F).edge(0, 0.10F).edgeSoft(0.2F).soft(0);
            FxStyle thin = FxStyle.tile("fude").ramp(SumiInk.USU).heat(0.62F).glow(0).bloom(0).lit(0.4F).calm(0.9F).edge(0, 0.12F).edgeSoft(0.3F).soft(0);
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            int n = (int) (NEEDLES * Math.min(1, a / 10F));
            for (int i = 0; i < n; i++) {
                boolean drop = i % 3 == 0;
                float per = drop ? 11 + 7 * hash(i * 3 + 1) : 7 + 5 * hash(i * 3 + 1), tt = a + per * hash(i * 7 + 2), q = tt % per;
                int turn = (int) (tt / per);
                if (end > 0 && a - q > SumiNoAme.LIFE) continue;
                float fall = drop ? 5 : 6;
                if (!drop && q >= fall) continue;
                int s = i * 131 + turn * 977 + e.seed() % 1000;
                float an = hash(s) * Mth.TWO_PI, r = SumiNoAme.RADIUS * in * (float) Math.pow(hash(s + 1), 0.60);
                double x = zero.x + Mth.cos(an) * r, z = zero.z + Mth.sin(an) * r, y = ground.height(x, z), near = cam.distanceToSqr(x, cam.y, z);
                if (near < 4) continue;
                float slant = 0.10F * (hash(s + 5) - 0.5F), big = hash(s + 3);
                if (q < fall) {
                    double top = y + (1 - q / fall) * 12;
                    float len = drop ? 0.7F + 0.9F * big : 1.8F + 3.4F * big, w = (drop ? 0.014F + 0.030F * big * big : 0.005F + 0.008F * big) * (float) Math.min(1, 0.30 + Math.sqrt(near) / 12);   // 目の前の雨は棒に見えるので細く
                    if (!drop) {
                        d.beam(thin.alpha(0.7F), new Vec3(x + slant * len, top + len, z), new Vec3(x, top, z), w);
                        continue;
                    }
                    // 筆の一滴: 上は毛のように細く、先が丸く膨らむ
                    float dx = (float) (x - cam.x), dz = (float) (z - cam.z), m = 1 / Mth.sqrt(dx * dx + dz * dz), cx = -dz * m, cz = dx * m;
                    d.at(new Vec3(x, top, z)).cloth(ink.erode(0).alpha(0.95F), 7, 1, (u, v, o) -> {
                        float wide = w * 1.5F * (u < 0.86F ? 0.10F + 0.90F * u * u * u / 0.636F : Mth.sqrt(Math.max(0, 1 - (u - 0.86F) * (u - 0.86F) / 0.0196F))), h = (v * 2 - 1) * wide;
                        o.set(slant * len * (1 - u) + cx * h, len * (1 - u), cz * h);
                    });
                    continue;
                }
                float k = (q - fall) / (per - fall), sz = 0.10F + 0.26F * big, open = CoreCurve.out(Math.min(1, (q - fall + 0.6F) / 4F)), gone = CoreCurve.smooth((k - 0.45F) / 0.55F);
                FxStyle hana = SumiInk.sprite("ink_splash_" + (1 + (s & 0x7fffffff) % 5), SumiInk.KOI).lit(0.6F).alpha(0.9F).frame(3);
                d.at(new Vec3(x, y + 0.025 + 0.010 * hash(s + 7), z)).rotY(hash(s + 6) * 360).cloth(hana.erode(gone), 1, 1, (u, v, o) -> o.set((u * 2 - 1) * sz * open, 0, (v * 2 - 1) * sz * open));
                // 弾けて立つ、ごく小さな王冠
                if (near < 110 && q - fall < 4) {
                    float up = CoreCurve.out((q - fall + 0.5F) / 2F), off = CoreCurve.smooth((q - fall - 0.8F) / 3.2F);
                    for (int j = 0; j < 4; j++) d.at(new Vec3(x, y, z)).rotY(j * 90 + 70 * big).move(0, 0, 0.03F).petal(ink.erode(off), (0.12F + 0.22F * big) * up, 0.028F + 0.03F * big, 62, -30, 0.3F, 0, off);
                }
            }
        }

        /** 薄墨の峰。遠いほど淡い三重。一筆ずつ横へ引かれて立つ */
        private void peaks(FxDraw d, float a, float end) {
            int seed = e.seed() % 500;
            Vec3 out = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(zero);
            boolean far = out.horizontalDistance() > 13; // 外から眺める時、手前の峰で中を隠さない
            for (int l = 2; l >= 0; l--) {
                float rad = 13.2F + 1.5F * l, tall = 4.6F + 2.7F * l, p = CoreCurve.smooth((a - 3 - (2 - l) * 5) / 20F);
                if (p <= 0) continue;
                int k = l;
                FxStyle s = SumiInk.brush(l == 0 ? SumiInk.KOI : SumiInk.USU, l == 0 ? 1.5F : 1.05F - 0.12F * l, 0).edge(0, 0).uvA(7, 0.9F).lit(0.55F).alpha((l == 0 ? 0.42F : 0.42F) * (1 - end)).edgeSoft(0.25F);
                d.at(zero).cloth(s, 72, 5, (u, v, o) -> {
                    float an = u * Mth.TWO_PI + k * 0.7F, x = u * 9 + k * 40;
                    float q = Math.abs(FudeMoji.wob(x, seed)) * 0.62F + 0.30F * Math.abs(FudeMoji.wob(x * 2.7F, seed + 9)) + 0.10F * FudeMoji.wob(x * 8, seed + 21);
                    // 継ぎ目をそろえる
                    float seam = Math.min(1, Math.min(u, 1 - u) * 12);
                    float h = tall * (0.18F + q * seam);
                    o.set(Mth.cos(an) * rad, -0.6F + (h + 0.6F) * v, Mth.sin(an) * rad);
                    // 稜線は濃く、裾は霞に溶ける
                    boolean near = far && Mth.cos(an) * out.x + Mth.sin(an) * out.z > 0;
                    o.alpha = (0.10F + 0.90F * v) * (near ? 0.3F : 1);
                    o.erode = Mth.clamp((1 - v) * 0.30F + (u > p ? 1 : 0) + 0.7F * end, 0, 1);
                });
            }
            // 峰の裾を埋める霞。紙の外の色を、遠くまで見せない
            float mist = CoreCurve.smooth((a - 8) / 22F) * (1 - end);
            if (mist > 0) {
                FxStyle kasumi = FxStyle.tile("noise", "flow").ramp(SumiInk.KAMI).heat(1.25F).glow(0).bloom(0).lit(0.9F).calm(0.7F).uvA(1, 5).uvB(1, 3).scrollA(0, 0.0012F).warp(0.2F).edge(0, 0).edgeSoft(0.4F).soft(0.5F);
                for (int l = 0; l < 2; l++) {
                    float rad = 12.9F + 1.9F * l, tall = 1.9F + 1.3F * l;
                    d.at(zero).cloth(kasumi.alpha(0.88F * mist), 6, 60, (u, v, o) -> {
                        float an = v * Mth.TWO_PI, h = tall * (1 + 0.25F * Mth.sin(an * 5 + rad) + 0.12F * Mth.sin(an * 11 + rad));
                        o.set(Mth.cos(an) * rad, -0.8F + (h + 0.8F) * u, Mth.sin(an) * rad);
                        o.alpha = (1 - CoreCurve.smooth((u - 0.35F) / 0.65F)) * (far && Mth.cos(an) * out.x + Mth.sin(an) * out.z > 0 ? 0.25F : 1);
                    });
                }
            }
            // 朱の日輪
            float sun = CoreCurve.out((a - 14) / 10F) * (1 - end);
            if (sun <= 0) return;
            // 含みの多い朱を、横へ幾度も重ねて塗った丸。縁は掠れて残る
            FxStyle shu = SumiInk.brush(FudeMoji.SHU, 1.0F, 0).edge(0, 0).uvA(0.45F, 1.7F).calm(0.85F).alpha(0.92F * Math.min(1, sun));
            Vec3 at = zero.add(Mth.cos(an) * 16.6, 6.4, Mth.sin(an) * 16.6);
            d.at(at).face(zero.add(0, 6.4, 0).subtract(at)).rotZ(-9).cloth(shu, 22, 22, (u, v, o) -> {
                float x = u * 2 - 1, y = v * 2 - 1, r = 2.2F * (0.7F + 0.3F * sun), rim = Math.max(Math.abs(x), Math.abs(y));
                o.set(x * Mth.sqrt(1 - y * y / 2) * r, y * Mth.sqrt(1 - x * x / 2) * r, 0);
                // 左から右へ塗り広がる
                o.erode = Mth.clamp((rim > 0.93F ? 0.42F : 0.05F) + (u * 0.9F > sun ? 1 : 0), 0, 1);
            });
        }
    }
}
