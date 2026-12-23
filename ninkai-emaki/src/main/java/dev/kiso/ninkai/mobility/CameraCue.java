package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.mobility.MobilityNet.CameraPayload;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * サーバーからのカメラ演出。術の本体（サーバー側）から直接呼べる。クライアント側だけで完結する演出は
 * {@code client.camera.CameraShake / CameraKick / CameraCinematic} を直接使う。
 */
public final class CameraCue {
    public enum Kind {
        SHAKE, KICK, CINEMATIC, FOV;

        static final StreamCodec<ByteBuf, Kind> CODEC =
            ByteBufCodecs.idMapper(ByIdMap.continuous(Kind::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), Kind::ordinal);
    }

    private CameraCue() {}

    /**
     * 爆発などの揺れ。中心から離れるほど弱くなり、radius で 0 になる。
     * @param strength 0..1。0.2=軽い打撃 / 0.45=爆発 / 0.7=大技 / 1.0=S級の最後の一撃
     */
    public static void shake(ServerLevel level, Vec3 pos, float strength, float radius) {
        PacketDistributor.sendToPlayersNear(level, null, pos.x, pos.y, pos.z, radius, new CameraPayload(Kind.SHAKE, pos, strength, radius, 0, 0, ""));
    }

    /** 術者本人だけの揺れ（反動・着地） */
    public static void shakeSelf(ServerPlayer player, float strength) {
        PacketDistributor.sendToPlayer(player, new CameraPayload(Kind.SHAKE, player.position(), strength, 0, 0, 0, ""));
    }

    /** 視点を一瞬はじく。角度は度（pitch が負で上へ跳ねる）。照準は動かない */
    public static void kick(ServerPlayer player, float pitch, float yaw, float roll) {
        PacketDistributor.sendToPlayer(player, new CameraPayload(Kind.KICK, Vec3.ZERO, pitch, yaw, roll, 0, ""));
    }

    /** 視野角を一瞬だけ変える。amount=割合（0.15 で 15% 広がる、負で寄る）、ticks=戻るまで */
    public static void fov(ServerPlayer player, float amount, int ticks) {
        PacketDistributor.sendToPlayer(player, new CameraPayload(Kind.FOV, Vec3.ZERO, amount, ticks, 0, 0, ""));
    }

    /** 登録済みのカットを再生する。名前は {@code client.camera.CameraCinematic} を参照 */
    public static void cinematic(ServerPlayer player, String shot) {
        PacketDistributor.sendToPlayer(player, new CameraPayload(Kind.CINEMATIC, player.position(), 0, 0, 0, player.getId(), shot));
    }
}
