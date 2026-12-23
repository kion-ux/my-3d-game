package dev.kiso.ninkai.core;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.Level;

/**
 * サーバーの設定のうち、クライアントの予測（消費量の表示・印の速さ）に必要な値。ログイン時と設定の再読込時に配る。
 * 両サイドで {@link #of} を使えば同じ値が得られる。
 */
public record CoreRules(float power, float chakraCost, float chakraRegen, float cooldown, float signSpeed, float manualPower, float manualCost,
                        int maxLevel, int statCap, boolean levelRequired, boolean creativeNoCooldown) implements CustomPacketPayload {
    public static final Type<CoreRules> TYPE = new Type<>(NkId.of("rules"));
    public static final StreamCodec<ByteBuf, CoreRules> STREAM_CODEC = StreamCodec.of((b, r) -> {
        b.writeFloat(r.power).writeFloat(r.chakraCost).writeFloat(r.chakraRegen).writeFloat(r.cooldown).writeFloat(r.signSpeed);
        b.writeFloat(r.manualPower).writeFloat(r.manualCost).writeInt(r.maxLevel).writeInt(r.statCap);
        b.writeBoolean(r.levelRequired).writeBoolean(r.creativeNoCooldown);
    }, b -> new CoreRules(b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
        b.readFloat(), b.readFloat(), b.readInt(), b.readInt(), b.readBoolean(), b.readBoolean()));

    private static final CoreRules DEFAULT = new CoreRules(1F, 1F, 1F, 1F, 1F, 1.25F, 0.8F, 100, 50, true, false);
    private static volatile CoreRules server = DEFAULT;
    private static volatile CoreRules client = DEFAULT;

    public static CoreRules of(Level level) {
        return level.isClientSide ? client : server;
    }

    public static CoreRules server() {
        return server;
    }

    public static void setClient(CoreRules rules) {
        client = rules;
    }

    /** 設定ファイルが読まれた/変わった時に作り直す */
    static void reload() {
        server = new CoreRules(CoreConfig.POWER.get().floatValue(), CoreConfig.CHAKRA_COST.get().floatValue(), CoreConfig.CHAKRA_REGEN.get().floatValue(),
            CoreConfig.COOLDOWN.get().floatValue(), CoreConfig.SIGN_SPEED.get().floatValue(), CoreConfig.MANUAL_POWER.get().floatValue(),
            CoreConfig.MANUAL_COST.get().floatValue(), CoreConfig.MAX_LEVEL.get(), CoreConfig.STAT_CAP.get(), CoreConfig.LEVEL_REQUIRED.get(),
            CoreConfig.CREATIVE_NO_COOLDOWN.get());
    }

    @Override
    public Type<CoreRules> type() {
        return TYPE;
    }
}
