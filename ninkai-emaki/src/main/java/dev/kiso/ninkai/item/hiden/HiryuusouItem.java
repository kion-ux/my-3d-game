package dev.kiso.ninkai.item.hiden;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 緋龍槍。黒漆の長柄に金の石突、羽のように反った十文字の穂、首に三本の緋の吹き流し。滝を登りきると緋龍流を授かる（登龍門） */
public final class HiryuusouItem extends Item {
    public HiryuusouItem(Properties p) {
        super(p);
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable("item.ninkai.hiryuusou.lore").withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable("item.ninkai.hiryuusou.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
