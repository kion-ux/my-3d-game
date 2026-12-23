package dev.kiso.ninkai.block;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 隅が主役のブロック（丸い角の壁、砂紋の曲がり）。facing=north で北西の隅、以下時計回りに east=北東 south=南東 west=南西。
 * 置く時は、狙った点に近い隅を選ぶ。
 */
public class CornerBlock extends FacingBlock {
    public CornerBlock(VoxelShape north, boolean floor, BlockBehaviour.Properties p) { super(north, floor, p); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        double x = c.getClickLocation().x - c.getClickedPos().getX(), z = c.getClickLocation().z - c.getClickedPos().getZ();
        Direction d = z < 0.5 ? (x < 0.5 ? Direction.NORTH : Direction.EAST) : (x < 0.5 ? Direction.WEST : Direction.SOUTH);
        return super.getStateForPlacement(c).setValue(FACING, d);
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        Direction d = s.getValue(FACING);
        return switch (m) {
            case NONE -> s;
            // 左右反転では隣の隅へ移る
            case FRONT_BACK -> s.setValue(FACING, d.getAxis() == Direction.Axis.Z ? d.getClockWise() : d.getCounterClockWise());
            case LEFT_RIGHT -> s.setValue(FACING, d.getAxis() == Direction.Axis.Z ? d.getCounterClockWise() : d.getClockWise());
        };
    }
}
