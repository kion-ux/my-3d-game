package dev.kiso.ninkai.item.scroll;

import dev.kiso.ninkai.item.NkComponents;
import dev.kiso.ninkai.jutsu.Jutsu;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 忍術の巻物。見た目と名前は中の術（等級・系統）で変わる */
public final class MakimonoItem extends Item {
    public MakimonoItem(Properties p) {
        super(p);
    }

    @Override
    public Component getName(ItemStack stack) {
        Jutsu j = JutsuScrolls.jutsu(stack);
        if (j != null) return Component.translatable("item.ninkai.jutsu_makimono.of", j.displayName()).withColor(j.rank().color);
        ResourceLocation id = stack.get(NkComponents.JUTSU);
        return id == null ? super.getName(stack) : Component.translatable("item.ninkai.jutsu_makimono.unreadable");
    }
}
