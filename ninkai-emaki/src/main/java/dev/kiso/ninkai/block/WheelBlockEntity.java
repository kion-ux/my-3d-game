package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 回る輪の置き場所。角度は時刻から決まるので、何も持たない */
public class WheelBlockEntity extends BlockEntity {
    public WheelBlockEntity(BlockPos p, BlockState s) { super(BlockInit.WHEEL.get(), p, s); }
}
