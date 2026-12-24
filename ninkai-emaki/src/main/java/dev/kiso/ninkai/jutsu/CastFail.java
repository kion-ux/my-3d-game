package dev.kiso.ninkai.jutsu;

import dev.kiso.ninkai.util.NkId;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 術が出なかった理由。<b>常に1つだけ</b>で、数字を伴う（「チャクラが足りない（40 必要 / 31）」）。
 *
 * @param jutsu  対象の術（手動結印の不一致などでは null）
 * @param need   NO_CHAKRA=必要量 / COOLDOWN=残り秒
 * @param have   NO_CHAKRA=現在量
 * @param custom CONDITION の時の文（術ごとの条件）
 */
public record CastFail(Reason reason, @Nullable ResourceLocation jutsu, float need, float have, @Nullable Component custom) implements CustomPacketPayload {
    public enum Reason {
        /** 習得していない */
        NOT_LEARNED,
        /** 封術状態 */
        SEALED,
        /** 凍結・眠りなどで体が動かない */
        STUNNED,
        /** チャクラ不足（need / have） */
        NO_CHAKRA,
        /** クールダウン中（need=残り秒） */
        COOLDOWN,
        /** 術ごとの条件（custom） */
        CONDITION,
        /** 秘伝: 流派の得物を持っていない（custom=得物の名） */
        NO_WEAPON,
        /** 別の術を結んでいる最中 */
        BUSY,
        /** 手動結印の列に一致する術がない */
        NO_MATCH,
        /** 攻撃を受けて印が崩れた */
        INTERRUPTED,
        /** 持続・切替・術装の維持チャクラが尽きた */
        DRAINED
    }

    public static CastFail of(Reason reason, @Nullable Jutsu jutsu) {
        return new CastFail(reason, jutsu == null ? null : jutsu.id(), 0F, 0F, null);
    }

    public static CastFail chakra(Jutsu jutsu, float need, float have) {
        return new CastFail(Reason.NO_CHAKRA, jutsu.id(), need, have, null);
    }

    public static CastFail cooldown(Jutsu jutsu, int ticks) {
        return new CastFail(Reason.COOLDOWN, jutsu.id(), ticks / 20F, 0F, null);
    }

    public static CastFail condition(@Nullable Jutsu jutsu, @Nullable Component text) {
        return new CastFail(Reason.CONDITION, jutsu == null ? null : jutsu.id(), 0F, 0F, text);
    }

    public static CastFail weapon(Jutsu jutsu) {
        return new CastFail(Reason.NO_WEAPON, jutsu.id(), 0F, 0F, Component.translatable("item.ninkai." + jutsu.style().weapon.getPath()));
    }

    /** 画面に出す1行（言語キー {@code fail.ninkai.*}） */
    public MutableComponent message() {
        String key = "fail.ninkai." + reason.name().toLowerCase(Locale.ROOT);
        return switch (reason) {
            // 必要量は切り上げ、現在量は切り捨て。「40 必要 / 40」という矛盾した表示を避ける
            case NO_CHAKRA -> Component.translatable(key, Mth.ceil(need), Mth.floor(have));
            case COOLDOWN -> Component.translatable(key, String.format(Locale.ROOT, "%.1f", Math.max(0.1F, need)));
            case CONDITION -> custom != null ? custom.copy() : Component.translatable(key);
            case NO_WEAPON -> Component.translatable(key, custom == null ? "" : custom);
            default -> Component.translatable(key);
        };
    }

    public static final Type<CastFail> TYPE = new Type<>(NkId.of("cast_fail"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CastFail> STREAM_CODEC = StreamCodec.of((b, f) -> {
        b.writeEnum(f.reason);
        b.writeNullable(f.jutsu, (o, v) -> o.writeResourceLocation(v));
        b.writeFloat(f.need);
        b.writeFloat(f.have);
        b.writeBoolean(f.custom != null);
        if (f.custom != null) ComponentSerialization.STREAM_CODEC.encode(b, f.custom);
    }, b -> new CastFail(b.readEnum(Reason.class), b.readNullable(o -> o.readResourceLocation()), b.readFloat(), b.readFloat(),
        b.readBoolean() ? ComponentSerialization.STREAM_CODEC.decode(b) : null));

    @Override
    public Type<CastFail> type() {
        return TYPE;
    }
}
