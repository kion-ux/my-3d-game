package dev.shirushi.engine.rig;

import dev.shirushi.engine.math.MathX;
import org.joml.Quaternionf;

/**
 * 人型の骨格。寸法はMinecraftのプレイヤーと同じ（身長32px）。右手側が -X、正面が +Z。
 * 指は片手15本。休めの姿勢では腕を下ろし、掌が腿を、親指が前を向く。
 */
public final class HumanRig {
    public static final String[] FINGERS = {"index", "middle", "ring", "pinky"};
    /** 指ごとの節の長さ[px]。 */
    public static final float[][] FINGER_LEN = {{1.15f, 0.85f, 0.70f}, {1.25f, 0.95f, 0.75f}, {1.15f, 0.90f, 0.70f}, {0.95f, 0.70f, 0.60f}};
    public static final float[] THUMB_LEN = {1.05f, 0.95f, 0.80f};
    public static final float WRIST_Y = 14.7f, KNUCKLE_Y = 12.55f, ELBOW_Y = 18f, KNEE_Y = 6f, SPINE_Y = 17.5f;
    public static final float FINGER_W = 0.97f;

    public static final Skeleton SKELETON = build();

    public static final int ROOT = SKELETON.bone("root"), HIPS = SKELETON.bone("hips"), CHEST = SKELETON.bone("chest"), HEAD = SKELETON.bone("head");
    public static final int ARM_R = SKELETON.bone("arm_r"), FOREARM_R = SKELETON.bone("forearm_r"), HAND_R = SKELETON.bone("hand_r"), ITEM_R = SKELETON.bone("item_r");
    public static final int ARM_L = SKELETON.bone("arm_l"), FOREARM_L = SKELETON.bone("forearm_l"), HAND_L = SKELETON.bone("hand_l"), ITEM_L = SKELETON.bone("item_l");
    public static final int LEG_R = SKELETON.bone("leg_r"), SHIN_R = SKELETON.bone("shin_r"), LEG_L = SKELETON.bone("leg_l"), SHIN_L = SKELETON.bone("shin_l");

    private HumanRig() {}

    /** 指の付け根の前後位置。人差し指が前。 */
    public static float fingerZ(int f) { return 1.47f - f * 0.98f; }

    private static Skeleton build() {
        Skeleton.Builder b = Skeleton.builder()
                .bone("root", null, 0, 0, 0)
                .bone("hips", "root", 0, 12, 0)
                .bone("chest", "hips", 0, SPINE_Y, 0)
                .bone("head", "chest", 0, 24, 0);
        for (String s : new String[]{"r", "l"}) {
            float k = s.equals("r") ? -1 : 1;
            b.bone("leg_" + s, "hips", 1.9f * k, 12, 0).bone("shin_" + s, "leg_" + s, 1.9f * k, KNEE_Y, 0);
            b.bone("arm_" + s, "chest", 5 * k, 22, 0).bone("forearm_" + s, "arm_" + s, 6 * k, ELBOW_Y, 0)
                    .bone("hand_" + s, "forearm_" + s, 6 * k, WRIST_Y, 0)
                    .bone("item_" + s, "hand_" + s, 6 * k, 12.2f, 0.4f);
            // 親指：掌の前縁の付け根から、下・前・やや内側へ
            Quaternionf t = new Quaternionf().rotationZYX(-k * 14 * MathX.DEG, 0, -44 * MathX.DEG);
            float ty = 14.15f, tz = 1.55f, tx = 6 * k - 0.15f * k;
            b.bone("thumb1_" + s, "hand_" + s, tx, ty, tz, t)
                    .bone("thumb2_" + s, "thumb1_" + s, tx, ty - THUMB_LEN[0], tz)
                    .bone("thumb3_" + s, "thumb2_" + s, tx, ty - THUMB_LEN[0] - THUMB_LEN[1], tz);
            for (int f = 0; f < 4; f++) {
                float y = KNUCKLE_Y - (f == 3 ? -0.18f : f == 1 ? 0.06f : 0), z = fingerZ(f);
                b.bone(FINGERS[f] + "1_" + s, "hand_" + s, 6 * k, y, z)
                        .bone(FINGERS[f] + "2_" + s, FINGERS[f] + "1_" + s, 6 * k, y - FINGER_LEN[f][0], z)
                        .bone(FINGERS[f] + "3_" + s, FINGERS[f] + "2_" + s, 6 * k, y - FINGER_LEN[f][0] - FINGER_LEN[f][1], z);
            }
        }
        return b.build();
    }
}
