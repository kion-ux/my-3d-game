package dev.kiso.ninkai.item;

import dev.kiso.ninkai.item.food.FoodEffects;
import dev.kiso.ninkai.item.loot.NkLoot;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

/** 忍具・防具・素材・巻物 */
public final class ItemInit {
    private ItemInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        NkComponents.TYPES.register(modBus);
        FoodEffects.EFFECTS.register(modBus);
        NkItems.ITEMS.register(modBus);
        NkTabs.TABS.register(modBus);
        NkLoot.FUNCTIONS.register(modBus);
    }
}
