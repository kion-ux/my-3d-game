package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.entity.look.Dressed;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.sound.NkSounds;
import dev.kiso.ninkai.world.SettlementRecord;
import dev.kiso.ninkai.world.Settlements;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/**
 * 里人。百姓・女将・任務受付・里長・師匠・弟子も、役（{@link Yaku}）が違うだけの同じ人。
 * 昼は役ごとの仕事と、散歩・立ち話・縁台・お参り。夜は家で眠る（{@link Kurashi}）。敵が来れば逃げ、右クリックで話す。
 * 斬られても死なない: 悲鳴を上げて煙に消え、しばらくして戻る。
 *
 * <p>{@code /summon ninkai:satobito ~ ~ ~ {Yaku:"hyakushou",Sato:"homura"}}。{@code Seed} を足せば同じ人が立つ。
 */
public final class Satobito extends PathfinderMob implements Dressed, Allies.Member, Jumin {
    private static final EntityDataAccessor<NpcLook> LOOK = SynchedEntityData.defineId(Satobito.class, NpcLook.SERIALIZER);
    private static final EntityDataAccessor<Integer> YAKU = SynchedEntityData.defineId(Satobito.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SHIGUSA = SynchedEntityData.defineId(Satobito.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> NA = SynchedEntityData.defineId(Satobito.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> AWAY = SynchedEntityData.defineId(Satobito.class, EntityDataSerializers.BOOLEAN);
    /** どこの里の者か。名札と台詞が画面の側でも使う */
    private static final EntityDataAccessor<String> SATO = SynchedEntityData.defineId(Satobito.class, EntityDataSerializers.STRING);
    /** 名の数（lang の {@code sato.na.<m|f|c>.<n>}） */
    static final int NAMES = 40;
    private static final int GREET_AGAIN = 20 * 90, AWAY_FOR = 20 * 120;

    final Rusu rusu = new Rusu(this, on -> entityData.set(AWAY, on));
    private long seed;
    @Nullable private BlockPos home;
    private float homeYaw;
    private boolean settled;
    /** 怯えている間 */
    private int fright, dodge;
    @Nullable private LivingEntity menace;
    /** 話している相手と、話の続く時刻 */
    @Nullable private Player guest;
    private long guestUntil;
    private int turn, quiet;
    private final Map<UUID, Long> greeted = new HashMap<>();
    @Nullable private SettlementRecord sato;
    private int asked = -1000;
    /** {@link #registerGoals} は親の組み立て中に呼ばれる。ここで初めの値を書くと消えてしまう */
    Kurashi kurashi;

    public Satobito(EntityType<? extends Satobito> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        seed = random.nextLong();
        turn = random.nextInt(1000);
        if (getNavigation() instanceof GroundPathNavigation g) {
            g.setCanOpenDoors(true);
            g.setCanPassDoors(true);
        }
    }

    static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.STEP_HEIGHT, 1.0).add(Attributes.SAFE_FALL_DISTANCE, 6);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Nigeru(this));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(3, new Mukau(this));
        goalSelector.addGoal(4, kurashi = new Kurashi(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOOK, NpcLook.EMPTY);
        b.define(YAKU, 0);
        b.define(SHIGUSA, 0);
        b.define(NA, 0);
        b.define(AWAY, false);
        b.define(SATO, "");
    }

    // ------------------------------------------------------------ 誰か

    @Override
    public NpcLook npcLook() {
        return entityData.get(LOOK);
    }

    @Override
    public Yaku yaku() {
        return Yaku.at(entityData.get(YAKU));
    }

    @Override
    public String village() {
        return entityData.get(SATO);
    }

    @Override
    public boolean away() {
        return entityData.get(AWAY);
    }

    @Override
    public String faction() {
        return FACTION;
    }

    public Shigusa shigusa() {
        return Shigusa.at(entityData.get(SHIGUSA));
    }

    void shigusa(Shigusa s) {
        if (shigusa() != s) entityData.set(SHIGUSA, s.ordinal());
    }

    public boolean child() {
        return npcLook().who.child();
    }

    /** 役と人を決める。seed が同じなら、顔も名も同じ */
    public void dress(Yaku yaku, long seed, String village) {
        this.seed = seed;
        entityData.set(SATO, village);
        entityData.set(YAKU, yaku.ordinal());
        entityData.set(NA, (int) Math.floorMod(seed >>> 9, (long) NAMES));
        entityData.set(LOOK, NpcLooks.compose(yaku.look, village.isEmpty() ? null : village, seed));
        refreshDimensions();
    }

    /** 持ち場（家）を決める */
    public void station(BlockPos at, float yaw) {
        home = at.immutable();
        homeYaw = yaw;
    }

    @Nullable
    BlockPos home() {
        return home;
    }

    float homeYaw() {
        return homeYaw;
    }

    /** 名。里長は里ごとに決まった人 */
    @Override
    protected Component getTypeName() {
        // 山里の庄屋は村ごとに別の人なので、ふつうの人と同じ名の引き方をする
        if (yaku() == Yaku.SATOOSA && !village().equals("yamazato")) return Component.translatable("sato.osa." + (village().isEmpty() ? "homura" : village()));
        NpcLook.Who w = npcLook().who;
        return Component.translatable("sato.na." + (w.child() ? "c" : w.female() ? "f" : "m") + "." + entityData.get(NA));
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LOOK.equals(key)) refreshDimensions();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return pose == Pose.STANDING ? npcLook().dimensions() : super.getDefaultDimensions(pose);
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation")
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        if (npcLook().parts.isEmpty()) dress(yaku(), seed, village());
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    // ------------------------------------------------------------ 里を知る

    /** いま居る里の台帳。無ければ null */
    @Nullable
    SettlementRecord sato() {
        if (sato == null && tickCount - asked > 200 && level() instanceof ServerLevel level) {
            asked = tickCount;
            sato = Settlements.at(level, home != null ? home : blockPosition()).orElse(null);
        }
        return sato;
    }

    /** 眠る時分か */
    boolean night() {
        long t = level().getDayTime() % 24000;
        return t > 13400 && t < 23200;
    }

    // ------------------------------------------------------------ 毎tick

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level && rusu.tick(level)) back();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel level)) return;
        if (!settled) {
            settled = true;
            if (home == null) station(blockPosition(), getYRot());
            if (npcLook().parts.isEmpty()) dress(yaku(), seed, village());
        }
        if (quiet > 0) quiet--;
        if (fright > 0) fright--;
        if (dodge > 0 && --dodge == 0) rusu.leave(level, yaku().master() ? 20 * 25 : AWAY_FOR, home, homeYaw);
        if ((tickCount + getId()) % 10 != 0) return;
        watch(level);
        if (tickCount % 60 < 10 && getHealth() < getMaxHealth()) heal(1F);
    }

    /** 敵を見つければ逃げ、通りかかった人には声を掛ける */
    private void watch(ServerLevel level) {
        if (fright < 60 && !yaku().master()) {
            LivingEntity near = null;
            double best = 11 * 11;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(11, 5, 11), Okite::menace)) {
                double d = e.distanceToSqr(this);
                if (d < best && hasLineOfSight(e)) {
                    best = d;
                    near = e;
                }
            }
            if (near != null) scare(near);
        }
        if (fright > 0 || shigusa() == Shigusa.NEMURU) return;
        Player near = level.getNearestPlayer(getX(), getY(), getZ(), 5.5, p -> !p.isSpectator() && !p.isInvisible() && hasLineOfSight(p));
        if (near == null || quiet > 0) return;
        long now = level.getGameTime();
        Long last = greeted.get(near.getUUID());
        if (last != null && now - last < GREET_AGAIN) return;
        if (greeted.size() > 100) greeted.values().removeIf(t -> now - t > GREET_AGAIN);
        greeted.put(near.getUUID(), now);
        // 持ち場の者は必ず、道ゆく人は時々
        if (!yaku().stays() && random.nextInt(3) != 0) return;
        getLookControl().setLookAt(near, 30F, 30F);
        if (yaku().stays()) hold(near, 60);
        say(near instanceof ServerPlayer p ? Kotoba.greet(this, p) : "greet");
        if (shigusa().seated) return;
        gesture(child() ? random.nextBoolean() ? "sato_te_furu" : "sato_hane" : random.nextInt(3) == 0 ? "sato_te_furu" : "sato_unazuku");
    }

    // ------------------------------------------------------------ 話す

    /** この人と向き合う。続く間は、暮らしの手を止める（{@link Mukau}） */
    void hold(Player p, int ticks) {
        guest = p;
        guestUntil = level().getGameTime() + ticks;
    }

    @Nullable
    Player guest() {
        if (guest != null && (level().getGameTime() > guestUntil || !guest.isAlive() || guest.isRemoved() || guest.distanceToSqr(this) > 7 * 7)) guest = null;
        return guest;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || away() || player.isSpectator() || player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            if (fright > 0) {
                say("scared");
                return InteractionResult.CONSUME;
            }
            if (quiet > 0) return InteractionResult.CONSUME;
            greeted.put(p.getUUID(), level().getGameTime());
            hold(p, 110);
            say(Kotoba.talk(this, p));
            if (!shigusa().seated) gesture(Kotoba.gesture(this));
            quiet = 14;
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** 台詞の束の名。どの言い回しになるかは見る側で決まり、同じ人は順に別のことを言う */
    void say(String key) {
        say(key, turn++);
    }

    /** 掛け合いは、話す側と返す側で同じ番号を渡す */
    void say(String key, int pick) {
        if (away()) return;
        quiet = Math.max(quiet, 30);
        SatoNet.talk(this, key, pick);
    }

    void gesture(String clip) {
        NkAnim.play(this, clip);
    }

    // ------------------------------------------------------------ 怖がる

    /** 逃げている間か */
    boolean scared() {
        return fright > 0;
    }

    @Nullable
    LivingEntity menace() {
        return menace;
    }

    void scare(LivingEntity by) {
        boolean first = fright == 0;
        fright = 160;
        menace = by;
        shigusa(Shigusa.NASHI);
        guest = null;
        if (!first) return;
        say("scared");
        cry();
        gesture("mise_nigeru");
        // 里の忍に知らせる
        for (SatoShinobi s : level().getEntitiesOfClass(SatoShinobi.class, getBoundingBox().inflate(32, 14, 32), x -> !x.away() && x.getTarget() == null)) if (s.hostile(by)) s.alarm(by, false);
    }

    private void cry() {
        NkSounds.play(this, "mise.himei_" + (npcLook().who.female() || child() ? "onna" : "otoko"), 0.7F, child() ? 1.25F : npcLook().who.old() ? 0.9F : 1F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (!(level() instanceof ServerLevel level) || away() || dodge > 0) return false;
        Entity by = source.getEntity();
        if (by instanceof ServerPlayer p) {
            if (p.isCreative() && p.isShiftKeyDown()) { // 創造の手で片づける
                Rusu.smoke(level, this);
                discard();
                return true;
            }
            int n = Okite.strike(level, p, this, village());
            if (yaku().master()) return vanish(p);
            if (n < 2) { // 一度目は叱るだけ
                getLookControl().setLookAt(p, 30F, 30F);
                hold(p, 60);
                if (quiet == 0) say("itai");
                gesture("mise_kubifuri");
                return false;
            }
        }
        if (by == null && amount < 4F) return false; // 転んだ程度では騒がない
        if (yaku().master() && by instanceof LivingEntity l) return vanish(l);
        if (by instanceof LivingEntity l && l != this) {
            scare(l);
            setDeltaMovement(position().subtract(l.position()).multiply(1, 0, 1).normalize().scale(0.2).add(0, 0.12, 0));
        }
        if (getHealth() - amount > 1F && super.hurt(source, amount)) return true;
        cry();
        dodge = 8;
        return true;
    }

    /** 師匠と里長は、打たれる前に消える。後に残るのは煙だけ */
    private boolean vanish(LivingEntity by) {
        getLookControl().setLookAt(by, 60F, 60F);
        say("kawasu");
        dodge = 2;
        return false;
    }

    private void back() {
        fright = 0;
        menace = null;
        say("back");
        gesture(yaku().master() ? "sato_unazuku" : "mise_ojigi");
    }

    @Override
    public void die(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(level() instanceof ServerLevel level) || home == null) {
            super.die(source);
            return;
        }
        setHealth(1F);
        if (!away()) rusu.leave(level, AWAY_FOR, home, homeYaw);
    }

    // ------------------------------------------------------------ 決まりごと

    @Override
    public boolean isPickable() {
        return !away() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !away() && !shigusa().seated && !yaku().stays() && super.isPushable();
    }

    @Override
    public boolean canBeLeashed() {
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
        t.putString("Yaku", yaku().id);
        t.putLong("Seed", seed);
        t.putString("Sato", village());
        NpcLook.CODEC.encodeStart(NbtOps.INSTANCE, npcLook()).ifSuccess(l -> t.put("Look", l));
        if (home != null) {
            t.putLong("Home", home.asLong());
            t.putFloat("HomeYaw", homeYaw);
        }
        rusu.save(t);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.contains("Seed")) seed = t.getLong("Seed");
        entityData.set(SATO, t.getString("Sato"));
        Yaku y = t.contains("Yaku") ? Yaku.of(t.getString("Yaku")) : null;
        entityData.set(YAKU, (y == null || y.guards() ? Yaku.SATOBITO : y).ordinal());
        entityData.set(NA, (int) Math.floorMod(seed >>> 9, (long) NAMES));
        if (t.contains("Look")) NpcLook.CODEC.parse(NbtOps.INSTANCE, t.get("Look")).ifSuccess(l -> entityData.set(LOOK, l));
        if (npcLook().parts.isEmpty()) dress(yaku(), seed, village());
        if (t.contains("Home")) station(BlockPos.of(t.getLong("Home")), t.getFloat("HomeYaw"));
        rusu.load(t);
    }

    // ------------------------------------------------------------ 体を向ける

    /** その場で yaw へゆっくり向く */
    void face(float yaw, float speed) {
        setYRot(Mth.approachDegrees(getYRot(), yaw, speed));
        yBodyRot = getYRot();
        if (Math.abs(Mth.wrapDegrees(yHeadRot - yBodyRot)) > 70F) yHeadRot = Mth.approachDegrees(yHeadRot, yBodyRot, 8F);
    }

    void face(Vec3 at, float speed) {
        double dx = at.x - getX(), dz = at.z - getZ();
        if (dx * dx + dz * dz > 0.02) face((float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), speed);
    }
}
