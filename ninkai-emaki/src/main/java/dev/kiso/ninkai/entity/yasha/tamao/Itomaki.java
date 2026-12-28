package dev.kiso.ninkai.entity.yasha.tamao;

import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaInit;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 凧糸の糸巻き。凧の下を、地を滑ってついてくる。斬れば糸が傷み、凧が傷む。
 * 凧そのものの様子（傷み・墜ちたか）も、ここが配る。
 */
public final class Itomaki extends Oodougu {
    /** 仕舞ってある / 地を滑ってついてくる / 糸が切れた・凧が墜ちた / 張り替えている / 凧から降りて、傍に置いてある */
    public static final int SHIMAU = 0, HIKU = 1, KIRETA = 2, HARIKAE = 3, OITA = 4;

    public static final DeferredHolder<EntityType<?>, EntityType<Itomaki>> TYPE = YashaInit.prop("yasha_itomaki", () -> EntityType.Builder.<Itomaki>of(Itomaki::new, MobCategory.MISC)
        .sized(1.0F, 1.1F).eyeHeight(0.5F).clientTrackingRange(12).updateInterval(1).noSave().noSummon().fireImmune().build("yasha_itomaki"), Oodougu::attributes);

    private static final EntityDataAccessor<Integer> KIZU = SynchedEntityData.defineId(Itomaki.class, EntityDataSerializers.INT);
    private static final Map<Yasha, Itomaki> OF = Collections.synchronizedMap(new WeakHashMap<>());

    public Itomaki(EntityType<? extends Itomaki> type, Level level) {
        super(type, level);
    }

    /** 登録のために、このクラスを起こす */
    public static void init() {}

    static Itomaki put(Yasha y) {
        Itomaki t = new Itomaki(TYPE.get(), y.level());
        t.bind(y);
        t.setPos(y.position());
        t.go(SHIMAU, 1, Vec3.ZERO, Vec3.ZERO);
        y.level().addFreshEntity(t);
        OF.put(y, t);
        return t;
    }

    /** その夜叉の糸巻き。無ければ null */
    @Nullable
    public static Itomaki of(Yasha y) {
        Itomaki t = OF.get(y);
        return t == null || t.isRemoved() ? null : t;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(KIZU, 0);
    }

    void kizu(int n) {
        entityData.set(KIZU, n);
    }

    /** 凧の傷み 0〜100 */
    public int kizu() {
        return entityData.get(KIZU);
    }

    /** 墜ちた凧の横たわる所。墜ちていなければ null */
    @Nullable
    public Vec3 zan() {
        return mode() == KIRETA || mode() == HARIKAE ? to() : null;
    }

    @Nullable
    @Override
    public Vec3 michi(float partial) {
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && owner() instanceof Yasha y) OF.put(y, this);
    }

    @Override
    boolean struck(TamaoShibai s, ServerPlayer by, DamageSource source) {
        return s.ito(by);
    }

    @Override
    public boolean isPickable() {
        return mode() == HIKU;
    }
}
