package dev.kiso.ninkai.world.data;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 重み付きのブロックの組。JSON では "minecraft:gravel" / ["a","b"] / [{"block":"a","weight":3}, …]。
 * 位置から決まる乱数で選ぶので、チャンクの読み込み順で模様が変わらない。
 */
public record States(List<Entry> entries, int total) {
    public static final Codec<BlockState> STATE = Codec.STRING.comapFlatMap(s -> {
        try {
            return DataResult.success(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), s, false).blockState());
        } catch (CommandSyntaxException e) {
            return DataResult.error(() -> "ブロック状態を読めない: " + s + " (" + e.getMessage() + ")");
        }
    }, BlockStateParser::serialize);

    public record Entry(BlockState state, int weight) {
        static final Codec<Entry> CODEC = Codec.withAlternative(
            RecordCodecBuilder.create(i -> i.group(STATE.fieldOf("block").forGetter(Entry::state), Codec.INT.optionalFieldOf("weight", 1).forGetter(Entry::weight)).apply(i, Entry::new)),
            STATE.xmap(s -> new Entry(s, 1), Entry::state));
    }

    public static final Codec<States> CODEC = Codec.withAlternative(Entry.CODEC.listOf(), Entry.CODEC.xmap(List::of, List::getFirst))
        .xmap(l -> new States(l, l.stream().mapToInt(Entry::weight).sum()), States::entries);

    public static States of(BlockState s) {
        return new States(List.of(new Entry(s, 1)), 1);
    }

    /** t は 0..1 */
    public BlockState pick(double t) {
        double k = t * total;
        for (Entry e : entries) {
            k -= e.weight;
            if (k < 0) {
                return e.state;
            }
        }
        return entries.getLast().state;
    }

    public BlockState first() { return entries.getFirst().state; }
}
