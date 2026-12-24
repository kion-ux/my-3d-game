package dev.kiso.ninkai.core;

import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.JutsuTasks;
import dev.kiso.ninkai.net.CastStatePayload;
import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.net.StatusPayload;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** コアのゲームイベント受け口。詠唱の進行、同期のきっかけ、後片付けをここに集める。 */
final class CoreEvents {
    private CoreEvents() {}

    static void register() {
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener(RegisterCommandsEvent.class, e -> NinkaiCommand.register(e.getDispatcher()));

        bus.addListener(EntityTickEvent.Post.class, CoreEvents::entityTick);
        bus.addListener(LevelTickEvent.Post.class, e -> {
            if (e.getLevel() instanceof ServerLevel level && level.tickRateManager().runsNormally()) JutsuTasks.tick(level);
        });
        bus.addListener(ServerTickEvent.Post.class, e -> NinjaLogic.flush(e.getServer().getPlayerList().getPlayers()));

        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                CoreNet.toPlayer(p, CoreRules.server());
                NinjaLogic.restoreMode(p);
            }
            refresh(e.getEntity());
        });
        bus.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> respawned(e.getEntity(), !e.isEndConquered()));
        bus.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> refresh(e.getEntity()));
        bus.addListener(PlayerEvent.Clone.class, e -> {
            // 復活しても忍モードはそのまま（死ぬたびに R を押し直させない）
            boolean on = NinjaStatus.of(e.getOriginal()).ninjaMode;
            NinjaStatus.of(e.getEntity()).ninjaMode = on;
            NinjaLogic.keepMode(e.getEntity(), on);
        });
        bus.addListener(PlayerEvent.StartTracking.class, CoreEvents::startTracking);

        // 後片付け。記録が保存される前（ログアウト）、元の世界にいるうち（次元移動）に行う
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> CastManager.cleanup(e.getEntity(), false));
        bus.addListener(EventPriority.LOWEST, EntityTravelToDimensionEvent.class, e -> {
            if (e.getEntity() instanceof LivingEntity l && !l.level().isClientSide) CastManager.cleanup(l, true);
        });
        bus.addListener(EntityLeaveLevelEvent.class, e -> {
            if (e.getEntity() instanceof LivingEntity l && !e.getLevel().isClientSide) CastManager.cleanup(l, false);
        });
        bus.addListener(EventPriority.LOWEST, LivingDeathEvent.class, CoreEvents::death);
        bus.addListener(LivingDamageEvent.Post.class, CoreEvents::damaged);
        bus.addListener(ServerStoppingEvent.class, e -> {
            for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) CastManager.cleanup(p, false);
        });
        bus.addListener(ServerStoppedEvent.class, e -> NinjaLogic.clearPending());
        bus.addListener(LevelEvent.Unload.class, e -> {
            if (e.getLevel() instanceof ServerLevel level) JutsuTasks.unload(level);
        });
    }

    private static void entityTick(EntityTickEvent.Post e) {
        // クライアント側の進行は client.core.CoreClient が行う
        if (!(e.getEntity() instanceof LivingEntity who) || who.level().isClientSide) return;
        CastState cast = who.getExistingDataOrNull(NkAttachments.CAST);
        if (who instanceof ServerPlayer p) {
            NinjaLogic.tick(p);
            if (cast == null) cast = CastState.of(p);
            if (p.tickCount % 100 == 0 && !(p instanceof FakePlayer)) discover(p);
        }
        if (cast != null) CastManager.tick(who, cast);
    }

    /** 初めて訪れたバイオーム。歩き回るだけでも少しずつ育つ */
    private static void discover(ServerPlayer p) {
        if (p.isSpectator() || p.isCreative()) return;
        p.level().getBiome(p.blockPosition()).unwrapKey().ifPresent(k -> NinjaLogic.firstTime(p, "biome/" + k.location(), 8));
    }

    /** クライアント側の本人は作り直されているので、全部送り直す */
    private static void refresh(Player player) {
        if (!(player instanceof ServerPlayer p)) return;
        NinjaLogic.applyHealth(p);
        NinjaLogic.syncNow(p);
        CastManager.broadcast(p);
    }

    private static void respawned(Player player, boolean died) {
        refresh(player);
        if (died && player instanceof ServerPlayer p) {
            NinjaData d = NinjaData.of(p);
            NinjaLogic.addChakra(p, d.maxChakra());
            NinjaLogic.addStamina(p, d.maxStamina());
            p.setHealth(p.getMaxHealth());
        }
    }

    /** 途中から見え始めた相手の状態。経過tickも送るので、結びかけの印の続きから再生される */
    private static void startTracking(PlayerEvent.StartTracking e) {
        if (!(e.getTarget() instanceof LivingEntity who) || !(e.getEntity() instanceof ServerPlayer viewer)) return;
        NinjaStatus st = who.getExistingDataOrNull(NkAttachments.STATUS);
        if (st != null && !st.isPlain()) CoreNet.toPlayer(viewer, StatusPayload.of(who));
        CastState cast = who.getExistingDataOrNull(NkAttachments.CAST);
        if (cast != null && cast.active()) CoreNet.toPlayer(viewer, CastStatePayload.of(who, false));
    }

    /** 詠唱中に最大体力の15%以上を一度に受けると印が崩れる */
    private static void damaged(LivingDamageEvent.Post e) {
        LivingEntity who = e.getEntity();
        if (who.level().isClientSide || !CoreConfig.INTERRUPT.get()) return;
        CastState cast = who.getExistingDataOrNull(NkAttachments.CAST);
        if (cast == null || cast.phase != CastState.Phase.SIGNS && cast.phase != CastState.Phase.CHARGE) return;
        if (e.getNewDamage() >= who.getMaxHealth() * CoreConfig.INTERRUPT_THRESHOLD.get() && who.isAlive()) CastManager.interrupt(who);
    }

    private static void death(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (dead.level().isClientSide) return;
        CastManager.cleanup(dead, true);
        if (dead instanceof Enemy && killer(e) instanceof ServerPlayer p && !(p instanceof FakePlayer)) {
            // 強敵ほど多い。ゾンビ20→3、エンダーマン40→5、ウィザー300→24
            int exp = Math.max(1, Math.round((float) Math.pow(dead.getMaxHealth(), 0.75) * 0.33F));
            NinjaLogic.addExp(p, exp);
            NinjaLogic.firstTime(p, "enemy/" + BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()), 10 + exp * 3);
        }
    }

    private static Entity killer(LivingDeathEvent e) {
        Entity by = e.getSource().getEntity();
        // 召喚獣や分身の手柄は主のもの
        if (by instanceof net.minecraft.world.entity.OwnableEntity o && o.getOwner() != null) return o.getOwner();
        return by != null ? by : e.getEntity().getKillCredit();
    }

    static void resendRules() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        // 設定の監視スレッドから呼ばれるので、本体のスレッドへ渡す
        if (server != null) server.execute(() -> server.getPlayerList().getPlayers().forEach(p -> CoreNet.toPlayer(p, CoreRules.server())));
    }
}
