package dev.kiso.ninkai.block;

import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 御簾。縦に何枚でも継げる(up/down=上下に続く)。触ると一番上へ巻き上がる(open) */
public class BlindBlock extends FacingBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN, UP = BlockStateProperties.UP, DOWN = BlockStateProperties.DOWN;
    private static final VoxelShape[] ROLLED = Shapes4.of(box(0, 10, 6, 16, 16, 10));

    public BlindBlock(VoxelShape north, BlockBehaviour.Properties p) {
        super(north, false, p);
        registerDefaultState(defaultBlockState().setValue(OPEN, false).setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(OPEN, UP, DOWN);
    }

    private boolean same(BlockState s, BlockState o) { return o.is(this) && o.getValue(FACING) == s.getValue(FACING); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c), a = c.getLevel().getBlockState(c.getClickedPos().above()), b = c.getLevel().getBlockState(c.getClickedPos().below());
        s = a.is(this) ? s.setValue(FACING, a.getValue(FACING)).setValue(OPEN, a.getValue(OPEN)) : s;
        return s.setValue(UP, same(s, a)).setValue(DOWN, same(s, b));
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) {
        s = super.updateShape(s, d, o, l, p, q);
        return !s.is(this) || d.getAxis().isHorizontal() ? s : s.setValue(d == Direction.UP ? UP : DOWN, same(s, o));
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return !s.getValue(OPEN) ? super.getShape(s, l, p, c) : s.getValue(UP) ? Shapes.empty() : ROLLED[s.getValue(FACING).get2DDataValue()];
    }

    /** 巻き上げた下の段も、壊したり触ったりできるよう掴む所を残す */
    @Override
    protected VoxelShape getInteractionShape(BlockState s, BlockGetter l, BlockPos p) { return super.getInteractionShape(s, l, p); }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        boolean open = !s.getValue(OPEN);
        if (!l.isClientSide) {
            for (int dir : new int[]{1, -1}) {
                BlockPos.MutableBlockPos m = p.mutable();
                if (dir < 0) {
                    m.move(0, -1, 0);
                }
                for (int i = 0; i < 16 && same(s, l.getBlockState(m)); i++, m.move(0, dir, 0)) {
                    l.setBlock(m, l.getBlockState(m).setValue(OPEN, open), 2);
                }
            }
            NkSounds.play(l, p.getCenter(), "block.misu", 0.7F, open ? 1.1F : 0.95F);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
