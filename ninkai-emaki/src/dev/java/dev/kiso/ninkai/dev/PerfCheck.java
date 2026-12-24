package dev.kiso.ninkai.dev;

import dev.kiso.ninkai.client.fx.FxDebug;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 術ごとの描画の重さ。{@code call …PerfCheck#start} のあと {@code call …BetaCheck#castAll 名前 60} を流し、終わったら {@code call …PerfCheck#report}。
 * 描く量（四角形・粒子・描画回数）はどの PC でも同じ値になる。ms はこの機械での目安。
 */
public final class PerfCheck {
    private static final Map<String, double[]> PEAK = new LinkedHashMap<>();
    private static final Map<String, double[]> SUM = new LinkedHashMap<>();
    private static boolean on, hooked;
    private static long last;
    private static String lastId;

    private PerfCheck() {}

    public static void start() {
        PEAK.clear();
        SUM.clear();
        on = true;
        if (hooked) return;
        hooked = true;
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> {
            String id = BetaCheck.current();
            long now = System.nanoTime(), took = now - last;
            boolean same = id != null && id.equals(lastId);
            last = now;
            lastId = id;
            if (!on || id == null) return;
            double[] v = FxDebug.load(), m = PEAK.computeIfAbsent(id, k -> new double[v.length]), t = SUM.computeIfAbsent(id, k -> new double[v.length + 3]);
            for (int i = 0; i < v.length; i++) {
                m[i] = Math.max(m[i], v[i]);
                t[i] += v[i];
            }
            t[v.length + 2]++;
            if (same) {
                t[v.length] += took / 1e6;
                t[v.length + 1]++;
            }
        });
    }

    public static void report() {
        on = false;
        PEAK.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue()[3], a.getValue()[3])).forEach(e -> {
            double[] m = e.getValue(), t = SUM.get(e.getKey());
            double n = t[t.length - 1];
            NinkaiDev.log(String.format(Locale.ROOT, "PERF %-28s 四角形 %6.0f(平均%6.0f) 粒子 %5.0f 部品 %3.0f 破片 %3.0f 歪み %2.0f 灯り %2.0f 描画 %3.0f 集める 平均%.2fms 描く 平均%.2fms 一枚 %.0fms (%d枚)",
                e.getKey(), m[3], t[3] / n, m[0], m[1], m[2], m[4], m[5], m[6], t[7] / n, t[8] / n, t[9] / Math.max(1, t[10]), (int) n));
        });
    }
}
