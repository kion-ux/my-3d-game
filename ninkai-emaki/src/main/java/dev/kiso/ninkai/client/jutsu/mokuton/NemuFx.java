package dev.kiso.ninkai.client.jutsu.mokuton;

import static dev.kiso.ninkai.jutsu.pack.mokuton.NemuTobari.*;

import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxGround;
import dev.kiso.ninkai.client.fx.FxRamp;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 木遁・合歓の帳の見た目: 扇のようにひらく合歓の木、対の羽の葉、薄紅の刷毛の花、漂う花の糸、まぶたを閉じる二枚の葉 */
final class NemuFx {
    private static final int OOEDA = 6, KOEDA = 3, KUKI = 1 + OOEDA + OOEDA * KOEDA, DAN = 8, TSUI = 4;
    /** 夕映え: 紫がかった影から、花の紅、入り日の金へ */
    private static final FxRamp YUU = FxRamp.stops(0F, 0x5A2E5E, 0.32F, 0xC45A84, 0.6F, 0xF7A08C, 0.85F, 0xFFDCA0, 1F, 0xFFF8E4);
    private static final List<Ki> LIVE = new ArrayList<>();

    private NemuFx() {}

    static void register() {
        FxRegistry.register("mokuton/nemu_tobari/ki", NemuFx::ki);
        FxRegistry.register("mokuton/nemu_tobari/moeru", NemuFx::moeru);
        FxRegistry.register("mokuton/nemu_tobari/mabuta", NemuFx::mabuta);
    }

    private static FxStyle iro() {
        return FxStyle.texture(NkId.of("textures/fx_mesh/mokuton/nemu.png")).lit(1).soft(0).solid(true);
    }

    /** 葉のついた小枝: どの枝の、どこに、どちらへ */
    private static final class Ha {
        int eda;
        float s, yaw, up, len, okure, seed;
    }

    private static final class Hana {
        int eda;
        float s, dx, dz, up, size, okure, yaw;
        final Vec3[] now = {Vec3.ZERO};
    }

    private static final class Ito {
        int hana;
        float a, r, y, sp, size, seed, okure;
    }

    /** 合歓の木。根元を原点にした座標で組む */
    private static final class Ki {
        final Vec3 at;
        final float[][] pt = new float[KUKI][(DAN + 1) * 3], rad = new float[KUKI][DAN + 1];
        final int[] oya = new int[KUKI];
        final float[] kara = new float[KUKI], yaw = new float[KUKI], nagasa = new float[KUKI], kage = new float[KUKI], el0 = new float[KUKI], el1 = new float[KUKI], futo = new float[KUKI];
        final List<Ha> ha = new ArrayList<>();
        final List<Hana> hana = new ArrayList<>();
        final List<Ito> ito = new ArrayList<>();
        final Nui miki, happa, hanabi;
        /** 枯れ始める時 / 火の着いた時と所（根元からの差） */
        float kareru = OWARI, hi = Float.MAX_VALUE;
        Vec3 hiAt = Vec3.ZERO;
        float age;

        Ki(Vec3 at, RandomSource r) {
            this.at = at;
            float base = r.nextFloat() * 6.28F;
            nagasa[0] = 3.3F;
            futo[0] = 0.36F;
            for (int i = 0; i < OOEDA; i++) {
                int k = 1 + i;
                oya[k] = 0;
                kara[k] = 0.80F + 0.20F * i / (OOEDA - 1F);
                yaw[k] = base + i * 2 * Mth.TWO_PI / OOEDA + (i >= OOEDA / 2 ? Mth.TWO_PI / OOEDA : 0) + (r.nextFloat() - 0.5F) * 0.4F;
                nagasa[k] = 5.3F + 1.0F * r.nextFloat();
                el0[k] = 1.02F + 0.15F * r.nextFloat();
                el1[k] = 0.10F + 0.14F * r.nextFloat();
                futo[k] = 0.17F;
                for (int j = 0; j < KOEDA; j++) {
                    int q = 1 + OOEDA + i * KOEDA + j;
                    oya[q] = k;
                    kara[q] = 0.38F + 0.22F * j;
                    yaw[q] = yaw[k] + ((j & 1) == 0 ? 0.85F : -0.85F) * (1 + 0.25F * (r.nextFloat() - 0.5F));
                    nagasa[q] = 3.2F - 0.4F * j + 0.5F * r.nextFloat();
                    el0[q] = 0.75F;
                    el1[q] = 0.02F + 0.16F * r.nextFloat();
                    futo[q] = 0.085F;
                }
            }
            for (int k = 1; k < KUKI; k++) {
                boolean ko = k > OOEDA;
                float[] s = ko ? new float[] {0.36F, 0.58F, 0.80F, 1} : new float[] {0.52F, 0.70F, 0.87F, 1};
                for (int i = 0; i < s.length; i++) {
                    Ha h = new Ha();
                    h.eda = k;
                    h.s = s[i];
                    h.yaw = i == 3 ? (r.nextFloat() - 0.5F) * 0.5F : ((i + k & 1) == 0 ? 1 : -1) * (0.8F + 0.4F * r.nextFloat());
                    h.up = 0.22F + 0.25F * r.nextFloat();
                    h.len = 1.65F + 0.45F * r.nextFloat();
                    h.okure = r.nextFloat() * 5;
                    h.seed = r.nextFloat() * 6.28F;
                    ha.add(h);
                }
                for (int i = 0; i < (ko ? 1 + (k & 1) : 1); i++) {
                    Hana h = new Hana();
                    h.eda = k;
                    h.s = ko ? 0.98F - 0.42F * i : 0.62F;
                    float a = r.nextFloat() * 6.28F, d = 0.15F + 0.25F * r.nextFloat();
                    h.dx = Mth.cos(a) * d;
                    h.dz = Mth.sin(a) * d;
                    h.up = 0.30F + 0.28F * r.nextFloat();
                    h.size = 0.60F + 0.22F * r.nextFloat();
                    h.okure = r.nextFloat() * 2.2F;
                    h.yaw = r.nextFloat() * 3.14F;
                    hana.add(h);
                }
            }
            for (int i = 0; i < 150; i++) {
                Ito t = new Ito();
                t.hana = r.nextInt(hana.size());
                t.a = r.nextFloat() * 6.28F;
                t.r = (float) R * Mth.sqrt(0.06F + 0.94F * r.nextFloat());
                t.y = 0.3F + 4.6F * r.nextFloat() * (1.15F - t.r / (float) R * 0.55F);
                t.sp = (0.004F + 0.008F * r.nextFloat());
                t.size = 0.17F + 0.10F * r.nextFloat();
                t.seed = r.nextFloat() * 6.28F;
                t.okure = r.nextFloat() * 6;
                ito.add(t);
            }
            miki = new Nui(DAN * 8 + OOEDA * DAN * 6 + OOEDA * KOEDA * DAN * 4 + 8, 128);
            happa = new Nui(ha.size() * (TSUI * 2 + 2), 128);
            hanabi = new Nui(hana.size() * 4 + ito.size(), 128);
        }

        /** 枝の骨組み。のびて(g)、扇のようにひらく(o) */
        void hone(float t) {
            for (int k = 0; k < KUKI; k++) {
                float g, o;
                if (k == 0) {
                    g = CoreCurve.out(Mth.clamp((t - 1) / 11F, 0, 1));
                    o = 1;
                } else {
                    boolean ko = k > OOEDA;
                    g = CoreCurve.smooth(Mth.clamp((t - (ko ? 10 : 5)) / 10F, 0, 1));
                    // 束ねた扇を、端の骨から順にひらく
                    int i = (ko ? oya[k] : k) - 1;
                    o = CoreCurve.back(Mth.clamp((t - 11.5F - 0.7F * i - (ko ? 2.5F : 0)) / 8F, 0, 1));
                }
                float[] p = pt[k];
                float x = 0, y = 0, z = 0;
                if (k > 0) {
                    float q = kara[k] * DAN;
                    int i = Math.min(DAN - 1, (int) q);
                    float[] w = pt[oya[k]];
                    x = Mth.lerp(q - i, w[i * 3], w[i * 3 + 3]);
                    y = Mth.lerp(q - i, w[i * 3 + 1], w[i * 3 + 4]);
                    z = Mth.lerp(q - i, w[i * 3 + 2], w[i * 3 + 5]);
                }
                float ya = k > OOEDA ? Mth.lerp(o, yaw[oya[k]], yaw[k]) : yaw[k], step = nagasa[k] * g / DAN;
                for (int i = 0; i <= DAN; i++) {
                    float s = i / (float) DAN;
                    p[i * 3] = x;
                    p[i * 3 + 1] = y;
                    p[i * 3 + 2] = z;
                    if (k == 0) {
                        rad[0][i] = futo[0] * (1 - 0.42F * s + 0.85F * (float) Math.exp(-s * 9)) * (0.25F + 0.75F * g);
                        // 斜めに立って、起き直る
                        x += Mth.cos(yaw[1]) * step * 0.34F * Mth.sin(s * 5.2F + 0.4F);
                        z += Mth.sin(yaw[1]) * step * 0.34F * Mth.sin(s * 5.2F + 0.4F);
                        y += step * 0.96F;
                    } else {
                        rad[k][i] = futo[k] * (1 - 0.80F * s) * (0.35F + 0.65F * g);
                        float el = Mth.lerp(o, 1.42F, Mth.lerp(s * s * 0.4F + s * 0.6F, el0[k], el1[k])), c = Mth.cos(el), yy = ya + 0.16F * Mth.sin(s * 6 + k);
                        x += Mth.cos(yy) * c * step;
                        z += Mth.sin(yy) * c * step;
                        y += Mth.sin(el) * step;
                    }
                }
            }
            miki.begin();
            for (int k = 0; k < KUKI; k++) if (pt[k][DAN * 3 + 1] - pt[k][1] > 0.01F || k > 0 && t > 6) miki.eda(pt[k], rad[k], DAN, k == 0 ? 8 : k > OOEDA ? 4 : 6, 0.4F, 31.6F, 64, 22, k == 0 ? 1 : 0.92F);
            miki.end();
        }

        private float x, y, z, dx, dz;

        private void point(int k, float s) {
            float q = s * DAN;
            int i = Math.min(DAN - 1, (int) q);
            float[] p = pt[k];
            x = Mth.lerp(q - i, p[i * 3], p[i * 3 + 3]);
            y = Mth.lerp(q - i, p[i * 3 + 1], p[i * 3 + 4]);
            z = Mth.lerp(q - i, p[i * 3 + 2], p[i * 3 + 5]);
            dx = p[i * 3 + 3] - p[i * 3];
            dz = p[i * 3 + 5] - p[i * 3 + 2];
            float l = Mth.invSqrt(dx * dx + dz * dz + 1e-8F);
            dx *= l;
            dz *= l;
        }

        /** 火がその場所へ届いてからの tick */
        float yake(float px, float py, float pz) {
            if (hi == Float.MAX_VALUE) return -1;
            double a = px - hiAt.x, b = (py - hiAt.y) * 0.6, c = pz - hiAt.z;
            return age - hi - (float) Math.sqrt(a * a + b * b + c * c) / HASHIRU;
        }

        void happa(float t) {
            happa.begin();
            float kare = Mth.clamp((t - kareru) / 14F, 0, 1);
            for (Ha h : ha) {
                float k = CoreCurve.back(Mth.clamp((t - 15 - h.okure) / 7F, 0, 1)) * (1 - kare * kare);
                point(h.eda, h.s);
                float yk = yake(x, y, z);
                if (yk > 0) k *= 1 - Math.min(1, yk / 6F);
                if (k <= 0.01F) continue;
                float toji = toji(Math.sqrt(x * x + z * z)), c0 = Mth.cos(h.yaw), s0 = Mth.sin(h.yaw), hx = dx * c0 - dz * s0, hz = dx * s0 + dz * c0;
                float all = CoreCurve.smooth(Mth.clamp((t - toji) / 22F, 0, 1)), yure = 0.05F * Mth.sin(t * 0.11F + h.seed), el = h.up + yure - 0.75F * all, L = h.len * k;
                float px = x, py = y, pz = z, seg = L / (TSUI + 0.6F);
                for (int j = 0; j <= TSUI; j++) {
                    float e = el - 0.13F * j, ce = Mth.cos(e), se = Mth.sin(e);
                    // 先の対から順に、両の葉が起き上がって合わさる
                    float f = Mth.clamp((t - toji - 2.6F * (TSUI - j)) / 7F, 0, 1), up = CoreCurve.smooth(f), hiraku = Mth.clamp((t - 16 - h.okure - 1.1F * j) / 6F, 0, 1);
                    float fold = Math.max(up, 1 - CoreCurve.smooth(hiraku)) * 1.42F - 0.10F + 0.04F * Mth.sin(t * 0.17F + h.seed + j);
                    float len = (j == TSUI ? 0.80F : 0.62F + 0.13F * Mth.sin(j * 0.9F + 0.5F)) * (h.len / 1.5F) * k, w = len * 0.17F * (1 - 0.45F * up), sweep = 0.42F + 0.5F * up;
                    // 軸
                    happa.ita(px, py, pz, hx * ce * seg, se * seg, hz * ce * seg, -hz * 0.022F, 0, hx * 0.022F, 34, 11, 60, 13, 0.8F, 0.8F);
                    float shade = (0.92F + 0.18F * Mth.sin(h.seed * 3 + j)) * (1 - 0.22F * up);
                    if (j == TSUI) {
                        happa.ita(px, py, pz, hx * ce * len, se * len, hz * ce * len, -hz * w, 0, hx * w, 32, 0.2F, 127.6F, 23.8F, shade * 0.85F, shade);
                        break;
                    }
                    px += hx * ce * seg;
                    py += se * seg;
                    pz += hz * ce * seg;
                    float nx = -hx * se, nz = -hz * se, cf = Mth.cos(fold), sf = Mth.sin(fold), cw = Mth.cos(sweep), sw = Mth.sin(sweep);
                    for (int s = -1; s <= 1; s += 2) {
                        // 横(軸の右左)から上へ起こす
                        float lx = -hz * s * cf + nx * sf, ly = ce * sf, lz = hx * s * cf + nz * sf;
                        float ax = lx * cw + hx * ce * sw, ay = ly * cw + se * sw, az = lz * cw + hz * ce * sw;
                        float bx = -lx * sw + hx * ce * cw, by = -ly * sw + se * cw, bz = -lz * sw + hz * ce * cw;
                        happa.ita(px, py, pz, ax * len, ay * len, az * len, bx * w * s, by * w * s, bz * w * s, 32, 0.2F, 127.6F, 23.8F, shade * 0.85F, shade);
                    }
                }
            }
            happa.end();
        }

        void hanabi(float t) {
            hanabi.begin();
            float kare = Mth.clamp((t - kareru) / 10F, 0, 1);
            for (Hana h : hana) {
                point(h.eda, h.s);
                float X = x + h.dx, Y = y + h.up, Z = z + h.dz, k = CoreCurve.back(Mth.clamp((t - SAKU - h.okure) / 5F, 0, 1)) * (1 - kare);
                h.now[0] = new Vec3(X, Y, Z);
                float yk = yake(X, Y, Z);
                if (yk > 0) k *= 1 - Math.min(1, yk / 4F);
                if (k <= 0.01F) continue;
                float s = h.size * k * (1 + 0.03F * Mth.sin(t * 0.13F + h.yaw * 5)), hiraku = 0.55F + 0.45F * k;
                for (int i = 0; i < 3; i++) {
                    float a = h.yaw + i * 1.0472F;
                    hanabi.tate(X, Y - 0.04F, Z, 0, s, 0, Mth.cos(a) * s * hiraku, 0, Mth.sin(a) * s * hiraku, 64.2F, 64.2F, 127.8F, 127.8F, 0.92F, 1);
                }
                float q = s * 0.92F * hiraku, c = Mth.cos(h.yaw) * q, e = Mth.sin(h.yaw) * q;
                hanabi.ita(X - c, Y + s * 0.34F, Z - e, c * 2, 0, e * 2, -e, 0, c, 0.2F, 64.2F, 63.8F, 127.8F, 1, 1);
            }
            for (Ito i : ito) {
                float a0 = t - SAKU - 1 - i.okure;
                if (a0 <= 0) continue;
                Vec3 h = hana.get(i.hana).now[0];
                // 花からはじけ、ゆっくり漂う。葉が閉じた後は沈んでゆく
                float f = CoreCurve.out(Mth.clamp(a0 / 26F, 0, 1)), an = i.a + a0 * i.sp, sink = Mth.clamp((t - TOJI - MATSU * 0.4F) / 110F, 0, 1), yy = Mth.lerp(sink, i.y, 0.12F + 0.25F * i.y / 5) + 0.22F * Mth.sin(t * 0.045F + i.seed);
                float X = Mth.lerp(f, (float) h.x, Mth.cos(an) * i.r), Y = Mth.lerp(f, (float) h.y, yy), Z = Mth.lerp(f, (float) h.z, Mth.sin(an) * i.r), k = Mth.clamp(a0 / 3F, 0, 1) * (1 - kare), yk = yake(X, Y, Z);
                if (yk > 0) k *= 1 - Math.min(1, yk / 3F);
                if (k <= 0.01F) continue;
                float w = t * 0.05F + i.seed, el = 0.7F * Mth.sin(t * 0.037F + i.seed * 2), c = Mth.cos(el) * i.size * 2 * k, sx = Mth.cos(w), sz = Mth.sin(w), hw = i.size * 0.25F * k;
                hanabi.ita(X, Y, Z, sx * c, Mth.sin(el) * i.size * 2 * k, sz * c, -Mth.sin(el) * sx * hw, Mth.cos(el) * hw, -Mth.sin(el) * sz * hw, 32.2F, 32.2F, 63.8F, 39.8F, 1, 1);
            }
            hanabi.end();
        }
    }

    private static void ki(FxContext c) {
        Ki k = new Ki(c.pos, c.random);
        LIVE.removeIf(o -> o.at.distanceToSqr(k.at) < 1);
        LIVE.add(k);
        Entity who = c.entity();
        FxStyle iro = iro(), ko = iro();
        FxGround g = c.ground((float) R + 1);
        int owari = OWARI + 30;
        c.draw(owari, (d, u, age) -> {
            k.age = age;
            if (age < 34) k.hone(age);
            float kare = Mth.clamp((age - Math.min(k.kareru, k.hi == Float.MAX_VALUE ? 1.0E9F : k.hi + 24) - 8) / 18F, 0, 1);
            if (kare >= 1) return;
            k.happa(age);
            k.hanabi(age);
            float yure = 1.4F * (float) Math.exp(-Math.max(0, age - 20) / 9F) * Mth.sin((age - 20) * 0.8F) * (age > 20 ? 1 : 0);
            d.push().at(k.at.add(0, -0.05 - 0.9 * kare * kare, 0)).litFrom(k.at.add(0, 5.5, 0)).rotZ(yure).mesh(iro.erode(kare), k.miki.v).mesh(ko.erode(0), k.happa.v).mesh(ko, k.hanabi.v).pop();
        });
        Te.burst(c, k.at, 1.1F, 8);
        c.after(12, () -> Te.leaves(c, "leaf_1", Te.AO).at(k.at.add(0, 5, 0)).ring(2.5F, 0.6F).outward().speed(0.04F, 0.12F).life(26, 50).size(0.05F, 0.09F).burst(14));
        c.after(KANE, () -> {
            if (k.hi == Float.MAX_VALUE && k.kareru >= OWARI) kane(c, k, g);
        });
        c.every(owari, t -> {
            if (t < OWARI && k.kareru >= OWARI && k.hi == Float.MAX_VALUE && (who instanceof LivingEntity l && !l.isAlive() || who != null && who.isRemoved())) k.kareru = t;
            if (k.hi != Float.MAX_VALUE) hinoko(c, k, t);
            else if (t >= TOJI && t < TOJI + MATSU && t % 4 == 0 && k.kareru >= OWARI) {
                float r = (float) R * (1 - (t - TOJI) / (float) MATSU), a = c.rand(0, 6.28F);
                NkSounds.play(c.level, k.at.add(Mth.cos(a) * r * 0.7F, 4.6, Mth.sin(a) * r * 0.7F), "mokuton.nemu_tobari.tojiru", 0.7F, 1.12F - 0.3F * (t - TOJI) / MATSU);
            }
            if (t == (int) k.kareru) Te.leaves(c, "leaf_3", Te.KARE).at(k.at.add(0, 5.2, 0)).sphere(3.6F).speed(0.02F, 0.06F).life(30, 60).size(0.05F, 0.10F).burst(26);
            if (t == owari - 1) LIVE.remove(k);
        });
    }

    /** 鐘が一つ。夕映えの輪が、二重に地を渡る */
    private static void kane(FxContext c, Ki k, FxGround g) {
        FxStyle line = FxStyle.tile("flow", "noise").uvA(18, 1).uvB(9, 1).calm(0.6F).ramp(YUU).glow(0.35F).bloom(0.2F).soft(0.2F).edge(0.3F, 0.4F).edgeSoft(0.7F);
        for (int i = 0; i < 2; i++) {
            float a = 0.85F - 0.4F * i;
            c.draw(7 * i, 30, (d, t, age) -> {
                float q = 0.4F + ((float) R - 0.4F) * CoreCurve.out(t);
                d.groundRing(line.alpha(a * (1 - t * t)).erode(0.12F + 0.8F * t * t), k.at, Math.max(0.05F, q - 0.34F), q, 0.04F, g);
            });
        }
        c.light(FxAnchor.at(k.at.add(0, 3.6, 0)), 11, 0xFFA088, 0.9F, 46);
    }

    /** 燃え走る糸と花 */
    private static void hinoko(FxContext c, Ki k, int t) {
        float r0 = (t - 1 - k.hi) * HASHIRU, r1 = r0 + HASHIRU;
        if (r0 > R * 2 + 2) return;
        FxRamp en = FxRamp.FIRE;
        int n = 0;
        for (Hana h : k.hana) {
            double q = h.now[0].subtract(k.hiAt).multiply(1, 0.6, 1).length();
            if (q < r0 || q >= r1) continue;
            Vec3 p = k.at.add(h.now[0]);
            c.emit("fire_wisp").ramp(en).at(p).sphere(0.25F).lift(0.03F).speed(0.02F, 0.06F).life(9, 16).size(0.22F, 0.42F).burst(2);
            if (n++ < 3) c.emit(FxStyle.spark()).ramp(en).at(p).sphere(0.2F).upward(60).speed(0.06F, 0.18F).gravity(0.008F).life(12, 26).size(0.02F, 0.04F).burst(4);
        }
        // 糸から糸へ: 火の前線に沿って、細い炎がちらちらと走る
        for (int i = 0; i < 9; i++) {
            float a = c.rand(0, 6.28F);
            Vec3 p = k.at.add(k.hiAt.x + Mth.cos(a) * r1, c.rand(0.4F, 3.6F), k.hiAt.z + Mth.sin(a) * r1);
            if (p.subtract(k.at).horizontalDistance() > R) continue;
            c.emit("fire_wisp").ramp(en).at(p).sphere(0.3F).lift(0.02F).speed(0.01F, 0.05F).life(6, 12).size(0.12F, 0.30F).burst(1);
        }
    }

    private static void moeru(FxContext c) {
        for (Ki k : LIVE) {
            if (k.at.distanceToSqr(c.pos) > 1 || k.hi != Float.MAX_VALUE) continue;
            k.hi = k.age;
            k.hiAt = c.target.subtract(k.at);
        }
        c.light(FxAnchor.at(c.pos.add(0, 2.4, 0)), 13, 0xFF8A3A, 1.6F, 34);
    }

    // ------------------------------------------------------------ まぶた

    /** 眠りに落ちる者: 目の前で上下二枚の羽の葉が合わさり、頭に刷毛の花が一輪、寝息に合わせてふくらむ */
    private static void mabuta(FxContext c) {
        if (!(c.entity() instanceof LivingEntity e)) return;
        FxStyle iro = iro();
        Nui m = new Nui(6, 128);
        float w = Mth.clamp(e.getBbWidth() * 0.62F, 0.3F, 1.4F);
        NkSounds.play(c.level, e.getEyePosition(), "mokuton.nemu_tobari.nemuru", 0.9F, c.rand(0.95F, 1.05F));
        c.draw(34, (d, t, age) -> {
            if (!e.isAlive()) return;
            Vec3 f = Vec3.directionFromRotation(0, e.getViewYRot(d.partial())), s = new Vec3(-f.z, 0, f.x), eye = e.getEyePosition(d.partial()).add(f.scale(e.getBbWidth() * 0.5 + 0.10));
            float shut = CoreCurve.smooth(Mth.clamp((age - 2) / 9F, 0, 1)), k = CoreCurve.back(Math.min(1, age / 4F)) * (1 - CoreCurve.smooth((age - 24) / 10F));
            if (k <= 0.01F) return;
            m.begin();
            for (int i = -1; i <= 1; i += 2) {
                // 上のまぶたは下り、下のまぶたは上がる
                float a = Mth.lerp(shut, 1.35F, 0.10F), h = w * 0.36F * k, by = -i * Mth.cos(a) * h, bf = Mth.sin(a) * h;
                double cy = i * h * 0.96;
                for (int q = -1; q <= 1; q += 2) {
                    float x = (float) (f.x * bf * 0.5), z = (float) (f.z * bf * 0.5);
                    m.ita(x, (float) cy + by * 0.5F, z, (float) (s.x * q * w * k), -0.06F * w * shut, (float) (s.z * q * w * k), (float) f.x * bf * 0.5F, by * 0.5F, (float) f.z * bf * 0.5F, 32, i > 0 ? 0.2F : 23.8F, 127.6F, i > 0 ? 23.8F : 0.2F, 0.9F, 1);
                }
            }
            m.end();
            d.push().at(eye).mesh(iro, m.v).pop();
        });
        Nui hana = new Nui(4, 128);
        FxStyle iro2 = iro();
        int life = OWARI + 10;
        float[] keep = {1};
        c.draw(10, life, (d, t, age) -> {
            if (!e.isAlive()) return;
            if (age > 6 && !NkEffects.has(e, NkEffects.SLUMBER)) keep[0] = Math.max(0, keep[0] - 0.02F);
            float iki = 0.5F + 0.5F * Mth.sin(age * 0.14F), s = w * 0.62F * CoreCurve.back(Math.min(1, age / 6F)) * keep[0] * (0.88F + 0.20F * iki);
            if (s < 0.02F) return;
            hana.begin();
            for (int i = 0; i < 3; i++) hana.tate(0, 0, 0, 0, s, 0, Mth.cos(i * 1.0472F) * s, 0, Mth.sin(i * 1.0472F) * s, 64.2F, 64.2F, 127.8F, 127.8F, 0.92F, 1);
            hana.ita(-s, s * 0.34F, 0, s * 2, 0, 0, 0, 0, s, 0.2F, 64.2F, 63.8F, 127.8F, 1, 1);
            hana.end();
            d.push().at(e.getPosition(d.partial()).add(0, e.getBbHeight() + 0.02, 0)).rotZ(9).mesh(iro2, hana.v).pop();
        });
    }
}
