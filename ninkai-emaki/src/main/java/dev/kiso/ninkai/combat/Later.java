package dev.kiso.ninkai.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.IntPredicate;
import net.minecraft.server.level.ServerLevel;

/**
 * 「n tick 後に」「n tick の間毎tick」をその場で書くための小さな予約表（サーバー側・保存しない）。
 * 術の時間差演出はこれか {@code combat.entity} の実体で作る。
 */
public final class Later {
    private static final class Task {
        long at;
        int runs;
        IntPredicate body;
    }

    private static final Map<ServerLevel, List<Task>> TASKS = WorldLeftovers.track(new WeakHashMap<>());

    private Later() {}

    /** delay tick 後に1回。0 なら次の世界tickの終わり */
    public static void run(ServerLevel level, int delay, Runnable body) {
        repeat(level, delay, i -> {
            body.run();
            return false;
        });
    }

    /** delay 後から count 回、interval おきに呼ぶ。引数は 0 始まりの回数 */
    public static void times(ServerLevel level, int delay, int interval, int count, java.util.function.IntConsumer body) {
        for (int i = 0; i < count; i++) {
            int n = i;
            run(level, delay + i * interval, () -> body.accept(n));
        }
    }

    /** true を返す間、毎tick呼び続ける */
    public static void repeat(ServerLevel level, int delay, IntPredicate body) {
        Task t = new Task();
        t.at = level.getGameTime() + Math.max(0, delay);
        t.body = body;
        TASKS.computeIfAbsent(level, k -> new ArrayList<>()).add(t);
    }

    static void tick(ServerLevel level) {
        List<Task> list = TASKS.get(level);
        if (list == null || list.isEmpty()) return;
        long now = level.getGameTime();
        // 実行中に新しい予約が増えるので、最初の件数だけを走査する
        int n = list.size();
        for (int i = 0; i < n; i++) {
            Task t = list.get(i);
            if (t.at > now) continue;
            boolean again;
            try {
                again = t.body.test(t.runs++);
            } catch (RuntimeException e) {
                dev.kiso.ninkai.Ninkai.LOG.error("ninkai: 予約処理で例外", e);
                again = false;
            }
            if (!again) t.body = null;
        }
        list.removeIf(t -> t.body == null);
    }

    static void clear(ServerLevel level) {
        TASKS.remove(level);
    }
}
