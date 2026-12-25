package dev.kiso.ninkai.item.buki;

import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.anim.NkAnim;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 手元の欄にあって手にしていない刀や武器を、腰と背に差して見せる。持ち替えた時の、抜く・納める音と所作もここ */
final class BukiCarry {
    private static final Map<ServerPlayer, Item> HELD = new WeakHashMap<>();

    private BukiCarry() {}

    static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Item now = p.getMainHandItem().getItem(), old = HELD.put(p, now);
        if (old != null && old != now && p.isAlive() && !p.isSpectator()) swap(p, old, now);
        if (old == now && (p.tickCount + p.getId()) % 5 != 0) return;
        List<ResourceLocation> carry = new ArrayList<>(2);
        if (!p.isSpectator()) {
            int places = 0;
            for (int i = 0; i < Inventory.getSelectionSize(); i++) {
                ItemStack s = p.getInventory().items.get(i);
                if (i == p.getInventory().selected || !(s.getItem() instanceof Buki b) || s.is(now) || (places & 1 << b.place.ordinal()) != 0) continue;
                places |= 1 << b.place.ordinal();
                carry.add(BuiltInRegistries.ITEM.getKey(b));
            }
        }
        NinjaStatus st = NinjaStatus.of(p);
        if (st.carry.equals(carry)) return;
        st.carry = List.copyOf(carry);
        NinjaLogic.syncStatus(p);
    }

    private static void swap(ServerPlayer p, Item old, Item now) {
        // 手から消えただけ（落とした・箱へ入れた）の時は、納める音を立てない
        if (old instanceof Buki b && carries(p, b)) NkSounds.play(p, b.draw.sheath, 0.7F, 1F);
        if (!(now instanceof Buki b)) return;
        NkSounds.play(p, b.draw.sound, 0.85F, 1F);
        MeleeStyle s = b.style();
        // 忍モードでは MeleeWatch が同じ見得を切る
        if (s.draw() != null && !NinjaStatus.of(p).ninjaMode && old != Items.AIR && !Melee.busy(p) && !CombatState.incapacitated(p)) NkAnim.play(p, s.draw());
    }

    private static boolean carries(ServerPlayer p, Buki b) {
        for (int i = 0; i < Inventory.getSelectionSize(); i++) if (p.getInventory().items.get(i).is(b)) return true;
        return false;
    }
}
