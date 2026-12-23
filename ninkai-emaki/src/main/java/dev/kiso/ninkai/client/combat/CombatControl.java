package dev.kiso.ninkai.client.combat;

/** 入力 → 近接戦闘の窓口（クライアント専用）。入力担当が呼び、戦闘担当が通信と本体を実装する。 */
public final class CombatControl {
    private CombatControl() {}

    /** 忍モード中の左クリック。true を返したらバニラの攻撃/採掘は行わない */
    public static boolean attack() {
        return false;
    }

    /** F: 受け（押している間）。押した直後は弾き */
    public static void guard(boolean pressed) {}
}
