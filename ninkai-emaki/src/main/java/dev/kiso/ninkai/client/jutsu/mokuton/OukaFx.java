package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.OukaKekkai.*;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 木遁・桜花結界の見た目: 噴き上がって垂れる枝垂れ桜、花の簾、舞う花びら。最後は空いっぱいの桜の紋になって散る */
final class OukaFx {
    private static final int EDA = 9, WAKE = 2, DAN = 9, NE = 6, SOTO = 50, UCHI = 30, FUSHI = 8, FUSA = 210, MAU = 90, KATA = 330, CHIRI = 900;
    /** 花の色: 紅の影から、花の白へ */
    static final FxRamp HANA = FxRamp.stops(0F, 0x8E2C54, 0.30F, 0xD8668E, 0.58F, 0xF8AEC4, 0.84F, 0xFFE0E8, 1F, 0xFFFFFF);

    private OukaFx() {}

    static void register() {
        FxRegistry.register("mokuton/ouka_kekkai/sakura", OukaFx::sakura);
        FxRegistry.register("mokuton/ouka_kekkai/mamoru", OukaFx::mamoru);
        FxRegistry.register("mokuton/ouka_kekkai/yaiba", OukaFx::yaiba);
    }

    private static FxStyle iro() {
        return FxStyle.texture(NkId.of("textures/fx_mesh/mokuton/sakura.png")).lit(1).soft(0).solid(true);
    }

    /** 枝垂れ桜。根元を原点にした座標で組む */
    private static final class Ki {
        final Vec3 at;
        final float[] eAz = new float[EDA * (1 + WAKE)], eR = new float[EDA * (1 + WAKE)], ePeak = new float[EDA * (1 + WAKE)], eDown = new float[EDA * (1 + WAKE)], eOkure = new float[EDA * (1 + WAKE)];
        final float[] sAz = new float[SOTO + UCHI], sR0 = new float[SOTO + UCHI], sR1 = new float[SOTO + UCHI], sY1 = new float[SOTO + UCHI], sP = new float[SOTO + UCHI];
        final float[][] fusa = new float[FUSA][];
        final float[][] mau = new float[MAU][], chiri = new float[CHIRI][];
        final Nui miki = new Nui(DAN * 9 + NE * 6 * 5 + EDA * (1 + WAKE) * DAN * 5, 128), hana = new Nui((SOTO + UCHI) * FUSHI * 2 + FUSA * 2, 128), bira = new Nui(MAU + CHIRI, 128);
        final float[] pt = new float[(DAN + 1) * 3], rad = new float[DAN + 1];
        final float katamuki;
        float chiru = CHIRU;

        Ki(Vec3 at, RandomSource r) {
            this.at = at;
            katamuki = r.nextFloat() * 6.28F;
            for (int i = 0; i < eAz.length; i++) {
                int o = i % EDA, w = i / EDA;
                eAz[i] = katamuki + Mth.TWO_PI * o / EDA + (w == 0 ? 0 : w == 1 ? 0.24F : -0.24F) + (r.nextFloat() - 0.5F) * 0.14F;
                eR[i] = 5.5F + 0.8F * r.nextFloat();
                ePeak[i] = 9.4F + 0.9F * r.nextFloat() - 0.5F * w;
                eDown[i] = 7.8F + 0.6F * r.nextFloat();
                eOkure[i] = 1.6F * r.nextFloat();
            }
            for (int i = 0; i < sAz.length; i++) {
                boolean soto = i < SOTO;
                sAz[i] = soto ? katamuki + Mth.TWO_PI * (i + 0.7F * (r.nextFloat() - 0.5F)) / SOTO : r.nextFloat() * 6.28F;
                sR0[i] = soto ? 4.7F + 1.4F * r.nextFloat() : 1.6F + 3.2F * r.nextFloat();
                sR1[i] = soto ? (float) R - 0.2F - 0.9F * r.nextFloat() : sR0[i] + 0.4F + 0.5F * r.nextFloat();
                sY1[i] = soto ? 0.35F + 1.5F * r.nextFloat() * r.nextFloat() + (i % 5 == 0 ? 1.3F : 0) : 4.6F + 1.9F * r.nextFloat();
                sP[i] = r.nextFloat() * 6.28F;
            }
            for (int i = 0; i < FUSA; i++) {
                float a = i * 2.39996F, q = Mth.sqrt((i + 0.5F) / FUSA) * 6.4F;
                fusa[i] = new float[] {a, q, ten(q) + (r.nextFloat() - 0.62F) * 1.0F, 0.72F + 0.42F * r.nextFloat(), r.nextFloat() * 6.28F, (r.nextFloat() - 0.5F) * 1.5F, r.nextFloat()};
            }
            for (int i = 0; i < MAU; i++) mau[i] = new float[] {r.nextFloat() * 6.28F, (float) R * 0.94F * Mth.sqrt(r.nextFloat()), 74 + 50 * r.nextFloat(), r.nextFloat(), r.nextFloat() * 6.28F, 0.10F + 0.05F * r.nextFloat()};
            // 散る花びら: 半分は紋の輪郭へ、残りは花びらの中と芯の筋へ
            for (int i = 0; i < CHIRI; i++) {
                float th = Mth.TWO_PI * (i * 0.61803F % 1), u = i % 9 < 5 ? 1 : i % 9 < 7 ? Mth.sqrt(r.nextFloat()) : 0.12F + 0.5F * r.nextFloat();
                if (i % 9 >= 7) th = Mth.TWO_PI / 5 * r.nextInt(5) + (r.nextFloat() - 0.5F) * 0.16F;
                double sa = r.nextFloat() * 6.28F, sr = 6.6F * Mth.sqrt(r.nextFloat());
                if (i >= KATA) {
                    // 簾だった花びら: その場からほどけて、渦を巻きながら外へ
                    float a = r.nextFloat() * 6.28F, q = 3 + 5 * Mth.sqrt(r.nextFloat());
                    chiri[i] = new float[] {a, q, Mth.lerp(r.nextFloat(), 0.8F, ten(Math.min(q, 6.6F))), 3.5F + 8 * r.nextFloat(), (r.nextFloat() - 0.25F) * 3.2F, r.nextFloat(), r.nextFloat() * 6.28F, 0.12F + 0.10F * r.nextFloat()};
                    continue;
                }
                chiri[i] = new float[] {(float) (Math.cos(sa) * sr), ten((float) sr) - 3.4F * r.nextFloat() * r.nextFloat(), (float) (Math.sin(sa) * sr), katamuki + th, u * mon(th), r.nextFloat(), r.nextFloat() * 6.28F, 0.13F + 0.09F * r.nextFloat()};
            }
        }

        /** 樹冠の天井の高さ */
        private static float ten(float r) {
            return 10.3F - 0.052F * r * r;
        }

        /** 五弁の桜の輪郭（中心からの距離） */
        private static float mon(float th) {
            float k = Mth.frac(th / (Mth.TWO_PI / 5) + 0.5F) - 0.5F, w = Math.abs(k * 2), tip = Math.abs(k) < 0.075F ? 0.86F + 1.9F * Math.abs(k) : 1;
            return ((float) R + 3.4F) * (1 - 0.56F * (float) Math.pow(w, 2.3)) * tip;
        }

        /** 風の強さ。風がやむと 0 */
        private float kaze(float t) {
            return 1 - CoreCurve.smooth(Mth.clamp((t - (chiru - CHIRU + TOMARU)) / 5F, 0, 1));
        }

        /** 散る前に幹へ吸い寄せられる 0..1 */
        private float suu(float t) {
            float q = Mth.clamp((t - (chiru - 7)) / 7F, 0, 1);
            return q * q;
        }

        void miki(float t) {
            miki.begin();
            miki.moto = 64;
            float g = CoreCurve.out(Mth.clamp((t - 1) / 12F, 0, 1)), lx = Mth.cos(katamuki), lz = Mth.sin(katamuki);
            for (int i = 0; i <= DAN; i++) {
                float s = i / (float) DAN, b = 0.05F * Mth.sin(s * 4.2F);
                pt[i * 3] = lx * b;
                pt[i * 3 + 1] = -0.2F + 6.2F * g * s;
                pt[i * 3 + 2] = lz * b;
                rad[i] = (0.86F - 0.04F * s + 0.58F * (float) Math.exp(-s * 10)) * (0.2F + 0.8F * g);
            }
            miki.eda(pt, rad, DAN, 9, 32.4F, 63.6F, 64, 18, 1);
            // 地を掴む根
            for (int k = 0; k < NE; k++) {
                float a = katamuki + 1.047F * k + 0.3F * Mth.sin(k * 5F), len = (2.1F + 0.7F * Mth.sin(k * 3F)) * CoreCurve.out(Mth.clamp((t - 3) / 10F, 0, 1));
                for (int i = 0; i <= 6; i++) {
                    float s = i / 6F, q = 0.35F + len * s, w = a + 0.35F * Mth.sin(s * 3 + k);
                    pt[i * 3] = Mth.cos(w) * q;
                    pt[i * 3 + 1] = 0.55F * (1 - s) * (1 - s) - 0.10F * s;
                    pt[i * 3 + 2] = Mth.sin(w) * q;
                    rad[i] = 0.30F * (1 - s) + 0.03F;
                }
                if (len > 0.1F) miki.eda(pt, rad, 6, 5, 32.4F, 63.6F, 64, 18, 0.9F);
            }
            for (int k = 0; k < eAz.length; k++) {
                float e = CoreCurve.out(Mth.clamp((t - 7 - eOkure[k]) / 11F, 0, 1));
                if (e <= 0.02F) continue;
                boolean waki = k >= EDA;
                float c = Mth.cos(eAz[k]), s0 = Mth.sin(eAz[k]), c1 = Mth.cos(eAz[k % EDA]), s1 = Mth.sin(eAz[k % EDA]);
                for (int i = 0; i <= DAN; i++) {
                    // 噴水のように上がって、外へ落ちる。脇枝は途中までは親と同じ道
                    float s = i / (float) DAN * e, q = eR[k % EDA] * (0.10F * s + 0.90F * s * s), w = waki ? CoreCurve.smooth((s - 0.25F) / 0.6F) : 0, y = 4.9F + (ePeak[k % EDA] - 4.9F) * Mth.sin(Math.min(1, s * 1.35F) * 1.5708F) - (ePeak[k % EDA] - eDown[k % EDA]) * Mth.square(Math.max(0, s - 0.6F) / 0.4F);
                    float tw = 0.18F * Mth.sin(s * 7 + k);
                    pt[i * 3] = q * Mth.lerp(w, c1, c) - s1 * tw;
                    pt[i * 3 + 1] = y - 0.35F * w;
                    pt[i * 3 + 2] = q * Mth.lerp(w, s1, s0) + c1 * tw;
                    rad[i] = (waki ? 0.17F : 0.27F) * (1 - 0.82F * i / DAN) * (0.4F + 0.6F * e);
                }
                miki.eda(pt, rad, DAN, waki ? 4 : 5, 32.4F, 63.6F, 64, 18, 0.9F);
            }
            miki.end();
        }

        void hana(float t) {
            hana.begin();
            float wind = kaze(t), pull = suu(t), nashi = Mth.clamp((t - chiru) / 1.5F, 0, 1);
            if (nashi >= 1) {
                hana.end();
                return;
            }
            float kan = CoreCurve.back(Mth.clamp((t - 9) / 11F, 0, 1));
            for (int i = 0; i < sAz.length; i++) {
                float ext = CoreCurve.smooth(Mth.clamp((t - 13 - 0.6F * (sP[i] % 3)) / 10F, 0, 1));
                if (ext <= 0.02F) continue;
                boolean soto = i < SOTO;
                float ca = Mth.cos(sAz[i]), sa = Mth.sin(sAz[i]), r0 = sR0[i] * kan, y0 = Mth.lerp(kan, 6.2F, ten(sR0[i]) - 0.35F), px = 0, py = 0, pz = 0;
                int v = i * 3 & 3;
                for (int k = 0; k <= FUSHI; k++) {
                    float u = k / (float) FUSHI * ext, out = Mth.sin(Math.min(1, u * 1.3F) * 1.5708F), r = Mth.lerp(out, r0, sR1[i] * (0.6F + 0.4F * kan)), y = y0 - (y0 - sY1[i]) * (0.35F * u + 0.65F * u * u);
                    // 簾のゆれ: 円のまわりを渡る波
                    float sw = wind * u * u, yt = sw * 0.42F * Mth.sin(t * 0.062F + sAz[i] * 3), yr = sw * 0.26F * Mth.sin(t * 0.049F + sP[i]);
                    r = (r + yr) * (1 - 0.62F * pull * (0.35F + 0.65F * u));
                    y += pull * u * 1.6F;
                    float x = ca * r - sa * yt, z = sa * r + ca * yt;
                    if (k > 0 && !hana.full()) {
                        float bloom = CoreCurve.back(Mth.clamp((t - SAKU + 5 - 7 * u) / 5F, 0, 1)), hw = (0.10F + 0.30F * bloom) * (soto ? 1 : 0.9F) * (1 - nashi) * (k == FUSHI ? 0.8F : 1), lum = (0.80F + 0.20F * Mth.sin(sP[i] * 2 + 1)) * (soto ? 1 : 0.92F);
                        int q = (v + k & 3) * 32;
                        // 円に沿う面と、それに直角な面
                        hana.p(px - sa * -hw, py, pz + ca * -hw, 0.2F, q + 0.1F, lum);
                        hana.p(px - sa * hw, py, pz + ca * hw, 31.8F, q + 0.1F, lum);
                        hana.p(x - sa * hw, y, z + ca * hw, 31.8F, q + 31.9F, lum);
                        hana.p(x - sa * -hw, y, z + ca * -hw, 0.2F, q + 31.9F, lum);
                        hana.p(px - ca * hw, py, pz - sa * hw, 0.2F, q + 0.1F, lum * 0.9F);
                        hana.p(px + ca * hw, py, pz + sa * hw, 31.8F, q + 0.1F, lum * 0.9F);
                        hana.p(x + ca * hw, y, z + sa * hw, 31.8F, q + 31.9F, lum * 0.9F);
                        hana.p(x - ca * hw, y, z - sa * hw, 0.2F, q + 31.9F, lum * 0.9F);
                    }
                    px = x;
                    py = y;
                    pz = z;
                }
            }
            for (float[] f : fusa) {
                float k = (0.22F * Mth.clamp((t - 16) / 5F, 0, 1) + 0.78F * CoreCurve.back(Mth.clamp((t - SAKU + 6 - f[1] * 0.7F) / 5F, 0, 1))) * (1 - nashi);
                if (k <= 0.02F) continue;
                float a = f[0], q = f[1] * kan * (1 - 0.45F * pull), y = Mth.lerp(kan, 6, f[2]) + wind * 0.05F * Mth.sin(t * 0.05F + f[4]), s = f[3] * k, X = Mth.cos(a) * q, Z = Mth.sin(a) * q;
                float el = 0.55F + 0.35F * Mth.sin(f[4]), rx = Mth.cos(a + f[5]), rz = Mth.sin(a + f[5]);
                // 外を向いて斜めに寝た面と、立った面
                hana.tate(X + rx * s * Mth.sin(el) * 0.9F, y - s * Mth.cos(el) * 0.9F, Z + rz * s * Mth.sin(el) * 0.9F, -rx * s * 2 * Mth.sin(el), s * 2 * Mth.cos(el), -rz * s * 2 * Mth.sin(el), -rz * s, 0, rx * s, 32.2F, 0.2F, 95.8F, 63.8F, 0.80F + 0.10F * f[6], 0.92F + 0.08F * f[6]);
                hana.tate(X, y - s * 0.85F, Z, 0, s * 1.8F, 0, rx * s * 0.9F, 0, rz * s * 0.9F, 95.8F, 0.2F, 32.2F, 63.8F, 0.74F + 0.10F * f[6], 0.90F);
            }
            hana.end();
        }

        /** 花びら一枚。向きは二つの角で */
        private void hitohira(float x, float y, float z, float a, float b, float s, float shade) {
            float ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b);
            bira.tate(x - ca * cb * s, y - sb * s, z - sa * cb * s, ca * cb * 2 * s, sb * 2 * s, sa * cb * 2 * s, -sa * s, 0, ca * s, 96.2F, 0.2F, 111.8F, 15.8F, shade, shade);
        }

        void bira(float t) {
            bira.begin();
            float wind = kaze(t), pull = suu(t);
            if (t > SAKU && t < chiru) for (float[] m : mau) {
                float q = Mth.frac(t / m[2] + m[3]), first = t - SAKU - q * m[2];
                if (first < -2) continue;
                float y = Mth.lerp(q, ten(m[1]) - 0.6F, 0.05F), a = m[0] + 0.9F * q + 0.1F * Mth.sin(t * 0.07F + m[4]), r = (m[1] + 0.5F * Mth.sin(t * 0.05F + m[4] * 2)) * (1 - 0.8F * pull), s = m[5] * Math.min(1, q * 12) * Math.min(1, (1 - q) * 14);
                hitohira(Mth.cos(a) * r, y + pull * 3, Mth.sin(a) * r, t * 0.09F * (0.4F + wind) + m[4], t * 0.13F + m[4] * 3, s, 1);
            }
            float c = t - chiru;
            if (c >= 0) for (int i = KATA; i < CHIRI; i++) {
                float[] p = chiri[i];
                float o = 1 - (float) Math.exp(-c / (7 + 5 * p[5])), h = Mth.clamp((c - 8 - 8 * p[5]) / (40 + 24 * p[5]), 0, 1), end = 0.05F + 0.04F * p[5];
                float a = p[0] + 1.15F * o + 0.004F * c, q = (p[1] * (1 - 0.62F * (1 - Mth.clamp(c / 2.5F, 0, 1)))) + p[3] * o + 0.5F * Mth.sin(c * 0.09F + p[6]) * h, y = Mth.lerp(h * h * (3 - 2 * h), p[2] + p[4] * o, end);
                float s = p[7] * Mth.clamp(0.4F + c * 0.4F, 0, 1) * (1 - Mth.clamp((c - 74 - 22 * p[5]) / 13F, 0, 1));
                if (s > 0.01F) hitohira(Mth.cos(a) * q, y, Mth.sin(a) * q, a + 1.6F + 0.10F * c * (h < 1 ? 1 : 0) + p[6], h < 1 ? 1.2F * Mth.sin(c * 0.24F + p[6]) : 0, s, 0.94F + 0.06F * p[5]);
            }
            if (c >= 0) for (int i = 0; i < KATA; i++) {
                float[] p = chiri[i];
                // 紋へ: 一息に開き、空に止まり、ほどけて降る
                float o = 1 - (float) Math.pow(1 - Mth.clamp(c / 9F, 0, 1), 3), h = Mth.clamp((c - 15 - 6 * p[5]) / 55F, 0, 1), fall = h * h * (3 - 2 * h);
                float mx = Mth.cos(p[3]) * p[4], mz = Mth.sin(p[3]) * p[4], my = 7.2F + 0.5F * Mth.sin(p[6]) - 0.10F * c;
                float x = Mth.lerp(o, p[0] * 0.3F, mx), y = Mth.lerp(o, p[1] * 0.6F + 2.4F, my), z = Mth.lerp(o, p[2] * 0.3F, mz);
                float turn = 0.9F * h, cx = Mth.cos(turn), sx = Mth.sin(turn), X = x * cx - z * sx + fall * 1.4F * Mth.sin(c * 0.10F + p[6]), Z = x * sx + z * cx + fall * 1.4F * Mth.cos(c * 0.08F + p[6] * 2);
                float s = p[7] * Mth.clamp(c * 0.7F, 0.3F, 1) * (1 - Mth.clamp((c - 78 - 16 * p[5]) / 14F, 0, 1)) * (1.25F - 0.25F * Mth.clamp((c - 14) / 10F, 0, 1));
                if (s <= 0.01F) continue;
                float free = Mth.clamp((c - 12) / 8F, 0, 1);
                hitohira(X, Mth.lerp(fall, y, 0.06F + 0.05F * p[5]), Z, p[3] + turn + free * (1 - Mth.clamp((h - 0.9F) * 10, 0, 1) * 0.5F) * (0.12F * c + p[6]), 0.16F * Mth.sin(p[6]) + free * (h > 0.97F ? 0 : 1.3F * Mth.sin(c * 0.21F + p[6])), s, 1);
            }
            bira.end();
        }
    }

    private static void sakura(FxContext c) {
        Ki k = new Ki(c.pos, c.random);
        Entity who = c.entity();
        FxStyle kawa = iro(), hana = iro();
        boolean[] owari = {false};
        int life = CHIRU + 112;
        c.draw(life, (d, u, age) -> {
            float kare = Mth.clamp((age - k.chiru - 14) / 13F, 0, 1), t = age - k.chiru;
            if (t > 110) return;
            if (kare < 1) k.miki(age);
            k.hana(age);
            k.bira(age);
            float yure = age > 12 && age < 60 ? 0.7F * (float) Math.exp(-(age - 12) / 10F) * Mth.sin((age - 12) * 0.7F) : 0;
            d.push().at(k.at.add(0, -1.4 * kare * kare, 0)).litFrom(k.at.add(0, 11, 0)).rotZ(yure);
            if (kare < 1) d.mesh(kawa.erode(kare), k.miki.v);
            if (t < 2) d.mesh(hana, k.hana.v);
            d.pop();
            d.push().at(k.at).litFrom(k.at.add(0, 11, 0)).mesh(hana, k.bira.v).pop();
            float akari = Mth.clamp((age - SAKU) / 10F, 0, 1) * (1 - Mth.clamp((t - 10) / 20F, 0, 1));
            if (akari > 0) d.light(k.at.add(0, 5, 0), 12, 0xFFB4C8, akari * (0.60F + (t > 0 ? 0.5F * (float) Math.exp(-t / 6F) : 0)));
        });
        Te.burst(c, k.at, 1.9F, 14);
        c.after(SAKU - 2, () -> Te.leaves(c, "petal_1", HANA).at(k.at.add(0, 8.6, 0)).ring(4.5F, 0.8F).outward().speed(0.05F, 0.20F).life(40, 80).size(0.07F, 0.12F).burst(46));
        c.every(life, t -> {
            if (!owari[0] && t < CHIRU - 8 && (who instanceof LivingEntity l && !l.isAlive() || who != null && who.isRemoved())) {
                owari[0] = true;
                k.chiru = t + 7;
            }
            if (t > SAKU && t < k.chiru - 14 && t % 64 == 40) NkSounds.play(c.level, k.at.add(0, 6, 0), "mokuton.ouka_kekkai.mau", 0.7F, c.rand(0.94F, 1.05F));
            if (t == (int) k.chiru) {
                Te.leaves(c, "petal_2", HANA).at(k.at.add(0, 5, 0)).sphere(1.6F).outward().speed(0.35F, 0.95F).drag(0.90F).life(30, 70).size(0.08F, 0.15F).burst(70);
                FxStyle wa = FxStyle.brushRing(0.86F, 0.10F).ramp(HANA).glow(0.3F).bloom(0.25F).soft(0.2F);
                c.draw(12, (d, q, age) -> d.push().at(k.at.add(0, 6.4, 0)).rotX(-90).quad(wa.alpha(0.6F * (1 - q)).erode(0.2F + 0.8F * q), 2 + 11 * CoreCurve.out(q), 2 + 11 * CoreCurve.out(q)).pop());
            }
        });
    }

    // ------------------------------------------------------------ 守りと刃

    /** 守られている者のまわりを、五枚の花びらが巡る */
    private static void mamoru(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Nui m = new Nui(5, 128);
        FxStyle iro = iro();
        float from = c.rand(0, 6.28F), r = 0.55F + e.getBbWidth() * 0.6F;
        c.draw(42, (d, t, age) -> {
            if (!e.isAlive()) return;
            float s = 0.13F * CoreCurve.back(Math.min(1, age / 6F)) * (1 - CoreCurve.smooth((age - 33) / 9F));
            if (s <= 0.01F) return;
            m.begin();
            for (int i = 0; i < 5; i++) {
                float a = from + i * 1.2566F + age * 0.085F, x = Mth.cos(a) * r, z = Mth.sin(a) * r, y = 0.62F + 0.13F * Mth.sin(age * 0.15F + i * 2.5F);
                m.tate(x + Mth.sin(a) * s, y - 0.3F * s, z - Mth.cos(a) * s, -Mth.sin(a) * 2 * s, 0.6F * s, Mth.cos(a) * 2 * s, Mth.cos(a) * s * 0.7F, s * 0.7F, Mth.sin(a) * s * 0.7F, 96.2F, 0.2F, 111.8F, 15.8F, 1, 1);
            }
            m.end();
            d.push().at(e.getPosition(d.partial())).litFrom(e.position().add(0, 1.2, 0)).mesh(iro, m.v).pop();
        });
    }

    /** 花びらの刃: 簾から走ってきた花びらの列が、二筋の弧で斬り抜ける */
    private static void yaiba(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        Vec3 p = e.position().add(0, e.getBbHeight() * 0.55, 0), f = c.dir.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : c.dir.multiply(1, 0, 1).normalize();
        float w = e.getBbWidth() * 0.6F + 0.65F, roll = c.rand(18, 42);
        for (int i = 0; i < 2; i++) {
            float z = i == 0 ? roll : -roll - 12;
            FxStyle ha = FxStyle.tile("flow", "noise").uvA(3, 1).uvB(4, 1).calm(0.5F).ramp(HANA).glow(0.35F).bloom(0.25F).soft(0).edge(0.12F, 0.35F).edgeSoft(0.35F);
            c.draw(i * 2, 8, (d, t, age) -> {
                float head = -120 + 240 * CoreCurve.out(Math.min(1, age / 4F)), tail = -120 + 240 * CoreCurve.in(Math.min(1, age / 8F));
                if (head - tail > 3) d.push().at(p).face(f).rotZ(z).slash(ha.alpha(0.95F).erode(0.7F * t * t), w * 0.80F, w * 1.12F, tail, head).pop();
            });
        }
        Te.leaves(c, "petal_1", HANA).at(p).sphere(0.4F).dir(f, 50).speed(0.10F, 0.30F).life(18, 40).size(0.06F, 0.11F).burst(12);
        NkSounds.play(c.level, p, "mokuton.ouka_kekkai.yaiba", 1F, c.rand(0.94F, 1.08F));
    }
}
