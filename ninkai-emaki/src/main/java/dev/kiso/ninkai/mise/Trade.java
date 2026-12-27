package dev.kiso.ninkai.mise;

import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

/** 店の商い。品は {@code data/ninkai/mise/<id>.json}、装いは {@code data/ninkai/ninkai/npc_look/mise_<id>.json}、台詞は {@code mise.say.<id>.*} */
public enum Trade implements StringRepresentable {
    MAKIMONO(0x5B3A6E), BUKI(0x8A2E22), DOUGU(0x2F4A6E), YOROZU(0x9A6A2A), KUSURI(0x4F7048), CHAYA(0xA85A2C), GOFUKU(0xB23A52), GYOUSHOU(0x5C6A62);

    /** 看板と暖簾の色 */
    public final int color;
    public final String id = name().toLowerCase(Locale.ROOT);
    private static final Trade[] ALL = values();
    public static final StreamCodec<ByteBuf, Trade> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(Trade::at, Trade::ordinal);
    /** 屋号の数。lang の mise.yagou.<id>.0… */
    public static final int YAGOU = 4;

    Trade(int color) {
        this.color = color;
    }

    public static Trade at(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }

    /** 設計図の印などから。知らない名はよろず屋 */
    public static Trade of(String s) {
        for (Trade t : ALL) if (t.id.equals(s)) return t;
        return switch (s) {
            case "kaji" -> BUKI;
            case "meshi", "yado" -> CHAYA;
            default -> YOROZU;
        };
    }

    /** 商いの名（巻物屋・武器屋 …） */
    public Component label() {
        return Component.translatable("mise.trade." + id);
    }

    /** 屋号 */
    public Component yagou(int pick) {
        return Component.translatable("mise.yagou." + id + "." + Math.floorMod(pick, YAGOU));
    }

    /** 一つ所に構えず、道を行く */
    public boolean roams() {
        return this == GYOUSHOU;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
