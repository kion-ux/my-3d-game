package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 鐘の揺れ。打たれた時刻と向きだけを持ち、保存しない（絵は client の SwingRenderer） */
public class SwingBlockEntity extends BlockEntity {
    public long struck = Long.MIN_VALUE;
    public Direction from = Direction.NORTH;

    public SwingBlockEntity(BlockPos p, BlockState s) { super(BlockInit.SWING.get(), p, s); }

    @Override
    public boolean triggerEvent(int id, int arg) {
        if (id != 1) {
            return super.triggerEvent(id, arg);
        }
        if (level != null) {
            struck = level.getGameTime();
            from = Direction.from2DDataValue(arg);
        }
        return true;
    }
}
