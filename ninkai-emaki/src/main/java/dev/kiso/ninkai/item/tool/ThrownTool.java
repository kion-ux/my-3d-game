package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.fx.FxBound;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 投げたクナイ・手裏剣・千本。地形にも体にも、飛んできた角度のまま刺さって残り、拾える。
 * 体に刺さった分は相手の体の向きに付いて回り、倒れれば足元へ落ちる。
 */
public final class ThrownTool extends AbstractArrow implements FxBound {
    /** 種類ごとの性質 */
    public enum Kind {
        KUNAI(5F, 2.3F, 0.045F, 0.30), SHURIKEN(3.5F, 2.0F, 0.03F, 0.16), SENBON(1.5F, 2.8F, 0.025F, 0.05), BAKUFU_KUNAI(4F, 2.1F, 0.045F, 0.30);

        public final float damage, speed, gravity;
        final double knockback;

        Kind(float damage, float speed, float gravity, double knockback) {
            this.damage = damage;
            this.speed = speed;
            this.gravity = gravity;
            this.knockback = knockback;
        }

        public ItemStack stack() {
            return switch (this) {
                case KUNAI -> NkItems.KUNAI.toStack();
                case SHURIKEN -> NkItems.SHURIKEN.toStack();
                case SENBON -> NkItems.SENBON.toStack();
                case BAKUFU_KUNAI -> NkItems.BAKUFU_KUNAI.toStack();
            };
        }
    }

    private static final Kind[] KINDS = Kind.values();
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(ThrownTool.class, EntityDataSerializers.BYTE);
    /** 刺さっている相手の番号+1 */
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(ThrownTool.class, EntityDataSerializers.INT);
    /** 相手の体の向きを基準にした刺さった場所と向き */
    private static final EntityDataAccessor<Vector3f> OFFSET = SynchedEntityData.defineId(ThrownTool.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> TOWARD = SynchedEntityData.defineId(ThrownTool.class, EntityDataSerializers.VECTOR3);
    /** 爆符の残り時間。火がついていなければ -1 */
    private static final EntityDataAccessor<Integer> FUSE = SynchedEntityData.defineId(ThrownTool.class, EntityDataSerializers.INT);

    public static final int KUNAI_FUSE = 26;
    private static final int BODY_LIFE = 20 * 30, GROUND_LIFE = 20 * 150, MAX_IN_BODY = 9;
    /** 千本が足を止めるまでの本数と、数え直すまでの時間 */
    private static final String NEEDLES = "ninkai_senbon", NEEDLES_AT = "ninkai_senbon_at";

    private int stuckTicks;
    private boolean glanced;

    public ThrownTool(EntityType<? extends ThrownTool> type, Level level) {
        super(type, level);
    }

    public ThrownTool(LivingEntity owner, Kind kind, Vec3 from, Vec3 velocity, boolean retrievable) {
        super(ToolEntities.THROWN.get(), owner, owner.level(), kind.stack(), null);
        entityData.set(KIND, (byte) kind.ordinal());
        setPos(from);
        setDeltaMovement(velocity);
        hasImpulse = true;
        setYRot(Throwing.yaw(velocity));
        setXRot(Throwing.pitch(velocity));
        yRotO = getYRot();
        xRotO = getXRot();
        pickup = kind == Kind.BAKUFU_KUNAI ? Pickup.DISALLOWED : retrievable ? Pickup.ALLOWED : Pickup.CREATIVE_ONLY;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(KIND, (byte) 0);
        b.define(HOST, 0);
        b.define(OFFSET, new Vector3f());
        b.define(TOWARD, new Vector3f(0, 0, 1));
        b.define(FUSE, -1);
    }

    /** 発射装置から出る時 */
    void load(Kind kind, Vec3 at) {
        entityData.set(KIND, (byte) kind.ordinal());
        setPickupItemStack(kind.stack());
        setPos(at);
    }

    public Kind kind() {
        return KINDS[Mth.clamp(entityData.get(KIND), 0, KINDS.length - 1)];
    }

    public int fuse() {
        return entityData.get(FUSE);
    }

    /** 地面か体に刺さって止まっている */
    public boolean stuck() {
        return inGround || entityData.get(HOST) != 0;
    }

    public boolean inBlock() {
        return inGround;
    }

    /** 刺さっている相手。クライアントで見えていなければ null */
    @Nullable
    public Entity host() {
        int id = entityData.get(HOST) - 1;
        return id < 0 ? null : level().getEntity(id);
    }

    @Override
    public ResourceLocation fxKind() {
        return NkId.of("item/thrown");
    }

    // ------------------------------------------------------------ 体に刺さっている間

    /** 体の向き yaw(度)の相手 at に刺さった忍具の位置 */
    public Vec3 hostedPos(Vec3 at, float yaw) {
        return at.add(rotate(entityData.get(OFFSET), yaw));
    }

    public Vec3 hostedDir(float yaw) {
        return rotate(entityData.get(TOWARD), yaw);
    }

    private static Vec3 rotate(Vector3f v, float yaw) {
        return new Vec3(v.x, v.y, v.z).yRot(-yaw * Mth.DEG_TO_RAD);
    }

    public static float bodyYaw(Entity e) {
        return e instanceof LivingEntity l ? l.yBodyRot : e.getYRot();
    }

    private void embed(LivingEntity host, Vec3 hit, Vec3 dir) {
        float yaw = bodyYaw(host);
        // 当たり判定の箱の角ではなく、体の芯へ寄せて刺す
        Vec3 core = new Vec3(host.getX(), hit.y, host.getZ());
        double keep = host.getBbWidth() * 0.30;
        Vec3 out = hit.subtract(core);
        Vec3 at = core.add(out.length() > keep ? out.normalize().scale(keep) : out);
        Vec3 local = at.subtract(host.position()).yRot(yaw * Mth.DEG_TO_RAD), d = dir.yRot(yaw * Mth.DEG_TO_RAD);
        entityData.set(OFFSET, local.toVector3f());
        entityData.set(TOWARD, d.toVector3f());
        entityData.set(HOST, host.getId() + 1);
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        stuckTicks = 0;
        hosted(host);
    }

    private void hosted(Entity host) {
        float yaw = bodyYaw(host);
        Vec3 d = hostedDir(yaw);
        setPos(hostedPos(host.position(), yaw));
        setYRot(Throwing.yaw(d));
        setXRot(Throwing.pitch(d));
    }

    @Override
    public void tick() {
        if (!level().isClientSide && fuse() >= 0) {
            int f = fuse() - 1;
            entityData.set(FUSE, f);
            if (f <= 0) {
                PaperBomb.explode((ServerLevel) level(), getOwner() instanceof LivingEntity l ? l : null, this, position().subtract(heading().scale(0.4)), 1F);
                discard();
                return;
            }
        }
        if (entityData.get(HOST) == 0) {
            super.tick();
            if (inGround && !level().isClientSide && ++stuckTicks > GROUND_LIFE) discard();
            return;
        }
        baseTick();
        Entity host = host();
        if (host != null && host.isAlive()) {
            hosted(host);
            if (level().isClientSide || ++stuckTicks < BODY_LIFE) return;
        }
        if (!level().isClientSide) drop();
    }

    /** 刺さっていた相手が居なくなった */
    private void drop() {
        if (pickup == Pickup.ALLOWED) spawnAtLocation(kind().stack());
        discard();
    }

    public Vec3 heading() {
        return Vec3.directionFromRotation(-getXRot(), -getYRot());
    }

    @Override
    protected void tickDespawn() {}

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (entityData.get(HOST) == 0) super.lerpTo(x, y, z, yRot, xRot, steps);
    }

    // ------------------------------------------------------------ 当たり

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && target instanceof LivingEntity && (level().isClientSide || Allies.canHarm(getOwner(), target));
    }

    @Override
    protected void onHitEntity(EntityHitResult r) {
        if (!(level() instanceof ServerLevel level) || !(r.getEntity() instanceof LivingEntity target)) return;
        Kind kind = kind();
        Vec3 v = getDeltaMovement(), dir = v.lengthSqr() < 1.0E-6 ? heading() : v.normalize();
        Vec3 at = target.getBoundingBox().inflate(0.05).clip(position(), position().add(v.scale(1.2))).orElse(r.getLocation());
        LivingEntity owner = getOwner() instanceof LivingEntity l ? l : null;
        float fall = (float) Mth.clamp(v.length() / kind.speed, 0.45, 1.1);
        Hit hit = Hit.by(owner).via(this).from(at.subtract(dir)).type(NkDamage.WEAPON).weapon(kind.stack()).damage(kind.damage * fall).dir(dir).knockback(kind.knockback)
            .hitstop(kind == Kind.SENBON ? 0 : kind == Kind.SHURIKEN ? 1 : 2).sound(kind == Kind.SENBON ? "item.needle_hit" : "item.blade_hit");
        if (kind != Kind.SENBON) hit.slash();
        Hit.Result result = hit.apply(target);
        if (!result.landed()) {
            glance(level, at, dir);
            return;
        }
        if (kind == Kind.SENBON) needle(target, owner);
        Fx.at(level, "item/pierce", at).dir(dir).entity(target).scale(kind == Kind.SENBON ? 0.5F : 1F).send();
        if (kind == Kind.BAKUFU_KUNAI) entityData.set(FUSE, KUNAI_FUSE);
        if (!target.isAlive() || crowded(target)) {
            if (kind == Kind.BAKUFU_KUNAI) glance(level, at, dir);
            else drop();
            return;
        }
        embed(target, at, dir);
    }

    private boolean crowded(LivingEntity target) {
        return level().getEntitiesOfClass(ThrownTool.class, target.getBoundingBox().inflate(1), t -> t != this && t.host() == target).size() >= MAX_IN_BODY;
    }

    /** 三本刺されば足が止まる */
    private static void needle(LivingEntity target, @Nullable LivingEntity owner) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false, true), owner);
        CompoundTag t = target.getPersistentData();
        long now = target.level().getGameTime();
        int n = now - t.getLong(NEEDLES_AT) > 120 ? 1 : t.getInt(NEEDLES) + 1;
        if (n >= 3) {
            NkEffects.apply(target, NkEffects.BOUND, 30, owner);
            NkSounds.play(target, "item.needle_bind", 0.9F, 1F);
            Fx.on(target, "item/needle_bind").send();
            n = 0;
        }
        t.putInt(NEEDLES, n);
        t.putLong(NEEDLES_AT, now);
    }

    /** 弾かれた: 回りながら落ち、地面に転がる */
    private void glance(ServerLevel level, Vec3 at, Vec3 dir) {
        if (!glanced) {
            glanced = true;
            Fx.at(level, "item/spark", at).dir(dir.reverse()).send();
            NkSounds.play(level, at, "item.clink", 0.9F, 1F, 0.1F);
        }
        setDeltaMovement(dir.multiply(-0.22, 0, -0.22).add((random.nextDouble() - 0.5) * 0.15, 0.24, (random.nextDouble() - 0.5) * 0.15));
        hasImpulse = true;
        hurtMarked = true;
    }

    @Override
    protected void onHitBlock(BlockHitResult r) {
        Vec3 v = getDeltaMovement(), dir = v.lengthSqr() < 1.0E-6 ? heading() : v.normalize();
        super.onHitBlock(r);
        if (!(level() instanceof ServerLevel level)) return;
        stuckTicks = 0;
        Direction face = r.getDirection();
        Fx.at(level, "item/stick", r.getLocation()).dir(Vec3.atLowerCornerOf(face.getNormal())).scale(kind() == Kind.SENBON ? 0.5F : 1F).send();
        NkSounds.play(level, r.getLocation(), kind() == Kind.SENBON ? "item.needle_stick" : "item.stick", 0.9F, 1F, 0.08F);
        if (kind() == Kind.BAKUFU_KUNAI && fuse() < 0) {
            entityData.set(FUSE, KUNAI_FUSE);
            NkSounds.play(level, position(), "item.bakufu_fuse", 1F, 1.15F);
        }
        // 浅い角度で当たっても、刃先は面へ沈む向きに
        double into = -dir.dot(Vec3.atLowerCornerOf(face.getNormal()));
        if (into < 0.35) {
            Vec3 d = dir.add(Vec3.atLowerCornerOf(face.getNormal()).scale(-(0.35 - into) - 0.15)).normalize();
            setYRot(Throwing.yaw(d));
            setXRot(Throwing.pitch(d));
            yRotO = getYRot();
            xRotO = getXRot();
        }
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.EMPTY;
    }

    @Override
    protected double getDefaultGravity() {
        return kind().gravity;
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return NkItems.KUNAI.toStack();
    }

    @Override
    protected boolean tryPickup(net.minecraft.world.entity.player.Player player) {
        if (!super.tryPickup(player)) return false;
        if (!level().isClientSide) NkSounds.play(level(), position(), "item.pickup", 0.7F, 1F, 0.1F);
        return true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putByte("Kind", (byte) kind().ordinal());
        t.putInt("Fuse", fuse());
        // 相手の番号は保存できない。読み直した時は地面へ落とす
        t.putBoolean("InBody", entityData.get(HOST) != 0);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        entityData.set(KIND, t.getByte("Kind"));
        entityData.set(FUSE, t.contains("Fuse") ? t.getInt("Fuse") : -1);
        if (t.getBoolean("InBody")) setNoGravity(false);
    }
}
