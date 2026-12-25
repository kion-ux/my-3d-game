package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/** 創造専用の秘具。札「秘具(創造)」にだけ並び、作り方も落とし主も無い。ID は変えない */
public final class SouzouItems {
    /** 万術の大絵巻 */
    public static final DeferredItem<GreatScrollItem> EMAKI = item("banjutsu_no_emaki", GreatScrollItem::new);
    /** 昇格の印籠 */
    public static final DeferredItem<InrouItem> INROU = item("shoukaku_no_inrou", InrouItem::new);
    /** 無尽の勾玉 */
    public static final DeferredItem<CharmItem> MAGATAMA = item("mujin_no_magatama", q -> new CharmItem(q, "magatama", "magatama_tomosu"));
    /** 即印の指貫 */
    public static final DeferredItem<CharmItem> YUBINUKI = item("sokuin_no_yubinuki", q -> new CharmItem(q, "yubinuki", "yubinuki_hajiku"));
    /** 稽古場の巻 */
    public static final DeferredItem<KeikobaItem> KEIKOBA = item("keikoba_no_maki", KeikobaItem::new);
    /** 刻転の砂時計 */
    public static final DeferredItem<SunadokeiItem> SUNADOKEI = item("kokuten_no_sunadokei", SunadokeiItem::new);
    /** 活殺の鈴 */
    public static final DeferredItem<SuzuItem> SUZU = item("kassatsu_no_suzu", SuzuItem::new);
    /** 白紙還しの刷毛 */
    public static final DeferredItem<HakeItem> HAKE = item("hakushi_gaeri", HakeItem::new);
    /** 敵寄せの笛 */
    public static final DeferredItem<FueItem> FUE = item("tekiyose_no_fue", FueItem::new);

    private SouzouItems() {}

    private static <T extends Item> DeferredItem<T> item(String id, Function<Item.Properties, T> factory) {
        DeferredItem<T> i = NkItems.ITEMS.registerItem(id, factory, new Item.Properties().rarity(Rarity.EPIC));
        NkTabs.SOUZOU.add(i::toStack);
        return i;
    }

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SouzouConfig.SPEC, "ninkai/souzou-server.toml");
        KeikoEntities.register(modBus);
        modBus.addListener(RegisterPayloadHandlersEvent.class, SouzouNet::register);
        NeoForge.EVENT_BUS.addListener(dev.kiso.ninkai.core.event.JutsuStatsEvent.class, Charms::stats);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Charms::tick);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            GreatRite.tick();
            SunadokeiItem.tick(e.getServer());
            InrouItem.tick();
            SuzuItem.tick();
            FueItem.tick(e.getServer());
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                GreatRite.left(p);
                Keikoba.left(p);
            }
            SouzouNet.forget(e.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
            GreatRite.clear();
            InrouItem.clear();
            Keikoba.reset();
            SunadokeiItem.reset();
            SuzuItem.reset();
            FueItem.reset();
            SouzouNet.clear();
        });
    }
}
