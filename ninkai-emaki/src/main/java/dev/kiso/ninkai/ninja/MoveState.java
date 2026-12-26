package dev.kiso.ninkai.ninja;

/** 忍の移動状態。アニメ選択と落下ダメージ判定に使う。 */
public enum MoveState {
    NONE,
    /** 忍者走り（前傾・両腕を後ろへ） */
    NINJA_RUN,
    /** 水面走り */
    WATER_RUN,
    /** 壁走り（壁が左/右） */
    WALL_RUN_LEFT,
    WALL_RUN_RIGHT,
    /** 壁を真上へ駆け上がる */
    WALL_CLIMB,
    /** 壁に貼り付いて静止 */
    WALL_CLING,
    /** 瞬身（ダッシュ） */
    DASH,
    /** 空中跳躍の回転 */
    AIR_JUMP,
    /** 滑空 */
    GLIDE,
    /** チャクラを練っている */
    CHAKRA_CHARGE,
    /** 鉤糸につかまって振られている・巻き取っている */
    SWING,
    /** 鉤糸を離し、勢いのまま宙を行く */
    WIRE_AIR,
    /** 大跳びの溜め（深くしゃがむ） */
    LEAP_CHARGE,
    /** 勢いのまま宙を行く（走り跳び・大跳び・三角跳びの後） */
    FLOW_AIR,
    /** 急降下（頭から） */
    DIVE,
    /** 滑り込み（体の高さ 0.6） */
    SLIDE,
    /** 疾駆: 瞬身のまま走り続ける。忍走りより速く、気力を使う */
    SHIKKU;

    /** 忍の足で走っているか */
    public boolean runs() {
        return this == NINJA_RUN || this == SHIKKU;
    }
}
