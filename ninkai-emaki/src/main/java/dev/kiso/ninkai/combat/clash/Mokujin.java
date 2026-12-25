package dev.kiso.ninkai.combat.clash;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.fx.Fx;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.ninja.NinjaStatus;
import dev.kiso.ninkai.sound.NkSounds;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 打ち込み木人。胴が回り、四本の木の腕が打ち返してくる稽古の相手。忍モードで叩くと始まり、離れるか手を止めると終わる。
 *
 * <p>腕は胴の前後左右に一本ずつ、高い腕と低い腕が交互に付く。止まっている時は二本が手前の左右に構え、
 * 四半回転するたびに片方が正面を通って打つ。だから次の一打がどちら側から来るかは、いま高い腕のある側で決まる。
 */
public final class Mokujin extends Mob implements ExchangeBrain.Body {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<Mokujin>> TYPE = TYPES.register("uchikomi_mokujin", () -> EntityType.Builder.of(Mokujin::new, MobCategory.MISC)
        .sized(0.8F, 2.05F).eyeHeight(1.55F).fireImmune().clientTrackingRange(8).updateInterval(2).build("uchikomi_mokujin"));
    public static final DeferredItem<Item> ITEM = ITEMS.registerItem("uchikomi_mokujin", Placer::new, new Item.Properties().stacksTo(4));

    /** 四半回転の数。胴の角度 = 正面 + 45° + 90° × これ */
    private static final EntityDataAccessor<Integer> TURN = SynchedEntityData.defineId(Mokujin.class, EntityDataSerializers.INT);
    /** 直前の出来事: 通し番号(上位) ・種類(4bit) ・回る向き(1bit) ・当たりまでの tick(6bit) */
    private static final EntityDataAccessor<Integer> EVENT = SynchedEntityData.defineId(Mokujin.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> LEVEL = SynchedEntityData.defineId(Mokujin.class, EntityDataSerializers.BYTE);

    /** 胴の応え方 */
    public enum Move { NONE, STRIKE, HEAVY, DEFLECT, BOUNCE, STRONG_BOUNCE, STRONG_DEFLECT, JOLT, COLLAPSE, FINISHED }

    /** 三段の手ごわさ */
    public enum Grade {
        YASASHII(2F, new Rank("yasashii", 0.35F, 0F, 3, 4, 26, 36, 1.45F, List.of(Pattern.FUTATSU, Pattern.SANDAN))),
        FUTSUU(3F, new Rank("futsuu", 0.62F, 0F, 2, 4, 16, 26, 1F, List.of(Pattern.SANDAN, Pattern.SAMIDARE, Pattern.YURI))),
        KIBISHII(4F, new Rank("kibishii", 0.86F, 0F, 2, 3, 8, 16, 0.9F, List.of(Pattern.SAMIDARE, Pattern.HAYAGANE, Pattern.YURI, Pattern.KARI)));

        final float damage;
        final Rank rank;

        Grade(float damage, Rank rank) {
            this.damage = damage;
            this.rank = rank;
        }

        public Component title() {
            return Component.translatable("entity.ninkai.uchikomi_mokujin." + name().toLowerCase(java.util.Locale.ROOT));
        }

        static Grade by(int i) {
            return values()[Math.floorMod(i, values().length)];
        }
    }

    @Nullable private LivingEntity partner;
    /** 手を止めてから、稽古が終わるまで */
    private int patience;
    private int serial;

    public Mokujin(EntityType<? extends Mokujin> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    static void register(IEventBus modBus) {
        TYPES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(TYPE.get(), attributes().build()));
        NkTabs.TOOLS.add(() -> ITEM.get().getDefaultInstance());
    }

    private static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.ATTACK_DAMAGE, 3).add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.MOVEMENT_SPEED, 0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(TURN, 0);
        b.define(EVENT, 0);
        b.define(LEVEL, (byte) 0);
    }

    // ------------------------------------------------------------ 読む（両サイド）

    public int turn() {
        return entityData.get(TURN);
    }

    public int event() {
        return entityData.get(EVENT);
    }

    public Grade grade() {
        return Grade.by(entityData.get(LEVEL));
    }

    public static Move move(int event) {
        return Move.values()[Math.min(Move.values().length - 1, event >> 7 & 15)];
    }

    /** +1=上から見て左回り / -1=右回り */
    public static int spin(int event) {
        return (event >> 6 & 1) == 0 ? 1 : -1;
    }

    public static int hitIn(int event) {
        return event & 63;
    }

    // ------------------------------------------------------------ 稽古

    private void send(Move m, int spin, int hitIn) {
        serial = serial + 1 & 0xFFFFF;
        entityData.set(EVENT, serial << 11 | m.ordinal() << 7 | (spin > 0 ? 0 : 64) | Mth.clamp(hitIn, 0, 63));
    }

    /** 高い腕が、受ける人から見てどちら側にあるか */
    private int highSide() {
        return (turn() & 1) == 0 ? -1 : 1;
    }

    @Override
    public Beat adjust(Beat b) {
        int h = b.at().height;
        return new Beat(b.anim(), b.gap(), Quarter.of(h > 0 ? highSide() : -highSide(), h), b.kind(), b.power());
    }

    @Override
    public boolean swing(Beat b, int hitIn) {
        // 腕が受ける人の左（自分の右前）から正面を通るなら、胴は上から見て左回り
        int spin = b.at().side < 0 ? 1 : -1;
        entityData.set(TURN, turn() + spin);
        send(b.power() >= 0.75F ? Move.HEAVY : Move.STRIKE, spin, hitIn);
        NkSounds.play(this, "hajiki.ki_kishimi", 0.5F, 1F);
        return true;
    }

    @Override
    public boolean act(Clash.Act act, Quarter q) {
        switch (act) {
            case DEFLECT, BLOCK -> send(Move.DEFLECT, q.side, 0);
            case DEFLECT_STRONG -> send(Move.STRONG_DEFLECT, q.side, 0);
            case RECOIL, RECOIL_STRONG -> {
                // 弾かれた腕は、来た方へ跳ね返る
                int spin = q.side < 0 ? -1 : 1;
                entityData.set(TURN, turn() + spin);
                send(act == Clash.Act.RECOIL ? Move.BOUNCE : Move.STRONG_BOUNCE, spin, 0);
            }
            case COLLAPSE -> send(Move.COLLAPSE, 1, 0);
        }
        return true;
    }

    @Override
    public Clash.Matter matter() {
        return Clash.Matter.WOOD;
    }

    @Override
    public boolean walks() {
        return false;
    }

    @Override
    public boolean spares() {
        return true;
    }

    @Override
    public void finished(LivingEntity by) {
        send(Move.FINISHED, 1, 0);
        patience = 60;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel)) return;
        LivingEntity p = partner;
        if (p == null) return;
        boolean gone = !p.isAlive() || p.level() != level() || p.distanceToSqr(this) > 6.5 * 6.5 || !(p instanceof Player q) || !NinjaStatus.of(q).ninjaMode;
        if (gone || --patience <= 0) {
            partner = null;
            ExchangeBrain b = ExchangeBrain.get(this);
            if (b != null) b.leave();
            return;
        }
        ExchangeBrain b = ExchangeBrain.of(this, grade().rank);
        // 胴の土台は、打っていない時だけゆっくり相手へ向く
        if (b.phase() != ExchangeBrain.Phase.ATTACK) {
            Vec3 d = p.position().subtract(position());
            float yaw = Mth.approachDegrees(getYRot(), (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG), 7F);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
        if (Midare.of(p).seriesAt >= level().getGameTime() - 1) patience = 200;
        b.tick(p);
    }

    /** 丸太なので赤く染まらない */
    @Override
    public void handleDamageEvent(DamageSource source) {}

    @Override
    public void animateHurt(float yaw) {}

    /** 叩かれた。傷は付かない */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        send(Move.JOLT, random.nextBoolean() ? 1 : -1, 0);
        NkSounds.play(this, "hajiki.ki_ataru", 0.9F, 1F);
        wake(source.getEntity());
    }

    private void wake(@Nullable Entity by) {
        if (by instanceof Player p && NinjaStatus.of(p).ninjaMode) {
            partner = p;
            patience = 200;
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (!level().isClientSide) discard();
            return true;
        }
        wake(source.getEntity());
        if (source.getEntity() instanceof Player p && !NinjaStatus.of(p).ninjaMode && !level().isClientSide) {
            // 忍モードの外では、ただの丸太。しゃがんで叩けば片づく
            if (p.isShiftKeyDown() && p.mayBuild()) {
                pack(p);
                return true;
            }
        }
        return super.hurt(source, amount);
    }

    @Override
    protected InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (p.isShiftKeyDown() && p.getMainHandItem().isEmpty()) {
            pack(p);
            return InteractionResult.CONSUME;
        }
        entityData.set(LEVEL, (byte) ((entityData.get(LEVEL) + 1) % Grade.values().length));
        apply();
        send(Move.JOLT, 1, 0);
        NkSounds.play(this, "hajiki.ki_fuda", 0.8F, 1F + 0.12F * grade().ordinal());
        p.displayClientMessage(Component.translatable("message.ninkai.mokujin.grade", grade().title()), true);
        return InteractionResult.CONSUME;
    }

    private void apply() {
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(grade().damage);
        Midare.clear(this);
    }

    private void pack(Player p) {
        Fx.at((ServerLevel) level(), "core/smoke_poof", position().add(0, 0.9, 0)).scale(1.1F).send();
        NkSounds.play(this, "hajiki.ki_ataru", 1F, 0.8F);
        if (!p.isCreative()) p.getInventory().placeItemBackInInventory(ITEM.toStack());
        discard();
    }

    // ------------------------------------------------------------ 置物として

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public void travel(Vec3 v) {
        // 足場が無くなれば落ちるだけ
        if (!onGround()) super.travel(Vec3.ZERO);
    }

    @Override
    protected void playHurtSound(DamageSource source) {}

    @Nullable
    @Override
    public ItemStack getPickResult() {
        return ITEM.toStack();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Grade", entityData.get(LEVEL));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(LEVEL, (byte) grade(tag.getByte("Grade")));
        apply();
    }

    private static int grade(int i) {
        return Math.floorMod(i, Grade.values().length);
    }

    // ------------------------------------------------------------ 置く

    private static final class Placer extends Item {
        Placer(Properties p) {
            super(p);
        }

        @Override
        public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext c) {
            if (c.getClickedFace() == net.minecraft.core.Direction.DOWN) return InteractionResult.FAIL;
            Vec3 at = Vec3.atBottomCenterOf(new net.minecraft.world.item.context.BlockPlaceContext(c).getClickedPos());
            var box = TYPE.get().getDimensions().makeBoundingBox(at);
            Level level = c.getLevel();
            if (!level.noCollision(null, box) || !level.getEntitiesOfClass(LivingEntity.class, box).isEmpty()) return InteractionResult.FAIL;
            if (level instanceof ServerLevel s) {
                Mokujin m = new Mokujin(TYPE.get(), s);
                float yaw = Mth.wrapDegrees(c.getRotation() - 180F);
                m.moveTo(at.x, at.y, at.z, yaw, 0F);
                m.setYBodyRot(yaw);
                m.setYHeadRot(yaw);
                s.addFreshEntity(m);
                NkSounds.play(m, "hajiki.ki_ataru", 1F, 0.75F);
                Fx.at(s, "core/land_dust", at).dir(new Vec3(0, 1, 0)).scale(0.8F).send();
            }
            c.getItemInHand().shrink(1);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> out, TooltipFlag flag) {
            out.add(Component.translatable("item.ninkai.uchikomi_mokujin.tip").withStyle(ChatFormatting.GRAY));
        }
    }
}
