package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.ninja.MoveState;
import net.minecraft.world.phys.Vec3;

/** サーバーが1人（1体）ごとに持つ機動の作業データ。時刻はすべて gameTime。 */
final class MobilityRuntime {
    // ---- 移動状態
    /** クライアントが申告した状態。検証に通っている間だけ NinjaStatus.move へ反映される */
    MoveState claimed = MoveState.NONE;
    int stateTicks;
    /** 壁や水が見つからなかった連続tick */
    int missing;
    /** まだ払っていない消費（毎tick同期しないよう、まとめて払う） */
    float owedChakra, owedStamina;

    // ---- 瞬身・跳躍
    long dashReadyAt;
    /** 稲妻走り: 続けて出した数と、最後の瞬身の時刻・向き */
    int dashCount;
    long dashAt = Long.MIN_VALUE / 2;
    Vec3 dashDir = Vec3.ZERO;
    long invulnerableUntil;
    int airJumpsUsed;
    boolean airDashUsed;
    /** 術が許可した滑空 */
    boolean glide;
    /** 術による突進が続く間は、瞬身の制限時間で打ち切らない */
    long rushUntil;
    /** 受け身の申告を受けた時刻（落下処理のパケットと前後してもよいよう幅を持たせて見る） */
    long rollAt = Long.MIN_VALUE / 2;
    /** この時刻までは落下ダメージを受けない（術による打ち上げ・変わり身の直後） */
    long noFallUntil;

    // ---- 変わり身
    long hurtAt = Long.MIN_VALUE / 2;
    int attackerId = -1;
    float hurtAmount;
    long substituteReadyAt;

    // ---- 鉤糸
    final dev.kiso.ninkai.mobility.wire.WireHold wire = new dev.kiso.ninkai.mobility.wire.WireHold();

    /** 滑り込みで体を低くしている（両サイドで使う） */
    boolean low;

    // ---- 照準（肩越しカメラの位置。目からのずれ）
    Vec3 aimOffset = Vec3.ZERO;
    int lockedId = -1;
}
