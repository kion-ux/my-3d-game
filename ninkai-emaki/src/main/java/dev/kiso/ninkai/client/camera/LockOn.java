package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.client.input.MoveClientConfig;
import dev.kiso.ninkai.ninja.Aim;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 照準固定。視点が相手をやわらかく追い、マウスを払うと次の相手へ移る。 */
public final class LockOn {
    @Nullable private static LivingEntity target;
    private static double hidden;
    private static double flickX, flickY, flickRest;
    private static double lockedAt;
    /** 自分で視点を回している間（二重に拾わない） */
    private static boolean nudging;

    private LockOn() {}

    /** 固定中の相手。無ければ null */
    @Nullable
    public static LivingEntity target() {
        return target;
    }

    /** 固定してからの秒数（印の出現アニメ用） */
    static double age() {
        return CameraClock.seconds() - lockedAt;
    }

    public static void toggle() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        if (target != null) {
            clear();
            return;
        }
        LivingEntity t = pick(p, null, 0, 0);
        if (t != null) set(t);
        else p.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.15F, 0.7F);
    }

    private static void set(LivingEntity t) {
        target = t;
        hidden = 0;
        lockedAt = CameraClock.seconds();
        flickX = flickY = 0;
        flickRest = 0.28;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null) p.playSound(SoundEvents.CROSSBOW_LOADING_END.value(), 0.35F, 1.7F);
    }

    public static void clear() {
        target = null;
    }

    /** 視線に近く、近い相手ほど高く評価する。dirX/dirY が 0 でなければ、from から見てその方向にいる相手だけ */
    @Nullable
    private static LivingEntity pick(LocalPlayer p, @Nullable LivingEntity from, double dirX, double dirY) {
        double range = MoveClientConfig.LOCK_RANGE.get();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        List<LivingEntity> all = p.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye).inflate(range), candidate(p));
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : all) {
            if (e == from) continue;
            Vec3 d = center(e, 1F).subtract(eye);
            double dist = d.length();
            double angle = Math.toDegrees(Math.acos(Mth.clamp(d.scale(1 / dist).dot(look), -1, 1)));
            if (dist > range || !visible(p, e)) continue;
            double score;
            if (from == null) {
                if (angle > 32 && !(dist < 5 && angle < 75)) continue;
                score = angle + dist * 0.7;
            } else {
                double[] a = angles(eye, center(e, 1F)), b = angles(eye, center(from, 1F));
                double dx = Mth.wrapDegrees(a[0] - b[0]), dy = a[1] - b[1];
                double along = dx * dirX + dy * dirY;
                if (along < 1.5 || along > 80) continue;
                score = along + Math.abs(dx * dirY - dy * dirX) * 1.6 + dist * 0.3;
            }
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    private static Predicate<LivingEntity> candidate(LocalPlayer p) {
        return e -> e != p && e.isAlive() && !e.isSpectator() && !e.isInvisibleTo(p) && e.isPickable() && !(e instanceof ArmorStand)
            && !(e instanceof TamableAnimal t && t.isOwnedBy(p)) && !e.isAlliedTo(p) && !e.isPassengerOfSameVehicle(p);
    }

    private static boolean visible(LocalPlayer p, LivingEntity e) {
        return p.level().clip(new ClipContext(p.getEyePosition(), center(e, 1F), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS
            || p.hasLineOfSight(e);
    }

    static Vec3 center(LivingEntity e, float partial) {
        return e.getPosition(partial).add(0, e.getBbHeight() * 0.62, 0);
    }

    static void tick(Minecraft mc) {
        LivingEntity t = target;
        LocalPlayer p = mc.player;
        if (t == null || p == null) return;
        double range = MoveClientConfig.LOCK_RANGE.get() * 1.35 + 4;
        if (!t.isAlive() || t.isRemoved()) {
            LivingEntity next = MoveClientConfig.LOCK_CHAIN.get() ? nearest(p, t) : null;
            if (next != null) set(next);
            else clear();
            return;
        }
        hidden = visible(p, t) ? 0 : hidden + 1 / 20.0;
        if (t.level() != p.level() || t.distanceTo(p) > range || hidden > 2.0 || !p.isAlive()) clear();
    }

    /** 倒した相手の近くの、次の敵（こちらを狙っている・敵対的なものだけ。家畜へは移らない） */
    @Nullable
    private static LivingEntity nearest(LocalPlayer p, LivingEntity fallen) {
        return p.level().getEntitiesOfClass(LivingEntity.class, fallen.getBoundingBox().inflate(12), candidate(p)).stream()
            .filter(e -> e != fallen && e instanceof net.minecraft.world.entity.monster.Enemy && visible(p, e))
            .min(Comparator.comparingDouble(e -> e.distanceToSqr(fallen) + e.distanceToSqr(p) * 0.4)).orElse(null);
    }

    /** フレームごと: 視線を相手へ寄せる。肩越しでは「画面中央の線」が相手を通るように合わせる */
    static void frame(LocalPlayer p, float partial, double dt) {
        double decay = Math.exp(-dt * 9);
        flickX *= decay;
        flickY *= decay;
        flickRest = Math.max(0, flickRest - dt);
        LivingEntity t = target;
        if (t == null || dt <= 0) return;
        Vec3 from = p.getEyePosition(partial).add(Aim.origin(p).subtract(p.getEyePosition()));
        double[] want = angles(from, center(t, partial));
        double k = CameraClock.approach(Mth.lerp(MoveClientConfig.LOCK_STRENGTH.get(), 2.5, 15), dt);
        double near = Mth.clamp((t.distanceTo(p) - 0.8) / 2.0, 0.1, 1); // 密着時に視点が暴れないように弱める
        float dy = (float) (Mth.wrapDegrees(want[0] - p.getYRot()) * k * near), dp = (float) ((want[1] - p.getXRot()) * k * near);
        p.setYRot(p.getYRot() + dy);
        p.setXRot(Mth.clamp(p.getXRot() + dp, -90F, 90F));
        p.yRotO += dy;
        p.xRotO = Mth.clamp(p.xRotO + dp, -90F, 90F);
    }

    /** @return true ならマウスの動きをここで消費した */
    public static boolean onMouse(LocalPlayer p, double dx, double dy) {
        if (target == null || nudging) return false;
        if (dx == 0 && dy == 0) return true;
        if (flickRest <= 0) {
            flickX += dx * 0.15;
            flickY += dy * 0.15;
            double m = Math.sqrt(flickX * flickX + flickY * flickY);
            if (m > MoveClientConfig.LOCK_FLICK.get()) {
                LivingEntity next = pick(p, target, flickX / m, flickY / m);
                if (next != null) {
                    set(next);
                    return true;
                }
                flickX = flickY = 0;
                flickRest = 0.2;
            }
        }
        nudging = true;
        p.turn(dx * 0.4, dy * 0.4);
        nudging = false;
        return true;
    }

    private static double[] angles(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        return new double[] {Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG - 90, -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG)};
    }
}
