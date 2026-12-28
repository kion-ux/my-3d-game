package dev.kiso.ninkai.block;

import dev.kiso.ninkai.Ninkai;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 建材ブロック。登録する物はすべて {@link BlockCatalog}（ninkai_blocks/*.json）が決める */
public final class BlockInit {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Ninkai.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ninkai.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Ninkai.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Ninkai.MOD_ID);
    private static final Map<String, DeferredBlock<Block>> ALL = new LinkedHashMap<>();
    /** 揺れる鳴り物（鐘・鈴緒）。目録に {@code moving} のある物すべて */
    public static final Supplier<BlockEntityType<SwingBlockEntity>> SWING = ENTITIES.register("yure", () -> BlockEntityType.Builder.of(SwingBlockEntity::new,
        ALL.values().stream().map(DeferredBlock::get).filter(b -> b instanceof StrikeBlock s && s.moving).toArray(Block[]::new)).build(null));

    /** 回る輪（水車） */
    public static final Supplier<BlockEntityType<WheelBlockEntity>> WHEEL = ENTITIES.register("suisha", () -> BlockEntityType.Builder.of(WheelBlockEntity::new,
        ALL.values().stream().map(DeferredBlock::get).filter(b -> b instanceof WheelBlock).toArray(Block[]::new)).build(null));

    private BlockInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        Map<String, BlockSpec> specs = BlockCatalog.load(container.getModInfo().getOwningFile().getFile());
        Map<String, DeferredItem<BlockItem>> items = new LinkedHashMap<>();
        specs.forEach((id, spec) -> {
            DeferredBlock<Block> b = BLOCKS.register(id, () -> BlockKinds.create(spec));
            ALL.put(id, b);
            items.put(id, ITEMS.register(id, () -> b.get() instanceof DoorBlock
                ? new DoubleHighBlockItem(b.get(), new Item.Properties()) : new BlockItem(b.get(), new Item.Properties())));
        });
        TABS.register("kenzai", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.ninkai.kenzai"))
            .icon(() -> items.get("yane_shu_oni").toStack())
            .displayItems((params, out) -> items.values().forEach(out::accept)).build());
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(() -> specs.forEach((id, spec) -> {
            if (spec.json().has("fire")) {
                var f = spec.json().getAsJsonArray("fire");
                ((FireBlock) Blocks.FIRE).setFlammable(ALL.get(id).get(), f.get(0).getAsInt(), f.get(1).getAsInt());
            }
        })));
    }

    /** 建材を ID で引く（例: {@code BlockInit.get("yane_sumi")}） */
    public static Block get(String id) { return ALL.get(id).get(); }

    public static Map<String, DeferredBlock<Block>> all() { return ALL; }
}
