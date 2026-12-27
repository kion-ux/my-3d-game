package dev.kiso.ninkai.client.input.move;

import dev.kiso.ninkai.client.camera.LockOn;
import dev.kiso.ninkai.mobility.LeafPass;
import dev.kiso.ninkai.mobility.MobilityConfig;
import dev.kiso.ninkai.mobility.wire.WireKind;
import dev.kiso.ninkai.mobility.wire.WireRules;
import dev.kiso.ninkai.ninja.Aim;
import javax.annotation.Nullable;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 鉤を掛ける所を探す。視線のまわりへ扇のように線を飛ばし、高く・前にあり・振り子になる所を選ぶ。 */
public final class WireSearch {
    /** @param at 鉤の先（面からわずかに外） */
    public record Spot(WireKind kind, Vec3 at, BlockPos block, @Nullable LivingEntity entity, double score) {}

    /** 視線からの横のずれ（度） */
    private static final double[] YAW = {0, -6, 6, -12, 12, -18, 18, -25, 25, -34, 34};
    /** 視線からの縦のずれ（度, 上が正）。上ほど細かく広い */
    private static final double[] PITCH = {0, 7, 14, 21, 28, 36, 45, -8};

    private WireSearch() {}

    /** 糸引きの相手。照準固定の相手か、照準の先の生き物 */
    @Nullable
    static Spot enemy(LocalPlayer p) {
        double range = Math.min(32, MobilityConfig.wireRange());
        LivingEntity t = null;
        if (Aim.entity(p, range, 0.45, e -> WireRules.target(p, e)) instanceof LivingEntity l) t = l;
        if (t == null && LockOn.target() != null && WireRules.target(p, LockOn.target())) {
            Vec3 d = WireRules.chest(LockOn.target()).subtract(p.getEyePosition());
            if (d.length() < range && d.normalize().dot(p.getLookAngle()) > 0.93) t = LockOn.target();
        }
        if (t == null || t.distanceTo(p) < 3 || !clear(p, WireRules.grip(p), WireRules.chest(t))) return null;
        return new Spot(WireKind.ENTITY, WireRules.chest(t), t.blockPosition(), t, 1);
    }

    /**
     * @param hand 使う手（0=右 1=左）。その側にある所を好む
     * @param strict 真に手の側だけを探す（両の糸で左右に掛ける時）
     */
    @Nullable
    static Spot find(LocalPlayer p, int hand, boolean strict) {
        double range = MobilityConfig.wireRange();
        Vec3 from = WireRules.grip(p), eye = p.getEyePosition(), motion = MoveEngine.motion();
        float yaw = p.getYRot(), pitch = p.getXRot();
        // 行きたい向き: 視線を主に、いまの勢いを少し混ぜる
        Vec3 want = Vec3.directionFromRotation(0, yaw).scale(1.0).add(new Vec3(motion.x, 0, motion.z).scale(0.35)).normalize();
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        double side = hand == 0 ? 1 : -1;
        Vec3 aimed = Aim.origin(p);
        Spot best = null;
        for (double dp : PITCH) {
            for (double dy : YAW) {
                if (strict && dy * side <= 0) continue;
                double spread = Math.sqrt(dy * dy + (dp > 0 ? dp * dp * 0.3 : dp * dp));
                if (spread > 38) continue;
                boolean centre = dp == 0 && dy == 0;
                Vec3 dir = Vec3.directionFromRotation(Mth.clamp(pitch - (float) dp, -89F, 89F), yaw + (float) dy), o = centre ? aimed : eye;
                Vec3 end = o.add(dir.scale(range));
                BlockHitResult r = p.level().clip(new ClipContext(o, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                // 目の前の茂みには掛けず、その向こうを見る
                if (r.getType() != HitResult.Type.MISS && r.getLocation().distanceToSqr(o) < 81 && p.level().getBlockState(r.getBlockPos()).getBlock() instanceof LeavesBlock) {
                    r = p.level().clip(new ClipContext(o, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, LeafPass.PIERCE));
                }
                if (r.getType() == HitResult.Type.MISS) continue;
                Vec3 n = Vec3.atLowerCornerOf(r.getDirection().getNormal()), at = r.getLocation().add(n.scale(0.06)), d = at.subtract(from);
                double dist = d.length(), high = d.y / Math.max(dist, 0.1), flat = Math.max(d.horizontalDistance(), 0.05);
                if (dist < 4 || dist > range) continue;
                boolean direct = centre && pitch < -4;
                if (high < 0.22 && !(direct && high > 0.05)) continue;
                double fwd = (d.x * want.x + d.z * want.z) / flat;
                if (fwd < -0.2 && !direct) continue;
                double lateral = (d.x * right.x + d.z * right.z) * side / Math.max(6, dist);
                double score = 1.15 * bell(high, 0.70, 0.30) + 0.55 * bell(dist, 21, 13) + 0.75 * fwd + 0.35 * Mth.clamp(lateral, -0.6, 0.6) + 0.35 * Mth.clamp(d.y / 18, 0, 1)
                    - spread / 38 * 0.75 + (r.getDirection().getAxis().isHorizontal() ? 0.06 : 0) + (direct ? 0.95 : 0);
                if (best != null && score <= best.score) continue;
                if (!clear(p, from, at)) continue;
                best = new Spot(WireKind.BLOCK, at, r.getBlockPos(), null, score);
            }
        }
        return best;
    }

    /** 空杭を打つ所: 進む向きの斜め上。壁の中には打たない */
    @Nullable
    static Spot peg(LocalPlayer p, int hand) {
        Vec3 from = WireRules.grip(p), look = Vec3.directionFromRotation(Mth.clamp(p.getXRot() - 34F, -72F, -30F), p.getYRot() + (hand == 0 ? 13F : -13F));
        Vec3 at = from.add(look.scale(17));
        BlockHitResult r = p.level().clip(new ClipContext(from, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, LeafPass.PIERCE));
        if (r.getType() != HitResult.Type.MISS) return null;
        return new Spot(WireKind.PEG, at, BlockPos.containing(at), null, 0);
    }

    private static double bell(double x, double centre, double width) {
        double t = (x - centre) / width;
        return Math.exp(-t * t * 0.5);
    }

    /** 手元から鉤の先まで、何にも遮られないか */
    static boolean clear(LocalPlayer p, Vec3 from, Vec3 to) {
        BlockHitResult r = p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, LeafPass.PIERCE));
        return r.getType() == HitResult.Type.MISS || r.getLocation().distanceToSqr(to) < 0.35 * 0.35;
    }
}
