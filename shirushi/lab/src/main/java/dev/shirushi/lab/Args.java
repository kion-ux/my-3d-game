package dev.shirushi.lab;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** --名前 値 形式の引数。 */
final class Args {
    final List<String> rest = new ArrayList<>();
    private final Map<String, String> m = new HashMap<>();

    Args(String[] a, int from) {
        for (int i = from; i < a.length; i++) {
            if (a[i].startsWith("--")) {
                String k = a[i].substring(2);
                if (i + 1 < a.length && !a[i + 1].startsWith("--")) m.put(k, a[++i]); else m.put(k, "true");
            } else rest.add(a[i]);
        }
    }

    boolean has(String k) { return m.containsKey(k); }

    String str(String k, String d) { return m.getOrDefault(k, d); }

    float num(String k, float d) { return m.containsKey(k) ? Float.parseFloat(m.get(k)) : d; }

    int integer(String k, int d) { return m.containsKey(k) ? Integer.parseInt(m.get(k)) : d; }

    float[] list(String k, String d) {
        String s = str(k, d);
        if (s == null) return null;
        if (s.contains("..")) { // 開始..終了/枚数
            String[] p = s.split("\\.\\.|/");
            float a = Float.parseFloat(p[0]), b = Float.parseFloat(p[1]);
            int n = p.length > 2 ? Integer.parseInt(p[2]) : 8;
            float[] f = new float[n];
            for (int i = 0; i < n; i++) f[i] = n == 1 ? a : a + (b - a) * i / (n - 1);
            return f;
        }
        String[] p = s.split(",");
        float[] f = new float[p.length];
        for (int i = 0; i < f.length; i++) f[i] = Float.parseFloat(p[i]);
        return f;
    }
}
