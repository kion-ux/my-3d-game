package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.ninja.Aim;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 手から伸び続ける光線・水流・息。根元は手に、先は照準に付いてくる。CHANNEL の術では channelStart で出し、
 * channelEnd で {@link #finish} を呼ぶ。
 *
 * <pre>{@code
 * JutsuBeam.make(ctx, "suiton/suijin/line").hand(Hands.MOUTH).length(24).radius(0.3F).extend(4).every(5)
 *     .onHit((b, t) -> b.hit().damage(2).silent().apply(t)).life(100).fade(5).start();
 * }</pre>
 */
public final class JutsuBeam extends JutsuEntity {
    /** 先端の位置（根元からの相対） */
    private static final EntityDataAccessor<Vector3f> TIP = SynchedEntityData.defineId(JutsuBeam.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(JutsuBeam.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> HAND = SynchedEntityData.defineId(JutsuBeam.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> BLOCKED = SynchedEntityData.defineId(JutsuBeam.class, EntityDataSerializers.BOOLEAN);

    private Builder spec;
    private Vec3 dir = new Vec3(0, 0, 1);
    private double reach;
    private Vec3 tip = Vec3.ZERO, tipO = Vec3.ZERO;

    JutsuBeam(EntityType<?> type, Level level) {
        super(type, level);
    }

    public static Builder make(JutsuContext ctx, String kind) {
        return new Builder(ctx, ctx.caster, kind);
    }

    public static Builder make(LivingEntity owner, String kind) {
        return new Builder(null, owner, kind);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(TIP, new Vector3f());
        b.define(RADIUS, 0.3F);
        b.define(HAND, (byte) 0);
        b.define(BLOCKED, false);
    }

    public float radius() { return entityData.get(RADIUS); }
    public Hands hand() { return Hands.values()[entityData.get(HAND)]; }
    /** 先端が地形に当たっているか（飛沫や焦げの演出用） */
    public boolean blocked() { return entityData.get(BLOCKED); }

    /** 根元。サーバーでは今の位置、クライアントでは描画用に補間した手の位置 */
    public Vec3 start(float partial) {
        LivingEntity o = getOwner();
        return o == null ? getPosition(partial) : hand().of(o, partial);
    }

    /** 先端 */
    public Vec3 end(float partial) {
        if (!level().isClientSide) return position().add(new Vec3(entityData.get(TIP)));
        Vec3 synced = tipO.lerp(tip, partial);
        LivingEntity o = getOwner();
        Vec3 root = start(partial);
        if (o == null || !o.isControlledByLocalInstance()) return root.add(synced);
        // 自分の光線は視線に遅れず付いてくるようにする。肩越し視点では目の視線と照準がずれるので、差が大きいほど同期値へ寄せる
        Vec3 eye = o.getEyePosition(partial);
        Vec3 far = root.add(synced);
        Vec3 view = o.getViewVector(partial);
        Vec3 to = far.subtract(eye);
        double len = to.length();
        if (len < 0.1) return far;
        double angle = Math.toDegrees(Math.acos(Mth.clamp(to.dot(view) / len, -1, 1)));
        double w = 1 - Mth.clamp((angle - 5) / 9, 0, 1);
        return far.lerp(eye.add(view.scale(len)), w);
    }

    /** サーバー: いまの向き */
    public Vec3 direction() { return dir; }

    @Override
    protected void serverTick() {
        LivingEntity o = getOwner();
        if (spec == null || o == null || !o.isAlive() || o.level() != level()) {
            if (fadeOrGone()) discard();
            return;
        }
        Vec3 root = hand().of(o);
        if (!Targets.clear(level(), o.getEyePosition(), root, o)) root = o.getEyePosition();
        Vec3 want = Targets.aimPoint(o, spec.length).subtract(root);
        if (want.lengthSqr() < 0.25) want = Aim.direction(o, spec.length);
        dir = age <= 1 || spec.turn <= 0 ? want.normalize() : JutsuProjectile.turn(dir, want, spec.turn).normalize();
        reach = spec.extend <= 0 ? spec.length : Math.min(spec.length, reach + spec.extend);

        Vec3 far = root.add(dir.scale(reach));
        BlockHitResult b = level().clip(new ClipContext(root, far, ClipContext.Block.COLLIDER,
            spec.hitWater ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, o));
        boolean blocked = !spec.ghost && b.getType() != HitResult.Type.MISS;
        Vec3 end = blocked ? b.getLocation() : far;
        List<LivingEntity> touched = Targets.capsule(o, level(), root, end, radius());
        if (!spec.pierce && !touched.isEmpty()) {
            LivingEntity first = touched.get(0);
            end = root.lerp(end, Targets.sweep(first.getBoundingBox(), root, end, radius() * 0.5) >= 0
                ? Targets.sweep(first.getBoundingBox(), root, end, radius() * 0.5) : Targets.sweep(first.getBoundingBox(), root, end, radius()));
            touched = List.of(first);
            blocked = false;
        }
        reach = Math.min(reach, end.distanceTo(root) + Math.max(1, spec.extend)); // 遮られた先へは改めて伸び直す
        setPos(root);
        entityData.set(TIP, end.subtract(root).toVector3f());
        entityData.set(BLOCKED, blocked);
        if (spec.onTick != null) spec.onTick.accept(this);
        if (isRemoved() || ending() || age % spec.interval != 0) return;
        if (spec.onHit != null) for (LivingEntity t : touched) spec.onHit.accept(this, t);
        if (blocked && spec.onHitBlock != null) spec.onHitBlock.accept(this, b);
    }

    private boolean fadeOrGone() {
        finish();
        return !ending();
    }

    @Override
    protected void clientTick() {
        tipO = tip;
        Vec3 now = new Vec3(entityData.get(TIP));
        tip = age <= 1 ? now : tip.lerp(now, 0.65);
        if (age <= 1) tipO = tip;
        LivingEntity o = getOwner();
        if (o != null) setPos(hand().of(o));
    }

    public static final class Builder extends JutsuEntity.Builder<Builder, JutsuBeam> {
        private double length = 20, extend, turn;
        private float radius = 0.3F;
        private int interval = 4;
        private boolean pierce, ghost, hitWater;
        private Hands hand = Hands.RIGHT;
        @Nullable private Consumer<JutsuBeam> onTick;
        @Nullable private BiConsumer<JutsuBeam, LivingEntity> onHit;
        @Nullable private BiConsumer<JutsuBeam, BlockHitResult> onHitBlock;

        Builder(@Nullable JutsuContext ctx, LivingEntity owner, String kind) {
            super(ctx, owner, kind);
        }

        public Builder hand(Hands h) { this.hand = h; return this; }
        public Builder length(double blocks) { this.length = blocks; return this; }
        /** 1tickに伸びる長さ。0なら最初から届く */
        public Builder extend(double perTick) { this.extend = perTick; return this; }
        /** 1tickに向きを変えられる角度。重い光線ほど小さく。0なら即座に追従 */
        public Builder turn(double degrees) { this.turn = degrees; return this; }
        public Builder radius(float r) { this.radius = r; return this; }
        public Builder every(int ticks) { this.interval = Math.max(1, ticks); return this; }
        /** 相手を貫いて伸びる */
        public Builder pierce() { this.pierce = true; return this; }
        public Builder ghost() { this.ghost = true; return this; }
        public Builder hitsWater() { this.hitWater = true; return this; }
        public Builder onTick(Consumer<JutsuBeam> f) { this.onTick = f; return this; }
        public Builder onHit(BiConsumer<JutsuBeam, LivingEntity> f) { this.onHit = f; return this; }
        public Builder onHitBlock(BiConsumer<JutsuBeam, BlockHitResult> f) { this.onHitBlock = f; return this; }

        public JutsuBeam start() {
            JutsuBeam b = place(new JutsuBeam(JutsuEntities.BEAM.get(), level), hand.of(owner));
            b.spec = this;
            b.entityData.set(RADIUS, radius);
            b.entityData.set(HAND, (byte) hand.ordinal());
            b.dir = owner.getLookAngle();
            b.entityData.set(TIP, b.dir.scale(extend > 0 ? extend : 0.5).toVector3f());
            level.addFreshEntity(b);
            return b;
        }
    }
}
