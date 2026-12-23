package dev.kiso.ninkai.client.model;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * {@link BoneSource} の登録所と、ワールド座標への変換。FX はここだけ見ればよい。
 * <pre>{@code
 * Vec3 mouth = BoneSources.pos(entity, "mouth", partial);          // 無い骨なら体格からの近似
 * Vec3 dir   = BoneSources.dir(entity, "head", partial, 0, 0, -1); // 骨の正面
 * }</pre>
 */
public final class BoneSources {
    private record Entry(Predicate<Entity> match, BoneSource source) {}

    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();

    private BoneSources() {}

    /** 後から登録したものが優先される */
    public static void register(Predicate<Entity> match, BoneSource source) {
        ENTRIES.add(0, new Entry(match, source));
    }

    @Nullable
    public static BoneSource find(Entity entity) {
        for (Entry e : ENTRIES) if (e.match.test(entity)) return e.source;
        return null;
    }

    /** 骨の局所(px) → ワールド軸・実体の足元基準(ブロック)。見つからなければ false */
    public static boolean matrix(Entity entity, String bone, float partial, Matrix4f out) {
        for (Entry e : ENTRIES) {
            if (!e.match.test(entity)) continue;
            Matrix4f m = new Matrix4f();
            if (e.source.bone(entity, bone, partial, m)) {
                e.source.root(entity, partial, out);
                out.mul(m);
                return true;
            }
        }
        return false;
    }

    /** 骨の支点（または locator）のワールド座標。骨を持たない実体には体格から近似した位置を返すので null にならない */
    public static Vec3 pos(Entity entity, String bone, float partial) {
        return pos(entity, bone, partial, 0, 0, 0);
    }

    /** 骨の局所座標 (x,y,z) px のワールド座標 */
    public static Vec3 pos(Entity entity, String bone, float partial, float x, float y, float z) {
        Vec3 feet = entity.getPosition(partial);
        Matrix4f m = new Matrix4f();
        if (matrix(entity, bone, partial, m)) {
            Vector3f v = m.transformPosition(x, y, z, new Vector3f());
            return feet.add(v.x, v.y, v.z);
        }
        return approximate(entity, bone, partial, feet);
    }

    /** 骨の局所方向（(0,0,-1)=正面）をワールドの単位ベクトルに。骨が無ければ視線方向 */
    public static Vec3 dir(Entity entity, String bone, float partial, float x, float y, float z) {
        Matrix4f m = new Matrix4f();
        if (!matrix(entity, bone, partial, m)) return entity.getViewVector(partial);
        Vector3f v = m.transformDirection(x, y, z, new Vector3f());
        return new Vec3(v.x, v.y, v.z).normalize();
    }

    /** 骨のワールド回転。骨が無ければ false */
    public static boolean rotation(Entity entity, String bone, float partial, Quaternionf out) {
        Matrix4f m = new Matrix4f();
        if (!matrix(entity, bone, partial, m)) return false;
        m.getNormalizedRotation(out);
        return true;
    }

    /** 骨格の無い相手（バニラのモブなど）でも術が破綻しないための、体格からの当て推量 */
    private static Vec3 approximate(Entity entity, String bone, float partial, Vec3 feet) {
        float yaw = entity instanceof net.minecraft.world.entity.LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : entity.getViewYRot(partial);
        float h = entity.getBbHeight(), w = entity.getBbWidth();
        double up, side = 0, front = 0;
        switch (bone) {
            case "head", "neck" -> up = entity.getEyeHeight();
            case "mouth", "muzzle" -> {
                up = entity.getEyeHeight() - h * 0.06;
                front = w * 0.45;
            }
            case "hips", "root" -> up = h * 0.42;
            case "leg_r", "leg_l", "shin_r", "shin_l", "foot_r", "foot_l" -> up = h * 0.12;
            default -> up = h * 0.62;
        }
        if (bone.startsWith("hand") || bone.startsWith("item") || bone.startsWith("forearm")) {
            up = h * 0.48;
            front = w * 0.3;
        }
        if (bone.endsWith("_r")) side = w * 0.55;
        if (bone.endsWith("_l")) side = -w * 0.55;
        double r = yaw * Mth.DEG_TO_RAD, sin = Math.sin(r), cos = Math.cos(r);
        // 正面 = (-sin, cos)、本人の右手 = (-cos, -sin)
        return feet.add(-sin * front - cos * side, up, cos * front - sin * side);
    }
}
