package dev.kiso.ninkai.item.hiden;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.jutsu.hiden.hiryuu.Touryuumon;
import dev.kiso.ninkai.jutsu.hiden.hiryuu.YariStyle;
import dev.kiso.ninkai.jutsu.hiden.sumi.FudeStyle;
import dev.kiso.ninkai.jutsu.hiden.sumi.SumiSuberi;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 秘伝の流派の得物と装束 */
public final class HidenItems {
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Ninkai.MOD_ID);

    /** 見た目は自作の模型だけ（バニラの防具の絵は使わない） */
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> KUBIMAKI = MATERIALS.register("kubimaki", () -> new ArmorMaterial(
        Map.of(ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 2, ArmorItem.Type.LEGGINGS, 2, ArmorItem.Type.BOOTS, 2, ArmorItem.Type.BODY, 2),
        18, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(NkItems.KINUITO.get()), List.of(), 0F, 0F));

    /** 大筆。墨染流の得物 */
    public static final DeferredItem<OofudeItem> OOFUDE = NkItems.ITEMS.registerItem("oofude", OofudeItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE)
        .attributes(ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 7, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -3.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build()));
    /** 緋龍槍。緋龍流の得物 */
    public static final DeferredItem<HiryuusouItem> HIRYUUSOU = NkItems.ITEMS.registerItem("hiryuusou", HiryuusouItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE)
        .attributes(ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 7, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.8, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build()));
    /** 墨の首巻。黒地に朱の縁 */
    public static final DeferredItem<ArmorItem> SUMI_NO_KUBIMAKI = NkItems.ITEMS.registerItem("sumi_no_kubimaki", p -> new ArmorItem(KUBIMAKI, ArmorItem.Type.HELMET, p),
        new Item.Properties().durability(ArmorItem.Type.HELMET.getDurability(18)).rarity(Rarity.UNCOMMON));

    private HidenItems() {}

    public static void init(IEventBus modBus) {
        MATERIALS.register(modBus);
        NkTabs.TOOLS.add(() -> OofudeItem.full(OOFUDE.get()));
        NkTabs.WEAR.add(SUMI_NO_KUBIMAKI::toStack);
        NkTabs.TOOLS.add(HIRYUUSOU::toStack);
        FudeStyle.init();
        YariStyle.init();
        SumiSuberi.init(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, HidenBack::tick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Touryuumon::tick);
    }
}
