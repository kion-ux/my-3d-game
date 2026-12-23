package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.fx.FxBound;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.util.NkId;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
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
 * 爆符。ひらりと飛んで、最初に触れた面か相手に貼り付く。貼れば縁から燃え、燃え尽きると爆ぜる。
 * 伏せ札は、敵が踏み込むまで火がつかない。近くの爆発には誘われて爆ぜる。
 */
public final class PaperBomb extends Entity implements FxBound {
    public static final int FUSE_TICKS = 44;
    /** 飛んでいる/面に貼った/体に貼った */
    private static final EntityDataAccessor<Direction> FACE = SynchedEntityData.defineId(PaperBomb.class, EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Boolean> STUCK = SynchedEntityData.defineId(PaperBomb.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> HOST = SynchedEntityData.defineId(PaperBomb.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> OFFSET = SynchedEntityData.defineId(PaperBomb.class, EntityDataSerializers.VECTOR3);
    /** 残り時間。伏せ札は -1 */
    private static final EntityDataAccessor<Integer> FUSE = SynchedEntityData.defineId(PaperBomb.class, EntityDataSerializers.INT);
    /** 面の中での傾き(度) */
    private static final EntityDataAccessor<Float> ROLL = SynchedEntityData.defineId(PaperBomb.class, EntityDataSerializers.FLOAT);

    @Nullable private LivingEntity owner;
    @Nullable private UUID ownerId;
    private boolean trap;
    private int settled;

    public PaperBomb(EntityType<? extends PaperBomb> type, Level level) {
        super(type, level);
    }

    private PaperBomb(@Nullable LivingEntity owner, Level level, boolean trap) {
        this(ToolEntities.PAPER_BOMB.get(), level);
        this.owner = owner;
        this.ownerId = owner == null ? null : owner.getUUID();
        this.trap = trap;
        entityData.set(ROLL, (level.random.nextFloat() - 0.5F) * 24F);
    }

    /** 面に貼る */
    public static PaperBomb place(@Nullable LivingEntity owner, Level level, Vec3 at, Direction face, boolean trap) {
        PaperBomb b = new PaperBomb(owner, level, trap);
        b.stick(at, face);
        level.addFreshEntity(b);
        return b;
    }

    /** 相手の体に貼る */
    public static PaperBomb slap(@Nullable LivingEntity owner, LivingEntity host, Vec3 from) {
        PaperBomb b = new PaperBomb(owner, host.level(), false);
        b.attach(host, from);
        host.level().addFreshEntity(b);
        return b;
    }

    /** 札を飛ばす */
    public static PaperBomb fling(LivingEntity owner, Vec3 from, Vec3 velocity) {
        PaperBomb b = new PaperBomb(owner, owner.level(), false);
        b.setPos(from);
        b.setDeltaMovement(velocity);
        b.setYRot(Throwing.yaw(velocity));
        owner.level().addFreshEntity(b);
        return b;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(FACE, Direction.UP);
        b.define(STUCK, false);
        b.define(HOST, 0);
        b.define(OFFSET, new Vector3f());
        b.define(FUSE, -1);
        b.define(ROLL, 0F);
    }

    public Direction face() { return entityData.get(FACE); }
    public boolean stuck() { return entityData.get(STUCK); }
    public float roll() { return entityData.get(ROLL); }
    public int fuse() { return entityData.get(FUSE); }
    public boolean hosted() { return entityData.get(HOST) != 0; }

    /** 燃え具合 0..1 */
    public float burnt(float partial) {
        int f = fuse();
        return f < 0 ? 0F : Mth.clamp((FUSE_TICKS - f + partial) / FUSE_TICKS, 0F, 1F);
    }

    /** 札の表が向く方向 */
    public Vec3 normal(float partial) {
        Entity h = host();
        if (h != null) return hostNormal(h, ThrownTool.bodyYaw(h));
        return stuck() ? Vec3.atLowerCornerOf(face().getNormal()) : new Vec3(0, 1, 0);
    }

    private Vec3 hostNormal(Entity h, float yaw) {
        Vector3f o = entityData.get(OFFSET);
        Vec3 v = new Vec3(o.x, 0, o.z);
        return (v.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : v.normalize()).yRot(-yaw * Mth.DEG_TO_RAD);
    }

    public Vec3 hostedPos(Vec3 at, float yaw) {
        Vector3f o = entityData.get(OFFSET);
        return at.add(new Vec3(o.x, o.y, o.z).yRot(-yaw * Mth.DEG_TO_RAD));
    }

    @Nullable
    public Entity host() {
        int id = entityData.get(HOST) - 1;
        return id < 0 ? null : level().getEntity(id);
    }

    @Override
    public ResourceLocation fxKind() {
        return NkId.of("item/bakufu");
    }

    private void stick(Vec3 at, Direction face) {
        setPos(at.x + face.getStepX() * 0.02, at.y + face.getStepY() * 0.02, at.z + face.getStepZ() * 0.02);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(FACE, face);
        entityData.set(STUCK, true);
        if (face.getAxis().isVertical() && owner != null) entityData.set(ROLL, roll() + owner.getYRot());
        settle();
    }

    private void attach(LivingEntity host, Vec3 from) {
        Vec3 flat = from.subtract(host.position()).multiply(1, 0, 1);
        Vec3 out = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
        double y = Mth.clamp(from.y - host.getY(), host.getBbHeight() * 0.45, host.getBbHeight() * 0.75);
        Vec3 at = out.scale(host.getBbWidth() * 0.32 + 0.03).add(0, y, 0);
        entityData.set(OFFSET, at.yRot(ThrownTool.bodyYaw(host) * Mth.DEG_TO_RAD).toVector3f());
        entityData.set(HOST, host.getId() + 1);
        entityData.set(STUCK, true);
        setPos(host.position().add(at));
        setDeltaMovement(Vec3.ZERO);
        settle();
    }

    private void settle() {
        if (!trap) entityData.set(FUSE, FUSE_TICKS);
        if (!level().isClientSide) {
            NkSounds.play(level(), position(), "item.bakufu_stick", 0.9F, 1F, 0.06F);
            if (!trap) NkSounds.play(level(), position(), "item.bakufu_fuse", 1F, 1F);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!stuck()) {
            fly();
            return;
        }
        Entity host = host();
        if (hosted()) {
            if (host != null && host.isAlive()) setPos(hostedPos(host.position(), ThrownTool.bodyYaw(host)));
            else if (!level().isClientSide) entityData.set(HOST, 0); // 倒れた所で、そのまま燃え続ける
        }
        if (!(level() instanceof ServerLevel level)) return;
        settled++;
        if (!hosted() && settled % 5 == 0 && !supported()) light(6);
        if (fuse() < 0) {
            if (settled > 20 && settled % 2 == 0 && trespasser() != null) {
                NkSounds.play(level, position(), "item.bakufu_fuse", 1F, 1.5F);
                light(9);
            }
            return;
        }
        int f = fuse() - 1;
        entityData.set(FUSE, f);
        if (f <= 0) burst(level);
    }

    private boolean supported() {
        BlockPos p = BlockPos.containing(position().subtract(Vec3.atLowerCornerOf(face().getNormal()).scale(0.1)));
        return !level().getBlockState(p).getCollisionShape(level(), p).isEmpty();
    }

    @Nullable
    private LivingEntity trespasser() {
        return Targets.nearest(level(), position(), 1.9, t -> Allies.canHarm(ownerNow(), t) && t != ownerNow());
    }

    private void fly() {
        Vec3 v = getDeltaMovement(), from = position();
        // 紙なので、少し先で勢いを失ってひらひら落ちる
        double sway = Math.sin(tickCount * 0.7) * 0.012;
        Vec3 next = v.scale(0.965).add(sway, -0.028, sway * 0.6);
        Vec3 to = from.add(v);
        if (level() instanceof ServerLevel level) {
            BlockHitResult b = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            Vec3 end = b.getType() == HitResult.Type.MISS ? to : b.getLocation();
            for (LivingEntity t : Targets.capsule(ownerNow(), level, from, end, 0.25)) {
                attach(t, from);
                return;
            }
            if (b.getType() != HitResult.Type.MISS) {
                stick(b.getLocation(), b.getDirection());
                return;
            }
            if (tickCount > 200) {
                spawnAtLocation(NkItems.BAKUFU.get());
                discard();
                return;
            }
        }
        setPos(to);
        setDeltaMovement(next);
    }

    @Nullable
    private LivingEntity ownerNow() {
        if (owner == null && ownerId != null && level() instanceof ServerLevel s && s.getEntity(ownerId) instanceof LivingEntity l) owner = l;
        return owner;
    }

    /** 残り時間を ticks 以下にする */
    public void light(int ticks) {
        if (stuck() && (fuse() < 0 || fuse() > ticks)) entityData.set(FUSE, ticks);
    }

    private void burst(ServerLevel level) {
        Entity host = host();
        Vec3 at = position().add(normal(1F).scale(0.25));
        discard();
        explode(level, ownerNow(), this, at, 1F);
        if (host instanceof LivingEntity l && l.isAlive() && Allies.canHarm(ownerNow(), l)) {
            Hit.by(ownerNow()).via(this).from(at).type(NkDamage.WEAPON).weapon(NkItems.BAKUFU.toStack()).damage(3F).silent().noCombo().apply(l);
        }
    }

    /** 爆符の爆発。地形は直り、近くの爆符を誘う */
    public static void explode(ServerLevel level, @Nullable LivingEntity owner, Entity via, Vec3 at, float power) {
        Fx.at(level, "item/bakufu/burst", at).scale(power).send();
        NkSounds.play(level, at, "item.bakufu_burst", 1.6F, 1F, 0.05F);
        Terrain.by(level, owner).lasting(900).debris(22, 0.55F).lining(Terrain.SCORCHED).blast(at, 1.9 * power);
        double r = 3.6 * power;
        for (LivingEntity t : Targets.sphere(null, level, at, r)) {
            boolean self = t == owner;
            if (!self && !Allies.canHarm(owner, t) || !Targets.lineOfSight(level, at, t)) continue;
            double near = 1 - Mth.clamp(Targets.center(t).distanceTo(at) / r, 0, 1) * 0.6;
            Hit h = Hit.by(self ? null : owner).via(via).from(at).type(NkDamage.WEAPON).weapon(NkItems.BAKUFU.toStack()).heavy()
                .damage((float) (self ? 5 * near : 12 * near) * power).knockback(0.9 * near).launch(0.38 * near).fire(40);
            h.apply(t);
        }
        for (PaperBomb b : level.getEntitiesOfClass(PaperBomb.class, net.minecraft.world.phys.AABB.ofSize(at, 9, 9, 9), b -> b != via && b.isAlive())) {
            if (b.position().distanceTo(at) < 4.5) b.light(3 + level.random.nextInt(4));
        }
    }

    // ------------------------------------------------------------ 手で触れる

    @Override
    public boolean isPickable() {
        return stuck() && !hosted();
    }

    /** 火のついていない伏せ札は剥がして取り戻せる */
    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (fuse() >= 0 || hosted()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            if (!p.getInventory().add(NkItems.BAKUFU.toStack())) p.spawnAtLocation(NkItems.BAKUFU.get());
            NkSounds.play(this, "item.bakufu_stick", 0.8F, 1.3F);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && stuck()) light(2);
        return false;
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!hosted()) super.lerpTo(x, y, z, yRot, xRot, steps);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        entityData.set(FACE, Direction.from3DDataValue(t.getByte("Face")));
        entityData.set(STUCK, t.getBoolean("Stuck"));
        entityData.set(FUSE, t.getInt("Fuse"));
        entityData.set(ROLL, t.getFloat("Roll"));
        trap = t.getBoolean("Trap");
        if (t.hasUUID("Owner")) ownerId = t.getUUID("Owner");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        t.putByte("Face", (byte) face().get3DDataValue());
        t.putBoolean("Stuck", stuck());
        t.putInt("Fuse", fuse());
        t.putFloat("Roll", roll());
        t.putBoolean("Trap", trap);
        if (ownerId != null) t.putUUID("Owner", ownerId);
    }

    @Override
    public ItemStack getPickResult() {
        return NkItems.BAKUFU.toStack();
    }
}
