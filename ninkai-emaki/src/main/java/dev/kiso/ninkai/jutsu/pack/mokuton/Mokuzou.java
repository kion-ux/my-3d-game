package dev.kiso.ninkai.jutsu.pack.mokuton;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.combat.Hit;
import dev.kiso.ninkai.combat.Targets;
import dev.kiso.ninkai.combat.effect.NkEffects;
import dev.kiso.ninkai.combat.terrain.Terrain;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.jutsu.JutsuContext;
import dev.kiso.ninkai.sound.NkSounds;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 鉈彫りの木像。主のそばを離れず、寄る敵を年輪の拳で殴り、主が打たれると間へ入って両手を広げる。傷つくほど削れて細くなり、
 * 倒れるか時が来ると根を張って周りの敵を縛り、頭に双葉を出して土へ還る。保存されない。
 *
 * <p>動作は {@link Waza} と、それが始まった時刻だけで決まる。見る側は同じ時刻から模型の動きを流す。
 */
public final class Mokuzou extends PathfinderMob implements TraceableEntity {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Mokuzou>> TYPE = TYPES.register("mokuzou", () -> EntityType.Builder.<Mokuzou>of(Mokuzou::new, MobCategory.MISC)
        .sized(1.3F, 2.4F).eyeHeight(2.0F).noSave().noSummon().clientTrackingRange(8).updateInterval(2).build("mokuzou"));

    /** 動作。atari=当たりの tick、owari=次に動けるまで */
    public enum Waza {
        NASHI(0, 0), OKIRU(0, 52), NAGURU(8, 22), NAGURU_L(8, 22), FURU(12, 32), TATE(4, 44);

        public final int atari, owari;

        Waza(int atari, int owari) {
            this.atari = atari;
            this.owari = owari;
        }

        public String clip() {
            return "mokuzou/" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 立っている長さ（45秒）と、根を張ってから土へ還るまで */
    public static final int INOCHI = 900, NE = 84;
    /** 根が届く広さ / 縛る長さ */
    public static final double NEHABA = 5.5;
    public static final int SHIBARU = 70;
    private static final float[] KEZURE = {0.78F, 0.56F, 0.36F, 0.17F};

    private static final EntityDataAccessor<Integer> NUSHI = SynchedEntityData.defineId(Mokuzou.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> UGOKI = SynchedEntityData.defineId(Mokuzou.class, EntityDataSerializers.INT);

    @Nullable private JutsuContext ctx;
    @Nullable private LivingEntity emono;
    private int nokori = INOCHI, kezure, yasumi, tateMade = 40, te, nemuri; // 術ではなく像一体ごとの状態

    public Mokuzou(EntityType<? extends Mokuzou> type, Level level) {
        super(type, level);
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(EntityAttributeCreationEvent.class, e -> e.put(TYPE.get(), Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 70).add(Attributes.ARMOR, 5)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.85).add(Attributes.MOVEMENT_SPEED, 0.29).add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.FOLLOW_RANGE, 24).build()));
    }

    /** 術者の斜め前。狭ければ近くへ、だめなら横や後ろ */
    @Nullable
    static Vec3 basho(JutsuContext ctx, Vec3 f) {
        Vec3 me = ctx.caster.position();
        for (int a : new int[] {30, -30, 60, -60, 0, 100, -100, 180}) for (double d : new double[] {3.7, 3.0, 2.2}) {
            Vec3 p = ctx.ground(me.add(f.scale(d).yRot(a * Mth.DEG_TO_RAD)).add(0, 0.6, 0), 2, 4);
            if (p == null) continue;
            var box = TYPE.get().getDimensions().makeBoundingBox(p.add(0, 0.02, 0)).deflate(0.08, 0, 0.08);
            if (ctx.level.noCollision(box) && !ctx.level.containsAnyLiquid(box) && Targets.clear(ctx.level, ctx.caster.getEyePosition(), p.add(0, 1.4, 0), ctx.caster)) return p;
        }
        return null;
    }

    /** 一人に一体。前の像は土へ還る */
    static Mokuzou okosu(JutsuContext ctx, Vec3 at, Vec3 face) {
        for (Mokuzou old : ctx.level.getEntitiesOfClass(Mokuzou.class, ctx.caster.getBoundingBox().inflate(96), h -> h.isAlive() && h.getOwner() == ctx.caster)) old.kaeru();
        Mokuzou m = new Mokuzou(TYPE.get(), ctx.level);
        m.ctx = ctx;
        m.entityData.set(NUSHI, ctx.caster.getId());
        m.setHealth(m.getMaxHealth());
        float yaw = (float) (Mth.atan2(-face.x, face.z) * Mth.RAD_TO_DEG);
        m.moveTo(at.x, at.y, at.z, yaw, 0);
        m.kaku(yaw);
        m.hajimeru(Waza.OKIRU);
        ctx.level.addFreshEntity(m);
        return m;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(NUSHI, -1);
        b.define(UGOKI, 0);
    }

    // ------------------------------------------------------------ 読む（両サイド）

    @Nullable
    @Override
    public Entity getOwner() {
        int id = entityData.get(NUSHI);
        return id < 0 ? null : level().getEntity(id);
    }

    public Waza waza() {
        return Waza.values()[Math.min(entityData.get(UGOKI) & 7, Waza.values().length - 1)];
    }

    /** いまの動作が始まってからの tick。見る側の時計が少し遅れていれば 0 */
    public int keika() {
        int t = (int) (level().getGameTime() - (entityData.get(UGOKI) >>> 3) & 0xFFFFFFF);
        return t > 0x7FFFFFF ? 0 : t;
    }

    /** 動作が替わったことを知るための値 */
    public int ugoki() {
        return entityData.get(UGOKI);
    }

    /** 根を張り始めてからの tick */
    public int nemuri() {
        return nemuri;
    }

    /** 削れた段 0..4 */
    public int kezure() {
        float q = getHealth() / getMaxHealth();
        int n = 0;
        while (n < KEZURE.length && q <= KEZURE[n]) n++;
        return n;
    }

    // ------------------------------------------------------------ 考える

    /** 首と胴は一つ。止まっている間も、体の向きを遅らせない */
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
        return Vec3.directionFromRotation(0, yBodyRot);
    }

    private double saki(LivingEntity e) {
        return Math.max(0, e.position().subtract(position()).horizontalDistance() - e.getBbWidth() / 2);
    }

    private void muku(Vec3 to, float max) {
        Vec3 d = to.subtract(position());
        if (d.horizontalDistanceSqr() > 0.01) kaku(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), max));
    }

    private void kaku(float yaw) {
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive()) return;
        if (ctx == null || !(getOwner() instanceof LivingEntity nushi) || !nushi.isAlive() || nushi.level() != level() || --nokori <= 0) {
            kaeru();
            return;
        }
        int n = kezure();
        if (n > kezure) {
            Fx.on(this, "mokuton/mokujin/kezure").params(n).dir(mae()).send();
            NkSounds.play(level(), position().add(0, 1.4, 0), "mokuton.mokujin.kezure", 1.3F, 1);
        }
        kezure = n;
        tateMade--;
        yasumi--;
        Waza w = waza();
        if (w != Waza.NASHI) {
            int t = keika();
            setDeltaMovement(getDeltaMovement().multiply(0.4, 1, 0.4));
            if (t < w.atari - 2 && emono != null && emono.isAlive()) muku(emono.position(), 16);
            if (t == w.atari && w.atari > 0) ataru(w, nushi);
            if (w == Waza.TATE && t < 38 && t % 5 == 0) mamoru(nushi);
            if (t >= w.owari) {
                hajimeru(Waza.NASHI);
                yasumi = 4 + random.nextInt(8);
            }
            return;
        }
        if (tickCount % 6 == 0) emono = sagasu(nushi);
        if (tateMade <= 0 && tate(nushi)) return;
        if (emono != null && emono.isAlive() && emono.level() == level() && emono.distanceToSqr(nushi) < 16 * 16) tatakau(emono);
        else tsuiteiku(nushi);
    }

    private boolean teki(@Nullable LivingEntity e) {
        return e != null && e != this && e.isAlive() && !e.isSpectator() && e.level() == level() && e.distanceToSqr(this) < 20 * 20 && Allies.canHarm(this, e);
    }

    /** 主を狙う者、主が狙う者、近くの魔物の順に */
    @Nullable
    private LivingEntity sagasu(LivingEntity nushi) {
        if (nushi instanceof Mob m && teki(m.getTarget())) return m.getTarget();
        LivingEntity by = nushi.getLastHurtByMob(), to = nushi.getLastHurtMob();
        if (by != null && nushi.tickCount - nushi.getLastHurtByMobTimestamp() < 160 && teki(by)) return by;
        if (to != null && nushi.tickCount - nushi.getLastHurtMobTimestamp() < 160 && teki(to)) return to;
        LivingEntity best = null;
        double least = Double.MAX_VALUE;
        for (LivingEntity e : Targets.sphere(this, level(), nushi.position().add(0, 1, 0), 13)) {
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

    /** 主が打たれた。敵との間へ跳びこみ、両手を広げる */
    private boolean tate(LivingEntity nushi) {
        LivingEntity by = nushi.getLastHurtByMob();
        if (!teki(by) || nushi.tickCount - nushi.getLastHurtByMobTimestamp() > 8 || distanceToSqr(nushi) > 9 * 9) return false;
        Vec3 way = by.position().subtract(nushi.position()).multiply(1, 0, 1);
        if (way.lengthSqr() < 0.3) return false;
        Vec3 p = ctx.ground(nushi.position().add(way.normalize().scale(Math.min(1.9, way.length() * 0.6))).add(0, 0.6, 0), 2, 3);
        if (p != null && level().noCollision(this, getDimensions(getPose()).makeBoundingBox(p.add(0, 0.02, 0)).deflate(0.08, 0, 0.08))) {
            if (distanceToSqr(p) > 0.8) {
                Fx.at((ServerLevel) level(), "mokuton/mokujin/ashi", position()).dir(p.subtract(position())).params(2).send();
                teleportTo(p.x, p.y, p.z);
            }
        }
        emono = by;
        muku(by.position(), 180);
        hajimeru(Waza.TATE);
        tateMade = 170;
        Fx.on(this, "mokuton/mokujin/tate").dir(mae()).range(64).send();
        NkSounds.play(level(), position().add(0, 1.4, 0), "mokuton.mokujin.tate", 1.8F, 1);
        return true;
    }

    /** 盾の間は、主の傷が浅くなり、敵の目がこちらを向く */
    private void mamoru(LivingEntity nushi) {
        if (distanceToSqr(nushi) < 5 * 5) nushi.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 12, 1, false, false, true), this);
        for (Mob m : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(9), m -> m.getTarget() == nushi && m.getMaxHealth() <= 100 && Allies.canHarm(this, m))) if (m.canAttack(this)) m.setTarget(this);
    }

    private void tatakau(LivingEntity e) {
        double d = saki(e);
        boolean todoku = Math.abs(e.getY() - getY()) < 2.2;
        muku(e.position(), 14);
        if (todoku && d < 2.3) {
            getNavigation().stop();
            if (yasumi > 0) return;
            te = (te + 1) % 3;
            hajimeru(te == 0 ? Waza.FURU : te == 1 ? Waza.NAGURU : Waza.NAGURU_L);
            return;
        }
        if (tickCount % 6 == 0 || getNavigation().isDone()) getNavigation().moveTo(e, 1.25);
    }

    private void tsuiteiku(LivingEntity nushi) {
        double d = saki(nushi);
        if (d > 22) {
            // 離れすぎた。土をくぐって、また背中へ
            Vec3 f = nushi.getLookAngle().multiply(1, 0, 1), p = ctx.ground(nushi.position().subtract(f.lengthSqr() < 0.01 ? mae() : f.normalize().scale(2.1)).add(0, 0.6, 0), 2, 4);
            if (p != null && level().noCollision(this, getDimensions(getPose()).makeBoundingBox(p.add(0, 0.02, 0)).deflate(0.08, 0, 0.08))) {
                Fx.at((ServerLevel) level(), "mokuton/mokujin/ashi", position()).params(2).send();
                teleportTo(p.x, p.y, p.z);
                Fx.at((ServerLevel) level(), "mokuton/mokujin/ashi", p).params(2).send();
                return;
            }
        }
        if (d > 3.6) {
            if (tickCount % 8 == 0 || getNavigation().isDone()) getNavigation().moveTo(nushi, d > 9 ? 1.5 : 1.1);
            return;
        }
        getNavigation().stop();
        // 主と反対を向いて立つ
        Vec3 back = position().subtract(nushi.position());
        if (nushi.getDeltaMovement().horizontalDistanceSqr() < 0.002) muku(position().add(back), 5);
    }

    // ------------------------------------------------------------ 当てる

    private void ataru(Waza w, LivingEntity nushi) {
        if (ctx == null) return;
        Vec3 at = position(), f = mae();
        switch (w) {
            case NAGURU, NAGURU_L -> {
                Vec3 p = at.add(f.scale(1.9)).add(0, 1.35, 0);
                boolean any = false;
                for (LivingEntity e : Targets.sphere(this, level(), p, 1.55)) any |= Hit.of(ctx).via(this).share(0.24F).from(at).dir(f).knockback(0.9).launch(0.22).heavy().hitstop(3).stagger(8).apply(e).landed();
                Fx.on(this, "mokuton/mokujin/naguru").pos(p).dir(f).params(any ? 1 : 0, w == Waza.NAGURU ? 1 : -1).send();
                NkSounds.play(level(), p, "mokuton.mokujin.naguru", any ? 1.8F : 0.9F, any ? 1 : 1.2F);
            }
            case FURU -> {
                Vec3 g = ctx.groundOr(at.add(f.scale(1.8)).add(0, 0.8, 0), 1, 3);
                for (LivingEntity e : Targets.sphere(this, level(), g.add(0, 0.6, 0), 2.7)) Hit.of(ctx).via(this).share(0.34F).from(g).knockback(0.5).launch(0.5).heavy().hitstop(4).effect(NkEffects.STAGGER, 20).apply(e);
                Fx.on(this, "mokuton/mokujin/furu").pos(g).dir(f).range(72).send();
                NkSounds.play(level(), g, "mokuton.mokujin.furu", 2.2F, 1);
                Terrain.by(ctx).lasting(160).debris(8, 0.3F).crater(g, 1.5, 0.5);
            }
            case TATE -> {
                for (LivingEntity e : Targets.sphere(this, level(), at.add(f.scale(1.2)).add(0, 1, 0), 2.4)) Hit.of(ctx).via(this).share(0.08F).from(at).dir(f).knockback(1.1).launch(0.18).hitstop(1).apply(e);
                mamoru(nushi);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------ 傷つく・還る

    @Override
    public boolean isInvulnerableTo(DamageSource d) {
        if (d.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.isInvulnerableTo(d);
        return d.is(DamageTypeTags.IS_FALL) || d.is(DamageTypeTags.IS_DROWNING) || d.is(DamageTypeTags.IS_FREEZING) || d.is(DamageTypes.IN_WALL) || d.is(DamageTypes.CACTUS) || d.is(DamageTypes.SWEET_BERRY_BUSH) || d.is(DamageTypes.CRAMMING)
            || waza() == Waza.OKIRU && keika() < Mokujin.KATSU3 || d.getEntity() != null && d.getEntity() != this && !Allies.canHarm(d.getEntity(), this) || super.isInvulnerableTo(d);
    }

    /** 時が来た・主がいなくなった・次の像が起きた */
    void kaeru() {
        if (!isAlive()) return;
        setHealth(0);
        die(damageSources().generic());
    }

    @Override
    public void die(DamageSource d) {
        boolean was = dead;
        super.die(d);
        if (was || !dead || !(level() instanceof ServerLevel l)) return;
        setDeltaMovement(Vec3.ZERO);
        Fx.on(this, "mokuton/mokujin/ne").pos(position()).dir(mae()).range(80).send();
        NkSounds.play(l, position().add(0, 0.6, 0), "mokuton.mokujin.ne", 1.8F, 1);
        if (ctx == null || getOwner() == null) return;
        // 最後のひと仕事: 根が走って、まわりの敵を縛る
        for (LivingEntity e : Targets.sphere(this, l, position().add(0, 0.8, 0), NEHABA)) {
            if (Math.abs(e.getY() - getY()) > 3 || !Hit.of(ctx).via(this).share(0.12F).from(position()).knockback(0).push(new Vec3(0, e.onGround() ? 0 : -0.6, 0)).hitstop(1).apply(e).landed()) continue;
            NkEffects.apply(e, NkEffects.BOUND, SHIBARU, ctx.caster);
            Fx.on(e, "mokuton/mokujin/nemaki").target(position()).range(80).send();
        }
        Terrain.by(ctx).lasting(400).spreadSpeed(0.4).cover(position(), 3, (b, r) -> r.nextInt(3) != 0 ? null : r.nextInt(3) == 0 ? net.minecraft.world.level.block.Blocks.FERN.defaultBlockState() : net.minecraft.world.level.block.Blocks.SHORT_GRASS.defaultBlockState());
    }

    @Override
    protected void tickDeath() {
        // deathTime は進めない（赤く染まって横倒しになるのを避け、根を張る動きだけを見せる）
        if (++nemuri >= NE && !level().isClientSide) remove(RemovalReason.KILLED);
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
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {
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
