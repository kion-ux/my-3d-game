package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** 紙の向こうの灯り。松明を使うと灯り(lit)が入り、しゃがんで素手で触ると消えて松明が戻る */
final class Lamp {
    static final BooleanProperty LIT = BlockStateProperties.LIT;

    private Lamp() {}

    static ItemInteractionResult light(ItemStack stack, BlockState s, Level l, BlockPos p, Player player) {
        if (!stack.is(Items.TORCH) || s.getValue(LIT) || !player.mayBuild()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!l.isClientSide) {
            l.setBlock(p, s.setValue(LIT, true), 3);
            stack.consume(1, player);
            l.playSound(null, p, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.5F, 1.3F);
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }

    static InteractionResult snuff(BlockState s, Level l, BlockPos p, Player player) {
        if (!s.getValue(LIT) || !player.isSecondaryUseActive() || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!l.isClientSide) {
            l.setBlock(p, s.setValue(LIT, false), 3);
            if (!player.hasInfiniteMaterials()) {
                player.getInventory().placeItemBackInInventory(new ItemStack(Items.TORCH));
            }
            l.playSound(null, p, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 1F);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
