package dev.kiso.ninkai.item.hiden;

import dev.kiso.ninkai.jutsu.hiden.HidenStyle;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 秘伝の得物を持っていて、手にしていない人は背に負う。他人の荷物は見えないので、サーバーが {@link NinjaStatus#back} に書いて配る */
final class HidenBack {
    private HidenBack() {}

    static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || (p.tickCount + p.getId()) % 5 != 0) return;
        ResourceLocation back = null;
        int ink = 0;
        if (!p.isSpectator()) {
            Inventory inv = p.getInventory();
            search:
            for (int i = 0; i < inv.items.size(); i++) {
                ItemStack s = inv.items.get(i);
                if (s.isEmpty() || i == inv.selected) continue;
                for (HidenStyle st : HidenStyle.values()) {
                    if (!st.is(s)) continue;
                    if (st.is(p.getMainHandItem()) || st.is(p.getOffhandItem())) continue;
                    back = st.weapon;
                    ink = OofudeItem.ink(s);
                    break search;
                }
            }
        }
        NinjaStatus st = NinjaStatus.of(p);
        if (Objects.equals(st.back, back) && st.backInk == ink) return;
        st.back = back;
        st.backInk = ink;
        NinjaLogic.syncStatus(p);
    }
}
