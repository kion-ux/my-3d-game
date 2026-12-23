package dev.kiso.ninkai.item.book;

import dev.kiso.ninkai.item.tool.ToolHooks;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 忍の書。画面は {@link ToolHooks#onBook} に渡された物を開く */
public final class BookItem extends Item {
    public BookItem(Properties p) {
        super(p);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ToolHooks.openBook(p);
        if (!level.isClientSide) NkSounds.play(p, "item.scroll_open", 0.6F, 1.25F);
        return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand), level.isClientSide);
    }
}
