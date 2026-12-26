package dev.kiso.ninkai.mise;

import com.mojang.serialization.Codec;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.entity.EntityInit;
import dev.kiso.ninkai.item.NkTabs;
import dev.kiso.ninkai.world.NpcSpawner;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 店: 商人・棚・銭 */
public final class MiseInit {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ninkai.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Ninkai.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Shounin>> SHOUNIN = TYPES.register("shounin",
        () -> EntityType.Builder.of(Shounin::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(8).updateInterval(2).build("shounin"));
    /** 研いだ刃に残る、よく切れる数 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TOGI =
        COMPONENTS.registerComponentType("togi", b -> b.persistent(Codec.intRange(0, 10000)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredItem<Item> KUJI_MAKIMONO = ITEMS.registerItem("kuji_makimono", KujiItem::new, new Item.Properties().stacksTo(16));

    static {
        for (Trade t : Trade.values()) {
            var egg = ITEMS.register("shounin_" + t.id + "_spawn_egg", () -> new KeeperEgg(t, new Item.Properties()));
            EntityInit.EGGS.add(() -> new ItemStack(egg.get()));
        }
        NkTabs.BOOKS.add(() -> KUJI_MAKIMONO.toStack());
    }

    private MiseInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        TYPES.register(modBus);
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, MiseConfig.SPEC, "ninkai/mise-common.toml");
        MiseNet.init(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(SHOUNIN.get(), Shounin.attributes().build()));
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, e -> e.addListener(new ShopData.Loader(e.getRegistryAccess())));
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, e -> MiseCommands.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(ItemEntityPickupEvent.Pre.class, Purse::pickup);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Togi::strike);
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, Peddlers::tick);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) Counter.tick(p);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) Counter.left(p);
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> Counter.clear());
        NpcSpawner.register(Keepers::spawn);
    }

    /** 商いごとの卵。同じ種類の人を、違う商いで出す */
    private static final class KeeperEgg extends net.neoforged.neoforge.common.DeferredSpawnEggItem {
        private final Trade trade;

        KeeperEgg(Trade trade, Properties p) {
            super(SHOUNIN, 0xFFFFFF, 0xFFFFFF, p);
            this.trade = trade;
        }

        @Override
        public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext c) {
            if (!(c.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return net.minecraft.world.InteractionResult.SUCCESS;
            net.minecraft.core.BlockPos p = c.getClickedPos().relative(c.getClickedFace());
            float yaw = c.getPlayer() == null ? 0F : net.minecraft.core.Direction.fromYRot(c.getPlayer().getYRot()).getOpposite().toYRot();
            if (Keepers.stand(level, p, yaw, trade, level.random.nextLong(), "") == null) return net.minecraft.world.InteractionResult.FAIL;
            c.getItemInHand().consume(1, c.getPlayer());
            return net.minecraft.world.InteractionResult.CONSUME;
        }
    }
}
