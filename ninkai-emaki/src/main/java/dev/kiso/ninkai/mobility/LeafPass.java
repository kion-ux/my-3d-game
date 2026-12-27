package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 葉くぐり: 忍の動きの最中は、茂みが体を止めない。木の葉の壁に挟まれて止まらず、森の中でも糸と足の勢いが続く。
 * 足の下の葉は固いままなので、樹の上は走れるし、降り立てる。糸に振られている間だけは、足の下の葉も抜ける。
 * クライアントとサーバーが同じ答えを出す（どちらも {@link NinjaStatus} の動きと体の位置だけで決める）。
 */
public final class LeafPass {
    /** 糸の見通し: 葉を無い物として線を飛ばす */
    public static final CollisionContext PIERCE = new CollisionContext() {
        @Override
        public boolean isDescending() {
            return false;
        }

        @Override
        public boolean isAbove(VoxelShape shape, BlockPos pos, boolean ascend) {
            return ascend;
        }

        @Override
        public boolean isHoldingItem(Item item) {
            return false;
        }

        @Override
        public boolean canStandOnFluid(FluidState above, FluidState fluid) {
            return false;
        }
    };

    private LeafPass() {}

    /** 葉の当たり判定を無くすか（LeavesBlock から呼ばれる） */
    public static boolean open(BlockGetter level, BlockPos pos, CollisionContext c) {
        if (c == PIERCE) return true;
        if (!(c instanceof EntityCollisionContext e) || !(e.getEntity() instanceof Player p)) return false;
        NinjaStatus s = NinjaStatus.of(p);
        if (!s.ninjaMode || !MobilityConfig.leafPass()) return false;
        MoveState m = s.move;
        if (m == MoveState.SWING) return true;
        if (c.isAbove(Shapes.block(), pos, true)) return false; // 足場
        boolean still = m == MoveState.NONE || m == MoveState.CHAKRA_CHARGE || m == MoveState.LEAP_CHARGE;
        if (still && !inside(p)) return false;
        // 走っていて一歩で乗れる段は、これまで通り上を渡る
        return !m.runs() || pos.getY() + 1 > p.getY() + 1.05 || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
    }

    /** カメラが葉を素通しにするか */
    public static boolean hides(CollisionContext c) {
        return c instanceof EntityCollisionContext e && e.getEntity() instanceof Player p && NinjaStatus.of(p).ninjaMode && MobilityConfig.leafPass() && inside(p);
    }

    /** 体が葉の中にあるか。止まった所が茂みの中でも、閉じ込められない */
    public static boolean inside(Player p) {
        AABB b = p.getBoundingBox().deflate(0.01);
        for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY, b.minZ), BlockPos.containing(b.maxX, b.maxY, b.maxZ))) {
            BlockState s = p.level().getBlockState(q);
            if (s.getBlock() instanceof LeavesBlock) return true;
        }
        return false;
    }
}
