package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.ninja.Aim;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 相手探し。{@code who} を渡すものはすべて {@link Allies#canHarm} で絞り、距離は相手の中心ではなく
 * 当たり判定の箱までで測る（大きな相手の足元でも当たる）。両サイドで使える。
 */
public final class Targets {
    /** 線・掃引の結果。entity が null なら地形か空振り */
    public record Trace(Vec3 pos, @Nullable LivingEntity entity, @Nullable BlockHitResult block) {
        public boolean hitBlock() {
            return block != null;
        }
    }

    private Targets() {}

    // ------------------------------------------------------------ 範囲

    public static List<LivingEntity> sphere(@Nullable Entity who, Level level, Vec3 center, double radius) {
        double r2 = radius * radius;
        return level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, radius * 2, radius * 2, radius * 2),
            t -> t.getBoundingBox().distanceToSqr(center) <= r2 && Allies.canHarm(who, t));
    }

    /** 足元 base から上へ height の円柱 */
    public static List<LivingEntity> cylinder(@Nullable Entity who, Level level, Vec3 base, double radius, double height) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(base.x - radius, base.y, base.z - radius, base.x + radius, base.y + height, base.z + radius), t -> {
            double d = horizontalDistance(t.getBoundingBox(), base);
            return d <= radius && Allies.canHarm(who, t);
        });
    }

    public static List<LivingEntity> box(@Nullable Entity who, Level level, AABB box) {
        return level.getEntitiesOfClass(LivingEntity.class, box, t -> Allies.canHarm(who, t));
    }

    /**
     * 扇（円錐）。壁の向こうは除く。
     * @param halfAngle 中心線からの角度（度）。相手の幅の分は自動でゆるめる
     */
    public static List<LivingEntity> cone(LivingEntity who, Vec3 origin, Vec3 dir, double range, double halfAngle) {
        Vec3 d = dir.normalize();
        List<LivingEntity> list = who.level().getEntitiesOfClass(LivingEntity.class, coneBounds(origin, d, range, halfAngle), t -> {
            AABB bb = t.getBoundingBox();
            if (bb.distanceToSqr(origin) > range * range || !Allies.canHarm(who, t)) return false;
            return bb.contains(origin) || angleTo(origin, d, bb) <= halfAngle;
        });
        list.removeIf(t -> !lineOfSight(who.level(), origin, t));
        return list;
    }

    private static AABB coneBounds(Vec3 o, Vec3 d, double range, double halfAngle) {
        double side = halfAngle >= 90 ? range : Math.min(range, range * Math.sin(Math.toRadians(halfAngle)) + 1.5);
        return new AABB(o, o.add(d.scale(range))).inflate(side);
    }

    /** 向き dir から箱までの角度（度）。箱の見かけの大きさを差し引く */
    public static double angleTo(Vec3 origin, Vec3 dir, AABB bb) {
        Vec3 c = bb.getCenter().subtract(origin);
        double len = c.length();
        if (len < 1.0E-3) return 0;
        double a = Math.toDegrees(Math.acos(Mth.clamp(c.dot(dir) / len, -1, 1)));
        double size = Math.toDegrees(Math.atan2(Math.max(bb.getXsize(), bb.getYsize()) * 0.5, len));
        return Math.max(0, a - size);
    }

    /** 太さ radius の線分に触れる相手を、手前から順に返す */
    public static List<LivingEntity> capsule(@Nullable Entity who, Level level, Vec3 from, Vec3 to, double radius) {
        List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(radius + 0.1),
            t -> sweep(t.getBoundingBox(), from, to, radius) >= 0 && Allies.canHarm(who, t));
        if (list.size() > 1) list.sort(Comparator.comparingDouble(t -> sweep(t.getBoundingBox(), from, to, radius)));
        return list;
    }

    /** 太さのある線分が箱に触れる位置 0..1。触れなければ -1 */
    public static double sweep(AABB bb, Vec3 from, Vec3 to, double radius) {
        AABB grown = bb.inflate(radius);
        if (grown.contains(from)) return 0;
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        double t0 = 0, t1 = 1;
        double[] lo = {grown.minX - from.x, grown.minY - from.y, grown.minZ - from.z};
        double[] hi = {grown.maxX - from.x, grown.maxY - from.y, grown.maxZ - from.z};
        for (int i = 0; i < 3; i++) {
            double d = i == 0 ? dx : i == 1 ? dy : dz;
            if (Math.abs(d) < 1.0E-9) {
                if (lo[i] > 0 || hi[i] < 0) return -1;
                continue;
            }
            double a = lo[i] / d, b = hi[i] / d;
            if (a > b) {
                double s = a;
                a = b;
                b = s;
            }
            t0 = Math.max(t0, a);
            t1 = Math.min(t1, b);
            if (t0 > t1) return -1;
        }
        return t0;
    }

    // ------------------------------------------------------------ 照準

    /** 視線（Aim）の先にいる相手・地形。radius は当てやすさの太さ */
    public static Trace ray(LivingEntity who, double range, double radius) {
        Vec3 eye = who.getEyePosition();
        return ray(who, eye, Aim.direction(who, range), range, radius);
    }

    public static Trace ray(LivingEntity who, Vec3 from, Vec3 dir, double range, double radius) {
        Vec3 end = from.add(dir.normalize().scale(range));
        BlockHitResult block = who.level().clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
        boolean blocked = block.getType() != HitResult.Type.MISS;
        Vec3 stop = blocked ? block.getLocation() : end;
        LivingEntity best = null;
        double at = 2;
        for (LivingEntity t : who.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, stop).inflate(radius + 0.1), t -> Allies.canHarm(who, t))) {
            double k = sweep(t.getBoundingBox(), from, stop, radius);
            if (k >= 0 && k < at) {
                at = k;
                best = t;
            }
        }
        if (best != null) return new Trace(from.lerp(stop, at), best, null);
        return new Trace(stop, null, blocked ? block : null);
    }

    /**
     * 弾を収束させる点。照準の先に相手がいればその位置、いなければ地形（無ければ range 先）。
     * 手から出た弾がこの点を通るように撃てば、一人称でも三人称でも照準どおりに当たる。
     */
    public static Vec3 aimPoint(LivingEntity who, double range) {
        Trace t = ray(who, range, 0.25);
        if (t.entity == null) return t.pos;
        // 箱の表面ではなく、視線上で相手の中心に最も近い点を狙う
        Vec3 eye = who.getEyePosition();
        Vec3 dir = t.pos.subtract(eye);
        double len = dir.length();
        if (len < 1.0E-3) return t.entity.getBoundingBox().getCenter();
        dir = dir.scale(1 / len);
        double along = Math.max(len, t.entity.getBoundingBox().getCenter().subtract(eye).dot(dir));
        return eye.add(dir.scale(along));
    }

    /**
     * 狙いのゆるい自動補正: 固定中の相手 → 照準に最も近い相手。
     * @param halfAngle 許す角度（度）。体術は 60、追尾弾は 12〜25 が目安
     */
    @Nullable
    public static LivingEntity inView(LivingEntity who, double range, double halfAngle) {
        Vec3 eye = who.getEyePosition();
        if (who.level().getEntity(Aim.lockedTarget(who)) instanceof LivingEntity locked && Allies.canHarm(who, locked)
            && locked.getBoundingBox().distanceToSqr(eye) <= range * range) return locked;
        Vec3 dir = Aim.direction(who, Math.max(range, 24));
        LivingEntity best = null;
        double score = Double.MAX_VALUE;
        for (LivingEntity t : who.level().getEntitiesOfClass(LivingEntity.class, coneBounds(eye, dir, range, halfAngle), t -> Allies.canHarm(who, t))) {
            AABB bb = t.getBoundingBox();
            double dist = Math.sqrt(bb.distanceToSqr(eye));
            if (dist > range) continue;
            double angle = angleTo(eye, dir, bb);
            // すぐ目の前の相手は角度が大きく出るのでゆるめる
            if (angle > halfAngle + Math.max(0, 1.5 - dist) * 40) continue;
            double s = angle / halfAngle + dist / range * 0.8;
            if (s < score && lineOfSight(who.level(), eye, t)) {
                score = s;
                best = t;
            }
        }
        return best;
    }

    // ------------------------------------------------------------ その他

    @Nullable
    public static LivingEntity nearest(Level level, Vec3 pos, double radius, Predicate<LivingEntity> filter) {
        LivingEntity best = null;
        double d = radius * radius;
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(pos, radius * 2, radius * 2, radius * 2), filter)) {
            double k = t.getBoundingBox().distanceToSqr(pos);
            if (k < d) {
                d = k;
                best = t;
            }
        }
        return best;
    }

    /** 連鎖: first から、jump 以内の近い相手へ次々に移る。first を含めて最大 count 体、同じ相手には戻らない */
    public static List<LivingEntity> chain(LivingEntity who, LivingEntity first, int count, double jump) {
        List<LivingEntity> out = new ArrayList<>(count);
        out.add(first);
        LivingEntity at = first;
        while (out.size() < count) {
            Vec3 from = center(at);
            LivingEntity next = nearest(who.level(), from, jump, t -> !out.contains(t) && Allies.canHarm(who, t) && lineOfSight(who.level(), from, t));
            if (next == null) break;
            out.add(next);
            at = next;
        }
        return out;
    }

    public static Vec3 center(Entity e) {
        return new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ());
    }

    /** 目か胴のどちらかが見えていれば通る */
    public static boolean lineOfSight(Level level, Vec3 from, Entity to) {
        return clear(level, from, center(to), to) || clear(level, from, to.getEyePosition(), to);
    }

    public static boolean clear(Level level, Vec3 from, Vec3 to, Entity ignore) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, ignore)).getType() == HitResult.Type.MISS;
    }

    public static double horizontalDistance(AABB bb, Vec3 p) {
        double dx = Math.max(0, Math.max(bb.minX - p.x, p.x - bb.maxX));
        double dz = Math.max(0, Math.max(bb.minZ - p.z, p.z - bb.maxZ));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * (x, z) の地面の高さ。y から上へ up、下へ down の範囲で、立てる面を探す。
     * 液体の水面も「地面」とみなす。見つからなければ NaN。足場の草や雪の薄い層は無視する。
     */
    public static double groundY(Level level, double x, double y, double z, int up, int down) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        if (!level.hasChunkAt(p)) return Double.NaN;
        double top = surface(level, p);
        if (!Double.isNaN(top)) {
            // 埋まっている: 上へ抜ける所まで登る
            for (int i = 0; i < up; i++) {
                p.move(Direction.UP);
                double t = surface(level, p);
                if (Double.isNaN(t)) return top;
                top = t;
            }
            return Double.NaN;
        }
        for (int i = 0; i < down; i++) {
            p.move(Direction.DOWN);
            double t = surface(level, p);
            if (!Double.isNaN(t)) return t;
        }
        return Double.NaN;
    }

    /** そのマスに立てる面があればその高さ、無ければ NaN */
    private static double surface(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir()) return Double.NaN;
        if (!s.getFluidState().isEmpty()) return p.getY() + s.getFluidState().getHeight(level, p);
        VoxelShape shape = s.getCollisionShape(level, p, CollisionContext.empty());
        return shape.isEmpty() ? Double.NaN : p.getY() + shape.max(Direction.Axis.Y);
    }

    /** プレイヤーから見て「目の前に敵がいる」か。体術の入力を採掘より優先するかどうかの判断に使う */
    public static boolean enemyAhead(Player player, double range) {
        return inView(player, range, 55) != null;
    }
}
