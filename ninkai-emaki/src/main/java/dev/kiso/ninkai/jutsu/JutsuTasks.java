package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.Ninkai;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * 「n tick後に」「n tickの間毎tick」の予約（サーバー側）。持ち主が死ぬ・消える・別の次元へ移る、またはワールドが閉じると自動で止まる。
 * 普段は {@link JutsuContext#later} と {@link JutsuContext#every} から使う。
 */
public final class JutsuTasks {
    private static final Map<ServerLevel, List<Task>> TASKS = new IdentityHashMap<>();

    private JutsuTasks() {}

    /** 予約1件。{@link #cancel} で止められる */
    public static final class Task {
        @Nullable private final Entity owner;
        private final IntConsumer body;
        private final int interval;
        private int wait;
        private int left;
        private int index;
        private boolean cancelled;
        @Nullable private Runnable onEnd;

        private Task(@Nullable Entity owner, int delay, int interval, int count, IntConsumer body) {
            this.owner = owner;
            this.wait = Math.max(0, delay);
            this.interval = Math.max(1, interval);
            this.left = count;
            this.body = body;
        }

        public void cancel() {
            cancelled = true;
        }

        public boolean done() {
            return cancelled || left <= 0;
        }

        /** 終わった時に必ず1回呼ばれる後始末（最後まで回った時も、途中で止まった時も） */
        public Task onEnd(Runnable r) {
            this.onEnd = r;
            return this;
        }
    }

    /**
     * @param owner    持ち主。null ならワールドが閉じるまで続く（地形の復元など、術者が倒れても続けたい処理）
     * @param delay    最初の実行までのtick（0=このtickの終わり）
     * @param interval 実行の間隔
     * @param count    実行回数
     * @param body     何回目か（0始まり）を受け取る
     */
    public static Task schedule(ServerLevel level, @Nullable Entity owner, int delay, int interval, int count, IntConsumer body) {
        Task t = new Task(owner, delay, interval, count, body);
        TASKS.computeIfAbsent(level, k -> new ArrayList<>()).add(t);
        return t;
    }

    public static void tick(ServerLevel level) {
        List<Task> list = TASKS.get(level);
        if (list == null || list.isEmpty()) return;
        // 実行中に追加された予約は次のtickから数える
        int n = list.size();
        for (int i = 0; i < n; i++) {
            Task t = list.get(i);
            if (t.done()) continue;
            if (t.owner != null && (t.owner.isRemoved() || t.owner.level() != level || t.owner instanceof LivingEntity l && !l.isAlive())) {
                t.cancel();
            } else if (t.wait > 0) {
                t.wait--;
            } else {
                t.wait = t.interval - 1;
                t.left--;
                run(t);
            }
        }
        List<Task> ended = new ArrayList<>();
        list.removeIf(t -> t.done() && ended.add(t));
        ended.forEach(JutsuTasks::end);
    }

    private static void run(Task t) {
        try {
            t.body.accept(t.index++);
        } catch (Exception e) {
            Ninkai.LOG.error("術の予約処理で例外。この予約を止めます", e);
            t.cancel();
        }
    }

    private static void end(Task t) {
        if (t.onEnd == null) return;
        try {
            t.onEnd.run();
        } catch (Exception e) {
            Ninkai.LOG.error("術の予約処理の後始末で例外", e);
        }
    }

    public static void unload(ServerLevel level) {
        List<Task> list = TASKS.remove(level);
        if (list == null) return;
        for (Task t : list) {
            if (!t.done()) t.cancel();
            end(t);
        }
    }

    public static int pending(ServerLevel level) {
        List<Task> list = TASKS.get(level);
        return list == null ? 0 : list.size();
    }
}
