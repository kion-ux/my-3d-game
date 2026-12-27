package dev.kiso.ninkai.item.soubi;

import com.mojang.serialization.Codec;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 装備の品の登録。防具四式・面と笠・属性の羽織・銘のある得物 */
public final class SoubiItems {
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Ninkai.MOD_ID);

    private static final Holder<ArmorMaterial> SHINOBI = material("shinobi", 1, 2, 3, 1, 16, "soubi.kiru.nuno", 0F, 0F, () -> Ingredient.of(NkItems.AIZOME.get())),
        KUSARI = material("kusari", 2, 4, 5, 2, 13, "soubi.kiru.kusari", 0F, 0F, () -> Ingredient.of(Items.IRON_INGOT, Items.CHAIN)),
        KUROGANE = material("kurogane", 3, 6, 7, 3, 11, "soubi.kiru.yoroi", 1F, 0F, () -> Ingredient.of(NkItems.TAMAHAGANE.get())),
        JOUNIN = material("jounin", 3, 6, 8, 3, 18, "soubi.kiru.jinbaori", 2.5F, 0F, () -> Ingredient.of(NkItems.KIKOU.get()));

    /** 防具ひとつ。名は模型の名と同じ */
    public record Piece(String id, SoubiSet set, ArmorItem.Type type, DeferredItem<SoubiItem> item) {}

    public static final List<Piece> ARMOR = new ArrayList<>();

    public static final DeferredItem<SoubiItem> SHINOBI_HOOD = armor("shinobi_hood", SoubiSet.SHINOBI, SHINOBI, ArmorItem.Type.HELMET, 9, Rarity.COMMON),
        SHINOBI_TOP = armor("shinobi_top", SoubiSet.SHINOBI, SHINOBI, ArmorItem.Type.CHESTPLATE, 9, Rarity.COMMON),
        SHINOBI_HAKAMA = armor("shinobi_hakama", SoubiSet.SHINOBI, SHINOBI, ArmorItem.Type.LEGGINGS, 9, Rarity.COMMON),
        SHINOBI_TABI = armor("shinobi_tabi", SoubiSet.SHINOBI, SHINOBI, ArmorItem.Type.BOOTS, 9, Rarity.COMMON),
        KUSARI_HOOD = armor("kusari_hood", SoubiSet.KUSARI, KUSARI, ArmorItem.Type.HELMET, 18, Rarity.COMMON),
        KUSARI_TOP = armor("kusari_top", SoubiSet.KUSARI, KUSARI, ArmorItem.Type.CHESTPLATE, 18, Rarity.COMMON),
        KUSARI_HAKAMA = armor("kusari_hakama", SoubiSet.KUSARI, KUSARI, ArmorItem.Type.LEGGINGS, 18, Rarity.COMMON),
        KUSARI_TABI = armor("kusari_tabi", SoubiSet.KUSARI, KUSARI, ArmorItem.Type.BOOTS, 18, Rarity.COMMON),
        KUROGANE_KABUTO = armor("kurogane_kabuto", SoubiSet.KUROGANE, KUROGANE, ArmorItem.Type.HELMET, 28, Rarity.UNCOMMON),
        KUROGANE_DOUMARU = armor("kurogane_doumaru", SoubiSet.KUROGANE, KUROGANE, ArmorItem.Type.CHESTPLATE, 28, Rarity.UNCOMMON),
        KUROGANE_HAIDATE = armor("kurogane_haidate", SoubiSet.KUROGANE, KUROGANE, ArmorItem.Type.LEGGINGS, 28, Rarity.UNCOMMON),
        KUROGANE_SUNEATE = armor("kurogane_suneate", SoubiSet.KUROGANE, KUROGANE, ArmorItem.Type.BOOTS, 28, Rarity.UNCOMMON),
        JOUNIN_HACHIGANE = armor("jounin_hachigane", SoubiSet.JOUNIN, JOUNIN, ArmorItem.Type.HELMET, 36, Rarity.RARE),
        JOUNIN_JINBAORI = armor("jounin_jinbaori", SoubiSet.JOUNIN, JOUNIN, ArmorItem.Type.CHESTPLATE, 36, Rarity.RARE),
        JOUNIN_HAKAMA = armor("jounin_hakama", SoubiSet.JOUNIN, JOUNIN, ArmorItem.Type.LEGGINGS, 36, Rarity.RARE),
        JOUNIN_TABI = armor("jounin_tabi", SoubiSet.JOUNIN, JOUNIN, ArmorItem.Type.BOOTS, 36, Rarity.RARE);

    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ninkai.MOD_ID);
    /** 面を頭の横へ上げてあるか */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> SIDE =
        COMPONENTS.registerComponentType("men_side", b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /** 面と笠。名は模型の名と同じ */
    public static final List<DeferredItem<KaburiItem>> KABURI = new ArrayList<>();

    public static final DeferredItem<KaburiItem> KITSUNE_MEN = wear("kitsune_men", KaburiItem.Style.MEN, Rarity.UNCOMMON),
        ONI_MEN = wear("oni_men", KaburiItem.Style.MEN, Rarity.UNCOMMON),
        TENGU_MEN = wear("tengu_men", KaburiItem.Style.MEN, Rarity.UNCOMMON),
        OKINA_MEN = wear("okina_men", KaburiItem.Style.MEN, Rarity.UNCOMMON),
        HYOTTOKO_MEN = wear("hyottoko_men", KaburiItem.Style.MEN, Rarity.UNCOMMON),
        KARASU_MEN = wear("karasu_men", KaburiItem.Style.MEN, Rarity.UNCOMMON),
        AMIGASA = wear("amigasa", KaburiItem.Style.KASA, Rarity.COMMON),
        SANDOGASA = wear("sandogasa", KaburiItem.Style.KASA, Rarity.COMMON),
        YAMAOKA_ZUKIN = wear("yamaoka_zukin", KaburiItem.Style.KASA, Rarity.COMMON),
        HACHIGANE = wear("hachigane", KaburiItem.Style.HACHI, Rarity.COMMON);

    /** 属性の羽織。並びは配る番号なので変えない */
    private static final List<DeferredItem<HaoriItem>> HAORI = new ArrayList<>();
    private static List<HaoriItem> haori = List.of();

    static {
        cloak("haori_homura", "homura");
        cloak("haori_mio", "mio");
        cloak("haori_hayate", "hayate");
        cloak("haori_ikazuchi", "ikazuchi");
        cloak("haori_iwao", "iwao");
    }

    private SoubiItems() {}

    public static List<HaoriItem> haori() {
        if (haori.isEmpty()) haori = HAORI.stream().map(DeferredItem::get).toList();
        return haori;
    }

    private static void cloak(String id, String element) {
        DeferredItem<HaoriItem> i = NkItems.ITEMS.registerItem(id, p -> new HaoriItem(element, p), new Item.Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());
        HAORI.add(i);
        NkTabs.WEAR.add(i::toStack);
    }

    private static DeferredItem<KaburiItem> wear(String id, KaburiItem.Style style, Rarity rarity) {
        DeferredItem<KaburiItem> i = NkItems.ITEMS.registerItem(id, p -> new KaburiItem(style, p), new Item.Properties().stacksTo(1).rarity(rarity));
        KABURI.add(i);
        NkTabs.WEAR.add(i::toStack);
        return i;
    }

    /** 素材。絵の層は持たない（立体の模型が代わりに描く）。値は 頭 胴 脚 足 の守り */
    private static DeferredHolder<ArmorMaterial, ArmorMaterial> material(String id, int head, int legs, int chest, int feet, int enchant, String sound, float tough, float steady, Supplier<Ingredient> repair) {
        return MATERIALS.register(id, () -> {
            EnumMap<ArmorItem.Type, Integer> d = new EnumMap<>(ArmorItem.Type.class);
            d.put(ArmorItem.Type.HELMET, head);
            d.put(ArmorItem.Type.CHESTPLATE, chest);
            d.put(ArmorItem.Type.LEGGINGS, legs);
            d.put(ArmorItem.Type.BOOTS, feet);
            d.put(ArmorItem.Type.BODY, chest);
            return new ArmorMaterial(d, enchant, Holder.direct(NkSounds.of(sound)), repair, List.of(), tough, steady);
        });
    }

    private static DeferredItem<SoubiItem> armor(String id, SoubiSet set, Holder<ArmorMaterial> material, ArmorItem.Type type, int wear, Rarity rarity) {
        DeferredItem<SoubiItem> i = NkItems.ITEMS.registerItem(id, p -> new SoubiItem(set, material, type, p), new Item.Properties().durability(type.getDurability(wear)).rarity(rarity));
        ARMOR.add(new Piece(id, set, type, i));
        NkTabs.WEAR.add(i::toStack);
        return i;
    }

    public static void init(IEventBus modBus) {
        MATERIALS.register(modBus);
        COMPONENTS.register(modBus);
        SoubiEffects.init();
        Kaburi.init(modBus);
        KaburiEffects.init();
        Haori.init(modBus);
        Mei.init();
    }
}
