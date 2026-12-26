package dev.kiso.ninkai.ninja;

import dev.kiso.ninkai.mobility.AimData;
import java.util.Optional;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 術者が「どこを狙っているか」。画面中央の照準が指す場所と、術・忍具が当たる場所を、一人称でも肩越しでも一致させる。
 *
 * <p>肩越しではカメラが目から離れているので、クライアントは「カメラ位置 − 目の位置」だけを送り、向きは通常の視線を使う。
 * サーバーがその視線を自分で地形に当てるため、偽の照準点で壁越しに撃つことはできない。
 * モブ（NPC・分身・ボス）は、狙っている相手の胴を照準とみなす。
 */
public final class Aim {
    /** 視線が目からこれ以上離れていたら信用しない（肩越しのずれは1ブロック未満） */
    private static final double MAX_SIDE = 2.0;
    /** 化身をまとう間は、大きな踊り手の目の高さから見る */
    private static final double KESHIN_SIDE = 9.0;

    private Aim() {}

    /** 照準の線の始点。目の真横（肩の位置）にあり、カメラと体の間にある物は飛ばされる */
    public static Vec3 origin(LivingEntity who) {
        Vec3 eye = who.getEyePosition();
        Vec3 off = who instanceof Player ? AimData.offset(who) : Vec3.ZERO;
        if (off.lengthSqr() < 1.0E-6) return eye;
        Vec3 look = who.getLookAngle();
        Vec3 side = off.subtract(look.scale(off.dot(look)));
        double most = side.lengthSqr() > MAX_SIDE * MAX_SIDE && dev.kiso.ninkai.keshin.KeshinState.worn(who) ? KESHIN_SIDE : MAX_SIDE;
        if (side.lengthSqr() > most * most) return eye;
        // 肩の先が壁の中・壁の向こうなら、手前まで引き戻す
        HitResult hit = clip(who, eye, eye.add(side));
        return hit.getType() == HitResult.Type.MISS ? eye.add(side) : eye.add(side.scale(Math.max(0, hit.getLocation().distanceTo(eye) / side.length() - 0.1)));
    }

    /** 照準の線の向き（正規化済み） */
    public static Vec3 look(LivingEntity who) {
        LivingEntity t = mobTarget(who);
        return t == null ? who.getLookAngle() : t.getBoundingBox().getCenter().subtract(who.getEyePosition()).normalize();
    }

    /** 照準点（地形に当たる点、または maxRange 先）。エンティティへの吸着はしない */
    public static Vec3 point(LivingEntity who, double maxRange) {
        Vec3 from = origin(who);
        return clip(who, from, from.add(look(who).scale(maxRange))).getLocation();
    }

    /** 目の位置から照準点への向き */
    public static Vec3 direction(LivingEntity who, double maxRange) {
        return direction(who, who.getEyePosition(), maxRange);
    }

    /** 弾の発射点 from から照準点への向き。手や口から出る弾はこれを使うと、画面中央へ収束する */
    public static Vec3 direction(LivingEntity who, Vec3 from, double maxRange) {
        Entity e = entity(who, maxRange, 0.15, x -> true);
        Vec3 look = look(who);
        Vec3 to = e != null ? hitPoint(who, e, maxRange) : point(who, maxRange);
        Vec3 d = to.subtract(from);
        // 照準点が手の真横や背後になる至近距離では、視線をそのまま使う
        return d.lengthSqr() < 0.5 || d.normalize().dot(look) < 0.35 ? look : d.normalize();
    }

    private static Vec3 hitPoint(LivingEntity who, Entity e, double range) {
        Vec3 a = origin(who);
        return e.getBoundingBox().inflate(0.15).clip(a, a.add(look(who).scale(range))).orElse(e.getBoundingBox().getCenter());
    }

    /**
     * 照準の線上で最も手前にいる、攻撃できる相手。地形に遮られていれば null。
     * @param margin 当たり判定を太らせる量。0.3 で「だいたい照準の先」、1.0 で甘め
     */
    @Nullable
    public static Entity entity(LivingEntity who, double maxRange, double margin, Predicate<Entity> filter) {
        Vec3 a = origin(who);
        Vec3 b = point(who, maxRange);
        AABB area = new AABB(a, b).inflate(margin + 1);
        Entity best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : who.level().getEntities(who, area, x -> x.isPickable() && !x.isSpectator() && !x.isPassengerOfSameVehicle(who) && filter.test(x))) {
            AABB box = e.getBoundingBox().inflate(margin);
            Optional<Vec3> hit = box.clip(a, b);
            double d = box.contains(a) ? 0 : hit.map(a::distanceToSqr).orElse(Double.MAX_VALUE);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    /** 固定中（ロックオン）の相手 → 照準の先の相手、の順に、術が狙うべき相手を返す。誰もいなければ null */
    @Nullable
    public static LivingEntity target(LivingEntity who, double maxRange) {
        LivingEntity t = mobTarget(who);
        if (t != null) return t;
        if (who.level().getEntity(lockedTarget(who)) instanceof LivingEntity l && l.distanceToSqr(who) <= maxRange * maxRange) return l;
        return entity(who, maxRange, 0.6, e -> e instanceof LivingEntity) instanceof LivingEntity l ? l : null;
    }

    /** ロックオン中の相手のID。無ければ -1。死亡・離れすぎ・真後ろの相手は返さない */
    public static int lockedTarget(LivingEntity who) {
        if (!(who instanceof Player)) {
            LivingEntity t = mobTarget(who);
            return t == null ? -1 : t.getId();
        }
        int id = AimData.locked(who);
        if (id < 0 || !(who.level().getEntity(id) instanceof LivingEntity t) || !t.isAlive() || t == who) return -1;
        Vec3 d = t.getBoundingBox().getCenter().subtract(who.getEyePosition());
        double dist = d.length();
        return dist > 64 || dist > 4 && d.scale(1 / dist).dot(who.getLookAngle()) < Mth.cos(100 * Mth.DEG_TO_RAD) ? -1 : id;
    }

    @Nullable
    private static LivingEntity mobTarget(LivingEntity who) {
        return who instanceof Mob m && m.getTarget() != null && m.getTarget().isAlive() ? m.getTarget() : null;
    }

    private static HitResult clip(LivingEntity who, Vec3 a, Vec3 b) {
        return who.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
    }
}
