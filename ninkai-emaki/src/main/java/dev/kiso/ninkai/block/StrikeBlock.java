package dev.kiso.ninkai.block;

import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import javax.annotation.Nullable;

/**
 * 打って鳴らす物（太鼓・半鐘・梵鐘・鈴緒）。手で触る・殴る・矢や手裏剣が当たる・レッドストーンの立ち上がり、のどれでも鳴る。
 * 目録: {@code strike}=音 {@code rim}=面でない所を打った音（太鼓の縁） {@code reach}=音量（1 で 16 ブロック） {@code moving}=揺れ方（bell/rope。揺れる部分のモデルは block/yashiro/&lt;id&gt;/body）
 */
public class StrikeBlock extends TallBlock implements EntityBlock {
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private final String sound, rim;
    private final float reach;
    private final double pitch;
    public final boolean moving;
    private final String motion;

    public StrikeBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec, p);
        sound = spec.str("strike", "");
        rim = spec.str("rim", "");
        reach = spec.num("reach", 1);
        pitch = spec.num("vary", 0.03F);
        motion = spec.str("moving", "");
        moving = !motion.isEmpty();
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(POWERED);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c);
        return s == null ? null : s.setValue(POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos()));
    }

    /** 揺れ方の種類か: bell=鐘 rope=綱 */
    public boolean moves(String kind) { return motion.equals(kind); }

    /** サーバー: 鳴らして揺らす。from=打った側の向き（null なら正面から） */
    public void strike(Level l, BlockPos p, BlockState s, @Nullable Direction from, @Nullable net.minecraft.world.entity.Entity by) {
        if (l.isClientSide) {
            return;
        }
        BlockPos b = base(s, p), top = b.above(height - 1);
        boolean edge = !rim.isEmpty() && from != null && from.getAxis() != s.getValue(FACING).getAxis();
        NkSounds.play(l, Vec3.atCenterOf(b).add(0, (height - 1) * 0.5, 0), edge ? rim : sound, edge ? Math.min(reach, 1.2F) : reach, 1F, (float) pitch);
        l.gameEvent(by, GameEvent.BLOCK_CHANGE, p);
        if (moving) {
            Direction d = from == null || from.getAxis().isVertical() ? s.getValue(FACING) : from;
            l.blockEvent(top, this, 1, d.get2DDataValue());
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        strike(l, p, s, hit.getDirection(), player);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    protected void attack(BlockState s, Level l, BlockPos p, Player player) { strike(l, p, s, Direction.getNearest(player.getLookAngle()).getOpposite(), player); }

    @Override
    protected void onProjectileHit(Level l, BlockState s, BlockHitResult hit, Projectile e) { strike(l, hit.getBlockPos(), s, hit.getDirection(), e.getOwner()); }

    @Override
    protected void neighborChanged(BlockState s, Level l, BlockPos p, Block from, BlockPos q, boolean moved) {
        boolean on = l.hasNeighborSignal(p);
        if (on != s.getValue(POWERED)) {
            if (on) {
                strike(l, p, s, null, null);
            }
            l.setBlock(p, s.setValue(POWERED, on), 3);
        }
    }

    @Override
    protected boolean triggerEvent(BlockState s, Level l, BlockPos p, int id, int arg) {
        BlockEntity e = l.getBlockEntity(p);
        return e != null && e.triggerEvent(id, arg);
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return moving && s.getValue(PART) == height - 1 ? new SwingBlockEntity(p, s) : null; }

    @Override
    protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
}
