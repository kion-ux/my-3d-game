package dev.kiso.ninkai.entity.yasha.daishou;

import dev.kiso.ninkai.combat.Allies;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

/**
 * 大鐘坊の鐘。背にある間は見えず、降ろすと誰でも叩ける。
 * 動きは「型・始まり・長さ・二つの点」だけが配られ、いま何処にどう傾いているかは {@link #sugata} がどちらの側でも同じに解く。
 */
public final class Tsurigane extends Mob {
    /** 背負っている / 置く / 振り回す / 天へ / 落ちる / 打ち下ろす / 抱える / 差し上げる / 振り下ろす / 弾け飛んで背へ / 背へ戻る / 割れた */
    public static final int SEOI = 0, ORU = 1, FURU = 2, AGARU = 3, OCHIRU = 4, TATAKI = 5, KAKAE = 6, SASAGE = 7, NAGU = 8, HAZUMU = 9, MODORU = 10, WARETA = 11;
    /** 高さと口の半径（ブロック） */
    public static final double TALL = 2.7, WIDE = 1.02;
    /** 差し上げた時の、口の高さ */
    public static final double HOLD = 3.0;

    public static final DeferredHolder<EntityType<?>, EntityType<Tsurigane>> TYPE = YashaInit.prop("yasha_tsurigane", () -> EntityType.Builder.<Tsurigane>of(Tsurigane::new, MobCategory.MISC)
        .sized((float) (WIDE * 2), (float) TALL).eyeHeight(1.4F).clientTrackingRange(12).updateInterval(20).noSave().noSummon().fireImmune().build("yasha_tsurigane"), Tsurigane::attributes);

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.INT), DUR = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.INT),
        OWNER = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.INT), VICTIM = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.INT), HIBI = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Vector3f> A = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.VECTOR3), B = SynchedEntityData.defineId(Tsurigane.class, EntityDataSerializers.VECTOR3);
    private static final Vec3 Y = new Vec3(0, 1, 0);
    private static final Map<Yasha, Tsurigane> OF = Collections.synchronizedMap(new WeakHashMap<>());

    /** at=口の真ん中 up=竜頭の向き */
    public record Sugata(Vec3 at, Vec3 up) {}

    public Tsurigane(EntityType<? extends Tsurigane> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 200).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
    }

    /** 登録のために、このクラスを起こす */
    public static void init() {}

    static Tsurigane hang(Yasha y) {
        Tsurigane t = new Tsurigane(TYPE.get(), y.level());
        t.entityData.set(OWNER, y.getId());
        t.setPos(y.position());
        t.go(SEOI, 1, Vec3.ZERO, Vec3.ZERO);
        y.level().addFreshEntity(t);
        OF.put(y, t);
        return t;
    }

    /** その夜叉の鐘。無ければ null */
    @Nullable
    public static Tsurigane of(Yasha y) {
        Tsurigane t = OF.get(y);
        return t == null || t.isRemoved() ? null : t;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE, SEOI).define(DUR, 1).define(OWNER, -1).define(VICTIM, -1).define(HIBI, 0).define(SINCE, 0L).define(A, new Vector3f()).define(B, new Vector3f());
    }

    // ------------------------------------------------------------ 決める（サーバー）

    void go(int mode, int dur, Vec3 a, Vec3 b) {
        entityData.set(A, a.toVector3f());
        entityData.set(B, b.toVector3f());
        entityData.set(DUR, Math.max(1, dur));
        entityData.set(SINCE, level().getGameTime());
        entityData.set(MODE, mode);
    }

    void trap(@Nullable Entity who) {
        entityData.set(VICTIM, who == null ? -1 : who.getId());
    }

    /** ひびの深さ 0..3 */
    void crack(int n) {
        entityData.set(HIBI, n);
    }

    // ------------------------------------------------------------ 読む（両方）

    public int mode() {
        return entityData.get(MODE);
    }

    public int dur() {
        return entityData.get(DUR);
    }

    public float age(float partial) {
        return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial);
    }

    public int hibi() {
        return entityData.get(HIBI);
    }

    @Nullable
    public Yasha owner() {
        return level().getEntity(entityData.get(OWNER)) instanceof Yasha y ? y : null;
    }

    /** 閉じ込められている者 */
    @Nullable
    public Entity victim() {
        int id = entityData.get(VICTIM);
        return id < 0 ? null : level().getEntity(id);
    }

    public Vec3 a() {
        return new Vec3(entityData.get(A));
    }

    /** 地に座っているか */
    public boolean seated() {
        int m = mode();
        return (m == ORU || m == OCHIRU || m == TATAKI) && age(0) >= dur();
    }

    /** 叩けるか */
    public boolean struckable() {
        return seated() || mode() == KAKAE;
    }

    /** 背にあるか（体の側に描く） */
    public boolean worn() {
        int m = mode();
        return m == SEOI || (m == HAZUMU || m == MODORU) && age(0) >= dur();
    }

    public boolean hidden() {
        return worn() || mode() == WARETA || mode() == AGARU && age(0) >= dur();
    }

    private static double smooth(double k) {
        k = Mth.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static Vec3 lean(Vec3 f, double a) {
        return new Vec3(f.x * Math.sin(a), Math.cos(a), f.z * Math.sin(a));
    }

    private static Sugata about(Vec3 center, Vec3 up) {
        Vec3 u = up.normalize();
        return new Sugata(center.subtract(u.scale(TALL / 2)), u);
    }

    /** 座って間もない鐘は、口の縁で小さく回る */
    private static Sugata seat(Vec3 a, double t, double k) {
        double w = k * Math.exp(-t / 9);
        return new Sugata(a, w < 0.002 ? Y : new Vec3(w * Math.cos(t * 0.9), 1, w * Math.sin(t * 0.9)).normalize());
    }

    public Sugata sugata(float partial) {
        Yasha y = owner();
        Vec3 a = a();
        if (y == null) return new Sugata(position(), Y);
        Vector3f b = entityData.get(B);
        double t = age(partial), d = dur(), k = Math.min(1, t / d);
        Vec3 p = y.getPosition(partial), f = Vec3.directionFromRotation(0, Mth.rotLerp(partial, y.yBodyRotO, y.yBodyRot)), back = p.add(f.scale(-1.35)).add(0, 1.95, 0);
        return switch (mode()) {
            case ORU -> {
                if (t >= d) yield seat(a, t - d, 0.05);
                Vec3 to = a.add(0, TALL / 2, 0);
                yield about(back.lerp(to, k).add(0, 3.0 * Math.sin(Math.PI * k), 0), lean(f, Math.PI * 2 * smooth(k)));
            }
            case FURU -> {
                Vec3 c = whirl(p, t);
                yield about(c, p.add(0, 3.5, 0).subtract(c));
            }
            case AGARU -> about(p.add(f.scale(0.9)).add(0, 2.6 + 44 * k, 0), lean(f, t * 0.42));
            case OCHIRU -> t >= d ? seat(a, t - d, 0.07) : new Sugata(a.add(0, 46 * (1 - k), 0), Y);
            case TATAKI -> {
                if (t >= d) yield seat(a, t - d, 0.10);
                Vec3 from = new Vec3(b), to = a.add(0, TALL / 2, 0), c = from.lerp(to, k * k).add(0, 5.4 * Math.sin(Math.PI * Math.pow(k, 0.8)), 0);
                yield about(c, p.add(0, 3.5, 0).subtract(c).normalize().scale(1 - k * k).add(0, k * k * 1.2, 0));
            }
            case KAKAE -> new Sugata(p.add(f.scale(1.55)), seat(a, Math.floorMod((long) t, 1000L), 0).up);
            case SASAGE -> new Sugata(p.add(f.scale(0.12 * k)).add(0, HOLD * smooth(k), 0), new Vec3(0.02 * Math.sin(t * 1.1), 1, 0.02 * Math.cos(t * 0.83)).normalize());
            case NAGU -> {
                Vec3 up = lean(f, 1.0 * Math.sin(Math.PI * Math.min(1, k * 0.72))), hold = p.add(0, HOLD + TALL / 2, 0);
                yield about(hold.lerp(a.add(0, 1.9, 0), k * k), up);
            }
            case HAZUMU, MODORU -> {
                boolean h = mode() == HAZUMU;
                yield about(a.add(0, TALL / 2, 0).lerp(back, smooth(k)).add(0, (h ? 6.5 : 3.2) * Math.sin(Math.PI * k), 0), lean(f, (h ? -4 : -2) * Math.PI * smooth(k)));
            }
            default -> new Sugata(p, Y);
        };
    }

    /** 振り回されている鐘の真ん中。a=(回る向き, 前の長さ, 一周の間の追い足し) b=(鎖の長さ, 高さ, 始めの角) */
    public Vec3 whirl(Vec3 p, double t) {
        Vector3f a = entityData.get(A), b = entityData.get(B);
        double k = t / dur(), th = b.z + a.x * Math.PI * 2 * k + a.z * Math.min(1, k), r = Mth.lerp(smooth(k * 2.2), a.y, b.x);
        return p.add(Math.cos(th) * r, b.y + 0.12 * Math.sin(t * 0.45), Math.sin(th) * r);
    }

    // ------------------------------------------------------------ 進む

    @Override
    public void tick() {
        Yasha y = owner();
        if (!level().isClientSide && (y == null || y.isRemoved())) {
            discard();
            return;
        }
        baseTick();
        if (y == null) return;
        if (level().isClientSide) OF.put(y, this);
        Vec3 at = hidden() ? y.position() : sugata(0).at;
        setPos(at.x, at.y, at.z);
        setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return false;
        Yasha y = owner();
        if (y != null && struckable() && source.getEntity() != null && Allies.root(source.getEntity()) instanceof ServerPlayer p && y.shibai() instanceof DaiShibai s) s.struck(p);
        return false;
    }

    /** 叩けない間は、狙いの的にもならない */
    @Override
    public boolean isInvulnerable() {
        return !struckable();
    }

    @Override
    public boolean isPickable() {
        return struckable();
    }

    /** 座った鐘は壁になる。中に人がいる間だけは別 */
    @Override
    public boolean canBeCollidedWith() {
        return seated() && entityData.get(VICTIM) < 0;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {}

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

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 96 * 96;
    }
}
