package dev.kiso.ninkai.entity.yasha;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.clash.Beat;
import dev.kiso.ninkai.combat.clash.Clash;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.Quarter;
import dev.kiso.ninkai.entity.look.Dressed;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.ninja.NinjaData;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 七忍夜叉。七人とも同じ実体で、誰であるかは星（{@link Hoshi}）が決める。戦い方は {@link Shibai}、場の進行は {@link Kurai} が持つ。
 * 見せる側はここから配られる「場面・段・芸」とその始まりの時刻だけを見る。世界には保存されない。
 */
public final class Yasha extends PathfinderMob implements Dressed, Boss.Marker, Boss.Phased, ExchangeBrain.Body, Allies.Member {
    /** 場面 */
    public enum Scene {
        /** 果たし状が燃え、静けさが来る。姿はまだ無い */
        BURN,
        /** 登場 */
        ARRIVAL,
        /** 礼をして、待つ */
        BOW, FIGHT,
        /** 段の変わり目 */
        SHIFT,
        /** 負けを認めた別れ */
        FAREWELL,
        /** 勝って、または置いていかれて去る */
        LEAVE;

        static final Scene[] ALL = values();

        /** 打っても通らない場面 */
        public boolean closed() {
            return this != BOW && this != FIGHT;
        }
    }

    private static final EntityDataAccessor<Byte> STAR = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SCENE = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SCENE_AT = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> MOVE = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> MOVE_AT = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> MOVE_ARG = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.FLOAT);
    /** 1=長い登場 2=本気 4=稽古（平和な世界） */
    private static final EntityDataAccessor<Byte> FLAGS = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> FOE = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> HOME = SynchedEntityData.defineId(Yasha.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<NpcLook> LOOK = SynchedEntityData.defineId(Yasha.class, NpcLook.SERIALIZER);

    /** 一撃で減らせる体力の割合 */
    static final float CAP = 0.04F;
    /** 体力の器（1024）に入り切らない分。傷がこれで割られる */
    float tough = 1;

    @Nullable private Kurai kurai;
    @Nullable private Shibai shibai;

    public Yasha(EntityType<? extends Yasha> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 200).add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.MOVEMENT_SPEED, 0.22).add(Attributes.FOLLOW_RANGE, 64)
            .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.KNOCKBACK_RESISTANCE, 0.85).add(Attributes.FALL_DAMAGE_MULTIPLIER, 0).add(Attributes.SAFE_FALL_DISTANCE, 100);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STAR, (byte) 0).define(SCENE, (byte) 0).define(SCENE_AT, 0L).define(PHASE, (byte) 1).define(MOVE, (byte) 0).define(MOVE_AT, 0L).define(MOVE_ARG, 0F)
            .define(FLAGS, (byte) 0).define(FOE, -1).define(HOME, BlockPos.ZERO).define(LOOK, NpcLook.EMPTY);
    }

    /** 役に付ける。世界に足す前に一度だけ */
    void cast(Yakusha role, Kurai kurai) {
        this.kurai = kurai;
        entityData.set(STAR, (byte) role.star.ordinal());
        entityData.set(LOOK, role.look());
        entityData.set(HOME, BlockPos.containing(kurai.center.add(0, 0.1, 0)));
        setItemSlot(EquipmentSlot.MAINHAND, role.held());
        setDropChance(EquipmentSlot.MAINHAND, 0);
        shibai = role.enter(this);
    }

    // ------------------------------------------------------------ 読む（両サイド）

    public Hoshi star() {
        return Hoshi.at(entityData.get(STAR));
    }

    @Nullable
    public Yakusha role() {
        return Yakushas.of(star());
    }

    public Scene scene() {
        return Scene.ALL[entityData.get(SCENE)];
    }

    /** 今の場面に入ってからの tick */
    public long sceneAge() {
        return level().getGameTime() - entityData.get(SCENE_AT);
    }

    /** 1〜3 */
    public int phase() {
        return entityData.get(PHASE);
    }

    /** 今の芸。0 なら素 */
    public int move() {
        return entityData.get(MOVE);
    }

    public long moveAge() {
        return level().getGameTime() - entityData.get(MOVE_AT);
    }

    /** 芸を始めた時刻（世界の時計）。同じ芸を続けて始めた時の見分けにも使う */
    public long moveAt() {
        return entityData.get(MOVE_AT);
    }

    public float moveArg() {
        return entityData.get(MOVE_ARG);
    }

    public boolean fullArrival() {
        return (entityData.get(FLAGS) & 1) != 0;
    }

    /** 一度破った相手からの、二度目の果たし合い */
    public boolean serious() {
        return (entityData.get(FLAGS) & 2) != 0;
    }

    public boolean sparring() {
        return (entityData.get(FLAGS) & 4) != 0;
    }

    /** 今にらんでいる相手 */
    @Nullable
    public Entity foe() {
        int id = entityData.get(FOE);
        return id < 0 ? null : level().getEntity(id);
    }

    /** 場の中心 */
    public Vec3 home() {
        return Vec3.atBottomCenterOf(entityData.get(HOME));
    }

    @Override
    public NpcLook npcLook() {
        return entityData.get(LOOK);
    }

    @Override
    public boolean isAggressive() {
        return scene() == Scene.FIGHT || super.isAggressive();
    }

    // ------------------------------------------------------------ 書く（サーバー）

    void flags(boolean full, boolean serious, boolean sparring) {
        entityData.set(FLAGS, (byte) ((full ? 1 : 0) | (serious ? 2 : 0) | (sparring ? 4 : 0)));
    }

    void scene(Scene s) {
        entityData.set(SCENE_AT, level().getGameTime() + 1);
        entityData.set(SCENE, (byte) s.ordinal());
    }

    void phase(int n) {
        entityData.set(PHASE, (byte) n);
    }

    void setMove(int m, float arg) {
        entityData.set(MOVE_AT, level().getGameTime());
        entityData.set(MOVE_ARG, arg);
        entityData.set(MOVE, (byte) m);
    }

    void setFoe(@Nullable LivingEntity e) {
        entityData.set(FOE, e == null ? -1 : e.getId());
        setTarget(e);
    }

    /** 装いを替える（笠を脱ぐ・目を開ける） */
    public void wear(NpcLook look) {
        entityData.set(LOOK, look);
    }

    /** 場の進行。サーバーだけ */
    public Kurai kurai() {
        return kurai;
    }

    public Shibai shibai() {
        return shibai;
    }

    /** 威力 1.0 が攻撃力になる。人数や忍レベルに合わせた後の値 */
    float power(double k) {
        return (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * k);
    }

    /** 負けを認めさせる（{@link Shibai#yields} で先延ばしにした時） */
    public void concede(LivingEntity by) {
        if (kurai != null) kurai.won(by);
    }

    void say(String key) {
        Yakusha r = role();
        if (r != null && kurai != null) for (ServerPlayer p : kurai.near(64)) YashaNet.say(p, this, r.line(key));
    }

    /** turn 度まで、そちらへ向き直る */
    void turnTo(Vec3 at, float turn) {
        double dx = at.x - getX(), dz = at.z - getZ();
        if (dx * dx + dz * dz < 0.01) return;
        float yaw = Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), turn);
        setYRot(yaw);
        yBodyRot = yaw;
        setYHeadRot(yaw);
        double dy = at.y - getEyeY();
        setXRot(Mth.clamp((float) (-Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG), -40, 40));
    }

    // ------------------------------------------------------------ 進む

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (kurai == null || shibai == null) discard();
        else kurai.tick();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        clearFire();
        if (getAirSupply() < getMaxAirSupply()) setAirSupply(getMaxAirSupply());
    }

    // ------------------------------------------------------------ 傷

    @Override
    public boolean isInvulnerable() {
        return super.isInvulnerable() || scene().closed();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            // /kill。静かに片付ける
            if (amount >= getMaxHealth() && kurai != null) kurai.dismiss();
            else discard();
            return true;
        }
        if (kurai == null || shibai == null || scene().closed()) return false;
        // 場に加わっていない者の刃も、獣も、火も水も、相手にしない
        if (!(Allies.root(source.getEntity() == null ? this : source.getEntity()) instanceof ServerPlayer by) || !kurai.struckBy(by)) return false;
        float cap = getMaxHealth() * CAP;
        amount = shibai.migaru.answer(source, by, amount);
        if (amount <= 0) return false;
        amount = Math.min(cap, shibai.hurt(source, amount) / tough);
        if (amount <= 0) return false;
        float before = getHealth();
        boolean ok = super.hurt(source, amount);
        if (ok && scene() == Scene.FIGHT) {
            shibai.wounded(before - getHealth());
            kurai.wounded(by);
        }
        return ok;
    }

    /** どんな道から減らされても、段の境を飛び越えない */
    @Override
    public void setHealth(float health) {
        if (kurai != null && !level().isClientSide && isAddedToLevel()) health = Math.max(health, Math.max(1, kurai.floor()));
        super.setHealth(health);
    }

    @Override
    public void die(DamageSource source) {
        if (kurai != null) kurai.dismiss();
        else discard();
    }

    @Override
    public boolean breakPhase(LivingEntity by) {
        return kurai != null && kurai.broken(by);
    }

    // ------------------------------------------------------------ 打ち合いの体

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        return shibai != null && shibai.act(act, q);
    }

    @Override
    public boolean swing(Beat b, int hitIn) {
        return shibai != null && shibai.swing(b, hitIn);
    }

    @Override
    public boolean ready() {
        return shibai == null || scene() == Scene.FIGHT && shibai.ready();
    }

    @Override
    public Clash.Matter matter() {
        return shibai == null ? Clash.Matter.STEEL : shibai.matter();
    }

    @Override
    public double reach() {
        return shibai == null ? 3.1 : shibai.reach();
    }

    @Override
    public Beat adjust(Beat b) {
        return shibai == null ? b : shibai.adjust(b);
    }

    @Override
    public boolean spares() {
        return sparring();
    }

    // ------------------------------------------------------------ 世界との約束

    @Override
    public String faction() {
        return "yasha";
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {}

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return pose == Pose.STANDING ? npcLook().dimensions() : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LOOK.equals(key)) refreshDimensions();
    }

    @Override
    protected Component getTypeName() {
        Yakusha r = role();
        return r == null ? super.getTypeName() : r.title();
    }

    @Nullable
    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    public ItemStack getPickResult() {
        return ItemStack.EMPTY;
    }

    /** 忍の書などが読む、見合う忍レベル */
    public int ninjaLevel() {
        return kurai == null ? star().level : kurai.level();
    }

    static int levelOf(ServerPlayer p) {
        return NinjaData.of(p).level;
    }

    static boolean held(LivingEntity e) {
        return CombatState.incapacitated(e);
    }

    List<ServerPlayer> watchers() {
        return kurai == null ? List.of() : kurai.present();
    }
}
