package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;

/** 財布。拾った銭は手を煩わせずに懐へ入る。しゃがんでいる間だけ、賽銭や人に渡すための「物」として拾える */
final class Purse {
    private Purse() {}

    private static int worth(ItemStack s) {
        return s.is(NkItems.MON.get()) ? s.getCount() : s.is(NkItems.ZENISASHI.get()) ? s.getCount() * 100 : 0;
    }

    static void pickup(ItemEntityPickupEvent.Pre e) {
        ItemEntity item = e.getItemEntity();
        int n = worth(item.getItem());
        if (n <= 0 || !MiseConfig.PURSE.get() || !(e.getPlayer() instanceof ServerPlayer p) || p.isSecondaryUseActive() || p.isSpectator()) return;
        if (item.hasPickUpDelay() || item.getTarget() != null && !item.getTarget().equals(p.getUUID())) return;
        e.setCanPickup(TriState.FALSE);
        p.take(item, item.getItem().getCount());
        item.discard();
        NinjaLogic.addMon(p, n);
        NkSounds.play(p, n >= 40 ? "mise.zeni_dossari" : "mise.zeni_hirou", 0.55F, 0.94F + p.getRandom().nextFloat() * 0.12F);
    }

    /** 店に入る時、持ち物の中の銭も財布へまとめる */
    static void sweep(ServerPlayer p) {
        Inventory inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            int w = worth(inv.getItem(i));
            if (w <= 0) continue;
            n += w;
            inv.setItem(i, ItemStack.EMPTY);
        }
        if (n == 0) return;
        NinjaLogic.addMon(p, n);
        NkSounds.play(p, "mise.zeni_dossari", 0.6F, 1F);
    }
}
