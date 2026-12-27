package dev.kiso.ninkai.fx;

import dev.kiso.ninkai.core.event.JutsuCastEvent;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.mobility.CameraCue;
import dev.kiso.ninkai.util.NkId;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * カット割りの間だけ術者を守る。術が {@link #offer} で許し、本人の画面で実際にカットが始まった時だけ働く。
 *
 * <ul>
 * <li>敵や地形の傷は受けず、吹き飛ばされもしない。奈落などの避けられない傷は通る。
 * <li>ほかのプレイヤーの攻めは通る。当たった瞬間に守りもカットも終わる（対人で無敵の盾に使えない）。
 * <li>飛ばす・自分から殴る・次の術を始める・4ブロック以上動く、のどれかで終わる。1回の術で1度だけ。
 * </ul>
 */
public final class CutGuard {
    private static final int LONGEST = 200;
    private static final Map<UUID, Guard> GUARDS = new HashMap<>();

    private static final class Guard {
        int wait, left;
        boolean on;
        Vec3 from;
    }

    /** 本人の画面でカットが始まった / 終わった */
    public record CutPayload(boolean on) implements CustomPacketPayload {
        public static final Type<CutPayload> TYPE = new Type<>(NkId.of("cut"));
        static final StreamCodec<ByteBuf, CutPayload> CODEC = ByteBufCodecs.BOOL.map(CutPayload::new, CutPayload::on);

        @Override
        public Type<CutPayload> type() {
            return TYPE;
        }
    }

    private CutGuard() {}

    /** この術のカットの間、最長 ticks だけ守ることを許す。execute の始めに呼ぶ。NPC には何もしない */
    public static void offer(JutsuContext ctx, int ticks) {
        if (!(ctx.caster instanceof ServerPlayer p)) return;
        Guard g = new Guard();
        g.wait = 30;
        g.left = Math.min(LONGEST, ticks);
        g.from = p.position();
        GUARDS.put(p.getUUID(), g);
    }

    /** 術そのものが術者を運んだ直後に呼ぶ。動いた先から数え直し、「4ブロック以上動く」で抜けないようにする（守る長さは変わらない） */
    public static void moved(JutsuContext ctx) {
        if (ctx.caster instanceof ServerPlayer p && GUARDS.get(p.getUUID()) instanceof Guard g) g.from = p.position();
    }

    public static boolean active(Player p) {
        Guard g = GUARDS.get(p.getUUID());
        return g != null && g.on;
    }

    /** 守りを終え、本人のカットも抜けさせる */
    public static void stop(ServerPlayer p) {
        Guard g = GUARDS.remove(p.getUUID());
        if (g != null && g.on) CameraCue.cinematic(p, "");
    }

    static void init(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> e.registrar("1").playToServer(CutPayload.TYPE, CutPayload.CODEC, (p, c) -> {
            Guard g = GUARDS.get(c.player().getUUID());
            if (g == null) return;
            // まだ始まっていない守りは残す（続きのカットへ掛け替える時、前のカットの「終わった」が後から届く）
            if (!p.on) {
                if (g.on) GUARDS.remove(c.player().getUUID());
            }
            else if (!g.on) {
                g.on = true;
                g.from = c.player().position();
            }
        }));
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (GUARDS.isEmpty()) return;
            GUARDS.entrySet().removeIf(x -> {
                Guard g = x.getValue();
                if (!g.on) return --g.wait < 0;
                ServerPlayer p = e.getServer().getPlayerList().getPlayer(x.getKey());
                if (p == null || !p.isAlive() || --g.left < 0) return true;
                if (p.position().multiply(1, 0, 1).distanceToSqr(g.from.multiply(1, 0, 1)) < 16) return false;
                CameraCue.cinematic(p, "");
                return true;
            });
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingIncomingDamageEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !active(p) || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
            if (e.getSource().getEntity() instanceof Player other && other != p) stop(p);
            else e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(LivingKnockBackEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && active(p)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) stop(p);
        });
        NeoForge.EVENT_BUS.addListener(JutsuCastEvent.Pre.class, e -> {
            if (e.caster() instanceof ServerPlayer p) stop(p);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> GUARDS.remove(e.getEntity().getUUID()));
    }
}
