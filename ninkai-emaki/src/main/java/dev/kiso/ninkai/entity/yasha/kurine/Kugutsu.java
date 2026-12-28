package dev.kiso.ninkai.entity.yasha.kurine;

import dev.kiso.ninkai.combat.Allies;
import dev.kiso.ninkai.entity.look.Dressed;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.entity.yasha.Yasha;
import dev.kiso.ninkai.entity.yasha.YashaInit;
import dev.kiso.ninkai.item.buki.BukiItems;
import javax.annotation.Nullable;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

/**
 * 繰音の傀儡。体力は無く、打たれるのは糸の方。糸を切られると崩れ、しばらくして掛け直される。
 * 頭は {@link KuriZa} が持つ。跳ぶ・吊り上がる・振られる道筋は「始めと終いの二点・高さ・長さ」だけが配られ、どちらの側も同じ式で運ぶ。
 */
public final class Kugutsu extends Mob implements Dressed {
    /** 荒武者・花笠・白狐・翁・赤鬼・茶運び・黒衣・赤い糸（天の手に垂れる一本） */
    public static final int MUSHA = 0, HANA = 1, KITSUNE = 2, OKINA = 3, ONI = 4, CHA = 5, KURO = 6, AKAITO = 7;
    private static final String[] NA = {"musha", "hana", "kitsune", "okina", "oni", "cha", "kuro", "kuro"};
    /** 糸で立っている / 打っている / 糸が切れて崩れた / 掛け直されている / 天へ上がる / 天から降りる / 振られている / 居ない */
    public static final int TSURI = 0, WAZA = 1, KUZURE = 2, OKIRU = 3, NOBORU = 4, ORIRU = 5, FURIKO = 6, KAKURE = 7;
    /** 天から下りてくる高さと、振り子の糸の長さ */
    public static final double SORA = 13, NAGASA = 9;
    /** 振り子の開き（ラジアン） */
    private static final double HIRAKI = 1.02;

    public static final DeferredHolder<EntityType<?>, EntityType<Kugutsu>> TYPE = YashaInit.prop("yasha_kugutsu", () -> EntityType.Builder.<Kugutsu>of(Kugutsu::new, MobCategory.MISC)
        .sized(0.7F, 1.95F).eyeHeight(1.7F).clientTrackingRange(12).updateInterval(1).noSave().noSummon().fireImmune().build("yasha_kugutsu"), Kugutsu::attributes);

    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.INT), DUR = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> KATA = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.BYTE), MODE = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.LONG), TERU = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.LONG),
        MICHI = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<NpcLook> LOOK = SynchedEntityData.defineId(Kugutsu.class, NpcLook.SERIALIZER);
    /** 道筋: 始め・終い・(弧の高さ, 長さ, 1=振り子) */
    private static final EntityDataAccessor<Vector3f> FROM = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.VECTOR3), TO = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.VECTOR3),
        HOW = SynchedEntityData.defineId(Kugutsu.class, EntityDataSerializers.VECTOR3);

    // ---- 一座が使う覚え（サーバーだけ）
    /** 今の打ちの番号・始めてからの tick・掛け直しまで・休んでいる間に打たれた数 */
    int waza, t, wait, kizu;
    Vec3 start = Vec3.ZERO;

    // ---- 見せる側の、滑らかな追いかけ
    private double lx, ly, lz;
    private float lyaw;
    private int steps;

    public Kugutsu(EntityType<? extends Kugutsu> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
    }

    /** 登録のために、このクラスを起こす */
    public static void init() {}

    static Kugutsu summon(Yasha y, int kata, Vec3 at) {
        Kugutsu k = new Kugutsu(TYPE.get(), y.level());
        k.entityData.set(OWNER, y.getId());
        k.entityData.set(KATA, (byte) kata);
        k.entityData.set(LOOK, sugata(kata));
        k.setPos(at);
        k.mode(KAKURE, 1);
        k.refreshDimensions();
        y.level().addFreshEntity(k);
        return k;
    }

    /** その傀儡の装い。早替わりでは、繰音も同じ物を着る */
    static NpcLook sugata(int kata) {
        return NpcLooks.compose("yasha_kugutsu_" + NA[kata], "homura", kata * 31L + 7);
    }

    /** 手に持つ物（傘や鈴は体の部品） */
    static ItemStack held(int kata) {
        return kata == MUSHA ? BukiItems.OODACHI.toStack() : kata == ONI ? BukiItems.KANASAIBOU.toStack() : ItemStack.EMPTY;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(OWNER, -1).define(DUR, 1).define(KATA, (byte) 0).define(MODE, (byte) KAKURE).define(SINCE, 0L).define(TERU, -1L).define(MICHI, -10000L).define(LOOK, NpcLook.EMPTY)
            .define(FROM, new Vector3f()).define(TO, new Vector3f()).define(HOW, new Vector3f());
    }

    // ------------------------------------------------------------ 決める（サーバー）

    void mode(int m, int dur) {
        entityData.set(DUR, Math.max(1, dur));
        entityData.set(SINCE, level().getGameTime());
        entityData.set(MODE, (byte) m);
    }

    /** 糸が光る。打ってくるのはこの傀儡、という印 */
    void teru(int ticks) {
        entityData.set(TERU, level().getGameTime() + ticks);
    }

    /** from から to へ、高さ high の弧で dur tick かけて運ぶ */
    void carry(Vec3 from, Vec3 to, double high, int dur) {
        path(from, to, high, dur, 0);
    }

    /** from から to へ、吊った糸の先で振る。二点は同じ高さの、いちばん開いた所 */
    void swing(Vec3 from, Vec3 to, int dur) {
        path(from, to, 0, dur, 1);
    }

    private void path(Vec3 from, Vec3 to, double high, int dur, int kind) {
        entityData.set(FROM, from.toVector3f());
        entityData.set(TO, to.toVector3f());
        entityData.set(HOW, new Vector3f((float) high, Math.max(1, dur), kind));
        entityData.set(MICHI, level().getGameTime());
    }

    void drop() {
        entityData.set(MICHI, -10000L);
    }

    /** turn 度まで、そちらへ向き直る */
    void turnTo(Vec3 at, float turn) {
        double dx = at.x - getX(), dz = at.z - getZ();
        if (dx * dx + dz * dz < 0.01) return;
        float yaw = Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG), turn);
        setYRot(yaw);
        yBodyRot = yaw;
        setYHeadRot(yaw);
    }

    // ------------------------------------------------------------ 読む（両方）

    public int kata() {
        return entityData.get(KATA);
    }

    public int mode() {
        return entityData.get(MODE);
    }

    public float age(float partial) {
        return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial);
    }

    public int dur() {
        return entityData.get(DUR);
    }

    /** 糸が光っている残り（tick）。光っていなければ 0 以下 */
    public float teruFor(float partial) {
        return entityData.get(TERU) - level().getGameTime() - partial;
    }

    /** 糸が付いているか */
    public boolean strung() {
        int m = mode();
        return m != KUZURE && m != KAKURE && kata() != KURO && kata() != AKAITO;
    }

    @Nullable
    public Yasha owner() {
        return level().getEntity(entityData.get(OWNER)) instanceof Yasha y ? y : null;
    }

    @Override
    public NpcLook npcLook() {
        return entityData.get(LOOK);
    }

    /** 道筋の上の、いまの足元。道筋に乗っていなければ null */
    @Nullable
    public Vec3 michi(float partial) {
        Vector3f h = entityData.get(HOW);
        double t = level().getGameTime() - entityData.get(MICHI) + partial;
        if (t < 0 || t > h.y) return null;
        double u = t / h.y;
        Vec3 a = new Vec3(entityData.get(FROM)), b = new Vec3(entityData.get(TO));
        if (h.z > 0.5F) {
            double p = -HIRAKI * Math.cos(Math.PI * u);
            return a.add(b).scale(0.5).add(b.subtract(a).scale(0.5 * Math.sin(p) / Math.sin(HIRAKI))).add(0, NAGASA * (Math.cos(HIRAKI) - Math.cos(p)) , 0);
        }
        return a.lerp(b, u * u * (3 - 2 * u) * 0.5 + u * 0.5).add(0, h.x * 4 * u * (1 - u), 0);
    }

    /** 振り子の始めの高さ（いちばん低い所からの） */
    static double takasa() {
        return NAGASA * (1 - Math.cos(HIRAKI));
    }

    /** 振り子の、端から端までの長さ */
    static double haba() {
        return 2 * NAGASA * Math.sin(HIRAKI);
    }

    // ------------------------------------------------------------ 進む

    @Override
    public void tick() {
        Yasha y = owner();
        if (!level().isClientSide && (y == null || y.isRemoved())) {
            discard();
            return;
        }
        baseTick();
        setDeltaMovement(Vec3.ZERO);
        Vec3 p = michi(0);
        if (p != null) {
            steps = 0;
            setPos(p.x, p.y, p.z);
        } else if (level().isClientSide && steps > 0) {
            double u = 1.0 / steps;
            setPos(Mth.lerp(u, getX(), lx), Mth.lerp(u, getY(), ly), Mth.lerp(u, getZ(), lz));
            steps--;
        }
        if (level().isClientSide) {
            setYRot(Mth.approachDegrees(getYRot(), lyaw, 40));
            yBodyRot = getYRot();
            setYHeadRot(getYRot());
            calculateEntityAnimation(false);
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int n) {
        lx = x;
        ly = y;
        lz = z;
        lyaw = yaw;
        steps = Math.max(1, Math.min(n, 3));
    }

    @Override
    public void recreateFromPacket(net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        lyaw = getYRot();
    }

    // ------------------------------------------------------------ 打たれる

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return false;
        Yasha y = owner();
        if (y == null || y.scene() != Yasha.Scene.FIGHT || !isPickable() || source.getEntity() == null || !(Allies.root(source.getEntity()) instanceof ServerPlayer p) || !(y.shibai() instanceof KuriShibai s) || invulnerableTime > 10) return false;
        invulnerableTime = 20;
        hurtTime = hurtDuration = 6;
        level().broadcastDamageEvent(this, source);
        s.struck(this, p);
        return true;
    }

    @Override
    public boolean isInvulnerable() {
        return !isPickable();
    }

    @Override
    public boolean isPickable() {
        int m = mode();
        return m != KAKURE && m != KUZURE && m != NOBORU;
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions d = super.getDefaultDimensions(pose);
        return switch (kata()) {
            case MUSHA -> d.scale(1.25F, 1.14F);
            case ONI -> d.scale(1.55F, 1.30F);
            case CHA -> d.scale(0.85F, 0.62F);
            case AKAITO -> d.scale(1.5F, 1.1F);
            default -> d;
        };
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KATA.equals(key)) refreshDimensions();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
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
    protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource source) {
        return dev.kiso.ninkai.sound.NkSounds.of("yasha.kuri.kata");
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 96 * 96;
    }
}
