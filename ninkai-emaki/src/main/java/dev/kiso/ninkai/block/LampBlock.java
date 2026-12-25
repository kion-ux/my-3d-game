package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/** 灯り。置くと灯っている。しゃがんで素手で触ると消え、火打石か松明でまた点く。水に浸かると消える */
public class LampBlock extends FacingBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private final Fire fire;

    public LampBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec.shape(), spec.flag("floor"), p);
        fire = Fire.of(spec);
        registerDefaultState(defaultBlockState().setValue(LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c);
        return s == null ? null : s.setValue(LIT, !s.getValue(WATERLOGGED));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (s.getValue(LIT) || s.getValue(WATERLOGGED) || !player.mayBuild() || !Fire.kindles(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!l.isClientSide) {
            Fire.kindle(stack, l, p, player, hand);
            l.setBlock(p, s.setValue(LIT, true), 3);
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (!s.getValue(LIT) || !player.isSecondaryUseActive() || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!l.isClientSide) {
            l.setBlock(p, s.setValue(LIT, false), 3);
            Fire.snuffed(l, p);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    public boolean placeLiquid(LevelAccessor l, BlockPos p, BlockState s, FluidState f) {
        return super.placeLiquid(l, p, f.getType() == Fluids.WATER ? s.setValue(LIT, false) : s, f);
    }

    @Override
    public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
        if (s.getValue(LIT)) {
            fire.flicker(l, p, s.getValue(FACING), 0, r);
        }
    }
}
