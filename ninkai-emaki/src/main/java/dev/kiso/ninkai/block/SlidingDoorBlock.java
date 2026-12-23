package dev.kiso.ninkai.block;

import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 引き戸（2ブロック高）。状態はバニラの扉と同じ。開くと hinge の側へ滑り、隣の壁の中（または隣の戸の前）に収まる。
 * 左右2枚を並べると、バニラの両開きと同じ規則で左右の戸になり、別々の溝を走る。
 */
public class SlidingDoorBlock extends DoorBlock {
    private static final VoxelShape[] CLOSED = Shapes4.of(box(0, 0, 6.5, 16, 16, 9.5));
    private static final VoxelShape[] LEFT = Shapes4.of(box(0, 0, 6.5, 3, 16, 9.5)), RIGHT = Shapes4.of(box(13, 0, 6.5, 16, 16, 9.5));

    public SlidingDoorBlock(String sound, BlockBehaviour.Properties p) { super(set(sound), p); }

    private static BlockSetType set(String id) {
        SoundEvent open = NkSounds.of("block." + id + "_open"), close = NkSounds.of("block." + id + "_close");
        return new BlockSetType("ninkai_" + id, true, true, true, BlockSetType.PressurePlateSensitivity.EVERYTHING, SoundType.CHERRY_WOOD, close, open,
            close, open, SoundEvents.WOODEN_PRESSURE_PLATE_CLICK_OFF, SoundEvents.WOODEN_PRESSURE_PLATE_CLICK_ON, SoundEvents.WOODEN_BUTTON_CLICK_OFF,
            SoundEvents.WOODEN_BUTTON_CLICK_ON);
    }

    /** 戸が滑っていく向き */
    public static Direction slide(BlockState s) {
        Direction f = s.getValue(FACING);
        return s.getValue(HINGE) == DoorHingeSide.LEFT ? f.getCounterClockWise() : f.getClockWise();
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        int i = s.getValue(FACING).get2DDataValue();
        return (!s.getValue(OPEN) ? CLOSED : s.getValue(HINGE) == DoorHingeSide.LEFT ? LEFT : RIGHT)[i];
    }

    /** 障子: 灯りを入れられる */
    public static final class Paper extends SlidingDoorBlock {
        public Paper(String sound, BlockBehaviour.Properties p) {
            super(sound, p);
            registerDefaultState(defaultBlockState().setValue(Lamp.LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(Lamp.LIT);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            return Lamp.light(stack, s, l, p, player);          // 上下の片方を変えると、もう片方は扉の更新が揃える
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
            InteractionResult r = Lamp.snuff(s, l, p, player);
            return r != InteractionResult.PASS ? r : super.useWithoutItem(s, l, p, player, hit);
        }
    }
}
