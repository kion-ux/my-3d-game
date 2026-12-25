package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import javax.annotation.Nullable;

/**
 * 丈が 1〜3 ブロックの置物（目録の {@code height}）。part=0 が一番下。どこを壊しても全部が外れ、落とすのは一番下だけ。
 * {@code hang} が真なら上から吊る物で、狙ったマスが一番上になる。当たり判定は {@code boxes} {@code boxes_1} {@code boxes_2}。
 */
public class TallBlock extends FacingBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    public final int height;
    public final boolean hang;
    private final VoxelShape[][] shapes = new VoxelShape[3][];

    public TallBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec.shape(), false, p);
        height = Math.max(1, (int) spec.num("height", 1));
        hang = spec.flag("hang");
        for (int i = 0; i < 3; i++) {
            VoxelShape s = i == 0 ? shape : spec.shape("boxes_" + i);
            shapes[i] = Shapes4.of(s == null ? shape : s);
        }
        registerDefaultState(defaultBlockState().setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(PART);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return shapes[s.getValue(PART)][s.getValue(FACING).get2DDataValue()]; }

    /** この形の一番下のマス */
    public static BlockPos base(BlockState s, BlockPos p) { return p.below(s.getValue(PART)); }

    private boolean same(BlockState o, BlockState s, int part) { return o.is(this) && o.getValue(PART) == part && o.getValue(FACING) == s.getValue(FACING); }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        int anchor = hang ? height - 1 : 0;
        for (int i = 1; i < height; i++) {
            BlockPos q = c.getClickedPos().above(hang ? -i : i);
            if (c.getLevel().isOutsideBuildHeight(q) || !c.getLevel().getBlockState(q).canBeReplaced(c)) {
                return null;
            }
        }
        return super.getStateForPlacement(c).setValue(PART, anchor);
    }

    @Override
    public void setPlacedBy(Level l, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) {
        BlockPos b = base(s, p);
        for (int i = 0; i < height; i++) {
            if (i != s.getValue(PART)) {
                BlockPos q = b.above(i);
                l.setBlock(q, s.setValue(PART, i).setValue(WATERLOGGED, l.getFluidState(q).getType() == Fluids.WATER), 3);
            }
        }
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        int i = s.getValue(PART);
        return !(hang && i == height - 1) || !l.isEmptyBlock(p.above());
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor l, BlockPos p, BlockPos q) {
        int i = s.getValue(PART);
        if (d == Direction.UP && i < height - 1 && !same(other, s, i + 1) || d == Direction.DOWN && i > 0 && !same(other, s, i - 1)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(s, d, other, l, p, q);
    }

    @Override
    public BlockState playerWillDestroy(Level l, BlockPos p, BlockState s, Player player) {
        if (!l.isClientSide && s.getValue(PART) > 0 && (player.isCreative() || !player.hasCorrectToolForDrops(s, l, p))) {
            // 落とす物を持つ一番下を先に静かに消す
            BlockPos b = base(s, p);
            if (same(l.getBlockState(b), s, 0)) {
                l.setBlock(b, l.getFluidState(b).createLegacyBlock(), 35);
            }
        }
        return super.playerWillDestroy(l, p, s, player);
    }
}
