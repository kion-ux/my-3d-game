package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 里の人の言葉。言い回しは lang にあり、見る人の言葉で出る */
public final class SatoNet {
    /** @param key 台詞の束（greet, talk …） @param pick 何番目の言い回しか。数を超えれば回る */
    public record Talk(int entity, String key, int pick) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(NkId.of("sato_talk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Talk> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Talk::entity, ByteBufCodecs.STRING_UTF8, Talk::key, ByteBufCodecs.VAR_INT, Talk::pick, Talk::new);

        @Override
        public Type<Talk> type() {
            return TYPE;
        }
    }

    private SatoNet() {}

    static void init(IEventBus modBus) {
        // クライアント専用クラスはラムダの中でだけ参照する（専用サーバーで読み込ませない）
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> e.registrar("1").playToClient(Talk.TYPE, Talk.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.entity.SatoLines.say(p)));
    }

    static void talk(Entity who, String key, int pick) {
        CoreNet.toTrackingAndSelf(who, new Talk(who.getId(), key, pick));
    }
}
