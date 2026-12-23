package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** 上に同じブロックが続かない時だけ、上端に見切りの横木が出る壁（腰板など）。up=上に続いている */
public class CapBlock extends Block {
    public static final BooleanProperty UP = BlockStateProperties.UP;

    public CapBlock(BlockBehaviour.Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(UP, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(UP); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(UP, c.getLevel().getBlockState(c.getClickedPos().above()).is(this)); }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) {
        return d == Direction.UP ? s.setValue(UP, o.is(this)) : s;
    }
}
