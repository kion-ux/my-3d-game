package dev.kiso.ninkai.combat;

import dev.kiso.ninkai.combat.clash.KimetePayload;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeDir;
import dev.kiso.ninkai.combat.net.CombatInputPayload;
import dev.kiso.ninkai.combat.net.DebrisPayload;
import dev.kiso.ninkai.combat.net.HitStopPayload;
import dev.kiso.ninkai.combat.net.RisePayload;
import dev.kiso.ninkai.combat.net.WaveRowsPayload;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 戦闘のパケット登録と、サーバー側の検証 */
final class CombatNet {
    private CombatNet() {}

    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToServer(CombatInputPayload.TYPE, CombatInputPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> input((ServerPlayer) ctx.player(), p.action())));
        // 受け側はクライアント専用クラス。ラムダの中でだけ参照する
        r.playToClient(HitStopPayload.TYPE, HitStopPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.combat.HitStopClient.handle(p)));
        r.playToClient(WaveRowsPayload.TYPE, WaveRowsPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.combat.CombatClient.waveRows(p)));
        r.playToClient(RisePayload.TYPE, RisePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.combat.RiseRenderer.handle(p)));
        r.playToClient(KimetePayload.TYPE, KimetePayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.combat.clash.KimeteClient.handle(p)));
        r.playToClient(DebrisPayload.TYPE, DebrisPayload.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.combat.DebrisRenderer.handle(p)));
    }

    private static void input(ServerPlayer p, byte code) {
        if (!p.isAlive() || p.isSpectator()) return;
        int action = code & CombatInputPayload.ACTION;
        switch (action) {
            case CombatInputPayload.ATTACK, CombatInputPayload.ATTACK_SNEAK -> {
                if (NinjaStatus.of(p).ninjaMode) Melee.press(p, action == CombatInputPayload.ATTACK_SNEAK, MeleeDir.of(code >> CombatInputPayload.DIR_SHIFT & 3));
            }
            case CombatInputPayload.HOLD_ON -> Melee.hold(p, NinjaStatus.of(p).ninjaMode);
            case CombatInputPayload.HOLD_OFF -> Melee.letGo(p, MeleeDir.of(code >> CombatInputPayload.DIR_SHIFT & 3));
            case CombatInputPayload.GUARD_ON -> {
                if (!NinjaStatus.of(p).ninjaMode) return;
                if (Melee.busy(p)) Guard.wish(p);
                else Guard.set(p, true);
            }
            case CombatInputPayload.GUARD_OFF -> {
                Guard.unwish(p);
                Guard.set(p, false);
            }
            case CombatInputPayload.KAMAE -> dev.kiso.ninkai.combat.melee.Kamae.set(p, dev.kiso.ninkai.combat.melee.Kamae.of(code >> CombatInputPayload.DIR_SHIFT & 3));
            case CombatInputPayload.STRUGGLE -> {
                // 連打の自動化で一瞬で抜けられないよう、2tickに1回まで
                if (!CombatState.rehit(p, "struggle", 2)) return;
                for (var effect : java.util.List.of(NkEffects.FROZEN, NkEffects.BOUND)) {
                    if (p.hasEffect(effect)) {
                        NkEffects.shorten(p, effect, 3);
                        return;
                    }
                }
            }
            default -> { }
        }
    }
}
