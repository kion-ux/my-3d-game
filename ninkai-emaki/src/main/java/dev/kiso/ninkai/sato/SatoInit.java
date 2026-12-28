package dev.kiso.ninkai.sato;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.entity.EntityInit;
import dev.kiso.ninkai.entity.Shinobi;
import dev.kiso.ninkai.ninja.NinjaLogic;
import dev.kiso.ninkai.world.NpcSpawner;
import dev.kiso.ninkai.world.SettlementEvent;
import dev.kiso.ninkai.world.Settlements;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 里の人: 里人・門番・里の忍 */
public final class SatoInit {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Ninkai.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ninkai.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<Satobito>> SATOBITO = TYPES.register("satobito",
        () -> EntityType.Builder.of(Satobito::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(8).updateInterval(3).build("satobito"));
    public static final DeferredHolder<EntityType<?>, EntityType<SatoShinobi>> MONBAN = shinobi("sato_monban");
    public static final DeferredHolder<EntityType<?>, EntityType<SatoShinobi>> NINJA = shinobi("sato_no_shinobi");

    static {
        for (Yaku y : Yaku.values()) {
            String name = "sato_" + y.id.replace("sato_no_", "") + "_spawn_egg";
            Supplier<? extends EntityType<? extends Mob>> type = y == Yaku.MONBAN ? MONBAN : y == Yaku.NINJA ? NINJA : SATOBITO;
            var egg = ITEMS.register(name, () -> new Egg(y, type, new Item.Properties()));
            EntityInit.EGGS.add(() -> new ItemStack(egg.get()));
        }
    }

    private SatoInit() {}

    private static DeferredHolder<EntityType<?>, EntityType<SatoShinobi>> shinobi(String name) {
        return TYPES.register(name, () -> EntityType.Builder.<SatoShinobi>of(SatoShinobi::new, MobCategory.MISC).sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(9).updateInterval(2).build(name));
    }

    public static void init(IEventBus modBus) {
        TYPES.register(modBus);
        ITEMS.register(modBus);
        SatoNet.init(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> {
            e.put(SATOBITO.get(), Satobito.attributes().build());
            e.put(MONBAN.get(), Shinobi.attributes().build());
            e.put(NINJA.get(), Shinobi.attributes().build());
        });
        NpcSpawner.register(Hitobito::spawn);
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> Okite.clear());
        // 初めて訪れた里は、旅の糧になる
        NeoForge.EVENT_BUS.addListener(SettlementEvent.Enter.class, e -> NinjaLogic.firstTime(e.player(), "place/" + e.settlement().type(), 40));
    }

    /** 役ごとの卵。立っている里の者になる */
    private static final class Egg extends DeferredSpawnEggItem {
        private final Yaku yaku;

        Egg(Yaku yaku, Supplier<? extends EntityType<? extends Mob>> type, Properties p) {
            super(type, 0xFFFFFF, 0xFFFFFF, p);
            this.yaku = yaku;
        }

        @Override
        public InteractionResult useOn(UseOnContext c) {
            if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            BlockPos p = c.getClickedPos().relative(c.getClickedFace());
            float yaw = c.getPlayer() == null ? 0F : Direction.fromYRot(c.getPlayer().getYRot()).getOpposite().toYRot();
            String village = Settlements.at(level, p).map(s -> s.village()).orElse("");
            if (Hitobito.stand(level, p, yaw, yaku, level.random.nextLong(), village, "watch") == null) return InteractionResult.FAIL;
            c.getItemInHand().consume(1, c.getPlayer());
            return InteractionResult.CONSUME;
        }
    }
}
