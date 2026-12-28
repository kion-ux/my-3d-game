package dev.kiso.ninkai.client.model;

import dev.kiso.ninkai.client.fx.FxAnchor;
import dev.kiso.ninkai.client.fx.FxPose;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 村人・忍・夜叉など、nk の模型で描く者の骨を、エフェクトの付け先（{@link FxAnchor#bone}）へ答える。
 * 人型の骨のほかに {@code palms mouth eyes atama(頭の上) foot_r foot_l elbow_r elbow_l seaka(背の上)} に応える。
 */
final class NkAnchor {
    private NkAnchor() {}

    static void register() {
        FxAnchor.addSource(NkAnchor::anchor);
    }

    private static boolean anchor(Entity e, String name, float partial, FxPose out) {
        if (NkEntityRenderer.of(e) == null) return false;
        Vec3 feet = e.getPosition(partial);
        Vector3f v = new Vector3f(), d = new Vector3f();
        if (name.equals("palms")) {
            Vector3f o = new Vector3f();
            if (!point(e, "hand_r", 0, -1.6F, -0.4F, partial, v, d) || !point(e, "hand_l", 0, -1.6F, -0.4F, partial, o, d)) return false;
            v.add(o).mul(0.5F);
            point(e, "chest", 0, 0, 0, partial, o, d);
        } else {
            boolean ok = switch (name) {
                case "hand_r", "hand_l" -> point(e, name, 0, -1.6F, -0.4F, partial, v, d);
                case "head" -> point(e, name, 0, 4, 0, partial, v, d);
                case "atama" -> point(e, "head", 0, 8, 0, partial, v, d);
                case "mouth" -> point(e, "head", 0, 2, -5, partial, v, d);
                case "eyes" -> point(e, "head", 0, 4, -4.5F, partial, v, d);
                case "chest" -> point(e, name, 0, 1, 0, partial, v, d);
                case "seaka" -> point(e, "chest", 0, 3, 2.4F, partial, v, d);
                case "foot_r", "foot_l" -> point(e, name.equals("foot_r") ? "shin_r" : "shin_l", 0, -5, 0, partial, v, d);
                case "elbow_r", "elbow_l" -> point(e, name.equals("elbow_r") ? "forearm_r" : "forearm_l", 0, 0, 0, partial, v, d);
                default -> point(e, name, 0, 0, 0, partial, v, d);
            };
            if (!ok) return false;
        }
        out.set(false, feet.x + v.x, feet.y + v.y, feet.z + v.z).look(d.x, d.y, d.z);
        return true;
    }

    /** 骨の局所の点と、その向き。手は腕の指す方、ほかは骨の正面 */
    private static boolean point(Entity e, String bone, float x, float y, float z, float partial, Vector3f at, Vector3f dir) {
        Matrix4f m = new Matrix4f();
        if (!BoneSources.matrix(e, bone, partial, m)) return false;
        m.transformPosition(at.set(x, y, z));
        boolean hand = bone.startsWith("hand_");
        m.transformDirection(dir.set(0, hand ? -1 : 0, hand ? 0 : -1)).normalize();
        return true;
    }
}
