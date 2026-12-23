package dev.kiso.ninkai.item.tool;

import java.util.function.Consumer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** 共通側の忍具から、クライアントの見た目・画面へ渡す差し込み口。専用サーバーでは何もしない */
public final class ToolHooks {
    @FunctionalInterface
    public interface Thrown {
        void at(LivingEntity who, InteractionHand hand, int ticks);
    }

    private static Thrown thrown = (who, hand, ticks) -> {};
    private static Consumer<Player> book = p -> {};

    private ToolHooks() {}

    public static void onThrown(Thrown t) {
        thrown = t;
    }

    /** 忍の書を開く画面 */
    public static void onBook(Consumer<Player> open) {
        book = open;
    }

    /** 投げる動きに入った。手の物は ticks 後に離れる */
    static void thrown(LivingEntity who, InteractionHand hand, int ticks) {
        if (who.level().isClientSide) thrown.at(who, hand, ticks);
    }

    public static void openBook(Player p) {
        if (p.level().isClientSide) book.accept(p);
    }
}
