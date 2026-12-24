package dev.kiso.ninkai.mobility.wire;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

/** 鉤糸が何につかまっているか */
public enum WireKind {
    /** ブロックの面 */
    BLOCK,
    /** 空杭: 宙に打ったチャクラの杭 */
    PEG,
    /** 糸引き: 生き物 */
    ENTITY,
    /** 角に引っ掛かって、つかまる所が移った（新しく放ったわけではない） */
    BEND;

    static final StreamCodec<ByteBuf, WireKind> CODEC =
        ByteBufCodecs.idMapper(ByIdMap.continuous(WireKind::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), WireKind::ordinal);
}
