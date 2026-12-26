package dev.kiso.ninkai.client.keshin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.Mth;

/**
 * 化身の振付。体の各所（{@link Ch}）の値を、時刻ごとに文字で書く。
 * <pre>new Kata(20).k(0, "twist 0").k(5, "twist -46 rx -3 ry 6.4").k(8, "twist 52")</pre>
 * 書かなかった所は、立ち姿のまま。左右は {@link #mirror} で裏返せる。
 */
final class Kata {
    /** 動く所。長さはブロック、角度は度。x は化身の左が正、z は前が正 */
    enum Ch {
        /** 足元のずれと、体の向き（左回りが正） */
        X, Y, Z, YAW,
        /** 前へ倒す・左へ傾ける・胸をひねる（左が正）・腰を落とす */
        LEAN, SWAY, TWIST, CR,
        /** 右の袖口の場所と、持ち物の向き（A=左右 B=前へ倒す C=右へ倒す D=軸まわり）と開き */
        RX, RY, RZ, RA, RB, RC, RD, RO, LX, LY, LZ, LA, LB, LC, LD, LO,
        /** 面: うつむき・左を向く・右へかしげる・前へ出す・持ち上げる */
        MP, MY, MR, MZ, MH,
        /** 裾の広がり・炎の勢い */
        FL, FI
    }

    static final int N = Ch.values().length;

    private record Key(float t, float v) {}

    final float end;
    private final List<Key>[] keys;
    /** 最後の姿を保つか（終わっても立ち姿へ戻らない） */
    boolean keep;

    @SuppressWarnings("unchecked")
    Kata(float end) {
        this.end = end;
        keys = new List[N];
        for (int i = 0; i < N; i++) keys[i] = new ArrayList<>(4);
    }

    Kata k(float t, String s) {
        String[] w = s.trim().split("\\s+");
        for (int i = 0; i + 1 < w.length; i += 2) keys[Ch.valueOf(w[i].toUpperCase(java.util.Locale.ROOT)).ordinal()].add(new Key(t, Float.parseFloat(w[i + 1])));
        return this;
    }

    Kata keep() {
        keep = true;
        return this;
    }

    private static final boolean[] FLIP = new boolean[N];
    private static final int[] PAIR = new int[N];

    static {
        for (Ch c : new Ch[] {Ch.X, Ch.YAW, Ch.SWAY, Ch.TWIST, Ch.RX, Ch.RA, Ch.RC, Ch.RD, Ch.LX, Ch.LA, Ch.LC, Ch.LD, Ch.MY, Ch.MR}) FLIP[c.ordinal()] = true;
        for (int i = 0; i < N; i++) PAIR[i] = i;
        for (int i = 0; i < 8; i++) {
            PAIR[Ch.RX.ordinal() + i] = Ch.LX.ordinal() + i;
            PAIR[Ch.LX.ordinal() + i] = Ch.RX.ordinal() + i;
        }
    }

    /** 左右を裏返した振り */
    Kata mirror() {
        Kata m = new Kata(end);
        m.keep = keep;
        for (int i = 0; i < N; i++) for (Key k : keys[i]) m.keys[PAIR[i]].add(new Key(k.t, FLIP[i] ? -k.v : k.v));
        return m;
    }

    /** t の時の姿を goal（立ち姿が入っている）へ重ねる */
    void apply(float t, float[] goal, float weight) {
        for (int i = 0; i < N; i++) {
            List<Key> l = keys[i];
            if (l.isEmpty()) continue;
            float idle = goal[i], v;
            Key a = l.getFirst(), z = l.getLast();
            if (t <= a.t) {
                v = a.t <= 0 ? a.v : Mth.lerp(ease(Mth.clamp(t / a.t, 0, 1)), idle, a.v);
            } else if (t >= z.t) {
                float out = keep ? 0 : ease(Mth.clamp((t - z.t) / Math.max(1, end - z.t), 0, 1));
                v = Mth.lerp(out, z.v, idle);
            } else {
                int j = 1;
                while (l.get(j).t < t) j++;
                Key p = l.get(j - 1), q = l.get(j), p0 = j > 1 ? l.get(j - 2) : p, q1 = j + 1 < l.size() ? l.get(j + 1) : q;
                float d = q.t - p.t, s = (t - p.t) / d;
                // 折り返しでは止まり、通り抜ける所では勢いを保つ
                float mp = slope(p0, p, q) * d, mq = slope(p, q, q1) * d;
                float s2 = s * s, s3 = s2 * s;
                v = p.v * (2 * s3 - 3 * s2 + 1) + mp * (s3 - 2 * s2 + s) + q.v * (3 * s2 - 2 * s3) + mq * (s3 - s2);
            }
            goal[i] = Mth.lerp(weight, idle, v);
        }
    }

    private static float slope(Key a, Key b, Key c) {
        if (a == b || b == c) return 0;
        float l = (b.v - a.v) / (b.t - a.t), r = (c.v - b.v) / (c.t - b.t);
        return l * r <= 0 ? 0 : 2 * l * r / (l + r);
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    /** 立ち姿を文字から作る */
    static float[] stand(String s) {
        float[] v = new float[N];
        String[] w = s.trim().split("\\s+");
        for (int i = 0; i + 1 < w.length; i += 2) v[Ch.valueOf(w[i].toUpperCase(java.util.Locale.ROOT)).ordinal()] = Float.parseFloat(w[i + 1]);
        return v;
    }

    /** 体の各所のばね。目標を遅れて追い、行き過ぎて戻る */
    static final class Spring {
        final float[] a = new float[N], va = new float[N], b = new float[N], vb = new float[N];
        private static final float[] FREQ = new float[N], DAMP = new float[N];

        static {
            Arrays.fill(FREQ, 1.05F);
            Arrays.fill(DAMP, 0.78F);
            for (Ch c : new Ch[] {Ch.X, Ch.Y, Ch.Z}) set(c, 0.62F, 0.85F);
            set(Ch.YAW, 0.95F, 0.92F);
            set(Ch.LEAN, 0.75F, 0.70F);
            set(Ch.SWAY, 0.62F, 0.62F);
            set(Ch.TWIST, 1.00F, 0.72F);
            set(Ch.CR, 0.80F, 0.66F);
            for (Ch c : new Ch[] {Ch.RA, Ch.RB, Ch.RC, Ch.RD, Ch.LA, Ch.LB, Ch.LC, Ch.LD}) set(c, 0.98F, 0.62F);
            for (Ch c : new Ch[] {Ch.RO, Ch.LO}) set(c, 1.30F, 0.60F);
            // 面は体より少し遅れて、しなやかに返る
            for (Ch c : new Ch[] {Ch.MP, Ch.MY, Ch.MR}) set(c, 0.68F, 0.60F);
            for (Ch c : new Ch[] {Ch.MZ, Ch.MH}) set(c, 0.70F, 0.60F);
            set(Ch.FL, 0.60F, 0.60F);
            set(Ch.FI, 0.80F, 0.90F);
        }

        private static void set(Ch c, float f, float d) {
            FREQ[c.ordinal()] = f;
            DAMP[c.ordinal()] = d;
        }

        void settle(float[] g) {
            System.arraycopy(g, 0, a, 0, N);
            System.arraycopy(g, 0, b, 0, N);
            Arrays.fill(va, 0);
            Arrays.fill(vb, 0);
        }

        void tick(float[] g) {
            System.arraycopy(b, 0, a, 0, N);
            System.arraycopy(vb, 0, va, 0, N);
            for (int i = 0; i < N; i++) {
                float w = FREQ[i], x = b[i], v = vb[i];
                for (int s = 0; s < 4; s++) {
                    v += (w * w * (g[i] - x) - 2 * DAMP[i] * w * v) * 0.25F;
                    x += v * 0.25F;
                }
                b[i] = x;
                vb[i] = v;
            }
        }

        /** 角度がひと回りした時に、見た目を変えずに数字だけ戻す */
        void unwind(Ch c, float by) {
            a[c.ordinal()] += by;
            b[c.ordinal()] += by;
        }

        void pose(float f, float[] out) {
            float f2 = f * f, f3 = f2 * f, h00 = 2 * f3 - 3 * f2 + 1, h10 = f3 - 2 * f2 + f, h01 = 3 * f2 - 2 * f3, h11 = f3 - f2;
            for (int i = 0; i < N; i++) out[i] = a[i] * h00 + va[i] * h10 + b[i] * h01 + vb[i] * h11;
        }
    }
}
