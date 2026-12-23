package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 手に持った物で決まる連撃の型。タグにアイテムを足すだけで対応する型になる。 */
public enum WeaponSet {
    /** 素手・手甲。それ以外の物を持っていても、敵が目の前なら蹴りと肘で戦う */
    FISTS,
    /** {@code #ninkai:combat/sword} 刀・剣 */
    SWORD,
    /** {@code #ninkai:combat/kunai} クナイ・短刀 */
    KUNAI,
    /** {@code #ninkai:combat/heavy} 斧・金棒・槌 */
    HEAVY;

    public static final TagKey<Item> SWORD_TAG = tag("sword"), KUNAI_TAG = tag("kunai"), HEAVY_TAG = tag("heavy");

    private static TagKey<Item> tag(String n) {
        return TagKey.create(Registries.ITEM, NkId.of("combat/" + n));
    }

    public static WeaponSet of(ItemStack stack) {
        if (stack.isEmpty()) return FISTS;
        if (stack.is(KUNAI_TAG)) return KUNAI;
        if (stack.is(SWORD_TAG)) return SWORD;
        return stack.is(HEAVY_TAG) ? HEAVY : FISTS;
    }
}
