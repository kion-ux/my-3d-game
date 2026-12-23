package dev.kiso.ninkai.combat.terrain;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** 術の残り火。バニラの火と違って燃え広がらず、周りのブロックを焼き尽くさない。時間が来ると台帳が消す。 */
public final class JutsuFireBlock extends BaseFireBlock {
    public static final MapCodec<JutsuFireBlock> CODEC = simpleCodec(JutsuFireBlock::new);

    public JutsuFireBlock(Properties props) {
        super(props, 1F);
    }

    @Override
    protected MapCodec<? extends BaseFireBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean canBurn(BlockState state) {
        return true;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        // 親は「ネザーポータルの着火」と即時の生存判定をするが、術の火には要らない
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor level, BlockPos pos, BlockPos np) {
        return canSurvive(s, level, pos) ? s : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return standable(level, pos.below());
    }

    static boolean standable(BlockGetter level, BlockPos below) {
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }
}
