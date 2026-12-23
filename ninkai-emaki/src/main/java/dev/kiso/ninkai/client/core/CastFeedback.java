package dev.kiso.ninkai.client.core;

import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.NkJutsu;
import dev.kiso.ninkai.net.NoticePayload;
import dev.kiso.ninkai.ninja.Mastery;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/**
 * HUD が描くための出来事の置き場（クライアント専用）。ここは溜めるだけで、描画も音も出さない。
 * 時刻はすべて {@link Util#getMillis()}。経過は {@code Util.getMillis() - x.at()} で求める。
 *
 * <pre>{@code
 * CastFeedback.Failure f = CastFeedback.failure();             // 直近の失敗（1つだけ）
 * if (f != null && f.age() < 1600) draw(f.text(), f.jutsu());
 * CastFeedback.FollowPrompt p = CastFeedback.followPrompt();   // 「左クリック — 砂葬」
 * CastFeedback.LastCast c = CastFeedback.lastCast();           // 画面中央上の術名
 * CastFeedback.Notice n = CastFeedback.pollNotice();           // 習得・レベルアップの幟
 * }</pre>
 */
public final class CastFeedback {
    /** @param text 「チャクラが足りない（40 必要 / 31）」のような完成した1行 */
    public record Failure(CastFail.Reason reason, @Nullable Jutsu jutsu, Component text, long at) {
        public long age() { return Util.getMillis() - at; }
    }

    /** @param followUp 追撃技として出したなら、その表示名の言語キー */
    public record LastCast(Jutsu jutsu, boolean manual, @Nullable String followUp, long at) {
        public long age() { return Util.getMillis() - at; }
        public MutableComponent title() { return followUp != null ? Component.translatable(followUp) : jutsu.displayName(); }
    }

    /** @param opensIn 受付開始までのtick（0なら受付中） @param left 残りtick @param total 受付の全長 */
    public record FollowPrompt(Jutsu jutsu, String langKey, int opensIn, int left, int total) {
        public boolean ready() { return opensIn <= 0 && left > 0; }
        public float fraction(float partial) { return Math.max(0F, Math.min(1F, (left - partial) / Math.max(1, total))); }
    }

    /** @param value 種類ごとの数値（新レベル、熟練度、評判の増減…） */
    public record Notice(NoticePayload.Kind kind, Component title, Component detail, @Nullable Jutsu jutsu, int value, long at) {
        public long age() { return Util.getMillis() - at; }
    }

    private static final class Window {
        final Jutsu jutsu;
        final String key;
        final int total;
        int delay, left;

        Window(Jutsu jutsu, String key, int delay, int window) {
            this.jutsu = jutsu;
            this.key = key;
            this.delay = delay;
            this.left = this.total = window;
        }
    }

    @Nullable private static Failure failure;
    @Nullable private static LastCast last;
    private static final Deque<Window> WINDOWS = new ArrayDeque<>();
    private static final Deque<Notice> NOTICES = new ArrayDeque<>();
    private static final List<Consumer<Failure>> ON_FAIL = new CopyOnWriteArrayList<>();
    private static final List<Consumer<LastCast>> ON_CAST = new CopyOnWriteArrayList<>();
    private static final List<Consumer<Notice>> ON_NOTICE = new CopyOnWriteArrayList<>();

    private CastFeedback() {}

    // ---------------------------------------------------------------- 読む側（HUD）

    @Nullable public static Failure failure() { return failure; }

    @Nullable public static LastCast lastCast() { return last; }

    /** いま出すべき追撃の案内。受付開始前のものも opensIn つきで返すので、予告として薄く出せる */
    @Nullable
    public static FollowPrompt followPrompt() {
        Window w = readyWindow();
        if (w == null) w = WINDOWS.peekLast();
        return w == null ? null : new FollowPrompt(w.jutsu, w.key, w.delay, w.left, w.total);
    }

    /** 未表示の知らせを古い順に1つ取り出す。無ければ null */
    @Nullable public static Notice pollNotice() { return NOTICES.poll(); }

    /** 音や揺れなど、起きた瞬間に一度だけ何かしたい時 */
    public static void onFailure(Consumer<Failure> c) { ON_FAIL.add(c); }
    public static void onCast(Consumer<LastCast> c) { ON_CAST.add(c); }
    public static void onNotice(Consumer<Notice> c) { ON_NOTICE.add(c); }

    // ---------------------------------------------------------------- 書く側（コア）

    public static void fail(CastFail f) {
        failure = new Failure(f.reason(), f.jutsu() == null ? null : NkJutsu.REGISTRY.get(f.jutsu()), f.message(), Util.getMillis());
        ON_FAIL.forEach(c -> c.accept(failure));
    }

    static void cast(Jutsu j, boolean manual, @Nullable String followUp) {
        last = new LastCast(j, manual, followUp, Util.getMillis());
        // 出せたのなら、前の失敗の文はもう要らない
        failure = null;
        ON_CAST.forEach(c -> c.accept(last));
    }

    static void follow(Jutsu j, String key, int delay, int window) {
        WINDOWS.removeIf(w -> w.jutsu == j);
        if (window > 0) WINDOWS.addLast(new Window(j, key, delay, window));
    }

    @Nullable
    private static Window readyWindow() {
        Window best = null;
        for (Window w : WINDOWS) if (w.delay <= 0) best = w;
        return best;
    }

    static boolean followReady() {
        return readyWindow() != null;
    }

    @Nullable
    static String followKey() {
        Window w = readyWindow();
        return w == null ? null : w.key;
    }

    /** 受付中の追撃を1つ使う（連打で二重に送らない） */
    static boolean useFollow() {
        Window w = readyWindow();
        if (w == null) return false;
        WINDOWS.remove(w);
        cast(w.jutsu, false, w.key);
        return true;
    }

    public static void notice(NoticePayload p) {
        Jutsu j = switch (p.kind()) {
            case LEARNED, MASTERY, FIRST_USE -> NkJutsu.REGISTRY.get(ResourceLocation.parse(p.id()));
            default -> null;
        };
        String key = "notice.ninkai." + p.kind().name().toLowerCase(java.util.Locale.ROOT);
        Component name = j == null ? Component.empty() : j.fullName();
        Notice n = switch (p.kind()) {
            case LEVEL_UP -> notice(p, Component.translatable(key), Component.translatable(key + ".detail", p.a(), p.b()), null, p.b());
            case TITLE -> notice(p, Component.translatable(key), Component.translatable("title.ninkai." + p.id()), null, p.b());
            case LEARNED -> notice(p, Component.translatable(key), name, j, 0);
            case MASTERY -> notice(p, Component.translatable(key, Mastery.values()[Math.clamp(p.a(), 0, 3)].displayName()), name, j, p.b());
            case FIRST_USE -> notice(p, Component.translatable(key), Component.translatable(key + ".detail", name, p.a()), j, p.a());
            case REPUTATION -> notice(p, Component.translatable("faction.ninkai." + p.id()),
                Component.translatable(p.a() >= 0 ? key + ".up" : key + ".down", Math.abs(p.a()), p.b()), null, p.a());
        };
        if (NOTICES.size() >= 16) NOTICES.poll();
        NOTICES.add(n);
        ON_NOTICE.forEach(c -> c.accept(n));
    }

    private static Notice notice(NoticePayload p, Component title, Component detail, @Nullable Jutsu j, int value) {
        return new Notice(p.kind(), title, detail, j, value, Util.getMillis());
    }

    static void tick() {
        WINDOWS.removeIf(w -> {
            if (w.delay > 0) w.delay--;
            else w.left--;
            return w.left <= 0;
        });
    }

    static void clearFollows() {
        WINDOWS.clear();
    }

    static void reset() {
        failure = null;
        last = null;
        WINDOWS.clear();
        NOTICES.clear();
    }
}
