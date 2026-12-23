package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.combat.net.DebrisPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 地形が砕けた時に飛び散るブロック片。回転しながら飛び、地面で跳ね、縮んで消える。 */
public final class DebrisRenderer {
    private static final int MAX = 420;
    private static final List<Chunk> CHUNKS = new ArrayList<>();

    private DebrisRenderer() {}

    private static final class Chunk {
        final BlockState state;
        final Vector3f axis;
        final float size, spin;
        Vec3 pos, old, vel;
        float angle, angleO, spinK = 1;
        int age;
        final int life;
        boolean rest;

        Chunk(BlockState state, Vec3 pos, Vec3 vel, RandomSource r) {
            this.state = state;
            this.pos = this.old = pos;
            this.vel = vel;
            this.size = 0.22F + r.nextFloat() * r.nextFloat() * 0.62F;
            this.axis = new Vector3f(r.nextFloat() - 0.5F, r.nextFloat() - 0.5F, r.nextFloat() - 0.5F).normalize();
            this.spin = (0.25F + r.nextFloat() * 0.4F) / (0.5F + size);
            this.life = 34 + r.nextInt(26);
        }

        void tick(ClientLevel level) {
            age++;
            old = pos;
            angleO = angle;
            if (rest) return;
            angle += spin * spinK;
            vel = vel.multiply(0.985, 0.985, 0.985).add(0, -0.052, 0);
            Vec3 next = pos.add(vel);
            float r = size * 0.42F;
            BlockPos b = BlockPos.containing(next.x, next.y - r, next.z);
            var shape = level.getBlockState(b).getCollisionShape(level, b);
            double top = shape.isEmpty() ? Double.NEGATIVE_INFINITY : b.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (vel.y < 0 && next.y - r < top && age > 3) {
                double bounce = -vel.y * 0.36;
                next = new Vec3(next.x, Math.max(pos.y, top + r), next.z);
                if (bounce < 0.07) {
                    rest = true;
                    next = new Vec3(next.x, top + r, next.z);
                } else {
                    dust(level, next, 2);
                }
                vel = new Vec3(vel.x * 0.55, bounce, vel.z * 0.55);
                spinK *= 0.6F;
            }
            pos = next;
            if (age < 14 && size > 0.4F && age % 3 == 0) dust(level, pos, 1);
        }

        void dust(ClientLevel level, Vec3 p, int n) {
            for (int i = 0; i < n; i++) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), p.x, p.y, p.z, vel.x * 0.4, 0.05, vel.z * 0.4);
            }
        }
    }

    public static void handle(DebrisPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        RandomSource r = level.random;
        boolean aimed = p.dir().lengthSqr() > 1.0E-4;
        Vec3 dir = aimed ? p.dir().normalize() : Vec3.ZERO;
        for (DebrisPayload.Piece x : p.pieces()) {
            Vec3 at = Vec3.atCenterOf(x.pos());
            Vec3 out = at.subtract(p.origin()).multiply(1, 0.3, 1);
            out = out.lengthSqr() < 0.01 ? new Vec3(r.nextGaussian(), 0, r.nextGaussian()).normalize() : out.normalize();
            for (int k = 0; k < 2; k++) {
                double s = p.speed() * (0.45 + r.nextDouble() * 0.8);
                Vec3 v = aimed ? dir.scale(s).add(out.scale(s * 0.3)).add(0, 0.16 + r.nextDouble() * 0.2, 0)
                    : out.scale(s * 0.62).add(0, s * (0.55 + r.nextDouble() * 0.75), 0);
                v = v.add(r.nextGaussian() * 0.05, r.nextGaussian() * 0.04, r.nextGaussian() * 0.05);
                if (CHUNKS.size() >= MAX) CHUNKS.remove(0);
                CHUNKS.add(new Chunk(x.state(), at.add((r.nextDouble() - 0.5) * 0.5, 0.3, (r.nextDouble() - 0.5) * 0.5), v, r));
            }
            for (int k = 0; k < 4; k++) {
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, x.state()), at.x + r.nextDouble() - 0.5, at.y + 0.6, at.z + r.nextDouble() - 0.5,
                    out.x * 0.2, 0.25, out.z * 0.2);
            }
        }
    }

    static void tick(ClientLevel level) {
        for (int i = CHUNKS.size() - 1; i >= 0; i--) {
            Chunk c = CHUNKS.get(i);
            c.tick(level);
            if (c.age >= c.life) CHUNKS.remove(i);
        }
    }

    static void clear() {
        CHUNKS.clear();
    }

    static void render(PoseStack pose, MultiBufferSource buffers, Vec3 cam, float partial) {
        if (CHUNKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        for (Chunk c : CHUNKS) {
            if (c.state.getRenderShape() != RenderShape.MODEL) continue;
            Vec3 p = c.old.lerp(c.pos, partial);
            float shrink = Mth.clamp((c.life - c.age - partial) / 8F, 0F, 1F) * c.size;
            if (shrink <= 0.01F) continue;
            pose.pushPose();
            pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            pose.mulPose(new Quaternionf().rotateAxis(Mth.lerp(partial, c.angleO, c.angle), c.axis));
            pose.scale(shrink, shrink, shrink);
            pose.translate(-0.5F, -0.5F, -0.5F);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, p.y + 0.3, p.z));
            mc.getBlockRenderer().renderSingleBlock(c.state, pose, buffers, light, OverlayTexture.NO_OVERLAY,
                net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null);
            pose.popPose();
        }
    }
}
