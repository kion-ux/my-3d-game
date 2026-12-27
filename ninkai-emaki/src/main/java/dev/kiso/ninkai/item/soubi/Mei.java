package dev.kiso.ninkai.item.soubi;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.item.buki.Buki;
import dev.kiso.ninkai.item.buki.BukiItems;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 銘のある得物五振り。どれも気鋼の武器を鍛え直した物で、使い心地は元の武器のまま、
 * 三手目に系統の軌跡が付き、溜めた一手が銘の技になる（{@link MeiStyles}）。
 */
public final class Mei {
    /** 気鋼より減りにくく、付与の通りもよい */
    public static final Tier MEITOU = new SimpleTier(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1900, 9F, 0F, 22, () -> Ingredient.of(NkItems.KIKOU.get()));
    private static final ResourceLocation REACH = ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "buki_reach");

    public static final DeferredItem<Buki> OKIBI = weapon("okibi", 8.5, 1.6, 0, () -> MeiStyles.OKIBI, Buki.Place.HIP, Buki.Draw.BLADE, true);
    public static final DeferredItem<Buki> WASUREJIO = weapon("wasurejio", 6, 2.1, 0, () -> MeiStyles.WASUREJIO, Buki.Place.WAIST, Buki.Draw.BLADE, true);
    public static final DeferredItem<Buki> NOWAKI = weapon("nowaki", 9.5, 1.25, 0.75, () -> MeiStyles.NOWAKI, Buki.Place.BACK, Buki.Draw.POLE, false);
    public static final DeferredItem<Buki> YUKIOKOSHI = weapon("yukiokoshi", 7.5, 1.8, 0, () -> MeiStyles.YUKIOKOSHI, Buki.Place.BACK, Buki.Draw.BLADE, true);
    public static final DeferredItem<Buki> YAMANEMURI = weapon("yamanemuri", 12.5, 0.95, 0.5, () -> MeiStyles.YAMANEMURI, Buki.Place.BACK, Buki.Draw.HEAVY, true);
    /** 系統の番号（火水風雷土）の順 */
    public static final List<DeferredItem<Buki>> ALL = List.of(OKIBI, WASUREJIO, NOWAKI, YUKIOKOSHI, YAMANEMURI);

    private Mei() {}

    private static DeferredItem<Buki> weapon(String id, double damage, double speed, double reach, Supplier<MeleeStyle> style, Buki.Place place, Buki.Draw draw, boolean scabbard) {
        ItemAttributeModifiers.Builder a = ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (reach > 0) a.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(REACH, reach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        DeferredItem<Buki> i = NkItems.ITEMS.registerItem(id, p -> new Blade(p, style, place, draw, scabbard), new Item.Properties().attributes(a.build()).rarity(Rarity.RARE).fireResistant());
        NkTabs.TOOLS.add(i::toStack);
        // 手の中の模型・腰と背の鞘は、ほかの武器と同じ仕組みが受け持つ
        BukiItems.ALL.add(i);
        return i;
    }

    /** ひとことと使い方は言語ファイルから自動で付くので、ここでは技の名だけを足す */
    private static final class Blade extends Buki {
        Blade(Properties p, Supplier<MeleeStyle> style, Place place, Draw draw, boolean scabbard) {
            super(MEITOU, p, style, place, draw, scabbard, true);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> out, TooltipFlag flag) {
            out.add(Component.translatable("item.ninkai.buki.waza", Component.translatable(getDescriptionId() + ".waza").withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    static void init() {
        MeiStyles.init();
    }
}
