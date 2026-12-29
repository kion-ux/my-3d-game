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
    public static final DeferredItem<Buki> AMAYAMI = weapon("amayami", 9, 1.5, 0.35, Buki.Place.HIP, Buki.Draw.BLADE, () -> YashaItems.AMAYAMI_STYLE);

    /** 大鐘坊の大槌「百八」 */
    public static final DeferredItem<Buki> HYAKUHACHI = weapon("hyakuhachi", 14, 0.95, 0.25, Buki.Place.BACK, Buki.Draw.HEAVY, () -> YashaItems.HYAKUHACHI_STYLE);

    /** 繰音の糸の手甲「十指」 */
    public static final DeferredItem<Buki> JUSSHI = weapon("jusshi", 5.5, 2.2, 0.75, Buki.Place.WAIST, Buki.Draw.CLAW, () -> YashaItems.JUSSHI_STYLE);
    /** 硯海の身の丈の大筆「硯海」 */
    public static final DeferredItem<Buki> KENKAI = weapon("kenkai", 12, 1.05, 0.75, Buki.Place.BACK, Buki.Draw.HEAVY, () -> YashaItems.KENKAI_STYLE);
    /** 宵花火の玉緒の手筒「宵花火」 */
    public static final DeferredItem<Buki> YOIHANABI = weapon("yoihanabi", 12, 1.0, 0.5, Buki.Place.BACK, Buki.Draw.HEAVY, () -> YashaItems.YOIHANABI_STYLE);
    /** 笈の鉄心の七つの得物「七つ道具」 */
    public static final DeferredItem<Buki> NANATSUDOUGU = weapon("nanatsudougu", 11, 1.15, 1.0, Buki.Place.BACK, Buki.Draw.HEAVY, () -> YashaItems.NANATSUDOUGU_STYLE);
    /** 名無の忍刀「名無し」 */
    public static final DeferredItem<Buki> NANASHI = weapon("nanashi", 10, 1.75, 0.5, Buki.Place.WAIST, Buki.Draw.BLADE, () -> YashaItems.NANASHI_STYLE);
    /** 七星の果たし状 */
    public static final DeferredItem<HatashijouItem> HATASHIJOU = letter();

    static final MeleeStyle AMAYAMI_STYLE = MeleeStyles.register(MeleeStyle.of("amayami").priority(20).item(AMAYAMI).like(BukiStyles.KATANA).edge("item_r:5,31").whoosh("buki.swing_katana").color(0xDCEFF6)
        .charged(MeleeMove.charged("sword_tame", Hit.Style.SLASH).power(2.1).reach(5.4).arc(110).step(1.0).track(9).crowd(1).knockback(0.15).launch(0.05).stamina(9).whoosh("yasha.shino.nuku"))
        .hooks(new Amayami()).build());
    static final MeleeStyle HYAKUHACHI_STYLE = MeleeStyles.register(MeleeStyle.of("hyakuhachi").priority(20).item(HYAKUHACHI).like(MeleeStyles.HEAVY).edge("item_r:16,24").whoosh("buki.swing_kanabou").sound("buki.hit_kanabou").color(0xE8D2A0)
        .timing(new MeleeStyle.Timing(9, 14, 18, 27))
        .charged(MeleeMove.charged("oomono_tame", Hit.Style.HEAVY).power(2.4).reach(4.4).arc(80).step(0.8).track(6).crowd(1).knockback(1.2).launch(0.4).stamina(11).whoosh("yasha.dai.katsugu"))
        .hooks(new dev.kiso.ninkai.entity.yasha.daishou.Hyakuhachi()).build());
    static final MeleeStyle JUSSHI_STYLE = MeleeStyles.register(MeleeStyle.of("jusshi").priority(20).item(JUSSHI).like(BukiStyles.TEKKOUKAGI).edge("hand_r").whoosh("yasha.kuri.furu").sound("buki.hit_kagi").color(0xF0A89A)
        .charged(MeleeMove.charged("jusshi_tame", Hit.Style.SLASH).power(1.2).reach(4.6).arc(120).step(0).track(8).crowd(1).knockback(0.05).launch(0.1).stamina(10).whoosh("yasha.kuri.hajiku"))
        .hooks(new dev.kiso.ninkai.entity.yasha.kurine.Jusshi()).build());
    static final MeleeStyle KENKAI_STYLE = MeleeStyles.register(MeleeStyle.of("kenkai").priority(20).item(KENKAI).timing(MeleeStyle.Timing.HEAVY)
        .ground(fude("fude_yoko", 0.9, 8).arc(130).step(0.26).knockback(0.10), fude("fude_hane", 1.0, 7).arc(100).step(0.22).knockback(0.05).launch(0.24), fude("fude_tate", 1.15, 8).arc(70).step(0.28).knockback(0.10).quake(2),
            MeleeMove.finish("fude_harai", Hit.Style.HEAVY).power(1.8).reach(4.6).arc(140).step(0.40).track(5.5).crowd(1).knockback(0.9).launch(0.22).stamina(7).timing(11, 0, 0))
        .air(MeleeMove.air("fude_air_1", Hit.Style.SLASH).power(0.95).reach(4.1).arc(100).track(6).crowd(0.8).launch(0.18).timing(4, 0, 0), MeleeMove.air("fude_air_2", Hit.Style.SLASH).power(1.1).reach(4.1).arc(90).track(6).crowd(0.8).timing(8, 0, 0))
        .slam(MeleeMove.slam("fude_air_3").power(1.9).reach(4.2).arc(80).track(6).crowd(0.9).timing(6, 0, 0))
        .launcher(MeleeMove.launcher("kick_launch").power(1.2).reach(3.2).arc(65).step(0.30).track(4.5).crowd(0.6))
        .sprint(MeleeMove.sprint("fude_dash", Hit.Style.SLASH).power(1.4).reach(4.6).arc(110).step(1.2).track(8).crowd(1).knockback(0.8).launch(0.15))
        .charged(MeleeMove.charged("fude_tame", Hit.Style.HEAVY).power(1.6).reach(4.6).arc(120).step(0.5).track(6).crowd(1).knockback(0.4).launch(0.1).stamina(10))
        .edge("item_r:16,30").color(0x26242C).dust(0x3A3742).whoosh("yasha.ken.furu").sound("hiden.oofude.hit").flourish("fude_draw", "fude_rest")
        .hooks(new dev.kiso.ninkai.entity.yasha.kenkai.Kotodama()).build());
    static final MeleeStyle YOIHANABI_STYLE = MeleeStyles.register(MeleeStyle.of("yoihanabi").priority(20).item(YOIHANABI).like(MeleeStyles.HEAVY).edge("item_r:16,28").whoosh("yasha.tama.furu").sound("buki.hit_kanabou").color(0xFFC46A)
        .charged(MeleeMove.charged("tedutsu_tame", Hit.Style.HEAVY).power(0.6).reach(3.0).arc(70).step(0).track(0).crowd(1).knockback(0.2).stamina(12).timing(5, 0, 0).whoosh("yasha.tama.tedu"))
        .hooks(new dev.kiso.ninkai.entity.yasha.tamao.Tedutsu()).build());
    static final MeleeStyle NANATSUDOUGU_STYLE = MeleeStyles.register(MeleeStyle.of("nanatsudougu").priority(20).item(NANATSUDOUGU).like(MeleeStyles.SPEAR).edge("item_r:18,34").whoosh("yasha.tetsu.furu").color(0xDCE6F4)
        .timing(new MeleeStyle.Timing(7, 11, 16, 24))
        .ground(MeleeMove.strike("yari_2", Hit.Style.SLASH).power(1.0).reach(5.2).arc(120).step(0.28).track(6.5).crowd(1).knockback(0.10),
            MeleeMove.strike("oomono_2", Hit.Style.HEAVY).power(1.3).reach(4.6).arc(110).step(0.34).track(6).crowd(1).knockback(0.20).stamina(4).edge("item_r:16,27").whoosh("yasha.tetsu.furu_omo"),
            MeleeMove.strike("yari_1", Hit.Style.LIGHT).power(1.15).reach(5.6).arc(30).step(0.46).track(7.5).crowd(0.5).knockback(0.05).whoosh("yasha.tetsu.tsuki"),
            MeleeMove.strike("kusari_3", Hit.Style.LIGHT).power(0.9).reach(6.6).arc(130).step(0.10).track(6).crowd(1).knockback(0).edge("hand_l").whoosh("yasha.tetsu.kusari_furu"),
            MeleeMove.strike("yari_f1", Hit.Style.LIGHT).power(1.1).reach(5.2).arc(46).step(0.80).track(7.5).crowd(1).knockback(0.4).stamina(4).whoosh("yasha.tetsu.osu"),
            MeleeMove.finish("oomono_3", Hit.Style.HEAVY).power(2.8).reach(4.8).arc(85).step(0.60).track(6.5).crowd(1).knockback(1.3).launch(0.42).stamina(7.5).quake(4).edge("item_r:14,32").whoosh("yasha.tetsu.furu_omo"))
        .air(MeleeMove.air("kusari_air1", Hit.Style.SLASH).power(1.0).reach(3.8).arc(90).track(6).crowd(0.7).edge("item_r:4,14"), MeleeMove.air("yari_air2", Hit.Style.SLASH).power(1.2).reach(4.8).arc(180).track(6.5).crowd(1))
        .slam(MeleeMove.slam("oomono_slam").power(2.3).reach(4.6).arc(85).track(6).crowd(0.9).quake(3.6).edge("item_r:16,27").whoosh("yasha.tetsu.furu_omo"))
        .launcher(MeleeMove.launcher("yari_age").power(1.35).reach(4.6).arc(60).step(0.34).track(6).crowd(0.6).whoosh("yasha.tetsu.furu"))
        .sprint(MeleeMove.sprint("yari_dash", Hit.Style.LIGHT).power(1.9).reach(5.0).arc(60).step(1.25).track(8.5).crowd(1).knockback(0.6).launch(0.2).through(2.4).whoosh("yasha.tetsu.tsuki"))
        .charged(MeleeMove.charged("nanatsu_tame", Hit.Style.LIGHT).power(0.5).reach(2.2).arc(50).step(0).track(0).crowd(1).knockback(0.2).stamina(11).timing(4, 0, 0).whoosh("yasha.tetsu.hanatsu"))
        .hooks(new dev.kiso.ninkai.entity.yasha.tetsu.Nanatsu()).build());
    static final MeleeStyle NANASHI_STYLE = MeleeStyles.register(MeleeStyle.of("nanashi").priority(20).item(NANASHI).like(BukiStyles.NINJATOU).edge("item_r:4,17").whoosh("yasha.nana.furu").color(0xDCE6FF)
        .timing(new MeleeStyle.Timing(4, 8, 11, 16))
        .ground(katana("nana_kesa", 1.0, 5).track(7), katana("nana_gyaku", 1.0, 5).track(7), MeleeMove.strike("nana_keri", Hit.Style.HEAVY).power(1.0).reach(3.4).arc(80).step(0.40).track(6).crowd(0.7).knockback(0.35).stamina(3).timing(6, 0, 0),
            katana("nana_mawari", 1.15, 6).arc(200).crowd(1), MeleeMove.finish("nana_otoshi", Hit.Style.SLASH).power(2.2).reach(4.0).arc(80).step(0.60).track(7).crowd(0.8).knockback(0.7).launch(0.30).stamina(6).timing(9, 0, 0))
        .sprint(MeleeMove.sprint("nana_hashiri_a", Hit.Style.SLASH).power(1.7).reach(4.2).arc(110).step(1.5).track(9).crowd(1).knockback(0.4).through(2.6).timing(8, 0, 0))
        .launcher(MeleeMove.launcher("nana_age").power(1.25).reach(3.8).arc(70).step(0.34).track(6).crowd(0.7).timing(6, 0, 0))
        .charged(MeleeMove.charged("nana_tame", Hit.Style.SLASH).power(1.0).reach(3.6).arc(120).step(0.3).track(4).crowd(1).knockback(0.2).stamina(12).timing(5, 0, 0).whoosh("yasha.nana.furu"))
        .hooks(new dev.kiso.ninkai.entity.yasha.nana.Mumei()).build());

    private YashaItems() {}

    private static MeleeMove katana(String anim, double power, int hit) {
        return MeleeMove.strike(anim, Hit.Style.SLASH).power(power).reach(3.8).arc(110).step(0.30).crowd(0.8).knockback(0.08).stamina(2.5).timing(hit, 0, 0);
    }

    private static MeleeMove fude(String anim, double power, int hit) {
        return MeleeMove.strike(anim, Hit.Style.SLASH).power(power).reach(4.4).crowd(1).stamina(3).timing(hit, 0, 0);
    }

    private static DeferredItem<Buki> weapon(String id, double damage, double speed, double reach, Buki.Place place, Buki.Draw draw, Supplier<MeleeStyle> style) {
        ItemAttributeModifiers.Builder a = ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (reach > 0) a.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(NkId.of("buki_reach"), reach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        DeferredItem<Buki> i = NkItems.ITEMS.registerItem(id, p -> new Buki(Mei.MEITOU, p, style, place, draw, draw != Buki.Draw.CLAW, draw != Buki.Draw.CLAW) {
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
        for (Yakusha y : Yakushas.all()) NkTabs.TOOLS.add(() -> HatashijouItem.of(y.star));
        return i;
    }

    static void init() {}
}
