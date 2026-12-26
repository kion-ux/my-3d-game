package dev.kiso.ninkai.mobility;

import dev.kiso.ninkai.anim.AnimPayload;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.fx.FxPayload;
import dev.kiso.ninkai.mobility.MobilityNet.ActionPayload;
import dev.kiso.ninkai.mobility.MobilityNet.AimPayload;
import dev.kiso.ninkai.mobility.MobilityNet.StatePayload;
import dev.kiso.ninkai.mobility.wire.WireServer;
import dev.kiso.ninkai.ninja.MoveState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 機動の検証と配信。位置そのものはバニラと同じくクライアントが計算するので、ここでは「忍の特典」
 * （無敵・落下軽減・浮遊扱いの免除・他人への見え方）を、申告が本当らしい時だけ与える。
 */
final class MobilityServer {
    /** 通信の揺れを見込んだ、再使用時間の許容差 */
    private static final int SLACK = 3;
    /** いちばん長い瞬身（飛び退き）の長さ（tick） */
    private static final int DASH_LONGEST = 7;

    private MobilityServer() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) tick(p);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, MobilityServer::onIncoming);
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, MobilityServer::onDamaged);
        NeoForge.EVENT_BUS.addListener(LivingFallEvent.class, MobilityServer::onFall);
    }

    // ------------------------------------------------------------ 受信

    static void onState(ServerPlayer p, StatePayload msg) {
        MobilityRuntime rt = p.getData(MobilityInit.RUNTIME);
        MoveState s = msg.state();
        if (s == rt.claimed) return;
        if (!allowed(p, rt, s)) {
            reject(p, rt);
            return;
        }
        rt.claimed = s;
        Mobility.fitBody(p, s);
        rt.stateTicks = 0;
        rt.missing = 0;
        publish(p, s);
    }

    private static boolean allowed(ServerPlayer p, MobilityRuntime rt, MoveState s) {
        if (s == MoveState.NONE) return true;
        if (!NinjaStatus.of(p).ninjaMode || p.isSpectator() || p.isPassenger() || p.isFallFlying() || !Mobility.canAct(p)) return false;
        return switch (s) {
            case WATER_RUN -> MobilityConfig.waterRun();
            case WALL_RUN_LEFT, WALL_RUN_RIGHT, WALL_CLIMB, WALL_CLING -> MobilityConfig.wallMoves();
            case GLIDE -> rt.glide || dev.kiso.ninkai.item.gaitou.Gaitou.worn(p);
            case SWING -> WireServer.allowed(p, true);
            case WIRE_AIR -> WireServer.allowed(p, false);
            default -> true;
        };
    }

    static void onAction(ServerPlayer p, ActionPayload msg) {
        MobilityRuntime rt = p.getData(MobilityInit.RUNTIME);
        Vec3 dir = finite(msg.dir()) && msg.dir().lengthSqr() > 1.0E-4 ? msg.dir().normalize() : p.getLookAngle();
        float power = Float.isFinite(msg.power()) ? msg.power() : 0F;
        long now = p.level().getGameTime();
        if (!NinjaStatus.of(p).ninjaMode || p.isSpectator() || p.isPassenger() || !p.isAlive()) {
            reject(p, rt);
            return;
        }
        switch (msg.action()) {
            case DASH -> {
                boolean air = !p.onGround() && !WaterSurface.standing(p, 0.6);
                // 稲妻走り: 前の瞬身が終わってすぐ、別の向きへなら、待たずに続けられる
                boolean linked = !air && rt.dashCount > 0 && rt.dashCount < MobilityConfig.dashChain() && now - rt.dashAt >= 3
                    && now - rt.dashAt <= DASH_LONGEST + MobilityConfig.dashWindow() + SLACK && (rt.lockedId >= 0 || dir.dot(rt.dashDir) < MoveCues.CHAIN_TURN + 0.05); // 相手を回り込む間は、向きそのものが変わっていく
                if (!linked && now + SLACK < rt.dashReadyAt || air && rt.airDashUsed || !Mobility.canAct(p) || !NinjaLogic.spendStamina(p, MobilityConfig.dashStamina())) {
                    reject(p, rt);
                    return;
                }
                rt.airDashUsed = air;
                rt.dashCount = linked ? rt.dashCount + 1 : 1;
                rt.dashAt = now;
                rt.dashDir = dir;
                rt.dashReadyAt = now + MobilityConfig.dashCooldown();
                Mobility.iframes(p, MobilityConfig.dashIframes());
                p.fallDistance = 0F;
                broadcast(p, msg.action(), dir, rt.dashCount - 1 + (air ? MoveCues.AIR : 0));
            }
            case BRAKE -> broadcast(p, msg.action(), dir, clamp01(power));
            case AIR_JUMP -> {
                if (rt.airJumpsUsed >= Mobility.maxAirJumps(p) || !Mobility.canAct(p)) {
                    reject(p, rt);
                    return;
                }
                rt.airJumpsUsed++;
                p.fallDistance = 0F;
                broadcast(p, msg.action(), dir, power);
            }
            case WALL_JUMP -> {
                if (!Mobility.canAct(p) || !touchingAnyWall(p, 0.9)) {
                    reject(p, rt);
                    return;
                }
                rt.airJumpsUsed = Math.min(rt.airJumpsUsed, Math.max(0, Mobility.maxAirJumps(p) - 1));
                rt.airDashUsed = false;
                p.fallDistance = 0F;
                broadcast(p, msg.action(), dir, power);
            }
            case CHARGE_JUMP -> {
                if (!Mobility.canAct(p)) {
                    reject(p, rt);
                    return;
                }
                // 真上へ跳んで真下へ降りても無傷でいられるだけの猶予
                rt.noFallUntil = Math.max(rt.noFallUntil, now + 50 + (int) (50 * clamp01(power)));
                broadcast(p, msg.action(), dir, clamp01(power));
            }
            case LAND_ROLL -> {
                rt.rollAt = now;
                broadcast(p, msg.action(), dir, Math.min(power, 64F));
            }
            case SLIDE -> {
                rt.rollAt = now; // 降りた勢いを滑りへ逃がすのも受け身のうち
                broadcast(p, msg.action(), dir, Math.min(Math.max(power, 0F), 2F));
            }
            case VAULT, VAULT_CAT, VAULT_ROLL, LAND_HARD, DIVE -> broadcast(p, msg.action(), dir, Math.max(-64F, Math.min(power, 64F)));
            case SPLASH -> {
                if (WaterSurface.standing(p, 1.2)) broadcast(p, msg.action(), dir, Math.min(Math.max(power, 0F), 2F));
            }
            case SUBSTITUTE -> substitute(p, rt, now);
        }
    }

    private static void substitute(ServerPlayer p, MobilityRuntime rt, long now) {
        int late = Math.min(10, p.connection.latency() / 50); // 受付の合図が届くまでの遅れは本人のせいにしない
        Entity attacker = p.level().getEntity(rt.attackerId);
        if (now - rt.hurtAt > MobilityConfig.substituteWindow() + late || now < rt.substituteReadyAt || !NinjaLogic.spendChakra(p, MobilityConfig.substituteChakra())) {
            reject(p, rt);
            return;
        }
        if (!Mobility.substitute(p, attacker instanceof LivingEntity l ? l : null)) {
            reject(p, rt);
            return;
        }
        rt.hurtAt = Long.MIN_VALUE / 2;
        rt.substituteReadyAt = now + MobilityConfig.substituteCooldown();
        rt.airJumpsUsed = 0;
        rt.airDashUsed = false;
        p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + rt.hurtAmount * MobilityConfig.substituteRefund()));
    }

    static void onAim(ServerPlayer p, AimPayload msg) {
        MobilityRuntime rt = p.getData(MobilityInit.RUNTIME);
        rt.aimOffset = new Vec3(msg.x() / 256.0, msg.y() / 256.0, msg.z() / 256.0);
        rt.lockedId = msg.lock() - 1;
    }

    // ------------------------------------------------------------ 毎tick

    private static void tick(ServerPlayer p) {
        MobilityRuntime rt = p.getData(MobilityInit.RUNTIME);
        if (p.onGround() || p.isInWater()) {
            rt.airJumpsUsed = 0;
            rt.airDashUsed = false;
        }
        WireServer.tick(p);
        MoveState s = rt.claimed;
        if (s == MoveState.NONE) return;
        rt.stateTicks++;
        if (!allowed(p, rt, s)) {
            reject(p, rt);
            return;
        }
        switch (s) {
            case WALL_RUN_LEFT, WALL_RUN_RIGHT, WALL_CLIMB, WALL_CLING -> {
                rt.owedStamina += MobilityConfig.wallStamina() / 20F * (s == MoveState.WALL_CLING ? 0.5F : 1F);
                p.fallDistance = 0F;
                rt.missing = touchingAnyWall(p, 0.75) ? 0 : rt.missing + 1;
                int limit = s == MoveState.WALL_CLING ? 20 * 60 : 20 * 6;
                if (rt.missing > 8 || rt.stateTicks > limit) {
                    reject(p, rt);
                    return;
                }
            }
            case WATER_RUN -> {
                rt.owedChakra += MobilityConfig.waterChakra() / 20F;
                p.fallDistance = 0F;
                rt.missing = WaterSurface.standing(p, 1.5) ? 0 : rt.missing + 1;
                if (rt.missing > 12) {
                    reject(p, rt);
                    return;
                }
            }
            case SHIKKU -> {
                rt.owedStamina += MobilityConfig.boostStamina() / 20F;
                if (WaterSurface.standing(p, 1.0)) {
                    rt.owedChakra += MobilityConfig.waterChakra() / 20F;
                    p.fallDistance = 0F;
                }
            }
            case GLIDE, SWING -> p.fallDistance = 0F;
            case DASH -> {
                p.fallDistance = 0F;
                if (rt.stateTicks > 14 && p.level().getGameTime() > rt.rushUntil) {
                    reject(p, rt);
                    return;
                }
            }
            case SLIDE -> {
                if (rt.stateTicks > 20 * 12) {
                    reject(p, rt);
                    return;
                }
            }
            case CHAKRA_CHARGE -> {
                // 見た目は1秒ごとに継ぎ足す。途中で状態が変わればそこで途切れる
                if (rt.stateTicks % 20 == 1) Fx.on(p, "core/chakra_charge").pos(p.position()).params(20F).send();
            }
            default -> { }
        }
        // 張り付きや滑空が長くても「飛行」扱いで追い出されないようにする。名乗るだけでは裏付けのない状態（忍者走りなど）には与えない
        boolean proven = switch (s) {
            case WALL_RUN_LEFT, WALL_RUN_RIGHT, WALL_CLIMB, WALL_CLING, WATER_RUN, GLIDE, SWING, WIRE_AIR -> true;
            case DASH -> p.level().getGameTime() <= rt.rushUntil;
            case SHIKKU -> WaterSurface.standing(p, 1.0);
            default -> false;
        };
        if (proven) ((dev.kiso.ninkai.mixin.input.ServerFlyingAccess) p.connection).ninkai$aboveGroundTicks(0);
        if (rt.stateTicks % 10 == 0) settle(p, rt);
    }

    private static void settle(ServerPlayer p, MobilityRuntime rt) {
        boolean paid = (rt.owedChakra <= 0F || NinjaLogic.spendChakra(p, rt.owedChakra)) && (rt.owedStamina <= 0F || NinjaLogic.spendStamina(p, rt.owedStamina));
        rt.owedChakra = 0F;
        rt.owedStamina = 0F;
        if (!paid) reject(p, rt);
    }

    private static void reject(ServerPlayer p, MobilityRuntime rt) {
        rt.claimed = MoveState.NONE;
        Mobility.fitBody(p, MoveState.NONE);
        publish(p, MoveState.NONE);
        Mobility.send(p, MoveCommand.REJECT, Vec3.ZERO, 0F, 0);
    }

    private static void publish(ServerPlayer p, MoveState s) {
        NinjaStatus st = NinjaStatus.of(p);
        if (st.move != s) {
            st.move = s;
            NinjaLogic.syncStatus(p);
        }
    }

    // ------------------------------------------------------------ 被弾・落下

    private static void onIncoming(LivingIncomingDamageEvent e) {
        LivingEntity who = e.getEntity();
        if (who.level().isClientSide || !who.hasData(MobilityInit.RUNTIME) || !Mobility.hasIframes(who)) return;
        if (evadable(e.getSource())) e.setCanceled(true);
    }

    /** 身のこなしで避けられるもの。溺れ・飢え・奈落・壁埋まり・/kill は避けられない */
    private static boolean evadable(DamageSource s) {
        return !s.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !s.is(DamageTypeTags.IS_DROWNING)
            && !s.is(DamageTypes.STARVE) && !s.is(DamageTypes.IN_WALL) && !s.is(DamageTypes.CRAMMING) && !s.is(DamageTypes.OUTSIDE_BORDER)
            && !s.is(DamageTypes.WITHER);
    }

    private static void onDamaged(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !NinjaStatus.of(p).ninjaMode || e.getNewDamage() <= 0F) return;
        if (!(e.getSource().getEntity() instanceof LivingEntity attacker) || attacker == p) return;
        MobilityRuntime rt = p.getData(MobilityInit.RUNTIME);
        long now = p.level().getGameTime();
        rt.hurtAt = now;
        rt.attackerId = attacker.getId();
        rt.hurtAmount = e.getNewDamage();
        if (now >= rt.substituteReadyAt && (p.isCreative() || NinjaData.of(p).chakra >= MobilityConfig.substituteChakra())) {
            Mobility.send(p, MoveCommand.SUBSTITUTE_WINDOW, Vec3.ZERO, attacker.getId(), MobilityConfig.substituteWindow());
        }
    }

    private static void onFall(LivingFallEvent e) {
        LivingEntity who = e.getEntity();
        if (who.level().isClientSide || !who.hasData(MobilityInit.RUNTIME)) return;
        MobilityRuntime rt = who.getData(MobilityInit.RUNTIME);
        long now = who.level().getGameTime();
        if (rt.noFallUntil > now || who instanceof ServerPlayer w && WireServer.softens(w)) {
            e.setDamageMultiplier(0F);
            return;
        }
        if (!(who instanceof ServerPlayer p) || !NinjaStatus.of(p).ninjaMode) return;
        if (MobilityConfig.waterRun() && WaterSurface.standing(p, 0.6)) {
            e.setDamageMultiplier(0F);
            return;
        }
        float over = e.getDistance() - MobilityConfig.safeFall();
        if (over <= 0F) {
            e.setDamageMultiplier(0F);
        } else {
            // バニラは距離から3を引いて計算するので、超過分だけが残るように渡す
            e.setDistance(over + 3F);
            e.setDamageMultiplier(e.getDamageMultiplier() * MobilityConfig.fallMultiplier() * (now - rt.rollAt <= 10 ? 0.5F : 1F));
        }
    }

    // ------------------------------------------------------------ 補助

    private static boolean touchingAnyWall(Entity e, double reach) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (WallProbe.solid(e, d, reach, 0.0, 1.8)) return true;
        }
        return false;
    }

    /** 本人は先読みで再生済みなので、周囲の人にだけ配る */
    private static void broadcast(ServerPlayer p, MoveAction action, Vec3 dir, float power) {
        MoveCues.Cue cue = MoveCues.of(p, action, dir, power);
        if (cue.clip() != null) {
            AnimPayload anim = MoveCues.anim(p, cue.clip());
            PacketDistributor.sendToPlayersTrackingEntity(p, anim);
        }
        for (FxPayload fx : cue.fx()) PacketDistributor.sendToPlayersTrackingEntity(p, fx);
        if (cue.sound() != null) {
            p.level().playSound(p, p.getX(), p.getY(), p.getZ(), NkSounds.of(cue.sound()), SoundSource.PLAYERS, cue.volume(), cue.pitch());
        }
    }

    private static boolean finite(Vec3 v) {
        return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }

    private static float clamp01(float v) {
        return Math.max(0F, Math.min(1F, v));
    }
}
