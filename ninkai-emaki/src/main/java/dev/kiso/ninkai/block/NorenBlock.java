package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 暖簾。上か、後ろの壁に掛ける。くぐれる */
public class NorenBlock extends FacingBlock {
    public NorenBlock(VoxelShape north, BlockBehaviour.Properties p) { super(north, false, p); }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        Direction f = s.getValue(FACING);
        BlockPos up = p.above(), back = p.relative(f.getOpposite());
        return !l.isEmptyBlock(up) || l.getBlockState(back).isFaceSturdy(l, back, f)
            || hung(l, p.relative(f.getClockWise()), f) || hung(l, p.relative(f.getCounterClockWise()), f);
    }

    /** 竿は横へ渡せる: 隣が壁か、同じ向きの暖簾なら掛かる */
    private boolean hung(LevelReader l, BlockPos q, Direction f) {
        BlockState o = l.getBlockState(q);
        return o.isSolid() || o.getBlock() instanceof NorenBlock && o.getValue(FACING) == f && !l.isEmptyBlock(q.above());
    }
}
