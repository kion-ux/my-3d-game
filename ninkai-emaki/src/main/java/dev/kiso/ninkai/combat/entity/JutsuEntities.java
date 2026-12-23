package dev.kiso.ninkai.combat.entity;

import dev.kiso.ninkai.Ninkai;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 術の実体の登録。見た目は fxKind で決まるため、普通の術は新しい種類を足す必要がない。 */
public final class JutsuEntities {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);

    /** 弾は自分で先を読んで動くため、位置の送信は間引いてよい */
    public static final DeferredHolder<EntityType<?>, EntityType<JutsuProjectile>> PROJECTILE = type("jutsu_projectile", JutsuProjectile::new, 3);
    public static final DeferredHolder<EntityType<?>, EntityType<JutsuZone>> ZONE = type("jutsu_zone", JutsuZone::new, 2);
    public static final DeferredHolder<EntityType<?>, EntityType<JutsuWave>> WAVE = type("jutsu_wave", JutsuWave::new, 20);
    public static final DeferredHolder<EntityType<?>, EntityType<JutsuBeam>> BEAM = type("jutsu_beam", JutsuBeam::new, 1);
    public static final DeferredHolder<EntityType<?>, EntityType<JutsuSerpent>> SERPENT = type("jutsu_serpent", JutsuSerpent::new, 2);
    public static final DeferredHolder<EntityType<?>, EntityType<JutsuAnchor>> ANCHOR = type("jutsu_anchor", JutsuAnchor::new, 5);

    private JutsuEntities() {}

    private static <T extends Entity> DeferredHolder<EntityType<?>, EntityType<T>> type(String name, EntityType.EntityFactory<T> factory, int interval) {
        return TYPES.register(name, () -> EntityType.Builder.of(factory, MobCategory.MISC).sized(0.25F, 0.25F).noSave().noSummon().fireImmune()
            .clientTrackingRange(10).updateInterval(interval).setShouldReceiveVelocityUpdates(false).build(name));
    }
}
