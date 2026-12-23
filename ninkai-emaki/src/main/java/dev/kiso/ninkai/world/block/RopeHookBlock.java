package dev.kiso.ninkai.world.block;

import com.mojang.serialization.MapCodec;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 引き綱の鉤。2つの鉤の間に、たるんだ綱と提灯(や旗)を渡す。
 * 遊び方: 鉤を手に、置いてある鉤を右クリック → もう1つの鉤を右クリックでつながる。素手で右クリックすると飾りが変わる。
 */
public class RopeHookBlock extends BaseEntityBlock {
    public static final MapCodec<RopeHookBlock> CODEC = simpleCodec(RopeHookBlock::new);
    public static final EnumProperty<Style> STYLE = EnumProperty.create("style", Style.class);
    public static final int MAX_LENGTH = 32;
    private static final VoxelShape SHAPE = box(6, 6, 6, 10, 10, 10);
    private static final String KEY = "ninkai_rope_from";

    /** 綱に下げる物 */
    public enum Style implements StringRepresentable {
        AKA, SHIRO, KI, KOUHAKU, HATA, NAWA;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        public static Style byName(String s) {
            for (Style v : values()) {
                if (v.getSerializedName().equals(s)) {
                    return v;
                }
            }
            return AKA;
        }
    }

    public RopeHookBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(STYLE, Style.AKA));
    }

    public static Properties props() {
        return BlockBehaviour.Properties.of().noOcclusion().noCollission().strength(0.4F).sound(SoundType.CHAIN).pushReaction(PushReaction.DESTROY);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> b) { b.add(STYLE); }

    @Override
    protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }

    @Override
    public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new RopeHookBlockEntity(p, s); }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(asItem())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        CompoundTag data = player.getPersistentData();
        BlockPos from = data.contains(KEY) ? BlockPos.of(data.getLong(KEY)) : null;
        if (from == null || from.equals(p) || !(level.isLoaded(from) && level.getBlockEntity(from) instanceof RopeHookBlockEntity be)) {
            data.putLong(KEY, p.asLong());
            player.displayClientMessage(Component.translatable("message.ninkai.rope.start"), true);
            return ItemInteractionResult.CONSUME;
        }
        data.remove(KEY);
        if (!from.closerThan(p, MAX_LENGTH)) {
            player.displayClientMessage(Component.translatable("message.ninkai.rope.far", MAX_LENGTH), true);
            return ItemInteractionResult.CONSUME;
        }
        be.link(p);
        player.displayClientMessage(Component.translatable("message.ninkai.rope.done"), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlock(p, s.cycle(STYLE), 3);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    static Style style(BlockState s) { return s.hasProperty(STYLE) ? s.getValue(STYLE) : null; }
}
