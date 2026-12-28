package dev.kiso.ninkai.entity.yasha.kenkai;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** 運筆。天から降る大筆が、地に書く字の画と筆順。点は 0〜100 の升で、左上が (0,0)。{@code tools/yasha/kotodama.py --java} が出した物 */
public final class Unpitsu {
    /** 一画。kind は払い（l r）・止め（h v）・跳ね抜き（n）・点（d） */
    public record Kaku(char kind, float[] x, float[] y, float length) {
        /** 画の上の点。u=0..1 */
        public float[] at(float u) {
            float want = Math.max(0, Math.min(1, u)) * length;
            for (int i = 1; i < x.length; i++) {
                float dx = x[i] - x[i - 1], dy = y[i] - y[i - 1], l = (float) Math.sqrt(dx * dx + dy * dy);
                if (want <= l || i == x.length - 1) {
                    float k = l < 0.001F ? 0 : Math.min(1, want / l);
                    return new float[] {x[i - 1] + dx * k, y[i - 1] + dy * k};
                }
                want -= l;
            }
            return new float[] {x[0], y[0]};
        }
    }

    private static final java.util.Map<Character, List<Kaku>> JI = new java.util.HashMap<>();

    static {
        put('一', "h 7,52 94,48");
        put('二', "h 21,25 80,23", "h 6,81 95,79");
        put('三', "h 15,15 86,14", "h 23,50 78,49", "h 5,88 96,87");
        put('十', "h 7,46 94,44", "n 50,5 50,98");
        put('川', "l 22,11 22,56 7,94", "v 50,15 50,80", "n 83,7 83,97");
        put('口', "v 19,21 21,84", "v 19,22 82,21 79,83", "h 22,80 79,80");
        put('田', "v 13,15 14,89", "v 13,16 88,15 87,88", "v 50,17 50,85", "h 15,51 86,51", "h 15,86 86,86");
        put('大', "h 7,36 94,34", "l 50,5 46,52 7,95", "r 51,38 64,66 97,94");
        put('山', "v 50,8 50,85", "v 13,40 14,87 87,86", "v 87,38 87,89");
    }

    private Unpitsu() {}

    private static void put(char ji, String... strokes) {
        List<Kaku> l = new ArrayList<>();
        for (String s : strokes) {
            String[] w = s.split(" ");
            float[] x = new float[w.length - 1], y = new float[w.length - 1];
            float len = 0;
            for (int i = 0; i < x.length; i++) {
                String[] q = w[i + 1].split(",");
                x[i] = Float.parseFloat(q[0]);
                y[i] = Float.parseFloat(q[1]);
                if (i > 0) len += (float) Math.sqrt((x[i] - x[i - 1]) * (x[i] - x[i - 1]) + (y[i] - y[i - 1]) * (y[i] - y[i - 1]));
            }
            l.add(new Kaku(w[0].charAt(0), x, y, len));
        }
        JI.put(ji, List.copyOf(l));
    }

    public static List<Kaku> of(char ji) {
        return JI.getOrDefault(ji, List.of());
    }

    /** 升の点を地へ。o=字の中心 up=字の上の向き（読む者から見て奥） size=一辺（ブロック） */
    public static Vec3 on(Vec3 o, Vec3 up, double size, float x, float y) {
        double r = (x - 50) / 100.0 * size, u = (50 - y) / 100.0 * size;
        return new Vec3(o.x - up.z * r + up.x * u, o.y, o.z + up.x * r + up.z * u);
    }
}
