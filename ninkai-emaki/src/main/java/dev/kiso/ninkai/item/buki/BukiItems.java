package dev.kiso.ninkai.item.buki;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.clash.Mokujin;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 刀と武器10種（docs/WORLD.md §5）。
 * <p>強さの目安: 玉鋼だけの物は鉄とダイヤの間、気鋼を使う物はダイヤ並み。毎秒の威力はどれも 9.5〜12 に収め、違いは間合い・範囲・手数・一発の重さで出す。
 */
public final class BukiItems {
    /** 玉鋼 */
    public static final Tier TAMAHAGANE = new SimpleTier(BlockTags.INCORRECT_FOR_IRON_TOOL, 720, 7F, 0F, 16, () -> Ingredient.of(NkItems.TAMAHAGANE.get()));
    /** 気鋼。付与の通りがよい */
    public static final Tier KIKOU = new SimpleTier(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1320, 8F, 0F, 20, () -> Ingredient.of(NkItems.KIKOU.get()));
    private static final ResourceLocation REACH = ResourceLocation.fromNamespaceAndPath(Ninkai.MOD_ID, "buki_reach");
    public static final List<DeferredItem<Buki>> ALL = new ArrayList<>();

    public static final DeferredItem<Buki> NINJATOU = weapon("ninjatou", TAMAHAGANE, 6, 1.8, 0, () -> BukiStyles.NINJATOU, Buki.Place.BACK, Buki.Draw.BLADE, true, true);
    public static final DeferredItem<Buki> KODACHI = weapon("kodachi", TAMAHAGANE, 5, 2.1, 0, () -> BukiStyles.KODACHI, Buki.Place.WAIST, Buki.Draw.BLADE, true, true);
    public static final DeferredItem<Buki> KATANA = weapon("katana", KIKOU, 7.5, 1.6, 0, () -> BukiStyles.KATANA, Buki.Place.HIP, Buki.Draw.BLADE, true, true);
    public static final DeferredItem<Buki> OODACHI = weapon("oodachi", KIKOU, 11, 0.95, 0.5, () -> BukiStyles.OODACHI, Buki.Place.BACK, Buki.Draw.HEAVY, true, true);
    public static final DeferredItem<Buki> NAGINATA = weapon("naginata", KIKOU, 8.5, 1.25, 1.0, () -> BukiStyles.NAGINATA, Buki.Place.BACK, Buki.Draw.POLE, false, true);
    public static final DeferredItem<Buki> ROKUSHAKU = weapon("rokushaku", TAMAHAGANE, 5.5, 1.75, 0.75, () -> BukiStyles.ROKUSHAKU, Buki.Place.BACK, Buki.Draw.POLE, false, false);
    public static final DeferredItem<Buki> KUSARIGAMA = weapon("kusarigama", TAMAHAGANE, 6, 1.6, 0, () -> BukiStyles.KUSARIGAMA, Buki.Place.SIDE, Buki.Draw.CHAIN, false, true);
    public static final DeferredItem<Buki> TEKKOUKAGI = weapon("tekkoukagi", TAMAHAGANE, 4.5, 2.3, 0, () -> BukiStyles.TEKKOUKAGI, Buki.Place.WAIST, Buki.Draw.CLAW, false, false);
    public static final DeferredItem<Buki> KANASAIBOU = weapon("kanasaibou", KIKOU, 12, 0.8, 0.25, () -> BukiStyles.KANASAIBOU, Buki.Place.BACK, Buki.Draw.HEAVY, false, false);
    public static final DeferredItem<Buki> TESSEN = weapon("tessen", TAMAHAGANE, 5, 2.0, 0, () -> BukiStyles.TESSEN, Buki.Place.OBI, Buki.Draw.FAN, false, false);

    private BukiItems() {}

    /** @param damage 素手の1を含む攻撃力 */
    private static DeferredItem<Buki> weapon(String id, Tier tier, double damage, double speed, double reach, Supplier<MeleeStyle> style, Buki.Place place, Buki.Draw draw, boolean scabbard, boolean sweeps) {
        ItemAttributeModifiers.Builder a = ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (reach > 0) a.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(REACH, reach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        DeferredItem<Buki> i = NkItems.ITEMS.registerItem(id, p -> new Buki(tier, p, style, place, draw, scabbard, sweeps), new Item.Properties().attributes(a.build()));
        NkTabs.TOOLS.add(i::toStack);
        ALL.add(i);
        return i;
    }

    public static void init() {
        BukiStyles.init();
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, BukiCarry::tick);
        // 武器を手にした右クリックは、木人の札ではなく武器の一手になる。札を替えるのは素手か、しゃがんで
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, e -> {
            if (!(e.getTarget() instanceof Mokujin) || !(e.getItemStack().getItem() instanceof Buki) || e.getEntity().isShiftKeyDown()) return;
            e.setCancellationResult(InteractionResult.PASS);
            e.setCanceled(true);
        });
    }
}
