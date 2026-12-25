package dev.kiso.ninkai.entity.look;

import dev.kiso.ninkai.Ninkai;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 開発用の人（JVM 引数 {@code -Dninkai.look.samples=true} の時だけ登録される）。製品には出ない。
 * {@code /summon ninkai:look_sample ~ ~ ~ {Role:"satobito",Village:"mio",Seed:12L}}。{@code NoAI:1b} で立ち止まる。
 */
public final class LookSample extends PathfinderMob implements Dressed {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<LookSample>> TYPE = TYPES.register("look_sample",
        () -> EntityType.Builder.of(LookSample::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).build("look_sample"));
    private static final EntityDataAccessor<NpcLook> LOOK = SynchedEntityData.defineId(LookSample.class, NpcLook.SERIALIZER);

    private LookSample(EntityType<? extends LookSample> type, Level level) {
        super(type, level);
    }

    static void init(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(TYPE.get(), createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.28).build()));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, NpcLook.EMPTY);
    }

    @Override
    public NpcLook npcLook() {
        return entityData.get(LOOK);
    }

    public void npcLook(NpcLook look) {
        entityData.set(LOOK, look);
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
        String[] roles = NpcLooks.roles().toArray(String[]::new);
        if (roles.length > 0) npcLook(NpcLooks.compose(roles[random.nextInt(roles.length)], null, random.nextLong()));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        NpcLook.CODEC.encodeStart(NbtOps.INSTANCE, npcLook()).ifSuccess(t -> tag.put("Look", t));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Role")) npcLook(NpcLooks.compose(tag.getString("Role"), tag.contains("Village") ? tag.getString("Village") : null, tag.getLong("Seed")));
        else if (tag.contains("Look")) NpcLook.CODEC.parse(NbtOps.INSTANCE, tag.get("Look")).ifSuccess(this::npcLook);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }
}
