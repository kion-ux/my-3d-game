package dev.kiso.ninkai.client.camera;

import dev.kiso.ninkai.mobility.AimData;
import dev.kiso.ninkai.mobility.MobilityNet.AimPayload;
import dev.kiso.ninkai.ninja.Aim;
import dev.kiso.ninkai.ninja.NinjaStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** 画面中央の照準を {@link Aim} と揃える。カメラの位置を測り、変わった時だけサーバーへ送る。 */
public final class ClientAim {
    private static Vec3 offset = Vec3.ZERO;
    private static AimPayload last = new AimPayload((short) 0, (short) 0, (short) 0, 0);
    private static int since;

    private ClientAim() {}

    /**
     * 描画のたびに、実際のカメラから測る。自前の肩越し以外（バニラのF5、他のカメラMOD）でも、
     * カメラの向きが視線と同じである限り照準が一致する。
     */
    static void measure(LocalPlayer p, Vec3 camera, Vec3 eye, float yaw, float pitch, boolean detached) {
        boolean along = Math.abs(Mth.wrapDegrees(yaw - p.getYRot())) < 3 && Math.abs(pitch - p.getXRot()) < 3;
        Vec3 o = camera.subtract(eye);
        offset = detached && along && o.lengthSqr() < 12 * 12 ? o : Vec3.ZERO;
        if (NinjaStatus.of(p).ninjaMode) store(p);
    }

    private static void store(LocalPlayer p) {
        AimData.set(p, offset, LockOn.target() == null ? -1 : LockOn.target().getId());
    }

    /** 入力を読む直前に呼ぶ。術の発動より必ず先に届く */
    public static void send(LocalPlayer p) {
        boolean ninja = NinjaStatus.of(p).ninjaMode;
        Vec3 o = ninja ? offset : Vec3.ZERO;
        AimData.set(p, o, ninja && LockOn.target() != null ? LockOn.target().getId() : -1);
        AimPayload now = new AimPayload(q(o.x), q(o.y), q(o.z), AimData.locked(p) + 1);
        since++;
        boolean moved = Math.abs(now.x() - last.x()) + Math.abs(now.y() - last.y()) + Math.abs(now.z() - last.z()) > 6; // 約2cm
        if (now.lock() != last.lock() || moved || since > 40 && !now.equals(last)) {
            last = now;
            since = 0;
            PacketDistributor.sendToServer(now);
        }
    }

    private static short q(double v) {
        return (short) Mth.clamp(Math.round(v * 256), Short.MIN_VALUE, Short.MAX_VALUE);
    }

    /** カメラが目から離れていて、バニラの「見ている物」の判定が画面中央とずれるか */
    public static boolean shifted(LocalPlayer p) {
        return NinjaStatus.of(p).ninjaMode && Aim.origin(p).distanceToSqr(p.getEyePosition()) > 0.01;
    }

    /** 攻撃・採掘・設置の対象も、画面中央の照準に合わせ直す */
    public static void repick(Minecraft mc, LocalPlayer p) {
        double blocks = p.blockInteractionRange(), entities = p.entityInteractionRange();
        Vec3 eye = p.getEyePosition(), from = Aim.origin(p), look = p.getLookAngle();
        double reach = Math.max(blocks, entities) + 1;
        BlockHitResult block = p.level().clip(new ClipContext(from, from.add(look.scale(reach)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        double limit = block.getType() == HitResult.Type.MISS ? reach : block.getLocation().distanceTo(from);
        AABB area = new AABB(from, from.add(look.scale(limit))).inflate(1);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(p, from, from.add(look.scale(limit)), area, (Entity e) -> !e.isSpectator() && e.isPickable(), limit * limit);
        HitResult hit = block;
        if (entity != null && entity.getLocation().closerThan(eye, entities)) hit = entity;
        else if (!block.getLocation().closerThan(eye, blocks)) {
            hit = BlockHitResult.miss(block.getLocation(), block.getDirection(), block.getBlockPos());
        }
        mc.hitResult = hit;
        mc.crosshairPickEntity = hit instanceof EntityHitResult e ? e.getEntity() : null;
    }

    static void reset() {
        offset = Vec3.ZERO;
        last = new AimPayload((short) 0, (short) 0, (short) 0, 0);
    }
}
