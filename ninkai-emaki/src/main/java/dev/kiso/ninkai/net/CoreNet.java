package dev.kiso.ninkai.net;

import dev.kiso.ninkai.core.CoreRules;
import dev.kiso.ninkai.jutsu.CastFail;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.HandSign;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStat;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** コアの通信。受信側の処理は {@code client.core.ClientNet}、検証は {@link CastManager} が行う。 */
public final class CoreNet {
    private static final String VERSION = "1";

    private CoreNet() {}

    public static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar(VERSION);
        // クライアント専用クラスはラムダの中でだけ参照する（専用サーバーで読み込ませない）
        r.playToClient(CoreRules.TYPE, CoreRules.STREAM_CODEC, (p, c) -> CoreRules.setClient(p));
        r.playToClient(NinjaSyncPayload.TYPE, NinjaSyncPayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.ninja(p));
        r.playToClient(VitalsPayload.TYPE, VitalsPayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.vitals(p));
        r.playToClient(ProgressPayload.TYPE, ProgressPayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.progress(p));
        r.playToClient(CooldownPayload.TYPE, CooldownPayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.cooldown(p));
        r.playToClient(MasteryPayload.TYPE, MasteryPayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.mastery(p));
        r.playToClient(CastStatePayload.TYPE, CastStatePayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.cast(p));
        r.playToClient(StatusPayload.TYPE, StatusPayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.status(p));
        r.playToClient(CastFail.TYPE, CastFail.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.CastFeedback.fail(p));
        r.playToClient(FollowUpPayload.TYPE, FollowUpPayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.ClientNet.followUp(p));
        r.playToClient(NoticePayload.TYPE, NoticePayload.STREAM_CODEC, (p, c) -> dev.kiso.ninkai.client.core.CastFeedback.notice(p));

        r.playToServer(CastStartPayload.TYPE, CastStartPayload.STREAM_CODEC, (p, c) -> {
            if (sender(c) instanceof ServerPlayer sp) CastManager.inputStart(sp, p.jutsu(), p.serial());
        });
        r.playToServer(CastInputPayload.TYPE, CastInputPayload.STREAM_CODEC, (p, c) -> {
            if (sender(c) instanceof ServerPlayer sp) input(sp, p.action(), p.arg());
        });
    }

    /** 頻度の上限を超えた送信者からの操作は捨てる */
    private static ServerPlayer sender(IPayloadContext c) {
        return c.player() instanceof ServerPlayer p && CastManager.allowPacket(p) ? p : null;
    }

    private static void input(ServerPlayer p, CastInputPayload.Action action, int arg) {
        switch (action) {
            case RELEASE -> CastManager.release(p);
            case CANCEL -> CastManager.inputCancel(p);
            case FOLLOW_UP -> CastManager.followUp(p);
            case NINJA_MODE -> NinjaLogic.setNinjaMode(p, arg != 0);
            case MANUAL_BEGIN -> CastManager.manualBegin(p, arg);
            case MANUAL_SIGN -> {
                if (arg >= 0 && arg < HandSign.values().length) CastManager.manualSign(p, HandSign.values()[arg]);
            }
            case MANUAL_END -> CastManager.manualEnd(p, arg != 0);
            case MODE_SLOT -> CastManager.modeSlot(p, arg);
            case MODE_PRIMARY -> CastManager.modeButton(p, CastManager.ModeButton.PRIMARY, arg != 0);
            case MODE_SECONDARY -> CastManager.modeButton(p, CastManager.ModeButton.SECONDARY, arg != 0);
            case MODE_SPECIAL -> CastManager.modeButton(p, CastManager.ModeButton.SPECIAL, arg != 0);
            case ALLOCATE -> {
                int stat = arg & 0xFF;
                if (stat < NinjaStat.values().length) NinjaLogic.allocate(p, NinjaStat.values()[stat], arg >> 8);
            }
            case INVALID -> { }
        }
    }

    public static void toPlayer(ServerPlayer p, CustomPacketPayload payload) {
        if (p.connection != null && !(p instanceof FakePlayer)) PacketDistributor.sendToPlayer(p, payload);
    }

    public static void toTrackingAndSelf(Entity e, CustomPacketPayload payload) {
        if (!e.level().isClientSide) PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, payload);
    }
}
