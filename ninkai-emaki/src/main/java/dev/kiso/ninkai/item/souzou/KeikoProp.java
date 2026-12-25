package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.fx.Fx;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 稽古場の飾り: 筵・行灯・幟。触れられず、術にも当たらず、世界に保存されない */
public final class KeikoProp extends Entity {
    public enum Kind { MUSHIRO, ANDON, HATA }

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(KeikoProp.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DELAY = SynchedEntityData.defineId(KeikoProp.class, EntityDataSerializers.INT);

    public KeikoProp(EntityType<? extends KeikoProp> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    void place(Kind kind, Vec3 at, float yaw, int delay) {
        entityData.set(KIND, (byte) kind.ordinal());
        entityData.set(DELAY, delay);
        moveTo(at.x, at.y, at.z, yaw, 0);
    }

    public Kind kind() {
        return Kind.values()[Mth.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
    }

    public int delay() {
        return entityData.get(DELAY);
    }

    @Override
    public void tick() {
        baseTick();
        if (!level().isClientSide && tickCount == delay()) Fx.on(this, "souzou/keiko_deru").params(0.5F, 0.5F).range(64).send();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(KIND, (byte) 0);
        b.define(DELAY, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }
}
