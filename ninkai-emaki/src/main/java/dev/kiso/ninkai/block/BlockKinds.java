package dev.kiso.ninkai.block;

import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** 目録の {@code kind} から実際のブロックを作る。状態の一覧は tools/blocks/kinds.py にも同じ物がある（下見描画用） */
final class BlockKinds {
    private static final Map<String, BiFunction<BlockSpec, BlockBehaviour.Properties, Block>> KINDS = Map.ofEntries(
        Map.entry("cube", (s, p) -> new Block(p)),
        Map.entry("pillar", (s, p) -> new RotatedPillarBlock(p)),
        Map.entry("axis", (s, p) -> new AxisBlock(p)),
        Map.entry("axis_slab", (s, p) -> new AxisSlabBlock(p)),
        Map.entry("stairs", (s, p) -> new StairBlock(Blocks.STONE.defaultBlockState(), p)),
        Map.entry("slab", (s, p) -> new SlabBlock(p)),
        Map.entry("wall", (s, p) -> new WallBlock(p)),
        Map.entry("fence", (s, p) -> new FenceBlock(p)),
        Map.entry("post", (s, p) -> new PostBlock(s.shape(), p)),
        Map.entry("shaped", (s, p) -> new WetBlock(s.shape(), s.flag("floor"), p)),
        Map.entry("facing", (s, p) -> new FacingBlock(s.shape(), s.flag("floor"), p)),
        Map.entry("corner", (s, p) -> new CornerBlock(s.shape(), s.flag("floor"), p)),
        Map.entry("roof", (s, p) -> new SlopeBlock(SlopeBlock.Profile.STEEP, s.str("body", "kawara"), p)),
        Map.entry("roof_low", (s, p) -> new SlopeBlock(SlopeBlock.Profile.LOW, s.str("body", "kawara"), p)),
        Map.entry("batter", (s, p) -> new SlopeBlock(SlopeBlock.Profile.BATTER, s.str("body", "ishi"), p)),
        Map.entry("maru", (s, p) -> new SlopeBlock(SlopeBlock.Profile.ROUND, s.str("body", "maru"), p)),
        Map.entry("mune", (s, p) -> new RidgeBlock(s.str("body", "kawara"), p)),
        Map.entry("oni", (s, p) -> new RidgeBlock.End(s.str("body", "kawara"), p)),
        Map.entry("frame", (s, p) -> new FrameBlock(p)),
        Map.entry("cap", (s, p) -> new CapBlock(p)),
        Map.entry("window", (s, p) -> new WindowBlock(s.shape(), p)),
        Map.entry("slide", (s, p) -> new SlidingDoorBlock(s.str("slide", "shouji"), p)),
        Map.entry("slide_lit", (s, p) -> new SlidingDoorBlock.Paper(s.str("slide", "shouji"), p)),
        Map.entry("noren", (s, p) -> new NorenBlock(s.shape(), p)),
        Map.entry("blind", (s, p) -> new BlindBlock(s.shape(), p)),
        Map.entry("lamp", (s, p) -> new LampBlock(s, p)),
        Map.entry("hang_lamp", (s, p) -> new HangLampBlock(s, p)),
        Map.entry("tall_lamp", (s, p) -> new TallLampBlock(s, p)),
        Map.entry("tall", (s, p) -> new TallBlock(s, p)),
        Map.entry("span", (s, p) -> new SpanBlock(s, p)),
        Map.entry("torii_post", (s, p) -> new ToriiPostBlock(s, p)),
        Map.entry("strike", (s, p) -> new StrikeBlock(s, p)),
        Map.entry("offering", (s, p) -> new OfferingBlock(s, p)),
        Map.entry("wheel", (s, p) -> new WheelBlock(s, p)),
        Map.entry("crest", (s, p) -> new CrestPavingBlock(p)),
        Map.entry("tatami", (s, p) -> new TatamiBlock(s.shape(), p)));

    private BlockKinds() {}

    static Block create(BlockSpec spec) {
        var f = KINDS.get(spec.kind());
        if (f == null) {
            throw new IllegalStateException("未知の種類 " + spec.kind() + " (" + spec.id() + ")");
        }
        return f.apply(spec, spec.properties());
    }
}
