package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 棟。屋根の幅が奇数なら1列(pair=none)で頂に跨り、偶数なら隣どうし2列が1本の棟になる(pair=相方の向き)。
 * 鬼瓦は {@link End}（facing=棟の外を向く側）。
 */
public class RidgeBlock extends WetBlock {
    public static final EnumProperty<Pair> PAIR = EnumProperty.create("pair", Pair.class);
    private static final VoxelShape TENT = Shapes.or(box(0, 0, 0, 16, 4, 16), box(0, 4, 3, 16, 10, 13), box(0, 10, 5, 16, 14, 11));
    private static final VoxelShape[] SINGLE = Shapes4.of(TENT), HALF = Shapes4.of(box(0, 0, 0, 16, 5, 5));
    private static final VoxelShape FLOOR = box(0, 0, 0, 16, 4, 16);
    final String body;

    public RidgeBlock(String body, BlockBehaviour.Properties p) {
        super(TENT, false, p);
        this.body = body;
        registerDefaultState(base(defaultBlockState()).setValue(PAIR, Pair.NONE));
    }

    protected BlockState base(BlockState s) { return s.setValue(AxisBlock.AXIS, Direction.Axis.X); }

    /** 棟の走る向き */
    protected Direction.Axis axis(BlockState s) { return s.getValue(AxisBlock.AXIS); }

    protected BlockState aim(BlockState s, Direction look) { return s.setValue(AxisBlock.AXIS, look.getClockWise().getAxis()); }

    protected boolean mate(BlockState s, BlockState o) { return o.is(this) && axis(o) == axis(s); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(PAIR, AxisBlock.AXIS);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        Pair q = s.getValue(PAIR);
        return q.dir != null ? HALF[q.dir.get2DDataValue()] : SINGLE[axis(s) == Direction.Axis.X ? 0 : 1];
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return s.getValue(PAIR) == Pair.NONE ? FLOOR : Shapes.empty(); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = aim(super.getStateForPlacement(c), c.getHorizontalDirection());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState o = c.getLevel().getBlockState(c.getClickedPos().relative(d));
            if (d.getAxis() != axis(s) && mate(s, o) && o.getValue(PAIR) == Pair.NONE) {
                return s.setValue(PAIR, Pair.of(d));
            }
        }
        return s;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) {
        s = super.updateShape(s, d, o, l, p, q);
        if (d.getAxis().isHorizontal() && d.getAxis() != axis(s)) {
            boolean faces = mate(s, o) && o.getValue(PAIR).dir == d.getOpposite();
            if (faces && s.getValue(PAIR) == Pair.NONE) {
                return s.setValue(PAIR, Pair.of(d));
            }
            if (s.getValue(PAIR).dir == d && !mate(s, o)) {
                return s.setValue(PAIR, Pair.NONE);
            }
        }
        return s;
    }

    @Override
    protected boolean skipRendering(BlockState s, BlockState o, Direction d) {
        return d.getAxis() == axis(s) && o.getBlock() instanceof RidgeBlock r && r.body.equals(body) && r.axis(o) == axis(s) && o.getValue(PAIR) == s.getValue(PAIR)
            || super.skipRendering(s, o, d);
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) { return AxisBlock.turn(s, r).setValue(PAIR, s.getValue(PAIR).turn(r)); }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) { return s.setValue(PAIR, s.getValue(PAIR).flip(m)); }

    /** 鬼瓦 */
    public static final class End extends RidgeBlock {
        public static final DirectionProperty FACING = FacingBlock.FACING;

        public End(String body, BlockBehaviour.Properties p) { super(body, p); }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(WATERLOGGED, PAIR, FACING); }

        @Override
        protected BlockState base(BlockState s) { return s.setValue(FACING, Direction.EAST); }

        @Override
        protected Direction.Axis axis(BlockState s) { return s.getValue(FACING).getAxis(); }

        @Override
        protected BlockState aim(BlockState s, Direction look) { return s.setValue(FACING, look.getOpposite()); }

        @Override
        protected boolean mate(BlockState s, BlockState o) { return o.is(this) && o.getValue(FACING) == s.getValue(FACING); }

        @Override
        protected BlockState rotate(BlockState s, Rotation r) {
            return s.setValue(FACING, r.rotate(s.getValue(FACING))).setValue(PAIR, s.getValue(PAIR).turn(r));
        }

        @Override
        protected BlockState mirror(BlockState s, Mirror m) { return super.mirror(s, m).setValue(FACING, m.mirror(s.getValue(FACING))); }
    }
}
