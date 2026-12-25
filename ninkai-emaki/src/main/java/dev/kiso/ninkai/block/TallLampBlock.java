package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import javax.annotation.Nullable;

/** 丈のある灯り（春日灯籠・辻行灯・篝火）。どのマスを触っても全体が点いたり消えたりする。{@code hot} は触れると熱い */
public class TallLampBlock extends TallBlock {
    public static final BooleanProperty LIT = LampBlock.LIT;
    private final Fire fire;
    private final boolean hot;

    public TallLampBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec, p);
        fire = Fire.of(spec);
        hot = spec.flag("hot");
        registerDefaultState(defaultBlockState().setValue(LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(LIT);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c);
        return s == null ? null : s.setValue(LIT, !s.getValue(WATERLOGGED));
    }

    private void set(LevelAccessor l, BlockPos p, BlockState s, boolean lit) {
        BlockPos b = base(s, p);
        for (int i = 0; i < height; i++) {
            BlockState o = l.getBlockState(b.above(i));
            if (o.is(this)) {
                l.setBlock(b.above(i), o.setValue(LIT, lit), 3);
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (s.getValue(LIT) || s.getValue(WATERLOGGED) || !player.mayBuild() || !Fire.kindles(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!l.isClientSide) {
            Fire.kindle(stack, l, p, player, hand);
            set(l, p, s, true);
        }
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (!s.getValue(LIT) || !player.isSecondaryUseActive() || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!l.isClientSide) {
            set(l, p, s, false);
            Fire.snuffed(l, p);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    public boolean placeLiquid(LevelAccessor l, BlockPos p, BlockState s, FluidState f) {
        boolean r = super.placeLiquid(l, p, s, f);
        if (r && f.getType() == Fluids.WATER) {
            set(l, p, l.getBlockState(p), false);
        }
        return r;
    }

    @Override
    protected void entityInside(BlockState s, Level l, BlockPos p, Entity e) {
        if (hot && s.getValue(LIT) && s.getValue(PART) == height - 1 && e instanceof LivingEntity) {
            e.hurt(l.damageSources().campfire(), 1F);
        }
        super.entityInside(s, l, p, e);
    }

    @Override
    public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
        if (s.getValue(LIT)) {
            fire.flicker(l, p, s.getValue(FACING), s.getValue(PART), r);
        }
    }
}
