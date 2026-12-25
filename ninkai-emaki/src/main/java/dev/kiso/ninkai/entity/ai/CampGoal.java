package dev.kiso.ninkai.entity.ai;

import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.Shinobi.Posture;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** 野営の暮らし: 火を囲む、刃を研ぐ、縄張りを回る、見張りに立つ、眠る */
public final class CampGoal extends Goal {
    private enum Task { FIRE, WHET, ROUND, WATCH, SLEEP }

    private final Shinobi me;
    private Task task = Task.ROUND;
    private int time, still, leg;
    @Nullable private Vec3 spot, watch;
    @Nullable private BlockPos fire;
    private int searched = -1000;

    public CampGoal(Shinobi me) {
        this.me = me;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return me.home() != null && me.mood() == Shinobi.Mood.CALM && me.getTarget() == null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        time = 0;
    }

    @Override
    public void stop() {
        me.setPosture(Posture.STAND);
        me.getNavigation().stop();
        leaveSpot();
    }

    private void leaveSpot() {
        spot = null;
    }

    private void choose() {
        RandomSource r = me.getRandom();
        leaveSpot();
        me.setPosture(Posture.STAND);
        leg = 0;
        still = 0;
        time = 500 + r.nextInt(900);
        boolean night = me.level().isNight(), armed = !me.weapon().isEmpty();
        task = switch (me.post()) {
            case "fire" -> r.nextInt(4) == 0 && armed ? Task.WHET : Task.FIRE;
            case "watch" -> Task.WATCH;
            case "patrol" -> Task.ROUND;
            case "sleep" -> night ? Task.SLEEP : Task.WHET;
            default -> {
                int n = r.nextInt(100);
                yield n < (night ? 48 : 25) ? Task.FIRE : n < (night ? 60 : 50) && armed ? Task.WHET : n < 85 ? Task.ROUND : Task.WATCH;
            }
        };
        if (task == Task.FIRE || task == Task.WHET) {
            fire();
            if (fire == null) {
                if (task == Task.FIRE) task = Task.ROUND;
                else spot = Vec3.atBottomCenterOf(me.home());
            } else spot = seat(task == Task.FIRE ? 2.3 : 4.2);
            if (spot == null && task == Task.FIRE) task = Task.ROUND;
        }
        if (task == Task.WATCH || task == Task.SLEEP) spot = Vec3.atBottomCenterOf(me.home());
        if (task == Task.WATCH) watch = outward();
    }

    /** 焚き火の輪で、まだ誰も座っていない所 */
    @Nullable
    private Vec3 seat(double radius) {
        Vec3 c = Vec3.atBottomCenterOf(fire);
        double from = me.getRandom().nextDouble() * Math.PI * 2;
        for (int i = 0; i < 9; i++) {
            double a = from + i * Math.PI * 2 / 9;
            Vec3 v = Steps.ground(me, c.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), 1.6, 2);
            if (v == null || Math.abs(v.y - c.y) > 1.2) continue;
            boolean taken = false;
            for (Shinobi s : me.comrades(12)) if (s.position().distanceToSqr(v) < 1.7) taken = true;
            if (!taken) return v;
        }
        return null;
    }

    private void fire() {
        if (me.tickCount - searched < 600 && fire != null && me.level().getBlockState(fire).is(BlockTags.CAMPFIRES)) return;
        searched = me.tickCount;
        fire = BlockPos.findClosestMatch(me.home(), 12, 4, p -> me.level().hasChunkAt(p) && me.level().getBlockState(p).is(BlockTags.CAMPFIRES)).orElse(null);
    }

    private Vec3 outward() {
        Vec3 c = fire != null ? Vec3.atBottomCenterOf(fire) : me.position().subtract(me.getLookAngle());
        return me.position().add(Steps.flat(Vec3.atBottomCenterOf(me.home()).subtract(c)).scale(10));
    }

    @Override
    public void tick() {
        if (--time <= 0) choose();
        switch (task) {
            case FIRE, WHET, WATCH, SLEEP -> settle();
            case ROUND -> round();
        }
    }

    private void settle() {
        if (spot == null) {
            time = 0;
            return;
        }
        if (me.posture() == Posture.STAND) {
            if (me.position().distanceToSqr(spot) > 0.55) {
                if (me.getNavigation().isDone() && !me.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.6) || ++still > 400) time = 0;
                if (me.position().distanceToSqr(spot) < 2.2) me.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, 0.5);
                return;
            }
            me.getNavigation().stop();
            Steps.still(me);
            Vec3 at = task == Task.WATCH && watch != null ? watch : fire != null ? Vec3.atBottomCenterOf(fire) : me.position().add(me.getLookAngle());
            turnTo(at);
            me.setPosture(switch (task) {
                case FIRE -> Posture.SIT;
                case WHET -> Posture.WHET;
                case SLEEP -> Posture.SLEEP;
                default -> Posture.WATCH;
            });
            still = 0;
            return;
        }
        still++;
        me.getNavigation().stop();
        Steps.still(me);
        RandomSource r = me.getRandom();
        switch (task) {
            case FIRE -> {
                Vec3 f = Vec3.atCenterOf(fire);
                turnTo(f);
                // 火を眺め、時おり隣の者へ顔を向ける
                LivingEntity near = still % 160 > 100 ? me.comrades(5).stream().filter(s -> s.posture() == Posture.SIT).findFirst().orElse(null) : null;
                if (near != null) me.getLookControl().setLookAt(near, 6F, 20F);
                else me.getLookControl().setLookAt(f.x, f.y, f.z, 6F, 20F);
                if (r.nextInt(420) == 0) me.voice(r.nextInt(3) == 0 ? "hm" : "breath", 0.5F);
            }
            case WHET -> {
                if (fire != null) turnTo(Vec3.atCenterOf(fire));
                if (still % 26 == 8) NkSounds.play(me, "people.togi", 0.55F, still / 26 % 2 == 0 ? 1F : 1.08F);
            }
            case WATCH -> {
                if (watch == null) return;
                turnTo(watch);
                float yaw = me.yBodyRot + 48F * (float) Math.sin(still * 0.022);
                Vec3 v = me.getEyePosition().add(Vec3.directionFromRotation(2, yaw).scale(8));
                me.getLookControl().setLookAt(v.x, v.y, v.z, 4F, 20F);
            }
            default -> {
                if (still % 90 == 40) me.voice("sleep", 0.4F);
            }
        }
    }

    private void turnTo(Vec3 at) {
        double dx = at.x - me.getX(), dz = at.z - me.getZ();
        if (dx * dx + dz * dz < 0.05) return;
        float yaw = net.minecraft.util.Mth.approachDegrees(me.yBodyRot, (float) (net.minecraft.util.Mth.atan2(-dx, dz) * net.minecraft.util.Mth.RAD_TO_DEG), 8F);
        me.setYRot(yaw);
        me.yBodyRot = yaw;
    }

    /** 家のまわりを、角ごとに立ち止まりながら回る */
    private void round() {
        if (still > 0) {
            if (--still > 0) {
                float yaw = me.yBodyRot + 55F * (float) Math.sin(still * 0.07);
                Vec3 v = me.getEyePosition().add(Vec3.directionFromRotation(3, yaw).scale(8));
                me.getLookControl().setLookAt(v.x, v.y, v.z, 6F, 20F);
                return;
            }
        }
        if (!me.getNavigation().isDone()) return;
        leg++;
        double a = me.getId() * 1.7 + leg * 0.95, rad = 8 + me.getRandom().nextInt(7);
        Vec3 h = Vec3.atBottomCenterOf(me.home());
        Vec3 v = Steps.ground(me, h.add(Math.cos(a) * rad, 0, Math.sin(a) * rad), 5, 7);
        if (v == null || !me.getNavigation().moveTo(v.x, v.y, v.z, 0.6)) return;
        if (leg > 1) still = 30 + me.getRandom().nextInt(50);
    }
}
