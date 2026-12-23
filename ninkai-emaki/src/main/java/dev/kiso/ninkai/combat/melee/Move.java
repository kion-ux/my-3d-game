package dev.kiso.ninkai.combat.melee;

import dev.kiso.ninkai.combat.Hit;

/**
 * 連撃の1手。
 * @param anim   全身アニメ（{@code nk_anims/player/<anim>.json}）
 * @param hit    当たるtick（アニメに "hit" イベントがあれば、この時刻に合うよう再生速度を調整する）
 * @param chain  次の手へ移れるtick
 * @param end    構えが解けるtick
 * @param power  基本威力への倍率
 * @param reach  届く距離（目から相手の箱まで）
 * @param arc    当たる角度（片側・度）
 * @param lunge  相手がいない時の踏み込みの速さ
 * @param track  この距離までの相手へ吸い付く
 * @param crowd  主目標以外に当たる割合（0=単体）
 */
record Move(String anim, int hit, int chain, int end, float power, double reach, double arc, double lunge, double track, float crowd,
            double knockback, double launch, Hit.Style style, float stamina, Kind kind) {
    enum Kind { NORMAL, LAUNCH, SLAM, SPRINT, AIR }

    private static Move m(String anim, int hit, int chain, int end, double power, double reach, double arc, double lunge, double track, double crowd,
                          double kb, double up, Hit.Style style, double stamina, Kind kind) {
        return new Move(anim, hit, chain, end, (float) power, reach, arc, lunge, track, (float) crowd, kb, up, style, (float) stamina, kind);
    }

    private static final Hit.Style L = Hit.Style.LIGHT, H = Hit.Style.HEAVY, S = Hit.Style.SLASH;

    /** 地上の4連。3手目までは相手をその場に留め、4手目で吹き飛ばす */
    static final Move[][] GROUND = {
        { // 素手
            m("combo_1", 3, 6, 13, 0.80, 2.9, 55, 0.20, 5.0, 0.4, 0.12, 0, L, 2.5, Kind.NORMAL),
            m("combo_2", 3, 6, 13, 0.80, 2.9, 55, 0.20, 5.0, 0.4, 0.12, 0, L, 2.5, Kind.NORMAL),
            m("combo_3", 4, 8, 15, 1.10, 3.1, 80, 0.26, 5.0, 0.7, 0.18, 0, L, 3.0, Kind.NORMAL),
            m("combo_4", 5, 12, 20, 1.90, 3.4, 70, 0.42, 5.5, 0.8, 1.25, 0.28, H, 5.0, Kind.NORMAL)},
        { // 刀
            m("sword_1", 3, 7, 14, 0.75, 3.6, 75, 0.26, 5.5, 0.8, 0.15, 0, S, 3.0, Kind.NORMAL),
            m("sword_2", 3, 7, 14, 0.75, 3.6, 85, 0.26, 5.5, 0.8, 0.15, 0, S, 3.0, Kind.NORMAL),
            m("sword_3", 4, 9, 16, 0.95, 3.8, 95, 0.34, 6.0, 1.0, 0.22, 0, S, 3.5, Kind.NORMAL),
            m("sword_4", 6, 14, 22, 1.55, 4.1, 80, 0.55, 6.5, 1.0, 1.10, 0.20, S, 6.0, Kind.NORMAL)},
        { // クナイ
            m("sword_1", 2, 5, 11, 0.70, 2.8, 55, 0.30, 5.5, 0.3, 0.08, 0, S, 2.0, Kind.NORMAL),
            m("sword_2", 2, 5, 11, 0.70, 2.8, 55, 0.30, 5.5, 0.3, 0.08, 0, S, 2.0, Kind.NORMAL),
            m("sword_1", 2, 5, 12, 0.75, 2.8, 60, 0.30, 5.5, 0.3, 0.10, 0, S, 2.0, Kind.NORMAL),
            m("sword_3", 3, 9, 17, 1.40, 3.0, 65, 0.55, 6.0, 0.5, 0.65, 0.12, S, 4.5, Kind.NORMAL)},
        { // 重い武器
            m("sword_1", 5, 11, 20, 0.85, 3.5, 80, 0.24, 5.0, 0.9, 0.35, 0, H, 4.5, Kind.NORMAL),
            m("sword_2", 5, 11, 20, 0.85, 3.5, 90, 0.24, 5.0, 0.9, 0.35, 0, H, 4.5, Kind.NORMAL),
            m("sword_4", 8, 17, 27, 1.50, 3.8, 80, 0.48, 5.5, 1.0, 1.40, 0.30, H, 7.5, Kind.NORMAL)}};

    /** 空中の3連。当てるたびに二人とも浮き、最後に叩き落とす */
    static final Move[] AIR = {
        m("air_combo_1", 3, 6, 12, 0.80, 3.2, 70, 0.22, 6.0, 0.5, 0.05, 0.30, L, 2.5, Kind.AIR),
        m("air_combo_2", 3, 6, 12, 0.85, 3.2, 70, 0.22, 6.0, 0.5, 0.05, 0.30, L, 2.5, Kind.AIR),
        m("air_combo_3", 5, 13, 20, 1.70, 3.6, 80, 0.25, 6.0, 0.8, 0.25, 0, H, 5.0, Kind.SLAM)};
    static final Move LAUNCHER = m("kick_launch", 4, 9, 17, 1.15, 3.2, 65, 0.30, 4.5, 0.6, 0.06, 0.78, H, 6.0, Kind.LAUNCH);
    /** 走り込みからの飛び蹴り・抜き打ち */
    static final Move SPRINT_FIST = m("combo_4", 4, 11, 19, 1.60, 3.3, 60, 1.05, 7.5, 0.8, 1.50, 0.30, H, 5.5, Kind.SPRINT);
    static final Move SPRINT_SWORD = m("sword_3", 3, 10, 18, 1.35, 4.0, 85, 1.20, 8.0, 1.0, 0.70, 0.15, S, 5.5, Kind.SPRINT);

    static Move[] ground(WeaponSet set) {
        return GROUND[set.ordinal()];
    }

    static Move sprint(WeaponSet set) {
        return set == WeaponSet.FISTS ? SPRINT_FIST : SPRINT_SWORD;
    }
}
