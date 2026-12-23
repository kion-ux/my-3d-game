package dev.kiso.ninkai.net;

import dev.kiso.ninkai.util.NkId;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 節目の知らせ。文章はクライアントが {@link Kind} から組み立てる */
public record NoticePayload(Kind kind, String id, int a, int b) implements CustomPacketPayload {
    public enum Kind {
        /** a=前のレベル b=新しいレベル */
        LEVEL_UP,
        /** id=称号 */
        TITLE,
        /** id=術 */
        LEARNED,
        /** id=術 a=段階(Mastery の番号) b=熟練度 */
        MASTERY,
        /** id=術 a=得た経験値 */
        FIRST_USE,
        /** id=勢力 a=増減 b=現在 */
        REPUTATION
    }

    public static final Type<NoticePayload> TYPE = new Type<>(NkId.of("notice"));
    public static final StreamCodec<FriendlyByteBuf, NoticePayload> STREAM_CODEC = StreamCodec.of((b, p) -> {
        b.writeEnum(p.kind);
        b.writeUtf(p.id);
        b.writeInt(p.a);
        b.writeInt(p.b);
    }, b -> new NoticePayload(b.readEnum(Kind.class), b.readUtf(), b.readInt(), b.readInt()));

    @Override
    public Type<NoticePayload> type() {
        return TYPE;
    }
}
