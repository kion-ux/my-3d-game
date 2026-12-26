package dev.kiso.ninkai.mobility;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** 一瞬で終わる動き。クライアントが先に動き、サーバーが検証して周囲へ演出を配る。 */
public enum MoveAction {
    /** 瞬身。dir=移動方向、power=続けて何度目か（0から）。宙なら {@link MoveCues#AIR} を足す */
    DASH,
    /** 空中跳躍。dir=進行方向 */
    AIR_JUMP,
    /** 壁蹴り。dir=飛ぶ方向 */
    WALL_JUMP,
    /** 溜め跳躍。power=溜め率 0..1 */
    CHARGE_JUMP,
    /** 片手をつく横跳び。power=高さ（負なら左手） */
    VAULT,
    /** 受け身で着地。power=落ちた高さ */
    LAND_ROLL,
    /** 重い着地。power=落ちた高さ */
    LAND_HARD,
    /** 水面を踏んだ・水面へ降りた。power=強さ */
    SPLASH,
    /** 変わり身の要求 */
    SUBSTITUTE,
    /** 両手をつく猫跳び・縁の乗り越え。power=高さ */
    VAULT_CAT,
    /** 前回りで越える。power=高さ */
    VAULT_ROLL,
    /** 滑り込み。power=速さ（ブロック/tick） */
    SLIDE,
    /** 急降下に入った。dir=体の向き */
    DIVE,
    /** 踏ん張って止まる。dir=滑る向き、power=速さ（ブロック/tick） */
    BRAKE;

    static final StreamCodec<ByteBuf, MoveAction> CODEC =
        ByteBufCodecs.idMapper(ByIdMap.continuous(MoveAction::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), MoveAction::ordinal);
}
