package dev.kiso.ninkai.client.fx;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** エフェクトを取り付ける場所。毎フレーム引き直すので、動く手にも一人称/三人称の切替にも付いていく。 */
@FunctionalInterface
public interface FxAnchor {
    /** @return 付け先が消えていれば false */
    boolean resolve(float partial, FxPose out);

    List<BoneSource> SOURCES = new ArrayList<>();

    /** アニメータ側から登録する。先に登録した物から順に尋ねる */
    static void addSource(BoneSource s) {
        SOURCES.add(s);
    }

    static FxAnchor at(Vec3 pos) {
        return (p, o) -> {
            o.set(false, pos.x, pos.y, pos.z);
            return true;
        };
    }

    static FxAnchor at(Vec3 pos, Vec3 dir) {
        return (p, o) -> {
            o.set(false, pos.x, pos.y, pos.z).look(dir.x, dir.y, dir.z);
            return true;
        };
    }

    /** 実体の足元から height（身長に対する割合）の高さ。向きは体の向き */
    static FxAnchor body(Entity e, float height) {
        return (p, o) -> {
            if (e.isRemoved()) return false;
            Vec3 v = e.getPosition(p);
            float yaw = (e instanceof LivingEntity l ? Mth.rotLerp(p, l.yBodyRotO, l.yBodyRot) : e.getViewYRot(p)) * Mth.DEG_TO_RAD;
            o.set(false, v.x, v.y + e.getBbHeight() * height, v.z).look(-Mth.sin(yaw), 0, Mth.cos(yaw));
            return true;
        };
    }

    /** 骨に付ける（{@code hand_r hand_l palms mouth head chest …}） */
    static FxAnchor bone(Entity e, String bone) {
        return (p, o) -> {
            if (e.isRemoved()) return false;
            for (BoneSource s : SOURCES) {
                if (s.bone(e, bone, p, o)) return true;
            }
            estimate(e, bone, p, o);
            return true;
        };
    }

    static boolean firstPerson(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson() && !mc.gameRenderer.getMainCamera().isDetached();
    }

    /** アニメータが答えられない時の見当。FORMATS.md §2 の束縛姿勢と印アンカーから置く */
    private static void estimate(Entity e, String bone, float p, FxPose o) {
        if (firstPerson(e)) {
            double[] v = switch (bone) {
                case "hand_r", "item_r", "forearm_r" -> new double[] {5.5, -5.5, -11};
                case "hand_l", "item_l", "forearm_l" -> new double[] {-5.5, -5.5, -11};
                case "mouth", "eyes", "head" -> new double[] {0, -2.5, -6};
                default -> new double[] {0, -5.5, -11};
            };
            o.set(true, v[0] / 16, v[1] / 16, v[2] / 16).look(0, 0, -1);
            return;
        }
        double x = 0, y = 18.5, z = -8;
        boolean head = false;
        switch (bone) {
            case "hand_r", "item_r", "forearm_r" -> { x = 6; y = 13; z = -2; }
            case "hand_l", "item_l", "forearm_l" -> { x = -6; y = 13; z = -2; }
            case "mouth" -> { y = 26; z = -5; head = true; }
            case "eyes", "head" -> { y = 28; z = -4.5; head = true; }
            case "chest", "torso" -> { y = 19; z = 0; }
            case "hips", "root" -> { y = 12; z = 0; }
            case "leg_r", "shin_r" -> { x = 1.9; y = 3; z = 0; }
            case "leg_l", "shin_l" -> { x = -1.9; y = 3; z = 0; }
            default -> { }
        }
        Vec3 base = e.getPosition(p);
        float yaw = (head || !(e instanceof LivingEntity) ? e.getViewYRot(p) : Mth.rotLerp(p, ((LivingEntity) e).yBodyRotO, ((LivingEntity) e).yBodyRot)) * Mth.DEG_TO_RAD;
        // 人型以外は体格に合わせて縮尺する。プレイヤーの描画倍率は 0.9375
        double k = e.getBbHeight() / 1.8 * 0.9375 / 16, fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        double crouch = e.isCrouching() ? 0.72 : 1;
        o.set(false, base.x + (-fz * x - fx * z) * k, base.y + y * k * crouch, base.z + (fx * x - fz * z) * k);
        Vec3 look = head || bone.equals("palms") ? e.getViewVector(p) : new Vec3(fx, 0, fz);
        o.look(look.x, look.y, look.z);
    }
}
