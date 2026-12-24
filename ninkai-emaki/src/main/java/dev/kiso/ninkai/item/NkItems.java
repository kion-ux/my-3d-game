package dev.kiso.ninkai.item;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.item.book.BookItem;
import dev.kiso.ninkai.item.book.CoinItem;
import dev.kiso.ninkai.item.book.KannoushiItem;
import dev.kiso.ninkai.item.food.FoodEffects;
import dev.kiso.ninkai.item.food.MedicineItem;
import dev.kiso.ninkai.item.food.NinjaFoodItem;
import dev.kiso.ninkai.item.scroll.MakimonoItem;
import dev.kiso.ninkai.item.scroll.TornMakimonoItem;
import dev.kiso.ninkai.item.tool.BallItem;
import dev.kiso.ninkai.item.tool.Balls;
import dev.kiso.ninkai.item.tool.CaltropsItem;
import dev.kiso.ninkai.item.tool.GrappleItem;
import dev.kiso.ninkai.item.tool.PaperBombItem;
import dev.kiso.ninkai.item.tool.ThrowingItem;
import dev.kiso.ninkai.item.tool.ThrownTool;
import dev.kiso.ninkai.item.tool.WindmillItem;
import dev.kiso.ninkai.item.tool.WireItem;
import java.util.function.Function;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 忍具・素材・食べ物・薬・書物の登録。ID は docs/WORLD.md §5。創造タブには登録した順に並ぶ */
public final class NkItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ninkai.MOD_ID);

    // ---------------------------------------------------------------- 忍具
    public static final DeferredItem<Item> KUNAI = tool("kunai", q -> new ThrowingItem(q, ThrownTool.Kind.KUNAI, 3, 5), p().stacksTo(16));
    public static final DeferredItem<Item> SHURIKEN = tool("shuriken", q -> new ThrowingItem(q, ThrownTool.Kind.SHURIKEN, 5, 4), p().stacksTo(64));
    public static final DeferredItem<Item> SENBON = tool("senbon", q -> new ThrowingItem(q, ThrownTool.Kind.SENBON, 7, 4), p().stacksTo(64));
    public static final DeferredItem<Item> OOFUUSHA = tool("oofuusha", WindmillItem::new, p().durability(320).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> BAKUFU = tool("bakufu", PaperBombItem::new, p().stacksTo(16));
    public static final DeferredItem<Item> BAKUFU_KUNAI = tool("bakufu_kunai", q -> new ThrowingItem(q, ThrownTool.Kind.BAKUFU_KUNAI, 1, 14), p().stacksTo(16));
    public static final DeferredItem<Item> KEMURIDAMA = tool("kemuridama", q -> new BallItem(q, "item/kemuridama", Balls::smoke, 30), p().stacksTo(16));
    public static final DeferredItem<Item> HIKARIDAMA = tool("hikaridama", q -> new BallItem(q, "item/hikaridama", Balls::flash, 40), p().stacksTo(16));
    public static final DeferredItem<Item> MAKIBISHI = tool("makibishi", CaltropsItem::new, p().stacksTo(32));
    public static final DeferredItem<Item> KAGINAWA = tool("kaginawa", GrappleItem::new, p().durability(200));
    public static final DeferredItem<Item> KOUSEN = tool("kousen", WireItem::new, p().stacksTo(16));
    public static final DeferredItem<Item> MIGAWARI_FUDA = tool("migawari_fuda", Item::new, p().stacksTo(4).rarity(Rarity.UNCOMMON));

    // ---------------------------------------------------------------- 素材
    public static final DeferredItem<Item> SATETSU = tool("satetsu", Item::new, p());
    public static final DeferredItem<Item> TAMAHAGANE = tool("tamahagane", Item::new, p());
    public static final DeferredItem<Item> KIKOU = tool("kikou", Item::new, p().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> WASHI = tool("washi", Item::new, p());
    public static final DeferredItem<Item> SUMI = tool("sumi", Item::new, p());
    public static final DeferredItem<Item> SHUNIKU = tool("shuniku", Item::new, p());
    public static final DeferredItem<Item> KINZUMI = tool("kinzumi", Item::new, p().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> FUDE = tool("fude", Item::new, p());
    public static final DeferredItem<Item> KINUITO = tool("kinuito", Item::new, p());
    public static final DeferredItem<Item> AIZOME = tool("aizome", Item::new, p());
    public static final DeferredItem<Item> ARANAWA = tool("aranawa", Item::new, p());
    public static final DeferredItem<Item> KOHAKU = tool("kohaku", Item::new, p().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> YOUKAI_NO_AKASHI = tool("youkai_no_akashi", Item::new, p().rarity(Rarity.RARE).fireResistant());

    // ---------------------------------------------------------------- 食べ物
    public static final DeferredItem<NinjaFoodItem> ONIGIRI = tool("onigiri", q -> new NinjaFoodItem(q, FoodEffects::onigiri).bites(2), food(6, 0.8F));
    public static final DeferredItem<NinjaFoodItem> DANGO = tool("dango", q -> new NinjaFoodItem(q, FoodEffects::dango).leaves(() -> Items.STICK).bites(3), food(5, 0.5F));
    public static final DeferredItem<NinjaFoodItem> SOBA = tool("soba", q -> new NinjaFoodItem(q, FoodEffects::soba).leaves(() -> Items.BOWL), food(9, 0.8F).stacksTo(16));
    public static final DeferredItem<NinjaFoodItem> MANJUU = tool("manjuu", q -> new NinjaFoodItem(q, FoodEffects::manjuu), food(5, 0.5F));
    public static final DeferredItem<NinjaFoodItem> SENBEI = tool("senbei", q -> new NinjaFoodItem(q, FoodEffects::senbei).ticks(20), food(3, 0.6F));
    public static final DeferredItem<NinjaFoodItem> ODEN = tool("oden", q -> new NinjaFoodItem(q, FoodEffects::oden).leaves(() -> Items.STICK).bites(3), food(8, 0.7F));
    public static final DeferredItem<NinjaFoodItem> SAKURAMOCHI = tool("sakuramochi", q -> new NinjaFoodItem(q, FoodEffects::sakuramochi), food(5, 0.6F));
    public static final DeferredItem<NinjaFoodItem> MATCHA = tool("matcha", q -> new NinjaFoodItem(q, FoodEffects::matcha).leaves(() -> Items.BOWL).drink(), always(2, 0.6F).stacksTo(16));
    public static final DeferredItem<NinjaFoodItem> AMAZAKE =
        tool("amazake", q -> new NinjaFoodItem(q, FoodEffects::amazake).leaves(() -> Items.GLASS_BOTTLE).drink(), always(3, 0.6F).stacksTo(16));

    // ---------------------------------------------------------------- 薬
    public static final DeferredItem<NinjaFoodItem> HYOUROUGAN =
        tool("hyourougan", q -> new NinjaFoodItem(q, FoodEffects::hyourougan).ticks(12).cooldown(300), always(2, 0.5F).stacksTo(16));
    public static final DeferredItem<MedicineItem> NURIGUSURI = tool("nurigusuri", q -> new MedicineItem(q, MedicineItem.Kind.SALVE), p().stacksTo(16));
    public static final DeferredItem<MedicineItem> KITSUKEGUSURI = tool("kitsukegusuri", q -> new MedicineItem(q, MedicineItem.Kind.SMELLING), p().stacksTo(16));
    public static final DeferredItem<MedicineItem> HOUTAI = tool("houtai", q -> new MedicineItem(q, MedicineItem.Kind.BANDAGE), p().stacksTo(32));

    // ---------------------------------------------------------------- 書物・銭
    public static final DeferredItem<Item> SHINOBI_NO_SHO = scroll("shinobi_no_sho", BookItem::new, p().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> KANNOUSHI = scroll("kannoushi", KannoushiItem::new, p().stacksTo(1).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> NINMUSHO = scroll("ninmusho", Item::new, p().stacksTo(1));
    public static final DeferredItem<Item> SATO_NO_CHIZU = scroll("sato_no_chizu", Item::new, p().stacksTo(1));
    public static final DeferredItem<Item> HAKUSHI_MAKIMONO = scroll("hakushi_makimono", Item::new, p().stacksTo(16));
    public static final DeferredItem<TornMakimonoItem> YABURE_MAKIMONO = ITEMS.registerItem("yabure_makimono", TornMakimonoItem::new, p().stacksTo(16));
    public static final DeferredItem<Item> MON = tool("mon", q -> new CoinItem(q, 1), p());
    public static final DeferredItem<Item> ZENISASHI = tool("zenisashi", q -> new CoinItem(q, 100), p());
    /** 忍術の巻物。中身は {@link NkComponents#JUTSU}。作るのは {@code JutsuScrolls} */
    public static final DeferredItem<MakimonoItem> JUTSU_MAKIMONO = ITEMS.registerItem("jutsu_makimono", MakimonoItem::new, p().stacksTo(1));

    private NkItems() {}

    private static Item.Properties p() {
        return new Item.Properties();
    }

    private static Item.Properties food(int nutrition, float saturation) {
        return p().food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build());
    }

    private static Item.Properties always(int nutrition, float saturation) {
        return p().food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).alwaysEdible().build());
    }

    /** 「忍具」の札に並べる */
    private static <T extends Item> DeferredItem<T> tool(String id, Function<Item.Properties, T> factory, Item.Properties props) {
        DeferredItem<T> i = ITEMS.registerItem(id, factory, props);
        NkTabs.TOOLS.add(i::toStack);
        return i;
    }

    /** 「巻物」の札に並べる */
    private static <T extends Item> DeferredItem<T> scroll(String id, Function<Item.Properties, T> factory, Item.Properties props) {
        DeferredItem<T> i = ITEMS.registerItem(id, factory, props);
        NkTabs.BOOKS.add(i::toStack);
        return i;
    }
}
