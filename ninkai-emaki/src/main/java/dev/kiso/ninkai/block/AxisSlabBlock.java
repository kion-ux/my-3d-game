package dev.kiso.ninkai.block;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** 板の向き(axis=x|z)を持つ半ブロック */
public class AxisSlabBlock extends SlabBlock {
    public AxisSlabBlock(BlockBehaviour.Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(AxisBlock.AXIS, Direction.Axis.Z));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(AxisBlock.AXIS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState old = c.getLevel().getBlockState(c.getClickedPos()), s = super.getStateForPlacement(c);
        return s == null || old.is(this) ? s : s.setValue(AxisBlock.AXIS, c.getHorizontalDirection().getAxis());
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) { return AxisBlock.turn(s, r); }
}
