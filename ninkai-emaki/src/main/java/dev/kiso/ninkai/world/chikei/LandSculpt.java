package dev.kiso.ninkai.world.chikei;

import com.google.common.collect.MapMaker;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.RandomState;

/** 仕上げの彫り {@code ninkai:sculpt}: バニラの作り方でできた岩と洞窟を、1ブロックごとの山・谷・岩峰の形に彫り直す。 */
public record LandSculpt(DensityFunction input, LandPart land) implements DensityFunction {
    public static final MapCodec<LandSculpt> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        DensityFunction.HOLDER_HELPER_CODEC.fieldOf("input").forGetter(LandSculpt::input),
        LandPart.CODEC.fieldOf("land").forGetter(LandSculpt::land)
    ).apply(i, LandSculpt::new));
    static final KeyDispatchDataCodec<LandSculpt> KEY = KeyDispatchDataCodec.of(CODEC);

    private static final Map<RandomState, Optional<Land>> LANDS = new MapMaker().weakKeys().makeMap();

    /** この世界が忍びの国なら、その大地。違えば null */
    @Nullable
    public static Land of(RandomState state) {
        return LANDS.computeIfAbsent(state, LandSculpt::find).orElse(null);
    }

    /** 式は入れ物に包まれていることがあるので、たどって探す */
    private static Optional<Land> find(RandomState state) {
        Land[] found = new Land[1];
        state.router().finalDensity().mapAll(f -> {
            if (f instanceof LandSculpt s) found[0] = s.land.land();
            return f;
        });
        return Optional.ofNullable(found[0]);
    }

    @Override
    public double compute(FunctionContext c) {
        double under = input.compute(c);
        return land.land() == null ? under : sculpt(c, under);
    }

    private double sculpt(FunctionContext c, double under) {
        int x = c.blockX(), z = c.blockZ();
        Tile t = land.land().tile(x >> 4, z >> 4);
        return t.plain ? under : t.sculpt(x, c.blockY(), z, under);
    }

    @Override
    public void fillArray(double[] a, ContextProvider p) {
        input.fillArray(a, p);
        Land l = land.land();
        if (l == null || a.length == 0) return;
        FunctionContext c = p.forIndex(0);
        Tile t = l.tile(c.blockX() >> 4, c.blockZ() >> 4);
        for (int i = 0; i < a.length; i++) {
            c = p.forIndex(i);
            int x = c.blockX(), z = c.blockZ();
            if (!t.holds(x, z)) t = l.tile(x >> 4, z >> 4);
            if (!t.plain) a[i] = t.sculpt(x, c.blockY(), z, a[i]);
        }
    }

    @Override
    public DensityFunction mapAll(Visitor v) {
        DensityFunction in = input.mapAll(v), l = land.mapAll(v);
        return v.apply(new LandSculpt(in, l instanceof LandPart p ? p : land));
    }

    @Override
    public double minValue() {
        return Math.min(input.minValue(), -1);
    }

    @Override
    public double maxValue() {
        return Math.max(input.maxValue(), 1);
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KEY;
    }
}
