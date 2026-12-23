package dev.kiso.ninkai.world.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.List;
import net.minecraft.util.RandomSource;

/** 整数の幅。JSON では 5 または [3, 8] */
public record IRange(int min, int max) {
    public static final Codec<IRange> CODEC = Codec.withAlternative(
        Codec.INT.listOf().comapFlatMap(l -> l.size() == 2 ? DataResult.success(new IRange(l.get(0), l.get(1))) : DataResult.error(() -> "[最小,最大] が必要"),
            r -> List.of(r.min, r.max)),
        Codec.INT.xmap(i -> new IRange(i, i), IRange::min));

    public int pick(RandomSource r) { return max <= min ? min : min + r.nextInt(max - min + 1); }
}
