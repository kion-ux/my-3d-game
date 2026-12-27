package dev.kiso.ninkai.jutsu.pack.mokuton;

import com.mojang.serialization.MapCodec;
import dev.kiso.ninkai.Ninkai;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 竹林槍の竹の手ごたえ: 目には見えない細い柱。竹の絵は術の演出が描く。斬れば、その上がまとめて倒れる */
public final class TakeSao extends Block {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Ninkai.MOD_ID);
    private static final VoxelShape SAO = Block.box(5.5, 0, 5.5, 10.5, 16, 10.5);
    public static final DeferredBlock<TakeSao> BLOCK = BLOCKS.register("take_sao", () -> new TakeSao(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(0.4F, 0.5F).noOcclusion().noLootTable().dynamicShape()
        .offsetType(BlockBehaviour.OffsetType.XZ).sound(SoundType.BAMBOO).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false).pushReaction(PushReaction.DESTROY)));

    private TakeSao(Properties p) {
        super(p);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }

    /** そのマスの竹の芯が、マスの中心からどれだけずれているか */
    public static Vec3 zure(BlockPos p) {
        return BLOCK.get().defaultBlockState().getOffset(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, p);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(TakeSao::new);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        Vec3 o = s.getOffset(l, p);
        return SAO.move(o.x, 0, o.z);
    }

    /** 人や矢には当たるが、「地面の高さ」を探す計算には数えない（地をはう演出が竹の先まで跳ね上がらないように） */
    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return c instanceof EntityCollisionContext e && e.getEntity() != null ? getShape(s, l, p, c) : Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) {
        return true;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        BlockState u = l.getBlockState(p.below());
        return u.is(this) || !u.getCollisionShape(l, p.below()).isEmpty();
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
        return d == Direction.DOWN && !canSurvive(s, l, p) ? Blocks.AIR.defaultBlockState() : s;
    }
}
