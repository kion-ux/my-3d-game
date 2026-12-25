package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 提灯と釣灯籠。天井から吊る・壁の腕木に掛ける・台に立てる、の三通り（狙った面で決まる）。
 * {@code string} の小提灯は横の綱でつながり、隣の小提灯か壁に掛かって通りの上を渡る。
 */
public class HangLampBlock extends LampBlock {
    public static final EnumProperty<AttachFace> FACE = BlockStateProperties.ATTACH_FACE;
    private final VoxelShape[][] shapes = new VoxelShape[3][];
    private final boolean string;

    public HangLampBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec, p);
        string = spec.flag("string");
        VoxelShape wall = spec.shape("boxes_wall"), floor = spec.shape("boxes_floor");
        shapes[AttachFace.CEILING.ordinal()] = Shapes4.of(shape);
        shapes[AttachFace.WALL.ordinal()] = Shapes4.of(wall == null ? shape : wall);
        shapes[AttachFace.FLOOR.ordinal()] = Shapes4.of(floor == null ? shape : floor);
        registerDefaultState(defaultBlockState().setValue(FACE, AttachFace.CEILING));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(FACE);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return shapes[s.getValue(FACE).ordinal()][s.getValue(FACING).get2DDataValue()]; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c);
        Direction hit = c.getClickedFace();
        LevelReader l = c.getLevel();
        BlockPos p = c.getClickedPos();
        if (string && hit.getAxis().isHorizontal()) {
            // 小提灯の横に続けて置く: 同じ綱の続きになる
            BlockState o = l.getBlockState(p.relative(hit.getOpposite()));
            if (o.getBlock() instanceof HangLampBlock h && h.string && o.getValue(FACE) == AttachFace.CEILING && o.getValue(FACING).getAxis() != hit.getAxis()) {
                return s.setValue(FACING, o.getValue(FACING));
            }
        }
        BlockState wall = s.setValue(FACE, AttachFace.WALL).setValue(FACING, hit.getAxis().isHorizontal() ? hit : s.getValue(FACING));
        BlockState up = s.setValue(FACE, AttachFace.CEILING), floor = s.setValue(FACE, AttachFace.FLOOR);
        BlockState[] order = hit == Direction.UP ? new BlockState[]{floor, up, wall} : hit == Direction.DOWN ? new BlockState[]{up, floor, wall} : new BlockState[]{wall, up, floor};
        for (BlockState o : order) {
            if (o.canSurvive(l, p)) {
                return o;
            }
        }
        return null;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        Direction f = s.getValue(FACING);
        return switch (s.getValue(FACE)) {
            case FLOOR -> !l.isEmptyBlock(p.below());
            case WALL -> !l.isEmptyBlock(p.relative(f.getOpposite()));
            case CEILING -> !l.isEmptyBlock(p.above()) || string && (tied(l, p.relative(f.getClockWise()), f) || tied(l, p.relative(f.getCounterClockWise()), f));
        };
    }

    /** 綱の端: 隣が詰まったブロックか柱、または同じ向きの小提灯なら掛かる */
    private static boolean tied(LevelReader l, BlockPos q, Direction f) {
        BlockState o = l.getBlockState(q);
        return o.getBlock() instanceof HangLampBlock h ? h.string && o.getValue(FACE) == AttachFace.CEILING && o.getValue(FACING).getAxis() == f.getAxis() : !o.getCollisionShape(l, q).isEmpty();
    }
}
