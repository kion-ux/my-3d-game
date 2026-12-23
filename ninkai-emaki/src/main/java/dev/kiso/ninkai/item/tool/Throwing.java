package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Targets;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 投げる計算。手から出て、重力を見込んで照準の点を通る */
public final class Throwing {
    private Throwing() {}

    /** 投げる手の先。壁の中なら目の前 */
    public static Vec3 from(LivingEntity who, InteractionHand hand) {
        boolean right = (who.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        Vec3 eye = who.getEyePosition(), at = (right ? Hands.RIGHT : Hands.LEFT).of(who);
        // 振り抜いた手は肩より前・目の少し下
        at = eye.add(at.subtract(eye).multiply(0.75, 0.35, 0.75)).add(who.getLookAngle().scale(0.35));
        return Targets.clear(who.level(), eye, at, who) ? at : eye;
    }

    /** 矢と同じ運動(抵抗0.99)で to を通る向き */
    public static Vec3 aim(Vec3 from, Vec3 to, double speed, double gravity) {
        Vec3 flat = to.subtract(from);
        double dist = flat.horizontalDistance();
        if (dist < 0.6 || gravity <= 0) return flat.lengthSqr() < 1.0E-4 ? new Vec3(0, -1, 0) : flat.normalize();
        double aimY = to.y;
        Vec3 dir = flat.normalize();
        for (int i = 0; i < 6; i++) {
            dir = new Vec3(flat.x, aimY - from.y, flat.z).normalize();
            Vec3 v = dir.scale(speed);
            double gone = 0, y = from.y;
            for (int t = 0; t < 80 && gone < dist; t++) {
                double h = v.horizontalDistance();
                if (h < 0.02) break;
                double k = Math.min(1, (dist - gone) / h);
                gone += h * k;
                y += v.y * k;
                v = v.scale(0.99).subtract(0, gravity, 0);
            }
            double miss = to.y - y;
            if (Math.abs(miss) < 0.03) break;
            aimY += miss * 0.9;
            if (aimY - from.y > dist) break; // 届かない距離は45度で打ち止め
        }
        return dir;
    }

    /** 向きを、その向きから見た左右・上下へ角度ぶん振る */
    public static Vec3 turn(Vec3 dir, double yawDeg, double pitchDeg) {
        Vec3 side = dir.cross(Math.abs(dir.y) > 0.97 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(dir);
        return dir.add(side.scale(Math.tan(Math.toRadians(yawDeg)))).add(up.scale(Math.tan(Math.toRadians(pitchDeg)))).normalize();
    }

    public static float yaw(Vec3 v) {
        return (float) (Mth.atan2(v.x, v.z) * Mth.RAD_TO_DEG);
    }

    /** 上向きが正 */
    public static float pitch(Vec3 v) {
        return (float) (Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
    }
}
