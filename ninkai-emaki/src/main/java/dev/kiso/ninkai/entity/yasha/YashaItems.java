package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.entity.yasha.shino.Amayami;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.melee.MeleeMove;
import dev.kiso.ninkai.combat.melee.MeleeStyle;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.item.buki.Buki;
import dev.kiso.ninkai.item.buki.BukiStyles;
import dev.kiso.ninkai.item.soubi.Mei;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.registries.DeferredItem;

/** 七忍夜叉が残していく得物。一振りごとに、戦いの中で見た技をひとつ持つ */
public final class YashaItems {
    /** 篠突の長刀「雨止み」 */
    public static final DeferredItem<Buki> AMAYAMI = weapon("amayami", 9, 1.5, 0.35, () -> YashaItems.AMAYAMI_STYLE);

    /** 七星の果たし状 */
    public static final DeferredItem<HatashijouItem> HATASHIJOU = letter();

    static final MeleeStyle AMAYAMI_STYLE = MeleeStyles.register(MeleeStyle.of("amayami").priority(20).item(AMAYAMI).like(BukiStyles.KATANA).edge("item_r:5,31").whoosh("buki.swing_katana").color(0xDCEFF6)
        .charged(MeleeMove.charged("sword_tame", Hit.Style.SLASH).power(2.1).reach(5.4).arc(110).step(1.0).track(9).crowd(1).knockback(0.15).launch(0.05).stamina(9).whoosh("yasha.shino.nuku"))
        .hooks(new Amayami()).build());

    private YashaItems() {}

    private static DeferredItem<Buki> weapon(String id, double damage, double speed, double reach, Supplier<MeleeStyle> style) {
        ItemAttributeModifiers.Builder a = ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (reach > 0) a.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(NkId.of("buki_reach"), reach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        DeferredItem<Buki> i = NkItems.ITEMS.registerItem(id, p -> new Buki(Mei.MEITOU, p, style, Buki.Place.HIP, Buki.Draw.BLADE, true, true) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> out, TooltipFlag flag) {
                out.add(Component.translatable("item.ninkai.buki.waza", Component.translatable(getDescriptionId() + ".waza").withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.DARK_GRAY));
            }
        }, new Item.Properties().attributes(a.build()).rarity(Rarity.EPIC).fireResistant());
        NkTabs.TOOLS.add(i::toStack);
        return i;
    }

    private static DeferredItem<HatashijouItem> letter() {
        DeferredItem<HatashijouItem> i = NkItems.ITEMS.registerItem("hatashijou", HatashijouItem::new, new Item.Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
        NkTabs.TOOLS.add(() -> HatashijouItem.of(Hoshi.DONROU));
        return i;
    }

    static void init() {}
}
