package dev.kiso.ninkai.combat.effect;

import javax.annotation.Nullable;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;

/** 忍術の状態異常。色つきの渦粒子（ポーション的な表現）は使わず、見た目は client.combat が状態を見て描く。 */
class NkEffect extends MobEffect {
    @FunctionalInterface
    interface Ticker {
        void tick(LivingEntity entity, int amplifier);
    }

    @Nullable private final Ticker ticker;

    NkEffect(int color, @Nullable Ticker ticker) {
        super(MobEffectCategory.HARMFUL, color);
        this.ticker = ticker;
    }

    @Override
    public ParticleOptions createParticleOptions(MobEffectInstance instance) {
        return new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AIR.defaultBlockState()); // 空気の破片 = 何も出ない
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return ticker != null;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (ticker != null && !entity.level().isClientSide) ticker.tick(entity, amplifier);
        return true;
    }
}
