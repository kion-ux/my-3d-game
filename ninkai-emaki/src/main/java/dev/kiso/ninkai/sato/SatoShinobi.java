package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.anim.NkAnim;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.entity.ai.Acts;
import dev.kiso.ninkai.entity.look.NpcLook;
import dev.kiso.ninkai.entity.look.NpcLooks;
import dev.kiso.ninkai.world.SettlementRecord;
import dev.kiso.ninkai.world.Settlements;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 門番と里の忍。戦い方は敵の忍（{@link Shinobi}）と同じ頭で、刃を向ける相手だけが違う:
 * 里に入った魔物、黒縄衆と鬼哭党、そして掟を破った者（{@link Okite}）。
 * 倒れる代わりに煙で退き、しばらくして持ち場へ戻る。
 */
public final class SatoShinobi extends Shinobi implements Jumin {
    private static final EntityDataAccessor<Boolean> AWAY = SynchedEntityData.defineId(SatoShinobi.class, EntityDataSerializers.BOOLEAN);
    /** どこの里の者か。名札と台詞が画面の側でも使う */
    private static final EntityDataAccessor<String> SATO = SynchedEntityData.defineId(SatoShinobi.class, EntityDataSerializers.STRING);
    private static final int AWAY_FOR = 20 * 100, GREET_AGAIN = 20 * 90;

    private final Rusu rusu = new Rusu(this, on -> entityData.set(AWAY, on));
    private float homeYaw;
    private int turn, quiet;
    private final Map<UUID, Long> greeted = new HashMap<>();
    @Nullable private Player guest;
    private long guestUntil;
    @Nullable private SettlementRecord sato;
    private int asked = -1000;

    public SatoShinobi(EntityType<? extends SatoShinobi> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 0;
        turn = random.nextInt(1000);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3, new Outai(this));
        goalSelector.addGoal(4, new Junkai(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(AWAY, false);
        b.define(SATO, "");
    }

    // ------------------------------------------------------------ 誰か

    @Override
    public Yaku yaku() {
        return getType() == SatoInit.MONBAN.get() ? Yaku.MONBAN : Yaku.NINJA;
    }

    @Override
    public String village() {
        return entityData.get(SATO);
    }

    /** {@link #finalizeSpawn} の前に決める。装いが里の色になる */
    void belong(String village) {
        entityData.set(SATO, village);
    }

    @Override
    public boolean away() {
        return entityData.get(AWAY);
    }

    @Override
    protected NpcLook tailor() {
        return NpcLooks.compose(yaku().look, village().isEmpty() ? null : village(), seed());
    }

    @Override
    public Component personalName() {
        if (hasCustomName()) return getDisplayName();
        return Component.translatable("sato.na." + (npcLook().who.female() ? "f" : "m") + "." + Math.floorMod(seed() >>> 9, Satobito.NAMES));
    }

    void station(BlockPos at, String post, float yaw) {
        station(at, post);
        homeYaw = yaw;
    }

    @Nullable
    SettlementRecord sato() {
        if (sato == null && tickCount - asked > 200 && level() instanceof ServerLevel level) {
            asked = tickCount;
            sato = Settlements.at(level, home() != null ? home() : blockPosition()).orElse(null);
        }
        return sato;
    }

    // ------------------------------------------------------------ 敵と味方

    @Override
    public boolean hostile(LivingEntity e) {
        if (away() || e == this || e instanceof Jumin) return false;
        if (e instanceof Player p) return super.hostile(p) && Okite.wanted(p, village());
        if (e instanceof Shinobi) return true;
        if (e instanceof Creeper) return false; // 近寄ると町が壊れる。離れて射る
        if (e instanceof Enemy) return !(e instanceof NeutralMob n) || n.isAngry();
        return super.hostile(e);
    }

    @Override
    public boolean marks(LivingEntity e) {
        return (e instanceof Enemy || super.marks(e)) && hostile(e);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (away()) return false;
        Entity by = source.getEntity();
        if (by instanceof Jumin) return false;
        if (level() instanceof ServerLevel level && by instanceof ServerPlayer p && getTarget() != p) {
            if (p.isCreative() && p.isShiftKeyDown()) { // 創造の手で片づける
                Rusu.smoke(level, this);
                discard();
                return true;
            }
            if (Okite.strike(level, p, this, village()) < 3 && !p.isCreative()) { // 二度までは、受け止めて叱る
                hold(p, 60);
                if (quiet == 0) say("itai");
                NkAnim.play(this, "mise_kubifuri");
                return false;
            }
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(level() instanceof ServerLevel level) || home() == null) {
            super.die(source);
            return;
        }
        setHealth(1F);
        if (away()) return;
        say("shirizoku");
        lose();
        calm();
        rusu.leave(level, AWAY_FOR, home(), homeYaw);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !rusu.tick(level)) return;
        drawWeapon();
        say("back");
    }

    @Override
    protected void customServerAiStep() {
        LivingEntity foe = getTarget();
        super.customServerAiStep();
        if (quiet > 0) quiet--;
        // 掟破りを取り押さえたら、それで済む
        if (foe instanceof Player p && !p.isAlive()) Okite.settle(p, village());
        if (getTarget() != null || mood() != Mood.CALM || acting()) return;
        if ((tickCount + getId()) % 24 == 0) creeper();
        if ((tickCount + getId()) % 10 == 0 && posture() != Posture.SLEEP) attend((ServerLevel) level());
    }

    /** 爆ぜる物は、寄せずに射抜く */
    private void creeper() {
        List<Creeper> near = level().getEntitiesOfClass(Creeper.class, getBoundingBox().inflate(16, 8, 16), c -> c.isAlive() && c.distanceToSqr(this) > 25 && hasLineOfSight(c));
        if (!near.isEmpty()) act(Acts.throwTool(this, near.getFirst()));
    }

    // ------------------------------------------------------------ 応対

    void hold(Player p, int ticks) {
        guest = p;
        guestUntil = level().getGameTime() + ticks;
    }

    @Nullable
    Player guest() {
        if (guest != null && (level().getGameTime() > guestUntil || !guest.isAlive() || guest.isRemoved() || guest.distanceToSqr(this) > 7 * 7)) guest = null;
        return guest;
    }

    private void attend(ServerLevel level) {
        if (quiet > 0) return;
        Player near = level.getNearestPlayer(getX(), getY(), getZ(), yaku() == Yaku.MONBAN ? 7 : 5, p -> !p.isSpectator() && !p.isInvisible() && hasLineOfSight(p));
        if (!(near instanceof ServerPlayer p) || Math.abs(p.getY() - getY()) > 3) return;
        long now = level.getGameTime();
        Long last = greeted.get(p.getUUID());
        if (last != null && now - last < GREET_AGAIN) return;
        if (greeted.size() > 100) greeted.values().removeIf(t -> now - t > GREET_AGAIN);
        greeted.put(p.getUUID(), now);
        if (yaku() == Yaku.NINJA && random.nextInt(3) != 0) return;
        hold(p, 50);
        say(Kotoba.greet(this, p));
        NkAnim.play(this, Kotoba.fame(p, village()) <= Kotoba.COLD ? "sato_udegumi" : "sato_rei");
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || away() || player.isSpectator() || player.isSecondaryUseActive() || mood() != Mood.CALM) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && quiet == 0) {
            greeted.put(p.getUUID(), level().getGameTime());
            hold(p, 110);
            say(Kotoba.fame(p, village()) <= Kotoba.COLD ? "cold" : level().isRaining() && random.nextInt(4) == 0 ? "rain" : "talk");
            NkAnim.play(this, random.nextInt(4) == 0 && yaku() == Yaku.MONBAN ? "sato_yubisasu" : random.nextInt(3) == 0 ? "sato_rei" : "sato_unazuku");
            quiet = 14;
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    void say(String key) {
        if (away()) return;
        quiet = Math.max(quiet, 30);
        SatoNet.talk(this, key, turn++);
    }

    // ------------------------------------------------------------ 決まりごと

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean isPreventingPlayerRest(Player p) {
        return getTarget() == p;
    }

    @Override
    public boolean isPickable() {
        return !away() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !away() && super.isPushable();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putString("Sato", village());
        t.putFloat("HomeYaw", homeYaw);
        rusu.save(t);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        entityData.set(SATO, t.getString("Sato")); // 姿を組む前に
        super.readAdditionalSaveData(t);
        homeYaw = t.getFloat("HomeYaw");
        rusu.load(t);
    }
}
