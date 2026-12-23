package dev.kiso.ninkai.combat.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 速度で動く術の実体。クライアントも同じ式で先へ進めるので、1tickに何ブロックも飛ぶ弾が滑らかに見える。
 * サーバーの位置とのずれは、進行方向の遅れ（通信のゆらぎ）を無視し、横ずれだけを数tickで吸収する。
 */
abstract class MovingJutsu extends JutsuEntity {
    private static final EntityDataAccessor<Vector3f> VELOCITY = SynchedEntityData.defineId(MovingJutsu.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> GRAVITY = SynchedEntityData.defineId(MovingJutsu.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DRAG = SynchedEntityData.defineId(MovingJutsu.class, EntityDataSerializers.FLOAT);

    private Vec3 correction = Vec3.ZERO;
    private boolean placed;

    MovingJutsu(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VELOCITY, new Vector3f());
        b.define(GRAVITY, 0F);
        b.define(DRAG, 1F);
    }

    public float gravity() { return entityData.get(GRAVITY); }
    public float drag() { return entityData.get(DRAG); }

    void physics(float gravity, float drag) {
        entityData.set(GRAVITY, gravity);
        entityData.set(DRAG, drag);
    }

    /** 1tickあたりの移動量 */
    public Vec3 velocity() { return getDeltaMovement(); }

    /** 進路を変えた（跳ね返り・追尾など）。クライアントへ送る */
    public void setVelocity(Vec3 v) {
        setDeltaMovement(v);
        if (!level().isClientSide) entityData.set(VELOCITY, v.toVector3f());
        face(v);
    }

    /** 重力と抵抗だけの変化。両サイドが同じ計算をするので送らない */
    protected void coast() {
        Vec3 v = getDeltaMovement();
        float g = gravity(), d = drag();
        if (g != 0 || d != 1F) {
            v = v.scale(d).subtract(0, g, 0);
            setDeltaMovement(v);
            face(v);
        }
    }

    private void face(Vec3 v) {
        if (v.lengthSqr() < 1.0E-6) return;
        setYRot((float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG));
        setXRot((float) (-Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (VELOCITY.equals(key) && level().isClientSide) {
            Vector3f v = entityData.get(VELOCITY);
            setDeltaMovement(v.x, v.y, v.z);
            face(getDeltaMovement());
            if (!placed) {
                yRotO = getYRot();
                xRotO = getXRot();
                placed = true;
            }
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        Vec3 err = new Vec3(x, y, z).subtract(position());
        Vec3 v = getDeltaMovement();
        double speed = v.length();
        if (speed > 0.05) {
            Vec3 dir = v.scale(1 / speed);
            double along = err.dot(dir);
            double slack = speed * 1.6 + 0.2;
            err = err.subtract(dir.scale(Mth.clamp(along, -slack, slack)));
        }
        if (err.lengthSqr() > 100) {
            setPos(x, y, z);
            correction = Vec3.ZERO;
        } else {
            correction = err;
        }
    }

    /** @return 今tickに進む量（ずれの吸収を含む） */
    protected Vec3 clientStep() {
        Vec3 fix = correction.scale(0.35);
        correction = correction.subtract(fix);
        return getDeltaMovement().add(fix);
    }

    /** 描画用の補間位置 */
    public Vec3 at(float partial) {
        return getPosition(partial);
    }

    /** 描画用の向き（単位ベクトル） */
    public Vec3 heading(float partial) {
        return getViewVector(partial);
    }
}
