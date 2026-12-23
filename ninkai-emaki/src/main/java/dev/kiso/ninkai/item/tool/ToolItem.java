package dev.kiso.ninkai.item.tool;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/** 構えて使う忍具の土台。忍モード中の右クリックでも、術ではなくこの道具が動く */
public class ToolItem extends Item {
    public ToolItem(Properties p) {
        super(p);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity who) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
