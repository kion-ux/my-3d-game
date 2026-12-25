package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.core.event.JutsuStatsEvent;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** 灯した勾玉と指貫の効き目。持ち物の中身は本人の両サイドで同じなので、先読みと本番が食い違わない */
public final class Charms {
    /** 即印の指貫を灯した時、印のすべてが過ぎるまで */
    private static final float FLASH = 3F;

    private Charms() {}

    private static boolean carries(Player p, Item item) {
        Inventory inv = p.getInventory();
        for (int i = 0, n = inv.getContainerSize(); i < n; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item) && CharmItem.on(s)) return true;
        }
        return false;
    }

    /** 無尽の勾玉: 気もスタミナも減らず、待ち時間も無い */
    public static boolean endless(Player p) {
        return carries(p, SouzouItems.MAGATAMA.get());
    }

    /** 1印あたりのtick。指貫を灯していれば、印の数によらず全部で3tick */
    public static float signTicks(LivingEntity who, Jutsu j, float usual) {
        return who instanceof Player p && !j.signs().isEmpty() && carries(p, SouzouItems.YUBINUKI.get()) ? Math.min(usual, FLASH / j.signs().size()) : usual;
    }

    static void stats(JutsuStatsEvent e) {
        if (!(e.caster instanceof Player p) || !endless(p)) return;
        e.cost = e.upkeep = e.cooldown = 0F;
    }

    static void tick(PlayerTickEvent.Post e) {
        Player p = e.getEntity();
        if (!endless(p)) return;
        NinjaData d = NinjaData.of(p);
        if (d.chakra < d.maxChakra()) NinjaLogic.addChakra(p, d.maxChakra());
        if (d.stamina < d.maxStamina()) NinjaLogic.addStamina(p, d.maxStamina());
        if (p instanceof ServerPlayer sp && !d.cooldownUntil.isEmpty()) NinjaLogic.resetCooldowns(sp);
    }
}
