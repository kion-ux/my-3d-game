package dev.kiso.ninkai.jutsu;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/**
 * 術の15系統（属性の10系統は30術ずつ、ほかの5系統は10術ずつ、合計350術）と、末尾に秘伝。並び順 = HUD の並び順 = 既定キーの並び順。
 * 色は 0xRRGGBB。{@code main}=基調、{@code bright}=芯/発光、{@code dark}=影/縁。
 */
public enum School implements StringRepresentable {
    KATON("katon", "火", '1', 0xFF5A1E, 0xFFD36B, 0x7A1408),
    FUTON("futon", "風", '2', 0x5FE0C0, 0xE6FFF5, 0x14584F),
    RAITON("raiton", "雷", '3', 0x7C8CFF, 0xEAF2FF, 0x2A2378),
    DOTON("doton", "土", '4', 0xC98A3C, 0xF6D79A, 0x54331A),
    SUITON("suiton", "水", '5', 0x3AA0F0, 0xC9F4FF, 0x0E3A78),
    KUCHIYOSE("kuchiyose", "口", 'P', 0xE8B04A, 0xFFF0C4, 0x6B3A12),
    MOKUTON("mokuton", "木", 'B', 0x7BC043, 0xE2F7A6, 0x2C4A17),
    TAIJUTSU("taijutsu", "体", 'N', 0xF08A5D, 0xFFE9D2, 0x6E2A1E),
    EITON("eiton", "影", 'J', 0x8A5CC8, 0xD9B8FF, 0x1B1030),
    HYOTON("hyoton", "氷", 'K', 0x7FD8F5, 0xF2FDFF, 0x245A86),
    SATON("saton", "砂", 'L', 0xDDB765, 0xFFEFC2, 0x5C4A2C),
    FUUIN("fuuin", "封", 'Y', 0xD8433B, 0xFFE3B8, 0x5E1016),
    YOTON("yoton", "熔", 'U', 0xFF7A1A, 0xFFF08A, 0x3A0C06),
    NINPO("ninpo", "忍", 'I', 0xE9E2D0, 0xFFFFFF, 0x2B2A33),
    DOUJUTSU("doujutsu", "瞳", 'O', 0xD04A9A, 0xFFC4E6, 0x4A0F3E),
    /** 秘伝。350術の外。知る者にだけ見える（{@link #secret()}）。流派ごとの色と得物は {@code jutsu.hiden.HidenStyle}。得意系統にはならない */
    HIDEN("hiden", "秘", 'M', 0xB3263A, 0xF6E6C4, 0x16121A);

    /** 誰にでも見える15系統 */
    public static final List<School> OPEN = Arrays.stream(values()).filter(s -> !s.secret()).toList();

    public static final Codec<School> CODEC = StringRepresentable.fromEnum(School::values);
    public static final StreamCodec<ByteBuf, School> STREAM_CODEC =
        ByteBufCodecs.idMapper(ByIdMap.continuous(School::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), School::ordinal);

    private final String id;
    public final String kanji;
    /** 忍モード中の既定キー（英大文字または数字） */
    public final char defaultKey;
    public final int main;
    public final int bright;
    public final int dark;

    School(String id, String kanji, char defaultKey, int main, int bright, int dark) {
        this.id = id;
        this.kanji = kanji;
        this.defaultKey = defaultKey;
        this.main = main;
        this.bright = bright;
        this.dark = dark;
    }

    /** 知らない者には在ることも見せない系統 */
    public boolean secret() {
        return this == HIDEN;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    /** 言語キー {@code school.ninkai.<id>}（例: 火遁） */
    public MutableComponent displayName() {
        return Component.translatable("school.ninkai." + id);
    }
}
