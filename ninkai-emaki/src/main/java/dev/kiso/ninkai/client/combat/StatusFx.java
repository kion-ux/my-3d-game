package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.effect.NkEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 状態異常にかかった体から出る物。色のついた泡（ポーションの粒）ではなく、それぞれの現象そのものを出す。 */
final class StatusFx {
    private static final DustParticleOptions INK = new DustParticleOptions(new Vector3f(0.06F, 0.06F, 0.09F), 0.8F);
    private static final DustParticleOptions MIND = new DustParticleOptions(new Vector3f(0.75F, 0.16F, 0.42F), 0.7F);

    private StatusFx() {}

    static void tick(ClientLevel level) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Entity e : level.entitiesForRendering()) {
            CombatState s = CombatState.get(e);
            if (s == null || !(e instanceof LivingEntity who) || !who.isAlive()) continue;
            if (!CombatState.has(e, NkEffects.FROZEN)) s.frozenSince = -1;
            if (s.effectBits() == 0 || e.distanceToSqr(cam) > 48 * 48) continue;
            emit(level, who, s);
        }
    }

    private static boolean on(CombatState s, Holder<MobEffect> h) {
        return (s.effectBits() & NkEffects.bit(h)) != 0;
    }

    private static void emit(ClientLevel level, LivingEntity e, CombatState s) {
        RandomSource r = level.random;
        // 大きい相手ほど多く
        float size = Mth.clamp(e.getBbWidth() * e.getBbHeight(), 0.6F, 8F);
        if (on(s, NkEffects.WET)) {
            if (r.nextFloat() < 0.35F * size) put(level, e, r, ParticleTypes.FALLING_WATER, 0, 0, 0);
            if (e.onGround() && r.nextFloat() < 0.12F * size) level.addParticle(ParticleTypes.SPLASH, e.getRandomX(0.6), e.getY() + 0.05, e.getRandomZ(0.6), 0, 0.02, 0);
        }
        if (s.effectBits() != 0 && CombatState.chill(e) > 0 || on(s, NkEffects.FROZEN)) {
            if (r.nextFloat() < 0.10F * size) put(level, e, r, ParticleTypes.SNOWFLAKE, 0, -0.01, 0);
        }
        if (on(s, NkEffects.BLEED)) { // 血は描かない（ART.md）。開いた傷からは墨がこぼれる
            double v = e.getDeltaMovement().horizontalDistance();
            if (r.nextFloat() < 0.18F * size + v * 2) put(level, e, r, INK, 0, -0.08, 0);
            if (r.nextFloat() < 0.10F * size) put(level, e, r, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLACK_CONCRETE_POWDER.defaultBlockState()), 0, -0.05, 0);
        }
        if (on(s, NkEffects.SCORCH)) {
            if (r.nextFloat() < 0.30F * size) put(level, e, r, ParticleTypes.SMALL_FLAME, 0, 0.02 + r.nextDouble() * 0.02, 0);
            if (r.nextFloat() < 0.12F * size) put(level, e, r, ParticleTypes.SMOKE, 0, 0.04, 0);
        }
        if (on(s, NkEffects.BOUND) && r.nextFloat() < 0.10F * size) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(e.getOnPos())), e.getRandomX(0.7), e.getY() + 0.1, e.getRandomZ(0.7), 0, 0.1, 0);
        }
        if ((on(s, NkEffects.CONFUSION) || on(s, NkEffects.TERROR)) && e.tickCount % 2 == 0) {
            // 頭の周りをゆっくり巡る紅い光。幻術の印
            double a = e.tickCount * 0.32, d = e.getBbWidth() * 0.55 + 0.15;
            for (int k = 0; k < 2; k++) {
                double b = a + k * Math.PI;
                level.addParticle(MIND, e.getX() + Math.cos(b) * d, e.getEyeY() + 0.18 + Math.sin(a * 0.7 + k) * 0.08, e.getZ() + Math.sin(b) * d, 0, 0, 0);
            }
        }
        if (on(s, NkEffects.SLUMBER) && e.tickCount % 26 == 0) {
            level.addParticle(ParticleTypes.CLOUD, e.getX(), e.getEyeY() + 0.3, e.getZ(), 0, 0.03, 0);
        }
    }

    private static void put(ClientLevel level, LivingEntity e, RandomSource r, ParticleOptions p, double vx, double vy, double vz) {
        level.addParticle(p, e.getRandomX(0.55), e.getY() + r.nextDouble() * e.getBbHeight(), e.getRandomZ(0.55), vx, vy, vz);
    }

    static void struggle(LivingEntity e) {
        boolean ice = CombatState.has(e, NkEffects.FROZEN);
        for (int i = 0; i < 6; i++) {
            put((ClientLevel) e.level(), e, e.getRandom(), new BlockParticleOption(ParticleTypes.BLOCK, (ice ? Blocks.ICE : Blocks.OAK_LEAVES).defaultBlockState()), 0, 0.1, 0);
        }
    }

    // ------------------------------------------------------------ 痺れの稲妻

    static void renderArcs(PoseStack pose, MultiBufferSource buffers, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        VertexConsumer vc = null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!CombatState.has(e, NkEffects.PARALYSIS) || e.distanceToSqr(cam) > 48 * 48) continue;
            if (e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) continue;
            if (vc == null) vc = buffers.getBuffer(CombatRenderTypes.GLOW);
            Vec3 p = e.getPosition(partial).subtract(cam);
            // 2tickごとに形を変え、時々途切れる
            long beat = e.tickCount / 2;
            int arcs = Mth.clamp(Math.round(2 + e.getBbWidth() * 2), 3, 7);
            for (int i = 0; i < arcs; i++) {
                RandomSource r = RandomSource.create(beat * 31 + i * 977L + e.getId());
                if (r.nextFloat() < 0.35F) continue;
                arc(pose, vc, r, p, e.getBbWidth() * 0.5F + 0.08F, e.getBbHeight());
            }
        }
    }

    private static void arc(PoseStack pose, VertexConsumer vc, RandomSource r, Vec3 p, float rad, float h) {
        float a = r.nextFloat() * Mth.TWO_PI, y = r.nextFloat() * h;
        float da = (0.5F + r.nextFloat() * 0.9F) * (r.nextBoolean() ? 1 : -1), dy = (r.nextFloat() - 0.5F) * h * 0.7F;
        int n = 5;
        Vec3 prev = null;
        for (int i = 0; i <= n; i++) {
            float k = i / (float) n, bend = i == 0 || i == n ? 0 : 1;
            float aa = a + da * k + (r.nextFloat() - 0.5F) * 0.35F * bend;
            float yy = Mth.clamp(y + dy * k + (r.nextFloat() - 0.5F) * 0.3F * bend, 0.02F, h * 1.05F);
            float d = rad * (1F + 0.35F * bend * r.nextFloat());
            Vec3 q = p.add(Mth.cos(aa) * d, yy, Mth.sin(aa) * d);
            if (prev != null) {
                ribbon(pose, vc, prev, q, 0.055F, 0x5A6CFF, 90);
                ribbon(pose, vc, prev, q, 0.018F, 0xEAF4FF, 235);
            }
            prev = q;
        }
    }

    /** カメラ（原点）を向く細い帯 */
    static void ribbon(PoseStack pose, VertexConsumer vc, Vec3 a, Vec3 b, float w, int rgb, int alpha) {
        Vec3 side = b.subtract(a).cross(a.add(b).scale(0.5));
        if (side.lengthSqr() < 1.0E-8) return;
        side = side.normalize().scale(w * 0.5);
        int c = alpha << 24 | rgb;
        PoseStack.Pose m = pose.last();
        for (Vec3 v : new Vec3[] {a.add(side), a.subtract(side), b.subtract(side), b.add(side)}) vc.addVertex(m, (float) v.x, (float) v.y, (float) v.z).setColor(c);
    }
}
