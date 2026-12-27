package dev.kiso.ninkai.mixin.input;

import dev.kiso.ninkai.mobility.LeafPass;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;

/** 忍の動きの最中、茂みは体を止めない。葉だけに足すので、ほかのブロックの重さは変わらない */
@Mixin(LeavesBlock.class)
abstract class LeavesBlockMixin extends Block {
    private LeavesBlockMixin(Properties p) {
        super(p);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return LeafPass.open(level, pos, context) ? Shapes.empty() : super.getCollisionShape(state, level, pos, context);
    }

    /** カメラの引き。体は抜けても、カメラは茂みの手前で止める（画面が葉で埋まらない）。体が葉の中にある間だけは素通しにして、頭へ張り付かせない */
    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return LeafPass.hides(context) ? Shapes.empty() : super.getCollisionShape(state, level, pos, CollisionContext.empty());
    }
}
