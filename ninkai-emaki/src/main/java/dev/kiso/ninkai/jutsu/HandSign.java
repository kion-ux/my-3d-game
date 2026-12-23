package dev.kiso.ninkai.jutsu;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/** 十二支の印＋合掌。手動結印では QWER / ASDF / ZXCV の12キー＋スペースに対応する。 */
public enum HandSign implements StringRepresentable {
    NE("ne", "子", 'Q'),
    USHI("ushi", "丑", 'W'),
    TORA("tora", "寅", 'E'),
    U("u", "卯", 'R'),
    TATSU("tatsu", "辰", 'A'),
    MI("mi", "巳", 'S'),
    UMA("uma", "午", 'D'),
    HITSUJI("hitsuji", "未", 'F'),
    SARU("saru", "申", 'Z'),
    TORI("tori", "酉", 'X'),
    INU("inu", "戌", 'C'),
    I("i", "亥", 'V'),
    GASSHO("gassho", "合", ' ');

    public static final Codec<HandSign> CODEC = StringRepresentable.fromEnum(HandSign::values);
    public static final StreamCodec<ByteBuf, HandSign> STREAM_CODEC =
        ByteBufCodecs.idMapper(ByIdMap.continuous(HandSign::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), HandSign::ordinal);
    public static final StreamCodec<ByteBuf, List<HandSign>> LIST_STREAM_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list(32));

    private final String id;
    public final String kanji;
    public final char key;

    HandSign(String id, String kanji, char key) {
        this.id = id;
        this.kanji = kanji;
        this.key = key;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public MutableComponent displayName() {
        return Component.translatable("sign.ninkai." + id);
    }
}
