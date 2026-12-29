package dev.kiso.ninkai.client.jutsu.teiban;

import dev.kiso.ninkai.client.fx.Curve;
import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEngine;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxModel;
import dev.kiso.ninkai.client.fx.FxNode;
import dev.kiso.ninkai.client.fx.FxPose;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxScreen;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.kiso.ninkai.jutsu.pack.teiban.Mijingakure.*;

/**
 * 題: 捕まえたつもりの相手が、紙吹雪になる。
 * 姿がそのまま欠片の集まりへ変わる（欠片は体のあった場所から飛び出す）。輪になって広がり、宙でぴたりと止まり、また思い出したように降る。
 * 見せ場は止まった一瞬と、誰も居なくなった所で揺れる笠。
 */
public final class MijingakureFx {
    private static final FxStyle KAKERA = FxStyle.texture(NkId.of("textures/fx_mesh/mijin/kakera.png")).lit(0.92F).glow(0.05F).bloom(0.02F).soft(0).solid(true),
        HUDA = FxStyle.texture(NkId.of("textures/fx_mesh/mijin/zannen.png")).lit(0.92F).glow(0.06F).bloom(0.02F).soft(0).solid(true);
    private static final FxRamp KEMURI = FxRamp.stops(0F, 0x16141A, 0.35F, 0x3E3A40, 0.7F, 0x827A74, 1F, 0xCFC4B4), HI = FxRamp.stops(0F, 0x5A1204, 0.35F, 0xE0521A, 0.7F, 0xFFC45A, 1F, 0xFFFBE4),
        SUJI = FxRamp.stops(0F, 0x1A1418, 0.5F, 0xC8B89C, 1F, 0xFFFDF2);

    private MijingakureFx() {}

    public static void register() {
        FxRegistry.register("ninpo/mijingakure/tama", MijingakureFx::tama);
        FxRegistry.register("ninpo/mijingakure/don", c -> FxEngine.add(new Mijin(c)));
        FxRegistry.register("ninpo/mijingakure/nerai", MijingakureFx::nerai);
        FxRegistry.register("ninpo/mijingakure/deru", MijingakureFx::deru);
    }

    // ------------------------------------------------------------ 火薬玉

    private static void tama(FxContext c) {
        FxModel m = new FxModel("jutsu/mijin_tama");
        FxStyle s = m.plain();
        FxAnchor te = c.bone("hand_r");
        FxPose p = new FxPose();
        Vec3[] ima = {c.pos.add(0, 1, 0)};
        Vec3 saki = c.pos.add(c.dir.scale(0.35)).add(0, 0.15, 0);
        c.draw(DON, (d, t, a) -> {
            // 手から放して、足もとで一度はずむ
            if (a < 3 && te.resolve(d.partial(), p)) {
                d.anchor(p).move(0, -0.10, -0.05);
                m.draw(d, 1, s);
                ima[0] = d.toWorld(0, 0, 0);
                return;
            }
            float k = CoreCurve.clamp((a - 3) / 3F), h = (float) Mth.lerp(k * k, Math.max(0.4, ima[0].y - saki.y), 0);
            if (a > 6) h = 0.12F * Mth.sin((a - 6) / 2F * Mth.PI);
            Vec3 q = new Vec3(Mth.lerp(k, ima[0].x, saki.x), saki.y + h, Mth.lerp(k, ima[0].z, saki.z));
            m.draw(d.at(q).rotX(a * 38).rotZ(a * 17), 1, s);
        });
        c.every(DON, i -> {
            Vec3 q = i < 4 ? c.pos.add(c.dir.scale(0.3)).add(0, 1.0 - 0.2 * i, 0) : saki.add(0, 0.2, 0);
            c.emit("light_sparkle").ramp(HI).glow(0.8F).bloom(0.4F).at(q).sphere(0.04F).outward().lift(0.4F).speed(0.03F, 0.10F).gravity(0.008F).drag(0.92F).life(4, 9).size(0.05F, 0.13F).burst(3);
        });
    }

    // ------------------------------------------------------------ 弾ける

    private static float hash(int n) {
        float q = Mth.sin(n * 12.9898F + 2.3F) * 43758.547F;
        return q - Mth.floor(q);
    }

    private static final class Mijin extends FxNode {
        static final int N = 280, TOMARU = 5, UGOKU = 13, KASA = 44, HUDA_T = KAKURE + 6, OWARI = 128;
        final FxContext c;
        final Vec3 o;
        final Entity me;
        final float yaw;
        final FxGround g;
        final float[] v = new float[N * 96];
        final float[] f = new float[48];
        int n;
        final FxModel kasa = new FxModel("jutsu/mijin_kasa");
        final FxStyle sk = kasa.plain();
        final Vec3 kasaAt, hudaAt;

        Mijin(FxContext c) {
            super(-1);
            this.c = c;
            o = c.pos;
            me = c.entity();
            yaw = (float) Mth.atan2(c.dir.x, c.dir.z);
            g = c.ground((float) WA + 2);
            Vec3 k = o.add(-0.25 * Math.sin(yaw), 0, -0.25 * Math.cos(yaw)), h = o.add(c.dir.scale(0.75)).add(-c.dir.z * 0.35, 0, c.dir.x * 0.35);
            kasaAt = new Vec3(k.x, g.height(k.x, k.z), k.z);
            hudaAt = new Vec3(h.x, g.height(h.x, h.z), h.z);
            if (me != null) Kakure.kakusu(me);
            bakuhatu();
        }

        private void bakuhatu() {
            Vec3 m = o.add(0, 0.9, 0);
            FxScreen.flash(0xFFE6B0, 0.30F, 3);
            FxScreen.shake(0.42F, 9, o, 22);
            c.emit("smoke_billow").ramp(KEMURI).matte().lit(0.9F).soft(0.5F).at(o.add(0, 0.35, 0)).ring(0.7F, 0.25F).outward().lift(0.12F).speed(0.16F, 0.34F).drag(0.84F).life(26, 46).size(0.8F, 1.5F).sizeCurve(Curve.PUFF).alpha(0.8F, Curve.HOLD_FADE).spin(-3, 3).burst(30);
            c.emit("smoke_billow").ramp(KEMURI).matte().lit(0.9F).soft(0.5F).at(o.add(0, 0.7, 0)).sphere(0.6F).outward().lift(-0.05F).speed(0.05F, 0.12F).drag(0.86F).life(20, 34).size(0.6F, 1.1F).sizeCurve(Curve.PUFF).alpha(0.7F, Curve.HOLD_FADE).spin(-3, 3).burst(16);
            c.emit("light_sparkle").ramp(HI).glow(0.9F).bloom(0.5F).at(m).sphere(0.4F).outward().speed(0.14F, 0.42F).gravity(0.012F).drag(0.90F).life(8, 18).size(0.08F, 0.20F).burst(30);
            FxStyle hi = FxStyle.glow().ramp(HI).glow(1).bloom(0.8F).lit(0).soft(0.3F), wa = FxStyle.brushRing(0.80F, 0.16F).ramp(SUJI).glow(0.25F).bloom(0.05F).lit(0.2F), wa2 = FxStyle.brushRing(0.86F, 0.08F).ramp(HI).glow(0.7F).bloom(0.4F).lit(0);
            c.draw(5, (d, t, a) -> d.billboard(hi.alpha(1 - t), m, 1.6F + 2.2F * CoreCurve.out(t), 0));
            c.draw(16, (d, t, a) -> {
                float r = (float) WA * CoreCurve.out(t);
                d.groundRing(wa.alpha(0.9F * (1 - t)).erode(t * 0.8F), o, Math.max(0, r - 0.9F), r + 0.15F, 0.05F, g);
                d.groundRing(wa2.alpha(1 - t).erode(t * 0.6F), o, Math.max(0, r - 0.35F), r + 0.25F, 0.07F, g);
            });
            c.debris(o.add(0, 0.1, 0), UP, 70, 0.34F, 16, 0.14F);
            // 止まった一瞬だけ、世界が墨絵になる
            c.after(TOMARU - 1, () -> {
                if (net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(o) < 26 * 26) FxScreen.mode(FxScreen.Grade.SUMIE, 1, UGOKU - TOMARU - 1, 5);
            });
        }

        static final Vec3 UP = new Vec3(0, 1, 0);

        @Override
        protected void tick() {
            if (me != null && age > KAKURE + 14) Kakure.modosu(me);
            if (age == KASA) {
                c.emit("smoke_poof_small").ramp(KEMURI).matte().at(kasaAt).ring(0.5F, 0.1F).outward().speed(0.02F, 0.07F).drag(0.88F).life(12, 22).size(0.2F, 0.4F).alpha(0.5F, Curve.HOLD_FADE).burst(8);
            }
            if (age > 12 && age < OWARI - 20 && age % 4 == 0) {
                Vec3 k = kasa(age);
                c.emit("smoke_steam").ramp(KEMURI).matte().at(k.add(0.35 * Math.sin(yaw + 1), 0.2, 0.35 * Math.cos(yaw + 1))).sphere(0.05F).dir(UP, 14).speed(0.02F, 0.05F).drag(0.97F).turbulence(0.003F, 0.5F).life(22, 38).size(0.10F, 0.26F).sizeCurve(Curve.PUFF).alpha(0.45F, Curve.HOLD_FADE).burst(1);
            }
            if (age == OWARI) {
                c.emit("smoke_poof_small").ramp(KEMURI).matte().at(kasaAt.add(0, 0.2, 0)).sphere(0.35F).outward().speed(0.02F, 0.07F).drag(0.88F).life(12, 22).size(0.3F, 0.55F).alpha(0.6F, Curve.HOLD_FADE).burst(9);
                c.emit("smoke_poof_small").ramp(KEMURI).matte().at(hudaAt).sphere(0.15F).outward().speed(0.01F, 0.05F).drag(0.88F).life(10, 18).size(0.15F, 0.3F).alpha(0.5F, Curve.HOLD_FADE).burst(4);
                if (me != null) Kakure.modosu(me);
                kill();
            }
        }

        /** 欠片の時計。5〜13 のあいだ、ほとんど進まない */
        static float tokei(float a) {
            return a < TOMARU ? a : a < UGOKU ? TOMARU + (a - TOMARU) * 0.05F : TOMARU + (UGOKU - TOMARU) * 0.05F + (a - UGOKU);
        }

        Vec3 kasa(float a) {
            float t = CoreCurve.clamp(tokei(a) / tokei(KASA));
            double h = 1.7 + 7.4 * t * (1 - t) * 1.35 - 1.7 * t + (t < 1 ? 0.10 * Math.sin(a * 0.5) * t : 0);
            return kasaAt.add(0.55 * Math.sin(t * 7) * (1 - t), Math.max(0, h) + 0.14, 0.55 * Math.cos(t * 7) * (1 - t) - 0.55 * (1 - t));
        }

        private void kado(float[] q, Vec3 p, float u, float w, float s) {
            q[n] = (float) p.x;
            q[n + 1] = (float) p.y;
            q[n + 2] = (float) p.z;
            q[n + 3] = u;
            q[n + 4] = w;
            q[n + 5] = s;
            n += 6;
        }

        private void ita(float[] q, Vec3 p, Vec3 x, Vec3 y, float u0, float v0, float u1, float v1, float s0, float s1) {
            Vec3 a = p.subtract(x).add(y), b = p.add(x).add(y), c = p.add(x).subtract(y), d = p.subtract(x).subtract(y);
            kado(q, a, u0, v0, s0);
            kado(q, b, u1, v0, s0);
            kado(q, c, u1, v1, s0);
            kado(q, d, u0, v1, s0);
            kado(q, d, u0, v1, s1);
            kado(q, c, u1, v1, s1);
            kado(q, b, u1, v0, s1);
            kado(q, a, u0, v0, s1);
        }

        @Override
        protected void render(FxDraw d, float a) {
            java.util.Arrays.fill(v, 0);
            n = 0;
            float t = tokei(a);
            for (int i = 0; i < N; i++) {
                float h0 = hash(i * 7 + 1), h1 = hash(i * 7 + 2), h2 = hash(i * 7 + 3), h3 = hash(i * 7 + 4), h4 = hash(i * 7 + 5);
                // 種類: 紙 45% / 木っ端 27% / 布 18% / 藁 10%
                int e = h0 < 0.45F ? (int) (h1 * 6) : h0 < 0.72F ? 6 + (int) (h1 * 4) : h0 < 0.90F ? 10 + (int) (h1 * 4) : 14 + (int) (h1 * 2);
                boolean ki = e >= 6 && e < 10, nuno = e >= 10 && e < 14, kami = e < 6;
                float size = kami ? 0.075F + 0.07F * h2 : ki ? 0.12F + 0.17F * h2 : nuno ? 0.13F + 0.16F * h2 : 0.12F + 0.08F * h2;
                Vec3 b = KochouNoYumeFx.karada(i, yaw);
                double an = Math.atan2(b.x + 0.3 * (h3 - 0.5), b.z + 0.3 * (h4 - 0.5)) + 0.5 * (h2 - 0.5);
                float far = (float) WA * (0.36F + 0.62F * Mth.sqrt(h3)) * (ki ? 1.08F : nuno ? 0.86F : 1), k = 1 - (float) Math.exp(-t / 2.4F);
                float up = (0.5F + 2.1F * h4) * (1.15F - 0.45F * h3), ti = Math.max(0, t - 4.5F);
                // 落ち方: 木は石のように、紙と布はひらひらと
                float otiru = ki ? 0.024F * ti * ti : (kami ? 0.052F : 0.066F) * (0.8F + 0.5F * h2) * (ti - 5 * (1 - (float) Math.exp(-ti / 5)));
                float yure = ki ? 0 : (kami ? 0.24F : 0.18F) * Math.min(1, ti / 8);
                double x = o.x + b.x + Math.sin(an) * far * k + yure * Mth.sin(ti * 0.23F + i), z = o.z + b.z + Math.cos(an) * far * k + yure * Mth.cos(ti * 0.19F + i * 2);
                double soko = g.height(x, z) + 0.015 + 0.0009 * (i % 23), y = o.y + b.y + up * k - otiru;
                boolean tuita = y <= soko;
                // 着いてからどれだけ経ったか、で寝かせる
                float neru = tuita ? CoreCurve.clamp((float) (soko - y) / (ki ? 0.5F : 0.16F)) : 0, kieru = CoreCurve.smooth((a - 74 - 34 * h1) / 14F);
                if (kieru >= 1) continue;
                size *= (1 - kieru) * Math.min(1, 0.35F + a * 0.35F);
                float r0 = 6.28F * h1 + (tuita && neru >= 1 ? 0 : 1) * t * (0.55F - 0.35F * CoreCurve.clamp(ti / 14F)) * (h2 > 0.5F ? 1 : -1) + (neru >= 1 ? i : 0), r1 = Mth.lerp(neru, 6.28F * h2 + t * 0.42F * (h3 > 0.5F ? 1 : -1), 0);
                Vec3 yo = new Vec3(Mth.cos(r0), 0, Mth.sin(r0)), oku = new Vec3(-Mth.sin(r0) * Mth.cos(r1), Mth.sin(r1), Mth.cos(r0) * Mth.cos(r1));
                Vec3 p = new Vec3(x, Math.max(y, soko), z);
                float u = (e % 8) / 8F, w = (e / 8) / 2F, sh = 0.86F + 0.22F * Math.abs(Mth.cos(r1));
                ita(v, p, yo.scale(ki ? size * 0.75 : size), oku.scale(size), u + 0.002F, w + 0.004F, u + 0.123F, w + 0.496F, sh, sh * 0.82F);
                // 木っ端は厚みのぶん、直角にもう一枚
                if (ki) ita(v, p, yo.cross(oku).scale(size * 0.42), oku.scale(size), u + 0.002F, w + 0.004F, u + 0.123F, w + 0.496F, sh * 0.72F, sh * 0.66F);
            }
            if (n > 0) d.at(0, 0, 0).mesh(KAKERA, v);
            kasaKaku(d, a);
            hudaKaku(d, a);
        }

        private void kasaKaku(FxDraw d, float a) {
            float nokori = 1 - CoreCurve.smooth((a - OWARI + 6) / 6F);
            Vec3 k = kasa(a);
            float t = tokei(a), yu = a < KASA ? 0 : 26 * (float) Math.exp(-(a - KASA) / 13F) * Mth.cos((a - KASA) * 0.55F);
            d.at(k).rotY(yaw * Mth.RAD_TO_DEG + 40 + 22 * Math.min(t, tokei(KASA)));
            if (a < KASA) d.rotX(24 * Mth.sin(t * 0.33F)).rotZ(18 * Mth.cos(t * 0.27F) + 150 * (1 - CoreCurve.smooth(t / 12F)));
            else d.move(0, -0.10 + 0.0032 * Math.abs(yu), 0).rotX(yu).rotZ(yu * 0.35F + 5);
            kasa.draw(d, nokori, sk);
        }

        /** 振り子のように左右へ滑りながら、一枚だけ降りてくる */
        private void hudaKaku(FxDraw d, float a) {
            float t = a - HUDA_T, T = 34;
            if (t < 0) return;
            float k = Math.min(1, t / T), sw = Mth.sin(t * 0.30F) * (1 - k * k), de = CoreCurve.out(t / 4F), ne = CoreCurve.smooth((t - T + 5) / 5F), kie = 1 - CoreCurve.smooth((a - OWARI + 5) / 5F);
            Vec3 s = new Vec3(-c.dir.z, 0, c.dir.x), p = hudaAt.add(s.scale(0.75 * sw)).add(0, 0.055 + 2.7 * (1 - k) + 0.22 * sw * sw, 0);
            // 前を向いて降り、着くと少し反って地面に寝る
            float katamuki = Mth.lerp(ne, 24 + 16 * sw, 88), hineri = 52 * Mth.cos(t * 0.30F) * (1 - k * k) * 0.55F;
            float cy = Mth.cos(yaw), sy = Mth.sin(yaw);
            Vec3 mae = new Vec3(sy, 0, cy), x = s.scale(-1).yRot(hineri * Mth.DEG_TO_RAD), nz = mae.yRot(hineri * Mth.DEG_TO_RAD), y = new Vec3(0, Mth.cos(katamuki * Mth.DEG_TO_RAD), 0).subtract(nz.scale(Mth.sin(katamuki * Mth.DEG_TO_RAD)));
            n = 0;
            ita(f, p.add(y.scale(0.02)), x.scale(0.24 * de * kie), y.scale(0.48 * de * kie), 0, 0, 1, 1, 1.05F, 0.9F);
            d.at(0, 0, 0).mesh(HUDA, f);
        }
    }

    // ------------------------------------------------------------ 行き先と、現れる所

    /** 本人にだけ見える行き先。紙切れが小さな輪になって回る */
    private static void nerai(FxContext c) {
        if (!c.mine()) return;
        FxStyle wa = FxStyle.brushRing(0.84F, 0.08F).ramp(SUJI).glow(0.4F).bloom(0.1F).lit(0);
        FxGround g = c.ground(2);
        c.draw(3, (d, t, a) -> {
            d.groundRing(wa.alpha(0.85F), c.pos, 0.42F, 0.62F, 0.05F, g);
            d.groundRing(wa.alpha(0.55F), c.pos, 0.12F, 0.20F, 0.05F, g);
        });
    }

    private static void deru(FxContext c) {
        Entity me = c.entity();
        if (me != null) Kakure.modosu(me);
        c.emit("smoke_billow").ramp(KEMURI).matte().lit(0.9F).soft(0.4F).at(c.pos.add(0, 0.5, 0)).sphere(0.4F).outward().speed(0.05F, 0.14F).drag(0.85F).life(14, 26).size(0.4F, 0.8F).sizeCurve(Curve.PUFF).alpha(0.7F, Curve.HOLD_FADE).spin(-3, 3).burst(12);
        // 紙切れが体へ吸いついて戻る
        float yaw = (float) Mth.atan2(c.dir.x, c.dir.z);
        float[] v = new float[60 * 48];
        c.draw(9, (d, t, a) -> {
            java.util.Arrays.fill(v, 0);
            int o = 0;
            for (int i = 0; i < 60; i++) {
                Vec3 b = KochouNoYumeFx.karada(i * 3 + 1, yaw);
                float k = 1 - CoreCurve.out(t), h = hash(i), r = 6.28F * h + a * 0.8F, s = 0.09F * (1 - t * 0.7F);
                Vec3 p = c.pos.add(b).add(new Vec3(b.x * 5 + 0.6 * (h - 0.5), 0.9 * (h - 0.3), b.z * 5).scale(k));
                Vec3 x = new Vec3(Mth.cos(r) * s, 0, Mth.sin(r) * s), y = new Vec3(0, s * Mth.cos(r * 1.7F), s * Mth.sin(r * 1.7F));
                float u = (i % 6) / 8F;
                Vec3[] q = {p.subtract(x).add(y), p.add(x).add(y), p.add(x).subtract(y), p.subtract(x).subtract(y)};
                for (int z = 0; z < 8; z++) {
                    int w = z < 4 ? z : 7 - z;
                    v[o++] = (float) q[w].x;
                    v[o++] = (float) q[w].y;
                    v[o++] = (float) q[w].z;
                    v[o++] = u + (w == 1 || w == 2 ? 0.123F : 0.002F);
                    v[o++] = w > 1 ? 0.496F : 0.004F;
                    v[o++] = 1;
                }
            }
            d.at(0, 0, 0).mesh(KAKERA, v);
        });
    }
}
