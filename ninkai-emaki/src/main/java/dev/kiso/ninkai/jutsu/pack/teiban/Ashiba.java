package dev.kiso.ninkai.jutsu.pack.teiban;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.joml.Vector3f;

/**
 * 目に見えない、乗れて通り抜けられない箱。術の絵（畳など）に重ねて、足場や壁にする。
 * 当たりは船や甲殻獣の箱と同じ仕組みなので、本人の画面でも先読みされて引っかからない。保存しない。
 */
public final class Ashiba extends Entity {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, dev.kiso.ninkai.Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Ashiba>> TYPE = TYPES.register("teiban_ashiba", () -> EntityType.Builder.<Ashiba>of(Ashiba::new, MobCategory.MISC)
        .sized(1, 1).noSave().noSummon().fireImmune().clientTrackingRange(6).updateInterval(40).setShouldReceiveVelocityUpdates(false).build("teiban_ashiba"));
    /** 箱の幅・高さ・奥行き。位置は底の真ん中 */
    private static final EntityDataAccessor<Vector3f> HAKO = SynchedEntityData.defineId(Ashiba.class, EntityDataSerializers.VECTOR3);
    private int nokori = 1; // 実体ごとの残りtick

    public Ashiba(EntityType<? extends Ashiba> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static void init(IEventBus bus) {
        TYPES.register(bus);
    }

    /** 箱をひとつ、ticks の間だけ置く */
    static Ashiba oku(ServerLevel level, Vec3 soko, double w, double h, double d, int ticks) {
        Ashiba a = new Ashiba(TYPE.get(), level);
        a.entityData.set(HAKO, new Vector3f((float) w, (float) h, (float) d));
        a.nokori = ticks;
        a.setPos(soko);
        level.addFreshEntity(a);
        return a;
    }

    /** どちらを向いた壁でも。軸に沿えば一枚、斜めなら細い柱を並べて近づける。o=下の辺の真ん中 yoko=横の向き */
    static List<Ashiba> kabe(ServerLevel level, Vec3 o, Vec3 yoko, double haba, double h, double atusa, int ticks) {
        List<Ashiba> l = new ArrayList<>();
        if (Math.abs(yoko.x) < 0.06 || Math.abs(yoko.z) < 0.06) {
            boolean x = Math.abs(yoko.x) > 0.5;
            l.add(oku(level, o, x ? haba : atusa, h, x ? atusa : haba, ticks));
            return l;
        }
        int n = (int) Math.ceil(haba / 0.5);
        for (int i = 0; i < n; i++) l.add(oku(level, o.add(yoko.scale(((i + 0.5) / n - 0.5) * (haba - 0.2))), 0.42, h, 0.42, ticks));
        return l;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(HAKO, new Vector3f(1, 1, 1));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (HAKO.equals(key)) setBoundingBox(makeBoundingBox());
    }

    @Override
    protected AABB makeBoundingBox() {
        if (entityData == null) return super.makeBoundingBox(); // 親の組み立ての途中
        Vector3f v = entityData.get(HAKO);
        return new AABB(getX() - v.x / 2, getY(), getZ() - v.z / 2, getX() + v.x / 2, getY() + v.y, getZ() + v.z / 2);
    }

    @Override
    public void tick() {
        if (!level().isClientSide && --nokori <= 0) discard();
    }

    @Override public boolean canBeCollidedWith() { return !isRemoved(); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource s, float amount) { return false; }
    @Override public boolean ignoreExplosion(net.minecraft.world.level.Explosion e) { return true; }
    @Override public net.minecraft.world.level.material.PushReaction getPistonPushReaction() { return net.minecraft.world.level.material.PushReaction.IGNORE; }
    @Override protected void readAdditionalSaveData(CompoundTag t) {}
    @Override protected void addAdditionalSaveData(CompoundTag t) {}
}
