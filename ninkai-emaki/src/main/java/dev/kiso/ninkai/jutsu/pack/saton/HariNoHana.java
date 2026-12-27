package dev.kiso.ninkai.jutsu.pack.saton;

import com.mojang.serialization.MapCodec;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 玻璃の花: 「玻璃の原・一音」のあとに一輪だけ残る、硝子の桔梗。飾れて、触ると澄んだ音がする */
public final class HariNoHana extends Block {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Ninkai.MOD_ID);
    private static final VoxelShape SHAPE = Block.box(5, 0, 5, 11, 13, 11);
    public static final DeferredBlock<HariNoHana> BLOCK = BLOCKS.register("hari_no_hana", () -> new HariNoHana(BlockBehaviour.Properties.of().mapColor(MapColor.NONE).noCollission().instabreak().noOcclusion().lightLevel(s -> 4).sound(SoundType.GLASS).pushReaction(PushReaction.DESTROY)));
    public static final DeferredItem<BlockItem> ITEM = NkItems.ITEMS.registerItem("hari_no_hana", p -> new BlockItem(BLOCK.get(), p), new net.minecraft.world.item.Item.Properties().rarity(Rarity.UNCOMMON));

    private HariNoHana(Properties p) {
        super(p);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        NkTabs.TOOLS.add(ITEM::toStack);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(HariNoHana::new);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        return canSupportCenter(l, p.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
        return d == Direction.DOWN && !canSurvive(s, l, p) ? Blocks.AIR.defaultBlockState() : s;
    }

    /** 指ではじく */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player who, BlockHitResult hit) {
        if (l.isClientSide) NkSounds.play(l, p.getCenter(), "saton.hari.kakera", 0.8F, 0.9F + l.random.nextFloat() * 0.4F);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
