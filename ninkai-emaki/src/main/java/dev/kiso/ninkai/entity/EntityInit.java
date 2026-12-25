package dev.kiso.ninkai.entity;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.entity.ai.Camps;
import dev.kiso.ninkai.entity.ai.Patrols;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.world.NpcSpawner;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** モブ・NPC・ボス・術エンティティ */
public final class EntityInit {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ninkai.MOD_ID);

    /** 札「生き物」の中身。種を足す者は、ここへ卵を足す */
    public static final List<Supplier<ItemStack>> EGGS = new ArrayList<>();
    /** 人型の敵のすべて。名前 → 種類 */
    public static final Map<String, DeferredHolder<EntityType<?>, EntityType<Shinobi>>> SHINOBI = new LinkedHashMap<>();

    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KOKUJOU_SHITAPPA = shinobi("kokujou_shitappa");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KOKUJOU_JUTSUSHI = shinobi("kokujou_jutsushi");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KOKUJOU_KAGE = shinobi("kokujou_kage");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KOKUJOU_GOURIKI = shinobi("kokujou_gouriki");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KOKUJOU_KUMIGASHIRA = shinobi("kokujou_kumigashira");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KIKOKU_YATOU = shinobi("kikoku_yatou");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KIKOKU_KANABOU = shinobi("kikoku_kanabou");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KIKOKU_YUMI = shinobi("kikoku_yumi");
    public static final DeferredHolder<EntityType<?>, EntityType<Shinobi>> KIKOKU_TAISHOU = shinobi("kikoku_taishou");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = NkTabs.tab("ikimono", () -> EGGS.getFirst().get(), EGGS);

    private EntityInit() {}

    private static DeferredHolder<EntityType<?>, EntityType<Shinobi>> shinobi(String name) {
        DeferredHolder<EntityType<?>, EntityType<Shinobi>> type = TYPES.register(name, () -> EntityType.Builder.<Shinobi>of(Shinobi::new, MobCategory.MONSTER)
            .sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).updateInterval(2).build(name));
        SHINOBI.put(name, type);
        var egg = ITEMS.register(name + "_spawn_egg", () -> new DeferredSpawnEggItem(type, 0xFFFFFF, 0xFFFFFF, new Item.Properties()));
        EGGS.add(() -> new ItemStack(egg.get()));
        return type;
    }

    @Nullable
    public static EntityType<Shinobi> byName(String name) {
        var h = SHINOBI.get(name);
        return h == null ? null : h.get();
    }

    public static void init(IEventBus modBus, ModContainer container) {
        TYPES.register(modBus);
        ITEMS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, NpcConfig.SPEC, "ninkai/npc-common.toml");
        modBus.addListener(EntityAttributeCreationEvent.class, e -> SHINOBI.values().forEach(t -> e.put(t.get(), Shinobi.attributes().build())));
        // 野に湧かせるのは Patrols だけ。湧き場の決まりは、スポーンブロックや他の仕組みのために置く
        modBus.addListener(RegisterSpawnPlacementsEvent.class, e -> SHINOBI.values().forEach(t -> e.register(t.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Monster::checkAnyLightMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE)));
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, e -> e.addListener(new ShinobiProfiles()));
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, Patrols::tick);
        // 駆け出しの忍への手心。刃も矢も術も同じに弱める
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, e -> {
            if (e.getSource().getEntity() instanceof Shinobi) e.setAmount(e.getAmount() * (1F - 0.35F * Shinobi.mercy(e.getEntity())));
        });
        NpcSpawner.register(Camps::spawn);
        dev.kiso.ninkai.entity.look.LookInit.init(modBus);
    }
}
