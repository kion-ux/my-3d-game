package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 撒いた撒菱。踏むたびに一つずつ減り、素手で拾い集められる */
public final class Caltrops extends Entity {
    public static final int SPIKES = 9;
    private static final int LIFE = 20 * 60 * 6;
    private static final EntityDataAccessor<Integer> LEFT = SynchedEntityData.defineId(Caltrops.class, EntityDataSerializers.INT);
    /** 撒いた直後の飛び散りを全員で揃える種 */
    private static final EntityDataAccessor<Integer> SEED = SynchedEntityData.defineId(Caltrops.class, EntityDataSerializers.INT);

    @Nullable private UUID ownerId;
    private int age;

    public Caltrops(EntityType<? extends Caltrops> type, Level level) {
        super(type, level);
        setNoGravity(false);
    }

    public Caltrops(LivingEntity owner, Vec3 at, Vec3 velocity) {
        this(ToolEntities.CALTROPS.get(), owner.level());
        ownerId = owner.getUUID();
        setPos(at);
        setDeltaMovement(velocity);
        entityData.set(SEED, random.nextInt());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(LEFT, SPIKES);
        b.define(SEED, 0);
    }

    public int left() { return entityData.get(LEFT); }
    public int seed() { return entityData.get(SEED); }

    @Nullable
    private LivingEntity owner() {
        return ownerId != null && level() instanceof ServerLevel s && s.getEntity(ownerId) instanceof LivingEntity l ? l : null;
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        if (!onGround()) {
            setDeltaMovement(getDeltaMovement().add(0, -0.05, 0));
            boolean before = onGround();
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().multiply(0.94, 0.98, 0.94));
            if (!before && onGround()) {
                setDeltaMovement(Vec3.ZERO);
                if (!level().isClientSide) NkSounds.play(this, "item.makibishi_land", 0.9F, 1F);
            }
        } else if (age % 10 == 0) {
            move(MoverType.SELF, new Vec3(0, -0.08, 0)); // 足場が壊れたら落ちる
        }
        if (!(level() instanceof ServerLevel level) || !onGround()) return;
        if (age > LIFE) {
            discard();
            return;
        }
        if (age % 3 != 0) return;
        LivingEntity owner = owner();
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox())) {
            // 踏むのは足の着いている者だけ。立ち止まっていれば刺さらない
            if (!t.onGround() || t == owner || !Allies.canHarm(owner, t) || t.getKnownMovement().horizontalDistanceSqr() < 4.0E-4 && !(t instanceof net.minecraft.world.entity.Mob m && !m.getNavigation().isDone())) continue;
            Hit.Result r = Hit.by(owner).via(this).from(t.position()).type(NkDamage.WEAPON).weapon(NkItems.MAKIBISHI.toStack()).every("makibishi", 16).damage(2.5F).knockback(0).hitstop(0)
                .hitstun(6).noCombo().sound("item.makibishi_step").apply(t);
            if (!r.landed()) continue;
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2, false, false, true), owner);
            Fx.at(level, "item/pierce", t.position().add(0, 0.12, 0)).dir(new Vec3(0, -1, 0)).entity(t).scale(0.6F).send();
            entityData.set(LEFT, left() - 1);
            if (left() <= 0) {
                discard();
                return;
            }
        }
    }

    @Override
    public boolean isPickable() {
        return onGround() || !level().isClientSide;
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (!p.getItemInHand(hand).isEmpty() && !p.getItemInHand(hand).is(NkItems.MAKIBISHI.get())) return InteractionResult.PASS;
        if (!level().isClientSide) {
            // 半分より多く残っていれば一袋ぶん戻る
            if (left() * 2 > SPIKES && !p.getInventory().add(NkItems.MAKIBISHI.toStack())) p.spawnAtLocation(NkItems.MAKIBISHI.get());
            NkSounds.play(this, "item.makibishi_land", 0.8F, 1.25F);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        entityData.set(LEFT, t.getInt("Left"));
        entityData.set(SEED, t.getInt("Seed"));
        age = t.getInt("Age");
        if (t.hasUUID("Owner")) ownerId = t.getUUID("Owner");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putInt("Left", left());
        t.putInt("Seed", seed());
        t.putInt("Age", age);
        if (ownerId != null) t.putUUID("Owner", ownerId);
    }

    @Override
    public ItemStack getPickResult() {
        return NkItems.MAKIBISHI.toStack();
    }
}
