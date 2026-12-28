package dev.kiso.ninkai.entity;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.CombatState;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Later;
import dev.kiso.ninkai.combat.clash.ExchangeBrain;
import dev.kiso.ninkai.combat.clash.KimePair;
import dev.kiso.ninkai.combat.clash.Kimete;
import dev.kiso.ninkai.combat.clash.Midare;
import dev.kiso.ninkai.combat.clash.Rank;
import dev.kiso.ninkai.combat.clash.Tsuba;
import dev.kiso.ninkai.combat.melee.Melee;
import dev.kiso.ninkai.combat.melee.MeleeStyles;
import dev.kiso.ninkai.entity.ai.Act;
import dev.kiso.ninkai.entity.ai.CampGoal;
import dev.kiso.ninkai.entity.ai.FightGoal;
import dev.kiso.ninkai.entity.ai.HeldGoal;
import dev.kiso.ninkai.entity.ai.PatrolGoal;
import dev.kiso.ninkai.entity.ai.Ring;
import dev.kiso.ninkai.entity.ai.SearchGoal;
import dev.kiso.ninkai.entity.ai.Senses;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.CastManager;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.jutsu.Jutsu;
import dev.kiso.ninkai.jutsu.School;
import dev.kiso.ninkai.sato.Jumin;
import dev.kiso.ninkai.mobility.Mobility;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 人型の敵の忍。黒縄衆も鬼哭党もこの1クラスで、違いは {@link ShinobiProfile} が持つ。
 *
 * <p>頭の組み立て: {@link Senses}（気配）→ {@link Mood} → 行動（{@link FightGoal} {@link SearchGoal} {@link CampGoal} {@link PatrolGoal}）。
 * 一続きの動き（跳ぶ・投げる・見せ技）は {@link Act} が受け持ち、その間ほかの行動は待つ。
 */
public class Shinobi extends Monster implements Allies.Member, dev.kiso.ninkai.entity.look.Dressed {
    /** 心の様子。頭上の印と動きが変わる */
    public enum Mood { CALM, WARY, FIGHT, SEARCH, FLEE }

    /** 戦っていない時の居ずまい */
    public enum Posture {
        STAND, SIT, WHET, WATCH, SLEEP, GRILL, TALK, LISTEN;

        /** 腰を下ろしているか */
        public boolean seated() {
            return this != STAND && this != WATCH;
        }
    }

    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Shinobi.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SEED = SynchedEntityData.defineId(Shinobi.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(Shinobi.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> NOTICE = SynchedEntityData.defineId(Shinobi.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> POSTURE = SynchedEntityData.defineId(Shinobi.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<NpcLook> LOOK = SynchedEntityData.defineId(Shinobi.class, NpcLook.SERIALIZER);
    private static final EntityDataAccessor<Byte> SCHOOL = SynchedEntityData.defineId(Shinobi.class, EntityDataSerializers.BYTE);

    public final Senses senses = new Senses(this);
    private final List<School> schools = new ArrayList<>();
    @Nullable private Rank rank;
    @Nullable private Act act;
    /** 立つ場所。野営の者だけが持つ */
    @Nullable private BlockPos home;
    /** 目印に書かれた持ち場: fire / watch / patrol / sleep。空なら気まぐれ */
    private String post = "";
    /** 見回りの組の頭 */
    @Nullable private UUID leader;
    private int substitutes = -1;
    private boolean fled, cried, introduced;
    @Nullable private UUID beaten;
    private long beatenUntil;
    /** 仲間を倒されて昂っている・怯んでいる時刻まで */
    private long furyUntil;
    /** 焚き火のまわりで決めた席と、そこでしていること。隣と重ならないように見せ合う */
    @Nullable public dev.kiso.ninkai.entity.ai.CampGoal.Seat seat;
    /** あくびをしている間。目がおろそかになる */
    private int dull;
    private int startle, weaveBreaks;
    /** 最後に斬りつけられた時刻 */
    private long provokedAt = -1000;
    private ItemStack weapon = ItemStack.EMPTY;

    public Shinobi(EntityType<? extends Shinobi> type, Level level) {
        super(type, level);
        xpReward = 6;
        if (getNavigation() instanceof GroundPathNavigation g) {
            g.setCanOpenDoors(true);
            g.setCanPassDoors(true);
        }
        for (EquipmentSlot s : EquipmentSlot.values()) setDropChance(s, 0F);
    }

    public static AttributeSupplier.Builder attributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.MOVEMENT_SPEED, 0.30).add(Attributes.FOLLOW_RANGE, 48)
            .add(Attributes.STEP_HEIGHT, 1.0).add(Attributes.SAFE_FALL_DISTANCE, 9).add(Attributes.FALL_DAMAGE_MULTIPLIER, 0.4);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(0, new HeldGoal(this));
        goalSelector.addGoal(1, new FightGoal(this));
        goalSelector.addGoal(2, new SearchGoal(this));
        goalSelector.addGoal(3, new OpenDoorGoal(this, true));
        goalSelector.addGoal(4, new CampGoal(this));
        goalSelector.addGoal(5, new PatrolGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Shinobi.class, 7F, 0.01F));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOOK, NpcLook.EMPTY);
        b.define(LEVEL, 1).define(SEED, 0).define(MOOD, (byte) 0).define(NOTICE, (byte) 0).define(POSTURE, (byte) 0).define(SCHOOL, (byte) -1);
    }

    // ------------------------------------------------------------ 誰か

    public ResourceLocation typeId() {
        return BuiltInRegistries.ENTITY_TYPE.getKey(getType());
    }

    /** サーバーでだけ正しい */
    public ShinobiProfile profile() {
        return ShinobiProfiles.get(typeId());
    }

    /** 忍レベル（両サイド） */
    public int shinobiLevel() {
        return entityData.get(LEVEL);
    }

    /** 顔・髪・衣を決める種（両サイド）。見た目の担当はこれとエンティティの種類から姿を選ぶ */
    public int seed() {
        return entityData.get(SEED);
    }

    public Mood mood() {
        return Mood.values()[entityData.get(MOOD)];
    }

    /** 気づかれかけている度合い 0..1（両サイド） */
    public float notice() {
        return entityData.get(NOTICE) / 20F;
    }

    public Posture posture() {
        return Posture.values()[entityData.get(POSTURE)];
    }

    /** 主な系統（両サイド）。術を使わない者は null */
    @Nullable
    public School school() {
        int i = entityData.get(SCHOOL);
        return i < 0 || i >= School.values().length ? null : School.values()[i];
    }

    public List<School> schools() {
        return schools;
    }

    @Override
    public String faction() {
        String p = typeId().getPath();
        return p.substring(0, Math.max(0, p.indexOf('_')));
    }

    /** この勢力が刃を向ける相手か */
    public boolean hostile(LivingEntity e) {
        if (e instanceof Jumin j && j.away()) return false;
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator();
        if (e instanceof Allies.Member m) {
            String f = m.faction();
            return f != null && !f.equals(faction()) && (!(e instanceof Shinobi) || e instanceof Jumin);
        }
        return e == getLastHurtByMob() && !(e instanceof Shinobi);
    }

    /** 自分から目を配る相手か（プレイヤーは別に見ている） */
    public boolean marks(LivingEntity e) {
        return e instanceof Allies.Member && hostile(e);
    }

    public void setMood(Mood m) {
        if (mood() == m) return;
        entityData.set(MOOD, (byte) m.ordinal());
        setAggressive(m == Mood.FIGHT);
        if (m != Mood.CALM) setPosture(Posture.STAND);
    }

    public void setNotice(float v) {
        entityData.set(NOTICE, (byte) Mth.clamp(Math.round(v * 20F), 0, 20));
    }

    public void setPosture(Posture p) {
        if (posture() != p) entityData.set(POSTURE, (byte) p.ordinal());
    }

    @Override
    public NpcLook npcLook() {
        return entityData.get(LOOK);
    }

    /** 種 1つで姿が決まる。特別な一人を立たせる時は、作った姿をそのまま渡す */
    public void npcLook(NpcLook look) {
        entityData.set(LOOK, look);
        refreshDimensions();
    }

    private void dress() {
        npcLook(tailor());
    }

    /** 種から組む、ふだんの姿 */
    protected NpcLook tailor() {
        return NpcLooks.compose(typeId().getPath(), null, seed());
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return pose == Pose.STANDING ? npcLook().dimensions() : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (LOOK.equals(key)) refreshDimensions();
    }

    // ------------------------------------------------------------ 生まれ

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor world, DifficultyInstance difficulty, MobSpawnType reason, @Nullable SpawnGroupData data) {
        SpawnGroupData d = super.finalizeSpawn(world, difficulty, reason, data);
        ShinobiProfile p = profile();
        RandomSource r = world.getRandom();
        entityData.set(SEED, r.nextInt());
        dress();
        int lv = p.body().level().pick(r);
        if (reason != MobSpawnType.STRUCTURE && reason != MobSpawnType.CHUNK_GENERATION && world.getLevel().getNearestPlayer(this, 128) instanceof ServerPlayer near) {
            int hard = world.getDifficulty() == Difficulty.HARD ? 2 : world.getDifficulty() == Difficulty.EASY ? -2 : 0;
            lv = p.body().level().clampLevel(NinjaData.of(near).level + hard + r.nextInt(4) - 1);
        }
        chooseArts(p, r);
        chooseWeapon(p, r);
        setShinobiLevel(lv);
        return d;
    }

    private void chooseArts(ShinobiProfile p, RandomSource r) {
        schools.clear();
        List<School> open = new ArrayList<>(p.arts().open());
        for (int i = 0; i < p.arts().count() && !open.isEmpty(); i++) schools.add(open.remove(r.nextInt(open.size())));
        entityData.set(SCHOOL, (byte) (schools.isEmpty() ? -1 : schools.getFirst().ordinal()));
    }

    private void chooseWeapon(ShinobiProfile p, RandomSource r) {
        int sum = 0;
        for (ShinobiProfile.Weapon w : p.arms().weapons()) sum += w.weight();
        if (sum <= 0) return;
        int n = r.nextInt(sum);
        for (ShinobiProfile.Weapon w : p.arms().weapons()) {
            if ((n -= w.weight()) >= 0) continue;
            weapon = new ItemStack(w.item());
            setItemSlot(EquipmentSlot.MAINHAND, weapon.copy());
            return;
        }
    }

    /** レベルを決め、体力や攻めの強さを職能から引き直す */
    public void setShinobiLevel(int level) {
        entityData.set(LEVEL, Mth.clamp(level, 1, 100));
        refresh(true);
    }

    private void refresh(boolean heal) {
        ShinobiProfile p = profile();
        ShinobiProfile.Body b = p.body();
        int lv = shinobiLevel();
        rank = null;
        base(Attributes.MAX_HEALTH, b.health().at(lv) * NpcConfig.health());
        base(Attributes.ARMOR, b.armor().at(lv));
        base(Attributes.MOVEMENT_SPEED, b.speed());
        base(Attributes.SCALE, b.scale());
        base(Attributes.KNOCKBACK_RESISTANCE, b.steady());
        base(Attributes.FOLLOW_RANGE, 48);
        // 得物の数字に関わらず、職能どおりの強さにする
        AttributeInstance atk = getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            double want = b.damage().at(lv) * NpcConfig.damage(), held = 0;
            for (var m : getMainHandItem().getAttributeModifiers().modifiers()) {
                if (m.attribute().is(Attributes.ATTACK_DAMAGE) && m.slot().test(EquipmentSlot.MAINHAND)) held += m.modifier().amount();
            }
            atk.setBaseValue(Math.max(0, want - held));
        }
        xpReward = 5 + lv / 3;
        if (substitutes < 0) substitutes = p.temper().substitute();
        if (heal) setHealth(getMaxHealth());
    }

    private void base(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, double v) {
        AttributeInstance i = getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    public Rank rank() {
        if (rank == null) rank = profile().rank(shinobiLevel(), 1F);
        return furious() ? rank.pace(rank.pace() * 0.9F) : rank;
    }

    /** 職能の幅の中での腕 0..1 */
    public float skill() {
        ShinobiProfile.Span s = profile().body().level();
        return Mth.clamp((shinobiLevel() - s.min()) / (float) Math.max(1, s.max() - s.min()), 0F, 1F);
    }

    // ------------------------------------------------------------ 持ち場と組

    /** 野営に据える。動かず、消えない */
    public void station(BlockPos at, String post) {
        home = at.immutable();
        this.post = post;
        setPersistenceRequired();
        restrictTo(at, 28);
    }

    @Nullable
    public BlockPos home() {
        return home;
    }

    public String post() {
        return post;
    }

    @Nullable
    public UUID leader() {
        return leader;
    }

    public void follow(@Nullable Shinobi head) {
        leader = head == null ? null : head.getUUID();
    }

    // ------------------------------------------------------------ 手心

    /** 駆け出しの相手への手加減 0..1。忍レベル 1 で最も手ぬるく、10 で無くなる。難しさ「ハード」では弱める */
    public static float mercy(LivingEntity foe) {
        if (!(foe instanceof Player p)) return 0F;
        float m = Mth.clamp(1F - (NinjaData.of(p).level - 1) / 9F, 0F, 1F);
        return switch (foe.level().getDifficulty()) {
            case HARD -> m * 0.35F;
            case EASY -> Math.max(m, 0.4F);
            default -> m;
        };
    }

    /** 倒した相手をしばらく追わない。生き返った所で待ち伏せたりしない */
    public boolean spares(LivingEntity e) {
        return e.getUUID().equals(beaten) && level().getGameTime() < beatenUntil;
    }

    /** 相手が倒れた。得物を下ろし、残心ののち元の暮らしへ */
    private void won(LivingEntity foe) {
        beaten = foe.getUUID();
        beatenUntil = level().getGameTime() + 600;
        Ring.leave(foe, this);
        act(null);
        CastManager.cancel(this);
        ExchangeBrain b = ExchangeBrain.get(this);
        if (b != null) b.leave();
        drawWeapon();
        startle = 0;
        calm();
        getNavigation().stop();
        if (random.nextInt(3) == 0) voice("hm", 0.6F);
    }

    // ------------------------------------------------------------ 一続きの動き

    @Nullable
    public Act act() {
        return act;
    }

    public boolean acting() {
        return act != null;
    }

    /** 動きを始める。前の動きは打ち切る */
    public void act(@Nullable Act next) {
        if (act != null) {
            Act old = act;
            act = null;
            old.stop(true);
        }
        act = next;
    }

    /** 自分の意思で動けない: 決め手・鍔迫り合い・崩れ・のけぞり */
    public boolean held() {
        return Kimete.inside(this) || Tsuba.locked(this) || Midare.broken(this) || CombatState.incapacitated(this);
    }

    public boolean startled() {
        return startle > 0;
    }

    public boolean furious() {
        return furyUntil > level().getGameTime();
    }

    public void fury(int ticks) {
        furyUntil = Math.max(furyUntil, level().getGameTime() + ticks);
    }

    /** もう煙で退いたか */
    public boolean fled() {
        return fled;
    }

    public void setFled() {
        fled = true;
    }

    public boolean cried() {
        return cried;
    }

    public void setCried() {
        cried = true;
    }

    /** 一戦に一度だけの名乗り。初めてなら true */
    public boolean introduce() {
        if (introduced) return false;
        return introduced = true;
    }

    /** 手の得物（投げる間は忍具に持ち替えている） */
    public ItemStack weapon() {
        return weapon;
    }

    /** 得物を収める。鞘のある者は、鞘に刀が見える */
    public void sheathe() {
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    public boolean dull() {
        return dull > 0;
    }

    public void yawn() {
        dull = 50;
        NkAnim.play(this, "teki_akubi");
        voice("akubi", 0.6F);
    }

    public void drawWeapon() {
        if (!ItemStack.isSameItem(getMainHandItem(), weapon)) setItemSlot(EquipmentSlot.MAINHAND, weapon.copy());
    }

    public void voice(String what, float volume) {
        NkSounds.play(this, profile().build().voice() + what, volume, voicePitch());
    }

    private float voicePitch() {
        return 0.94F + (seed() >>> 5 & 15) / 15F * 0.12F;
    }

    // ------------------------------------------------------------ 毎tick

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (startle > 0) startle--;
        if (dull > 0) dull--;
        LivingEntity foe = getTarget();
        if (foe != null && !foe.isAlive()) won(foe);
        senses.tick();
        if (held()) {
            if (act != null && act.breakable()) act(null);
            getNavigation().stop();
            return;
        }
        if (act != null) {
            Act now = act;
            if (!now.step()) {
                if (act == now) act = null;
                now.stop(false);
            }
        }
        LivingEntity t = getTarget();
        if (t == null) {
            if (tickCount % 20 == 0) {
                CastManager.allTogglesOff(this);
                if (tickCount % 60 == 0 && getHealth() < getMaxHealth() && mood() != Mood.FIGHT) heal(getMaxHealth() * 0.04F);
            }
        } else if (tickCount % 70 == getId() % 70 && getHealth() < getMaxHealth() * 0.6F) voice("breath", 0.45F);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        // 走りの足音は、バニラの歩幅では間が空きすぎるので補わない。草履の音だけ playStepSound で重ねる
    }

    // ------------------------------------------------------------ 気づく

    /** 敵を認めた。loud なら仲間にも伝える */
    public void alarm(LivingEntity foe, boolean loud) {
        if (!isAlive() || getTarget() == foe || !Allies.canHarm(this, foe)) return;
        boolean fresh = getTarget() == null;
        setTarget(foe);
        if (getTarget() == null) return;
        senses.sawAt(foe);
        setNotice(1F);
        setMood(Mood.FIGHT);
        act(null);
        if (!fresh || !(level() instanceof ServerLevel server)) return;
        startle = 0;
        Fx.on(this, "people/mitsuketa").send();
        NkSounds.play(this, "people.mitsuketa", 0.9F, 1F);
        if (loud) {
            voice("alarm", 1F);
            // 遠くから見つけた時だけ、構えを見せる。近ければ、もう斬りかかっている
            if (!provoked() && distanceToSqr(foe) > 14 * 14) NkAnim.play(this, "teki_kizuku", 1.6F);
            tell(server, foe, 20);
        }
    }

    /** 斬られたばかりか。この間は、にらみ合わずに打ち返す */
    public boolean provoked() {
        return level().getGameTime() - provokedAt < 30;
    }

    /** まわりの仲間へ伝える。遠いほど、わずかに遅れて振り向く */
    public void tell(ServerLevel level, LivingEntity foe, double reach) {
        for (Shinobi s : comrades(reach)) {
            if (s.getTarget() != null || s.distanceToSqr(this) > 49 && !s.hasLineOfSight(this) && reach < 20) continue;
            Later.run(level, 1 + (int) (s.distanceTo(this) * 0.25) + random.nextInt(3), () -> {
                if (s.isAlive() && s.getTarget() == null && foe.isAlive()) s.alarm(foe, false);
            });
        }
    }

    public List<Shinobi> comrades(double reach) {
        return level().getEntitiesOfClass(Shinobi.class, getBoundingBox().inflate(reach, reach * 0.6, reach), s -> s != this && s.isAlive() && s.faction().equals(faction()));
    }

    /** 見失った。最後に見た所を探しに行く */
    public void lose() {
        LivingEntity t = getTarget();
        if (t != null) Ring.leave(t, this);
        setTarget(null);
        act(null);
        CastManager.cancel(this);
        drawWeapon();
        setMood(Mood.SEARCH);
    }

    /** 元の暮らしに戻る */
    public void calm() {
        setTarget(null);
        setNotice(0F);
        senses.forget();
        setMood(Mood.CALM);
    }

    @Override
    public void setTarget(@Nullable LivingEntity t) {
        LivingEntity old = getTarget();
        super.setTarget(t);
        if (old != null && old != getTarget()) {
            Ring.leave(old, this);
            if (getTarget() == null && mood() == Mood.FIGHT && isAlive() && !level().isClientSide) setMood(Mood.SEARCH);
        }
    }

    // ------------------------------------------------------------ 打たれる

    /** foe に気づいていないか */
    public boolean unaware(LivingEntity foe) {
        return getTarget() == null && mood() != Mood.SEARCH || getTarget() == null && !senses.facing(foe, 0.2);
    }

    private static boolean behind(LivingEntity who, LivingEntity of) {
        Vec3 d = of.position().subtract(who.position());
        return new Vec3(d.x, 0, d.z).normalize().dot(Vec3.directionFromRotation(0, of.yBodyRot)) > 0.25;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || !isAlive() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(level() instanceof ServerLevel server)) return super.hurt(source, amount);
        // 味方の矢や術には当たらない
        if (source.getEntity() instanceof Shinobi s && s != this && s.faction().equals(faction())) return false;
        // 焚き火の縁を踏んだくらいでは騒がない
        if (source.is(net.minecraft.world.damagesource.DamageTypes.CAMPFIRE)) return false;
        LivingEntity foe = source.getEntity() instanceof LivingEntity l && l != this && Allies.canHarm(l, this) ? l : null;
        boolean surprise = foe != null && !Kimete.inside(this) && unaware(foe);
        if (surprise && behind(foe, this)) {
            if (foe instanceof ServerPlayer p && source.getDirectEntity() == p && NinjaStatus.of(p).ninjaMode && takedown(server, p)) return false;
            amount *= 2.2F;
        }
        if (foe != null && !surprise && substitute(foe, amount)) return false;
        float before = getHealth();
        boolean landed = super.hurt(source, amount);
        if (!landed) return false;
        float lost = before - getHealth();
        if (lost > 0.5F && isAlive()) breakWeave(server);
        if (foe != null && isAlive() && !Kimete.inside(this)) {
            LivingEntity now = getTarget();
            if (now == null) {
                provokedAt = level().getGameTime();
                setLastHurtByMob(foe);
                alarm(foe, true);
            } else if (now == foe) senses.sawAt(foe);
            else if (hostile(foe) && (senses.unseen() > 0 || now.distanceToSqr(this) > foe.distanceToSqr(this) + 9)) {
                // 目の前で斬ってくる者を放って、遠くの者を追わない
                provokedAt = level().getGameTime();
                setTarget(foe);
                senses.sawAt(foe);
            }
        }
        return true;
    }

    /** 後ろから忍び寄っての仕留め。声を上げる間もない */
    private boolean takedown(ServerLevel level, ServerPlayer p) {
        if (distanceToSqr(p) > 3.6 * 3.6 || !Kimete.humanoid(this) || Kimete.running(p) || isPassenger() || !onGround() || Math.abs(p.getY() - getY()) > 1.2) return false;
        KimePair pair = KimePair.get(MeleeStyles.of(p).armed ? "kage" : "uranage");
        if (pair == null) return false;
        setPosture(Posture.STAND);
        act(null);
        Later.run(level, 0, () -> {
            if (!isAlive() || !p.isAlive()) return;
            Melee.cancel(p);
            Kimete.start(level, p, this, pair);
        });
        return true;
    }

    /** 印は殴れば崩れる */
    private void breakWeave(ServerLevel level) {
        CastState c = CastState.of(this);
        if (c.phase != CastState.Phase.SIGNS && c.phase != CastState.Phase.CHARGE) return;
        // 組頭より上は、浅い傷なら二度に一度こらえる
        if (rank().deflect() > 0.7F && weaveBreaks++ % 2 == 1 && getLastDamageTaken() < getMaxHealth() * 0.06F) return;
        if (CastManager.interrupt(this)) {
            CombatState.hitstun(this, 14);
            voice("hurt", 0.8F);
        }
    }

    private float getLastDamageTaken() {
        return lastHurt;
    }

    private boolean substitute(LivingEntity foe, float amount) {
        if (substitutes <= 0 || held() || Mobility.hasIframes(this) || isInWater() || amount < Math.max(7F, getMaxHealth() * 0.26F) && amount < getHealth()) return false;
        if (random.nextFloat() > 0.55F + 0.35F * skill()) return false;
        if (!Mobility.substitute(this, foe)) return false;
        substitutes--;
        act(null);
        CastManager.cancel(this);
        ExchangeBrain b = ExchangeBrain.get(this);
        if (b != null) b.leave();
        voice("effort", 0.6F);
        startle = 6;
        return true;
    }

    /** 弾みで落ちた時、忍具を握ったままにしない */
    @Override
    public void die(DamageSource source) {
        boolean first = !dead;
        super.die(source);
        if (!first || level().isClientSide) return;
        LivingEntity t = getTarget();
        if (t != null) Ring.leave(t, this);
        act(null);
        LivingEntity by = getKillCredit();
        if (by instanceof ServerPlayer p) NinjaLogic.addExp(p, 2 + Math.round(shinobiLevel() * (profile().role() == ShinobiProfile.Role.CAPTAIN ? 2.4F : 0.8F)));
        boolean quiet = t == null;
        for (Shinobi s : comrades(18)) if (s.hasLineOfSight(this) && (!quiet || s.senses.facing(this, 0.1) || s.distanceToSqr(this) < 9)) s.fallen(this, by);
    }

    /** 目の前で仲間が倒れた */
    private void fallen(Shinobi friend, @Nullable LivingEntity by) {
        if (!(level() instanceof ServerLevel server) || Kimete.inside(this)) return;
        boolean chief = friend.profile().role() == ShinobiProfile.Role.CAPTAIN;
        Later.run(server, 2 + random.nextInt(4), () -> {
            if (!isAlive() || held()) return;
            voice("gasp", 0.9F);
            if (getTarget() == null && by != null && hostile(by)) {
                alarm(by, true);
                return;
            }
            float c = profile().temper().courage() - (chief ? 0.35F : 0F);
            if (random.nextFloat() < c) fury(160);
            else if (!acting() && getTarget() != null) act(dev.kiso.ninkai.entity.ai.Acts.flinch(this, getTarget()));
            if (chief) senses.shaken = true;
        });
    }

    // ------------------------------------------------------------ 倒れ方: 墨の煙と紙片になって消える

    @Override
    protected void tickDeath() {
        deathTime++;
        if (level().isClientSide || isRemoved()) return;
        if (deathTime == 11 && !Kimete.inside(this)) Fx.on(this, "people/chiri").range(48).send();
        if (deathTime >= 20) remove(Entity.RemovalReason.KILLED);
    }

    // ------------------------------------------------------------ 音

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return NkSounds.of(profile().build().voice() + "hurt");
    }

    @Override
    protected SoundEvent getDeathSound() {
        return NkSounds.of(profile().build().voice() + "death");
    }

    @Override
    public float getVoicePitch() {
        return voicePitch();
    }

    @Override
    protected float getSoundVolume() {
        return 0.9F;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        super.playStepSound(pos, state);
        boolean heavy = profile().build() == ShinobiProfile.Build.OO;
        // 影走りは足音を立てない。後ろの気配は、布の音だけで知る
        if (profile().role() == ShinobiProfile.Role.SHADOW) NkSounds.play(this, "people.kinu", 0.22F, 1F);
        else NkSounds.play(this, heavy ? "people.waraji_omoi" : "people.waraji", mood() == Mood.CALM ? 0.35F : 0.5F, 1F);
    }

    // ------------------------------------------------------------ 決まりごと

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity e) {
        return false; // 打ち合いは ExchangeBrain が受け持つ
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return home == null && getTarget() == null;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }

    @Override
    public boolean isPreventingPlayerRest(Player p) {
        return mood() == Mood.FIGHT || mood() == Mood.SEARCH;
    }

    @Override
    public float getWalkTargetValue(BlockPos pos, net.minecraft.world.level.LevelReader level) {
        return 0F;
    }

    /** 名札の名。組を束ねる者には人の名がある */
    public Component personalName() {
        if (hasCustomName() || profile().role() != ShinobiProfile.Role.CAPTAIN) return getDisplayName();
        return Component.translatable("people.ninkai.na." + typeId().getPath() + "." + Math.floorMod(seed(), 8));
    }

    /** 術を選ぶ時の候補。生まれ持った系統と、今のレベルで使える物だけ */
    public List<ShinobiProfile.Technique> techniques() {
        List<ShinobiProfile.Technique> out = new ArrayList<>();
        for (ShinobiProfile.Technique t : profile().arts().techniques()) {
            Jutsu j = t.jutsu();
            if (j != null && shinobiLevel() >= t.level() && (schools.contains(j.school()) || !profile().arts().schools().contains(j.school().name().toLowerCase(java.util.Locale.ROOT)))) out.add(t);
        }
        return out;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("Level", shinobiLevel());
        t.putInt("Seed", seed());
        NpcLook.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, npcLook()).ifSuccess(l -> t.put("Look", l));
        t.putString("Post", post);
        t.putInt("Substitutes", substitutes);
        t.putBoolean("Fled", fled);
        t.putBoolean("Introduced", introduced);
        if (!weapon.isEmpty()) t.put("Weapon", weapon.save(registryAccess()));
        if (home != null) t.put("Home", NbtUtils.writeBlockPos(home));
        if (leader != null) t.putUUID("Leader", leader);
        t.putIntArray("Schools", schools.stream().mapToInt(Enum::ordinal).toArray());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (!t.contains("Level")) {
            // /summon で種類だけ書かれた者
            RandomSource r = getRandom();
            entityData.set(SEED, r.nextInt());
            dress();
            chooseArts(profile(), r);
            if (getMainHandItem().isEmpty()) chooseWeapon(profile(), r);
            else weapon = getMainHandItem().copy();
            setShinobiLevel(profile().body().level().min());
            return;
        }
        entityData.set(LEVEL, Mth.clamp(t.getInt("Level"), 1, 100));
        entityData.set(SEED, t.getInt("Seed"));
        if (t.contains("Look")) NpcLook.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, t.get("Look")).ifSuccess(this::npcLook);
        else dress();
        post = t.getString("Post");
        substitutes = t.getInt("Substitutes");
        fled = t.getBoolean("Fled");
        introduced = t.getBoolean("Introduced");
        weapon = ItemStack.parseOptional(registryAccess(), t.getCompound("Weapon"));
        schools.clear();
        for (int i : t.getIntArray("Schools")) if (i >= 0 && i < School.values().length) schools.add(School.values()[i]);
        entityData.set(SCHOOL, (byte) (schools.isEmpty() ? -1 : schools.getFirst().ordinal()));
        if (t.hasUUID("Leader")) leader = t.getUUID("Leader");
        refresh(false);
        NbtUtils.readBlockPos(t, "Home").ifPresent(h -> station(h, post));
        drawWeapon();
    }

    /** ひと当て。見せ技が使う */
    public Hit strike(float power) {
        return Hit.by(this).damage((float) getAttributeValue(Attributes.ATTACK_DAMAGE) * power).from(position());
    }
}
