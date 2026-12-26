package dev.kiso.ninkai.item;

import dev.kiso.ninkai.item.book.AffinityChoice;
import dev.kiso.ninkai.item.book.FirstJoin;
import dev.kiso.ninkai.item.food.FoodEffects;
import dev.kiso.ninkai.item.loot.NkLoot;
import dev.kiso.ninkai.item.tool.Balls;
import dev.kiso.ninkai.item.tool.SubstitutionTag;
import dev.kiso.ninkai.item.tool.ToolEntities;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** 忍具・防具・素材・巻物 */
public final class ItemInit {
    private ItemInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        NkComponents.TYPES.register(modBus);
        FoodEffects.EFFECTS.register(modBus);
        dev.kiso.ninkai.item.buki.BukiItems.init();
        dev.kiso.ninkai.item.hiden.HidenItems.init(modBus);
        dev.kiso.ninkai.item.gaitou.Gaitou.init(modBus);
        dev.kiso.ninkai.item.soubi.SoubiItems.init(modBus);
        dev.kiso.ninkai.item.souzou.SouzouItems.init(modBus, container);
        NkItems.ITEMS.register(modBus);
        ToolEntities.TYPES.register(modBus);
        NkTabs.TABS.register(modBus);
        NkLoot.FUNCTIONS.register(modBus);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, FirstJoin::joined);
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, AffinityChoice::commands);
        NeoForge.EVENT_BUS.addListener(LivingChangeTargetEvent.class, Balls::targeting);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, LivingIncomingDamageEvent.class, SubstitutionTag::hurt);
    }
}
