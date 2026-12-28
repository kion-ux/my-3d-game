package dev.kiso.ninkai.entity.yasha.tamao;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.entity.yasha.Yasha;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 玉緒の持ち込む、叩ける大道具の下地。「型・始まり・長さ・二つの点」だけが配られ、いまの所はどちらの側でも {@link #michi} が解く */
abstract class Oodougu extends Mob {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(Oodougu.class, EntityDataSerializers.INT), DUR = SynchedEntityData.defineId(Oodougu.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(Oodougu.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(Oodougu.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(Oodougu.class, EntityDataSerializers.VECTOR3), TO = SynchedEntityData.defineId(Oodougu.class, EntityDataSerializers.VECTOR3);
    private double lx, ly, lz;
    private int steps;

    Oodougu(EntityType<? extends Oodougu> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(OWNER, -1).define(DUR, 1).define(MODE, (byte) 0).define(SINCE, 0L).define(FROM, new Vector3f()).define(TO, new Vector3f());
    }

    // ------------------------------------------------------------ 決める（サーバー）

    void bind(Yasha y) {
        entityData.set(OWNER, y.getId());
    }

    void go(int mode, int dur, Vec3 from, Vec3 to) {
        entityData.set(FROM, from.toVector3f());
        entityData.set(TO, to.toVector3f());
        entityData.set(DUR, Math.max(1, dur));
        entityData.set(SINCE, level().getGameTime());
        entityData.set(MODE, (byte) mode);
    }

    // ------------------------------------------------------------ 読む（両方）

    @Nullable
    public Yasha owner() {
        return level().getEntity(entityData.get(OWNER)) instanceof Yasha y ? y : null;
    }

    public int mode() {
        return entityData.get(MODE);
    }

    public int dur() {
        return entityData.get(DUR);
    }

    public float age(float partial) {
        return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial);
    }

    public Vec3 from() {
        return new Vec3(entityData.get(FROM));
    }

    public Vec3 to() {
        return new Vec3(entityData.get(TO));
    }

    /** いまいる所。式で決まらない時（サーバーが運んでいる時）は null */
    @Nullable
    public abstract Vec3 michi(float partial);

    /** 場にいる者に打たれた。true なら当たった */
    abstract boolean struck(TamaoShibai s, ServerPlayer by, DamageSource source);

    // ------------------------------------------------------------ 進む

    @Override
    public void tick() {
        Yasha y = owner();
        if (!level().isClientSide && (y == null || y.isRemoved())) {
            discard();
            return;
        }
        baseTick();
        setDeltaMovement(Vec3.ZERO);
        Vec3 p = michi(0);
        if (p != null) {
            steps = 0;
            setPos(p.x, p.y, p.z);
        } else if (level().isClientSide && steps > 0) {
            double u = 1.0 / steps;
            setPos(Mth.lerp(u, getX(), lx), Mth.lerp(u, getY(), ly), Mth.lerp(u, getZ(), lz));
            steps--;
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int n) {
        lx = x;
        ly = y;
        lz = z;
        steps = Math.max(1, Math.min(n, 3));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || !isPickable() || source.getEntity() == null) return false;
        Yasha y = owner();
        if (y == null || y.scene() != Yasha.Scene.FIGHT || !(Allies.root(source.getEntity()) instanceof ServerPlayer p) || !(y.shibai() instanceof TamaoShibai s) || invulnerableTime > 10) return false;
        if (!struck(s, p, source)) return false;
        invulnerableTime = 16;
        return true;
    }

    // ------------------------------------------------------------ 世界との約束

    @Override
    public boolean isInvulnerable() {
        return !isPickable();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Nullable
    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 128 * 128;
    }
}
