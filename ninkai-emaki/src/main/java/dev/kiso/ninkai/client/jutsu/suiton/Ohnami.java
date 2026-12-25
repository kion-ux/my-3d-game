package dev.kiso.ninkai.client.jutsu.suiton;

import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.jutsu.CoreCurve;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 前へかぶさって走る巻き波。大海嘯の横一列の壁にも、海皇の輪になって崩れる大波にも使う。
 * 尾 → 背 → 波頭 → 垂れる先 → 空洞の奥 → 裾 を一枚の布で描き、白い筋・三段の泡の爪・裾の沸き立ちを重ねる。
 * 波の高さと巻き具合は場所ごとに違うので、同じ形が並ばない。
 */
final class Ohnami {
    /** 波を横から見た線（高さ1あたりの 前への距離・高さ）。巻いた姿と、立ち上がったばかりの姿。点の役目は同じ順に揃えてある */
    private static final float[][] CURL = {{-2.30F, 0}, {-1.75F, 0.05F}, {-1.25F, 0.15F}, {-0.85F, 0.31F}, {-0.50F, 0.53F}, {-0.20F, 0.76F}, {0.08F, 0.93F}, {0.36F, 1.02F}, {0.64F, 1.02F}, {0.88F, 0.92F}, {1.03F, 0.75F}, {1.08F, 0.56F}, {0.97F, 0.66F}, {0.79F, 0.74F}, {0.58F, 0.72F}, {0.39F, 0.58F}, {0.27F, 0.40F}, {0.25F, 0.20F}, {0.42F, 0.0F}};
    private static final float[][] WALL = {{-2.30F, 0}, {-1.75F, 0.06F}, {-1.28F, 0.17F}, {-0.92F, 0.33F}, {-0.64F, 0.54F}, {-0.42F, 0.74F}, {-0.26F, 0.89F}, {-0.14F, 0.98F}, {-0.04F, 1.02F}, {0.04F, 1.00F}, {0.09F, 0.93F}, {0.11F, 0.84F}, {0.12F, 0.76F}, {0.12F, 0.66F}, {0.13F, 0.53F}, {0.15F, 0.39F}, {0.19F, 0.25F}, {0.28F, 0.11F}, {0.44F, 0.0F}};
    static final float TOP = 7.4F / 18, TIP = 11F / 18, HOLLOW = 15F / 18;

    /** 波の線の一点。x y z=裾の地面（at からのずれ） fx fz=走る向き high=高さ curl=巻き 0..1 lift=尾の側の水面の高さ tail=尾の長さの割合 fan=裾へ向かって横へ開く量（高さ1あたり） */
    static final class Edge {
        float x, y, z, fx, fz, high, curl, lift, tail = 1, fan;
    }

    interface Line {
        /** @param v 横位置 0..1 */
        void at(float v, Edge o);
    }

    private final int cols;
    private final Edge[] edges;
    private final boolean closed;
    private final FxStyle glass, vein, hang, hang2, crown, boil;
    private final float claws;

    /** @param cols 横の分割 @param width 横の長さ（ブロック） @param closed 輪になっているか */
    Ohnami(int cols, float width, float high, boolean closed) {
        this.cols = cols;
        this.closed = closed;
        edges = new Edge[cols + 1];
        for (int i = 0; i <= cols; i++) edges[i] = new Edge();
        float n = Math.max(2, Math.round(width / (0.68F * high)));
        claws = Math.max(1, Math.round(width / (high * 1.05F)));
        glass = Mizu.lines(1.6F, n, 0.030F, 0).ramp(SuiryuuShoutenFx.RYUU).calm(0.42F).heat(0.62F).alpha(0.985F).edgeSoft(0).soft(0.10F);
        vein = Mizu.lines(1.6F, n, 0.030F, 0).heat(1.30F).edgeSoft(0).soft(0.05F);
        hang = Mizu.claws(claws, 0.004F).soft(0.02F);
        hang2 = Mizu.claws(claws * 2 + 1, -0.007F).heat(0.90F).soft(0.02F);
        crown = Mizu.claws(claws * 2 - 1, 0.006F).heat(0.90F).soft(0.02F);
        boil = Mizu.claws(claws * 3, 0.010F).lit(0.35F);
    }

    /** 波の面の一点。u=尾 0 → 裾 1 */
    private static void section(FxDraw.Node o, Edge e, float u) {
        float q = Mth.clamp(u, 0, 1) * (CURL.length - 1);
        int i = Math.min(CURL.length - 2, (int) q);
        float t = q - i, c = e.curl;
        float z = Mth.lerp(c, Mth.lerp(t, WALL[i][0], WALL[i + 1][0]), Mth.lerp(t, CURL[i][0], CURL[i + 1][0])) * e.high;
        float y = Mth.lerp(c, Mth.lerp(t, WALL[i][1], WALL[i + 1][1]), Mth.lerp(t, CURL[i][1], CURL[i + 1][1])) * e.high;
        // 背は裾へ向かって扇に開き、うねる。筋が縦縞にならない
        float side = 0;
        if (u < TOP) {
            float b = 1 - u / TOP;
            z *= Mth.lerp(b, 1, e.tail);
            side = e.high * (e.fan * b * (float) Math.sqrt(b) + 0.10F * Mth.sin(b * 8 + e.fan * 9) * b);
        }
        o.set(e.x + e.fx * z - e.fz * side, e.y + y + e.lift * (1 - CoreCurve.smooth(u / TOP)), e.z + e.fz * z + e.fx * side);
    }

    /** 波頭の先（at からのずれ）。飛沫を出す所 */
    Vec3 lip(Line line, float v) {
        Edge e = new Edge();
        line.at(v, e);
        FxDraw.Node o = new FxDraw.Node();
        section(o, e, TIP - 0.05F);
        return new Vec3(o.x, o.y, o.z);
    }

    /** @param er 崩れ 0..1 */
    void draw(FxDraw d, Vec3 at, Line line, float a, float er) {
        for (int j = 0; j <= cols; j++) line.at(j / (float) cols, edges[j]);
        FxDraw.Cloth skin = (u, v, o) -> section(o, edges[Math.round(v * cols)], u);
        // 胴。空洞の奥が一番暗く、波頭へ向かって光を透かす
        d.at(at).cloth(glass.erode(er), 30, cols, (u, v, o) -> {
            skin.at(u, v, o);
            float back = CoreCurve.smooth(u / TOP), in = CoreCurve.smooth((u - TIP) / (HOLLOW - TIP)), q = (u - TOP + 0.13F) / 0.07F;
            o.heat = u < TIP ? 0.62F + 0.55F * back - 0.40F * (float) Math.exp(-q * q) : Mth.lerp(in, 1.25F, 0.40F) + 0.42F * CoreCurve.smooth((u - HOLLOW) / (1 - HOLLOW));
        });
        // 白い筋。波頭で濃く、背と空洞を細く走り、途中で切れる
        d.at(at).cloth(vein, 30, cols, (u, v, o) -> {
            skin.at(u, v, o);
            Edge e = edges[Math.round(v * cols)];
            float out = u < TOP ? 0 : 0.035F;
            o.x += e.fx * out;
            o.z += e.fz * out;
            o.y += u < TOP ? 0.035F : 0;
            float away = CoreCurve.smooth(Math.abs(u - TOP - 0.06F) / 0.26F), back = u < TOP ? CoreCurve.smooth((TOP - u) / (0.75F * TOP)) : 0;
            float near = Mth.lerp(away, 0.32F, 0.70F) + 0.24F * back + (0.16F + 0.14F * back) * Mth.sin(u * (25 + 14 * back) + v * cols * 0.9F - a * 0.12F) * Mth.sin(v * cols * 1.7F + 1.3F + u * 6);
            // 輪の波は四方を囲むので、縦の筋が揃うと編み籠に見える。前の面の筋も千切る
            if (closed && u >= TOP) near += 0.16F + 0.20F * Mth.sin(u * 31 + v * cols * 0.45F + a * 0.10F) * Mth.sin(v * cols * 0.8F + u * 9);
            o.erode = Mth.lerp(er, Mth.clamp(near, 0, 1), 1);
        });
        // 垂れて掴みかかる大きな爪、その内に細かい爪、波頭の上に跳ねる爪
        for (int k = 0; k < 3; k++) {
            int n = k;
            FxStyle s = k == 0 ? hang : k == 1 ? hang2 : crown;
            float size = k == 0 ? 0.46F : k == 1 ? 0.26F : 0.24F;
            d.at(at).cloth(s.erode(er), cols * 2, 5, (u, v, o) -> {
                Edge e = edges[Math.round(u * cols)];
                if (Math.round(u * cols * 2) % 2 == 1) {
                    // 爪は細かく割る。間の点は両隣の中ほど
                    Edge b = edges[Math.min(cols, Math.round(u * cols * 2) / 2)], c = edges[Math.min(cols, Math.round(u * cols * 2) / 2 + 1)];
                    mid(b, c);
                    e = between;
                }
                section(o, e, n == 0 ? TIP - 0.035F : n == 1 ? TIP + 0.02F : TOP + 0.03F);
                float w = size * e.high * (0.86F + 0.14F * Mth.sin(u * cols * 1.3F + a * 0.22F + n * 2));
                float out = n == 2 ? w * (0.15F * v + 0.85F * v * v) : w * (0.62F * v - 0.30F * v * v), up = n == 2 ? w * (1.25F * v - 0.75F * v * v) : w * (0.20F * v - 1.02F * v * v);
                o.x += e.fx * out;
                o.y = Math.max(o.y + up, e.y + 0.05F);
                o.z += e.fz * out;
            });
        }
        // 裾: 地を噛んで前へ沸き返る泡
        for (int k = 0; k < 2; k++) {
            int n = k;
            d.at(at).cloth(boil.erode(Math.max(er, 0.06F)), cols * 2, 4, (u, v, o) -> {
                Edge e = edges[Math.round(u * cols)];
                float w = e.high * (n == 0 ? 0.34F : 0.22F) * (0.8F + 0.35F * Mth.sin(u * cols * 0.9F + a * 0.35F + n * 2.4F));
                section(o, e, 1);
                float out = w * (n == 0 ? 1.5F * v : 0.7F * v) - 0.10F * e.high, up = w * (n == 0 ? 0.9F * v - 0.95F * v * v : 1.7F * v - 0.9F * v * v);
                o.x += e.fx * out;
                o.y = e.y + up + 0.05F;
                o.z += e.fz * out;
            });
        }
    }

    private final Edge between = new Edge();

    private void mid(Edge a, Edge b) {
        Edge o = between;
        o.x = (a.x + b.x) * 0.5F;
        o.y = (a.y + b.y) * 0.5F;
        o.z = (a.z + b.z) * 0.5F;
        o.fx = (a.fx + b.fx) * 0.5F;
        o.fz = (a.fz + b.fz) * 0.5F;
        o.high = (a.high + b.high) * 0.5F;
        o.curl = (a.curl + b.curl) * 0.5F;
        o.lift = (a.lift + b.lift) * 0.5F;
        o.tail = (a.tail + b.tail) * 0.5F;
        o.fan = (a.fan + b.fan) * 0.5F;
    }
}
