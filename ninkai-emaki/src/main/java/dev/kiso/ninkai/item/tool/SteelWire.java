package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.NkDamage;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkItems;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 二点の間に張った鋼糸。駆け込んだ敵を切って足を止める。片端(この実体の場所)の結び目に触れると解ける */
public final class SteelWire extends Entity {
    public static final double MAX = 12;
    private static final EntityDataAccessor<Vector3f> SPAN = SynchedEntityData.defineId(SteelWire.class, EntityDataSerializers.VECTOR3);
    /** 弾かれて震え始めた時刻 */
    private static final EntityDataAccessor<Integer> TWANG = SynchedEntityData.defineId(SteelWire.class, EntityDataSerializers.INT);

    private Direction faceA = Direction.UP, faceB = Direction.UP;
    private int left = 6;
    @Nullable private UUID ownerId;

    public SteelWire(EntityType<? extends SteelWire> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public SteelWire(LivingEntity owner, WireAnchor a, WireAnchor b) {
        this(ToolEntities.WIRE.get(), owner.level());
        ownerId = owner.getUUID();
        faceA = a.face();
        faceB = b.face();
        setPos(a.pos());
        entityData.set(SPAN, b.pos().subtract(a.pos()).toVector3f());
        entityData.set(TWANG, 0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(SPAN, new Vector3f(1, 0, 0));
        b.define(TWANG, -1000);
    }

    /** もう片端までの差 */
    public Vec3 span() {
        return new Vec3(entityData.get(SPAN));
    }

    /** 弾かれてからの時間 */
    public float twang(float partial) {
        return tickCount + partial - shaken;
    }

    private int shaken = -1000;

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key == TWANG && level().isClientSide) shaken = tickCount;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (tickCount % 10 == 0 && (!held(position(), faceA) || !held(position().add(span()), faceB))) {
            untie(null);
            return;
        }
        LivingEntity owner = ownerId != null && level.getEntity(ownerId) instanceof LivingEntity l ? l : null;
        Vec3 a = position(), b = a.add(span());
        for (LivingEntity t : Targets.capsule(owner, level, a, b, 0.05)) {
            if (t == owner) continue;
            Vec3 at = nearest(a, b, Targets.center(t));
            Hit.Result r = Hit.by(owner).via(this).from(at).type(NkDamage.WEAPON).weapon(NkItems.KOUSEN.toStack()).every("kousen", 24).damage(5F).knockback(0).slash().hitstop(3)
                .sound("item.kousen_cut").apply(t);
            if (!r.landed()) continue;
            NkEffects.apply(t, NkEffects.BOUND, 24, owner);
            NkEffects.apply(t, NkEffects.BLEED, 80, owner);
            entityData.set(TWANG, level.getServer().getTickCount());
            NkSounds.play(level, at, "item.kousen_twang", 1F, 1F, 0.06F);
            Fx.at(level, "item/wire_cut", at).dir(span().normalize()).entity(t).send();
            // 糸に結んだ爆符は、糸が鳴れば火がつく
            for (PaperBomb p : level.getEntitiesOfClass(PaperBomb.class, new AABB(a, b).inflate(1.2))) p.light(4);
            if (--left <= 0) {
                NkSounds.play(level, at, "item.kousen_snap", 1F, 1F);
                discard();
                return;
            }
        }
    }

    private static Vec3 nearest(Vec3 a, Vec3 b, Vec3 p) {
        Vec3 d = b.subtract(a);
        double k = Math.clamp(p.subtract(a).dot(d) / Math.max(d.lengthSqr(), 1.0E-6), 0, 1);
        return a.add(d.scale(k));
    }

    private boolean held(Vec3 at, Direction face) {
        // 床に結んだ端は杭の分だけ浮いている(WireItem)ので、深めに探る
        BlockPos p = BlockPos.containing(at.subtract(Vec3.atLowerCornerOf(face.getNormal()).scale(face == Direction.UP ? 0.3 : 0.1)));
        return !level().isLoaded(p) || !level().getBlockState(p).getShape(level(), p).isEmpty();
    }

    private void untie(@Nullable Player by) {
        if (by == null) spawnAtLocation(NkItems.KOUSEN.get());
        else {
            if (!by.getInventory().add(NkItems.KOUSEN.toStack())) by.spawnAtLocation(NkItems.KOUSEN.get());
            by.displayClientMessage(Component.translatable("message.ninkai.kousen.untied"), true);
        }
        NkSounds.play(this, "item.kousen_tie", 0.8F, 1.3F);
        discard();
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public InteractionResult interact(Player p, InteractionHand hand) {
        if (!level().isClientSide) untie(p);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 64 * 64;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag t) {
        entityData.set(SPAN, new Vector3f(t.getFloat("X"), t.getFloat("Y"), t.getFloat("Z")));
        faceA = Direction.from3DDataValue(t.getByte("FaceA"));
        faceB = Direction.from3DDataValue(t.getByte("FaceB"));
        left = t.getInt("Left");
        if (t.hasUUID("Owner")) ownerId = t.getUUID("Owner");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag t) {
        Vector3f s = entityData.get(SPAN);
        t.putFloat("X", s.x);
        t.putFloat("Y", s.y);
        t.putFloat("Z", s.z);
        t.putByte("FaceA", (byte) faceA.get3DDataValue());
        t.putByte("FaceB", (byte) faceB.get3DDataValue());
        t.putInt("Left", left);
        if (ownerId != null) t.putUUID("Owner", ownerId);
    }
}
