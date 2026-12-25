package dev.kiso.ninkai.block;

import java.util.EnumMap;
import java.util.Map;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 鳥居の柱。base = 一番下（黒い根巻と石の台が付く）。隣に同じ大きさの貫が来ると、貫が柱を貫いて反対側へ木鼻と楔が出る
 * （north…east = その側に貫がある）。
 */
public class ToriiPostBlock extends WetBlock {
    public static final BooleanProperty BASE = BooleanProperty.create("base");
    static final Map<Direction, BooleanProperty> SIDE = new EnumMap<>(Map.of(Direction.NORTH, BlockStateProperties.NORTH, Direction.EAST, BlockStateProperties.EAST,
        Direction.SOUTH, BlockStateProperties.SOUTH, Direction.WEST, BlockStateProperties.WEST));
    private final String beam;

    public ToriiPostBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec.shape(), false, p);
        beam = spec.str("beam", "");
        BlockState s = defaultBlockState().setValue(BASE, true);
        for (BooleanProperty q : SIDE.values()) {
            s = s.setValue(q, false);
        }
        registerDefaultState(s);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(BASE);
        SIDE.values().forEach(b::add);
    }

    private BlockState link(BlockState s, BlockGetter l, BlockPos p) {
        for (var e : SIDE.entrySet()) {
            BlockState o = l.getBlockState(p.relative(e.getKey()));
            s = s.setValue(e.getValue(), o.getBlock() instanceof SpanBlock b && b.body.equals(beam) && o.getValue(FacingBlock.FACING).getAxis() != e.getKey().getAxis());
        }
        return s.setValue(BASE, !l.getBlockState(p.below()).is(this));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) { return link(super.getStateForPlacement(c), c.getLevel(), c.getClickedPos()); }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor l, BlockPos p, BlockPos q) { return link(super.updateShape(s, d, other, l, p, q), l, p); }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        BlockState o = s;
        for (var e : SIDE.entrySet()) {
            o = o.setValue(SIDE.get(r.rotate(e.getKey())), s.getValue(e.getValue()));
        }
        return o;
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        BlockState o = s;
        for (var e : SIDE.entrySet()) {
            o = o.setValue(SIDE.get(m.mirror(e.getKey())), s.getValue(e.getValue()));
        }
        return o;
    }
}
