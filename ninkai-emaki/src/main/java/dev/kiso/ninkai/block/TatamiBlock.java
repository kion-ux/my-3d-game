package dev.kiso.ninkai.block;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 畳。2ブロックで1畳。facing の側に相方がいる方が foot、反対が head（寝台と同じ向きの決まり）。
 * 半畳(single)の前後に続けて置くと1畳につながる。しゃがんで置けば半畳のまま。長い2辺に縁が付く。
 */
public class TatamiBlock extends FacingBlock {
    /** 1畳のどちら側か */
    public enum Part implements StringRepresentable {
        SINGLE, HEAD, FOOT;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    public TatamiBlock(VoxelShape shape, BlockBehaviour.Properties p) {
        super(shape, false, p);
        registerDefaultState(defaultBlockState().setValue(PART, Part.SINGLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(PART);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c).setValue(FACING, c.getHorizontalDirection());
        if (c.isSecondaryUseActive()) {
            return s;
        }
        for (boolean ahead : new boolean[]{true, false}) {
            Direction f = s.getValue(FACING);
            BlockState o = c.getLevel().getBlockState(c.getClickedPos().relative(ahead ? f : f.getOpposite()));
            if (o.is(this) && o.getValue(PART) == Part.SINGLE && o.getValue(FACING).getAxis() == f.getAxis()) {
                return s.setValue(PART, ahead ? Part.FOOT : Part.HEAD);
            }
        }
        return s;
    }

    /** 相方のいる向き */
    private static Direction mate(BlockState s) {
        return switch (s.getValue(PART)) {
            case SINGLE -> null;
            case FOOT -> s.getValue(FACING);
            case HEAD -> s.getValue(FACING).getOpposite();
        };
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) {
        s = super.updateShape(s, d, o, l, p, q);
        if (!s.is(this)) {
            return s;
        }
        boolean calls = o.is(this) && mate(o) == d.getOpposite();
        if (calls && s.getValue(PART) == Part.SINGLE) {
            return s.setValue(FACING, o.getValue(FACING)).setValue(PART, o.getValue(PART) == Part.FOOT ? Part.HEAD : Part.FOOT);
        }
        return mate(s) == d && !calls && !(o.is(this) && o.getValue(PART) == Part.SINGLE) ? s.setValue(PART, Part.SINGLE) : s;
    }
}
