package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 稽古場の木人。受けた打撃の量を頭上に数字で出し、すぐ元へ戻る。倒れず、落とさず、世界に保存されない。
 * 立つ木人は動かない。歩く木人は二つの杭のあいだを往き来し、吹き飛ばされても持ち場へ帰る。
 */
public final class KeikoDummy extends Mob {
    public enum Kind { TATSU, ARUKU, OOKII }

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(KeikoDummy.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DELAY = SynchedEntityData.defineId(KeikoDummy.class, EntityDataSerializers.INT);
    private static final EntityDimensions BIG = EntityDimensions.scalable(1.9F, 5.2F).withEyeHeight(4.2F);
    /** 手を止めてから、合計を数え直すまで */
    private static final int REST = 60;
    private static final double STEP = 0.085;

    @Nullable private Vec3 home, end;
    private boolean back;
    private float total;
    private int first, last = -1000;

    public KeikoDummy(EntityType<? extends KeikoDummy> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(false);
    }

    void place(ServerPlayer by, Kind kind, Vec3 at, float yaw, int delay) {
        entityData.set(KIND, (byte) kind.ordinal());
        entityData.set(DELAY, delay);
        refreshDimensions();
        moveTo(at.x, at.y, at.z, yaw, 0);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        home = at;
        end = null;
    }

    void walk(Vec3 a, Vec3 b) {
        home = a;
        end = b;
    }

    public Kind kind() {
        return Kind.values()[Mth.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
    }

    /** 現れるまでの間(tick)。並びが波のように立ち上がる */
    public int delay() {
        return entityData.get(DELAY);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(KIND, (byte) 0);
        b.define(DELAY, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIND.equals(key)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return kind() == Kind.OOKII ? BIG : super.getDefaultDimensions(pose);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || home == null) return;
        if (tickCount == delay()) {
            Fx.on(this, "souzou/keiko_deru").params(getBbWidth(), getBbHeight()).range(64).send();
            NkSounds.play(this, "souzou.keiko_tatsu", kind() == Kind.OOKII ? 1.1F : 0.7F, kind() == Kind.OOKII ? 0.6F : 0.9F + random.nextFloat() * 0.2F);
        }
        if (total > 0 && tickCount - last > REST) total = 0;
        clearFire();
    }

    @Override
    public void travel(Vec3 v) {
        if (home == null) return;
        if (kind() != Kind.ARUKU || end == null) {
            // 立つ木人は根が生えている
            setDeltaMovement(Vec3.ZERO);
            if (!level().isClientSide && position().distanceToSqr(home) > 1.0E-4) setPos(home);
            return;
        }
        if (level().isClientSide) return;
        Vec3 push = getDeltaMovement();
        if (push.horizontalDistanceSqr() > 0.004 || !onGround()) {
            // 吹き飛ばされている間は、ふつうの物と同じに転がる
            move(MoverType.SELF, push);
            setDeltaMovement(push.x * (onGround() ? 0.6 : 0.95), (push.y - 0.08) * 0.98, push.z * (onGround() ? 0.6 : 0.95));
            if (getY() < home.y - 6) setPos(home);
            return;
        }
        if (tickCount < delay() + 12) return;
        Vec3 to = back ? home : end, d = to.subtract(position()).multiply(1, 0, 1);
        if (d.lengthSqr() < 0.05) {
            back = !back;
            return;
        }
        Vec3 go = d.normalize().scale(Math.min(STEP, d.length()));
        double y = getY();
        move(MoverType.SELF, go.add(0, -0.08, 0));
        if (horizontalCollision && Math.abs(getY() - y) < 0.01) back = !back;
        setDeltaMovement(Vec3.ZERO);
        float yaw = Mth.approachDegrees(getYRot(), (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90F, 12F);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        // 段差
        if (horizontalCollision && onGround()) setDeltaMovement(go.x, 0.42, go.z);
    }

    @Override
    public float maxUpStep() {
        return 1.1F;
    }

    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        float was = getHealth();
        super.actuallyHurt(source, amount);
        float d = was - getHealth();
        setHealth(getMaxHealth());
        if (d <= 0 || level().isClientSide) return;
        if (tickCount - last > REST) {
            total = 0;
            first = tickCount;
        }
        total += d;
        last = tickCount;
        Fx.on(this, "souzou/keiko_kazu").params(d, total, (last - first) / 20F).range(48).send();
    }

    /** 何があっても倒れない。奈落と /kill だけは通す */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (!level().isClientSide) discard();
            return true;
        }
        return super.hurt(source, Math.min(amount, getMaxHealth() - 1));
    }

    @Override
    public void kill() {
        discard();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected void playHurtSound(DamageSource source) {
        NkSounds.play(this, "souzou.keiko_utareru", 0.8F, kind() == Kind.OOKII ? 0.7F : 0.95F + random.nextFloat() * 0.1F);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
