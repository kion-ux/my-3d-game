package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import javax.annotation.Nullable;

/**
 * 水車。facing と反対側の壁から軸が出て、輪が回り続ける（絵は client の WheelRenderer。回る部分のモデルは block/mura/&lt;id&gt;/body）。
 * 目録: {@code radius}=輪の半径(ブロック) {@code turn}=1 tick に回る角度。上と左右 radius マスは空けておく。
 */
public class WheelBlock extends FacingBlock implements EntityBlock {
    public final float radius, turn;

    public WheelBlock(BlockSpec spec, BlockBehaviour.Properties p) {
        super(spec.shape(), false, p);
        radius = spec.num("radius", 2);
        turn = spec.num("turn", 1.2F);
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new WheelBlockEntity(p, s); }

    @Override
    protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }

    /** 水をかく音と、輪から落ちる雫 */
    @Override
    public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
        Direction side = s.getValue(FACING).getClockWise();
        for (int i = 0; i < 3; i++) {
            double a = r.nextDouble() * Math.PI, d = radius * (0.75 + 0.25 * r.nextDouble());
            double off = Math.cos(a) * d, z = r.nextDouble() - 0.5;
            l.addParticle(ParticleTypes.FALLING_WATER, p.getX() + 0.5 + side.getStepX() * off + s.getValue(FACING).getStepX() * z * 0.6, p.getY() + 0.5 + Math.sin(a) * d,
                p.getZ() + 0.5 + side.getStepZ() * off + s.getValue(FACING).getStepZ() * z * 0.6, 0, 0, 0);
        }
        if (r.nextInt(14) == 0) {
            l.playLocalSound(p.getX() + 0.5, p.getY() - 0.5, p.getZ() + 0.5, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, 0.5F, 0.8F + r.nextFloat() * 0.2F, false);
        }
        if (r.nextInt(40) == 0) {
            l.playLocalSound(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.12F, 0.5F + r.nextFloat() * 0.1F, false);
        }
    }
}
