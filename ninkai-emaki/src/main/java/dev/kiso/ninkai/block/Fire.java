package dev.kiso.ninkai.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** 灯りの火: 点ける・消す・炎の立つ所の煙と火の粉。灯りのブロック（{@link LampBlock} {@link TallLampBlock}）が共有する */
record Fire(double[][] points, boolean smoke) {
    static Fire of(BlockSpec spec) { return new Fire(spec.points("flames"), spec.flag("smoke")); }

    /** 火打石・火の玉・松明なら真。使った分も減らす */
    static boolean kindle(ItemStack stack, Level l, BlockPos p, Player player, InteractionHand hand) {
        SoundEvent s;
        if (stack.is(Items.FLINT_AND_STEEL)) {
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            s = SoundEvents.FLINTANDSTEEL_USE;
        } else if (stack.is(Items.FIRE_CHARGE)) {
            stack.consume(1, player);
            s = SoundEvents.FIRECHARGE_USE;
        } else if (stack.is(Items.TORCH)) {
            s = SoundEvents.FLINTANDSTEEL_USE;
        } else {
            return false;
        }
        l.playSound(null, p, s, SoundSource.BLOCKS, 0.6F, 1.1F + l.random.nextFloat() * 0.3F);
        return true;
    }

    static boolean kindles(ItemStack s) { return s.is(Items.FLINT_AND_STEEL) || s.is(Items.FIRE_CHARGE) || s.is(Items.TORCH); }

    static void snuffed(Level l, BlockPos p) { l.playSound(null, p, SoundEvents.CANDLE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 0.9F + l.random.nextFloat() * 0.2F); }

    /** クライアント: 炎の先の細い煙。篝火は火の粉と、はぜる音も */
    void flicker(Level l, BlockPos p, Direction facing, int part, RandomSource r) {
        for (double[] q : points) {
            if ((int) (q[1] / 16) != part) {
                continue;
            }
            double x = q[0] / 16 - 0.5, y = q[1] / 16 - part, z = q[2] / 16 - 0.5, t = x;
            switch (facing) {
                case EAST -> { x = -z; z = t; }
                case SOUTH -> { x = -x; z = -z; }
                case WEST -> { x = z; z = -t; }
                default -> { }
            }
            double wx = p.getX() + 0.5 + x, wy = p.getY() + y, wz = p.getZ() + 0.5 + z;
            if (smoke) {
                for (int i = 0; i < 2; i++) {
                    l.addParticle(ParticleTypes.SMALL_FLAME, wx + (r.nextDouble() - 0.5) * 0.5, wy - 0.3 + r.nextDouble() * 0.5, wz + (r.nextDouble() - 0.5) * 0.5,
                        (r.nextDouble() - 0.5) * 0.03, 0.05 + r.nextDouble() * 0.06, (r.nextDouble() - 0.5) * 0.03);
                }
                l.addParticle(r.nextInt(3) == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, wx + (r.nextDouble() - 0.5) * 0.3, wy + 0.6, wz + (r.nextDouble() - 0.5) * 0.3, 0, 0.05, 0);
                if (r.nextInt(12) == 0) {
                    l.playLocalSound(wx, wy, wz, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.6F + r.nextFloat() * 0.4F, 0.6F + r.nextFloat() * 0.5F, false);
                }
            } else if (r.nextInt(7) == 0) {
                l.addParticle(ParticleTypes.SMOKE, wx, wy, wz, 0, 0.012, 0);
            }
        }
    }
}
