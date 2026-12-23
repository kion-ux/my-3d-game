package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 壁の表側に面を揃えた格子窓。紙の向こうに灯りを入れられる(lit) */
public class WindowBlock extends FacingBlock {
    public WindowBlock(VoxelShape north, BlockBehaviour.Properties p) {
        super(north, false, p);
        registerDefaultState(defaultBlockState().setValue(Lamp.LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(Lamp.LIT);
    }

    @Override
    protected boolean skipRendering(BlockState s, BlockState o, Direction d) {
        return d.getAxis() != s.getValue(FACING).getAxis() && o.is(this) && o.getValue(FACING) == s.getValue(FACING) || super.skipRendering(s, o, d);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Lamp.light(stack, s, l, p, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) { return Lamp.snuff(s, l, p, player); }
}
