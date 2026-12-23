package dev.kiso.ninkai.mixin.input;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 専用サーバーの「飛行は許可されていません」判定。検証済みの忍の動きの間だけ数え直す。 */
@Mixin(ServerGamePacketListenerImpl.class)
public interface ServerFlyingAccess {
    @Accessor("aboveGroundTickCount")
    void ninkai$aboveGroundTicks(int ticks);
}
