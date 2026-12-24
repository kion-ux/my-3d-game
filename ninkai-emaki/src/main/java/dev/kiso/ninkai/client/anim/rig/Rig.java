package dev.kiso.ninkai.client.anim.rig;

import java.util.HashMap;
import java.util.Map;

/** 人型の骨の並び・親子・支点（docs/FORMATS.md §2）。座標は px、+X=本人の右、+Y=上、-Z=前。 */
public final class Rig {
    public static final int ROOT = 0, HIPS = 1, TORSO = 2, CHEST = 3, HEAD = 4,
        ARM_R = 5, FOREARM_R = 6, HAND_R = 7, ITEM_R = 8, ARM_L = 9, FOREARM_L = 10, HAND_L = 11, ITEM_L = 12,
        LEG_R = 13, SHIN_R = 14, LEG_L = 15, SHIN_L = 16, FOOT_R = 17, FOOT_L = 18, COUNT = 19;

    public static final String[] NAMES = {"root", "hips", "torso", "chest", "head", "arm_r", "forearm_r", "hand_r", "item_r", "arm_l", "forearm_l", "hand_l", "item_l",
        "leg_r", "shin_r", "leg_l", "shin_l", "foot_r", "foot_l"};
    /** 親は必ず自分より前にある */
    public static final int[] PARENT = {-1, ROOT, HIPS, TORSO, CHEST, CHEST, ARM_R, FOREARM_R, HAND_R, CHEST, ARM_L, FOREARM_L, HAND_L, HIPS, LEG_R, HIPS, LEG_L, SHIN_R, SHIN_L};

    private static final float[][] WIDE = {{0, 0, 0}, {0, 12, 0}, {0, 12, 0}, {0, 18, 0}, {0, 24, 0}, {5, 22, 0}, {6, 18, 0}, {6, 15, 0}, {6, 13.2F, 0},
        {-5, 22, 0}, {-6, 18, 0}, {-6, 15, 0}, {-6, 13.2F, 0}, {1.9F, 12, 0}, {1.9F, 6, 0}, {-1.9F, 12, 0}, {-1.9F, 6, 0},
        {1.9F, 2, 0}, {-1.9F, 2, 0}};
    private static final float[][] SLIM = new float[COUNT][];
    private static final Map<String, Integer> INDEX = new HashMap<>();

    /** 肩→肘、肘→手首、手首→腕の先の面(px)。バニラの腕なので、手首から先は前腕とひと続きで曲がらない */
    public static final float UPPER = 4F, LOWER = 3F, HAND = 3F;

    /** 股→膝、膝→足首、足首→足の裏(px) */
    public static final float THIGH = 6F, SHIN = 4F, SOLE = 2F;

    static {
        for (int i = 0; i < COUNT; i++) {
            INDEX.put(NAMES[i], i);
            SLIM[i] = WIDE[i].clone();
        }
        // スリムの腕は幅3px。中心線は±5.5、付け根は0.5px低い
        SLIM[ARM_R][1] = SLIM[ARM_L][1] = 21.5F;
        for (int b : new int[] {FOREARM_R, HAND_R, ITEM_R}) SLIM[b][0] = 5.5F;
        for (int b : new int[] {FOREARM_L, HAND_L, ITEM_L}) SLIM[b][0] = -5.5F;
    }

    private Rig() {}

    public static float[] pivot(int bone, boolean slim) {
        return (slim ? SLIM : WIDE)[bone];
    }

    /** 知らない名前（自作モデルの髪や尾）は -1 */
    public static int index(String name) {
        return INDEX.getOrDefault(name, -1);
    }

    public static boolean lowerBody(int bone) {
        return bone == ROOT || bone == HIPS || bone >= LEG_R;
    }

    public static boolean arm(int bone) {
        return bone >= ARM_R && bone <= ITEM_L;
    }

    /** 左右を入れ替えた骨 */
    public static int mirror(int bone) {
        if (bone >= ARM_R && bone <= ITEM_R) return bone + 4;
        if (bone >= ARM_L && bone <= ITEM_L) return bone - 4;
        if (bone == LEG_R || bone == SHIN_R) return bone + 2;
        if (bone == LEG_L || bone == SHIN_L) return bone - 2;
        if (bone >= FOOT_R) return bone == FOOT_R ? FOOT_L : FOOT_R;
        return bone;
    }
}
