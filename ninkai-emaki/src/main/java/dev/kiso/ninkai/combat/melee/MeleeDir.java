package dev.kiso.ninkai.combat.melee;

/** 攻撃した時の移動入力。型はこれで連撃の枝を変えられる（横はその場と同じ） */
public enum MeleeDir {
    STAND, FORWARD, BACK;

    public static MeleeDir of(int i) {
        return i == 1 ? FORWARD : i == 2 ? BACK : STAND;
    }
}
