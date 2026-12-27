package dev.kiso.ninkai.mobility.wire;

import net.minecraft.util.Mth;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.mobility.LeafPass;
import dev.kiso.ninkai.mobility.MobilityConfig;
import dev.kiso.ninkai.mobility.MobilityInit;
import dev.kiso.ninkai.mobility.WallProbe;
import dev.kiso.ninkai.anim.AnimPayload;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.util.NkId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 鉤糸の検証。クライアントは先に飛んでいるので、怪しい時は位置を引き戻さず、糸だけを切る
 * （ガクつかせるより、つかまる所を失うほうが自然）。
 */
public final class WireServer {
    /** 通信の遅れで位置がずれる分の、届く距離の許容差 */
    private static final double SLACK = 5;

    private WireServer() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerEvent.StartTracking.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer viewer) || !(e.getTarget() instanceof ServerPlayer p)) return;
            WireHold h = hold(p);
            for (int i = 0; i < 2; i++) if (h.lines[i].on) PacketDistributor.sendToPlayer(viewer, line(p, i, h.lines[i], WireNet.HELD, -1));
        });
    }

    private static WireHold hold(ServerPlayer p) {
        return MobilityInit.wire(p);
    }

    // ------------------------------------------------------------ 受信

    static void onShot(ServerPlayer p, WireNet.Shot msg) {
        if (msg.hand() < 0 || msg.hand() > 1) return;
        WireHold h = hold(p);
        WireHold.Line l = h.lines[msg.hand()];
        long now = p.level().getGameTime();
        boolean bend = msg.kind() == WireKind.BEND;
        if (!able(p) || !Double.isFinite(msg.at().lengthSqr()) || bend && (!l.on || l.kind != WireKind.BLOCK) || !bend && now == h.shotAt && l.on || !valid(p, h, msg)) {
            snap(p, h, msg.hand());
            return;
        }
        l.on = true;
        l.at = msg.at();
        l.block = msg.block();
        l.entity = msg.entity();
        if (bend) {
            PacketDistributor.sendToPlayersTrackingEntity(p, line(p, msg.hand(), l, WireNet.HELD, -1));
            return;
        }
        l.kind = msg.kind();
        l.age = 0;
        l.yank = false;
        h.shotAt = now;
        h.flight = true;
        h.landed = 0;
        h.tooFast = 0;
        p.fallDistance = 0F;
        if (l.kind == WireKind.ENTITY && p.level().getEntity(l.entity) instanceof LivingEntity t) {
            l.yank = WireRules.light(t);
            if (l.yank) PacketDistributor.sendToPlayersTrackingEntity(p, new AnimPayload(p.getId(), NkId.of("wire_yank"), 1F, false));
        }
        PacketDistributor.sendToPlayersTrackingEntity(p, line(p, msg.hand(), l, WireNet.SHOT, -1));
    }

    private static boolean able(ServerPlayer p) {
        return MobilityConfig.wire() && WireRules.learned(p) && NinjaStatus.of(p).ninjaMode && p.isAlive() && !p.isSpectator() && !p.isPassenger() && !p.isFallFlying() && Mobility.canAct(p);
    }

    /** そこに掛けられるか。良ければ代金も払う */
    private static boolean valid(ServerPlayer p, WireHold h, WireNet.Shot msg) {
        Vec3 from = WireRules.grip(p);
        double reach = MobilityConfig.wireRange() + SLACK;
        if (from.distanceToSqr(msg.at()) > reach * reach) return false;
        switch (msg.kind()) {
            case BLOCK, BEND -> {
                if (!p.level().isLoaded(msg.block()) || msg.block().getCenter().distanceToSqr(msg.at()) > 3 || !WireRules.holds(p.level(), msg.block())) return false;
                if (!open(p, msg.at())) return false;
                return msg.kind() == WireKind.BEND || NinjaLogic.spendChakra(p, MobilityConfig.wireChakra());
            }
            case PEG -> {
                if (h.pegs >= MobilityConfig.wirePegs() || !p.level().isLoaded(BlockPos.containing(msg.at())) || !NinjaLogic.spendChakra(p, MobilityConfig.wirePegChakra())) return false;
                h.pegs++;
                return true;
            }
            case ENTITY -> {
                Entity e = p.level().getEntity(msg.entity());
                return e != null && WireRules.target(p, e) && from.distanceToSqr(WireRules.chest(e)) < reach * reach && open(p, WireRules.chest(e))
                    && NinjaLogic.spendChakra(p, MobilityConfig.wirePegChakra());
            }
        }
        return false;
    }

    /** 体のどこかから、壁に遮られずに届くか。動いている最中の申告なので、少し手前で触れるだけなら許す */
    private static boolean open(ServerPlayer p, Vec3 to) {
        for (double y : new double[] {WireRules.GRIP, 0.4, 2.2}) {
            Vec3 from = p.position().add(0, y, 0);
            BlockHitResult r = p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, LeafPass.PIERCE));
            if (r.getType() == HitResult.Type.MISS || r.getLocation().distanceToSqr(to) < 2.5 * 2.5) return true;
        }
        return false;
    }

    static void onRelease(ServerPlayer p, WireNet.Release msg) {
        if (msg.hand() < 0 || msg.hand() > 1) return;
        WireHold h = hold(p);
        WireHold.Line l = h.lines[msg.hand()];
        if (!l.on) return;
        l.on = false;
        h.releasedAt = p.level().getGameTime();
        PacketDistributor.sendToPlayersTrackingEntity(p, line(p, msg.hand(), l, WireNet.GONE, msg.style()));
        WireStyle s = WireStyle.of(msg.style());
        if (s != null && !h.any()) PacketDistributor.sendToPlayersTrackingEntity(p, new AnimPayload(p.getId(), NkId.of(s.clip), 1F, false));
    }

    // ------------------------------------------------------------ 毎tick

    /** 糸に関わる移動状態を名乗ってよいか */
    public static boolean allowed(ServerPlayer p, boolean swing) {
        WireHold h = hold(p);
        long since = p.level().getGameTime() - h.releasedAt;
        return swing ? h.any() || since < 12 : h.flight && since < 20 * 20;
    }

    public static void tick(ServerPlayer p) {
        WireHold h = hold(p);
        // サーバーが重い時は、1tick に何歩ぶんもの移動がまとめて届く。実際に過ぎた時間で割って比べる
        long nano = System.nanoTime();
        double beats = Mth.clamp((nano - h.nano) / 5.0E7, 1, 5);
        h.nano = nano;
        if (!h.any() && !h.flight && h.pegs == 0) return;
        Vec3 pos = p.position();
        double step = pos.distanceTo(h.last);
        h.last = pos;
        boolean rest = p.onGround() || p.isInWater();
        if (rest || touchingWall(p)) h.pegs = 0;
        h.landed = rest && !h.any() ? h.landed + 1 : 0;
        if (h.landed > 3) h.flight = false;
        if (!h.any()) return;
        if (!able(p)) {
            for (int i = 0; i < 2; i++) if (h.lines[i].on) snap(p, h, i);
            return;
        }
        // 糸は速さの上限を超えて引っ張らない。瞬間移動（step が極端に大きい）は次のtickの距離で切れる
        h.tooFast = step > (MobilityConfig.wireSpeed() + 1.0) * beats ? h.tooFast + 1 : Math.max(0, h.tooFast - 1);
        for (int i = 0; i < 2; i++) {
            WireHold.Line l = h.lines[i];
            if (!l.on) continue;
            l.age++;
            if (h.tooFast > 6 || !alive(p, l)) snap(p, h, i);
        }
        p.fallDistance = 0F;
    }

    private static boolean alive(ServerPlayer p, WireHold.Line l) {
        if (l.age > 20 * 60 * 5) return false;
        if (l.kind == WireKind.ENTITY) {
            if (!(p.level().getEntity(l.entity) instanceof LivingEntity t) || !t.isAlive() || t.level() != p.level() || l.age > 40) return false;
            l.at = WireRules.chest(t);
            if (l.yank && l.age >= 3) return yank(p, t, l);
        } else if (l.kind == WireKind.BLOCK && l.age % 2 == 0 && p.level().isLoaded(l.block) && !WireRules.holds(p.level(), l.block)) {
            return false;
        }
        double reach = MobilityConfig.wireRange() + SLACK * 2;
        return WireRules.grip(p).distanceToSqr(l.at) < reach * reach;
    }

    /** 相手を、こちらの正面の一歩先まで引き寄せる。手元に来たらよろけさせて糸を離す */
    private static boolean yank(ServerPlayer p, LivingEntity t, WireHold.Line l) {
        Vec3 front = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(1.5 + t.getBbWidth() * 0.5)).add(0, 0.1, 0);
        Vec3 d = front.subtract(t.position());
        double dist = d.length();
        if (l.age == 3 && t instanceof Mob m && !p.isCreative()) m.setTarget(p);
        if (dist < 1.1 || l.age > 18) {
            t.setDeltaMovement(t.getDeltaMovement().scale(0.15));
            t.hurtMarked = true;
            Hit.by(p).damage(0F).stagger(14).silent().apply(t);
            return false;
        }
        double s = Math.min(dist * 0.5, 1.7);
        t.setDeltaMovement(d.scale(s / dist).add(0, dist > 5 && l.age < 7 ? 0.10 : 0.02, 0));
        t.hurtMarked = true;
        t.fallDistance = 0F;
        return true;
    }

    private static boolean touchingWall(ServerPlayer p) {
        if (!Mobility.onWall(p)) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) if (WallProbe.solid(p, d, 0.5, 0, 1.8)) return true;
        return false;
    }

    /** サーバーの側から糸を切る。本人にも知らせる */
    private static void snap(ServerPlayer p, WireHold h, int hand) {
        WireHold.Line l = h.lines[hand];
        boolean was = l.on;
        l.on = false;
        if (was) h.releasedAt = p.level().getGameTime(); // 掛かってもいない糸で、飛んでよい時間を延ばさせない
        WireNet.Line msg = line(p, hand, l, WireNet.SNAP, -1);
        PacketDistributor.sendToPlayer(p, msg);
        if (was) PacketDistributor.sendToPlayersTrackingEntity(p, msg);
    }

    /** 次元移動・死亡など。つかんだ糸を黙って手放す */
    public static void drop(ServerPlayer p) {
        WireHold h = hold(p);
        for (int i = 0; i < 2; i++) if (h.lines[i].on) snap(p, h, i);
        h.flight = false;
        h.pegs = 0;
    }

    /** 糸から飛び出した勢いで落ちても傷つかない */
    public static boolean softens(ServerPlayer p) {
        return hold(p).flight;
    }

    private static WireNet.Line line(ServerPlayer p, int hand, WireHold.Line l, byte op, int style) {
        return new WireNet.Line(p.getId(), (byte) hand, op, l.kind, l.at, l.entity, (byte) style);
    }
}
