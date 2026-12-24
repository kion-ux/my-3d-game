package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 鉤縄の鉤。飛んで、掛かって、帰ってくる。ぶら下がる動きは持ち主のクライアントが計算する({@code client.item.tool.GrappleSwing})。
 */
public final class GrappleHook extends Entity {
    public enum State { FLYING, HOOKED, PULLING, RETURNING }

    public static final double RANGE = 30;
    private static final State[] STATES = State.values();
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(GrappleHook.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(GrappleHook.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> OFFHAND = SynchedEntityData.defineId(GrappleHook.class, EntityDataSerializers.BOOLEAN);
    /** 持ち主 → 出している鉤。実体の等しさは番号だけで決まり、一人用では両側の同じ人が同じ鍵になるので、側ごとに分ける */
    private static final Map<LivingEntity, GrappleHook> SERVER = java.util.Collections.synchronizedMap(new WeakHashMap<>()), CLIENT = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private static Map<LivingEntity, GrappleHook> out(LivingEntity who) {
        return who.level().isClientSide ? CLIENT : SERVER;
    }

    @Nullable private LivingEntity owner;
    @Nullable private LivingEntity caught;
    @Nullable private BlockPos on;
    private int age, pulling;

    public GrappleHook(EntityType<? extends GrappleHook> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public GrappleHook(LivingEntity owner, Vec3 from, Vec3 velocity, boolean offhand) {
        this(ToolEntities.GRAPPLE.get(), owner.level());
        this.owner = owner;
        entityData.set(OWNER, owner.getId());
        entityData.set(OFFHAND, offhand);
        setPos(from);
        setDeltaMovement(velocity);
        turn(velocity);
        out(owner).put(owner, this);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(OWNER, -1);
        b.define(STATE, (byte) 0);
        b.define(OFFHAND, false);
    }

    /** 出している鉤。無ければ null */
    @Nullable
    public static GrappleHook of(LivingEntity who) {
        GrappleHook h = out(who).get(who);
        return h == null || h.isRemoved() || h.level() != who.level() ? null : h;
    }

    public State state() { return STATES[Math.floorMod(entityData.get(STATE), STATES.length)]; }
    public boolean offhand() { return entityData.get(OFFHAND); }

    @Nullable
    public LivingEntity owner() {
        if (owner == null && level().getEntity(entityData.get(OWNER)) instanceof LivingEntity l) {
            owner = l;
            out(l).put(l, this);
        }
        return owner;
    }

    private void turn(Vec3 dir) {
        setYRot(Throwing.yaw(dir));
        setXRot(Throwing.pitch(dir));
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        LivingEntity who = owner();
        if (level().isClientSide) {
            if (state() == State.FLYING) {
                setPos(position().add(getDeltaMovement()));
                setDeltaMovement(getDeltaMovement().add(0, -0.02, 0));
            }
            return;
        }
        ServerLevel level = (ServerLevel) level();
        if (who == null || !who.isAlive() || who.level() != level || !holds(who)) {
            discard();
            return;
        }
        double far = position().distanceTo(who.getEyePosition());
        switch (state()) {
            case FLYING -> fly(level, who, far);
            case HOOKED -> {
                Mobility.noFall(who, 5);
                who.fallDistance = 0;
                if (far > RANGE + 8 || on != null && level.getBlockState(on).getCollisionShape(level, on).isEmpty()) recall();
            }
            case PULLING -> pull(level, who);
            case RETURNING -> {
                Vec3 to = Targets.center(who).subtract(position());
                if (to.length() < 1.6 || age > 100) {
                    discard();
                    return;
                }
                setPos(position().add(to.normalize().scale(Math.min(to.length(), 2.2))));
            }
        }
    }

    private boolean holds(LivingEntity who) {
        return who.getMainHandItem().is(NkItems.KAGINAWA.get()) || who.getOffhandItem().is(NkItems.KAGINAWA.get());
    }

    private void fly(ServerLevel level, LivingEntity who, double far) {
        if (far > RANGE || age > 30) {
            recall();
            return;
        }
        Vec3 v = getDeltaMovement(), from = position(), to = from.add(v);
        BlockHitResult b = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 end = b.getType() == HitResult.Type.MISS ? to : b.getLocation();
        for (LivingEntity t : Targets.capsule(who, level, from, end, 0.35)) {
            Hit.Result r = Hit.by(who).via(this).from(from).type(NkDamage.WEAPON).weapon(NkItems.KAGINAWA.toStack()).damage(2F).knockback(0).hitstop(1).sound("item.grapple_bite").apply(t);
            if (!r.landed() || !Allies.canHarm(who, t)) {
                recall();
                return;
            }
            caught = t;
            pulling = 0;
            setPos(Targets.center(t));
            state(State.PULLING);
            return;
        }
        if (b.getType() != HitResult.Type.MISS) {
            on = b.getBlockPos();
            setPos(end);
            setDeltaMovement(Vec3.ZERO);
            state(State.HOOKED);
            NkSounds.play(level, end, "item.grapple_bite", 1F, 1F, 0.05F);
            Fx.at(level, "item/stick", end).dir(Vec3.atLowerCornerOf(b.getDirection().getNormal())).scale(1.4F).send();
            return;
        }
        setPos(to);
        setDeltaMovement(v.add(0, -0.02, 0));
        turn(v);
    }

    /** 掛けた相手を手元へ。重い相手なら、自分の方が引かれる */
    private void pull(ServerLevel level, LivingEntity who) {
        if (caught == null || !caught.isAlive() || ++pulling > 26) {
            recall();
            return;
        }
        Vec3 to = who.position().add(who.getLookAngle().multiply(1, 0, 1).normalize().scale(1.4)).subtract(caught.position());
        double d = to.horizontalDistance();
        boolean heavy = caught.getBbWidth() * caught.getBbHeight() > 3.4;
        if (pulling % 2 == 1) {
            double k = Math.min(1.25, 0.35 + d * 0.13);
            if (heavy) Mobility.launch(who, caught.position().subtract(who.position()).normalize().scale(k).add(0, 0.12, 0), 6);
            if (!heavy) {
                caught.setDeltaMovement(to.multiply(1, 0, 1).normalize().scale(k).add(0, pulling < 6 ? 0.24 : 0.02, 0));
                caught.hurtMarked = true;
            }
        }
        setPos(Targets.center(caught));
        if (d < 1.8 || heavy && who.distanceTo(caught) < 3) recall();
    }

    /** 縄を手繰って戻す */
    public void recall() {
        if (state() == State.RETURNING) return;
        caught = null;
        on = null;
        age = 0;
        state(State.RETURNING);
        NkSounds.play(this, "item.grapple_return", 0.8F, 1F);
    }

    private void state(State s) {
        entityData.set(STATE, (byte) s.ordinal());
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (owner != null) out(owner).remove(owner, this);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 96 * 96;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {}

    @Override
    public boolean isPickable() {
        return false;
    }

    /** 引っ掛かった所（クライアントの計算用） */
    public Vec3 hold() {
        return position();
    }
}
