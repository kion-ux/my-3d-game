package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuContext;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 長い体を持つもの（炎龍・水龍・炎蛇・大百足）。頭が進んだ跡をそのまま胴がたどる。
 *
 * <pre>{@code
 * JutsuSerpent.make(ctx, "suiton/suiryuu/dragon").length(16).radius(1.1F).speed(0.9F).turn(9)
 *     .waypoints(sky, target).chase(enemy).sway(0.5F, 0.35F).life(90).fade(20)
 *     .onHit((s, t) -> s.hit().damage(14).knockback(1.2).heavy().apply(t)).start(pos, up);
 * }</pre>
 * クライアントは {@link #along} で「頭から何ブロック後ろ」の位置を取り、胴の節やリボンを並べる。
 */
public final class JutsuSerpent extends MovingJutsu {
    private static final EntityDataAccessor<Float> LENGTH = SynchedEntityData.defineId(JutsuSerpent.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(JutsuSerpent.class, EntityDataSerializers.FLOAT);
    /** 跡の点の間隔（ブロック） */
    private static final double STEP = 0.4;

    private Builder spec;
    private int waypoint;
    /** うねりを除いた進み */
    private Vec3 cruise = Vec3.ZERO;
    private final Int2LongOpenHashMap lastHit = new Int2LongOpenHashMap();
    @Nullable private LivingEntity prey;

    /** 頭が通った点の輪。[head] が最新 */
    private Vec3[] trail = new Vec3[64];
    private int head = -1, count;
    /** 最新の点から頭までの距離 */
    private double sinceLast, sinceLastO;
    private int pushedThisTick;
    private double travelled, travelledO, retract, retractO;

    JutsuSerpent(EntityType<?> type, Level level) {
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
        b.define(LENGTH, 8F);
        b.define(RADIUS, 0.6F);
    }

    // ------------------------------------------------------------ 形（両サイド）

    /** 全長（ブロック） */
    public float length() { return entityData.get(LENGTH); }
    public float radius() { return entityData.get(RADIUS); }

    /** いま見えている長さ。生まれてから伸び、終わると尾が頭へ追いついて縮む */
    public double visibleLength(float partial) {
        return Math.max(0, Math.min(length(), Mth.lerp(partial, travelledO, travelled)) - Mth.lerp(partial, retractO, retract));
    }

    /** 頭から distance ブロック後ろの点。長さを超えたら尾の先 */
    public Vec3 along(double distance, float partial) {
        Vec3 h = getPosition(partial);
        if (count == 0 || distance <= 0) return h;
        // 途中のtickでは、今tickに積まれた点のうち頭より先にあるものを飛ばす
        double at = Mth.lerp(partial, sinceLastO - pushedThisTick * STEP, sinceLast);
        int skip = 0;
        while (at < 0 && skip < count - 1) {
            at += STEP;
            skip++;
        }
        if (distance < at) return h.lerp(point(skip), distance / Math.max(1.0E-4, at));
        double k = (distance - at) / STEP + skip;
        int i = (int) k;
        if (i >= count - 1) return point(count - 1);
        return point(i).lerp(point(i + 1), k - i);
    }

    /** その点での進行方向（頭の側を向く単位ベクトル） */
    public Vec3 tangent(double distance, float partial) {
        Vec3 d = along(distance - 0.35, partial).subtract(along(distance + 0.35, partial));
        return d.lengthSqr() < 1.0E-6 ? heading(partial) : d.normalize();
    }

    private Vec3 point(int back) {
        return trail[Math.floorMod(head - back, trail.length)];
    }

    private void record(Vec3 from, Vec3 to) {
        travelledO = travelled;
        sinceLastO = sinceLast;
        retractO = retract;
        pushedThisTick = 0;
        double d = from.distanceTo(to);
        if (count == 0) {
            int need = (int) (length() / STEP) + 16;
            if (trail.length < need) trail = new Vec3[need];
            addPoint(from);
        }
        travelled += d;
        double left = d;
        Vec3 dir = d < 1.0E-6 ? Vec3.ZERO : to.subtract(from).scale(1 / d);
        Vec3 at = from;
        while (sinceLast + left >= STEP) {
            double go = STEP - sinceLast;
            at = at.add(dir.scale(go));
            addPoint(at);
            pushedThisTick++;
            left -= go;
            sinceLast = 0;
        }
        sinceLast += left;
    }

    private void addPoint(Vec3 p) {
        head = (head + 1) % trail.length;
        trail[head] = p;
        if (count < trail.length) count++;
    }

    // ------------------------------------------------------------ サーバー

    /** onTick から呼ぶ: このtickの進み（向きと速さ）を直接決める。行き先（経由点・追尾・steer）を持たない蛇で、緩急のある道を描かせる時に */
    public void drive(Vec3 perTick) { this.cruise = perTick; }

    @Nullable public LivingEntity prey() { return prey; }
    public void setPrey(@Nullable LivingEntity t) { this.prey = t; }
    /** 予定の経由点をすべて通り終えたか */
    public boolean pastWaypoints() { return spec == null || waypoint >= spec.waypoints.length; }

    @Override
    protected void serverTick() {
        if (spec == null) {
            discard();
            return;
        }
        if (spec.onTick != null) spec.onTick.accept(this);
        if (isRemoved() || ending()) return;
        Vec3 goal = goal();
        Vec3 v = cruise;
        if (goal != null) v = JutsuProjectile.turn(v, goal.subtract(position()), spec.turn);
        if (spec.hug >= 0) {
            Vec3 next = position().add(v);
            double y = Targets.groundY(level(), next.x, getY(), next.z, 3, 6);
            if (!Double.isNaN(y)) v = new Vec3(v.x, Mth.clamp(y + spec.hug - getY(), -0.5, 0.7), v.z);
        }
        cruise = v;
        // うねりも速度に含めて送り、クライアントの頭が同じ道をなぞるようにする
        setVelocity(v.add(swayOffset(age, v).subtract(swayOffset(age - 1, v))));
        Vec3 from = position();
        Vec3 to = from.add(velocity());
        setPos(to);
        record(from, to);
        if (spec.onHit != null) bite();
    }

    @Nullable
    private Vec3 goal() {
        if (waypoint < spec.waypoints.length) {
            Vec3 w = spec.waypoints[waypoint];
            if (position().distanceToSqr(w) < Mth.square(Math.max(1.2, spec.speed * 1.5))) {
                waypoint++;
                return goal();
            }
            return w;
        }
        if (spec.steer != null) return spec.steer.apply(this);
        if (!spec.chase) return null;
        if (prey == null || !prey.isAlive()) {
            if (age % 5 != 0) return null;
            prey = Targets.nearest(level(), position(), 24, t -> Allies.canHarm(getOwner(), t));
        }
        return prey == null ? null : Targets.center(prey);
    }

    /** 進行方向に直角なうねり */
    private Vec3 swayOffset(int t, Vec3 v) {
        if (spec == null || spec.swayAmp == 0 || t < 0) return Vec3.ZERO;
        Vec3 side = v.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        return side.normalize().scale(Math.sin(t * spec.swayFreq) * spec.swayAmp).add(0, Math.cos(t * spec.swayFreq * 0.8) * spec.swayAmp * 0.6, 0);
    }

    private void bite() {
        long now = level().getGameTime();
        double len = visibleLength(1);
        double r = radius();
        AABB box = null;
        for (double d = 0; d <= len; d += Math.max(0.8, r)) {
            Vec3 p = along(d, 1);
            box = box == null ? new AABB(p, p) : box.minmax(new AABB(p, p));
        }
        if (box == null) return;
        for (LivingEntity t : Targets.box(getOwner(), level(), box.inflate(r))) {
            if (lastHit.getOrDefault(t.getId(), 0L) > now) continue;
            AABB bb = t.getBoundingBox();
            for (double d = 0; d <= (spec.body ? len : 0.01); d += Math.max(0.5, r * 0.8)) {
                if (bb.distanceToSqr(along(d, 1)) > r * r) continue;
                lastHit.put(t.getId(), spec.interval <= 0 ? Long.MAX_VALUE : now + spec.interval);
                spec.onHit.accept(this, t);
                break;
            }
            if (isRemoved()) return;
        }
    }

    // ------------------------------------------------------------ クライアント

    @Override
    protected void clientTick() {
        if (ending()) {
            // 頭は止まり、胴が吸い込まれるように縮む
            travelledO = travelled;
            sinceLastO = sinceLast;
            pushedThisTick = 0;
            retractO = retract;
            retract += length() / Math.max(4F, life() - age + 1F) * 1.4;
            return;
        }
        Vec3 from = position();
        Vec3 to = from.add(clientStep());
        setPos(to);
        record(from, to);
    }

    public static final class Builder extends JutsuEntity.Builder<Builder, JutsuSerpent> {
        private float length = 8, radius = 0.6F, speed = 0.8F, turn = 8, swayAmp, swayFreq = 0.35F;
        private double hug = -1;
        private int interval = 10;
        private boolean chase, body = true;
        private Vec3[] waypoints = {};
        @Nullable private LivingEntity prey;
        @Nullable private Function<JutsuSerpent, Vec3> steer;
        @Nullable private Consumer<JutsuSerpent> onTick;
        @Nullable private BiConsumer<JutsuSerpent, LivingEntity> onHit;

        Builder(@Nullable JutsuContext ctx, LivingEntity owner, String kind) {
            super(ctx, owner, kind);
        }

        public Builder length(float blocks) { this.length = blocks; return this; }
        public Builder radius(float r) { this.radius = r; return this; }
        public Builder speed(float perTick) { this.speed = perTick; return this; }
        /** 1tickに曲がれる角度。大きな龍ほど小さくすると重く見える */
        public Builder turn(float degrees) { this.turn = degrees; return this; }
        /** 体のうねり。振幅（ブロック）と速さ（ラジアン/tick） */
        public Builder sway(float amplitude, float frequency) { this.swayAmp = amplitude; this.swayFreq = frequency; return this; }
        /** 先に通る点（天へ昇ってから降る、など） */
        public Builder waypoints(Vec3... points) { this.waypoints = points; return this; }
        /** 経由点のあと、この相手を追う。null なら近い敵を探す */
        public Builder chase(@Nullable LivingEntity target) { this.chase = true; this.prey = target; return this; }
        /** 行き先を自分で決める。null を返すと直進 */
        public Builder steer(Function<JutsuSerpent, Vec3> f) { this.steer = f; return this; }
        /** 地面から height の高さを這う */
        public Builder hugGround(double height) { this.hug = height; return this; }
        /** 1体につき何tickごとに当てるか。0なら1回きり */
        public Builder every(int ticks) { this.interval = ticks; return this; }
        /** 胴では当たらず、頭だけが当たる */
        public Builder headOnly() { this.body = false; return this; }
        public Builder onTick(Consumer<JutsuSerpent> f) { this.onTick = f; return this; }
        public Builder onHit(BiConsumer<JutsuSerpent, LivingEntity> f) { this.onHit = f; return this; }

        public JutsuSerpent start(Vec3 pos, Vec3 direction) {
            JutsuSerpent s = place(new JutsuSerpent(JutsuEntities.SERPENT.get(), level), pos);
            s.spec = this;
            s.prey = prey;
            s.entityData.set(LENGTH, length);
            s.entityData.set(RADIUS, radius);
            s.cruise = direction.normalize().scale(speed);
            s.setVelocity(s.cruise);
            level.addFreshEntity(s);
            return s;
        }

        /** 術者の手・口から照準へ */
        public JutsuSerpent start(Hands hand) {
            Vec3 from = hand.of(owner);
            return start(from, Targets.aimPoint(owner, 48).subtract(from));
        }
    }
}
