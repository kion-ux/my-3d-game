package dev.kiso.ninkai.item.book;

import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.ninja.NinjaLogic;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** 初めて世界に来た者へ、忍の書と感応紙を一度だけ渡す */
public final class FirstJoin {
    private FirstJoin() {}

    public static void joined(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) welcome(p);
    }

    /** 初めてこの世へ来た者へ、書と感応紙を渡す。二度目からは何もしない */
    public static void welcome(ServerPlayer p) {
        if (!NinjaLogic.firstTime(p, "item/welcome", 0)) return;
        for (ItemStack s : new ItemStack[] {NkItems.SHINOBI_NO_SHO.toStack(), NkItems.KANNOUSHI.toStack()}) {
            if (!p.getInventory().add(s)) p.drop(s, false);
        }
        p.sendSystemMessage(Component.translatable("message.ninkai.welcome"));
    }
}
