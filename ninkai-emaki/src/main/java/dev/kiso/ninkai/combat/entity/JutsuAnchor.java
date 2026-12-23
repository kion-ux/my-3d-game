package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.jutsu.JutsuContext;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 動かない目印。貼った札・打った標・封印式・設置罠など。相手に貼り付けることもできる。
 *
 * <pre>{@code
 * JutsuAnchor.make(ctx, "fuuin/bakufu/tag").life(100).facing(normal).trigger(1.6, 10, (a, t) -> explode(a)).place(pos);
 * JutsuAnchor.make(ctx, "fuuin/bakufu/tag").life(40).onEnd(a -> explode(a)).stick(target);
 * }</pre>
 */
public final class JutsuAnchor extends JutsuEntity {
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(JutsuAnchor.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HOST_Y = SynchedEntityData.defineId(JutsuAnchor.class, EntityDataSerializers.FLOAT);

    private Builder spec;

    JutsuAnchor(EntityType<?> type, Level level) {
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
        b.define(HOST, 0);
        b.define(HOST_Y, 0.5F);
    }

    /** 貼り付いている相手（両サイド）。無ければ null */
    @Nullable
    public Entity host() {
        int id = entityData.get(HOST) - 1;
        return id < 0 ? null : level().getEntity(id);
    }

    /** 描画用の位置 */
    public Vec3 at(float partial) {
        Entity h = host();
        return h == null ? getPosition(partial) : h.getPosition(partial).add(0, h.getBbHeight() * entityData.get(HOST_Y), 0);
    }

    @Override
    protected void serverTick() {
        if (spec == null) {
            discard();
            return;
        }
        if (entityData.get(HOST) > 0) {
            Entity h = host();
            if (h == null || !h.isAlive()) {
                entityData.set(HOST, 0); // 相手が倒れたらその場に残る
            } else {
                setPos(h.getX(), h.getY() + h.getBbHeight() * entityData.get(HOST_Y), h.getZ());
            }
        }
        if (spec.onTick != null) spec.onTick.accept(this);
        if (isRemoved() || spec.onTrigger == null || age < spec.arm || age % 2 != 0) return;
        List<LivingEntity> near = Targets.sphere(getOwner(), level(), position(), spec.radius);
        if (!near.isEmpty()) spec.onTrigger.accept(this, near.get(0));
    }

    @Override
    protected void onLifeEnd() {
        if (spec != null && spec.onEnd != null) spec.onEnd.accept(this);
        super.onLifeEnd();
    }

    @Override
    protected void clientTick() {
        Entity h = host();
        if (h != null) setPos(h.getX(), h.getY() + h.getBbHeight() * entityData.get(HOST_Y), h.getZ());
    }

    public static final class Builder extends JutsuEntity.Builder<Builder, JutsuAnchor> {
        private double radius = 1.5;
        private int arm = 10;
        private float yRot, xRot, height = 0.6F;
        @Nullable private Consumer<JutsuAnchor> onTick, onEnd;
        @Nullable private BiConsumer<JutsuAnchor, LivingEntity> onTrigger;

        Builder(@Nullable JutsuContext ctx, LivingEntity owner, String kind) {
            super(ctx, owner, kind);
        }

        /** 貼った面の法線。見た目は getYRot / getXRot で読める */
        public Builder facing(Vec3 normal) {
            this.yRot = (float) (Mth.atan2(-normal.x, normal.z) * Mth.RAD_TO_DEG);
            this.xRot = (float) (-Mth.atan2(normal.y, normal.horizontalDistance()) * Mth.RAD_TO_DEG);
            return this;
        }

        public Builder onTick(Consumer<JutsuAnchor> f) { this.onTick = f; return this; }
        /** 寿命が来た時（discard で消した時は呼ばれない） */
        public Builder onEnd(Consumer<JutsuAnchor> f) { this.onEnd = f; return this; }

        /** 敵が近づいたら呼ぶ。armTicks は設置してから反応し始めるまで */
        public Builder trigger(double radius, int armTicks, BiConsumer<JutsuAnchor, LivingEntity> f) {
            this.radius = radius;
            this.arm = armTicks;
            this.onTrigger = f;
            return this;
        }

        public JutsuAnchor place(Vec3 pos) {
            JutsuAnchor a = new JutsuAnchor(JutsuEntities.ANCHOR.get(), level);
            a.setYRot(yRot);
            a.setXRot(xRot);
            place(a, pos);
            a.spec = this;
            level.addFreshEntity(a);
            return a;
        }

        /** 相手に貼り付ける。heightRatio は体のどの高さか（0=足 1=頭頂） */
        public JutsuAnchor stick(Entity host, float heightRatio) {
            this.height = heightRatio;
            JutsuAnchor a = place(host.position().add(0, host.getBbHeight() * height, 0));
            a.entityData.set(HOST, host.getId() + 1);
            a.entityData.set(HOST_Y, height);
            return a;
        }

        public JutsuAnchor stick(Entity host) {
            return stick(host, 0.6F);
        }
    }
}
