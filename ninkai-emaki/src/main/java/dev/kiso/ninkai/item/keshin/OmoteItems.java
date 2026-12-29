package dev.kiso.ninkai.item.keshin;

import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.keshin.Keshin;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;

/** 化身の面。系統ごとに1つと、名無の白面 */
public final class OmoteItems {
    public static final Map<Keshin, DeferredItem<OmoteItem>> ALL = new EnumMap<>(Keshin.class);

    static {
        wear("omote_hiougi", Keshin.HIOUGI);
        wear("omote_mio", Keshin.MIO);
        wear("omote_chihaya", Keshin.CHIHAYA);
        wear("omote_toonari", Keshin.TOONARI);
        wear("omote_iwato", Keshin.IWATO);
        wear("omote_hokushin", Keshin.HOKUSHIN);
    }

    private static void wear(String id, Keshin k) {
        ALL.put(k, NkItems.ITEMS.registerItem(id, p -> new OmoteItem(k, p), new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
    }

    private OmoteItems() {}

    public static void init(IEventBus modBus) {
        for (DeferredItem<OmoteItem> i : ALL.values()) NkTabs.WEAR.add(i::toStack);
    }
}
