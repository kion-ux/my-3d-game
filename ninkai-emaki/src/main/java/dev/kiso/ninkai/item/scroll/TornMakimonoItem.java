package dev.kiso.ninkai.item.scroll;

import dev.kiso.ninkai.jutsu.JutsuRank;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 破れた巻物。同じ等級を三枚継げば、その等級の巻物が一本よみがえる */
public final class TornMakimonoItem extends Item {
    public static final int NEEDED = 3;

    public TornMakimonoItem(Properties p) {
        super(p);
    }

    @Override
    public Component getName(ItemStack stack) {
        JutsuRank r = JutsuScrolls.rank(stack);
        return Component.translatable("item.ninkai.yabure_makimono.of", Component.translatable("rank.ninkai." + r.getSerializedName())).withColor(r.color);
    }
}
