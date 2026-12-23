package dev.kiso.ninkai.mobility;

import java.util.Collections;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 壁の検出。先読み（クライアント）と検証（サーバー）が同じ判定を使う。
 * 「壁」は胸と腰の両方が触れる面だけ。腰までの段差・柵・スラブでは壁走りにならない。
 */
public final class WallProbe {
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private WallProbe() {}

    /** @param wall 自分から見た壁の方向（法線の逆）に、触れられる壁があるか */
    public static boolean touching(Entity e, Direction wall, double reach) {
        return solid(e, wall, reach, 0.25, 0.75) && solid(e, wall, reach, 1.0, 1.55);
    }

    /** 体の y0..y1 の高さで、wall の方向 reach 以内に当たり判定があるか */
    public static boolean solid(Entity e, Direction wall, double reach, double y0, double y1) {
        AABB b = e.getBoundingBox();
        double shrink = 0.08; // 角にかすっただけで貼り付かないよう、横幅を少し詰める
        double cx = wall.getStepX(), cz = wall.getStepZ();
        AABB probe = new AABB(
            cx > 0 ? b.maxX - 0.02 : cx < 0 ? b.minX - reach : b.minX + shrink, b.minY + y0,
            cz > 0 ? b.maxZ - 0.02 : cz < 0 ? b.minZ - reach : b.minZ + shrink,
            cx > 0 ? b.maxX + reach : cx < 0 ? b.minX + 0.02 : b.maxX - shrink, b.minY + y1,
            cz > 0 ? b.maxZ + reach : cz < 0 ? b.minZ + 0.02 : b.maxZ - shrink);
        return e.level().getBlockCollisions(e, probe).iterator().hasNext();
    }

    /** 向き prefer に最も近い、触れている壁の方向。無ければ null */
    @Nullable
    public static Direction find(Entity e, Vec3 prefer, double reach) {
        Direction best = null;
        double bestDot = -2;
        for (Direction d : SIDES) {
            double dot = prefer.x * d.getStepX() + prefer.z * d.getStepZ();
            if (dot > bestDot && touching(e, d, reach)) {
                best = d;
                bestDot = dot;
            }
        }
        return best;
    }

    /** wall の方向にある障害物の上端が、足元からどれだけ高いか。maxHeight 以内に体が入る隙間が無ければ -1 */
    public static double obstacleTop(Entity e, Direction wall, double forward, double maxHeight) {
        AABB b = e.getBoundingBox().move(wall.getStepX() * forward, 0, wall.getStepZ() * forward);
        AABB column = new AABB(b.minX, b.minY, b.minZ, b.maxX, b.minY + maxHeight + 0.01, b.maxZ);
        double top = 0;
        for (var shape : e.level().getBlockCollisions(e, column)) {
            if (!shape.isEmpty()) top = Math.max(top, shape.max(Direction.Axis.Y) - b.minY);
        }
        if (top > maxHeight) return -1;
        AABB lifted = b.move(0, top + 0.01, 0);
        AABB above = e.getBoundingBox().expandTowards(0, top + 0.01, 0);
        return e.level().noBlockCollision(e, lifted) && e.level().noBlockCollision(e, above) ? top : -1;
    }

    /** 足元から下の地面までの距離。maxDrop 以内に無ければ maxDrop を返す */
    public static double groundBelow(Entity e, AABB box, double maxDrop) {
        Vec3 d = Entity.collideBoundingBox(e, new Vec3(0, -maxDrop, 0), box, e.level(), Collections.emptyList());
        return -d.y;
    }
}
