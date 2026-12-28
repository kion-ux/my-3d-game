package dev.kiso.ninkai.entity.yasha.tamao;

import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaInit;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 花火の玉。導火線の鳴っている間に打てば、玉緒の凧へ返る */
public final class Tama extends Oodougu {
    /** 弧を描いて飛ぶ / 地で導火線が鳴る / 打ち返されて凧へ飛ぶ / 宙に吊られて待つ / 真っすぐ落ちてくる / 地を走る（鼠） */
    public static final int TOBU = 0, JIRI = 1, KAESU = 2, MATSU = 3, OCHIRU = 4, HASHIRU = 5;

    public static final DeferredHolder<EntityType<?>, EntityType<Tama>> TYPE = YashaInit.prop("yasha_tama", () -> EntityType.Builder.<Tama>of(Tama::new, MobCategory.MISC)
        .sized(0.9F, 0.9F).eyeHeight(0.45F).clientTrackingRange(12).updateInterval(1).noSave().noSummon().fireImmune().build("yasha_tama"), Oodougu::attributes);

    private static final EntityDataAccessor<Byte> SHU = SynchedEntityData.defineId(Tama.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> TANE = SynchedEntityData.defineId(Tama.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TAKAI = SynchedEntityData.defineId(Tama.class, EntityDataSerializers.FLOAT);
    /** 見えている玉（見せる側だけが使う） */
    private static final java.util.Set<Tama> MIERU = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** 打ち合いの何度目か（尺玉）。鼠の走る向き */
    int count;
    Vec3 run = Vec3.ZERO;

    public Tama(EntityType<? extends Tama> type, Level level) {
        super(type, level);
    }

    /** 登録のために、このクラスを起こす */
    public static void init() {}

    static Tama put(Yasha y, int shu, Vec3 at) {
        Tama t = new Tama(TYPE.get(), y.level());
        t.bind(y);
        t.entityData.set(SHU, (byte) shu);
        t.entityData.set(TANE, y.getRandom().nextInt(4096));
        t.setPos(at);
        t.refreshDimensions();
        return t;
    }

    /** その夜叉の、いま見えている玉（見せる側） */
    public static java.util.List<Tama> of(Yasha y) {
        java.util.List<Tama> l = new java.util.ArrayList<>();
        for (Tama t : MIERU) if (!t.isRemoved() && t.owner() == y) l.add(t);
        return l;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) MIERU.add(this);
    }

    /** high=弧の高さ */
    void fly(int mode, Vec3 from, Vec3 to, double high, int dur) {
        entityData.set(TAKAI, (float) high);
        go(mode, dur, from, to);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SHU, (byte) 0).define(TANE, 0).define(TAKAI, 0F);
    }

    // ------------------------------------------------------------ 読む（両方）

    /** 種（{@link Sora#KIKU} から） */
    public int shu() {
        return entityData.get(SHU);
    }

    public int tane() {
        return entityData.get(TANE);
    }

    /** 玉の半径 */
    public double futosa() {
        return switch (shu()) {
            case Sora.SHAKU -> 0.62;
            case Sora.YONSHAKU -> 1.35;
            case Sora.NEZUMI, Sora.YA -> 0.24;
            default -> 0.34;
        };
    }

    @Nullable
    @Override
    public Vec3 michi(float partial) {
        double t = age(partial), u = Math.min(1, t / dur());
        return switch (mode()) {
            case TOBU -> from().lerp(to(), u).add(0, entityData.get(TAKAI) * 4 * u * (1 - u), 0);
            case JIRI -> {
                // 落ちた勢いで、一つ二つ弾む
                double b = t < 7 ? 0.7 * Math.sin(Math.PI * t / 7) : t < 12 ? 0.25 * Math.sin(Math.PI * (t - 7) / 5) : 0;
                yield to().add(0, b, 0);
            }
            case KAESU -> {
                Yasha y = owner();
                Vec3 e = y == null ? to() : y.position().add(0, 0.7, 0);
                yield from().lerp(e, u * (0.6 + 0.4 * u)).add(0, entityData.get(TAKAI) * 4 * u * (1 - u), 0);
            }
            case MATSU -> to().add(0, 0.18 * Math.sin(t * 0.07), 0);
            // 頂で一度浮いてから、だんだん速く
            case OCHIRU -> from().lerp(to(), u * u * (0.35 + 0.65 * u));
            default -> null;
        };
    }

    // ------------------------------------------------------------ 打たれる

    @Override
    boolean struck(TamaoShibai s, ServerPlayer by, DamageSource source) {
        return s.tama(this, by);
    }

    @Override
    public boolean isPickable() {
        int m = mode();
        return m != KAESU && shu() != Sora.YA;
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions d = super.getDefaultDimensions(pose);
        return switch (shu()) {
            // 打ちやすいように、見た目よりひと回り大きい
            case Sora.SHAKU -> d.scale(2.4F);
            case Sora.YONSHAKU -> d.scale(3.8F);
            case Sora.NEZUMI, Sora.YA -> d.scale(0.9F);
            default -> d.scale(1.4F);
        };
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (SHU.equals(key)) refreshDimensions();
    }
}
