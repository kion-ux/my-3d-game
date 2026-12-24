package dev.kiso.ninkai.mobility.wire;

import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 鉤糸の通信。位置の計算は本人のクライアントが行い、サーバーは「そこに掛けられるか」を確かめて周囲へ配る。 */
public final class WireNet {
    /** 遠い座標でも糸の先がずれないよう、つかまった所は double で送る */
    private static final StreamCodec<ByteBuf, Vec3> POS = StreamCodec.composite(
        ByteBufCodecs.DOUBLE, v -> v.x, ByteBufCodecs.DOUBLE, v -> v.y, ByteBufCodecs.DOUBLE, v -> v.z, Vec3::new);

    private WireNet() {}

    /** C→S: 糸を放った。hand 0=右 1=左 */
    public record Shot(byte hand, WireKind kind, Vec3 at, BlockPos block, int entity) implements CustomPacketPayload {
        public static final Type<Shot> TYPE = new Type<>(NkId.of("wire_shot"));
        static final StreamCodec<ByteBuf, Shot> CODEC = StreamCodec.composite(ByteBufCodecs.BYTE, Shot::hand, WireKind.CODEC, Shot::kind, POS, Shot::at,
            BlockPos.STREAM_CODEC, Shot::block, ByteBufCodecs.VAR_INT, Shot::entity, Shot::new);

        @Override
        public Type<Shot> type() {
            return TYPE;
        }
    }

    /** C→S: 糸を離した。style=離す姿（{@link WireStyle}、-1=姿なし） */
    public record Release(byte hand, byte style) implements CustomPacketPayload {
        public static final Type<Release> TYPE = new Type<>(NkId.of("wire_release"));
        static final StreamCodec<ByteBuf, Release> CODEC = StreamCodec.composite(ByteBufCodecs.BYTE, Release::hand, ByteBufCodecs.BYTE, Release::style, Release::new);

        @Override
        public Type<Release> type() {
            return TYPE;
        }
    }

    /** 周囲へ配る出来事 */
    public static final byte SHOT = 0, HELD = 1, GONE = 2, SNAP = 3;

    /** S→C: だれかの糸の様子。本人へは SNAP（サーバーが認めなかった・切れた）だけを送る */
    public record Line(int player, byte hand, byte op, WireKind kind, Vec3 at, int entity, byte style) implements CustomPacketPayload {
        public static final Type<Line> TYPE = new Type<>(NkId.of("wire_line"));
        static final StreamCodec<ByteBuf, Line> CODEC = new StreamCodec<>() {
            @Override
            public Line decode(ByteBuf b) {
                return new Line(ByteBufCodecs.VAR_INT.decode(b), b.readByte(), b.readByte(), WireKind.CODEC.decode(b), POS.decode(b), ByteBufCodecs.VAR_INT.decode(b), b.readByte());
            }

            @Override
            public void encode(ByteBuf b, Line l) {
                ByteBufCodecs.VAR_INT.encode(b, l.player);
                b.writeByte(l.hand);
                b.writeByte(l.op);
                WireKind.CODEC.encode(b, l.kind);
                POS.encode(b, l.at);
                ByteBufCodecs.VAR_INT.encode(b, l.entity);
                b.writeByte(l.style);
            }
        };

        @Override
        public Type<Line> type() {
            return TYPE;
        }
    }

    public static void register(PayloadRegistrar r) {
        r.playToServer(Shot.TYPE, Shot.CODEC, (p, c) -> WireServer.onShot((ServerPlayer) c.player(), p));
        r.playToServer(Release.TYPE, Release.CODEC, (p, c) -> WireServer.onRelease((ServerPlayer) c.player(), p));
        r.playToClient(Line.TYPE, Line.CODEC, (p, c) -> dev.kiso.ninkai.client.fx.wind.Wires.receive(p));
    }
}
