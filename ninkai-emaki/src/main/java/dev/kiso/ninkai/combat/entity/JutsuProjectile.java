package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Element;
import dev.kiso.ninkai.combat.Hands;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.jutsu.School;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 術の弾。手から出て、照準の指す点をちょうど通る。
 *
 * <pre>{@code
 * JutsuProjectile.make(ctx, "katon/guren_ohdama/ball").speed(1.3F).radius(0.9F).life(50).scale(1 + ctx.charge)
 *     .onHitEntity((p, t) -> p.hit().damage(9).knockback(1).fire(80).heavy().apply(t))
 *     .onImpact(p -> Fx.at(p.serverLevel(), "katon/guren_ohdama/burst", p.position()).scale(p.fxScale()).send())
 *     .shoot();
 * }</pre>
 */
public final class JutsuProjectile extends MovingJutsu {
    /** 地形を通り抜ける弾か（クライアントの壁止めを切る） */
    private static final EntityDataAccessor<Boolean> GHOST = SynchedEntityData.defineId(JutsuProjectile.class, EntityDataSerializers.BOOLEAN);

    private Builder spec;
    private final IntSet hits = new IntOpenHashSet();
    private int bouncesLeft;
    private int pierceLeft;
    @Nullable private LivingEntity target;
    private boolean fanned;
    private boolean deflected;
    /** 風に煽られるなどして育った倍率。{@link #hit} の威力に自動で掛かる */
    public float boost = 1F;

    JutsuProjectile(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(GHOST, false);
    }

    public static Builder make(JutsuContext ctx, String kind) {
        return new Builder(ctx, ctx.caster, kind);
    }

    /** 術によらない弾（忍具・召喚獣など） */
    public static Builder make(LivingEntity owner, String kind) {
        return new Builder(null, owner, kind);
    }

    // ------------------------------------------------------------ サーバー

    @Override
    public Hit hit() {
        return super.hit().power((ctx == null ? 1F : ctx.power) * boost).from(position().subtract(velocity().normalize().scale(0.5)));
    }

    public float radius() { return spec == null ? 0.25F : spec.radius * (fanned ? 1.4F : 1F); }
    @Nullable public LivingEntity target() { return target; }
    public void setTarget(@Nullable LivingEntity t) { this.target = t; }
    /** 当て終わった相手をもう一度当てられるようにする（往復する弾など） */
    public void clearHits() { hits.clear(); }

    @Override
    protected void serverTick() {
        if (spec == null) {
            discard();
            return;
        }
        if (spec.onTick != null) spec.onTick.accept(this);
        if (isRemoved()) return;
        if (spec.turn > 0 && age > spec.homingDelay) home();
        if (!fanned && Element.of(school()) == Element.FIRE) fan();
        Vec3 from = position();
        Vec3 v = velocity();
        double left = 1;
        for (int i = 0; i < 4 && left > 0.001 && !isRemoved(); i++) {
            Vec3 step = v.scale(left);
            double moved = advance(from, step);
            if (isRemoved() || ending()) return;
            left *= 1 - moved;
            from = position();
            v = velocity();
        }
        coast();
    }

    /** @return step のうち進んだ割合 0..1 */
    private double advance(Vec3 from, Vec3 step) {
        double len = step.length();
        if (len < 1.0E-5) return 1;
        Vec3 dir = step.scale(1 / len);
        Vec3 to = from.add(step);
        double nose = spec.ghost ? 0 : Math.min(radius() * 0.6, 0.9);
        BlockHitResult block = spec.ghost ? null : level().clip(new ClipContext(from, to.add(dir.scale(nose)), ClipContext.Block.COLLIDER,
            spec.hitWater ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, this));
        boolean blocked = block != null && block.getType() != HitResult.Type.MISS;
        double reach = blocked ? Math.max(0, block.getLocation().distanceTo(from) - nose) : len;
        Vec3 stop = from.add(dir.scale(reach));

        List<LivingEntity> touched = Targets.capsule(getOwner(), level(), from, stop, radius());
        for (LivingEntity t : touched) {
            if (!hits.add(t.getId()) || spec.filter != null && !spec.filter.test(t)) continue;
            double k = Math.max(0, Targets.sweep(t.getBoundingBox(), from, stop, radius()));
            setPos(from.lerp(stop, k));
            deflected = false;
            if (spec.onHitEntity != null) spec.onHitEntity.accept(this, t);
            if (isRemoved()) return 1;
            if (deflected) return 1; // 弾き返された。残りの移動は次のtickから
            if (pierceLeft-- <= 0) {
                impact();
                return 1;
            }
        }
        setPos(stop);
        if (!blocked) return 1;

        Vec3 n = Vec3.atLowerCornerOf(block.getDirection().getNormal());
        if (spec.onHitBlock != null) spec.onHitBlock.accept(this, block);
        if (isRemoved()) return 1;
        if (bouncesLeft-- > 0) {
            Vec3 v = velocity();
            Vec3 r = v.subtract(n.scale(2 * v.dot(n)));
            // 面に沿う成分は残し、跳ね返る成分だけを弱める
            Vec3 normal = n.scale(r.dot(n));
            setVelocity(r.subtract(normal).scale(0.5 + 0.5 * spec.bounciness).add(normal.scale(spec.bounciness)));
            setPos(stop.add(n.scale(0.02)));
            return Math.min(1, reach / len + 0.02);
        }
        impact();
        return 1;
    }

    private void impact() {
        if (spec.onImpact != null) spec.onImpact.accept(this);
        if (isRemoved()) return;
        setVelocity(Vec3.ZERO);
        if (spec.fade > 0) finish();
        else discard();
    }

    /** その場で着弾させる（追撃で起爆する術など） */
    public void detonate() {
        if (!isRemoved() && !ending()) impact();
    }

    @Override
    protected void onLifeEnd() {
        if (spec != null && spec.onExpire != null) spec.onExpire.accept(this);
        else if (spec != null && spec.burstOnExpire && spec.onImpact != null) spec.onImpact.accept(this);
        super.onLifeEnd();
    }

    private void home() {
        if (target == null || !target.isAlive() || target.level() != level()) {
            target = tickCount % 4 == 0 ? seek() : null;
            if (target == null) return;
        }
        Vec3 want = Targets.center(target).add(target.getDeltaMovement().scale(2)).subtract(position());
        // 通り過ぎたら追わない（周りを回り続けるのを防ぐ）
        if (want.dot(velocity()) < 0 && want.lengthSqr() < 9 && !spec.relentless) {
            target = null;
            return;
        }
        setVelocity(turn(velocity(), want, spec.turn));
    }

    @Nullable
    private LivingEntity seek() {
        Vec3 dir = velocity().normalize();
        return Targets.nearest(level(), position().add(dir.scale(spec.seekRange * 0.6)), spec.seekRange,
            t -> !hits.contains(t.getId()) && Allies.canHarm(getOwner(), t) && Targets.angleTo(position(), dir, t.getBoundingBox()) < 70
                && Targets.lineOfSight(level(), position(), t));
    }

    /** v の速さを保ったまま、want の向きへ最大 degrees だけ曲げる */
    public static Vec3 turn(Vec3 v, Vec3 want, double degrees) {
        double speed = v.length();
        if (speed < 1.0E-5 || want.lengthSqr() < 1.0E-8) return v;
        Vec3 a = v.scale(1 / speed), b = want.normalize();
        double angle = Math.acos(Mth.clamp(a.dot(b), -1, 1));
        double max = Math.toRadians(degrees);
        if (angle <= max) return b.scale(speed);
        Vec3 side = b.subtract(a.scale(a.dot(b)));
        if (side.lengthSqr() < 1.0E-8) side = a.cross(Math.abs(a.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0));
        return a.scale(Math.cos(max)).add(side.normalize().scale(Math.sin(max))).scale(speed);
    }

    /** 火の弾が風の領域を通ると1.5倍に育つ（設計書 §4） */
    private void fan() {
        for (JutsuEntity e : all(level())) {
            if (e instanceof JutsuZone z && z.school() == School.FUTON && z.contains(position())) {
                fanned = true;
                boost *= 1.5F;
                setScale(fxScale() * 1.5F);
                Fx.at(serverLevel(), "core/fan_flame", position()).dir(velocity().normalize()).scale(fxScale()).send();
                return;
            }
        }
    }

    /** 持ち主と向きを変えて打ち返す（弾き・水鏡・磁界）。当てた記録は消える */
    public void deflect(LivingEntity by, Vec3 velocity) {
        setOwner(by);
        hits.clear();
        target = null;
        deflected = true;
        age = Math.min(age, 1);
        setVelocity(velocity);
    }

    /** 同じ弾を、持ち主と場所と向きを変えてもう一つ撃つ（巻物納め）。育った大きさと倍率も写す。元の弾はもう世界に居なくてよい */
    @Nullable
    public JutsuProjectile utusu(LivingEntity by, Vec3 from, Vec3 velocity) {
        if (spec == null || !(by.level() instanceof net.minecraft.server.level.ServerLevel to)) return null;
        JutsuProjectile p = spec.place(new JutsuProjectile(JutsuEntities.PROJECTILE.get(), to), from);
        p.spec = spec;
        p.pierceLeft = spec.pierce;
        p.bouncesLeft = spec.bounce;
        p.entityData.set(GHOST, spec.ghost);
        p.physics(spec.gravity, spec.drag);
        p.setScale(fxScale());
        p.setParam(fxParam());
        p.boost = boost;
        p.deflect(by, velocity);
        to.addFreshEntity(p);
        return p;
    }

    // ------------------------------------------------------------ クライアント

    @Override
    protected void clientTick() {
        if (ending()) return;
        Vec3 from = position();
        Vec3 step = clientStep();
        Vec3 to = from.add(step);
        // サーバーから消滅の知らせが届くまでの1〜2tick、壁の向こうへ抜けて見えないように止める
        if (step.lengthSqr() > 0.01 && !entityData.get(GHOST)) {
            BlockHitResult b = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (b.getType() != HitResult.Type.MISS) {
                setPos(b.getLocation());
                return;
            }
        }
        setPos(to);
        coast();
    }

    // ------------------------------------------------------------ builder

    public static final class Builder extends JutsuEntity.Builder<Builder, JutsuProjectile> {
        private float speed = 1.2F, gravity, drag = 1F, radius = 0.25F, bounciness = 0.6F, turn, spread;
        private int pierce, bounce, homingDelay;
        private double seekRange = 14, range = 64;
        private boolean ghost, hitWater, relentless, burstOnExpire;
        @Nullable private LivingEntity target;
        private Hands hand = Hands.RIGHT;
        @Nullable private Vec3 origin, aim, direction;
        @Nullable private Predicate<LivingEntity> filter;
        @Nullable private Consumer<JutsuProjectile> onTick, onImpact, onExpire;
        @Nullable private BiConsumer<JutsuProjectile, LivingEntity> onHitEntity;
        @Nullable private BiConsumer<JutsuProjectile, BlockHitResult> onHitBlock;

        Builder(@Nullable JutsuContext ctx, LivingEntity owner, String kind) {
            super(ctx, owner, kind);
        }

        /** 1tickに進むブロック数（0.8=ゆっくり、1.6=矢、3=速い） */
        public Builder speed(float v) { this.speed = v; return this; }
        public Builder gravity(float perTick) { this.gravity = perTick; return this; }
        /** 1tickごとに速度へ掛ける値（1=減速しない） */
        public Builder drag(float v) { this.drag = v; return this; }
        /** 相手に当たる太さ */
        public Builder radius(float v) { this.radius = v; return this; }
        /** 何体まで貫くか（0=最初の1体で着弾） */
        public Builder pierce(int extra) { this.pierce = extra; return this; }
        public Builder bounce(int times, float bounciness) { this.bounce = times; this.bounciness = bounciness; return this; }
        /** @param degreesPerTick 1tickに曲がれる角度（3=ゆるく、10=鋭く） */
        public Builder homing(float degreesPerTick, double seekRange) { this.turn = degreesPerTick; this.seekRange = seekRange; return this; }
        public Builder homingDelay(int ticks) { this.homingDelay = ticks; return this; }
        /** 外しても引き返して追い続ける */
        public Builder relentless() { this.relentless = true; return this; }
        public Builder target(@Nullable LivingEntity t) { this.target = t; return this; }
        /** 地形を通り抜ける */
        public Builder ghost() { this.ghost = true; return this; }
        /** 水面でも着弾する */
        public Builder hitsWater() { this.hitWater = true; return this; }
        public Builder filter(Predicate<LivingEntity> f) { this.filter = f; return this; }

        /** どこから出すか（既定は右手） */
        public Builder hand(Hands h) { this.hand = h; return this; }
        public Builder from(Vec3 pos) { this.origin = pos; return this; }
        /** 照準の代わりにこの点を通す */
        public Builder aim(Vec3 point) { this.aim = point; return this; }
        /** 照準に関係なくこの向きへ撃つ */
        public Builder direction(Vec3 d) { this.direction = d; return this; }
        /** 照準を合わせる最大距離 */
        public Builder range(double blocks) { this.range = blocks; return this; }
        /** 円錐状のばらつき（度） */
        public Builder spread(float degrees) { this.spread = degrees; return this; }

        public Builder onTick(Consumer<JutsuProjectile> f) { this.onTick = f; return this; }
        public Builder onHitEntity(BiConsumer<JutsuProjectile, LivingEntity> f) { this.onHitEntity = f; return this; }
        /** 地形に触れるたび（跳ね返る時も）呼ばれる */
        public Builder onHitBlock(BiConsumer<JutsuProjectile, BlockHitResult> f) { this.onHitBlock = f; return this; }
        /** 弾が終わる着弾の瞬間に1回だけ（相手でも地形でも）。位置は p.position() */
        public Builder onImpact(Consumer<JutsuProjectile> f) { this.onImpact = f; return this; }
        public Builder onExpire(Consumer<JutsuProjectile> f) { this.onExpire = f; return this; }
        /** 寿命で消える時も onImpact を呼ぶ */
        public Builder burstOnExpire() { this.burstOnExpire = true; return this; }

        /** 撃つ。同じビルダーから何発でも撃てる */
        public JutsuProjectile shoot() {
            Vec3 start = origin != null ? origin : hand.of(owner);
            Vec3 eye = owner.getEyePosition();
            // 壁に密着している時、手の位置が壁の中にあれば目の前から出す
            if (origin == null && !ghost && !Targets.clear(level, eye, start, owner)) start = eye;
            Vec3 dir;
            if (direction != null) {
                dir = direction.normalize();
            } else {
                Vec3 to = aim != null ? aim : target != null && turn == 0 ? Targets.center(target) : Targets.aimPoint(owner, range);
                if (to.distanceToSqr(start) < 0.36) to = start.add(owner.getLookAngle()); // 近すぎる相手には視線の向きで
                dir = solve(start, to);
            }
            if (spread > 0) dir = scatter(dir, spread);
            JutsuProjectile p = place(new JutsuProjectile(JutsuEntities.PROJECTILE.get(), level), start);
            p.spec = this;
            p.pierceLeft = pierce;
            p.bouncesLeft = bounce;
            p.target = target != null ? target : turn > 0 ? Targets.inView(owner, Math.max(seekRange, range * 0.6), 14) : null;
            p.entityData.set(GHOST, ghost);
            p.physics(gravity, drag);
            p.setVelocity(dir.scale(speed));
            level.addFreshEntity(p);
            return p;
        }

        /** 重力と抵抗を見込んで、to を通る撃ち出しの向きを求める */
        private Vec3 solve(Vec3 start, Vec3 to) {
            Vec3 flat = to.subtract(start);
            Vec3 dir = flat.normalize();
            if (gravity == 0) return dir;
            double dist = flat.horizontalDistance();
            if (dist < 0.5) return dir;
            double aimY = to.y;
            for (int i = 0; i < 6; i++) {
                Vec3 d = new Vec3(flat.x, aimY - start.y, flat.z).normalize();
                Vec3 v = d.scale(speed);
                double gone = 0, y = start.y;
                for (int t = 0; t < 100 && gone < dist; t++) {
                    double h = v.horizontalDistance();
                    if (h < 0.02) break;
                    double k = Math.min(1, (dist - gone) / h);
                    gone += h * k;
                    y += v.y * k;
                    v = v.scale(drag).subtract(0, gravity, 0);
                }
                double miss = to.y - y;
                dir = d;
                if (Math.abs(miss) < 0.03) break;
                aimY += miss * 0.9;
                // 届かない距離は45度で打ち止め
                if (aimY - start.y > dist) return new Vec3(flat.x, dist, flat.z).normalize();
            }
            return dir;
        }

        private Vec3 scatter(Vec3 dir, float degrees) {
            double a = level.random.nextDouble() * Math.PI * 2, r = Math.toRadians(degrees) * Math.sqrt(level.random.nextDouble());
            Vec3 u = dir.cross(Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            Vec3 w = u.cross(dir);
            return dir.scale(Math.cos(r)).add(u.scale(Math.sin(r) * Math.cos(a))).add(w.scale(Math.sin(r) * Math.sin(a))).normalize();
        }
    }
}
