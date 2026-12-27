package dev.kiso.ninkai.world;

import com.mojang.serialization.MapCodec;
import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.world.block.RopeHookBlock;
import dev.kiso.ninkai.world.block.RopeHookBlockEntity;
import dev.kiso.ninkai.world.data.Building;
import dev.kiso.ninkai.world.data.Settlement;
import dev.kiso.ninkai.world.data.Underground;
import dev.kiso.ninkai.world.gen.ApartPlacement;
import dev.kiso.ninkai.world.gen.SettlementStructure;
import dev.kiso.ninkai.world.gen.SingleStructure;
import dev.kiso.ninkai.world.gen.UndergroundStructure;
import dev.kiso.ninkai.world.gen.piece.BridgePiece;
import dev.kiso.ninkai.world.gen.piece.BuildingPiece;
import dev.kiso.ninkai.world.gen.piece.GroundPiece;
import dev.kiso.ninkai.world.gen.piece.InfoPiece;
import dev.kiso.ninkai.world.gen.piece.RopePiece;
import dev.kiso.ninkai.world.gen.piece.TunnelPiece;
import dev.kiso.ninkai.world.gen.piece.WallPiece;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 構造物・里・ワールド生成 */
public final class WorldInit {
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, Ninkai.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, Ninkai.MOD_ID);
    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS = DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, Ninkai.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Ninkai.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Ninkai.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Ninkai.MOD_ID);

    public static final Supplier<StructureType<SettlementStructure>> SETTLEMENT = type("settlement", SettlementStructure.CODEC);
    public static final Supplier<StructureType<SingleStructure>> SINGLE = type("single", SingleStructure.CODEC);
    public static final Supplier<StructureType<UndergroundStructure>> UNDERGROUND = type("underground", UndergroundStructure.CODEC);

    public static final Supplier<StructurePieceType> INFO_PIECE = PIECES.register("site_info", () -> InfoPiece::new);
    public static final Supplier<StructurePieceType> GROUND_PIECE = PIECES.register("site_ground", () -> GroundPiece::new);
    public static final Supplier<StructurePieceType> BUILDING_PIECE = PIECES.register("building", () -> BuildingPiece::new);
    public static final Supplier<StructurePieceType> WALL_PIECE = PIECES.register("site_wall", () -> WallPiece::new);
    public static final Supplier<StructurePieceType> BRIDGE_PIECE = PIECES.register("bridge", () -> BridgePiece::new);
    public static final Supplier<StructurePieceType> ROPE_PIECE = PIECES.register("rope", () -> RopePiece::new);
    public static final Supplier<StructurePieceType> TUNNEL_PIECE = PIECES.register("tunnel", () -> TunnelPiece::new);

    public static final Supplier<StructurePlacementType<ApartPlacement>> APART = PLACEMENTS.register("apart", () -> () -> ApartPlacement.CODEC);

    /** 引き綱の鉤 */
    public static final DeferredBlock<RopeHookBlock> ROPE_HOOK = BLOCKS.registerBlock("hikizuna", RopeHookBlock::new, RopeHookBlock.props());
    public static final DeferredItem<BlockItem> ROPE_HOOK_ITEM = ITEMS.registerSimpleBlockItem("hikizuna", ROPE_HOOK, new Item.Properties());
    public static final Supplier<BlockEntityType<RopeHookBlockEntity>> ROPE_HOOK_BE = ENTITIES.register("hikizuna",
        () -> BlockEntityType.Builder.of(RopeHookBlockEntity::new, ROPE_HOOK.get()).build(null));

    private WorldInit() {}

    private static <S extends Structure> Supplier<StructureType<S>> type(String id, MapCodec<S> codec) { return TYPES.register(id, () -> () -> codec); }

    public static void init(IEventBus modBus, ModContainer container) {
        TYPES.register(modBus);
        PIECES.register(modBus);
        PLACEMENTS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(DataPackRegistryEvent.NewRegistry.class, e -> {
            e.dataPackRegistry(Building.REGISTRY, Building.CODEC);
            e.dataPackRegistry(Settlement.REGISTRY, Settlement.CODEC);
            e.dataPackRegistry(Underground.REGISTRY, Underground.CODEC);
        });
        modBus.addListener(RegisterPayloadHandlersEvent.class, e -> e.registrar("1").playToClient(SettlementPayload.TYPE, SettlementPayload.STREAM_CODEC,
            (p, ctx) -> ctx.enqueueWork(() -> dev.kiso.ninkai.client.world.CurrentSettlement.set(p))));
        // 建材タブは block の持ち物なので、あとから足す
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().location().equals(dev.kiso.ninkai.util.NkId.of("kenzai"))) e.accept(ROPE_HOOK_ITEM);
        });
        WorldEvents.init();
        dev.kiso.ninkai.world.chikei.ChikeiInit.init(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, dev.kiso.ninkai.world.chikei.ChikeiConfig.SPEC, "ninkai/world-common.toml");
    }
}
