package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.util.NkId;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 店のやりとり。客が送るのは「どれを・いくつ・いくらのつもりで」だけ。値も残りも距離も {@link Counter} がサーバーで見る */
public final class MiseNet {
    /** 品代の内訳に出す事情 */
    public record Rate(float factor, String why) {}

    /** 持ち物の1ますの引き取り値と、研ぎ・直しの値。0 は受けない */
    public record Slot(int slot, int sell, int togi, int naoshi) {}

    /**
     * 店の今。
     *
     * @param left  棚の順の残り（-1 は尽きない）
     * @param cut   棚の順に、負けてもらった品 1 / 掛け合い済みで駄目だった品 2
     * @param tries あと何回掛け合えるか
     * @param cash  帳場の銭
     */
    public record State(int entity, int[] left, byte[] cut, int tries, int cash, boolean heard, List<Rate> rates, List<Slot> bag) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(NkId.of("mise_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.of((b, s) -> {
            b.writeVarInt(s.entity);
            b.writeVarIntArray(s.left);
            b.writeByteArray(s.cut);
            b.writeVarInt(s.tries);
            b.writeVarInt(s.cash);
            b.writeBoolean(s.heard);
            b.writeCollection(s.rates, (q, r) -> {
                q.writeFloat(r.factor);
                q.writeUtf(r.why);
            });
            b.writeCollection(s.bag, (q, r) -> {
                q.writeVarInt(r.slot);
                q.writeVarInt(r.sell);
                q.writeVarInt(r.togi);
                q.writeVarInt(r.naoshi);
            });
        }, b -> new State(b.readVarInt(), b.readVarIntArray(), b.readByteArray(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readList(q -> new Rate(q.readFloat(), q.readUtf())),
            b.readList(q -> new Slot(q.readVarInt(), q.readVarInt(), q.readVarInt(), q.readVarInt()))));

        @Override
        public Type<State> type() {
            return TYPE;
        }

        /** 全部の事情を掛けた値打ち */
        public float rate() {
            float f = 1F;
            for (Rate r : rates) f *= r.factor;
            return f;
        }
    }

    /** 暖簾をくぐる */
    public record Open(int entity, Trade trade, int yagou, boolean togi, boolean naoshi, int rumour, List<Offer> offers, State state) implements CustomPacketPayload {
        public Open {
            offers = List.copyOf(offers); // 通信の側で後から書き出すので、写しを持つ
        }

        public static final Type<Open> TYPE = new Type<>(NkId.of("mise_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> STREAM_CODEC = StreamCodec.of((b, o) -> {
            b.writeVarInt(o.entity);
            Trade.STREAM_CODEC.encode(b, o.trade);
            b.writeVarInt(o.yagou);
            b.writeBoolean(o.togi);
            b.writeBoolean(o.naoshi);
            b.writeVarInt(o.rumour);
            Offer.LIST.encode(b, o.offers);
            State.STREAM_CODEC.encode(b, o.state);
        }, b -> new Open(b.readVarInt(), Trade.STREAM_CODEC.decode(b), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readVarInt(), Offer.LIST.decode(b), State.STREAM_CODEC.decode(b)));

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** 掛け合いの始まり。珠の動きは seed で決まる */
    public record Game(int seed, float hard, String key) implements CustomPacketPayload {
        public static final Type<Game> TYPE = new Type<>(NkId.of("mise_game"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Game> STREAM_CODEC = StreamCodec.of((b, g) -> {
            b.writeInt(g.seed);
            b.writeFloat(g.hard);
            b.writeUtf(g.key);
        }, b -> new Game(b.readInt(), b.readFloat(), b.readUtf()));

        @Override
        public Type<Game> type() {
            return TYPE;
        }
    }

    public enum What { BUY, SELL, TOGI, NAOSHI, HAGGLE, RUMOUR, CLOSED }

    public enum Why { OK, SHORT, FULL, GONE, BROKE, CHANGED, MISS, NONE }

    /** 事の次第。amount は動いた銭 */
    public record Done(What what, Why why, String key, int count, int amount, Component note) implements CustomPacketPayload {
        public static final Type<Done> TYPE = new Type<>(NkId.of("mise_done"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Done> STREAM_CODEC = StreamCodec.of((b, d) -> {
            b.writeEnum(d.what);
            b.writeEnum(d.why);
            b.writeUtf(d.key);
            b.writeVarInt(d.count);
            b.writeVarInt(d.amount);
            ComponentSerialization.STREAM_CODEC.encode(b, d.note);
        }, b -> new Done(b.readEnum(What.class), b.readEnum(Why.class), b.readUtf(), b.readVarInt(), b.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(b)));

        @Override
        public Type<Done> type() {
            return TYPE;
        }
    }

    /** 商人がしゃべる（周りの全員に見える） */
    public record Talk(int entity, int say, int pick) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(NkId.of("mise_talk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Talk> STREAM_CODEC = StreamCodec.of((b, t) -> {
            b.writeVarInt(t.entity);
            b.writeByte(t.say);
            b.writeInt(t.pick);
        }, b -> new Talk(b.readVarInt(), b.readByte(), b.readInt()));

        @Override
        public Type<Talk> type() {
            return TYPE;
        }
    }

    public enum Act { BUY, SELL, TOGI, NAOSHI, HAGGLE, PRESS, RUMOUR, CLOSE }

    /**
     * 客の頼み。
     *
     * @param key    品の名札（SELL・TOGI・NAOSHI では空）
     * @param a      BUY=いくつ / SELL=ますの番号 / PRESS=弾いた時刻(ms)
     * @param b      SELL=いくつ
     * @param expect 画面に出ていた合計。食い違えば売らずに棚を送り直す
     */
    public record Ask(int entity, Act act, String key, int a, int b, int expect) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(NkId.of("mise_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Ask> STREAM_CODEC = StreamCodec.of((b, k) -> {
            b.writeVarInt(k.entity);
            b.writeEnum(k.act);
            b.writeUtf(k.key, 160);
            b.writeVarInt(k.a);
            b.writeVarInt(k.b);
            b.writeVarInt(k.expect);
        }, b -> new Ask(b.readVarInt(), b.readEnum(Act.class), b.readUtf(160), b.readVarInt(), b.readVarInt(), b.readVarInt()));

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    private MiseNet() {}

    static void init(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, MiseNet::register);
    }

    private static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        // クライアント専用クラスはラムダの中でだけ参照する（専用サーバーで読み込ませない）
        r.playToClient(Open.TYPE, Open.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.mise.MiseClient.open(p));
        r.playToClient(State.TYPE, State.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.mise.MiseClient.state(p));
        r.playToClient(Game.TYPE, Game.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.mise.MiseClient.game(p));
        r.playToClient(Done.TYPE, Done.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.mise.MiseClient.done(p));
        r.playToClient(Talk.TYPE, Talk.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.mise.Bubbles.say(p));
        r.playToServer(Ask.TYPE, Ask.STREAM_CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer sp) Counter.ask(sp, p);
        });
    }

    static void send(ServerPlayer p, CustomPacketPayload payload) {
        CoreNet.toPlayer(p, payload);
    }
}
