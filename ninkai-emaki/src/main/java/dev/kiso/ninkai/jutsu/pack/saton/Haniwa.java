package dev.kiso.ninkai.jutsu.pack.saton;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.combat.Allies;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 砂の守人。主に付いて歩き、近くの敵をのんびりと薙ぐ。保存されず、時が来るか、主がいなくなるか、傷つききれば砂に還る。
 *
 * <p>動作は {@link Waza} ひとつと、それが始まった時刻だけで決まる。見る側は同じ時刻から模型の動きを流すので、途中から見た人にもずれない。
 */
public final class Haniwa extends PathfinderMob implements TraceableEntity {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Haniwa>> TYPE = TYPES.register("haniwa", () -> EntityType.Builder.<Haniwa>of(Haniwa::new, MobCategory.MISC)
        .sized(2.3F, 6.9F).eyeHeight(5.6F).fireImmune().noSave().noSummon().clientTrackingRange(10).updateInterval(2).build("haniwa"));

    /** 動作。atari=当たりの tick、owari=次に動けるまで */
    public enum Waza {
        NASHI(0, 0), OKIRU(0, 50), TATAKU(16, 40), KOE(18, 44), NAGU(21, 54), MOGURU(0, 34);

        public final int atari, owari;

        Waza(int atari, int owari) {
            this.atari = atari;
            this.owari = owari;
        }

        public String clip() {
            return this == MOGURU ? "haniwa/death" : "haniwa/" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 起き上がる動きの速さ。模型の動き（66 tick）をこの速さで流す */
    public static final float HAYASA = 1.25F;
    /** 目がのぞく / 跳ね上がる / 降り立つ / 首をかしげる / 向き直る（起き始めてからの tick） */
    public static final int NOZOKU = 8, HANERU = 20, ORITATSU = 30, KASHIGE = 42, MUKINAORU = 47;
    /** 欠けの段。体力の割合がこれを下回るたびに一つ欠ける */
    private static final float[] KAKERU = {0.80F, 0.62F, 0.45F, 0.28F, 0.14F};
    private static final int INOCHI = 800;

    private static final EntityDataAccessor<Integer> NUSHI = SynchedEntityData.defineId(Haniwa.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> UGOKI = SynchedEntityData.defineId(Haniwa.class, EntityDataSerializers.INT);

    @Nullable private JutsuContext ctx;
    @Nullable private LivingEntity emono;
    private int nokori = INOCHI, kake;
    /** 次の動作まで / 声まで / 潜れるまで */
    private int yasumi, koeMade = 160, moguruMade;
    private int tsumari;
    private float mukinaori;
    private boolean migi, hatsugoe;
    @Nullable private Vec3 deru;

    public Haniwa(EntityType<? extends Haniwa> type, Level level) {
        super(type, level);
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(EntityAttributeCreationEvent.class, e -> e.put(TYPE.get(), Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 120).add(Attributes.ARMOR, 6)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0.235).add(Attributes.STEP_HEIGHT, 1.6).add(Attributes.FOLLOW_RANGE, 32).build()));
    }

    /** 主の前に起こす。一人に一体 */
    static Haniwa okosu(JutsuContext ctx, Basho at, Vec3 f) {
        for (Haniwa old : ctx.level.getEntitiesOfClass(Haniwa.class, ctx.caster.getBoundingBox().inflate(96), h -> h.isAlive() && h.getOwner() == ctx.caster)) old.kaeru();
        Haniwa h = new Haniwa(TYPE.get(), ctx.level);
        h.ctx = ctx;
        h.entityData.set(NUSHI, ctx.caster.getId());
        h.getAttribute(Attributes.SCALE).setBaseValue(at.scale());
        h.refreshDimensions();
        h.setHealth(h.getMaxHealth());
        float yaw = (float) (Mth.atan2(-f.x, f.z) * Mth.RAD_TO_DEG);
        // はじめは主と向き合って起きる。首をかしげてから、敵のほうへ向き直る
        h.mukinaori = yaw;
        h.moveTo(at.pos().x, at.pos().y, at.pos().z, Mth.wrapDegrees(yaw + 180), 0);
        h.setYBodyRot(h.getYRot());
        h.setYHeadRot(h.getYRot());
        h.hatsugoe = true;
        h.hajimeru(Waza.OKIRU);
        h.wakeru(h.getBoundingBox().inflate(0.4));
        ctx.level.addFreshEntity(h);
        return h;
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
        return Waza.values()[entityData.get(UGOKI) & 7];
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

    /** 欠けた数 0..5 */
    public int kake() {
        float q = getHealth() / getMaxHealth();
        int n = 0;
        while (n < KAKERU.length && q <= KAKERU[n]) n++;
        return n;
    }

    // ------------------------------------------------------------ 立てる場所

    /** 立てる場所と大きさ。狭い所では小さな埴輪になる */
    record Basho(Vec3 pos, float scale) {}

    @Nullable
    static Basho basho(JutsuContext ctx, Vec3 center, Vec3 f, double dist, boolean small) {
        for (float s : small ? new float[] {1, 0.7F, 0.45F} : new float[] {1}) {
            for (double d : new double[] {dist, dist - 1.2, dist + 1.4, dist - 2.4}) {
                for (int a : new int[] {0, 24, -24, 50, -50, 85, -85}) {
                    Vec3 p = ctx.ground(center.add(f.scale(d).yRot(a * Mth.DEG_TO_RAD)).add(0, 0.5, 0), 3, 7);
                    if (p == null) continue;
                    for (double up = 0; up <= 1.51; up += 0.5) {
                        AABB box = TYPE.get().getDimensions().scale(s).makeBoundingBox(p.add(0, up + 0.02, 0)).deflate(0.12, 0, 0.12);
                        if (aiteiru(ctx, box)) return new Basho(p.add(0, up, 0), s);
                    }
                }
            }
        }
        return null;
    }

    /** 体が入るか。葉はかき分けられるので数えない。深い水の中には立たない */
    private static boolean aiteiru(JutsuContext ctx, AABB box) {
        Level l = ctx.level;
        if (!l.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) return false;
        if (!l.getFluidState(BlockPos.containing(box.getCenter().x, Mth.lerp(0.55, box.minY, box.maxY), box.getCenter().z)).isEmpty()) return false;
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

    // ------------------------------------------------------------ 考える

    private void hajimeru(Waza w) {
        entityData.set(UGOKI, (int) (level().getGameTime() & 0xFFFFFFF) << 3 | w.ordinal());
        getNavigation().stop();
    }

    private Vec3 mae() {
        return Vec3.directionFromRotation(0, yBodyRot);
    }

    private double saki(LivingEntity e) {
        Vec3 d = e.position().subtract(position());
        return Math.max(0, d.horizontalDistance() - e.getBbWidth() / 2);
    }

    /** 体ごと、ゆっくり向く */
    private void muku(Vec3 to, float max) {
        Vec3 d = to.subtract(position());
        if (d.horizontalDistanceSqr() < 0.01) return;
        kaku(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), max));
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
        Entity o = getOwner();
        if (ctx == null || !(o instanceof LivingEntity nushi) || !nushi.isAlive() || nushi.level() != level() || --nokori <= 0) {
            kaeru();
            return;
        }
        int n = kake();
        while (kake < n) {
            kake++;
            Fx.on(this, "saton/suna_kyojin/kake").params(kake).scale(getScale()).send();
        }
        if (n < kake) kake = n;
        koeMade--;
        moguruMade--;
        Waza w = waza();
        if (w != Waza.NASHI) {
            int t = keika();
            setDeltaMovement(getDeltaMovement().multiply(0.3, 1, 0.3));
            if (w.atari > 0 && t < w.atari - 5 && emono != null && emono.isAlive()) muku(emono.position(), 7);
            if (t == w.atari && w.atari > 0) ataru(w);
            if (hatsugoe && t >= MUKINAORU || w == Waza.KOE && t < 6 && nokori > INOCHI - 70) {
                float d = Mth.wrapDegrees(mukinaori - getYRot());
                kaku(getYRot() + (d > 150 || d < -26 ? -26 : Math.min(26, d)));
            }
            if (w == Waza.NAGU && t == 6) NkSounds.play(level(), position().add(0, 3 * getScale(), 0), "saton.haniwa.nuku", 1.5F, 1);
            if (w == Waza.NAGU && t == w.atari - 3) NkSounds.play(level(), position().add(0, 2, 0), "saton.haniwa.nagu", 3F, 1);
            if (t >= w.owari) owaru(w);
            return;
        }
        if (horizontalCollision && tickCount % 8 == 0) wakeru(getBoundingBox().inflate(0.7, 0, 0.7));
        if (tickCount % 8 == 0) emono = sagasu(nushi);
        if (tickCount % 30 == 0) hikitsukeru(nushi);
        if (emono != null && emono.isAlive() && emono.level() == level()) tatakau(emono);
        else tsuiteiku(nushi);
    }

    private void owaru(Waza w) {
        if (w == Waza.OKIRU && hatsugoe) {
            hajimeru(Waza.KOE);
            koe();
            return;
        }
        if (w == Waza.MOGURU && deru != null) {
            // 砂の中を通って、別の場所から起き上がる
            Vec3 p = deru;
            deru = null;
            LivingEntity e = emono;
            Entity o = getOwner();
            Entity face = e != null ? e : o;
            teleportTo(p.x, p.y, p.z);
            if (face != null) muku(face.position(), 180);
            hajimeru(Waza.OKIRU);
            wakeru(getBoundingBox().inflate(0.4));
            Fx.on(this, "saton/suna_kyojin/okiru").pos(p).dir(mae()).scale(getScale()).range(96).send();
            return;
        }
        hajimeru(Waza.NASHI);
        yasumi = 12 + random.nextInt(14);
    }

    private void koe() {
        koeMade = 150;
        Fx.on(this, "saton/suna_kyojin/koe").dir(mae()).scale(getScale()).range(96).send();
    }

    private boolean teki(LivingEntity e) {
        return e != this && e.isAlive() && !e.isSpectator() && e.level() == level() && e.distanceToSqr(this) < 26 * 26 && Allies.canHarm(this, e);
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
            if (random.nextFloat() < 0.7F && m.canAttack(this)) m.setTarget(this);
        }
    }

    private void tatakau(LivingEntity e) {
        double d = saki(e), s = getScale();
        boolean todoku = Math.abs(e.getY() - getY()) < 5 * s;
        muku(e.position(), 6);
        if (todoku && d < 6.2 * s && yasumi <= 0) {
            getNavigation().stop();
            int kazu = Targets.sphere(this, level(), position().add(0, 1, 0), 7.5 * s).size();
            Waza w = koeMade <= 0 && (kazu >= 3 || random.nextFloat() < 0.35F) ? Waza.KOE : d < 4.6 * s && !migi ? Waza.TATAKU : Waza.NAGU;
            if (w != Waza.KOE) migi = !migi;
            hajimeru(w);
            if (w == Waza.KOE) koe();
            return;
        }
        yasumi--;
        if (todoku && d < 3.4 * s) {
            getNavigation().stop();
            return;
        }
        aruku(e, d, 3.0 * s);
    }

    private void tsuiteiku(LivingEntity nushi) {
        yasumi = Math.max(0, yasumi - 1);
        double d = saki(nushi);
        if (d > 7) {
            aruku(nushi, d, 5);
            return;
        }
        getNavigation().stop();
        tsumari = 0;
        if (d > 2.5) getLookControl().setLookAt(nushi, 4, 30);
    }

    /** 歩いて近づく。道が無い・遠すぎる時は、砂に潜って近くへ出る */
    private void aruku(LivingEntity to, double d, double stop) {
        if (tickCount % 10 == 0 || getNavigation().isDone()) {
            boolean ok = getNavigation().moveTo(to, 1);
            boolean stuck = !ok || getNavigation().getPath() != null && !getNavigation().getPath().canReach() && d > stop + 2 || walkDist - walkDistO < 0.01F;
            tsumari = stuck ? tsumari + 1 : Math.max(0, tsumari - 1);
        }
        if (moguruMade > 0 || ctx == null || d < 5 || tsumari < 6 && d < 22) return;
        Vec3 from = position().subtract(to.position()).multiply(1, 0, 1);
        Basho b = basho(ctx, to.position(), from.lengthSqr() < 0.1 ? mae() : from.normalize(), 4.6, false);
        if (b == null || getScale() < 1 && !level().noCollision(this, getDimensions(getPose()).makeBoundingBox(b.pos()))) {
            moguruMade = 40;
            return;
        }
        deru = b.pos();
        tsumari = 0;
        moguruMade = 200;
        hajimeru(Waza.MOGURU);
        Fx.on(this, "saton/suna_kyojin/moguru").scale(getScale()).send();
    }

    // ------------------------------------------------------------ 当てる

    private void ataru(Waza w) {
        if (ctx == null) return;
        Vec3 at = position(), f = mae();
        float s = getScale();
        ServerLevel l = (ServerLevel) level();
        switch (w) {
            case TATAKU -> {
                Vec3 p = at.add(f.scale(2.6 * s)), g = ctx.groundOr(p.add(0, 1, 0), 2, 4);
                Fx.on(this, "saton/suna_kyojin/tataku").pos(g).dir(f).scale(s).range(80).send();
                for (LivingEntity e : Targets.sphere(this, l, g, 3.3 * s)) Hit.of(ctx).via(this).share(0.26F).from(g).knockback(0.6).launch(0.5).heavy().hitstop(3).effect(NkEffects.STAGGER, 24).apply(e);
                Terrain.by(ctx).lasting(200).debris(14, 0.4F).crater(g, 2.2 * s, 0.8);
            }
            case KOE -> {
                boolean first = hatsugoe;
                hatsugoe = false;
                double r = 9 * s;
                for (LivingEntity e : Targets.sphere(this, l, at.add(0, 1, 0), r)) {
                    if (!Targets.lineOfSight(l, at.add(0, 3 * s, 0), e)) continue;
                    double near = 1 - Mth.clamp(saki(e) / r, 0, 1) * 0.5;
                    Hit.of(ctx).via(this).share(first ? 0.44F : 0.16F).from(at).knockback(1.1 + 0.8 * near).launch(0.32).heavy().hitstop(first ? 4 : 2).effect(NkEffects.STAGGER, first ? 40 : 26).apply(e);
                }
            }
            case NAGU -> {
                double r = 6.6 * s;
                Fx.on(this, "saton/suna_kyojin/nagu").pos(at).dir(f).scale(s).range(80).send();
                for (LivingEntity e : Targets.sphere(this, l, at.add(0, 1.2 * s, 0), r)) {
                    if (saki(e) > 1 && Targets.angleTo(at, f, e.getBoundingBox()) > 85 || !Targets.lineOfSight(l, at.add(0, 3 * s, 0), e)) continue;
                    Hit.of(ctx).via(this).share(0.30F).from(at).dir(new Vec3(f.z, 0, -f.x).add(f.scale(0.6)).normalize()).knockback(1.2).launch(0.28).slash().hitstop(3).apply(e);
                }
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------ 傷つく・還る

    @Override
    public boolean isInvulnerableTo(DamageSource d) {
        if (d.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.isInvulnerableTo(d);
        return d.is(DamageTypeTags.IS_FALL) || d.is(DamageTypeTags.IS_DROWNING) || d.is(DamageTypeTags.IS_FREEZING) || d.is(DamageTypes.IN_WALL) || d.is(DamageTypes.CACTUS) || d.is(DamageTypes.SWEET_BERRY_BUSH) || d.is(DamageTypes.CRAMMING)
            || waza() == Waza.OKIRU && keika() < HANERU || waza() == Waza.MOGURU && keika() > 16 || d.getEntity() != null && d.getEntity() != this && !Allies.canHarm(d.getEntity(), this) || super.isInvulnerableTo(d);
    }

    /** 砂に還る。術者がいなくなった時・時が来た時・もう一体起こした時 */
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
        if (!was && dead && level() instanceof ServerLevel l) {
            Vec3 at = ctx == null ? position() : ctx.groundOr(position().add(0, 0.5, 0), 1, 6);
            Fx.at(l, "saton/suna_kyojin/kuzure", at).dir(mae()).scale(getScale()).range(96).send();
        }
    }

    @Override
    protected void tickDeath() {
        if (++deathTime >= 36 && !level().isClientSide) remove(RemovalReason.KILLED);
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
        // 主と仲間は、足の間を通り抜けられる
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
