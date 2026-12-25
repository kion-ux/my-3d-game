package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * 里の紋を描いた敷石。7×7 枚で1つの大きな紋になる。facing=紋の下になる側(読む人の立つ側)、u=左から、v=上から。
 * 最初の1枚は紋の真ん中になり、隣へ続けて置くと絵の続きになる。しゃがんで置くと新しい紋の真ん中。
 */
public class CrestPavingBlock extends Block {
    public static final int N = 7;
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty U = IntegerProperty.create("u", 0, N - 1), V = IntegerProperty.create("v", 0, N - 1);

    public CrestPavingBlock(BlockBehaviour.Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(U, N / 2).setValue(V, N / 2));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, U, V); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
        if (c.isSecondaryUseActive()) {
            return s;
        }
        BlockPos p = c.getClickedPos();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState o = c.getLevel().getBlockState(p.relative(d));
            if (!o.is(this)) {
                continue;
            }
            Direction down = o.getValue(FACING), right = down.getCounterClockWise(), way = d.getOpposite();      // 隣から見た、置く場所の向き
            int u = o.getValue(U) + (way == right ? 1 : way == right.getOpposite() ? -1 : 0);
            int v = o.getValue(V) + (way == down ? 1 : way == down.getOpposite() ? -1 : 0);
            if (u >= 0 && v >= 0 && u < N && v < N) {
                return s.setValue(FACING, down).setValue(U, u).setValue(V, v);
            }
        }
        return s;
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }

    /** 鏡に映した建物でも、紋そのものは裏返さない */
    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        return m == Mirror.NONE ? s : s.setValue(FACING, m.mirror(s.getValue(FACING))).setValue(U, N - 1 - s.getValue(U));
    }
}
