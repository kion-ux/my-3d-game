package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.fx.FxBound;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.util.NkId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

/**
 * 術の弾・領域・波・光線・竜・標に共通する土台。サーバーが動かし、見た目はすべて {@link FxBound} としてFXエンジンが描く。
 * 保存しない（世界を閉じれば消える）。バニラの当たり判定・燃焼・ポータルには関わらない。
 *
 * <p>クライアントで読める値: {@link #fxKind} {@link #fxScale} {@link #fxColor} {@link #fxParam} {@link #seed}
 * {@link #owner} {@link #age} {@link #life} {@link #ending}。生成直後の1tickは同期前なので、最初の tick() 以降に読むこと。
 */
public abstract class JutsuEntity extends Entity implements FxBound, TraceableEntity {
    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> PARAM = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SEED = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.INT);
    /** 終わりに入った時の経過tick。まだなら -1 */
    private static final EntityDataAccessor<Integer> ENDED = SynchedEntityData.defineId(JutsuEntity.class, EntityDataSerializers.INT);
    /** 統合サーバーとクライアントの両スレッドから触るので同期する（中のリストは世界ごとに別） */
    private static final Map<Level, List<JutsuEntity>> ACTIVE = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static final ResourceLocation NONE = NkId.of("none");

    /** サーバーのみ。術から作られていなければ null */
    @Nullable public JutsuContext ctx;
    /** 術の作者が自由に使う置き場（サーバーのみ） */
    @Nullable public Object data;
    @Nullable private LivingEntity ownerRef;
    @Nullable private ResourceLocation kindCache;
    protected int age;
    private int fadeTicks;

    protected JutsuEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(KIND, "ninkai:none");
        b.define(SCALE, 1F);
        b.define(COLOR, -1);
        b.define(PARAM, 0F);
        b.define(OWNER, 0);
        b.define(SEED, 0);
        b.define(LIFE, 100);
        b.define(ENDED, -1);
    }

    // ------------------------------------------------------------ 値

    @Override
    public ResourceLocation fxKind() {
        if (kindCache == null) kindCache = ResourceLocation.tryParse(entityData.get(KIND));
        return kindCache == null ? NONE : kindCache;
    }

    @Override public float fxScale() { return entityData.get(SCALE); }
    @Override public int fxColor() { return entityData.get(COLOR); }
    @Override public float fxParam() { return entityData.get(PARAM); }

    /** 個体ごとの乱数の種（見た目を全員で揃える） */
    public int seed() { return entityData.get(SEED); }
    /** 寿命（tick） */
    public int life() { return entityData.get(LIFE); }
    /** 生まれてからのtick。クライアントでも1tickずつ進む */
    public int age() { return age; }
    public float age(float partial) { return age + partial; }
    /** 消えかけの段階に入っているか */
    public boolean ending() { return entityData.get(ENDED) >= 0; }

    /** 0→1 で消えていく割合（{@link #finish} 後）。見た目のフェードにそのまま使える */
    public float fade(float partial) {
        int e = entityData.get(ENDED);
        return e < 0 ? 0F : Math.min(1F, Math.max(0F, (age + partial - e) / Math.max(1, life() - e)));
    }

    public void setKind(String kind) { entityData.set(KIND, NkId.of(kind).toString()); kindCache = null; }
    public void setScale(float v) { entityData.set(SCALE, v); }
    public void setColor(int rgb) { entityData.set(COLOR, rgb); }
    public void setParam(float v) { entityData.set(PARAM, v); }
    public void setLife(int ticks) { entityData.set(LIFE, ticks); }

    /** 術者。サーバーでは退出後も最後の参照を保つ。クライアントでは見える範囲にいなければ null */
    @Nullable
    @Override
    public LivingEntity getOwner() {
        if (ownerRef == null && level().isClientSide) {
            int id = entityData.get(OWNER) - 1;
            if (id >= 0 && level().getEntity(id) instanceof LivingEntity l) return l;
        }
        return ownerRef;
    }

    @Nullable
    public LivingEntity owner() { return getOwner(); }

    public void setOwner(@Nullable LivingEntity who) {
        this.ownerRef = who;
        entityData.set(OWNER, who == null ? 0 : who.getId() + 1);
    }

    public ServerLevel serverLevel() { return (ServerLevel) level(); }

    @Nullable
    public School school() { return ctx == null || ctx.jutsu == null ? null : ctx.jutsu.school(); }

    /** この実体を当て手とする {@link Hit}。術の系統・威力・術名を引き継ぐ */
    public Hit hit() {
        Hit h = ctx != null ? Hit.of(ctx) : Hit.by(ownerRef);
        return h.via(this);
    }

    void adopt(Builder<?, ?> b) {
        ctx = b.ctx;
        setOwner(b.owner);
        setKind(b.kind);
        setScale(b.scale);
        setColor(b.color);
        setParam(b.param);
        setLife(b.life);
        fadeTicks = b.fade;
        entityData.set(SEED, random.nextInt(Integer.MAX_VALUE));
    }

    // ------------------------------------------------------------ 生存

    @Override
    public void tick() {
        age++;
        if (level().isClientSide) {
            clientTick();
            return;
        }
        if (age >= life()) {
            if (!ending()) {
                onLifeEnd();
                if (isRemoved()) return;
            }
            if (age >= life()) {
                discard();
                return;
            }
        }
        if (!level().hasChunkAt(blockPosition())) {
            discard();
            return;
        }
        try {
            if (!ending()) serverTick();
        } catch (RuntimeException e) {
            // 1つの術の不具合で世界ごと落とさない
            dev.kiso.ninkai.Ninkai.LOG.error("ninkai: 術の実体 {} の処理で例外", fxKind(), e);
            discard();
        }
    }

    protected abstract void serverTick();

    protected void clientTick() {}

    /** 寿命が来た。既定では fade があれば {@link #finish}、無ければ次で消える */
    protected void onLifeEnd() {
        if (fadeTicks > 0) finish();
    }

    /** 判定を止め、見た目だけ fade tick 残して消える */
    public void finish() {
        if (ending() || level().isClientSide) return;
        entityData.set(ENDED, age);
        setLife(age + Math.max(1, fadeTicks));
        onFinish();
    }

    protected void onFinish() {}

    // ------------------------------------------------------------ 一覧（風の領域で火の弾が育つ等、実体同士の連携用）

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        ACTIVE.computeIfAbsent(level(), k -> new ArrayList<>()).add(this);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        List<JutsuEntity> l = ACTIVE.get(level());
        if (l != null) l.remove(this);
    }

    /** いまこの世界にある術の実体。走査の途中で実体を増やす時は写しを取ること */
    public static List<JutsuEntity> all(Level level) {
        return ACTIVE.getOrDefault(level, List.of());
    }

    // ------------------------------------------------------------ バニラとの切り離し

    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) { return true; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean canChangeDimensions(Level from, Level to) { return false; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d < 160 * 160; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public void lerpMotion(double x, double y, double z) {}

    // ------------------------------------------------------------ builder

    /** 全種類に共通の設定。B は具体的なビルダー自身、E は作られる実体 */
    @SuppressWarnings("unchecked")
    public abstract static class Builder<B extends Builder<B, E>, E extends JutsuEntity> {
        @Nullable final JutsuContext ctx;
        final LivingEntity owner;
        final ServerLevel level;
        final String kind;
        float scale = 1F;
        int color = -1;
        float param;
        int life = 60;
        int fade;
        @Nullable Object data;

        Builder(JutsuContext ctx, String kind) {
            this(ctx, ctx.caster, kind);
        }

        Builder(@Nullable JutsuContext ctx, LivingEntity owner, String kind) {
            this.ctx = ctx;
            this.owner = owner;
            this.level = (ServerLevel) owner.level();
            this.kind = kind;
        }

        /** 見た目の大きさ（判定の radius とは別） */
        public B scale(float v) { this.scale = v; return (B) this; }
        public B color(int rgb) { this.color = rgb; return (B) this; }
        /** 見た目へ渡す自由な数値（溜め率・段階など）。あとから setParam で変えられる */
        public B param(float v) { this.param = v; return (B) this; }
        public B life(int ticks) { this.life = ticks; return (B) this; }
        /** 寿命のあと、判定なしで見た目だけ残す余韻 */
        public B fade(int ticks) { this.fade = ticks; return (B) this; }
        public B data(Object o) { this.data = o; return (B) this; }

        final E place(E e, Vec3 pos) {
            e.adopt(this);
            e.data = data;
            e.moveTo(pos.x, pos.y, pos.z, e.getYRot(), e.getXRot());
            return e;
        }
    }
}
