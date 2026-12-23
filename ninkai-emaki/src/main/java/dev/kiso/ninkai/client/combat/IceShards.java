package dev.kiso.ninkai.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kiso.ninkai.client.fx.FxContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 氷が割れた時に飛び散る結晶のかけら */
final class IceShards {
    private static final List<Shard> SHARDS = new ArrayList<>();

    private IceShards() {}

    private static final class Shard {
        Vec3 pos, old, vel;
        final Vector3f axis;
        final float len, spin;
        final int life;
        int age;

        Shard(Vec3 pos, Vec3 vel, RandomSource r, float len) {
            this.pos = this.old = pos;
            this.vel = vel;
            this.len = len;
            this.axis = new Vector3f(r.nextFloat() - 0.5F, r.nextFloat() - 0.5F, r.nextFloat() - 0.5F).normalize();
            this.spin = 0.2F + r.nextFloat() * 0.5F;
            this.life = 14 + r.nextInt(14);
        }
    }

    static void spawn(FxContext c, int n, double w, double h) {
        for (int i = 0; i < n && SHARDS.size() < 300; i++) {
            double a = c.random.nextDouble() * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 at = c.pos.add(out.scale(w * 0.5)).add(0, c.random.nextDouble() * h, 0);
            Vec3 v = out.scale(0.12 + c.random.nextDouble() * 0.22).add(c.dir.scale(0.12)).add(0, 0.1 + c.random.nextDouble() * 0.25, 0);
            SHARDS.add(new Shard(at, v, c.random, (float) (0.16 + c.random.nextDouble() * 0.3 * Math.max(0.8, w))));
        }
    }

    static void tick() {
        SHARDS.removeIf(s -> {
            s.old = s.pos;
            s.vel = s.vel.multiply(0.96, 0.96, 0.96).add(0, -0.045, 0);
            s.pos = s.pos.add(s.vel);
            return ++s.age >= s.life;
        });
    }

    static void clear() {
        SHARDS.clear();
    }

    static void render(PoseStack pose, MultiBufferSource buffers, Vec3 cam, float partial) {
        if (SHARDS.isEmpty()) return;
        var vc = buffers.getBuffer(RenderType.entityTranslucent(IceRenderer.ICE));
        for (Shard s : SHARDS) {
            Vec3 p = s.old.lerp(s.pos, partial);
            float k = Mth.clamp((s.life - s.age - partial) / 7F, 0F, 1F);
            pose.pushPose();
            pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            pose.mulPose(new Quaternionf().rotateAxis((s.age + partial) * s.spin, s.axis));
            int light = LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(p));
            IceRenderer.crystal(pose.last(), vc, new Vector3f(0, -s.len * 0.5F, 0), new Vector3f(0, 1, 0), s.len * k, s.len * 0.24F * k, light, s.spin, 0.8F);
            pose.popPose();
        }
    }
}
