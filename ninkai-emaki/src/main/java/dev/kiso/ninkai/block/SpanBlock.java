package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * 横へつながる物（鳥居の笠木と貫、注連縄、絵馬掛け、賽銭箱）。
 * left/right = 正面から見て左/右の端までの距離（0=ここが端、1、2=二つ以上先）。笠木の反りや縄のたるみは、これで形を選ぶ。
 * post = 真下が鳥居の柱。{@code body} が同じ物どうしだけがつながる。{@code string} は宙に渡す物で、隣・上・後ろのどれかに支えが要る。
 */
public class SpanBlock extends FacingBlock {
    public static final IntegerProperty LEFT = IntegerProperty.create("left", 0, 2), RIGHT = IntegerProperty.create("right", 0, 2);
    public static final BooleanProperty POST = BooleanProperty.create("post");
    public final String body;
    private final boolean string;

    public SpanBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec.shape(), spec.flag("floor"), p);
        body = spec.str("body", spec.id());
        string = spec.flag("string");
        registerDefaultState(defaultBlockState().setValue(LEFT, 0).setValue(RIGHT, 0).setValue(POST, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(LEFT, RIGHT, POST);
    }

    private static Direction left(BlockState s) { return s.getValue(FACING).getClockWise(); }

    private boolean joins(BlockState o, Direction facing) { return o.getBlock() instanceof SpanBlock b && b.body.equals(body) && o.getValue(FACING) == facing; }

    private int rank(BlockState o, Direction facing, IntegerProperty side) { return joins(o, facing) ? Math.min(2, o.getValue(side) + 1) : 0; }

    private BlockState link(BlockState s, BlockGetter l, BlockPos p) {
        Direction f = s.getValue(FACING), q = left(s);
        return s.setValue(LEFT, rank(l.getBlockState(p.relative(q)), f, LEFT)).setValue(RIGHT, rank(l.getBlockState(p.relative(q.getOpposite())), f, RIGHT))
            .setValue(POST, l.getBlockState(p.below()).getBlock() instanceof ToriiPostBlock);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c);
        for (Direction d : Direction.Plane.HORIZONTAL) {              // 隣に続きがあれば向きをそろえる
            BlockState o = c.getLevel().getBlockState(c.getClickedPos().relative(d));
            if (o.getBlock() instanceof SpanBlock b && b.body.equals(body) && o.getValue(FACING).getAxis() != d.getAxis()) {
                s = s.setValue(FACING, o.getValue(FACING));
                break;
            }
        }
        s = link(s, c.getLevel(), c.getClickedPos());
        return s.canSurvive(c.getLevel(), c.getClickedPos()) ? s : null;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor l, BlockPos p, BlockPos q) {
        BlockState r = super.updateShape(s, d, other, l, p, q);
        return r.is(this) ? link(r, l, p) : r;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        if (!string) {
            return super.canSurvive(s, l, p);
        }
        Direction f = s.getValue(FACING);
        BlockPos back = p.relative(f.getOpposite());
        return !l.isEmptyBlock(p.above()) || !l.getBlockState(back).getCollisionShape(l, back).isEmpty() || tied(l, p.relative(left(s)), f) || tied(l, p.relative(left(s).getOpposite()), f);
    }

    private boolean tied(LevelReader l, BlockPos q, Direction f) {
        BlockState o = l.getBlockState(q);
        return joins(o, f) || !o.getCollisionShape(l, q).isEmpty();
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        BlockState r = super.mirror(s, m);
        return m == Mirror.NONE ? r : r.setValue(LEFT, s.getValue(RIGHT)).setValue(RIGHT, s.getValue(LEFT));
    }
}
