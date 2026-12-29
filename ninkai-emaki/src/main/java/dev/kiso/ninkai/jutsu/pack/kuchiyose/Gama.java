package dev.kiso.ninkai.jutsu.pack.kuchiyose;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Boss;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.joml.Vector3f;

/**
 * 蓮池の大蝦蟇。主に付いて歩き、雨を連れてまわる。主は背に乗れて、乗っている間は主の向くほうへ歩き、跳ぶ。
 * 保存されず、時が来るか、主がいなくなるか、傷つききれば、一礼して雨雲へ跳んで帰る。
 *
 * <p>動作は {@link Waza} ひとつと、それが始まった時刻だけで決まる。見る側は同じ時刻から模型の動きを流すので、途中から見た人にもずれない。
 * 大跳びの道のりも、動作と一緒に両側へ配った「跳ぶ先」から同じ式で出す。だから主が手綱を取っている時も、主の画面で滑らかに跳ぶ。
 */
public final class Gama extends PathfinderMob implements TraceableEntity, PlayerRideableJumping {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Gama>> TYPE = TYPES.register("ohgama", () -> EntityType.Builder.<Gama>of(Gama::new, MobCategory.MISC)
        .sized(3.7F, 3.9F).eyeHeight(3.5F).passengerAttachments(new Vec3(0, 2.95, -0.25)).fireImmune().noSave().noSummon().clientTrackingRange(10).updateInterval(2).build("ohgama"));

    /** 空から着く / 喉太鼓の三打ち / 舌が伸び始める・捕らえる・引き寄せ終わる・投げる / 地を蹴る・踏む / 傘の雫が飛び始める・終わる / 合唱の始まり・拍の間 / 雫の飛ぶ時間 */
    public static final int CHAKU = 22, TAIKO1 = 12, TAIKO2 = 19, TAIKO3 = 27, NOBIRU = 8, TORAE = 12, HIKU = 22, NAGERU = 30, KERU = 10, FUMU = 30, KASA_HAJIME = 16, KASA_OWARI = 37, UTA_HAJIME = 16, HAKU = 8, SIZUKU_T = 13;
    /** 雨の降る半径 / 舌の届く長さ / 地から口まで / 体の中心から口まで（いずれも一倍の時） */
    public static final double AME_R = 15, SITA_L = 13, KUTI_Y = 2.45, KUTI_Z = 3.15;

    /** 動作。atari=当たりの tick、owari=次に動けるまで */
    public enum Waza {
        NASHI(0, 0), KURU(CHAKU, 82), TAIKO(TAIKO3, 48), SITA(TORAE, 48), TOBU(FUMU, 52), KASA(KASA_HAJIME, 54), UTAU(UTA_HAJIME, 96);

        public final int atari, owari;

        Waza(int atari, int owari) {
            this.atari = atari;
            this.owari = owari;
        }

        public String clip() {
            return "ohgama/" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final int INOCHI = 1800;

    private static final EntityDataAccessor<Integer> NUSHI = SynchedEntityData.defineId(Gama.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> UGOKI = SynchedEntityData.defineId(Gama.class, EntityDataSerializers.INT);
    /** 大跳びの、踏み切りから着地までのずれ */
    private static final EntityDataAccessor<Vector3f> SAKI = SynchedEntityData.defineId(Gama.class, EntityDataSerializers.VECTOR3);

    @Nullable private JutsuContext ctx;
    @Nullable private LivingEntity emono, kutinaka;
    @Nullable private Vec3 toraeta;
    private int nokori = INOCHI, yasumi, sitaMade = 40, tobuMade = 60, kasaMade = 90, taikoMade, utaMade = 200, tsumari;

    public Gama(EntityType<? extends Gama> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 0);
        setPathfindingMalus(PathType.WATER_BORDER, 0);
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(EntityAttributeCreationEvent.class, e -> e.put(TYPE.get(), Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 160).add(Attributes.ARMOR, 8)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.STEP_HEIGHT, 1.6).add(Attributes.FOLLOW_RANGE, 32).build()));
    }

    /** 空から降ろす。一人に一匹 */
    static Gama yobu(JutsuContext ctx, Basho at, Vec3 f) {
        for (Gama old : ctx.level.getEntitiesOfClass(Gama.class, ctx.caster.getBoundingBox().inflate(96), g -> g.isAlive() && g.getOwner() == ctx.caster)) old.kaeru();
        Gama g = new Gama(TYPE.get(), ctx.level);
        g.ctx = ctx;
        g.entityData.set(NUSHI, ctx.caster.getId());
        g.getAttribute(Attributes.SCALE).setBaseValue(at.scale());
        g.refreshDimensions();
        g.setHealth(g.getMaxHealth());
        g.moveTo(at.pos().x, at.pos().y, at.pos().z, (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG), 0);
        g.kaku(g.getYRot());
        g.hajimeru(Waza.KURU);
        ctx.level.addFreshEntity(g);
        return g;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(NUSHI, -1);
        b.define(UGOKI, 0);
        b.define(SAKI, new Vector3f());
    }

    // ------------------------------------------------------------ 読む（両サイド）

    @Nullable
    @Override
    public Entity getOwner() {
        int id = entityData.get(NUSHI);
        return id < 0 ? null : level().getEntity(id);
    }

    public Waza waza() {
        return Waza.values()[Math.min(6, entityData.get(UGOKI) & 7)];
    }

    /** いまの動作が始まってからの tick */
    public int keika() {
        // クライアントの時計は少し遅れていることがある。まだ来ていない時刻は 0 とみなす
        int t = (int) (level().getGameTime() - (entityData.get(UGOKI) >>> 3) & 0xFFFFFFF);
        return t > 0x7FFFFFF ? 0 : t;
    }

    /** 動作が替わったことを知るための値 */
    public int ugoki() {
        return entityData.get(UGOKI);
    }

    // ------------------------------------------------------------ 降りる場所

    /** 降りる場所と大きさ。狭い所では小さな蝦蟇になる */
    record Basho(Vec3 pos, float scale) {}

    @Nullable
    static Basho basho(JutsuContext ctx, Vec3 center, Vec3 f, double dist, boolean small) {
        for (float s : small ? new float[] {1, 0.7F, 0.45F} : new float[] {1}) {
            for (double d : new double[] {dist, dist - 1.4, dist + 1.6, dist - 2.8}) {
                for (int a : new int[] {0, 24, -24, 50, -50, 85, -85}) {
                    Vec3 p = ctx.ground(center.add(f.scale(d).yRot(a * Mth.DEG_TO_RAD)).add(0, 0.5, 0), 4, 9);
                    if (p == null) continue;
                    for (double up = 0; up <= 1.51; up += 0.5) {
                        AABB box = TYPE.get().getDimensions().scale(s).makeBoundingBox(p.add(0, up + 0.02, 0)).deflate(0.2, 0, 0.2);
                        if (aiteiru(ctx, box)) return new Basho(p.add(0, up, 0), s);
                    }
                }
            }
        }
        return null;
    }

    /** 体が入るか。葉はかき分けられるので数えない */
    private static boolean aiteiru(JutsuContext ctx, AABB box) {
        Level l = ctx.level;
        if (!l.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) return false;
        boolean leaves = Terrain.by(ctx).canDestroy();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY - 0.01, box.maxZ))) {
            var s = l.getBlockState(p);
            if (s.isAir() || leaves && s.is(BlockTags.LEAVES)) continue;
            for (AABB b : s.getCollisionShape(l, p).toAabbs()) if (b.move(p).intersects(box)) return false;
        }
        return true;
    }

    /** 枝葉をかき分ける。葉はしばらくして戻る */
    private void wakeru(AABB box) {
        if (ctx == null || !Terrain.by(ctx).canDestroy()) return;
        List<Terrain.Dab> gone = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (level().getBlockState(p).is(BlockTags.LEAVES)) gone.add(new Terrain.Dab(p.immutable(), null, 0));
        }
        if (!gone.isEmpty()) Terrain.by(ctx).lasting(260).spreadSpeed(64).debris(6, 0.2F).paint(position(), gone);
    }

    // ------------------------------------------------------------ 乗る

    @Override
    protected InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (p != getOwner() || isVehicle() || p.isSecondaryUseActive() || waza() == Waza.KURU || !isAlive()) return super.mobInteract(p, hand);
        if (!level().isClientSide && p.startRiding(this)) NkSounds.play(level(), position().add(0, 3 * getScale(), 0), "kuchiyose.ohgama.kero", 1.2F, 0.9F);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p && p == getOwner() ? p : null;
    }

    @Override
    protected void tickRidden(Player p, Vec3 input) {
        super.tickRidden(p, input);
        if (waza() != Waza.NASHI) return;
        // 大きな体なので、主の向くほうへ、ゆっくり向き直る
        setRot(Mth.approachDegrees(getYRot(), p.getYRot(), 7), 0);
        yRotO = yBodyRot = yHeadRot = getYRot();
    }

    @Override
    protected Vec3 getRiddenInput(Player p, Vec3 input) {
        return waza() != Waza.NASHI ? Vec3.ZERO : new Vec3(p.xxa * 0.4F, 0, p.zza <= 0 ? p.zza * 0.4F : p.zza);
    }

    @Override
    protected float getRiddenSpeed(Player p) {
        return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.8F;
    }

    @Override
    public boolean canJump() {
        return isAlive() && waza() == Waza.NASHI && (onGround() || isInWater());
    }

    @Override
    public void onPlayerJump(int power) {}

    @Override
    public void handleStartJump(int power) {
        if (level().isClientSide || !canJump() || ctx == null || !(getControllingPassenger() instanceof Player p)) return;
        double d = 5 + 13 * Mth.clamp(power, 0, 100) / 100.0;
        Vec3 f = Vec3.directionFromRotation(0, p.getYRot()), to = ctx.groundOr(position().add(f.scale(d)).add(0, 4, 0), 8, 16);
        kaku(p.getYRot());
        tobu(to);
    }

    @Override
    public void handleStopJump() {}

    /** この tick に大跳びで進むぶん。跳んでいなければ null。両側で同じ式 */
    @Nullable
    private Vec3 tobi() {
        int t = keika() - KERU, n = Waza.TOBU.atari - KERU;
        if (waza() != Waza.TOBU || t < 0 || t >= n) return null;
        Vector3f to = entityData.get(SAKI);
        double far = Math.sqrt(to.x * to.x + to.z * to.z), h = (3.2 + far * 0.24) * Math.max(0.6, getScale());
        double a = (double) t / n, b = (double) (t + 1) / n;
        return new Vec3(to.x / n, to.y / n + 4 * h * (b * (1 - b) - a * (1 - a)), to.z / n);
    }

    @Override
    public void travel(Vec3 input) {
        Vec3 v = isControlledByLocalInstance() ? tobi() : null;
        if (v == null) {
            super.travel(input);
            return;
        }
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        // 終わりは、そのまま落ちる
        setDeltaMovement(new Vec3(v.x * 0.3, Math.min(0, v.y), v.z * 0.3));
        resetFallDistance();
        calculateEntityAnimation(false);
    }

    // ------------------------------------------------------------ 考える

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
            }
        };
    }

    private void hajimeru(Waza w) {
        entityData.set(UGOKI, (int) (level().getGameTime() & 0xFFFFFFF) << 3 | w.ordinal());
        getNavigation().stop();
    }

    private Vec3 mae() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    /** 口の前 */
    private Vec3 kuti() {
        return position().add(mae().scale(KUTI_Z * getScale())).add(0, KUTI_Y * getScale(), 0);
    }

    private double saki(LivingEntity e) {
        return Math.max(0, e.position().subtract(position()).horizontalDistance() - e.getBbWidth() / 2);
    }

    private void muku(Vec3 to, float max) {
        Vec3 d = to.subtract(position());
        if (d.horizontalDistanceSqr() < 0.01 || isVehicle()) return;
        kaku(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), max));
    }

    private void kaku(float yaw) {
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private void fx(String part, Vec3 at, float... params) {
        Fx.on(this, "kuchiyose/ohgama/" + part).pos(at).dir(mae()).scale(getScale()).params(params).range(96).send();
    }

    private void oto(String id, float vol, float pitch) {
        NkSounds.play(level(), position().add(0, 2 * getScale(), 0), "kuchiyose.ohgama." + id, vol, pitch);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive()) return;
        Entity o = getOwner();
        if (ctx == null || !(o instanceof LivingEntity nushi) || !nushi.isAlive() || nushi.level() != level() || --nokori <= 0) {
            kaeru();
            return;
        }
        if (isInWater() && getFluidHeight(FluidTags.WATER) > 1.5 * getScale()) setDeltaMovement(getDeltaMovement().add(0, 0.07, 0));
        if (tickCount % 20 == 1) ame();
        yasumi--;
        sitaMade--;
        tobuMade--;
        kasaMade--;
        taikoMade--;
        utaMade--;
        Waza w = waza();
        if (w != Waza.NASHI) {
            waza(w, keika());
            return;
        }
        if (horizontalCollision && tickCount % 8 == 0) wakeru(getBoundingBox().inflate(0.7, 0, 0.7));
        if (tickCount % 8 == 0) emono = sagasu(nushi);
        if (tickCount % 30 == 0) hikitsukeru(nushi);
        if (emono != null && emono.isAlive() && emono.level() == level()) tatakau(emono);
        else if (utaMade <= 0 && kizutuita() && yasumi <= 0) utau();
        else if (!isVehicle()) tsuiteiku(nushi);
    }

    /** 雨。火を消し、敵を濡らす */
    private void ame() {
        fx("ame", position());
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(AME_R * getScale(), 6, AME_R * getScale()), e -> e.isAlive() && e != this)) {
            if (e.isOnFire() && (e == getOwner() || Allies.isAlly(this, e))) e.clearFire();
            if (teki(e)) NkEffects.apply(e, NkEffects.WET, 50, this);
        }
    }

    private boolean teki(LivingEntity e) {
        return e != this && e.isAlive() && !e.isSpectator() && e.level() == level() && e.distanceToSqr(this) < 26 * 26 && Allies.canHarm(this, e);
    }

    private boolean kizutuita() {
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(9), e -> e != this && e.isAlive())) {
            if ((e == getOwner() || Allies.canHelp(this, e)) && e.getHealth() < e.getMaxHealth() * 0.9F) return true;
        }
        return false;
    }

    /** 主を狙う者、主が狙う者、近くの魔物の順に */
    @Nullable
    private LivingEntity sagasu(LivingEntity nushi) {
        if (nushi instanceof Mob m && m.getTarget() != null && teki(m.getTarget())) return m.getTarget();
        LivingEntity by = nushi.getLastHurtByMob(), to = nushi.getLastHurtMob();
        if (by != null && nushi.tickCount - nushi.getLastHurtByMobTimestamp() < 200 && teki(by)) return by;
        if (to != null && nushi.tickCount - nushi.getLastHurtMobTimestamp() < 200 && teki(to)) return to;
        LivingEntity best = null;
        double least = Double.MAX_VALUE;
        for (LivingEntity e : Targets.sphere(this, level(), position().add(0, 1, 0), 20)) {
            boolean waru = e instanceof Enemy || e instanceof Mob m && (m.getTarget() == nushi || m.getTarget() == this);
            if (!waru || !teki(e) || !Targets.lineOfSight(level(), getEyePosition(), e)) continue;
            double d = e.distanceToSqr(this) * (e == emono ? 0.6 : 1);
            if (d < least) {
                least = d;
                best = e;
            }
        }
        return best;
    }

    /** 主を狙っている者の目を、自分へ向けさせる */
    private void hikitsukeru(LivingEntity nushi) {
        for (Mob m : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(12), m -> m.getTarget() == nushi && m.getMaxHealth() <= 100 && Allies.canHarm(this, m))) {
            if (random.nextFloat() < 0.6F && m.canAttack(this)) m.setTarget(this);
        }
    }

    private void tatakau(LivingEntity e) {
        double d = saki(e), s = getScale();
        boolean todoku = Math.abs(e.getY() - getY()) < 5 * s, mieru = Targets.lineOfSight(level(), position().add(0, 3 * s, 0), e);
        muku(e.position(), 7);
        boolean shoumen = Targets.angleTo(position(), mae(), e.getBoundingBox()) < (isVehicle() ? 50 : 24);
        if (yasumi <= 0 && todoku && mieru) {
            int kazu = Targets.sphere(this, level(), position().add(0, 1, 0), 8 * s).size();
            if (kazu >= 3 && kasaMade <= 0) {
                kasaMade = 260;
                hajimeru(Waza.KASA);
                fx("kasa", position());
                return;
            }
            if (d < 7.5 * s && taikoMade <= 0 && (kazu >= 2 || d < 3.8 * s)) {
                taikoMade = 110;
                hajimeru(Waza.TAIKO);
                return;
            }
            if (shoumen && d > 2.6 * s && d < SITA_L * s && sitaMade <= 0) {
                sitaMade = 120;
                hajimeru(Waza.SITA);
                Fx.on(this, "kuchiyose/ohgama/sita").pos(kuti()).dir(mae()).target(e).scale(getScale()).range(96).send();
                return;
            }
            if (!isVehicle() && d > 5 * s && d < 19 && tobuMade <= 0 && onGround()) {
                tobuMade = 150;
                tobu(e.position());
                return;
            }
            if (d < 7.5 * s && taikoMade <= 40) {
                taikoMade = 110;
                hajimeru(Waza.TAIKO);
                return;
            }
        }
        if (isVehicle()) return;
        if (todoku && d < 3.2 * s) getNavigation().stop();
        else aruku(e, d, 2.8 * s);
    }

    private void utau() {
        utaMade = 340;
        hajimeru(Waza.UTAU);
    }

    /** to へ跳んで踏みつぶす。届くのは 19 まで */
    private void tobu(Vec3 to) {
        Vec3 d = to.subtract(position());
        double far = d.horizontalDistance();
        if (far > 19) d = new Vec3(d.x * 19 / far, d.y, d.z * 19 / far);
        if (ctx != null) d = ctx.groundOr(position().add(d).add(0, 1.5, 0), 3, 10).subtract(position());
        entityData.set(SAKI, d.toVector3f());
        hajimeru(Waza.TOBU);
        Fx.on(this, "kuchiyose/ohgama/tobu").pos(position()).dir(mae()).target(position().add(d)).scale(getScale()).range(96).send();
    }

    private void tsuiteiku(LivingEntity nushi) {
        double d = saki(nushi);
        if (d > 7) {
            aruku(nushi, d, 5);
            return;
        }
        getNavigation().stop();
        tsumari = 0;
        if (d > 2.5) getLookControl().setLookAt(nushi, 4, 30);
        // 暇な時も、ときどき雨蛙が歌う
        if (utaMade <= -500) utau();
    }

    /** 歩いて近づく。道が無い時・遠い時は、跳んでいく */
    private void aruku(LivingEntity to, double d, double stop) {
        if (tickCount % 10 == 0 || getNavigation().isDone()) {
            boolean ok = getNavigation().moveTo(to, 1);
            boolean stuck = !ok || getNavigation().getPath() != null && !getNavigation().getPath().canReach() && d > stop + 2 || walkDist - walkDistO < 0.01F;
            tsumari = stuck ? tsumari + 1 : Math.max(0, tsumari - 1);
        }
        if (tobuMade > 60 || !onGround() || ctx == null || d < 6 || tsumari < 5 && d < 15) return;
        tsumari = 0;
        tobuMade = 120;
        Vec3 from = position().subtract(to.position()).multiply(1, 0, 1).normalize();
        if (d > 40) {
            // はぐれたら、空から降りなおす
            Basho b = basho(ctx, to.position(), from, 6, false);
            if (b == null) return;
            teleportTo(b.pos().x, b.pos().y, b.pos().z);
            hajimeru(Waza.KURU);
            Fx.on(this, "kuchiyose/ohgama/yobu").pos(b.pos()).dir(mae()).scale(getScale()).range(96).send();
            return;
        }
        muku(to.position(), 180);
        tobu(to.position().add(from.scale(3.5)));
    }

    // ------------------------------------------------------------ 動作

    private void waza(Waza w, int t) {
        double s = getScale();
        if (w != Waza.TOBU && w != Waza.KURU) setDeltaMovement(getDeltaMovement().multiply(0.3, 1, 0.3));
        if (emono != null && emono.isAlive() && (w == Waza.SITA && t < NOBIRU || w == Waza.TAIKO && t < TAIKO2)) muku(emono.position(), 7);
        switch (w) {
            case KURU -> {
                if (t == w.atari) fumu(6 * s, 0.50F, true);
                if (t == 56) {
                    oto("geko", 3.2F, 1);
                    fx("geko", kuti());
                }
            }
            case TAIKO -> {
                if (t == TAIKO1 || t == TAIKO2) taiko(t == TAIKO1 ? 0 : 1, 5.5 * s, 0.07F, 0.35);
                if (t == w.atari) taiko(2, 9.5 * s, 0.26F, 1.3);
            }
            case SITA -> sita(t, s);
            case TOBU -> {
                if (t == KERU) oto("tobu", 2.6F, 1);
                if (t == w.atari) fumu(5 * s, 0.38F, false);
            }
            case KASA -> {
                if (t >= w.atari && t < KASA_OWARI && (t - w.atari) % 3 == 0) sizuku((t - w.atari) / 3, s);
            }
            case UTAU -> {
                if (t >= w.atari && t < 88 && (t - w.atari) % HAKU == 0) uta((t - w.atari) / HAKU, s);
            }
            default -> { }
        }
        if (t >= w.owari) {
            hajimeru(Waza.NASHI);
            yasumi = 10 + random.nextInt(12);
        }
    }

    /** 降りた足もと */
    private void fumu(double r, float share, boolean kuru) {
        if (ctx == null) return;
        Vec3 at = position();
        wakeru(getBoundingBox().inflate(0.5));
        fx("tyakuti", ctx.groundOr(at.add(0, 0.6, 0), 1, 3), kuru ? 1 : 0.72F);
        for (LivingEntity e : Targets.sphere(this, level(), at.add(0, 0.6, 0), r)) {
            double near = 1 - Mth.clamp(saki(e) / r, 0, 1);
            Hit.of(ctx).via(this).share(share * (float) (0.7 + 0.3 * near)).from(at).knockback(0.7 + 0.6 * near).launch(0.45 + 0.35 * near).heavy().hitstop(kuru ? 5 : 4).stagger(kuru ? 34 : 24).effect(NkEffects.WET, 100).apply(e);
        }
        Terrain.by(ctx).lasting(260).debris(kuru ? 20 : 12, 0.4F).crater(at, (kuru ? 2.6 : 2.0) * getScale(), 0.7);
    }

    private void taiko(int i, double r, float share, double push) {
        if (ctx == null) return;
        Vec3 at = position().add(mae().scale(1.6 * getScale())).add(0, 1.4 * getScale(), 0);
        fx("taiko", at, i);
        for (LivingEntity e : Targets.sphere(this, level(), at, r)) {
            if (!Targets.lineOfSight(level(), at.add(0, 1, 0), e)) continue;
            Hit h = Hit.of(ctx).via(this).share(share).from(position()).knockback(push).launch(i == 2 ? 0.34 : 0.05).hitstop(i == 2 ? 4 : 1);
            if (i == 2) h.heavy().stagger(30);
            h.apply(e);
        }
    }

    /** 舌: 捕らえる → 口もとへ引き寄せる → 首を振って投げる */
    private void sita(int t, double s) {
        if (ctx == null) return;
        if (t == Waza.SITA.atari) {
            LivingEntity e = emono;
            kutinaka = null;
            if (e == null || !teki(e) || saki(e) > (SITA_L + 1.5) * s || !Targets.lineOfSight(level(), kuti(), e)) return;
            boolean ok = Hit.of(ctx).via(this).share(0.10F).from(kuti()).hitstop(3).stagger(22).apply(e).landed();
            if (!ok || Boss.is(e) || e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 0.95 || e.getBbWidth() > 2.2F) return;
            kutinaka = e;
            toraeta = e.position();
            return;
        }
        LivingEntity e = kutinaka;
        if (e == null) return;
        if (!e.isAlive() || e.level() != level() || toraeta == null) {
            kutinaka = null;
            return;
        }
        if (t < NAGERU) {
            // 引かれる間は、少し浮いて弧を描く。口もとでは首の振りに付いていく
            float u = Mth.clamp((t - Waza.SITA.atari) / (float) (HIKU - Waza.SITA.atari), 0, 1), k = u * u * (3 - 2 * u);
            float furu = t <= 24 ? 0 : t <= 27 ? (t - 24) / 3F * -26 : -26;
            Vec3 goal = position().add(Vec3.directionFromRotation(0, getYRot() + furu).scale((KUTI_Z + 0.5) * s)).add(0, KUTI_Y * s - e.getBbHeight() * 0.55, 0);
            Vec3 p = toraeta.lerp(goal, k).add(0, 0.9 * Math.sin(Math.PI * u), 0), v = p.subtract(e.position());
            e.setDeltaMovement(v.length() > 2.2 ? v.normalize().scale(2.2) : v);
            e.resetFallDistance();
            e.hurtMarked = true;
            return;
        }
        if (t == NAGERU) {
            kutinaka = null;
            Vec3 f = mae(), d = new Vec3(-f.z, 0, f.x).scale(0.85).add(f.scale(0.75)).normalize();
            fx("nageru", kuti());
            Hit.of(ctx).via(this).share(0.30F).from(position()).dir(d).push(d.scale(1.45).add(0, 0.72, 0)).heavy().hitstop(3).stagger(20).apply(e);
        }
    }

    /** 傘の雫。三 tick ごとに四粒。二粒は敵のいる所へ、二粒は渦なりに散る */
    private void sizuku(int i, double s) {
        if (ctx == null) return;
        Vec3 o = position();
        List<LivingEntity> ts = Targets.sphere(this, level(), o.add(0, 1, 0), 14 * s);
        float[] to = new float[13];
        to[0] = i;
        for (int j = 0; j < 4; j++) {
            Vec3 p;
            if (j < 2 && !ts.isEmpty()) {
                LivingEntity e = ts.get((i * 2 + j) % ts.size());
                p = e.position().add(e.getDeltaMovement().multiply(SIZUKU_T * 0.6, 0, SIZUKU_T * 0.6)).add((random.nextDouble() - 0.5) * 0.8, 0, (random.nextDouble() - 0.5) * 0.8);
            } else {
                double a = i * 2.05 + j * Math.PI * 0.5, r = (4.5 + 7.5 * random.nextDouble()) * s;
                p = o.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            }
            Vec3 g = ctx.groundOr(p.add(0, 1.2, 0), 3, 8), d = g.subtract(o);
            to[1 + j * 3] = (float) d.x;
            to[2 + j * 3] = (float) d.y;
            to[3 + j * 3] = (float) d.z;
            ctx.later(SIZUKU_T, () -> {
                for (LivingEntity e : ctx.enemies(g.add(0, 0.6, 0), 1.7)) Hit.of(ctx).via(this).share(0.075F).from(g).knockback(0.25).launch(0.22).hitstop(1).every("ohgama_sizuku", 4).effect(NkEffects.WET, 100).apply(e);
            });
        }
        fx("sizuku", o, to);
    }

    /** 雨蛙の輪唱。一拍ごとに、味方の傷を少し癒す */
    private void uta(int i, double s) {
        fx("utau", position(), i);
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(9 * s, 4, 9 * s), LivingEntity::isAlive)) {
            if (e == this || e == getOwner() || Allies.canHelp(this, e)) e.heal(1);
        }
    }

    // ------------------------------------------------------------ 傷つく・帰る

    @Override
    public boolean isInvulnerableTo(DamageSource d) {
        if (d.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.isInvulnerableTo(d);
        return d.is(DamageTypeTags.IS_FALL) || d.is(DamageTypeTags.IS_DROWNING) || d.is(DamageTypes.IN_WALL) || d.is(DamageTypes.CACTUS) || d.is(DamageTypes.SWEET_BERRY_BUSH)
            || waza() == Waza.KURU && keika() < Waza.KURU.atari || d.getEntity() != null && d.getEntity() != this && !Allies.canHarm(d.getEntity(), this) || super.isInvulnerableTo(d);
    }

    /** 雨雲へ帰る。時が来た時・主がいなくなった時・もう一匹呼んだ時 */
    void kaeru() {
        if (isAlive()) {
            setHealth(0);
            die(damageSources().generic());
        }
    }

    @Override
    public void die(DamageSource d) {
        boolean was = dead;
        super.die(d);
        if (!was && dead && !level().isClientSide) {
            ejectPassengers();
            setDeltaMovement(Vec3.ZERO);
            fx("kaeru", ctx == null ? position() : ctx.groundOr(position().add(0, 0.5, 0), 1, 6));
        }
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= 52 && !level().isClientSide) remove(RemovalReason.KILLED);
    }

    @Override
    protected void dropAllDeathLoot(ServerLevel l, DamageSource d) {}

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Nullable
    @Override
    protected SoundEvent getHurtSound(DamageSource d) {
        return null;
    }

    @Nullable
    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    protected void playStepSound(BlockPos p, net.minecraft.world.level.block.state.BlockState s) {}

    @Override
    protected int decreaseAirSupply(int air) {
        return air;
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
    protected void doPush(Entity e) {
        // 主と仲間は、脇をすり抜けられる
        if (!Allies.isAlly(this, e)) super.doPush(e);
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }
}
