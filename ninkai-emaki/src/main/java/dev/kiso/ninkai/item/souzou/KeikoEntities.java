package dev.kiso.ninkai.item.souzou;

import dev.kiso.ninkai.Ninkai;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 稽古場に置く実体。世界には保存されない */
public final class KeikoEntities {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<KeikoDummy>> DUMMY = TYPES.register("keiko_mokujin", () -> EntityType.Builder.of(KeikoDummy::new, MobCategory.MISC)
        .sized(0.72F, 2.0F).eyeHeight(1.6F).fireImmune().noSave().noSummon().clientTrackingRange(8).updateInterval(2).build("keiko_mokujin"));
    public static final DeferredHolder<EntityType<?>, EntityType<KeikoProp>> PROP = TYPES.register("keiko_dougu", () -> EntityType.Builder.of(KeikoProp::new, MobCategory.MISC)
        .sized(0.6F, 0.6F).fireImmune().noSave().noSummon().clientTrackingRange(8).updateInterval(40).build("keiko_dougu"));

    private KeikoEntities() {}

    static void register(IEventBus modBus) {
        TYPES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(DUMMY.get(), Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1000).add(Attributes.MOVEMENT_SPEED, 0.2).build()));
    }
}
