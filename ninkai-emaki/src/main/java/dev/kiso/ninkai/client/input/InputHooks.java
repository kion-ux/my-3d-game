package dev.kiso.ninkai.client.input;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.player.LocalPlayer;

/** 入力担当と、画面・忍具などの他分野をつなぐ差し込み口。クライアント初期化時に1回だけ設定する。 */
public final class InputHooks {
    private static Runnable book = () -> {};
    private static Runnable list = () -> {};
    private static final List<Predicate<LocalPlayer>> USE_ITEM = new ArrayList<>();

    private InputHooks() {}

    /** H: 忍の書を開く */
    public static void onBook(Runnable open) {
        book = open;
    }

    /** Tab: 忍術絵巻を開く */
    public static void onList(Runnable open) {
        list = open;
    }

    /** true を返す間、忍モード中の右クリックは術ではなく手に持った物を使う（例: 投げる忍具・兵糧丸） */
    public static void useItemWhen(Predicate<LocalPlayer> condition) {
        USE_ITEM.add(condition);
    }

    public static void openBook() {
        book.run();
    }

    static void openList() {
        list.run();
    }

    static boolean wantsItem(LocalPlayer p) {
        for (Predicate<LocalPlayer> c : USE_ITEM) if (c.test(p)) return true;
        return false;
    }
}
