package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuContext;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 領域。旋風・結界・吹雪・毒の花粉・水牢など、形のある範囲に居続ける術。止まる・進む・相手や術者に付くのどれもできる。
 *
 * <pre>{@code
 * JutsuZone.make(ctx, "futon/senpuujin/tornado").cylinder(2.5F, 6).life(80).fade(12).move(look.scale(0.35)).followGround()
 *     .every(8).onHit((z, t) -> z.hit().damage(2).pull(z.position().add(0, 3, 0), 0.6).apply(t)).place(pos);
 * }</pre>
 * 位置は球・箱では中心、円柱では底面の中心。
 */
public final class JutsuZone extends MovingJutsu {
    public enum Shape { SPHERE, CYLINDER, BOX }

    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(JutsuZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(JutsuZone.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> SHAPE = SynchedEntityData.defineId(JutsuZone.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(JutsuZone.class, EntityDataSerializers.INT);

    private Builder spec;
    private final Int2LongOpenHashMap lastHit = new Int2LongOpenHashMap();
    private float clientRadius = -1, clientRadiusO, clientHeight, clientHeightO;

    JutsuZone(EntityType<?> type, Level level) {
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
        b.define(RADIUS, 1F);
        b.define(HEIGHT, 1F);
        b.define(SHAPE, (byte) 0);
        b.define(HOST, 0);
    }

    // ------------------------------------------------------------ 値（両サイド）

    public Shape shape() { return Shape.values()[entityData.get(SHAPE)]; }
    /** 半径。箱では x と z の半幅 */
    public float radius() { return entityData.get(RADIUS); }
    /** 円柱の高さ。箱では高さの半分 */
    public float height() { return entityData.get(HEIGHT); }

    /** 描画用になめらかに変化する半径・高さ */
    public float radius(float partial) { return clientRadius < 0 ? radius() : Mth.lerp(partial, clientRadiusO, clientRadius); }
    public float height(float partial) { return clientRadius < 0 ? height() : Mth.lerp(partial, clientHeightO, clientHeight); }

    public void setRadius(float r) { entityData.set(RADIUS, r); }
    public void setHeight(float h) { entityData.set(HEIGHT, h); }

    @Nullable
    public Entity host() {
        int id = entityData.get(HOST) - 1;
        return id < 0 ? null : level().getEntity(id);
    }

    public boolean contains(Vec3 p) {
        Vec3 d = p.subtract(position());
        float r = radius(), h = height();
        return switch (shape()) {
            case SPHERE -> d.lengthSqr() <= r * r;
            case CYLINDER -> d.y >= -0.5 && d.y <= h && d.x * d.x + d.z * d.z <= r * r;
            case BOX -> Math.abs(d.x) <= r && Math.abs(d.z) <= r && Math.abs(d.y) <= h;
        };
    }

    @Override
    public Vec3 at(float partial) {
        Entity h = host();
        return h == null || spec != null ? super.at(partial) : h.getPosition(partial).add(hostOffset(h));
    }

    private Vec3 hostOffset(Entity h) {
        return new Vec3(0, shape() == Shape.CYLINDER ? 0 : h.getBbHeight() * 0.5, 0);
    }

    // ------------------------------------------------------------ サーバー

    @Override
    protected void serverTick() {
        if (spec == null) {
            discard();
            return;
        }
        Entity h = host();
        if (h != null) {
            if (!h.isAlive()) {
                finishOrDiscard();
                return;
            }
            setPos(h.position().add(hostOffset(h)).add(spec.offset));
        } else if (entityData.get(HOST) > 0) {
            finishOrDiscard();
            return;
        } else {
            move();
        }
        if (spec.growTicks > 0 && age <= spec.growTicks) {
            // 立ち上がりは速く、終わりはゆっくり
            float k = age / (float) spec.growTicks;
            k = 1 - (1 - k) * (1 - k);
            setRadius(Mth.lerp(k, spec.growFrom * spec.radius, spec.radius));
        }
        if (spec.onTick != null) spec.onTick.accept(this);
        if (isRemoved() || ending() || spec.onHit == null || age < spec.delay) return;
        long now = level().getGameTime();
        for (LivingEntity t : inside()) {
            if (lastHit.getOrDefault(t.getId(), 0L) > now) continue;
            lastHit.put(t.getId(), spec.interval <= 0 ? Long.MAX_VALUE : now + spec.interval);
            spec.onHit.accept(this, t);
            if (isRemoved()) return;
        }
    }

    /** いま中にいる対象（filter か敵味方の判定を通ったもの） */
    public List<LivingEntity> inside() {
        float r = radius(), h = height();
        AABB box = switch (shape()) {
            case SPHERE -> AABB.ofSize(position(), r * 2, r * 2, r * 2);
            case CYLINDER -> new AABB(getX() - r, getY() - 0.5, getZ() - r, getX() + r, getY() + h, getZ() + r);
            case BOX -> AABB.ofSize(position(), r * 2, h * 2, r * 2);
        };
        Shape s = shape();
        Vec3 c = position();
        Predicate<LivingEntity> who = spec != null && spec.filter != null ? spec.filter : t -> Allies.canHarm(getOwner(), t);
        return level().getEntitiesOfClass(LivingEntity.class, box, t -> t.isAlive() && !t.isSpectator() && who.test(t)
            && (s != Shape.SPHERE || t.getBoundingBox().distanceToSqr(c) <= r * r)
            && (s != Shape.CYLINDER || Targets.horizontalDistance(t.getBoundingBox(), c) <= r)
            && (spec == null || !spec.sight || Targets.lineOfSight(level(), c.add(0, s == Shape.CYLINDER ? 1 : 0, 0), t)));
    }

    private void move() {
        Vec3 v = velocity();
        if (v.lengthSqr() < 1.0E-7) return;
        Vec3 to = position().add(v);
        if (spec.ground) {
            double y = Targets.groundY(level(), to.x, getY() + 0.3, to.z, 2, 4);
            if (Double.isNaN(y)) {
                // 登れない壁: 壁に沿って滑り、どちらへも行けなければ止まる
                double yx = Targets.groundY(level(), to.x, getY() + 0.3, getZ(), 2, 4), yz = Targets.groundY(level(), getX(), getY() + 0.3, to.z, 2, 4);
                if (!Double.isNaN(yx)) setVelocity(new Vec3(v.x, 0, 0));
                else if (!Double.isNaN(yz)) setVelocity(new Vec3(0, 0, v.z));
                else setVelocity(Vec3.ZERO);
                return;
            }
            // 段差は滑らかに越える
            setPos(to.x, getY() + Mth.clamp(y - getY(), -0.6, 0.6), to.z);
        } else {
            setPos(to);
            coast();
        }
    }

    private void finishOrDiscard() {
        if (spec.onEnd != null) spec.onEnd.accept(this);
        if (isRemoved()) return;
        if (spec.fade > 0) finish();
        else discard();
    }

    @Override
    protected void onLifeEnd() {
        if (spec != null && spec.onEnd != null) spec.onEnd.accept(this);
        super.onLifeEnd();
    }

    // ------------------------------------------------------------ クライアント

    @Override
    protected void clientTick() {
        if (clientRadius < 0) {
            clientRadius = clientRadiusO = radius();
            clientHeight = clientHeightO = height();
        }
        clientRadiusO = clientRadius;
        clientHeightO = clientHeight;
        clientRadius += (radius() - clientRadius) * 0.5F;
        clientHeight += (height() - clientHeight) * 0.5F;
        Entity h = host();
        if (h != null) {
            setPos(h.position().add(hostOffset(h)));
        } else if (!ending()) {
            setPos(position().add(clientStep()));
            coast();
        }
    }

    // ------------------------------------------------------------ builder

    public static final class Builder extends JutsuEntity.Builder<Builder, JutsuZone> {
        private Shape shape = Shape.SPHERE;
        private float radius = 3, height = 3, gravity, drag = 1F, growFrom;
        private int interval = 10, delay, growTicks;
        private boolean ground, sight;
        private Vec3 velocity = Vec3.ZERO, offset = Vec3.ZERO;
        @Nullable private Entity host;
        @Nullable private Predicate<LivingEntity> filter;
        @Nullable private Consumer<JutsuZone> onTick, onEnd;
        @Nullable private BiConsumer<JutsuZone, LivingEntity> onHit;

        Builder(@Nullable JutsuContext ctx, LivingEntity owner, String kind) {
            super(ctx, owner, kind);
        }

        public Builder sphere(float r) { this.shape = Shape.SPHERE; this.radius = r; this.height = r; return this; }
        public Builder cylinder(float r, float h) { this.shape = Shape.CYLINDER; this.radius = r; this.height = h; return this; }
        /** 半幅と半高 */
        public Builder box(float halfWidth, float halfHeight) { this.shape = Shape.BOX; this.radius = halfWidth; this.height = halfHeight; return this; }
        /** 最初の ticks で from 倍の大きさから広がる */
        public Builder grow(float from, int ticks) { this.growFrom = from; this.growTicks = ticks; return this; }

        /** 1体につき何tickごとに当てるか。0 なら1回きり */
        public Builder every(int ticks) { this.interval = ticks; return this; }
        /** 予兆。この間は当たらない */
        public Builder delay(int ticks) { this.delay = ticks; return this; }
        /** 中心から見えない（壁越しの）相手には当てない */
        public Builder needsSight() { this.sight = true; return this; }
        /** 対象を自分で選ぶ（癒しなら {@code t -> Allies.canHelp(owner, t)}） */
        public Builder filter(Predicate<LivingEntity> f) { this.filter = f; return this; }

        public Builder move(Vec3 perTick) { this.velocity = perTick; return this; }
        public Builder gravity(float g, float drag) { this.gravity = g; this.drag = drag; return this; }
        /** 地面の起伏に沿って進む */
        public Builder followGround() { this.ground = true; return this; }
        /** 相手や術者に付いて動く。付いた相手が消えると領域も終わる */
        public Builder attach(Entity e) { this.host = e; return this; }
        public Builder offset(Vec3 o) { this.offset = o; return this; }

        public Builder onTick(Consumer<JutsuZone> f) { this.onTick = f; return this; }
        public Builder onHit(BiConsumer<JutsuZone, LivingEntity> f) { this.onHit = f; return this; }
        public Builder onEnd(Consumer<JutsuZone> f) { this.onEnd = f; return this; }

        public JutsuZone place(Vec3 pos) {
            JutsuZone z = place(new JutsuZone(JutsuEntities.ZONE.get(), level), pos);
            z.spec = this;
            z.entityData.set(SHAPE, (byte) shape.ordinal());
            z.setRadius(growTicks > 0 ? radius * growFrom : radius);
            z.setHeight(height);
            z.physics(gravity, drag);
            if (host != null) z.entityData.set(HOST, host.getId() + 1);
            z.setVelocity(velocity);
            level.addFreshEntity(z);
            return z;
        }

        /** attach した相手の所に出す */
        public JutsuZone place() {
            return place(host != null ? host.position() : owner.position());
        }
    }
}
