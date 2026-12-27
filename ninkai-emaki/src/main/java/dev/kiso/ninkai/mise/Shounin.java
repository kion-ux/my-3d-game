package dev.kiso.ninkai.mise;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.entity.look.Dressed;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.net.CoreNet;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.world.Settlements;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/**
 * 商人。持ち場に立って商いの手仕事をし、客が来れば顔を上げて挨拶する。右クリックで店が開く。
 * 斬られても死なない: 悲鳴を上げて煙に消え、しばらくして戻る。斬った客は一日のあいだ高く売りつけられる。
 *
 * <p>{@code /summon ninkai:shounin ~ ~ ~ {Trade:"buki"}}。{@code Seed} を足せば同じ人が立つ。
 */
public final class Shounin extends PathfinderMob implements Dressed {
    private static final EntityDataAccessor<NpcLook> LOOK = SynchedEntityData.defineId(Shounin.class, NpcLook.SERIALIZER);
    private static final EntityDataAccessor<Integer> TRADE = SynchedEntityData.defineId(Shounin.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> YAGOU = SynchedEntityData.defineId(Shounin.class, EntityDataSerializers.INT);
    /** 0 手仕事 / 1 客に気づいて向き直る / 2 応対中 / 3 逃げる */
    private static final EntityDataAccessor<Integer> MIND = SynchedEntityData.defineId(Shounin.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> AWAY = SynchedEntityData.defineId(Shounin.class, EntityDataSerializers.BOOLEAN);
    public static final int WORK = 0, NOTICE = 1, SERVE = 2, FLEE = 3;

    private static final int GREET_AGAIN = 20 * 75, AWAY_FOR = 20 * 150;

    final Stall stall = new Stall();
    private long seed;
    @Nullable private BlockPos home;
    private float homeYaw;
    /** 0 でなければ、この時刻に立ち去る（行商人） */
    private long leaves;
    private int away, flee, quiet;
    private String village = "";
    private boolean settled;
    private final Map<UUID, Long> greeted = new HashMap<>();

    public Shounin(EntityType<? extends Shounin> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        seed = random.nextLong();
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.KNOCKBACK_RESISTANCE, 0.8).add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOOK, NpcLook.EMPTY);
        b.define(TRADE, Trade.YOROZU.ordinal());
        b.define(YAGOU, 0);
        b.define(MIND, WORK);
        b.define(AWAY, false);
    }

    // ------------------------------------------------------------ 誰か

    @Override
    public NpcLook npcLook() {
        return entityData.get(LOOK);
    }

    public Trade trade() {
        return Trade.at(entityData.get(TRADE));
    }

    public int yagou() {
        return entityData.get(YAGOU);
    }

    public int mind() {
        return entityData.get(MIND);
    }

    /** 逃げていて、ここには居ない */
    public boolean away() {
        return entityData.get(AWAY);
    }

    /** 評判を見る里。里の外なら空 */
    String village() {
        return village;
    }

    long stallSeed() {
        return seed;
    }

    /** 商いと人を決める。seed が同じなら、顔も屋号も棚も同じ */
    public void dress(Trade trade, long seed, @Nullable String village) {
        this.seed = seed;
        this.village = village == null ? "" : village;
        entityData.set(TRADE, trade.ordinal());
        entityData.set(YAGOU, (int) Math.floorMod(seed >>> 7, (long) Trade.YAGOU));
        entityData.set(LOOK, NpcLooks.compose("mise_" + trade.id, this.village.isEmpty() ? null : this.village, seed));
        refreshDimensions();
    }

    /** 画面の中の写し身にする（クライアントだけ） */
    public void copyOf(Shounin o) {
        entityData.set(TRADE, o.entityData.get(TRADE));
        entityData.set(YAGOU, o.entityData.get(YAGOU));
        entityData.set(LOOK, o.entityData.get(LOOK));
        entityData.set(MIND, SERVE);
        setUUID(o.getUUID());
    }

    public void station(BlockPos at, float yaw) {
        home = at.immutable();
        homeYaw = yaw;
    }

    /** この時刻に荷をまとめて去る */
    void leaveAt(long time) {
        leaves = time;
    }

    @Override
    protected Component getTypeName() {
        return Component.translatable("mise.keeper", trade().label(), trade().yagou(yagou()));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LOOK.equals(key) || AWAY.equals(key)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (pose != Pose.STANDING) return super.getDefaultDimensions(pose);
        // 勘定台ごしに頭を狙っても話せるよう、髪や笠の分だけ上へ広げる
        EntityDimensions d = npcLook().dimensions();
        return EntityDimensions.scalable(d.width() + 0.1F, Math.min(1.98F, d.height() + 0.2F)).withEyeHeight(d.eyeHeight());
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation")
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (npcLook().parts.isEmpty()) dress(trade(), seed, null);
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    // ------------------------------------------------------------ 暮らし

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel level)) return;
        if (!settled) {
            settled = true;
            if (home == null) station(blockPosition(), getYRot());
            if (npcLook().parts.isEmpty()) dress(trade(), seed, null);
            if (village.isEmpty()) Settlements.at(level, blockPosition()).ifPresent(s -> village = s.village());
        }
        if (away > 0) {
            if (--away == 0) comeBack(level);
            return;
        }
        if (flee > 0) {
            if (--flee == 0) vanish(level);
            return;
        }
        if (leaves > 0 && level.getGameTime() > leaves && !Counter.busy(this) && level.getNearestPlayer(this, 12) == null) {
            discard();
            return;
        }
        if (quiet > 0) quiet--;
        if (tickCount % 4 == 0) attend(level);
        stand();
    }

    /** 客を探し、顔を向け、声を掛ける */
    private void attend(ServerLevel level) {
        Player near = level.getNearestPlayer(getX(), getY(), getZ(), 9, p -> !p.isSpectator() && !p.isInvisible() && hasLineOfSight(p));
        boolean busy = Counter.busy(this);
        int mind = busy ? SERVE : near != null && distanceToSqr(near) < 6.5 * 6.5 ? NOTICE : WORK;
        if (mind() != mind) entityData.set(MIND, mind);
        if (near == null) return;
        if (mind != WORK) getLookControl().setLookAt(near, 30F, 30F);
        if (mind != NOTICE || distanceToSqr(near) > 5.2 * 5.2 || quiet > 0) return;
        long now = level.getGameTime();
        Long last = greeted.get(near.getUUID());
        if (last != null && now - last < GREET_AGAIN) return;
        if (greeted.size() > 200) greeted.values().removeIf(t -> now - t > GREET_AGAIN);
        greeted.put(near.getUUID(), now);
        quiet = 40;
        boolean grudge = stall.of(near.getUUID()).grudge > now;
        long time = level.getDayTime() % 24000;
        say(grudge ? Say.GRUDGE : last != null ? Say.AGAIN : time > 13000 && time < 23000 ? Say.NIGHT : Say.GREET);
        gesture(grudge ? "mise_kubifuri" : "mise_ojigi");
    }

    /** 持ち場へ戻り、店先を向く */
    private void stand() {
        if (home == null || getNavigation().isInProgress()) return;
        double dx = home.getX() + 0.5 - getX(), dz = home.getZ() + 0.5 - getZ(), d = dx * dx + dz * dz;
        if (d > 0.35 * 0.35) {
            if (d > 1.6 * 1.6 || Math.abs(home.getY() - getY()) > 1.2) {
                if (tickCount % 20 == 0 && !getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.9) && d > 24 * 24) moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
            } else if (onGround()) move(MoverType.SELF, new Vec3(Mth.clamp(dx, -0.06, 0.06), 0, Mth.clamp(dz, -0.06, 0.06)));
            return;
        }
        float to = homeYaw;
        if (mind() != WORK) { // 客の方へ、体も少しだけ開く
            to = homeYaw + Mth.clamp(Mth.wrapDegrees(yHeadRot - homeYaw), -35F, 35F) * 0.6F;
            if (trade().roams()) to = yHeadRot;
        } else yHeadRot = Mth.approachDegrees(yHeadRot, homeYaw, 6F);
        setYRot(Mth.approachDegrees(getYRot(), to, 7F));
        yBodyRot = getYRot();
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || away() || mind() == FLEE || player.isSpectator()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            greeted.put(sp.getUUID(), level().getGameTime());
            Counter.open(sp, this);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    void farewell(ServerPlayer p, boolean bought) {
        greeted.put(p.getUUID(), level().getGameTime());
        say(bought ? Say.BYE : Say.SAD);
        gesture(bought ? "mise_ojigi" : "mise_shonbori");
    }

    // ------------------------------------------------------------ 声としぐさ

    void say(Say s) {
        if (away()) return;
        CoreNet.toTrackingAndSelf(this, new MiseNet.Talk(getId(), s.ordinal(), random.nextInt()));
    }

    void gesture(String clip) {
        NkAnim.play(this, clip);
    }

    // ------------------------------------------------------------ 斬られても死なない

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (level().isClientSide || away() || flee > 0) return false;
        Entity by = source.getEntity();
        if (by instanceof ServerPlayer p) {
            if (p.isCreative() && p.isShiftKeyDown()) { // 創造の手で片づける
                poof((ServerLevel) level());
                discard();
                return true;
            }
            stall.of(p.getUUID()).grudge = level().getGameTime() + 24000L;
        }
        if (by == null && amount < 4F) return false; // 転んだ・燃えた程度では店を空けない
        Counter.shut(this);
        say(Say.SCARED);
        gesture("mise_nigeru");
        NkSounds.play(this, "mise.himei_" + (npcLook().who.female() ? "onna" : "otoko"), 0.8F, npcLook().who.old() ? 0.9F : 1F);
        entityData.set(MIND, FLEE);
        flee = 16;
        if (by != null) setDeltaMovement(position().subtract(by.position()).multiply(1, 0, 1).normalize().scale(0.18).add(0, 0.12, 0));
        return true;
    }

    private void vanish(ServerLevel level) {
        poof(level);
        entityData.set(AWAY, true);
        entityData.set(MIND, WORK);
        away = AWAY_FOR;
        getNavigation().stop();
        if (home != null) moveTo(home.getX() + 0.5, home.getY() + (level.getBlockState(home).isAir() ? 0 : 0.5), home.getZ() + 0.5, homeYaw, 0F);
    }

    private void comeBack(ServerLevel level) {
        if (level.getNearestPlayer(this, 2.5) != null) { // 目の前には湧かない
            away = 40;
            return;
        }
        entityData.set(AWAY, false);
        setHealth(getMaxHealth());
        quiet = 60;
        say(Say.BACK);
        gesture("mise_ojigi");
    }

    private void poof(ServerLevel level) {
        NkSounds.play(this, "mise.kemuri", 0.9F, 1F);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 0.8, getZ(), 14, 0.28, 0.5, 0.28, 0.012);
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.9, getZ(), 34, 0.3, 0.6, 0.3, 0.05);
    }

    @Override
    public boolean isInvisible() {
        return away() || super.isInvisible();
    }

    @Override
    public boolean isPickable() {
        return !away() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean shouldShowName() {
        return false;
    }

    // ------------------------------------------------------------ 保存

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putString("Trade", trade().id);
        t.putLong("Seed", seed);
        t.putInt("Yagou", yagou());
        t.putString("Sato", village);
        NpcLook.CODEC.encodeStart(NbtOps.INSTANCE, npcLook()).ifSuccess(l -> t.put("Look", l));
        if (home != null) {
            t.putLong("Home", home.asLong());
            t.putFloat("HomeYaw", homeYaw);
        }
        if (leaves > 0) t.putLong("Leaves", leaves);
        if (away > 0) t.putInt("Away", away);
        t.put("Stall", stall.save());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.contains("Seed")) seed = t.getLong("Seed");
        village = t.getString("Sato");
        if (t.contains("Trade")) {
            Trade trade = Trade.of(t.getString("Trade"));
            entityData.set(TRADE, trade.ordinal());
            if (t.contains("Look")) {
                NpcLook.CODEC.parse(NbtOps.INSTANCE, t.get("Look")).ifSuccess(l -> entityData.set(LOOK, l));
                entityData.set(YAGOU, t.getInt("Yagou"));
            }
            if (npcLook().parts.isEmpty()) dress(trade, seed, village);
        }
        if (t.contains("Home")) station(BlockPos.of(t.getLong("Home")), t.getFloat("HomeYaw"));
        leaves = t.getLong("Leaves");
        away = t.getInt("Away");
        entityData.set(AWAY, away > 0);
        stall.load(t.getCompound("Stall"));
    }
}
