package dev.kiso.ninkai.mobility;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** サーバー → 本人のクライアントへの機動の指示。 */
public enum MoveCommand {
    /** v=初速。以後は忍の空中制御で飛ぶ（バニラの空気抵抗で失速しない） */
    LAUNCH,
    /** v=速度ベクトル、ticks=続ける時間、a=終わった後に残る速度の割合 */
    RUSH,
    /** ticks の間、自分では動けない */
    ROOT,
    /** 滑空の許可。a>0 で開始、0 で終了 */
    GLIDE,
    /** 直前の申告を却下。先読みした動きをやめる */
    REJECT,
    /** 変わり身の受付開始。ticks=受付時間 */
    SUBSTITUTE_WINDOW,
    /** 変わり身・術での瞬間移動の直後。a=向く方角、v.y=縦の角度、ticks=空中で留まる時間 */
    BLINKED,
    /** 空中跳躍・空中瞬身を使える状態に戻す */
    REFRESH;

    static final StreamCodec<ByteBuf, MoveCommand> CODEC =
        ByteBufCodecs.idMapper(ByIdMap.continuous(MoveCommand::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), MoveCommand::ordinal);
}
