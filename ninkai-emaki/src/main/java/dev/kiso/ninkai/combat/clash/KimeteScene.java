package dev.kiso.ninkai.combat.clash;

import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 決め手の間、二人がどこに立つか。始まる時に地形とぶつけながら最後まで計算しておく。
 * サーバーもクライアントも同じ元から同じ道筋を作るので、二人の体は離れず、壁にめり込まず、崖からも落ちない。
 */
public final class KimeteScene {
    /** 駆け込みの間に、立っていた所から道筋へ寄せる tick */
    private static final int DASH = 5;
    /** これより深い段差へは出ない */
    private static final double LEDGE = 1.2;

    public final KimePair pair;
    public final Vec3 origin;
    /** 攻め手から受け手への向き（Minecraft の yaw） */
    public final float yaw;
    private final Vec3 fwd, right;
    private final double wide;
    private final Vec3[] who, foe;

    public KimeteScene(KimePair pair, LivingEntity a, LivingEntity v, Vec3 origin, float yaw, Vec3 start) {
        this.pair = pair;
        this.origin = origin;
        this.yaw = yaw;
        fwd = Vec3.directionFromRotation(0, yaw);
        right = new Vec3(-fwd.z, 0, fwd.x);
        wide = Math.max(0, (v.getBbWidth() - 0.6) * 0.5);
        who = path(pair.a, a.level(), start, a.getBbWidth(), a.getBbHeight(), true);
        foe = path(pair.v, v.level(), origin, v.getBbWidth(), v.getBbHeight(), false);
    }

    /** 二人の座標から世界へ */
    public Vec3 world(Vec3 p) {
        return world(p.x, p.y, p.z);
    }

    private Vec3 world(double x, double y, double z) {
        // 体の太い相手には、その分だけ離れる
        double far = z + wide * Mth.clamp(z / 0.5, -1, 1);
        return origin.add(right.scale(x)).add(fwd.scale(far)).add(0, y, 0);
    }

    public Vec3 forward() {
        return fwd;
    }

    private Vec3[] path(float[][] rows, Level level, Vec3 start, double w, double h, boolean dash) {
        Vec3[] out = new Vec3[rows.length];
        Vec3 now = out[0] = start, off = start.subtract(world(rows[0][0], rows[0][1], rows[0][2]));
        double hw = w / 2 - 1.0E-3;
        for (int i = 1; i < rows.length; i++) {
            Vec3 to = world(rows[i][0], rows[i][1], rows[i][2]);
            if (dash && i < DASH) {
                float t = i / (float) DASH;
                to = to.add(off.scale(1 - t * t * (3 - 2 * t)));
            }
            boolean air = rows[i][1] > 0.02F || dash && i < DASH && off.y > 0.3;
            now = out[i] = step(level, now, to, hw, h, air);
        }
        return out;
    }

    private static Vec3 slide(Level level, Vec3 at, Vec3 move, double hw, double h) {
        AABB box = new AABB(at.x - hw, at.y, at.z - hw, at.x + hw, at.y + h, at.z + hw);
        return Entity.collideBoundingBox(null, move, box, level, List.of());
    }

    private static Vec3 step(Level level, Vec3 at, Vec3 to, double hw, double h, boolean air) {
        double dx = to.x - at.x, dz = to.z - at.z, rise = air ? to.y - at.y : 0;
        if (air) {
            Vec3 m = slide(level, at, new Vec3(dx, rise, dz), hw, h);
            return at.add(m);
        }
        Vec3 flat = new Vec3(dx, 0, dz), m = slide(level, at, flat, hw, h);
        if (Math.abs(m.x - dx) + Math.abs(m.z - dz) > 1.0E-4) {
            // 半段や一段は上る
            Vec3 up = at.add(slide(level, at, new Vec3(0, 1.05, 0), hw, h)), m2 = slide(level, up, flat, hw, h);
            if (m2.horizontalDistanceSqr() > m.horizontalDistanceSqr() + 1.0E-4) {
                at = up;
                m = m2;
            }
        }
        Vec3 next = at.add(m.x, 0, m.z), down = slide(level, next, new Vec3(0, -LEDGE - 1.05, 0), hw, h);
        if (down.y <= -LEDGE - 1.0 && m.horizontalDistanceSqr() > 1.0E-6) {
            // 足場が無い。踏みとどまる
            next = at;
            down = slide(level, next, new Vec3(0, -LEDGE - 1.05, 0), hw, h);
        }
        // 宙から降りる時は、落ちる速さにも限りを付ける
        return next.add(0, Math.max(down.y, -0.9), 0);
    }

    // ------------------------------------------------------------ 読む

    private static Vec3 at(Vec3[] p, float t) {
        int i = Mth.clamp(Mth.floor(t), 0, p.length - 1), j = Math.min(i + 1, p.length - 1);
        return p[i].lerp(p[j], Mth.clamp(t - i, 0, 1));
    }

    public Vec3 who(float t) {
        return at(who, t);
    }

    public Vec3 foe(float t) {
        return at(foe, t);
    }

    private static float turn(float[][] r, float t) {
        int i = Mth.clamp(Mth.floor(t), 0, r.length - 1), j = Math.min(i + 1, r.length - 1);
        return Mth.lerp(Mth.clamp(t - i, 0, 1), r[i][3], r[j][3]);
    }

    /** 攻め手の体の向き（道筋の yaw は左回りが正、Minecraft は右回りが正） */
    public float whoYaw(float t) {
        return yaw - turn(pair.a, t);
    }

    public float foeYaw(float t) {
        return yaw - turn(pair.v, t);
    }

    /** 受け手の胸。体は動きの中で投げられたり倒れたりする */
    public Vec3 chest(float t) {
        return follow(pair.chest, t);
    }

    /** 一人称の視線の先 */
    public Vec3 eyes(float t) {
        return follow(pair.eyes, t);
    }

    private Vec3 follow(Vec3[] of, float t) {
        int i = Mth.clamp(Mth.floor(t), 0, of.length - 1), j = Math.min(i + 1, of.length - 1);
        float k = Mth.clamp(t - i, 0, 1);
        Vec3 c = of[i].lerp(of[j], k);
        float[] a = pair.v[i], b = pair.v[j];
        // 道筋の上で動いた分は、地形にぶつけた後の場所を使う
        Vec3 path = new Vec3(Mth.lerp(k, a[0], b[0]), Mth.lerp(k, a[1], b[1]), Mth.lerp(k, a[2], b[2]));
        return foe(t).add(right.scale(c.x - path.x)).add(fwd.scale(c.z - path.z)).add(0, c.y - path.y, 0);
    }
}
