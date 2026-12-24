package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 機動・照準・カメラ演出の通信。 */
public final class MobilityNet {
    private static final StreamCodec<ByteBuf, MoveState> STATE =
        ByteBufCodecs.idMapper(ByIdMap.continuous(MoveState::ordinal, MoveState.values(), ByIdMap.OutOfBoundsStrategy.ZERO), MoveState::ordinal);

    private static final StreamCodec<ByteBuf, Vec3> VEC = new StreamCodec<>() {
        @Override
        public Vec3 decode(ByteBuf b) {
            return new Vec3(b.readFloat(), b.readFloat(), b.readFloat());
        }

        @Override
        public void encode(ByteBuf b, Vec3 v) {
            b.writeFloat((float) v.x);
            b.writeFloat((float) v.y);
            b.writeFloat((float) v.z);
        }
    };

    private MobilityNet() {}

    /** C→S: 続いている移動状態が変わった */
    public record StatePayload(MoveState state) implements CustomPacketPayload {
        public static final Type<StatePayload> TYPE = new Type<>(NkId.of("move_state"));
        static final StreamCodec<ByteBuf, StatePayload> CODEC = STATE.map(StatePayload::new, StatePayload::state);

        @Override
        public Type<StatePayload> type() {
            return TYPE;
        }
    }

    /** C→S: 一瞬の動きをした */
    public record ActionPayload(MoveAction action, Vec3 dir, float power) implements CustomPacketPayload {
        public static final Type<ActionPayload> TYPE = new Type<>(NkId.of("move_action"));
        static final StreamCodec<ByteBuf, ActionPayload> CODEC = StreamCodec.composite(
            MoveAction.CODEC, ActionPayload::action, VEC, ActionPayload::dir, ByteBufCodecs.FLOAT, ActionPayload::power, ActionPayload::new);

        @Override
        public Type<ActionPayload> type() {
            return TYPE;
        }
    }

    /** C→S: 照準。x,y,z = (カメラ位置 - 目の位置) × 256。向きは移動パケットの視線と同じなので送らない。lock = 固定中の相手のID+1（0=なし） */
    public record AimPayload(short x, short y, short z, int lock) implements CustomPacketPayload {
        public static final Type<AimPayload> TYPE = new Type<>(NkId.of("aim"));
        static final StreamCodec<ByteBuf, AimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.SHORT, AimPayload::x, ByteBufCodecs.SHORT, AimPayload::y, ByteBufCodecs.SHORT, AimPayload::z,
            ByteBufCodecs.VAR_INT, AimPayload::lock, AimPayload::new);

        @Override
        public Type<AimPayload> type() {
            return TYPE;
        }
    }

    /** S→C: 本人への機動の指示 */
    public record CommandPayload(MoveCommand command, Vec3 v, float a, int ticks) implements CustomPacketPayload {
        public static final Type<CommandPayload> TYPE = new Type<>(NkId.of("move_command"));
        static final StreamCodec<ByteBuf, CommandPayload> CODEC = StreamCodec.composite(
            MoveCommand.CODEC, CommandPayload::command, VEC, CommandPayload::v, ByteBufCodecs.FLOAT, CommandPayload::a,
            ByteBufCodecs.VAR_INT, CommandPayload::ticks, CommandPayload::new);

        @Override
        public Type<CommandPayload> type() {
            return TYPE;
        }
    }

    /** S→C: カメラ演出（{@link CameraCue}） */
    public record CameraPayload(CameraCue.Kind kind, Vec3 pos, float a, float b, float c, int entity, String shot) implements CustomPacketPayload {
        public static final Type<CameraPayload> TYPE = new Type<>(NkId.of("camera_cue"));
        static final StreamCodec<ByteBuf, CameraPayload> CODEC = new StreamCodec<>() {
            @Override
            public CameraPayload decode(ByteBuf b) {
                return new CameraPayload(CameraCue.Kind.CODEC.decode(b), VEC.decode(b), b.readFloat(), b.readFloat(), b.readFloat(),
                    ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.STRING_UTF8.decode(b));
            }

            @Override
            public void encode(ByteBuf b, CameraPayload p) {
                CameraCue.Kind.CODEC.encode(b, p.kind);
                VEC.encode(b, p.pos);
                b.writeFloat(p.a);
                b.writeFloat(p.b);
                b.writeFloat(p.c);
                ByteBufCodecs.VAR_INT.encode(b, p.entity);
                ByteBufCodecs.STRING_UTF8.encode(b, p.shot);
            }
        };

        @Override
        public Type<CameraPayload> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        dev.kiso.ninkai.mobility.wire.WireNet.register(r);
        r.playToServer(StatePayload.TYPE, StatePayload.CODEC, (p, c) -> MobilityServer.onState((ServerPlayer) c.player(), p));
        r.playToServer(ActionPayload.TYPE, ActionPayload.CODEC, (p, c) -> MobilityServer.onAction((ServerPlayer) c.player(), p));
        r.playToServer(AimPayload.TYPE, AimPayload.CODEC, (p, c) -> MobilityServer.onAim((ServerPlayer) c.player(), p));
        r.playToClient(CommandPayload.TYPE, CommandPayload.CODEC, (p, c) -> dev.kiso.ninkai.client.input.move.MoveEngine.onCommand(p));
        r.playToClient(CameraPayload.TYPE, CameraPayload.CODEC, (p, c) -> dev.kiso.ninkai.client.camera.CameraClient.onCue(p));
    }
}
