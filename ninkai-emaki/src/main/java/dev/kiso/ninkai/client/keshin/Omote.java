package dev.kiso.ninkai.client.keshin;

import com.mojang.logging.LogUtils;
import dev.kiso.ninkai.keshin.Keshin;
import dev.kiso.ninkai.util.NkId;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 化身の面（彫刻）。表の彫り・裏の木地・縁の厚み。左右に割れて離れることもできる */
final class Omote {
    /** 面の絵は上 3/4 が表、下 1/4 が裏 */
    private static final float FRONT = 0.75F;
    private static final Omote NONE = new Omote(2, 2, new float[12]);
    private static final Map<Keshin, Omote> ALL = new EnumMap<>(Keshin.class);
    private final int cols, rows;
    private final float[] p, n;

    private Omote(int cols, int rows, float[] p) {
        this.cols = cols;
        this.rows = rows;
        this.p = p;
        n = new float[p.length];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int a = (r * cols + Math.max(0, c - 1)) * 3, b = (r * cols + Math.min(cols - 1, c + 1)) * 3, d = (Math.max(0, r - 1) * cols + c) * 3, e = (Math.min(rows - 1, r + 1) * cols + c) * 3, o = (r * cols + c) * 3;
                float ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2], vx = p[e] - p[d], vy = p[e + 1] - p[d + 1], vz = p[e + 2] - p[d + 2];
                float x = vy * uz - vz * uy, y = vz * ux - vx * uz, z = vx * uy - vy * ux, l = Mth.invSqrt(x * x + y * y + z * z + 1.0E-9F);
                n[o] = x * l;
                n[o + 1] = y * l;
                n[o + 2] = z * l;
            }
        }
    }

    static Omote of(Keshin k) {
        return ALL.computeIfAbsent(k, q -> {
            try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(Minecraft.getInstance().getResourceManager().open(NkId.of("keshin/" + q.id + ".men"))))) {
                int c = in.readShort(), r = in.readShort();
                float[] v = new float[c * r * 3];
                for (int i = 0; i < v.length; i++) v[i] = in.readShort() / 4096F;
                return new Omote(c, r, v);
            } catch (IOException e) {
                LogUtils.getLogger().error("ninkai: 化身の面 {} を読めません", q.id, e);
                return NONE;
            }
        });
    }

    static void reload() {
        ALL.clear();
    }

    /** 面を描く。m は面の座標（x=左 y=上 z=前、顔の幅の半分が1）からカメラ相対へ。step=2 で遠目用に粗くする */
    void draw(Nui.Fude f, Matrix4f m, int step) {
        half(f, m, step, 0, cols - 1);
    }

    /** 縦に割れた片方だけを描く。left=面の左（x が正の側） */
    void half(Nui.Fude f, Matrix4f m, int step, boolean left) {
        int mid = (cols - 1) / 2 / step * step;
        if (left) half(f, m, step, mid, cols - 1);
        else half(f, m, step, 0, mid);
    }

    private void half(Nui.Fude f, Matrix4f m, int step, int from, int to) {
        if (f.gone()) return;
        Vector3f a = new Vector3f(), b = new Vector3f();
        for (int r = 0; r < rows - 1; r += step) {
            int r1 = Math.min(rows - 1, r + step);
            for (int c = from; c < to; c += step) {
                int c1 = Math.min(to, c + step);
                front(f, m, a, b, c, r);
                front(f, m, a, b, c, r1);
                front(f, m, a, b, c1, r1);
                front(f, m, a, b, c1, r);
                back(f, m, a, b, c, r);
                back(f, m, a, b, c1, r);
                back(f, m, a, b, c1, r1);
                back(f, m, a, b, c, r1);
            }
            wall(f, m, a, b, from, r, from, r1);
            wall(f, m, a, b, to, r1, to, r);
        }
        for (int c = from; c < to; c += step) {
            int c1 = Math.min(to, c + step);
            wall(f, m, a, b, c1, 0, c, 0);
            wall(f, m, a, b, c, rows - 1, c1, rows - 1);
        }
    }

    private void front(Nui.Fude f, Matrix4f m, Vector3f a, Vector3f b, int c, int r) {
        int o = (r * cols + c) * 3;
        m.transformPosition(p[o], p[o + 1], p[o + 2], a);
        m.transformDirection(n[o], n[o + 1], n[o + 2], b).normalize();
        f.v(a.x, a.y, a.z, c / (cols - 1F), r / (rows - 1F) * FRONT, b.x, b.y, b.z);
    }

    /** 裏は彫りをなぞらず、なだらかにえぐってある。縁の厚みは指二本ほど */
    private void inside(int c, int r, Vector3f a) {
        int o = (r * cols + c) * 3;
        float x = p[o], y = p[o + 1], s = c / (cols - 1F) * 2 - 1, v = r / (rows - 1F) * 2 - 1;
        float deep = 0.36F * Mth.cos(s * 1.466F) * (1 - 0.50F * v * v * v * v) - 0.07F;
        a.set(x * 0.965F, y * 0.97F, Math.min(p[o + 2] - 0.06F, deep));
    }

    private void back(Nui.Fude f, Matrix4f m, Vector3f a, Vector3f b, int c, int r) {
        inside(c, r, a);
        b.set(a.x * 0.9F, a.y * 0.55F, -0.8F);
        m.transformPosition(a);
        m.transformDirection(b).normalize();
        f.v(a.x, a.y, a.z, c / (cols - 1F), FRONT + 0.004F + r / (rows - 1F) * (1 - FRONT - 0.008F), b.x, b.y, b.z);
    }

    private void wall(Nui.Fude f, Matrix4f m, Vector3f a, Vector3f b, int c0, int r0, int c1, int r1) {
        float nx = (r1 - r0) * 0F + Math.signum(c0 + c1 - cols + 1F) * (c0 == c1 ? 1 : 0), ny = r0 == r1 ? (r0 == 0 ? 1 : -1) : 0;
        for (int i = 0; i < 4; i++) {
            int c = i < 2 ? c0 : c1, r = i < 2 ? r0 : r1, o = (r * cols + c) * 3;
            if (i == 1 || i == 2) inside(c, r, a);
            else a.set(p[o], p[o + 1], p[o + 2]);
            m.transformPosition(a);
            m.transformDirection(b.set(nx, ny, 0.1F)).normalize();
            f.v(a.x, a.y, a.z, 0.02F + 0.96F * (c + r) / (cols + rows), FRONT + (i == 1 || i == 2 ? 0.02F : 0.05F), b.x, b.y, b.z);
        }
    }
}
