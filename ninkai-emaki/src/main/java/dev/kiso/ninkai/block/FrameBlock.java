package dev.kiso.ninkai.block;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 真壁。ひと続きの壁の外周にだけ柱と横木が出る。up/down/north/south/east/west = その側に仲間の壁が続いている(true なら枠を描かない)。
 * 上に屋根が載る所は横木を省き、屋根裏の三角の埋めと漆喰がつながるようにする。
 */
public class FrameBlock extends Block {
    public static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;

    public FrameBlock(BlockBehaviour.Properties p) {
        super(p);
        BlockState s = stateDefinition.any();
        for (BooleanProperty b : SIDES.values()) {
            s = s.setValue(b, false);
        }
        registerDefaultState(s);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { SIDES.values().forEach(b::add); }

    /** 上は屋根と棟、横は屋根の斜面ともつながる扱いにする（妻壁の端の柱が、茅や瓦を突き抜けて見えないように） */
    private static boolean joins(Direction d, BlockState o) {
        return o.getBlock() instanceof FrameBlock || d == Direction.UP && (o.getBlock() instanceof SlopeBlock || o.getBlock() instanceof RidgeBlock)
            || d.getAxis().isHorizontal() && o.getBlock() instanceof SlopeBlock r && (r.profile == SlopeBlock.Profile.STEEP || r.profile == SlopeBlock.Profile.LOW);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.values()) {
            s = s.setValue(SIDES.get(d), joins(d, c.getLevel().getBlockState(c.getClickedPos().relative(d))));
        }
        return s;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) { return s.setValue(SIDES.get(d), joins(d, o)); }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        BlockState o = s;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            o = o.setValue(SIDES.get(r.rotate(d)), s.getValue(SIDES.get(d)));
        }
        return o;
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        BlockState o = s;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            o = o.setValue(SIDES.get(m.mirror(d)), s.getValue(SIDES.get(d)));
        }
        return o;
    }
}
