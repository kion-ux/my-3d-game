package dev.kiso.ninkai.client.yasha.nana;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.kiso.ninkai.entity.yasha.nana.Nana;
import dev.kiso.ninkai.util.NkId;
import java.util.Random;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 名無の空。北辰をひとつ芯に据えて、天の川も北斗も、空ごと回る。
 * 星は一つずつ本物の板で、握り消され、尾を引き、水鏡の中にもそのまま逆さに描かれる。
 */
final class Hoshizora {
    static final ResourceLocation E = NkId.of("textures/yasha/hoshizora.png");
    private static final float TOOI = 150, NAGAME = 1.9F * Mth.DEG_TO_RAD;
    private static final int KAZU = 1500, KAWA = 260;
    /** 北辰の高さ */
    private static final float TAKASA = 41 * Mth.DEG_TO_RAD;
    /** 北辰の向き。舞台が開く時に、名無の背の空へ据える */
    static Vec3 SHIN = new Vec3(0, Mth.sin(TAKASA), -Mth.cos(TAKASA));
    private static Vec3 UU = new Vec3(1, 0, 0), VV = SHIN.cross(UU).normalize();

    /** 空の北を dir（水平）へ向ける */
    static void kita(Vec3 dir) {
        Vec3 d = dir.multiply(1, 0, 1).normalize();
        SHIN = d.scale(Mth.cos(TAKASA)).add(0, Mth.sin(TAKASA), 0);
        UU = new Vec3(-d.z, 0, d.x);
        VV = SHIN.cross(UU).normalize();
    }

    /** 七つの習いの色 */
    static final int[] IRO = {0x9FE0FF, 0xFFD08A, 0xFF9EB8, 0xC8B6FF, 0xFFA45C, 0xA8E8B8, 0xF2F6FF};

    /** 星: 芯からの角・まわりの角・大きさ・明るさ・色・消える順 */
    private static final float[][] HOSHI = new float[KAZU][];
    private static final float[][] MOYA = new float[KAWA][];

    static {
        Random r = new Random(77);
        int[] iro = {0xBFD2FF, 0xDCE6FF, 0xFFFFFF, 0xFFF1D8, 0xFFD9B0, 0xCFE0FF};
        for (int i = 0; i < KAZU; i++) {
            // 天の川に沿って群れる
            float th, ph;
            double z = 1 - 2 * r.nextDouble(), a = r.nextDouble() * Math.PI * 2;
            Vec3 d = new Vec3(Math.sqrt(1 - z * z) * Math.cos(a), z, Math.sqrt(1 - z * z) * Math.sin(a));
            if (i % 5 < 2) d = kawa(a, r.nextGaussian() * 0.13);
            th = (float) Math.acos(Mth.clamp(d.y, -1, 1));
            ph = (float) Math.atan2(d.z, d.x);
            float m = r.nextFloat(), big = i < 34 ? 1 : i < 240 ? 0.42F : 0;
            HOSHI[i] = new float[] {th, ph, 0.72F + 0.52F * m + 1.75F * big, 0.42F + 0.50F * m * m + 0.45F * big, iro[r.nextInt(iro.length)], r.nextFloat(), r.nextFloat() * 6.28F, i < 34 ? 1 : 0};
        }
        for (int i = 0; i < KAWA; i++) {
            double a = Math.PI * 2 * (i + r.nextDouble()) / KAWA, w = r.nextGaussian() * 0.085;
            Vec3 d = kawa(a, w);
            float core = (float) Math.exp(-Math.pow((a - 2.2) / 0.9, 2));
            MOYA[i] = new float[] {(float) Math.acos(Mth.clamp(d.y, -1, 1)), (float) Math.atan2(d.z, d.x), 13 + 13 * r.nextFloat(), (0.075F + 0.105F * r.nextFloat()) * (0.60F + 0.85F * core), r.nextInt(5) == 0 ? 0xB79CFF : r.nextInt(4) == 0 ? 0xFFD9C8 : 0x8FB0FF, r.nextFloat() * 6.28F, i & 1, r.nextFloat()};
        }
    }

    /** 天の川の帯の上の点（芯の座標。y が芯） */
    private static Vec3 kawa(double a, double w) {
        Vec3 n = new Vec3(0.62, 0.34, 0.71).normalize(), u = n.cross(new Vec3(0, 1, 0)).normalize(), v = n.cross(u);
        return u.scale(Math.cos(a)).add(v.scale(Math.sin(a))).add(n.scale(w)).normalize();
    }

    /** 空の様子: 回った角・尾の長さ・残っている星・全体の明るさ・もやの濃さ */
    static float kaku, kakuO, o, oO, nokori = 1, nokoriO = 1, akarusa, akarusaO, nokoriTo = 1, akarusaTo, oTo, hayasa = 0.00022F, hayasaTo = 0.00022F;
    /** 七つ星の明るさ・瞬き（消えた直後）・灯り直した光 */
    static final float[] NANA = new float[7], NANAO = new float[7], HI = new float[7];
    static float shin = 0.55F, shinTo = 0.55F;
    /** 外から決めた角（天回りの間）。NaN なら自分で回る */
    private static float kimeta = Float.NaN;
    private static int age, oki;
    /** 握り消された北斗の数（星消しの間） */
    static int kesu;

    private Hoshizora() {}

    static void hajime() {
        kaku = kakuO = -1.92F;
        o = oO = oTo = 0;
        nokori = nokoriO = nokoriTo = 1;
        akarusa = akarusaO = 0;
        akarusaTo = 1;
        hayasa = hayasaTo = 0.00022F;
        shin = shinTo = 0.55F;
        kimeta = Float.NaN;
        kesu = 0;
        java.util.Arrays.fill(NANA, 0);
        java.util.Arrays.fill(NANAO, 0);
        java.util.Arrays.fill(HI, 0);
    }

    static void tick(Nana.Sugata s, boolean okiru) {
        age++;
        kakuO = kaku;
        oO = o;
        nokoriO = nokori;
        akarusaO = akarusa;
        hayasa += (hayasaTo - hayasa) * 0.03F;
        kaku += hayasa;
        if (!Float.isNaN(kimeta)) kaku = kimeta;
        o += Mth.clamp(oTo - o, -0.010F, 0.007F);
        nokori += Mth.clamp(nokoriTo - nokori, -0.16F, 0.022F);
        akarusa += Mth.clamp(akarusaTo - akarusa, -0.03F, 0.02F);
        shin += (shinTo - shin) * 0.06F;
        if (!okiru) oki = age;
        for (int i = 0; i < 7; i++) {
            NANAO[i] = NANA[i];
            int v = s.hoshi(i);
            float to = i < kesu ? 0 : !okiru || age - oki < i * 5 ? 0.06F : v == 3 ? 0 : v == 2 ? 0.42F : v == 1 ? 0.68F : 1;
            if (v == 3 && NANA[i] > 0.3F) HI[i] = -1;
            if (v == 0 && NANA[i] < 0.1F && okiru && age - oki >= i * 5) HI[i] = 1;
            NANA[i] += Mth.clamp(to - NANA[i], -0.09F, 0.06F);
            HI[i] *= 0.90F;
        }
    }

    /** 空の角を、外から決める（天回り）。NaN で手を離す */
    static void kimeru(float a) {
        kimeta = a;
    }

    // ------------------------------------------------------------ 場所

    /** 芯からの角 th、まわりの角 ph の向き */
    private static Vec3 muki(float th, float ph) {
        float s = Mth.sin(th), c = Mth.cos(th);
        double x = s * Mth.cos(ph), y = s * Mth.sin(ph);
        return new Vec3(UU.x * x + VV.x * y + SHIN.x * c, UU.y * x + VV.y * y + SHIN.y * c, UU.z * x + VV.z * y + SHIN.z * c);
    }

    /** 北斗の i 番目。芯からの角とまわりの角 */
    private static float[] hokuto(int i) {
        // 柄杓の口の二つ星を、五つ分のばすと北辰
        double x = Nana.HOKUTO[i][0] + 0.75, y = Nana.HOKUTO[i][1] - 16.2;
        return new float[] {(float) (Math.hypot(x, y) * NAGAME), (float) Math.atan2(y, x)};
    }

    /** 目から見た、北斗の i 番目の向き */
    static Vec3 hoshi(int i, float p) {
        float[] a = hokuto(i);
        return muki(a[0], a[1] + Mth.lerp(p, kakuO, kaku));
    }

    // ------------------------------------------------------------ 描く

    /** 星をすべて置く。加算で重ねる */
    static void kaku(BufferBuilder b, float p) {
        float k = Mth.lerp(p, kakuO, kaku), o = Mth.lerp(p, oO, Hoshizora.o), n = Mth.lerp(p, nokoriO, nokori), a = Mth.lerp(p, akarusaO, akarusa), t = age + p;
        if (a <= 0.004F) return;
        for (float[] m : MOYA) {
            float g = a * m[3] * Mth.clamp((n - m[7] * 0.75F) * 4, 0, 1);
            if (g < 0.003F) continue;
            Vec3 d = muki(m[0], m[1] + k);
            if (d.y < -0.16) continue;
            ita(b, d, m[5], m[2], m[2] * 0.5F, 256 + 128 * (int) m[6], 0, 128, 64, (int) m[4], g * moya(d));
        }
        for (float[] s : HOSHI) {
            float g = a * s[3] * Mth.clamp((n - s[5] * 0.96F) * 24, 0, 1);
            if (g < 0.01F) continue;
            Vec3 d = muki(s[0], s[1] + k);
            if (d.y < -0.03) continue;
            float tw = 0.80F + 0.20F * Mth.sin(t * (0.05F + 0.10F * s[5]) + s[6]);
            g *= tw * moya(d);
            if (o > 0.004F) o(b, s[0], s[1] + k, o * (0.7F + 0.6F * s[5]), 0.16F + 0.16F * s[2], (int) s[4], g * 0.55F);
            if (s[7] > 0) hoshi(b, d, s[2] * 2.3F, 64, 0, 64, (int) s[4], g);
            else hoshi(b, d, s[2], 12, 12, 40, (int) s[4], g);
        }
        // 北辰。動かない、ただひとつの星
        float sh = a * shin;
        if (sh > 0.01F && n > 0.02F) {
            hoshi(b, SHIN, 9.5F + 0.5F * Mth.sin(t * 0.05F), 256, 128, 128, 0xDCE8FF, sh);
            hoshi(b, SHIN, 2.6F, 0, 0, 64, 0xFFFFFF, sh);
        }
        // 北斗
        for (int i = 0; i < 7; i++) {
            float v = Mth.lerp(p, NANAO[i], NANA[i]) * a, hi = HI[i];
            float[] h = hokuto(i);
            Vec3 d = muki(h[0], h[1] + k);
            if (d.y < -0.03) continue;
            float fr = v < 0.5F ? 0.72F + 0.28F * Mth.sin(t * 0.9F + i) * Mth.sin(t * 0.37F) : 1;
            if (o > 0.004F) o(b, h[0], h[1] + k, o * 1.2F, 0.75F, IRO[i], v * 0.8F);
            if (v > 0.01F) {
                hoshi(b, d, (12.5F + 0.7F * Mth.sin(t * 0.08F + i)) * (0.5F + 0.5F * v), 256, 128, 128, IRO[i], v * fr);
                hoshi(b, d, 3.0F, 0, 0, 64, 0xFFFFFF, v * fr);
            }
            if (hi > 0.02F) hoshi(b, d, 7 + 14 * (1 - hi), 0, 128, 128, IRO[i], a * hi);
            if (hi < -0.02F) hoshi(b, d, 12 * -hi, 0, 128, 128, 0x8896C8, -hi * 0.8F * a);
        }
        // 柄杓の線は、ごく淡く
        for (int i = 0; i < 6; i++) {
            float v = Math.min(NANA[i], NANA[i + 1]) * a * 0.20F;
            if (v > 0.01F) suji(b, hoshi(i, p), hoshi(i + 1, p), 0.34F, 0xB8CCFF, v);
        }
        float v = Math.min(NANA[3], NANA[0]) * a * 0.20F;
        if (v > 0.01F) suji(b, hoshi(3, p), hoshi(0, p), 0.34F, 0xB8CCFF, v);
    }

    /** 沖の近くの星は、霞に溶ける */
    private static float moya(Vec3 d) {
        return Mth.clamp((float) d.y * 7 + 0.12F, 0, 1);
    }

    /** 回った分だけの、弧の尾 */
    private static void o(BufferBuilder b, float th, float ph, float o, float w, int rgb, float a) {
        int n = Math.max(1, Math.min(9, (int) (o * Mth.sin(th) * 14) + 1));
        Vec3 pre = muki(th, ph), pr = pre.scale(1).cross(SHIN).normalize();
        Vec3 pn = pre.cross(pr).normalize();
        for (int i = 1; i <= n; i++) {
            Vec3 d = muki(th, ph - o * i / n), r = d.cross(SHIN).normalize(), u = d.cross(r).normalize();
            float a0 = a * (1 - (i - 1F) / n), a1 = a * (1 - (float) i / n);
            if (d.y < -0.05 && pre.y < -0.05) return;
            int c0 = rgba(rgb, a0 * moya(pre)), c1 = rgba(rgb, a1 * moya(d));
            float h = w / 2;
            v(b, pre.scale(TOOI).add(pn.scale(h)), 190, 33, c0);
            v(b, d.scale(TOOI).add(u.scale(h)), 194, 33, c1);
            v(b, d.scale(TOOI).subtract(u.scale(h)), 194, 63, c1);
            v(b, pre.scale(TOOI).subtract(pn.scale(h)), 190, 63, c0);
            pre = d;
            pn = u;
        }
    }

    private static void suji(BufferBuilder b, Vec3 p, Vec3 q, float w, int rgb, float a) {
        Vec3 n = p.cross(q).normalize().scale(w / 2), m = q.subtract(p);
        Vec3 s = p.add(m.scale(0.10)).scale(TOOI), e = q.subtract(m.scale(0.10)).scale(TOOI);
        int c = rgba(rgb, a);
        v(b, s.add(n), 130, 33, c);
        v(b, e.add(n), 254, 33, c);
        v(b, e.subtract(n), 254, 63, c);
        v(b, s.subtract(n), 130, 63, c);
    }

    /** 上を向いたままの星 */
    private static void hoshi(BufferBuilder b, Vec3 d, float r, int x, int y, int l, int rgb, float a) {
        Vec3 c = d.scale(TOOI), h = new Vec3(-d.z, 0, d.x);
        h = h.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : h.normalize();
        Vec3 u = h.cross(d).normalize().scale(r / 2);
        h = h.scale(r / 2);
        shikaku(b, c, h, u, x, y, l, l, rgba(rgb, a));
    }

    private static void ita(BufferBuilder b, Vec3 d, float roll, float w, float h, int x, int y, int uw, int uh, int rgb, float a) {
        Vec3 s = new Vec3(-d.z, 0, d.x);
        s = s.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : s.normalize();
        Vec3 u = s.cross(d).normalize();
        float co = Mth.cos(roll), si = Mth.sin(roll);
        shikaku(b, d.scale(TOOI), s.scale(co).add(u.scale(si)).scale(w), u.scale(co).subtract(s.scale(si)).scale(h), x, y, uw, uh, rgba(rgb, a));
    }

    private static void shikaku(BufferBuilder b, Vec3 c, Vec3 r, Vec3 u, int x, int y, int w, int h, int col) {
        v(b, c.subtract(r).add(u), x + 0.5F, y + 0.5F, col);
        v(b, c.add(r).add(u), x + w - 0.5F, y + 0.5F, col);
        v(b, c.add(r).subtract(u), x + w - 0.5F, y + h - 0.5F, col);
        v(b, c.subtract(r).subtract(u), x + 0.5F, y + h - 0.5F, col);
    }

    static void v(BufferBuilder b, Vec3 p, float u, float v, int c) {
        b.addVertex((float) p.x, (float) p.y, (float) p.z).setUv(u / 512F, v / 256F).setColor(c);
    }

    static int rgba(int rgb, float a) {
        return Mth.clamp((int) (a * 255), 0, 255) << 24 | rgb & 0xFFFFFF;
    }
}
