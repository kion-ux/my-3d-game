package dev.kiso.ninkai.client.cloth;

import net.minecraft.util.Mth;

/**
 * 点を格子に結んだ布1枚。上の段（0段目）を体に留め、残りは重さと風と体の当たりで動く。
 *
 * <p>単位はブロックと秒。座標は「体の足元が原点・向きはワールド」で、体が進む勢いは向かい風と引かれる力に直して渡す（{@link ClothBody}）。
 * こうすると速く飛んでいても点が置いていかれず、描画の1こまのずれも出ない。
 *
 * <p>横の幅は二つ持つ。{@link #wide} は布の本当の幅（これ以上は伸びない）、{@link #hang} は垂れている時に落ち着く幅。
 * 差のぶんは襞になり、{@link ClothMesh} が描く時に起こす。風をはらむと襞がほどけて広がる。
 */
public final class ClothGrid {
    /** 1歩の長さ(秒) */
    static final float STEP = 1F / 120F;
    private static final int ITERATIONS = 3;

    public final int cols, rows;
    /** 段と段の間（列ごと）、列と列の間（段ごと）の長さ(ブロック) */
    public final float[] len, wide, hang;
    /** 点の位置 xyz と、1歩前の位置。shown は端数の時間を補った、描くための位置 */
    public final float[] p, o, shown;
    /** 留めた点の目標（前のこま → 今のこま） */
    final float[] pin, pinO;
    /** 翼などの「なりたい形」と、その強さ 0..1（点ごと） */
    public final float[] goal, pull;
    private final float[] n, r;

    /** 風のはためきの癖（左右で変える） */
    float phase;
    /** 空気の利き方。1=ふつうの布、小さいほど重い */
    float light = 1F;
    float time;
    /** 波の速さの倍率。長く伸ばした布ほど小さくすると、大きくゆったりうねる */
    public float tempo = 1F;
    /** 背に掛けた布を体の後ろへ保つ強さ 0..1（急に止まっても、裾が股の間を抜けて前へ回らない） */
    public float behind;
    /** 波の進み。風の強さが変わっても、波の位置が飛ばない */
    private float beats;
    /** 直近の一番速い点(ブロック/秒)。眠ってよいかの判断と、布の音に使う */
    float busy;

    public ClothGrid(int cols, int rows) {
        this.cols = cols;
        this.rows = rows;
        int k = cols * rows;
        len = new float[cols];
        wide = new float[rows];
        hang = new float[rows];
        p = new float[k * 3];
        o = new float[k * 3];
        shown = new float[k * 3];
        pin = new float[cols * 3];
        pinO = new float[cols * 3];
        goal = new float[k * 3];
        pull = new float[k];
        n = new float[k * 3];
        r = new float[k];
    }

    int at(int c, int row) {
        return (row * cols + c) * 3;
    }

    /** 留めた所から真下へ垂らした形で始める */
    void settle() {
        System.arraycopy(pin, 0, pinO, 0, pin.length);
        for (int row = 0; row < rows; row++) for (int c = 0; c < cols; c++) {
            int i = at(c, row), t = c * 3;
            float mid = (pin[0] + pin[(cols - 1) * 3]) / 2F, midZ = (pin[2] + pin[(cols - 1) * 3 + 2]) / 2F;
            float spread = row == 0 ? 1F : hang[row] * (cols - 1) / Math.max(1e-4F, dist(pin, 0, pin, (cols - 1) * 3));
            p[i] = mid + (pin[t] - mid) * spread;
            p[i + 1] = pin[t + 1] - len[c] * row;
            p[i + 2] = midZ + (pin[t + 2] - midZ) * spread;
        }
        System.arraycopy(p, 0, o, 0, p.length);
        System.arraycopy(p, 0, shown, 0, p.length);
        busy = 9F;
    }

    private static float dist(float[] a, int i, float[] b, int j) {
        float x = a[i] - b[j], y = a[i + 1] - b[j + 1], z = a[i + 2] - b[j + 2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** 体の回りの一部を布にも伝える（速い宙返りで絡まないように）。{@code m} は行優先の 3x3、中心 (cx,cy,cz) */
    void carry(float[] m, float cx, float cy, float cz) {
        for (int i = cols * 3; i < p.length; i += 3) {
            spin(p, i, m, cx, cy, cz);
            spin(o, i, m, cx, cy, cz);
        }
    }

    private static void spin(float[] a, int i, float[] m, float cx, float cy, float cz) {
        float x = a[i] - cx, y = a[i + 1] - cy, z = a[i + 2] - cz;
        a[i] = cx + m[0] * x + m[1] * y + m[2] * z;
        a[i + 1] = cy + m[3] * x + m[4] * y + m[5] * z;
        a[i + 2] = cz + m[6] * x + m[7] * y + m[8] * z;
    }

    /** @param f 0..1 このこまの中のどこか。留めた点はこの割合で前のこまから動く */
    void step(ClothBody b, float f) {
        final float h = STEP;
        time += h;
        normals();
        for (int c = 0; c < cols; c++) {
            int i = c * 3;
            for (int k = 0; k < 3; k++) {
                o[i + k] = p[i + k];
                p[i + k] = Mth.lerp(f, pinO[i + k], pin[i + k]);
            }
        }
        float wind = (float) Math.sqrt(b.airX * b.airX + b.airY * b.airY + b.airZ * b.airZ);
        float speed = Math.min(30F, 5F + wind * 1.55F), amp = Math.min(62F, 0.9F * wind + 0.42F * wind * wind) * light;
        beats += speed * tempo * h;
        float top = 0F;
        for (int row = 1; row < rows; row++) {
            float s = row / (float) (rows - 1), open = 0.45F + 0.55F * s; // 背に近い所は体の陰で風が弱い
            for (int c = 0; c < cols; c++) {
                int i = at(c, row);
                float vx = (p[i] - o[i]) / h, vy = (p[i + 1] - o[i + 1]) / h, vz = (p[i + 2] - o[i + 2]) / h;
                float ux = b.airX * open - vx, uy = b.airY * open - vy, uz = b.airZ * open - vz;
                float nx = n[i], ny = n[i + 1], nz = n[i + 2];
                float un = ux * nx + uy * ny + uz * nz;
                // 面に当たる風は強く押し、面に沿う風は少しだけ引きずる
                float face = Mth.clamp(un * (2.1F + 0.16F * Math.abs(un)), -150F, 150F) * light, side = 0.42F * light;
                // 裾へ走る波
                float beat = Mth.sin(beats - row * 1.15F + c * 0.85F + phase) + 0.55F * Mth.sin(beats * 0.61F - row * 0.7F - c * 1.5F + phase * 2.3F);
                float wave = amp * s * beat;
                float ax = nx * (face + wave) + ux * side + b.pushX, ay = ny * (face + wave) + uy * side + b.pushY - 15F, az = nz * (face + wave) + uz * side + b.pushZ;
                float keep = 0.988F;
                float dx = (p[i] - o[i]) * keep + ax * h * h, dy = (p[i + 1] - o[i + 1]) * keep + ay * h * h, dz = (p[i + 2] - o[i + 2]) * keep + az * h * h;
                float d2 = dx * dx + dy * dy + dz * dz, max = 0.14F;
                if (d2 > max * max) {
                    float k = max / (float) Math.sqrt(d2);
                    dx *= k;
                    dy *= k;
                    dz *= k;
                    d2 = max * max;
                }
                top = Math.max(top, d2);
                o[i] = p[i];
                o[i + 1] = p[i + 1];
                o[i + 2] = p[i + 2];
                p[i] += dx;
                p[i + 1] += dy;
                p[i + 2] += dz;
                float g = pull[row * cols + c];
                if (g > 0F) {
                    p[i] += (goal[i] - p[i]) * g;
                    p[i + 1] += (goal[i + 1] - p[i + 1]) * g;
                    p[i + 2] += (goal[i + 2] - p[i + 2]) * g;
                }
            }
        }
        busy += ((float) Math.sqrt(top) / h - busy) * 0.2F;
        for (int k = 0; k < ITERATIONS; k++) {
            links();
            for (int i = cols * 3; i < p.length; i += 3) b.collide(p, o, i);
            if (behind > 0F) for (int row = 2; row < rows; row++) for (int c = 0; c < cols; c++) b.behind(p, o, at(c, row), (row == 2 ? -3F : 1.5F) - (c == cols - 1 ? 2.5F : 0F), 0.5F * behind);
        }
    }

    private void links() {
        for (int row = 1; row < rows; row++) {
            boolean first = row == 1;
            for (int c = 0; c < cols; c++) {
                int i = at(c, row);
                link(i - cols * 3, i, len[c] * 0.94F, len[c], 0.5F, first);
                // 斜め
                float d = (float) Math.sqrt(len[c] * len[c] + wide[row] * wide[row]);
                if (c > 0) link(at(c - 1, row - 1), i, len[c] * 0.70F, d, 0.35F, first);
                if (c < cols - 1) link(at(c + 1, row - 1), i, len[c] * 0.70F, d, 0.35F, first);
                // 折れ曲がりすぎない
                if (row > 1) link(at(c, row - 2), i, len[c] * 1.74F, len[c] * 2F, 0.20F, row == 2);
                // 留めた所からの長さ
                link(c * 3, i, 0F, len[c] * row * 1.01F, 0F, true);
            }
            for (int c = 1; c < cols; c++) {
                int i = at(c, row);
                link(i - 3, i, hang[row] * 0.62F, wide[row], 0.6F, false);
                if (c > 1) link(i - 6, i, hang[row] * 1.7F, wide[row] * 2F, 0.25F, false);
                // 風が弱まると、襞に戻る
                float now = dist(p, i - 3, p, i);
                if (now > hang[row]) link(i - 3, i, 0F, Mth.lerp(0.02F, now, hang[row]), 0F, false);
            }
        }
    }

    /** 二点の間を lo..hi に収める。縮みすぎには soft の強さで、伸びすぎには必ず応じる */
    private void link(int i, int j, float lo, float hi, float soft, boolean fixed) {
        float x = p[j] - p[i], y = p[j + 1] - p[i + 1], z = p[j + 2] - p[i + 2];
        float d2 = x * x + y * y + z * z;
        if (d2 >= lo * lo && d2 <= hi * hi) return;
        float d = Math.max((float) Math.sqrt(d2), 1e-5F), k = d > hi ? (d - hi) / d : (d - lo) / d * soft;
        if (!fixed) k *= 0.5F;
        p[j] -= x * k;
        p[j + 1] -= y * k;
        p[j + 2] -= z * k;
        if (fixed) return;
        p[i] += x * k;
        p[i + 1] += y * k;
        p[i + 2] += z * k;
    }

    private void normals() {
        for (int row = 0; row < rows; row++) for (int c = 0; c < cols; c++) {
            int i = at(c, row), l = at(Math.max(0, c - 1), row), q = at(Math.min(cols - 1, c + 1), row), u = at(c, Math.max(0, row - 1)), d = at(c, Math.min(rows - 1, row + 1));
            float ax = p[q] - p[l], ay = p[q + 1] - p[l + 1], az = p[q + 2] - p[l + 2], bx = p[d] - p[u], by = p[d + 1] - p[u + 1], bz = p[d + 2] - p[u + 2];
            float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx, s = (float) Math.sqrt(x * x + y * y + z * z);
            if (s < 1e-7F) continue;
            n[i] = x / s;
            n[i + 1] = y / s;
            n[i + 2] = z / s;
        }
    }

    /** 端数の時間を補い、描くための位置を作る。留めた段は必ず今の体に重ねる */
    void present(float left) {
        float f = Mth.clamp(left / STEP, 0F, 1F);
        for (int i = cols * 3; i < p.length; i++) shown[i] = p[i] + (p[i] - o[i]) * f;
        System.arraycopy(pin, 0, shown, 0, pin.length);
    }

    /** 数がおかしくなっていないか */
    boolean sane() {
        for (int row = 1; row < rows; row++) for (int c = 0; c < cols; c++) {
            float d = dist(p, c * 3, p, at(c, row));
            if (!(d < len[c] * row * 2F + 0.5F)) return false;
        }
        return true;
    }
}
