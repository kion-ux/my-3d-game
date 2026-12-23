package dev.kiso.ninkai.item.tool;

import dev.kiso.ninkai.Ninkai;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 投げた忍具・仕掛けた忍具の実体 */
public final class ToolEntities {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<ThrownTool>> THROWN = type("thrown_tool", ThrownTool::new, 0.3F, 0.3F, 20, true);
    public static final DeferredHolder<EntityType<?>, EntityType<Windmill>> WINDMILL = type("windmill", Windmill::new, 1.6F, 0.4F, 3, false);
    public static final DeferredHolder<EntityType<?>, EntityType<PaperBomb>> PAPER_BOMB = type("paper_bomb", PaperBomb::new, 0.4F, 0.4F, 2, true);
    public static final DeferredHolder<EntityType<?>, EntityType<Caltrops>> CALTROPS = type("caltrops", Caltrops::new, 2.2F, 0.3F, 10, true);
    public static final DeferredHolder<EntityType<?>, EntityType<GrappleHook>> GRAPPLE = type("grapple", GrappleHook::new, 0.3F, 0.3F, 1, true);
    public static final DeferredHolder<EntityType<?>, EntityType<SteelWire>> WIRE = type("wire", SteelWire::new, 0.35F, 0.35F, 20, false);

    private ToolEntities() {}

    private static <T extends Entity> DeferredHolder<EntityType<?>, EntityType<T>> type(String name, EntityType.EntityFactory<T> f, float w, float h, int interval, boolean velocity) {
        return TYPES.register(name, () -> EntityType.Builder.of(f, MobCategory.MISC).sized(w, h).noSummon().fireImmune().eyeHeight(h * 0.5F)
            .clientTrackingRange(8).updateInterval(interval).setShouldReceiveVelocityUpdates(velocity).build(name));
    }
}
