package dev.kiso.ninkai.jutsu.pack.hyoton;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 六花の形を種から計算する。毎回ちがう結晶になる。
 * 一本の枝の片側（30度の楔）だけを作り、描く側が折り返して六本にする。座標は 枝にそって x（0=芯 1=先）、枝の横へ y。
 * shin=芯の板の大きさ salt=膜のむらの種。
 * 生まれる順: 芯の板 → 六本の枝 → 横の枝 → 枝の先の枝（羽） → 薄い膜。
 */
public record RikkaKata(List<Bou> bou, float shin, int salt) {
    /** 絵の幅と高さ。楔の y は 0..{@link #TAN} */
    public static final int W = 1024, H = 592;
    public static final float TAN = 0.57735F;
    /** 生まれる順の区切り */
    public static final float EDA = 0.12F, YOKO = 0.40F, HANE = 0.66F, MAKU = 0.84F;

    /** 稜のある棒1本。w=半分の幅 h=厚みの半分 t=生まれる時刻（始まり・終わり） big=立体にするか */
    public record Bou(float ax, float ay, float bx, float by, float w0, float w1, float h, float t0, float t1, boolean big) {}

    /** 種から形を作る。同じ種なら、サーバーでも画面でも同じ形 */
    public static RikkaKata ori(long seed) {
        List<Bou> bou = new ArrayList<>();
        Random r = new Random(seed * 0x9E3779B97F4A7C15L + 77);
        float shin = 0.105F + 0.05F * r.nextFloat();
        int kind = r.nextInt(3);
        // 幹。芯から先まで、節ごとに少しずつ細る
        int seg = 18;
        for (int i = 0; i < seg; i++) {
            float a = shin * 0.55F + (0.985F - shin * 0.55F) * i / seg, b = shin * 0.55F + (0.985F - shin * 0.55F) * (i + 1) / seg;
            add(bou, a, 0, b, 0, miki(a), miki(b), 0.0105F * (1.15F - 0.55F * a), EDA + 0.28F * a, EDA + 0.28F * b, true);
        }
        // 芯の六角。二重の縁
        for (int k = 0; k < 3; k++) {
            float q = shin * (1 - 0.30F * k), w = k == 0 ? 0.0062F : 0.0030F;
            add(bou, q, 0, q * 0.75F, q * 0.75F * TAN, w, w, 0.006F, 0.02F + 0.03F * (2 - k), 0.05F + 0.03F * (2 - k), k == 0);
        }
        // 横の枝。長い枝と短い枝が交互に出て、外形は二つか三つの山でできた花びらになる
        float x = shin * 1.35F, phase = r.nextFloat() * 6.28F, waves = 1.0F + 1.3F * r.nextFloat(), deep = 0.16F + 0.20F * r.nextFloat(), top = 0.44F + 0.10F * r.nextFloat(), peak = 0.62F + 0.30F * r.nextFloat(), odd = 0.42F + 0.22F * r.nextFloat();
        float step0 = 0.070F + 0.014F * r.nextFloat();
        for (int i = 0; x < 0.93F; i++) {
            float u = (x - shin) / (1 - shin);
            float env = (float) (Math.pow(Math.sin(Math.PI * Math.pow(u, peak)), 0.9) * (1 - deep + deep * Math.sin(phase + u * 6.28 * waves)));
            float len = Math.min(x * 0.86F, (0.045F + top * env) * (i % 2 == 0 ? 1 : odd));
            // 先は、六つの花びらの外形からはみ出さない
            float limit = 0.965F;
            len = Math.min(len, (-x + (float) Math.sqrt(x * x + 4 * (limit * limit - x * x))) * 0.5F);
            if (len > 0.03F) yoko(bou, r, x, len, kind);
            x += step0 * (0.82F + 0.55F * u) * (0.90F + 0.20F * r.nextFloat());
        }
        // 先の穂先: 小さな六角の板か、鏃
        if (kind != 1) {
            float s = 0.030F;
            add(bou, 0.955F, 0, 0.955F + s * 0.5F, s * 0.866F, 0.004F, 0.004F, 0.004F, EDA + 0.27F, YOKO - 0.01F, true);
            add(bou, 0.955F + s * 0.5F, s * 0.866F, 1.0F, 0, 0.004F, 0.0025F, 0.004F, YOKO - 0.01F, YOKO + 0.01F, true);
        }
        return new RikkaKata(bou, shin, r.nextInt(1000));
    }

    private static float miki(float x) {
        return 0.0125F * (1.18F - 0.72F * x);
    }

    private static void add(List<Bou> bou, float ax, float ay, float bx, float by, float w0, float w1, float h, float t0, float t1, boolean big) {
        bou.add(new Bou(ax, ay, bx, by, w0, w1, h, t0, t1, big));
    }

    /** x から 60度へ伸びる枝と、その両脇の羽 */
    private static void yoko(List<Bou> bou, Random r, float x, float len, int kind) {
        float cx = 0.5F, cy = 0.8660254F, w = 0.0064F + 0.0060F * len / 0.6F;
        int n = Math.max(1, Math.round(len / 0.11F));
        float t = YOKO + 0.05F * x, span = 0.21F;
        for (int i = 0; i < n; i++) {
            float a = len * i / n, b = len * (i + 1) / n;
            add(bou, x + cx * a, cy * a, x + cx * b, cy * b, w * (1 - 0.62F * a / len), w * (1 - 0.62F * b / len), 0.0068F, t + span * a / 0.6F, t + span * b / 0.6F, true);
        }
        // 先の飾り: 角板の扇か、小さな菱
        if (len > 0.16F && kind == 1) {
            float q = 0.030F + 0.035F * len, bx = x + cx * (len - q * 0.9F), by = cy * (len - q * 0.9F), te = t + span * len / 0.6F;
            for (int s = -1; s <= 1; s += 2) {
                float lx = -cy * s, ly = cx * s;
                float mx = bx + cx * q * 0.55F + lx * q * 0.62F, my = by + cy * q * 0.55F + ly * q * 0.62F, tx = bx + cx * q * 1.25F + lx * q * 0.36F, ty = by + cy * q * 1.25F + ly * q * 0.36F;
                add(bou, bx, by, mx, my, 0.0030F, 0.0030F, 0.004F, te - 0.03F, te, true);
                add(bou, mx, my, tx, ty, 0.0030F, 0.0030F, 0.004F, te, te + 0.02F, true);
                add(bou, tx, ty, bx + cx * q * 1.25F, by + cy * q * 1.25F, 0.0030F, 0.0030F, 0.004F, te + 0.02F, te + 0.03F, true);
            }
        }
        if (len > 0.12F && kind == 0) {
            float ex = x + cx * len, ey = cy * len, s = 0.016F + 0.012F * len;
            add(bou, ex, ey, ex + s, ey, 0.0030F, 0.0015F, 0.003F, t + span * len / 0.6F, t + span * len / 0.6F + 0.02F, false);
            add(bou, ex, ey, ex - s * 0.5F, ey + s * 0.866F, 0.0030F, 0.0015F, 0.003F, t + span * len / 0.6F, t + span * len / 0.6F + 0.02F, false);
        }
        // 羽: 外側（幹と平行）と、内側（隣の枝と平行）へ
        float gap = 0.030F + 0.008F * r.nextFloat(), out = kind == 1 ? 0.62F : 0.50F, in = kind == 1 ? 0.26F : 0.36F;
        for (float s = gap * 1.6F; s < len - 0.012F; s += gap * (0.9F + 0.5F * s / 0.6F)) {
            float k = s / len, l = 0.120F * (float) Math.pow(1 - k, 0.70) * (0.55F + 0.45F * (float) Math.sin(Math.min(1, k * 4) * 1.57)) * (0.75F + 0.35F * r.nextFloat()) * Math.min(1, len / 0.22F);
            float px = x + cx * s, py = cy * s, t0 = HANE + 0.10F * k + 0.02F * r.nextFloat();
            float lo = l * out * 1.9F, li = l * in * 1.9F, wf = 0.0027F + 0.0022F * l / 0.11F;
            if (lo > 0.008F) add(bou, px, py, px + lo, py, wf, wf * 0.45F, 0.0030F, t0, t0 + 0.09F * lo / 0.11F, lo > 0.05F);
            if (li > 0.008F) {
                float qx = px - 0.5F * li, qy = py + 0.866F * li, over = qy - TAN * qx;
                if (over > 0) li *= Math.max(0, 1 - over / (li * 1.1547F));
                if (li > 0.008F) add(bou, px, py, px - 0.5F * li, py + 0.866F * li, wf, wf * 0.45F, 0.0030F, t0, t0 + 0.09F * li / 0.11F, li > 0.05F);
            }
        }
    }

    // ------------------------------------------------------------ 絵

    /** 楔の絵 RGBA8。R=盛り上がり G=生まれる時刻 B=彫り込みの細い線 A=濃さ（膜は薄く、棒は濃い）。重いので、描く側が別の所で一度だけ作る */
    public byte[] paint() {
        byte[] e = new byte[W * H * 4];
        int n = W * H;
        float[] near = new float[n], birth = new float[n], high = new float[n], cover = new float[n], line = new float[n];
        java.util.Arrays.fill(near, 9);
        float px = 1F / W;
        for (Bou b : bou) {
            float film = 0.030F, dx = b.bx - b.ax, dy = b.by - b.ay, l2 = dx * dx + dy * dy;
            int x0 = cell(Math.min(b.ax, b.bx) - film, W, 1), x1 = cell(Math.max(b.ax, b.bx) + film, W, 1), y0 = cell(Math.min(b.ay, b.by) - film, H, TAN), y1 = cell(Math.max(b.ay, b.by) + film, H, TAN);
            for (int j = y0; j <= y1; j++) {
                for (int i = x0; i <= x1; i++) {
                    float x = (i + 0.5F) / W, y = (j + 0.5F) * TAN / H, u = Math.max(0, Math.min(1, ((x - b.ax) * dx + (y - b.ay) * dy) / l2)), ex = x - b.ax - dx * u, ey = y - b.ay - dy * u;
                    float d = (float) Math.sqrt(ex * ex + ey * ey), w = b.w0 + (b.w1 - b.w0) * u;
                    int o = j * W + i;
                    float c = clamp((w - d) / px + 0.5F), h = clamp(1 - d / w) * Math.min(1, b.h / 0.0105F * 1.2F);
                    if (d - w < near[o]) {
                        near[o] = d - w;
                        if (cover[o] < 0.5F) birth[o] = b.t0 + (b.t1 - b.t0) * u;
                    }
                    if (c > cover[o] || c > 0.5F && h > high[o]) birth[o] = b.t0 + (b.t1 - b.t0) * u;
                    cover[o] = Math.max(cover[o], c);
                    high[o] = Math.max(high[o], h);
                }
            }
        }
        for (int j = 0; j < H; j++) {
            for (int i = 0; i < W; i++) {
                int o = j * W + i;
                float x = (i + 0.5F) / W, y = (j + 0.5F) * TAN / H;
                // 六角に測った芯からの遠さ（隣り合う枝の先どうしを結ぶ線と平行）
                float hex = x * 0.75F + y * 0.4330127F, r = (float) Math.sqrt(x * x + y * y), g = near[o];
                // 膜: 芯に近いほど広く、外では枝のまわりにだけ張る。縁は少し盛り上がる
                float reach = 0.0045F + 0.018F * (1 - smooth(0.18F, 0.62F, r)) + 0.0045F * noise(x * 26, y * 26, salt);
                float maku = clamp((reach - g) / px * 0.6F + 0.5F);
                if (hex < shin * 0.74F) maku = 1;
                if (cover[o] < 0.5F) birth[o] = hex < shin * 0.74F ? 0.03F + 0.05F * hex / shin : MAKU + 0.15F * clamp(0.55F * clamp(g / 0.026F) + 0.45F * r);
                float rim = maku * clamp(1 - Math.abs(reach - g - 0.0016F) / 0.0014F);
                // 彫り: 枝から等しく離れた細い筋（育った跡の年輪）と、芯の板の扇の筋
                float ring = Math.abs(frac(g / 0.0062F + 0.25F) - 0.5F) * 2, hori = clamp((0.30F - ring) / 0.22F) * clamp(g / 0.002F);
                if (hex < shin * 0.74F) hori = Math.max(clamp(1 - Math.abs(frac(hex / shin * 7) - 0.5F) * 9), clamp(1 - Math.abs(y - x * TAN * 0.5F) / 0.0016F));
                line[o] = Math.max(maku * hori * 0.8F * (1 - cover[o]), rim);
                float a = Math.max(cover[o], maku * 0.42F);
                put(e, o * 4, clamp(high[o] + rim * 0.18F * (1 - cover[o])));
                put(e, o * 4 + 1, birth[o]);
                put(e, o * 4 + 2, line[o]);
                put(e, o * 4 + 3, a);
            }
        }
        return e;
    }

    private static void put(byte[] e, int i, float v) {
        e[i] = (byte) Math.round(clamp(v) * 255);
    }

    private static int cell(float v, int n, float span) {
        return Math.max(0, Math.min(n - 1, (int) (v / span * n)));
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static float smooth(float a, float b, float v) {
        float t = clamp((v - a) / (b - a));
        return t * t * (3 - 2 * t);
    }

    private static float hash(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s * 974711;
        h = (h ^ h >>> 13) * 1274126177;
        return (h >>> 8 & 0xFFFF) / 65535F;
    }

    private static float noise(float x, float y, int s) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        float u = x - i, v = y - j;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        float a = hash(i, j, s), b = hash(i + 1, j, s), c = hash(i, j + 1, s), d = hash(i + 1, j + 1, s);
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
    }
}
