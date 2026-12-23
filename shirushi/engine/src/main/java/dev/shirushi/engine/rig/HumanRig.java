package dev.shirushi.engine.rig;

import dev.shirushi.engine.math.MathX;
import org.joml.Quaternionf;

/**
 * 人型の骨格。寸法はMinecraftのプレイヤーと同じ（身長32px）。右手側が -X、正面が +Z。
 * 指は片手15本。休めの姿勢では腕を下ろし、掌が腿を、親指が前を向く。
 */
public final class HumanRig {
    public static final String[] FINGERS = {"index", "middle", "ring", "pinky"};
    /** 指ごとの節の長さ[px]。寸法は art/kit/human.py と同じ。変えるときは両方を直す。 */
    public static final float[][] FINGER_LEN = {{1.30f, 0.92f, 0.74f}, {1.42f, 1.00f, 0.78f}, {1.32f, 0.96f, 0.74f}, {1.02f, 0.74f, 0.66f}};
    /** 指の付け根の高さ・前後（人差し指が前）・甲側へのずれ。 */
    public static final float[] KNUCKLE_Y = {12.28f, 12.16f, 12.30f, 12.55f}, FINGER_Z = {1.29f, 0.43f, -0.43f, -1.29f}, FINGER_O = {-0.02f, 0.05f, 0.02f, -0.08f};
    public static final float[] THUMB_LEN = {1.40f, 1.02f, 0.86f};
    /** 親指の付け根（甲側、高さ、前）と、静止の傾き（開き・捻り・掌側への傾き、右手の符号）。 */
    public static final float[] THUMB_BASE = {-0.30f, 14.15f, 1.00f}, THUMB_REST = {-42f, 24f, 15f};
    public static final float WRIST_Y = 14.7f, ELBOW_Y = 18f, KNEE_Y = 6f, SPINE_Y = 17.5f;

    public static final Skeleton SKELETON = build();

    public static final int ROOT = SKELETON.bone("root"), HIPS = SKELETON.bone("hips"), CHEST = SKELETON.bone("chest"), HEAD = SKELETON.bone("head");
    public static final int ARM_R = SKELETON.bone("arm_r"), FOREARM_R = SKELETON.bone("forearm_r"), HAND_R = SKELETON.bone("hand_r"), ITEM_R = SKELETON.bone("item_r");
    public static final int ARM_L = SKELETON.bone("arm_l"), FOREARM_L = SKELETON.bone("forearm_l"), HAND_L = SKELETON.bone("hand_l"), ITEM_L = SKELETON.bone("item_l");
    public static final int LEG_R = SKELETON.bone("leg_r"), SHIN_R = SKELETON.bone("shin_r"), LEG_L = SKELETON.bone("leg_l"), SHIN_L = SKELETON.bone("shin_l");

    private HumanRig() {}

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
                    .bone("item_" + s, "hand_" + s, 6 * k, 11.9f, 0.4f);
            // 親指：手首ぎわの前寄りから、下・前・やや掌側へ
            Quaternionf t = new Quaternionf().rotationZYX(-k * THUMB_REST[2] * MathX.DEG, -k * THUMB_REST[1] * MathX.DEG, THUMB_REST[0] * MathX.DEG);
            float tx = (6 + THUMB_BASE[0]) * k, ty = THUMB_BASE[1], tz = THUMB_BASE[2];
            b.bone("thumb1_" + s, "hand_" + s, tx, ty, tz, t)
                    .bone("thumb2_" + s, "thumb1_" + s, tx, ty - THUMB_LEN[0], tz)
                    .bone("thumb3_" + s, "thumb2_" + s, tx, ty - THUMB_LEN[0] - THUMB_LEN[1], tz);
            for (int f = 0; f < 4; f++) {
                float x = (6 + FINGER_O[f]) * k, y = KNUCKLE_Y[f], z = FINGER_Z[f];
                b.bone(FINGERS[f] + "1_" + s, "hand_" + s, x, y, z)
                        .bone(FINGERS[f] + "2_" + s, FINGERS[f] + "1_" + s, x, y - FINGER_LEN[f][0], z)
                        .bone(FINGERS[f] + "3_" + s, FINGERS[f] + "2_" + s, x, y - FINGER_LEN[f][0] - FINGER_LEN[f][1], z);
            }
        }
        return b.build();
    }
}
