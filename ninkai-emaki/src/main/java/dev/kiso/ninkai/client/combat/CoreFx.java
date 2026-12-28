package dev.kiso.ninkai.client.combat;

import dev.kiso.ninkai.client.combat.melee.Kiken;
import dev.kiso.ninkai.client.combat.melee.MeleeTrails;
import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxRegistry;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 戦闘の共通エフェクトの控え。FXエンジン側が同じIDを登録していればそちらが使われ、ここは出番がない。
 * （先に登録した側を尊重するため、全員の登録が終わった後に空きだけを埋める）
 */
final class CoreFx {
    private CoreFx() {}

    static void fill() {
        MeleeTrails.common(dev.kiso.ninkai.client.combat.melee.BladeTrail::play);
        FxRegistry.register("core/melee_swing", MeleeTrails::play);
        dev.kiso.ninkai.client.combat.melee.Kiken.register();
        dev.kiso.ninkai.client.combat.melee.KenFx.register();
        add("core/melee_charge", Kiken::charge);
        add("core/hit_light", c -> burst(c, ParticleTypes.CRIT, 7, 0.28));
        add("core/hit_heavy", c -> {
            burst(c, ParticleTypes.CRIT, 16, 0.5);
            burst(c, ParticleTypes.CLOUD, 6, 0.12);
        });
        add("core/hit_slash", c -> {
            c.level.addParticle(ParticleTypes.SWEEP_ATTACK, c.pos.x, c.pos.y, c.pos.z, 0, 0, 0);
            burst(c, ParticleTypes.CRIT, 6, 0.35);
        });
        add("core/guard", c -> burst(c, ParticleTypes.ELECTRIC_SPARK, 8, 0.3));
        add("core/parry", c -> {
            c.level.addParticle(ParticleTypes.FLASH, c.pos.x, c.pos.y, c.pos.z, 0, 0, 0);
            burst(c, ParticleTypes.ELECTRIC_SPARK, 22, 0.6);
        });
        add("core/guard_break", c -> burst(c, ParticleTypes.POOF, 12, 0.25));
        add("core/resist", c -> above(c, ParticleTypes.ENCHANTED_HIT, 8));
        add("core/shatter", c -> ice(c, 40));
        add("core/ice_break", c -> ice(c, 22));
        add("core/steam", c -> cloud(c, ParticleTypes.CLOUD, 12));
        add("core/conduct", c -> cloud(c, ParticleTypes.ELECTRIC_SPARK, 14));
        add("core/fan_flame", c -> cloud(c, ParticleTypes.FLAME, 14));
        add("core/sealed_fizzle", c -> cloud(c, ParticleTypes.SMOKE, 8));
        add("core/slam", c -> {
            for (int i = 0; i < 28; i++) {
                double a = i * Math.PI * 2 / 28;
                c.level.addParticle(ParticleTypes.CLOUD, c.pos.x, c.pos.y + 0.1, c.pos.z, Math.cos(a) * 0.28 * c.scale, 0.03, Math.sin(a) * 0.28 * c.scale);
            }
        });
        // 破片そのものは DebrisRenderer が描く。ここは土煙
        add("core/debris", c -> {
            BlockParticleOption dust = new BlockParticleOption(ParticleTypes.DUST_PILLAR, Block.stateById((int) c.param(1, Block.getId(Blocks.DIRT.defaultBlockState()))));
            for (int i = 0; i < 30; i++) {
                double a = c.random.nextDouble() * Math.PI * 2, d = c.random.nextDouble() * c.scale;
                c.level.addParticle(dust, c.pos.x + Math.cos(a) * d, c.pos.y + 0.3, c.pos.z + Math.sin(a) * d, 0, 0.1 + c.random.nextDouble() * 0.3, 0);
            }
        });
        add("core/restore", c -> {
            int n = Math.min(24, (int) c.param(0, 8));
            for (int i = 0; i < n; i++) {
                c.level.addParticle(ParticleTypes.POOF, c.pos.x + c.random.nextGaussian() * c.scale * 0.5, c.pos.y + 0.3, c.pos.z + c.random.nextGaussian() * c.scale * 0.5, 0, 0.03, 0);
            }
        });
    }

    private static void add(String id, FxRegistry.Recipe r) {
        if (!FxRegistry.ids().contains(NkId.of(id))) FxRegistry.register(id, r);
    }

    private static void burst(FxContext c, ParticleOptions p, int n, double speed) {
        for (int i = 0; i < n; i++) {
            Vec3 v = new Vec3(c.random.nextGaussian(), c.random.nextGaussian() * 0.7 + 0.2, c.random.nextGaussian()).normalize().add(c.dir.scale(0.6)).scale(speed * (0.5 + c.random.nextDouble()));
            c.level.addParticle(p, c.pos.x, c.pos.y, c.pos.z, v.x, v.y, v.z);
        }
    }

    private static void cloud(FxContext c, ParticleOptions p, int n) {
        Entity e = c.entity();
        double w = e == null ? 0.5 : e.getBbWidth(), h = e == null ? 0.5 : e.getBbHeight();
        for (int i = 0; i < n; i++) {
            c.level.addParticle(p, c.pos.x + c.random.nextGaussian() * w * 0.5, c.pos.y + c.random.nextDouble() * h, c.pos.z + c.random.nextGaussian() * w * 0.5,
                c.random.nextGaussian() * 0.03, 0.05, c.random.nextGaussian() * 0.03);
        }
    }

    private static void above(FxContext c, ParticleOptions p, int n) {
        Entity e = c.entity();
        double h = e == null ? 1 : e.getBbHeight();
        for (int i = 0; i < n; i++) c.level.addParticle(p, c.pos.x + c.random.nextGaussian() * 0.3, c.pos.y + h, c.pos.z + c.random.nextGaussian() * 0.3, 0, 0.1, 0);
    }

    private static void ice(FxContext c, int n) {
        Entity e = c.entity();
        double w = e == null ? 0.6 : e.getBbWidth(), h = e == null ? 1.2 : e.getBbHeight();
        BlockParticleOption p = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState());
        for (int i = 0; i < n; i++) {
            double x = c.random.nextGaussian() * w * 0.5, z = c.random.nextGaussian() * w * 0.5;
            c.level.addParticle(p, c.pos.x + x, c.pos.y + c.random.nextDouble() * h, c.pos.z + z, x * 1.4, 0.3, z * 1.4);
        }
        IceShards.spawn(c, n / 2, w, h);
    }
}
