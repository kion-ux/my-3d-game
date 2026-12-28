package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.mobility.Mobility;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 足運びと跳躍の計算 */
public final class Steps {
    private Steps() {}

    public static void still(Mob me) {
        me.getMoveControl().strafe(0F, 0F);
        me.setZza(0F);
        me.setXxa(0F);
    }

    /** その場で、体ごと at のほうへゆっくり向く */
    public static void turn(Mob me, Vec3 at, float speed) {
        double dx = at.x - me.getX(), dz = at.z - me.getZ();
        if (dx * dx + dz * dz < 0.05) return;
        float yaw = Mth.approachDegrees(me.yBodyRot, (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), speed);
        me.setYRot(yaw);
        me.yBodyRot = yaw;
    }

    public static Vec3 flat(Vec3 v) {
        Vec3 f = new Vec3(v.x, 0, v.z);
        return f.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : f.normalize();
    }

    public static Vec3 to(LivingEntity a, LivingEntity b) {
        return flat(b.position().subtract(a.position()));
    }

    public static Vec3 side(Vec3 d) {
        return new Vec3(-d.z, 0, d.x);
    }

    public static void face(Mob me, Vec3 at) {
        double dx = at.x - me.getX(), dz = at.z - me.getZ(), dy = at.y - me.getEyeY();
        if (dx * dx + dz * dz < 0.001) return;
        float yaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        me.setYRot(yaw);
        me.yBodyRot = yaw;
        me.setYHeadRot(yaw);
        me.setXRot((float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG));
    }

    /** 相手を見たまま goal へ寄る。近い間合いの足運び */
    public static void sidle(Shinobi me, LivingEntity foe, Vec3 goal, float speed) {
        me.getNavigation().stop();
        Vec3 d = goal.subtract(me.position());
        double len = Math.sqrt(d.x * d.x + d.z * d.z);
        me.getLookControl().setLookAt(foe, 40F, 40F);
        float want = (float) (Mth.atan2(-(foe.getX() - me.getX()), foe.getZ() - me.getZ()) * Mth.RAD_TO_DEG);
        me.setYRot(Mth.approachDegrees(me.getYRot(), want, 22F));
        me.yBodyRot = me.getYRot();
        if (len < 0.35) {
            me.getMoveControl().strafe(0F, 0F);
            return;
        }
        float k = speed * (float) Math.min(1.0, len / 1.2);
        double yaw = me.getYRot() * Mth.DEG_TO_RAD, nx = d.x / len, nz = d.z / len;
        double f = -Math.sin(yaw) * nx + Math.cos(yaw) * nz, r = Math.cos(yaw) * nx + Math.sin(yaw) * nz;
        me.getMoveControl().strafe((float) f * k, (float) r * k);
    }

    // ------------------------------------------------------------ 立てる場所

    public static boolean fits(Mob me, Vec3 at) {
        AABB b = me.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(at).deflate(0.01);
        return me.level().hasChunkAt(BlockPos.containing(at)) && me.level().noBlockCollision(me, b) && !me.level().containsAnyLiquid(b);
    }

    /** at の真上・真下の地面へ合わせる。立てなければ null */
    @Nullable
    public static Vec3 ground(Mob me, Vec3 at, double up, double down) {
        BlockHitResult h = me.level().clip(new ClipContext(at.add(0, up, 0), at.add(0, -down, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, me));
        if (h.getType() != HitResult.Type.BLOCK || h.isInside() || h.getDirection() != net.minecraft.core.Direction.UP || !me.level().getFluidState(h.getBlockPos()).isEmpty()) return null;
        var state = me.level().getBlockState(h.getBlockPos());
        if (state.is(net.minecraft.tags.BlockTags.FIRE) || state.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || state.is(net.minecraft.tags.BlockTags.CAMPFIRES) || state.is(net.minecraft.world.level.block.Blocks.CACTUS)) return null;
        Vec3 v = new Vec3(at.x, h.getLocation().y, at.z);
        return fits(me, v) ? v : null;
    }

    public static boolean clear(Mob me, Vec3 a, Vec3 b) {
        return me.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me)).getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------ 跳ぶ

    /** 跳んで to に着くための初速と、着くまでの tick */
    public record Jump(Vec3 velocity, int ticks) {}

    /** @param apex 高い方の足場から、頂がどれだけ上か */
    @Nullable
    public static Jump arc(Vec3 from, Vec3 to, double apex) {
        double peak = Math.max(0, to.y - from.y) + apex, g = 0.08;
        for (double vy = 0.24; vy < 1.75; vy += 0.02) {
            double y = 0, v = vy;
            int t = 0;
            while (v > 0) {
                y += v;
                v = (v - g) * 0.98;
                t++;
            }
            if (y < peak) continue;
            double end = to.y - from.y;
            while (y > end && t < 90) {
                y += v;
                v = (v - g) * 0.98;
                t++;
            }
            Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
            double run = d.length() / ((1 - Math.pow(0.91, t)) / 0.09);
            if (run > 1.7) return null;
            return new Jump(d.lengthSqr() < 1.0E-4 ? new Vec3(0, vy, 0) : d.normalize().scale(run).add(0, vy, 0), t);
        }
        return null;
    }

    public static void jump(Shinobi me, Jump j) {
        me.getNavigation().stop();
        still(me);
        me.setOnGround(false);
        Mobility.launch(me, j.velocity(), j.ticks() + 20);
        me.hurtMarked = true;
    }

    /** 相手より 2〜6 高く、見通しの利く足場（屋根・塀・枝の上） */
    @Nullable
    public static Vec3 perch(Shinobi me, LivingEntity foe) {
        RandomSource r = me.getRandom();
        Vec3 best = null;
        double score = 0;
        for (int i = 0; i < 26; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 5 + r.nextDouble() * 8;
            Vec3 at = new Vec3(Mth.floor(foe.getX() + Math.cos(a) * d) + 0.5, foe.getY() + 7, Mth.floor(foe.getZ() + Math.sin(a) * d) + 0.5);
            Vec3 v = ground(me, at, 0, 5);
            if (v == null) continue;
            double h = v.y - foe.getY(), mine = Math.sqrt(v.distanceToSqr(me.position()));
            if (h < 1.9 || mine > 13 || mine < 2 || v.y - me.getY() > 7.5) continue;
            if (!clear(me, v.add(0, 1.6, 0), foe.getEyePosition())) continue;
            double s = h + r.nextDouble() * 2 - mine * 0.15;
            if (s > score) {
                score = s;
                best = v;
            }
        }
        return best;
    }

    /** まわりの壁を一つ蹴って行ける時の、蹴る点 */
    @Nullable
    public static Vec3 kickWall(Shinobi me, Vec3 toward) {
        Vec3 d = flat(toward.subtract(me.position()));
        Vec3 from = me.position().add(0, 2.4, 0);
        for (double turn : new double[] {35, -35, 60, -60, 85, -85}) {
            Vec3 w = d.yRot((float) Math.toRadians(turn));
            BlockHitResult h = me.level().clip(new ClipContext(from, from.add(w.scale(5)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, me));
            if (h.getType() != HitResult.Type.BLOCK || h.getDirection().getAxis().isVertical() || h.getLocation().distanceTo(from) < 1.6) continue;
            Vec3 at = h.getLocation().subtract(0, 0.6, 0).add(Vec3.atLowerCornerOf(h.getDirection().getNormal()).scale(0.42));
            if (fits(me, at) && clear(me, me.position().add(0, 1, 0), at)) return at;
        }
        return null;
    }

    public static boolean inWater(LivingEntity e) {
        return e.isInWater() || e.isEyeInFluid(FluidTags.LAVA) || e.isInLava();
    }
}
