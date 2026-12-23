package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.fx.FxBound;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 大風車手裏剣。大きな弧を描いて出て、投げ手の所へ帰る。
 * 道筋は「出た所・向き・遠さ・経った時間」だけで決まるので、サーバーと見る側が同じ式で同じ場所を出し、ずれも引っかかりも無い。
 */
public final class Windmill extends Entity implements FxBound {
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(Windmill.class, EntityDataSerializers.VECTOR3);
    /** 狙った点までの向きと遠さ */
    private static final EntityDataAccessor<Vector3f> REACH = SynchedEntityData.defineId(Windmill.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(Windmill.class, EntityDataSerializers.INT);
    /** 壁に当たって引き返した時刻。まだなら -1 */
    private static final EntityDataAccessor<Integer> TURNED = SynchedEntityData.defineId(Windmill.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LEFT = SynchedEntityData.defineId(Windmill.class, EntityDataSerializers.BOOLEAN);

    @Nullable private LivingEntity owner;
    @Nullable private UUID ownerId;
    private ItemStack stack = ItemStack.EMPTY;
    private int age, hits;

    public Windmill(EntityType<? extends Windmill> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public Windmill(LivingEntity owner, ItemStack stack, Vec3 from, Vec3 to, boolean left) {
        this(ToolEntities.WINDMILL.get(), owner.level());
        this.owner = owner;
        this.ownerId = owner.getUUID();
        this.stack = stack;
        Vec3 reach = to.subtract(from);
        double d = Mth.clamp(reach.length(), 7, 22);
        entityData.set(FROM, from.toVector3f());
        entityData.set(REACH, reach.normalize().scale(d).toVector3f());
        entityData.set(OWNER, owner.getId());
        entityData.set(LEFT, left);
        setPos(from);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(FROM, new Vector3f());
        b.define(REACH, new Vector3f(0, 0, 8));
        b.define(OWNER, 0);
        b.define(TURNED, -1);
        b.define(LEFT, false);
    }

    @Override
    public ResourceLocation fxKind() {
        return NkId.of("item/windmill");
    }

    public float age(float partial) {
        return age + partial;
    }

    @Nullable
    private Entity owner() {
        return owner != null ? owner : level().getEntity(entityData.get(OWNER));
    }

    private int span() {
        return 16 + Math.round(entityData.get(REACH).length() * 0.95F);
    }

    /** 経過 t の場所。行きは弧の外側、帰りは反対側をふくらんで通る */
    public Vec3 path(float t) {
        Vector3f f = entityData.get(FROM), r = entityData.get(REACH);
        Vec3 from = new Vec3(f), reach = new Vec3(r), dir = reach.normalize();
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        double len = reach.length(), wide = len * 0.26 * (entityData.get(LEFT) ? -1 : 1), s = Mth.clamp(t / span(), 0, 1);
        Vec3 p = from.add(reach.scale(Math.sin(Math.PI * s))).add(side.scale(wide * Math.sin(2 * Math.PI * s))).add(0, Math.sin(Math.PI * s) * len * 0.05, 0);
        Entity o = owner();
        if (o != null && s > 0.5) {
            double k = (s - 0.5) * 2;
            p = p.add(home(o).subtract(from).scale(k * k * (3 - 2 * k)));
        }
        return p;
    }

    private static Vec3 home(Entity o) {
        return o.position().add(0, o.getBbHeight() * 0.62, 0);
    }

    /** 壁に弾かれた後の帰り道の長さ */
    private int back(Vec3 from) {
        Entity o = owner();
        return o == null ? 1 : 8 + (int) (from.distanceTo(home(o)) * 0.7);
    }

    private Vec3 at(int t) {
        int turned = entityData.get(TURNED);
        if (turned < 0 || t <= turned) return path(t);
        Vec3 from = path(turned);
        Entity o = owner();
        if (o == null) return from;
        double k = Mth.clamp((t - turned) / (double) back(from), 0, 1);
        return from.lerp(home(o), k * k * (3 - 2 * k)).add(0, Math.sin(Math.PI * k) * 1.4, 0);
    }

    private boolean done(int t) {
        int turned = entityData.get(TURNED);
        return turned < 0 ? t >= span() : t >= turned + back(path(turned));
    }

    @Override
    public void tick() {
        baseTick();
        age++;
        Vec3 from = position(), to = at(age);
        setDeltaMovement(to.subtract(from));
        setPos(to);
        if (!(level() instanceof ServerLevel level)) return;
        if (stack.isEmpty()) {
            discard();
            return;
        }
        if (!(owner() instanceof LivingEntity who) || !who.isAlive() || who.level() != level) {
            settle(level);
            return;
        }
        if (entityData.get(TURNED) < 0 && age < span() * 0.8) {
            BlockHitResult b = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (b.getType() != HitResult.Type.MISS) {
                entityData.set(TURNED, age);
                Fx.at(level, "item/spark", b.getLocation()).dir(Vec3.atLowerCornerOf(b.getDirection().getNormal())).scale(1.8F).send();
                NkSounds.play(level, b.getLocation(), "item.windmill_clang", 1F, 1F, 0.05F);
            }
        }
        for (LivingEntity t : Targets.capsule(who, level, from, to, 1.25)) {
            Hit.Result r = Hit.by(who).via(this).from(from).type(NkDamage.WEAPON).weapon(stack).every("oofuusha", 5).damage(5.5F).knockback(0.18).slash().hitstop(2)
                .effect(NkEffects.BLEED, 60).sound("item.windmill_cut").apply(t);
            if (r.landed()) {
                hits++;
                Fx.at(level, "item/pierce", Targets.center(t)).dir(to.subtract(from).normalize()).entity(t).scale(1.6F).send();
            }
        }
        if (age % 2 == 0) Terrain.by(level, who).clearPlants(to, 1.5);
        if (age % 5 == 1) NkSounds.play(level, to, "item.windmill_spin", 0.9F, 1F, 0.04F);
        if (done(age)) caught(level, who);
    }

    private void caught(ServerLevel level, LivingEntity who) {
        if (hits > 0 && who instanceof Player p) stack.hurtAndBreak(Math.min(hits, 4), level, p instanceof net.minecraft.server.level.ServerPlayer sp ? sp : null, i -> {});
        if (!stack.isEmpty()) {
            if (who.getMainHandItem().isEmpty()) who.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            else if (!(who instanceof Player p) || !p.getInventory().add(stack)) who.spawnAtLocation(stack);
        }
        NkAnim.play(who, "catch_big");
        NkSounds.play(who, "item.windmill_catch", 1F, 1F);
        Fx.on(who, "item/windmill_catch").send();
        stack = ItemStack.EMPTY;
        discard();
    }

    /** 投げ手がいない: その場に落ちる */
    private void settle(ServerLevel level) {
        if (!stack.isEmpty()) spawnAtLocation(stack);
        stack = ItemStack.EMPTY;
        discard();
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 128 * 128;
    }

    /** 位置は式で決まるので、送られてくる値には従わない */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        stack = ItemStack.parseOptional(registryAccess(), t.getCompound("Item"));
        if (t.hasUUID("Owner")) ownerId = t.getUUID("Owner");
        // 読み直した時は、もう投げ手が分からない。次のtickで落ちる
        entityData.set(OWNER, -1);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        if (!stack.isEmpty()) t.put("Item", stack.save(registryAccess()));
        if (ownerId != null) t.putUUID("Owner", ownerId);
    }

    @Override
    public ItemStack getPickResult() {
        return NkItems.OOFUUSHA.toStack();
    }
}
