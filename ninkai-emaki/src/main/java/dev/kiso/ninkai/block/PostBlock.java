package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 柱・梁。立方体より細い、axis=x|y|z の角材や丸太 */
public class PostBlock extends WetBlock {
    public static final EnumProperty<Direction.Axis> AXIS = RotatedPillarBlock.AXIS;
    private final VoxelShape[] shapes = new VoxelShape[3];

    public PostBlock(VoxelShape upright, BlockBehaviour.Properties p) {
        super(upright, false, p);
        VoxelShape[] z = {Shapes.empty()};
        upright.forAllBoxes((x0, y0, z0, x1, y1, z1) -> z[0] = Shapes.or(z[0], Shapes.box(x0, z0, y0, x1, z1, y1)));
        shapes[Direction.Axis.Y.ordinal()] = upright;
        shapes[Direction.Axis.Z.ordinal()] = z[0];
        shapes[Direction.Axis.X.ordinal()] = Shapes4.turn(z[0]);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(AXIS);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return shapes[s.getValue(AXIS).ordinal()]; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) { return super.getStateForPlacement(c).setValue(AXIS, c.getClickedFace().getAxis()); }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) { return RotatedPillarBlock.rotatePillar(s, r); }
}
